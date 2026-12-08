"""Tests für anki_to_lerndatei.py (#201): deterministische Anki-.apkg → Lerndatei Konvertierung."""

import io
import json
import pathlib
import sqlite3
import tempfile
import unittest
import zipfile

try:
    from . import anki_to_lerndatei
except ImportError:
    import anki_to_lerndatei  # type: ignore[no-redef]


def build_anki_sqlite(
    *,
    notes: list[tuple[int, str, int, str, str]],
    cards: list[tuple[int, int, int, int]],
    models: dict | None = None,
    decks: dict | None = None,
) -> bytes:
    """Erzeugt eine echte minimale Anki-SQLite-Datenbank (collection.anki21/anki2)."""
    if models is None:
        models = {
            "100": {
                "id": 100,
                "name": "Cloze",
                "type": 1,
                "flds": [{"name": "Text"}, {"name": "Extra"}],
            },
            "200": {
                "id": 200,
                "name": "Basic",
                "type": 0,
                "flds": [{"name": "Front"}, {"name": "Back"}],
            },
        }
    if decks is None:
        decks = {
            "1": {"id": 1, "name": "Default"},
            "10": {"id": 10, "name": "Physiologie::Herz-Kreislauf"},
        }

    with tempfile.TemporaryDirectory() as tmp:
        db_path = pathlib.Path(tmp) / "col.sqlite"
        conn = sqlite3.connect(db_path)
        try:
            conn.executescript(
                """
                CREATE TABLE col (
                    id integer primary key,
                    models text not null,
                    decks text not null
                );
                CREATE TABLE notes (
                    id integer primary key,
                    guid text not null,
                    mid integer not null,
                    tags text not null,
                    flds text not null
                );
                CREATE TABLE cards (
                    id integer primary key,
                    nid integer not null,
                    did integer not null,
                    ord integer not null
                );
                """
            )
            conn.execute(
                "INSERT INTO col (id, models, decks) VALUES (1, ?, ?)",
                (json.dumps(models), json.dumps(decks)),
            )
            conn.executemany(
                "INSERT INTO notes (id, guid, mid, tags, flds) VALUES (?, ?, ?, ?, ?)",
                notes,
            )
            conn.executemany(
                "INSERT INTO cards (id, nid, did, ord) VALUES (?, ?, ?, ?)",
                cards,
            )
            conn.commit()
        finally:
            conn.close()
        return db_path.read_bytes()


def build_apkg(entries: dict[str, bytes]) -> bytes:
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", compression=zipfile.ZIP_DEFLATED) as zf:
        for name, data in entries.items():
            zf.writestr(name, data)
    return buf.getvalue()


class AnkiToLerndateiCoreTest(unittest.TestCase):
    def _convert(self, apkg_bytes: bytes, extra_args=()):
        with tempfile.TemporaryDirectory() as tmp:
            tmp_path = pathlib.Path(tmp)
            src = tmp_path / "deck.apkg"
            dst = tmp_path / "out.json"
            src.write_bytes(apkg_bytes)
            stdout = io.StringIO()
            stderr = io.StringIO()
            code = anki_to_lerndatei.main(
                [str(src), "-o", str(dst), *extra_args], stdout=stdout, stderr=stderr
            )
            data = json.loads(dst.read_text(encoding="utf-8")) if dst.exists() else None
            return code, data, stdout.getvalue(), stderr.getvalue()

    def test_converts_cloze_and_basic_notes_with_guid_id_and_1to1_cloze(self):
        db = build_anki_sqlite(
            notes=[
                (
                    1001,
                    "abc123XYZ",
                    100,
                    " Kreislauf Leitlinie kreislauf ",
                    "Das HZV beträgt {{c1::5 L/min}} bei {{c2::70/min::HF}}.\x1fRuhewert<br>beim Erwachsenen",
                ),
                (
                    1002,
                    "basicGUID9",
                    200,
                    " Anatomie ",
                    "Wo liegt der Sinusknoten?\x1fIm rechten Vorhof",
                ),
            ],
            cards=[
                (1, 1001, 10, 0),
                (2, 1001, 10, 1),
                (3, 1002, 10, 0),
            ],
        )
        apkg = build_apkg({"collection.anki21": db})
        code, data, _out, err = self._convert(
            apkg, extra_args=("--quelle", "Anki-Deck Physiologie", "--stand", "2025-02")
        )
        self.assertEqual(0, code, err)
        self.assertEqual("", err)
        self.assertEqual(1, data["version"])
        self.assertEqual(2, len(data["karten"]))

        by_id = {c["id"]: c for c in data["karten"]}
        self.assertIn("anki:abc123XYZ", by_id)
        self.assertIn("anki:basicGUID9", by_id)

        cloze = by_id["anki:abc123XYZ"]
        self.assertEqual("lueckentext", cloze["typ"])
        self.assertEqual("Das HZV beträgt {{c1::5 L/min}} bei {{c2::70/min::HF}}.", cloze["text"])
        self.assertEqual("Ruhewert\nbeim Erwachsenen", cloze["notiz"])
        self.assertEqual("Anki-Deck Physiologie", cloze["quelle"])
        self.assertEqual("2025-02", cloze["stand"])
        self.assertEqual("Physiologie::Herz-Kreislauf", cloze["thema"])
        self.assertEqual(["Kreislauf", "Leitlinie"], cloze["schlagwoerter"])
        self.assertEqual(
            [{"schluessel": "c1", "anspruch": "mittel"}, {"schluessel": "c2", "anspruch": "mittel"}],
            cloze["teilfragen"],
        )

        basic = by_id["anki:basicGUID9"]
        self.assertEqual("lueckentext", basic["typ"])
        self.assertEqual("Wo liegt der Sinusknoten?\n{{c1::Im rechten Vorhof}}", basic["text"])
        self.assertEqual([{"schluessel": "c1", "anspruch": "mittel"}], basic["teilfragen"])

    def test_prefers_collection_anki21_over_stub_collection_anki2(self):
        stub_db = build_anki_sqlite(
            notes=[(1, "stubGUID", 200, "", "Bitte aktualisieren\x1fAnki 2.1")],
            cards=[(1, 1, 1, 0)],
        )
        real_db = build_anki_sqlite(
            notes=[(2, "realGUID", 100, "", "Echter Inhalt {{c1::42}}\x1f")],
            cards=[(2, 2, 10, 0)],
        )
        apkg = build_apkg({"collection.anki2": stub_db, "collection.anki21": real_db})
        code, data, _out, err = self._convert(apkg, extra_args=("--quelle", "Q", "--stand", "2025"))
        self.assertEqual(0, code, err)
        self.assertEqual(["anki:realGUID"], [c["id"] for c in data["karten"]])

    def test_update_stability_preserves_guid_and_subquestion_keys_across_deck_updates(self):
        v1_db = build_anki_sqlite(
            notes=[
                (10, "guid-stable-1", 100, "", "{{c1::Erste}} und {{c2::Zweite}}\x1f"),
                (20, "guid-stable-2", 100, "", "Noch eine {{c1::Lücke}}\x1f"),
            ],
            cards=[(1, 10, 10, 0), (2, 10, 10, 1), (3, 20, 10, 0)],
        )
        # v2: note row ids changed, order reversed, c1 removed, c3 added, c2 untouched
        v2_db = build_anki_sqlite(
            notes=[
                (99, "guid-stable-2", 100, "", "Noch eine {{c1::Lücke}}\x1f"),
                (42, "guid-stable-1", 100, "", "Erste und {{c2::Zweite}} sowie {{c3::Dritte}}\x1f"),
            ],
            cards=[(10, 99, 10, 0), (11, 42, 10, 1), (12, 42, 10, 2)],
        )
        code1, d1, _, _ = self._convert(build_apkg({"collection.anki21": v1_db}), ("--quelle", "Q", "--stand", "2024"))
        code2, d2, _, _ = self._convert(build_apkg({"collection.anki21": v2_db}), ("--quelle", "Q", "--stand", "2025"))
        self.assertEqual(0, code1)
        self.assertEqual(0, code2)

        # Deterministic sort order by id
        self.assertEqual(["anki:guid-stable-1", "anki:guid-stable-2"], [c["id"] for c in d1["karten"]])
        self.assertEqual(["anki:guid-stable-1", "anki:guid-stable-2"], [c["id"] for c in d2["karten"]])

        # Subquestion key c2 remains "c2" even though c1 was removed and c3 added
        keys_v1 = [t["schluessel"] for t in d1["karten"][0]["teilfragen"]]
        keys_v2 = [t["schluessel"] for t in d2["karten"][0]["teilfragen"]]
        self.assertEqual(["c1", "c2"], keys_v1)
        self.assertEqual(["c2", "c3"], keys_v2)

    def test_warns_when_quelle_or_stand_omitted(self):
        db = build_anki_sqlite(
            notes=[(1, "g1", 100, "", "Test {{c1::ok}}\x1f")],
            cards=[(1, 1, 1, 0)],
        )
        code, data, _out, err = self._convert(build_apkg({"collection.anki2": db}))
        self.assertEqual(0, code)
        self.assertIsNotNone(data)
        self.assertIn("quelle", err.lower())
        self.assertIn("stand", err.lower())


try:
    from . import schema
except ImportError:
    import schema  # type: ignore[no-redef]


class AnkiToLerndateiSecurityTest(unittest.TestCase):
    def test_rejects_non_zip_and_corrupted_zip(self):
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(b"definitely not a zip")

        valid = build_apkg({"collection.anki2": b"not enough"})
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(valid[:20])

    def test_rejects_zip_slip_path_traversal_and_absolute_paths(self):
        db = build_anki_sqlite(
            notes=[(1, "g1", 100, "", "Test {{c1::ok}}\x1f")],
            cards=[(1, 1, 1, 0)],
        )
        for bad_name in ("../evil.txt", "sub/../../escape", "/etc/passwd", "C:\\Windows\\win.ini"):
            with self.subTest(bad_name):
                apkg = build_apkg({"collection.anki21": db, bad_name: b"x"})
                with self.assertRaises(schema.ConversionError) as ctx:
                    anki_to_lerndatei.convert_apkg_bytes(apkg, quelle="Q", stand="2025")
                self.assertTrue(
                    "Zip-Slip" in str(ctx.exception) or "Unsicherer ZIP-Pfad" in str(ctx.exception),
                    str(ctx.exception),
                )

    def test_rejects_oversized_archive_zip_bomb_and_too_many_entries(self):
        db = build_anki_sqlite(
            notes=[(1, "g1", 100, "", "Test {{c1::ok}}\x1f")],
            cards=[(1, 1, 1, 0)],
        )
        apkg = build_apkg({"collection.anki21": db})

        # Archive byte limit exceeded
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(apkg, max_archive_bytes=10)

        # Uncompressed DB byte limit exceeded (Zip Bomb simulation: highly compressed zeros)
        bomb = build_apkg({"collection.anki21": b"\x00" * (2 * 1024 * 1024)})
        self.assertLess(len(bomb), 50_000)
        with self.assertRaises(schema.ConversionError) as ctx:
            anki_to_lerndatei.convert_apkg_bytes(bomb, max_db_bytes=100_000)
        self.assertIn("Limit", str(ctx.exception))

        # Too many ZIP entries
        many = build_apkg({f"f{i}": b"x" for i in range(12)} | {"collection.anki21": db})
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(many, max_entries=5)

    def test_rejects_corrupted_sqlite_missing_db_and_zstd_only_anki21b(self):
        # Missing DB
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"media": b"{}"}))

        # zstd-only collection.anki21b
        with self.assertRaises(schema.ConversionError) as ctx:
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"collection.anki21b": b"\x28\xb5\x2f\xfd"}))
        self.assertIn("collection.anki21b", str(ctx.exception))

        # Corrupted SQLite file
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"collection.anki21": b"not sqlite data"}))

    def test_rejects_duplicate_guids_nul_bytes_and_oversized_fields(self):
        # Duplicate GUIDs (case-insensitive)
        dup_db = build_anki_sqlite(
            notes=[
                (1, "sameGUID", 100, "", "A {{c1::1}}\x1f"),
                (2, "SAMEguid", 100, "", "B {{c1::2}}\x1f"),
            ],
            cards=[(1, 1, 1, 0), (2, 2, 1, 0)],
        )
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"collection.anki21": dup_db}))

        # NUL byte in field
        nul_db = build_anki_sqlite(
            notes=[(1, "g1", 100, "", "A {{c1::1}}\x00\x1f")],
            cards=[(1, 1, 1, 0)],
        )
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"collection.anki21": nul_db}))

        # Oversized text > 10_000 chars
        long_db = build_anki_sqlite(
            notes=[(1, "g1", 100, "", "{{c1::" + ("x" * 10_000) + "}}\x1f")],
            cards=[(1, 1, 1, 0)],
        )
        with self.assertRaises(schema.ConversionError):
            anki_to_lerndatei.convert_apkg_bytes(build_apkg({"collection.anki21": long_db}))


if __name__ == "__main__":
    unittest.main()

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


class AnkiToLerndateiMedizinPresetTest(unittest.TestCase):
    def test_ankizin_preset_maps_fields_omits_links_normalizes_tags_and_skips_blickdiagnose(self):
        models = {
            "1": {
                "id": 1,
                "name": "ProjektAnkiCloze (Ankizin / Projekt_Anki_Germany)",
                "type": 1,
                "flds": [
                    {"name": "Text"},
                    {"name": "Extra"},
                    {"name": "Bild"},
                    {"name": "Eigene Notizen & Bilder"},
                    {"name": "Eigene Prüfungsfragen"},
                    {"name": "Definitionen"},
                    {"name": "Merksprüche"},
                    {"name": "Klinik"},
                    {"name": "Präparat"},
                    {"name": "Memes"},
                    {"name": "Meditricks"},
                    {"name": "AMBOSS-Link"},
                    {"name": "Thieme via medici-Link"},
                    {"name": "weitere Links"},
                    {"name": "Quelle"},
                    {"name": "Datum"},
                    {"name": "One by one"},
                    {"name": "Note ID"},
                    {"name": "ankihub_id"},
                ],
            },
            "2": {
                "id": 2,
                "name": "ProjektAnkiBlickdiagnose (Ankizin / Projekt_Anki_Germany)",
                "type": 0,
                "flds": [
                    {"name": "Path-Image"},
                    {"name": "Path-Image (Overlay)"},
                    {"name": "Diagnose"},
                    {"name": "Extra"},
                ],
            },
        }
        decks = {
            "10": {"id": 10, "name": "Ankizin::M2_M3_Klinik::Chirurgie::Unfallchirurgie"},
            "11": {"id": 11, "name": "Ankizin::!Wie_nutze_ich_das_Deck?"},
            "12": {"id": 12, "name": "Ankizin::M1_Vorklinik::Physiologie"},
        }
        long_amboss_tag = (
            "#Ankizin_v5::#M2_M3_Klinik::#AMBOSS::Bibliothek-Klinik::Chirurgie::"
            "Unfallchirurgie_und_Orthopädie::Schulter_und_obere_Extremität::"
            "Weichteilläsionen_der_Schulter_(Periarthropathia_humeroscapularis)::Kalkschulter"
        )
        uni_noise_tag = "#Ankizin_v5::#UNIVERSITÄTEN::Halle::3_Semester::Chirurgie"
        yield_tag = "#Ankizin_v5::!MARKIERE_DIESE_KARTEN::IMPP-Relevanz_(yield)"
        valid_flds = "\x1f".join(
            [
                "Die {{c1::Kalkschulter}} betrifft meist die {{c2::Supraspinatussehne}}.",
                "<style>.x{color:red}</style><table><tr><th>Befund</th><th>Wert</th></tr><tr><td>Schmerz</td><td>Nacht</td></tr></table>",
                "<img src='x.png'>",
                "",
                "",
                "",
                "Supraspinatus = häufigst",
                "Konservative Therapie zuerst",
                "<img src='p.png'>",
                "<img src='m.png'>",
                "Meditricks-Ref",
                "https://next.amboss.com/de/article/abc",
                "https://viamedici.thieme.de/lernmodul/xyz",
                "https://example.org",
                "AMBOSS",
                "2025-03",
                "y",
                "999123",
                "uuid-1234",
            ]
        )
        deleted_flds = "\x1f".join(["Alte {{c1::Karte}}"] + [""] * 18)
        no_cloze_flds = "\x1f".join(["Karte ohne Lücke"] + [""] * 18)
        blick_flds = "\x1f".join(["<img src='roentgen.jpg'>", "<img src='ov.jpg'>", "Pneumothorax", "Extra"])

        db = build_anki_sqlite(
            models=models,
            decks=decks,
            notes=[
                (1, "guid-ok", 1, f"{long_amboss_tag} {uni_noise_tag} {yield_tag}", valid_flds),
                (2, "guid-del", 1, "#Ankizin_v5::!DELETE", deleted_flds),
                (3, "guid-tut", 1, "#Ankizin_v5", deleted_flds),
                (4, "guid-vorklinik", 1, "#Ankizin_v5", deleted_flds),
                (5, "guid-nocloze", 1, "#Ankizin_v5", no_cloze_flds),
                (6, "guid-blick", 2, "#Ankizin_v5", blick_flds),
            ],
            cards=[
                (1, 1, 10, 0),
                (2, 2, 10, 0),
                (3, 3, 11, 0),
                (4, 4, 12, 0),
                (5, 5, 10, 0),
                (6, 6, 10, 0),
            ],
        )
        apkg = build_apkg({"collection.anki21": db})
        with tempfile.TemporaryDirectory() as tmp:
            src = pathlib.Path(tmp) / "ankizin.apkg"
            out = pathlib.Path(tmp) / "chirurgie.json"
            src.write_bytes(apkg)
            stdout = io.StringIO()
            stderr = io.StringIO()
            code = anki_to_lerndatei.main(
                [
                    str(src),
                    "-o",
                    str(out),
                    "--preset",
                    "medizin",
                    "--deck",
                    "Ankizin::M2_M3_Klinik",
                ],
                stdout=stdout,
                stderr=stderr,
            )
            self.assertEqual(0, code, stderr.getvalue())
            data = json.loads(out.read_text(encoding="utf-8"))
            self.assertEqual(1, len(data["karten"]))
            card = data["karten"][0]
            self.assertEqual("anki:guid-ok", card["id"])
            self.assertEqual("AMBOSS", card["quelle"])
            self.assertEqual("2025-03", card["stand"])
            self.assertEqual("Unfallchirurgie", card["thema"])
            self.assertIn("Befund | Wert", card["notiz"])
            self.assertIn("Merksprüche:\nSupraspinatus = häufigst", card["notiz"])
            self.assertIn("Klinik:\nKonservative Therapie zuerst", card["notiz"])
            self.assertNotIn("amboss.com", card["notiz"])
            self.assertNotIn("viamedici", card["notiz"])
            self.assertNotIn("uuid-1234", card["notiz"])
            self.assertNotIn("color:red", card["notiz"])
            self.assertIn("Kalkschulter", card["schlagwoerter"])
            self.assertIn("IMPP-Relevanz (yield)", card["schlagwoerter"])
            self.assertTrue(all(len(kw) <= schema.KEYWORD_MAX for kw in card["schlagwoerter"]))
            self.assertIn("Blickdiagnose", stderr.getvalue())
            self.assertIn("Keine gültige Cloze-Lücke", stderr.getvalue())

    def test_ankiphil_muskeltrainer_terminologie_and_iocclusion_skip(self):
        models = {
            "10": {
                "id": 10,
                "name": "Ankiphil - Muskeltrainer",
                "type": 0,
                "flds": [
                    {"name": "Titel"},
                    {"name": "Muskel"},
                    {"name": "Ursprung"},
                    {"name": "Ansatz"},
                    {"name": "Funktion"},
                    {"name": "Innervation"},
                    {"name": "Extra"},
                    {"name": "AMBOSS-Link"},
                    {"name": "Date Stamp"},
                    {"name": "Source"},
                    {"name": "Note ID"},
                ],
            },
            "11": {
                "id": 11,
                "name": "Ankiphil - iOcclusion",
                "type": 1,
                "flds": [
                    {"name": "Verdeckung"},
                    {"name": "Image"},
                    {"name": "Titel"},
                ],
            },
            "12": {
                "id": 12,
                "name": "Ankiphil - Terminologie",
                "type": 0,
                "flds": [
                    {"name": "Front"},
                    {"name": "Back"},
                    {"name": "Extra"},
                    {"name": "AMBOSS-Link"},
                    {"name": "Date Stamp"},
                    {"name": "Source"},
                    {"name": "Note ID"},
                ],
            },
        }
        decks = {
            "1": {"id": 1, "name": "Ankiphil - Vorklinik::Anatomie::Makroskopische Anatomie::Muskeltrainer"},
            "2": {"id": 2, "name": "Ankiphil - Vorklinik::Anatomie::Image Occlusion"},
            "3": {"id": 3, "name": "Ankiphil - Vorklinik::Medizinische Terminologie"},
        }
        muskel_flds = "\x1f".join(
            [
                "Oberarm",
                "M. biceps brachii",
                "Tuberculum supraglenoidale & Proc. coracoideus",
                "Tuberositas radii",
                "Flexion & Supination",
                "N. musculocutaneus",
                "Zweigelenkiger Muskel",
                "https://next.amboss.com/x",
                "2025-01",
                "Ankiphil",
                "123",
            ]
        )
        io_flds = "\x1f".join(
            [
                "{{c1::image-occlusion:rect:left=.1:top=.2:width=.3:height=.1}}",
                "<img src='anat.png'>",
                "Schädelbasis",
            ]
        )
        term_flds = "\x1f".join(
            [
                "dexter",
                "rechts",
                "<table><tr><td>lat.</td><td>Gegenteil: sinister</td></tr></table>",
                "https://next.amboss.com/t",
                "2025-01",
                "Ankiphil",
                "456",
            ]
        )
        db = build_anki_sqlite(
            models=models,
            decks=decks,
            notes=[
                (1, "m-guid", 10, "#Ankiphil_Vorklinik_v6.0::!High-Yield", muskel_flds),
                (2, "io-guid", 11, "#Ankiphil_Vorklinik_v6.0::$Image_Occlusion", io_flds),
                (3, "t-guid", 12, "#Ankiphil_Vorklinik_v6.0::!Physikum", term_flds),
            ],
            cards=[(1, 1, 1, 0), (2, 2, 2, 0), (3, 3, 3, 0)],
        )
        apkg = build_apkg({"collection.anki21": db})
        with tempfile.TemporaryDirectory() as tmp:
            src = pathlib.Path(tmp) / "ankiphil.apkg"
            out_dir = pathlib.Path(tmp) / "out"
            src.write_bytes(apkg)
            stdout = io.StringIO()
            stderr = io.StringIO()
            code = anki_to_lerndatei.main(
                [str(src), "--output-dir", str(out_dir), "--preset", "medizin"],
                stdout=stdout,
                stderr=stderr,
            )
            self.assertEqual(0, code, stderr.getvalue())
            files = sorted(out_dir.glob("*.json"))
            self.assertEqual(2, len(files))

            all_cards = {}
            for f in files:
                for c in json.loads(f.read_text(encoding="utf-8"))["karten"]:
                    all_cards[c["id"]] = c

            self.assertNotIn("anki:io-guid", all_cards)
            self.assertIn("Image Occlusion", stderr.getvalue())

            muskel = all_cards["anki:m-guid"]
            self.assertEqual(["c1", "c2", "c3", "c4"], [t["schluessel"] for t in muskel["teilfragen"]])
            self.assertIn("M. biceps brachii (Oberarm)", muskel["text"])
            self.assertIn("Innervation: {{c4::N. musculocutaneus}}", muskel["text"])
            self.assertEqual("Ankiphil", muskel["quelle"])
            self.assertEqual("2025-01", muskel["stand"])
            self.assertNotIn("amboss.com", muskel.get("notiz", ""))

            term = all_cards["anki:t-guid"]
            self.assertEqual("dexter\n{{c1::rechts}}", term["text"])
            self.assertIn("lat. | Gegenteil: sinister", term["notiz"])

    def test_dellas_pharma_single_deck_topic_from_tag_delete_filter_and_chunking(self):
        models = {
            "20": {
                "id": 20,
                "name": "Zankiphil - Cloze - DellasPharma",
                "type": 1,
                "flds": [
                    {"name": "Text"},
                    {"name": "Extra"},
                    {"name": "AMBOSS-Link"},
                    {"name": "Source"},
                    {"name": "Date-Stamp"},
                ],
            }
        }
        decks = {"1": {"id": 1, "name": "Dellas_x_Amboss - Pharmakologie"}}
        tag = "#Pharmakologie_Dellas_x_AMBOSS_v0.81::#DELLAS-Kapitel::02-Vegetatives_Nervensystem::Sympatholytika"
        db = build_anki_sqlite(
            models=models,
            decks=decks,
            notes=[
                (1, "p1", 20, tag, "Wirkstoff A: {{c1::Metoprolol}}\x1fBetablocker\x1fhttps://amboss\x1fDellas\x1f2025-04"),
                (2, "p2", 20, tag, "Wirkstoff B: {{c1::Bisoprolol}}\x1fBetablocker\x1fhttps://amboss\x1fDellas\x1f2025-04"),
                (3, "p3", 20, tag, "Wirkstoff C: {{c1::Carvedilol}}\x1fBetablocker\x1fhttps://amboss\x1fDellas\x1f2025-04"),
                (4, "p-del", 20, "#Pharmakologie_Dellas_x_AMBOSS_v0.81::!Delete", "Alt {{c1::x}}\x1f\x1f\x1f\x1f"),
            ],
            cards=[(1, 1, 1, 0), (2, 2, 1, 0), (3, 3, 1, 0), (4, 4, 1, 0)],
        )
        apkg = build_apkg({"collection.anki21": db})
        with tempfile.TemporaryDirectory() as tmp:
            src = pathlib.Path(tmp) / "pharma.apkg"
            out_dir = pathlib.Path(tmp) / "out"
            src.write_bytes(apkg)
            stdout = io.StringIO()
            stderr = io.StringIO()
            code = anki_to_lerndatei.main(
                [str(src), "--output-dir", str(out_dir), "--preset", "medizin", "--max-cards-per-file", "2"],
                stdout=stdout,
                stderr=stderr,
            )
            self.assertEqual(0, code, stderr.getvalue())
            files = sorted(out_dir.glob("*.json"))
            self.assertEqual(2, len(files))  # 3 Karten -> 2 + 1 aufgeteilt
            c1 = json.loads(files[0].read_text(encoding="utf-8"))["karten"]
            c2 = json.loads(files[1].read_text(encoding="utf-8"))["karten"]
            self.assertEqual(2, len(c1))
            self.assertEqual(1, len(c2))
            self.assertEqual("02-Vegetatives Nervensystem – Sympatholytika", c1[0]["thema"])
            self.assertEqual("Dellas", c1[0]["quelle"])
            self.assertEqual("2025-04", c1[0]["stand"])


if __name__ == "__main__":
    unittest.main()

#!/usr/bin/env python3
"""Deterministischer Anki-.apkg-zu-Lerndatei-Konverter für EmilysHub (#201).

Liest Anki-.apkg-Archive rein mit der Python-Standardbibliothek (ZIP + SQLite),
bildet jede Notiz über ihre unveränderliche Anki-GUID ('anki:<guid>') stabil ab,
übernimmt Cloze-Syntax 1:1 und bewahrt stabile Teilfragen-Schlüssel über Updates.
"""

from __future__ import annotations

import argparse
import html
import io
import json
import pathlib
import posixpath
import re
import sqlite3
import sys
import tempfile
import zipfile
from typing import Any, TextIO

try:
    from . import schema
except ImportError:
    import schema  # type: ignore[no-redef]

MAX_ARCHIVE_BYTES = 100 * 1024 * 1024  # 100 MB komprimiertes .apkg
MAX_UNCOMPRESSED_DB_BYTES = 100 * 1024 * 1024  # 100 MB entpackte SQLite-Datenbank
MAX_ZIP_ENTRIES = 10_000
_READ_CHUNK = 64 * 1024

_BLOCK_BREAK_RE = re.compile(r"(?i)<(?:br\s*/?|/p|/div|/li|/tr)>")
_OPEN_BLOCK_RE = re.compile(r"(?i)<(?:div|p|li)[^>]*>")
_HTML_TAG_RE = re.compile(r"<[^>]+>")


def _clean_anki_html(raw: str) -> str:
    """Entfernt Anki-HTML-Formatierung, bewahrt jedoch Text und {{cN::...}}-Syntax 1:1."""
    if "<" not in raw and "&" not in raw:
        return raw.strip()
    text = _BLOCK_BREAK_RE.sub("\n", raw)
    text = _OPEN_BLOCK_RE.sub("\n", text)
    text = _HTML_TAG_RE.sub("", text)
    text = html.unescape(text).replace("\xa0", " ")
    lines = [line.rstrip() for line in text.splitlines()]
    # Mehrfache Leerzeilen aus verschachtelten <div>-Tags auf eine reduzieren
    collapsed: list[str] = []
    for line in lines:
        if line or (collapsed and collapsed[-1]):
            collapsed.append(line)
    return "\n".join(collapsed).strip()


def _validate_zip_member_name(name: str) -> None:
    if "\x00" in name:
        raise schema.ConversionError("Ungültiger ZIP-Eintrag: NUL-Byte im Dateinamen.")
    normalized = name.replace("\\", "/")
    if normalized.startswith("/") or re.match(r"^[A-Za-z]:", normalized):
        raise schema.ConversionError(f"Unsicherer ZIP-Pfad abgelehnt: '{name}'.")
    parts = posixpath.normpath(normalized).split("/")
    if any(part == ".." for part in parts) or ".." in normalized.split("/"):
        raise schema.ConversionError(f"Path-Traversal (Zip-Slip) im Archiv erkannt: '{name}'.")


def _extract_sqlite_bytes(
    apkg_bytes: bytes,
    *,
    max_archive_bytes: int = MAX_ARCHIVE_BYTES,
    max_db_bytes: int = MAX_UNCOMPRESSED_DB_BYTES,
    max_entries: int = MAX_ZIP_ENTRIES,
) -> bytes:
    if len(apkg_bytes) > max_archive_bytes:
        raise schema.ConversionError(
            f"Archiv überschreitet das Größenlimit von {max_archive_bytes} Bytes ({len(apkg_bytes)} Bytes)."
        )
    try:
        zf = zipfile.ZipFile(io.BytesIO(apkg_bytes), "r")
    except zipfile.BadZipFile as exc:
        raise schema.ConversionError(f"Datei ist kein gültiges .apkg-ZIP-Archiv: {exc}") from exc

    with zf:
        infos = zf.infolist()
        if len(infos) > max_entries:
            raise schema.ConversionError(
                f"Archiv enthält zu viele Einträge ({len(infos)}, maximal {max_entries})."
            )
        by_name: dict[str, zipfile.ZipInfo] = {}
        for info in infos:
            _validate_zip_member_name(info.filename)
            by_name[info.filename] = info

        chosen_name: str | None = None
        for candidate in ("collection.anki21", "collection.anki2"):
            if candidate in by_name:
                chosen_name = candidate
                break

        if chosen_name is None:
            if "collection.anki21b" in by_name:
                raise schema.ConversionError(
                    "Archiv enthält nur 'collection.anki21b' (Zstandard-komprimiert). "
                    "Bitte in Anki mit Option 'Ältere Anki-Versionen unterstützen' exportieren."
                )
            raise schema.ConversionError(
                "Keine Anki-Datenbank ('collection.anki21' oder 'collection.anki2') im Archiv gefunden."
            )

        info = by_name[chosen_name]
        if info.file_size > max_db_bytes:
            raise schema.ConversionError(
                f"Entpackte Datenbank '{chosen_name}' überschreitet das Limit von {max_db_bytes} Bytes."
            )

        out = bytearray()
        try:
            with zf.open(info, "r") as stream:
                while True:
                    chunk = stream.read(_READ_CHUNK)
                    if not chunk:
                        break
                    out.extend(chunk)
                    if len(out) > max_db_bytes:
                        raise schema.ConversionError(
                            f"Entpackte Datenbank '{chosen_name}' überschreitet das Limit von {max_db_bytes} Bytes."
                        )
        except (zipfile.BadZipFile, OSError, EOFError, RuntimeError) as exc:
            raise schema.ConversionError(f"Beschädigtes ZIP-Archiv beim Lesen von '{chosen_name}': {exc}") from exc

        return bytes(out)


def _read_anki_db(db_bytes: bytes) -> tuple[dict[str, Any], dict[str, Any], list[tuple[int, str, int, str, str]], dict[int, int]]:
    with tempfile.TemporaryDirectory() as tmp:
        db_path = pathlib.Path(tmp) / "collection.sqlite"
        db_path.write_bytes(db_bytes)
        try:
            conn = sqlite3.connect(db_path)
            try:
                conn.execute("PRAGMA query_only = ON")
                col_row = conn.execute("SELECT models, decks FROM col LIMIT 1").fetchone()
                if col_row is None:
                    raise schema.ConversionError("Anki-Datenbank enthält keine Metadaten in Tabelle 'col'.")
                try:
                    models = json.loads(col_row[0]) if col_row[0] else {}
                    decks = json.loads(col_row[1]) if col_row[1] else {}
                except json.JSONDecodeError as exc:
                    raise schema.ConversionError(f"Ungültiges JSON in Anki-Tabelle 'col': {exc}") from exc
                if not isinstance(models, dict) or not isinstance(decks, dict):
                    raise schema.ConversionError("Anki-Metadaten 'models'/'decks' haben ein ungültiges Format.")

                notes = conn.execute(
                    "SELECT id, guid, mid, tags, flds FROM notes ORDER BY guid ASC, id ASC"
                ).fetchall()
                card_rows = conn.execute(
                    "SELECT nid, did FROM cards ORDER BY nid ASC, ord ASC, id ASC"
                ).fetchall()
            finally:
                conn.close()
        except sqlite3.DatabaseError as exc:
            raise schema.ConversionError(f"Beschädigte oder ungültige Anki-SQLite-Datenbank: {exc}") from exc

    note_deck: dict[int, int] = {}
    for nid, did in card_rows:
        if nid not in note_deck:
            note_deck[nid] = did
    return models, decks, notes, note_deck


def convert_apkg_bytes(
    apkg_bytes: bytes,
    *,
    quelle: str = "",
    stand: str = "",
    anspruch: str = "",
    neu_einplanen: bool = False,
    include_deck_topic: bool = True,
    max_archive_bytes: int = MAX_ARCHIVE_BYTES,
    max_db_bytes: int = MAX_UNCOMPRESSED_DB_BYTES,
    max_entries: int = MAX_ZIP_ENTRIES,
) -> tuple[bytes, list[str]]:
    """Konvertiert Anki-.apkg-Bytes in Lerndatei-JSON-Bytes und gibt (json_bytes, warnungen) zurück."""
    db_bytes = _extract_sqlite_bytes(
        apkg_bytes,
        max_archive_bytes=max_archive_bytes,
        max_db_bytes=max_db_bytes,
        max_entries=max_entries,
    )
    models, decks, notes, note_deck = _read_anki_db(db_bytes)
    if not notes:
        raise schema.ConversionError("Anki-Archiv enthält keine Notizen.")

    warnings: list[str] = []
    if not schema.is_visible(quelle):
        warnings.append("Warnung: '--quelle' wurde nicht angegeben (Feld 'quelle' bleibt leer).")
    if not schema.is_visible(stand):
        warnings.append("Warnung: '--stand' wurde nicht angegeben (Feld 'stand' bleibt leer).")

    seen_ids: dict[str, str] = {}
    cards: list[dict[str, Any]] = []

    for note_id, guid, mid, tags_raw, flds_raw in notes:
        context = f"Anki-Notiz {note_id}"
        if not isinstance(guid, str) or not schema.is_visible(guid):
            raise schema.ConversionError(f"{context}: Notiz-GUID fehlt oder ist leer.")
        schema.check_no_nul(guid, context)
        card_id = schema.validate_card_id(f"anki:{guid}", context, seen_ids)
        context = f"Anki-Notiz {note_id} ({card_id})"

        schema.check_no_nul(flds_raw, f"{context} (flds)")
        schema.check_no_nul(tags_raw, f"{context} (tags)")
        fields = [_clean_anki_html(part) for part in flds_raw.split("\x1f")]

        model = models.get(str(mid), {})
        model_type = model.get("type", 0) if isinstance(model, dict) else 0
        primary = fields[0] if fields else ""
        has_cloze = bool(schema.parse_cloze_keys(primary))

        if model_type == 1 or has_cloze:
            text = primary
            extra_parts = [f for f in fields[1:] if schema.is_visible(f)]
            notiz = "\n\n".join(extra_parts)
        else:
            front = primary
            back = fields[1] if len(fields) > 1 else ""
            if not schema.is_visible(front) or not schema.is_visible(back):
                raise schema.ConversionError(
                    f"{context}: Basis-Notiz benötigt nicht-leere Vorder- und Rückseite."
                )
            if "{" in back or "}" in back:
                raise schema.ConversionError(
                    f"{context}: Rückseite einer Basis-Notiz enthält geschweifte Klammern '{{'/'}}' "
                    "und kann nicht eindeutig als Lückentext gekapselt werden."
                )
            text = f"{front}\n{{{{c1::{back}}}}}"
            extra_parts = [f for f in fields[2:] if schema.is_visible(f)]
            notiz = "\n\n".join(extra_parts)

        if not schema.is_visible(text):
            raise schema.ConversionError(f"{context}: Kartentext ist leer.")
        if len(text) > schema.TEXT_MAX:
            raise schema.ConversionError(
                f"{context}: Kartentext überschreitet {schema.TEXT_MAX} Zeichen ({len(text)})."
            )
        cloze_keys = schema.parse_cloze_keys(text)
        if not cloze_keys:
            raise schema.ConversionError(
                f"{context}: Cloze-Notiz enthält keine gültige Lücke (z. B. '{{{{c1::Antwort}}}}')."
            )

        thema = ""
        if include_deck_topic and note_id in note_deck:
            deck_info = decks.get(str(note_deck[note_id]), {})
            deck_name = deck_info.get("name", "") if isinstance(deck_info, dict) else ""
            if deck_name and deck_name.lower() != "default":
                thema = deck_name

        tags = [t for t in tags_raw.split() if t.strip()]
        # Per-card Quelle/Stand warnings suppressed because deck-level warning already emitted above
        card_warnings: list[str] = []
        meta = schema.validate_common_metadata(
            notiz=notiz,
            quelle=quelle,
            stand=stand,
            thema=thema,
            schlagwoerter=tags,
            anspruch=anspruch,
            neu_einplanen=neu_einplanen,
            context=context,
            warnings=card_warnings,
        )

        default_demand = meta.get("anspruch", "mittel")
        card: dict[str, Any] = {
            "id": card_id,
            "typ": "lueckentext",
            "text": text,
        }
        card.update(meta)
        card["teilfragen"] = [
            {"schluessel": key, "anspruch": default_demand}
            for key in cloze_keys
        ]
        cards.append(card)

    cards.sort(key=lambda c: c["id"])
    return schema.serialize_lerndatei(cards), warnings


def main(
    argv: list[str] | None = None,
    *,
    stdout: TextIO | None = None,
    stderr: TextIO | None = None,
) -> int:
    out_stream = stdout if stdout is not None else sys.stdout
    err_stream = stderr if stderr is not None else sys.stderr

    parser = argparse.ArgumentParser(
        prog="anki_to_lerndatei.py",
        description="Wandelt Anki-.apkg-Archive deterministisch in eine EmilysHub-Lerndatei (JSON) um.",
    )
    parser.add_argument("input", type=pathlib.Path, help="Pfad zum Anki-.apkg-Archiv")
    parser.add_argument("-o", "--output", type=pathlib.Path, required=True, help="Zielpfad der JSON-Lerndatei")
    parser.add_argument("--quelle", default="", help="Quellenangabe für alle Karten (empfohlen)")
    parser.add_argument("--stand", default="", help="Stand/Datum der Quelle, z. B. '2025-02' (empfohlen)")
    parser.add_argument("--anspruch", default="", help="Standard-Anspruch: leicht, mittel, schwer")
    parser.add_argument(
        "--neu-einplanen",
        action="store_true",
        help="Markiert Karten in der Lerndatei mit 'neu_einplanen': true",
    )
    parser.add_argument(
        "--kein-deck-thema",
        action="store_true",
        help="Anki-Decknamen nicht als Feld 'thema' übernehmen",
    )
    try:
        args = parser.parse_args(argv)
    except SystemExit as exc:
        return int(exc.code) if isinstance(exc.code, int) else 2

    try:
        raw_bytes = args.input.read_bytes()
        json_bytes, warnings = convert_apkg_bytes(
            raw_bytes,
            quelle=args.quelle,
            stand=args.stand,
            anspruch=args.anspruch,
            neu_einplanen=args.neu_einplanen,
            include_deck_topic=not args.kein_deck_thema,
        )
        args.output.write_bytes(json_bytes)
    except OSError as exc:
        err_stream.write(f"Fehler beim Dateizugriff: {exc}\n")
        return 1
    except schema.ConversionError as exc:
        err_stream.write(f"Fehler: {exc}\n")
        return 1

    for warning in warnings:
        err_stream.write(f"{warning}\n")
    out_stream.write(f"OK: {args.output} geschrieben.\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

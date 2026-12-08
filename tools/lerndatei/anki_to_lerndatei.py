#!/usr/bin/env python3
"""Deterministischer Anki-.apkg-zu-Lerndatei-Konverter für EmilysHub (#201).

Liest Anki-.apkg-Archive rein mit der Python-Standardbibliothek (ZIP + SQLite),
bildet jede Notiz über ihre unveränderliche Anki-GUID ('anki:<guid>') stabil ab,
übernimmt Cloze-Syntax 1:1 und bewahrt stabile Teilfragen-Schlüssel über Updates.

Unterstützt neben generischen Decks auch ein '--preset medizin' (für Ankizin,
Ankiphil und Dellas x AMBOSS Pharmakologie) mit Streaming-Archivzugriff,
Deck-/Tag-Filtern, Fach-Aufteilung, strukturierter Feldzuordnung (ohne AMBOSS-/
via-medici-Links) und kompakter Tag-Normalisierung.
"""

from __future__ import annotations

import argparse
import collections
import html
import io
import json
import pathlib
import posixpath
import re
import sqlite3
import sys
import tempfile
import unicodedata
import zipfile
from dataclasses import dataclass, field
from typing import Any, BinaryIO, TextIO

try:
    from . import schema
except ImportError:
    import schema  # type: ignore[no-redef]

MAX_ARCHIVE_BYTES = 100 * 1024 * 1024  # 100 MB komprimiertes .apkg (Standard)
MAX_UNCOMPRESSED_DB_BYTES = 100 * 1024 * 1024  # 100 MB entpackte SQLite-Datenbank (Standard)
MAX_ZIP_ENTRIES = 10_000

MEDIZIN_MAX_ARCHIVE_BYTES = 2 * 1024 * 1024 * 1024  # 2 GB für große Medien-Decks wie Ankizin
MEDIZIN_MAX_DB_BYTES = 500 * 1024 * 1024  # 500 MB entpackte SQLite-Datenbank
MEDIZIN_MAX_ZIP_ENTRIES = 50_000

_READ_CHUNK = 64 * 1024

_STYLE_SCRIPT_RE = re.compile(r"(?is)<(?:style|script)[^>]*>.*?</(?:style|script)>")
_CELL_BREAK_RE = re.compile(r"(?i)</t[dh]>")
_BLOCK_BREAK_RE = re.compile(r"(?i)<(?:br\s*/?|/p|/div|/li|/tr|/h[1-6])>")
_OPEN_BLOCK_RE = re.compile(r"(?i)<(?:div|p|li|h[1-6])[^>]*>")
_HTML_TAG_RE = re.compile(r"<[^>]+>")
_IMAGE_OCCLUSION_CLOZE_RE = re.compile(r"(?i)\{\{c\d+::image-occlusion:")

# Feldnamen-Zuordnung für deutsche Medizin-Decks (Ankizin, Ankiphil, Dellas Pharma)
_MEDIZIN_SOURCE_FIELDS = ("quelle", "source")
_MEDIZIN_EDITION_FIELDS = ("datum", "date stamp", "date-stamp")
_MEDIZIN_NOTE_FIELDS: tuple[tuple[str, str], ...] = (
    ("extra", ""),
    ("zusatzinfos", "Zusatzinfos"),
    ("definitionen", "Definitionen"),
    ("merksprüche", "Merksprüche"),
    ("klinik", "Klinik"),
    ("eigene notizen & bilder", "Eigene Notizen"),
    ("eigene prüfungsfragen", "Eigene Prüfungsfragen"),
    ("hammer", "Hammer"),
    ("bild", ""),
    ("image", ""),
)
_MEDIZIN_DROP_FIELDS = frozenset(
    {
        "amboss-link",
        "thieme via medici-link",
        "weitere links",
        "meditricks",
        "one by one",
        "note id",
        "ankihub_id",
        "scrollbares ct",
        "memes",
        "präparat",
    }
)
_MEDIZIN_DEFAULT_EXCLUDE_TAGS = (
    "!delete",
    "ankihub_deleted",
    "!ankizin_tutorial",
)
_MEDIZIN_DEFAULT_EXCLUDE_DECKS = (
    "Ankizin::!Wie_nutze_ich_das_Deck?",
    "Ankizin::#Add-ons",
)
_MEDIZIN_NOISE_TAG_SEGMENTS = frozenset(
    {
        "universitäten",
        "projekt_anki",
        "ankihub_subdeck",
        "new_cards",
        "z_credit",
        "meditricks",
        "missing_media",
        "image_occlusion",
        "lernpläne",
    }
)
_MEDIZIN_TOPIC_TAG_MARKERS = (
    "#dellas-kapitel",
    "#amboss-bibliothek",
    "#amboss",
    "#fächer",
    "#organsysteme",
)
_MAX_NORMALIZED_KEYWORDS = 10


@dataclass
class ConversionReport:
    """Statistik über konvertierte, gefilterte und übersprungene Notizen."""

    total_notes: int = 0
    exported_cards: int = 0
    filtered_out: int = 0
    skipped: dict[str, int] = field(default_factory=collections.Counter)
    warnings: list[str] = field(default_factory=list)


def _clean_anki_html(raw: str) -> str:
    """Entfernt Anki-HTML-Formatierung, bewahrt Text, Tabellen-Spalten und {{cN::...}}-Syntax."""
    if "<" not in raw and "&" not in raw:
        return raw.strip()
    text = _STYLE_SCRIPT_RE.sub("", raw)
    text = _CELL_BREAK_RE.sub(" | ", text)
    text = _BLOCK_BREAK_RE.sub("\n", text)
    text = _OPEN_BLOCK_RE.sub("\n", text)
    text = _HTML_TAG_RE.sub("", text)
    text = html.unescape(text).replace("\xa0", " ")
    lines: list[str] = []
    for raw_line in text.splitlines():
        line = re.sub(r"\s*\|\s*$", "", raw_line).rstrip()
        lines.append(line)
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


def _extract_sqlite_from_zipfile(
    zf: zipfile.ZipFile,
    *,
    max_db_bytes: int = MAX_UNCOMPRESSED_DB_BYTES,
    max_entries: int = MAX_ZIP_ENTRIES,
) -> bytes:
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


def _extract_sqlite_bytes(
    apkg_source: bytes | pathlib.Path | BinaryIO,
    *,
    max_archive_bytes: int = MAX_ARCHIVE_BYTES,
    max_db_bytes: int = MAX_UNCOMPRESSED_DB_BYTES,
    max_entries: int = MAX_ZIP_ENTRIES,
) -> bytes:
    if isinstance(apkg_source, pathlib.Path):
        size = apkg_source.stat().st_size
        if size > max_archive_bytes:
            raise schema.ConversionError(
                f"Archiv überschreitet das Größenlimit von {max_archive_bytes} Bytes ({size} Bytes)."
            )
        try:
            zf = zipfile.ZipFile(apkg_source, "r")
        except zipfile.BadZipFile as exc:
            raise schema.ConversionError(f"Datei ist kein gültiges .apkg-ZIP-Archiv: {exc}") from exc
    elif isinstance(apkg_source, (bytes, bytearray)):
        if len(apkg_source) > max_archive_bytes:
            raise schema.ConversionError(
                f"Archiv überschreitet das Größenlimit von {max_archive_bytes} Bytes ({len(apkg_source)} Bytes)."
            )
        try:
            zf = zipfile.ZipFile(io.BytesIO(apkg_source), "r")
        except zipfile.BadZipFile as exc:
            raise schema.ConversionError(f"Datei ist kein gültiges .apkg-ZIP-Archiv: {exc}") from exc
    else:
        try:
            zf = zipfile.ZipFile(apkg_source, "r")
        except zipfile.BadZipFile as exc:
            raise schema.ConversionError(f"Datei ist kein gültiges .apkg-ZIP-Archiv: {exc}") from exc

    with zf:
        return _extract_sqlite_from_zipfile(zf, max_db_bytes=max_db_bytes, max_entries=max_entries)


def _read_anki_db(
    db_bytes: bytes,
) -> tuple[dict[str, Any], dict[str, Any], list[tuple[int, str, int, str, str]], dict[int, int]]:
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


def _clean_tag_segment(segment: str) -> str:
    cleaned = segment.lstrip("#!§$").replace("_", " ").strip()
    cleaned = schema.single_line(cleaned)
    if len(cleaned) > schema.KEYWORD_MAX:
        cleaned = cleaned[: schema.KEYWORD_MAX - 1].rstrip() + "…"
    return cleaned


def _normalize_hierarchical_tags(raw_tags: list[str]) -> list[str]:
    """Wandelt tief verschachtelte Anki-Tags (::) in kompakte Schlagwörter ≤ 80 Zeichen um."""
    seen: set[str] = set()
    result: list[str] = []
    for raw in raw_tags:
        parts = [p for p in raw.split("::") if p.strip()]
        if not parts:
            continue
        low_segments = {p.lstrip("#!§$").lower() for p in parts}
        if low_segments & _MEDIZIN_NOISE_TAG_SEGMENTS:
            continue
        # Root-Versions-Tag allein (z. B. "#Ankizin_v5") überspringen
        if len(parts) == 1 and re.match(r"^[#!§$]?[a-z0-9_.-]+v\d", parts[0], re.I):
            continue
        candidate = _clean_tag_segment(parts[-1])
        if not candidate or not schema.is_visible(candidate):
            continue
        comp = schema.comparable(candidate)
        if comp not in seen:
            seen.add(comp)
            result.append(candidate)
            if len(result) >= _MAX_NORMALIZED_KEYWORDS:
                break
    return result


def _extract_topic_from_tags(raw_tags: list[str]) -> str:
    """Leitet ein lesbares Thema (≤ 200 Zeichen) aus Kapitel-Tags (Dellas/AMBOSS/Fächer) ab."""
    for marker in _MEDIZIN_TOPIC_TAG_MARKERS:
        for raw in raw_tags:
            parts = [p for p in raw.split("::") if p.strip()]
            low_parts = [p.lower() for p in parts]
            if marker not in low_parts:
                continue
            idx = low_parts.index(marker)
            tail = [p.lstrip("#!§$").replace("_", " ").strip() for p in parts[idx + 1 :]]
            tail = [t for t in tail if t]
            if not tail:
                continue
            chosen = " – ".join(tail[-2:]) if len(tail) >= 2 else tail[-1]
            chosen = schema.single_line(chosen)
            if len(chosen) > schema.TOPIC_MAX:
                chosen = chosen[: schema.TOPIC_MAX - 1].rstrip() + "…"
            if schema.is_visible(chosen):
                return chosen
    return ""


def _deck_matches_prefix(deck_name: str, prefix: str) -> bool:
    d_low = deck_name.lower()
    p_low = prefix.strip().lower()
    if not p_low:
        return False
    return d_low == p_low or d_low.startswith(p_low + "::")


def _deck_group_key(deck_name: str, split_depth: int | None) -> str:
    """Bestimmt den Fach-/Gruppenschlüssel eines Decks für '--output-dir'."""
    if not deck_name or deck_name.lower() == "default":
        return "sonstiges"
    parts = [p.strip() for p in deck_name.split("::") if p.strip()]
    if not parts:
        return "sonstiges"
    if split_depth is not None and split_depth > 0:
        return "::".join(parts[:split_depth])
    # Auto-Tiefe für Ankizin (Ankizin::M2_M3_Klinik::<Fach> -> Tiefe 3) und Ankiphil (Ankiphil - Vorklinik::<Fach> -> Tiefe 2)
    if len(parts) >= 3 and parts[0].lower() == "ankizin":
        return "::".join(parts[:3])
    if len(parts) >= 2:
        return "::".join(parts[:2])
    return parts[0]


def _slugify_filename(name: str) -> str:
    normalized = unicodedata.normalize("NFKD", name)
    ascii_like = (
        normalized.replace("ä", "ae")
        .replace("ö", "oe")
        .replace("ü", "ue")
        .replace("Ä", "Ae")
        .replace("Ö", "Oe")
        .replace("Ü", "Ue")
        .replace("ß", "ss")
    )
    ascii_only = ascii_like.encode("ascii", "ignore").decode("ascii")
    slug = re.sub(r"[^A-Za-z0-9]+", "_", ascii_only).strip("_").lower()
    return slug[:100] or "deck"


def _field_map(model: dict[str, Any], fields: list[str]) -> dict[str, str]:
    flds_meta = model.get("flds", []) if isinstance(model, dict) else []
    mapping: dict[str, str] = {}
    for idx, value in enumerate(fields):
        if idx < len(flds_meta) and isinstance(flds_meta[idx], dict):
            name = str(flds_meta[idx].get("name", "")).strip().lower()
            if name:
                mapping[name] = value
    return mapping


def _is_image_occlusion_note(model_name: str, primary_text: str) -> bool:
    low_name = model_name.lower()
    if "occlusion" in low_name or "iocclusion" in low_name:
        return True
    if _IMAGE_OCCLUSION_CLOZE_RE.search(primary_text):
        return True
    return False


def _is_blickdiagnose_note(model_name: str, fmap: dict[str, str]) -> bool:
    low_name = model_name.lower()
    return "blickdiagnose" in low_name or "path-image" in fmap


def _is_muskeltrainer_note(model_name: str, fmap: dict[str, str]) -> bool:
    if "muskeltrainer" in model_name.lower():
        return True
    return "muskel" in fmap and all(k in fmap for k in ("ursprung", "ansatz", "funktion", "innervation"))


def _build_muskeltrainer_text(fmap: dict[str, str]) -> tuple[str, str | None]:
    """Baut aus einer Ankiphil-Muskeltrainer-Notiz eine Multi-Cloze-Karte (c1..c4)."""
    muskel = fmap.get("muskel", "").strip()
    titel = fmap.get("titel", "").strip()
    header = f"{muskel} ({titel})" if (muskel and titel and muskel.lower() != titel.lower()) else (muskel or titel)
    if not schema.is_visible(header):
        return "", "Muskeltrainer ohne Muskelnamen"

    lines = [header]
    cloze_idx = 1
    for label, key in (
        ("Ursprung", "ursprung"),
        ("Ansatz", "ansatz"),
        ("Funktion", "funktion"),
        ("Innervation", "innervation"),
    ):
        val = fmap.get(key, "").strip()
        if not schema.is_visible(val):
            continue
        if "{" in val or "}" in val:
            return "", "Muskeltrainer-Feld enthält geschweifte Klammern"
        lines.append(f"{label}: {{{{c{cloze_idx}::{val}}}}}")
        cloze_idx += 1

    if cloze_idx == 1:
        return "", "Muskeltrainer ohne Ursprung/Ansatz/Funktion/Innervation"
    return "\n".join(lines), None


def _build_medizin_note_text(fmap: dict[str, str], *, extra_drop: set[str]) -> str:
    sections: list[str] = []
    for key, heading in _MEDIZIN_NOTE_FIELDS:
        if key in extra_drop or key in _MEDIZIN_DROP_FIELDS:
            continue
        val = fmap.get(key, "").strip()
        if not schema.is_visible(val):
            continue
        if heading:
            sections.append(f"{heading}:\n{val}")
        else:
            sections.append(val)
    return "\n\n".join(sections)


def _extract_cards_from_db(
    models: dict[str, Any],
    decks: dict[str, Any],
    notes: list[tuple[int, str, int, str, str]],
    note_deck: dict[int, int],
    *,
    quelle: str = "",
    stand: str = "",
    anspruch: str = "",
    neu_einplanen: bool = False,
    include_deck_topic: bool = True,
    preset: str = "",
    include_decks: tuple[str, ...] = (),
    exclude_decks: tuple[str, ...] = (),
    include_tags: tuple[str, ...] = (),
    exclude_tags: tuple[str, ...] = (),
    normalize_tags: bool = False,
    skip_unsupported: bool = False,
    split_depth: int | None = None,
) -> tuple[list[tuple[str, dict[str, Any]]], ConversionReport]:
    is_medizin = preset.lower() in ("medizin", "ankizin", "ankiphil", "pharma")
    eff_normalize_tags = normalize_tags or is_medizin
    eff_skip_unsupported = skip_unsupported or is_medizin
    eff_exclude_decks = list(exclude_decks)
    eff_exclude_tags = [t.lower() for t in exclude_tags if t.strip()]
    eff_include_tags = [t.lower() for t in include_tags if t.strip()]

    if is_medizin:
        eff_exclude_decks.extend(_MEDIZIN_DEFAULT_EXCLUDE_DECKS)
        eff_exclude_tags.extend(_MEDIZIN_DEFAULT_EXCLUDE_TAGS)

    report = ConversionReport(total_notes=len(notes))
    if not is_medizin:
        if not schema.is_visible(quelle):
            report.warnings.append("Warnung: '--quelle' wurde nicht angegeben (Feld 'quelle' bleibt leer).")
        if not schema.is_visible(stand):
            report.warnings.append("Warnung: '--stand' wurde nicht angegeben (Feld 'stand' bleibt leer).")

    seen_ids: dict[str, str] = {}
    grouped_cards: list[tuple[str, dict[str, Any]]] = []
    any_missing_quelle = False
    any_missing_stand = False

    def handle_skip_or_raise(reason_key: str, error_msg: str) -> None:
        if eff_skip_unsupported:
            report.skipped[reason_key] += 1
            return
        raise schema.ConversionError(error_msg)

    for note_id, guid, mid, tags_raw, flds_raw in notes:
        context = f"Anki-Notiz {note_id}"
        if not isinstance(guid, str) or not schema.is_visible(guid):
            if eff_skip_unsupported:
                report.skipped["Fehlende GUID"] += 1
                continue
            raise schema.ConversionError(f"{context}: Notiz-GUID fehlt oder ist leer.")
        schema.check_no_nul(guid, context)
        schema.check_no_nul(flds_raw, f"{context} (flds)")
        schema.check_no_nul(tags_raw, f"{context} (tags)")

        deck_name = ""
        if note_id in note_deck:
            deck_info = decks.get(str(note_deck[note_id]), {})
            if isinstance(deck_info, dict):
                deck_name = str(deck_info.get("name", ""))

        # Deck-Filter anwenden
        if include_decks and not any(_deck_matches_prefix(deck_name, p) for p in include_decks):
            report.filtered_out += 1
            continue
        if eff_exclude_decks and any(_deck_matches_prefix(deck_name, p) for p in eff_exclude_decks):
            report.filtered_out += 1
            continue

        raw_tags = [t for t in tags_raw.split() if t.strip()]
        tags_lower = [t.lower() for t in raw_tags]

        # Tag-Filter anwenden
        if eff_exclude_tags and any(ex in tl for ex in eff_exclude_tags for tl in tags_lower):
            report.filtered_out += 1
            continue
        if eff_include_tags and not any(inc in tl for inc in eff_include_tags for tl in tags_lower):
            report.filtered_out += 1
            continue

        card_id = schema.validate_card_id(f"anki:{guid}", context, seen_ids)
        context = f"Anki-Notiz {note_id} ({card_id})"

        fields = [_clean_anki_html(part) for part in flds_raw.split("\x1f")]
        model = models.get(str(mid), {})
        model_name = str(model.get("name", "")) if isinstance(model, dict) else ""
        model_type = model.get("type", 0) if isinstance(model, dict) else 0
        fmap = _field_map(model, fields) if is_medizin else {}

        primary = fields[0] if fields else ""

        if is_medizin and _is_image_occlusion_note(model_name, primary):
            handle_skip_or_raise(
                "Image Occlusion (benötigt Bildverdeckung/#215)",
                f"{context}: Image-Occlusion-Notiz kann nicht als reiner Text exportiert werden.",
            )
            continue

        if is_medizin and _is_blickdiagnose_note(model_name, fmap):
            handle_skip_or_raise(
                "Blickdiagnose (reine Bildkarte)",
                f"{context}: Blickdiagnose-Notiz benötigt Bildunterstützung.",
            )
            continue

        # Kartentext & Notiz bestimmen
        if is_medizin and _is_muskeltrainer_note(model_name, fmap):
            text, err = _build_muskeltrainer_text(fmap)
            if err is not None:
                handle_skip_or_raise(err, f"{context}: {err}")
                continue
            notiz = _build_medizin_note_text(fmap, extra_drop=set())
        elif model_type == 1 or bool(schema.parse_cloze_keys(primary)):
            text = fmap.get("text", primary) if (is_medizin and "text" in fmap) else primary
            if is_medizin and fmap:
                notiz = _build_medizin_note_text(fmap, extra_drop={"text"})
            else:
                extra_parts = [f for f in fields[1:] if schema.is_visible(f)]
                notiz = "\n\n".join(extra_parts)
        else:
            front = fmap.get("front", primary) if (is_medizin and "front" in fmap) else primary
            back = fmap.get("back", fields[1] if len(fields) > 1 else "") if (is_medizin and "back" in fmap) else (fields[1] if len(fields) > 1 else "")
            if not schema.is_visible(front) or not schema.is_visible(back):
                handle_skip_or_raise(
                    "Basis-Notiz mit leerer Vorder-/Rückseite",
                    f"{context}: Basis-Notiz benötigt nicht-leere Vorder- und Rückseite.",
                )
                continue
            if "{" in back or "}" in back:
                handle_skip_or_raise(
                    "Basis-Notiz mit geschweiften Klammern in Rückseite",
                    f"{context}: Rückseite einer Basis-Notiz enthält geschweifte Klammern '{{'/'}}' "
                    "und kann nicht eindeutig als Lückentext gekapselt werden.",
                )
                continue
            text = f"{front}\n{{{{c1::{back}}}}}"
            if is_medizin and fmap:
                notiz = _build_medizin_note_text(fmap, extra_drop={"front", "back"})
            else:
                extra_parts = [f for f in fields[2:] if schema.is_visible(f)]
                notiz = "\n\n".join(extra_parts)

        if not schema.is_visible(text):
            handle_skip_or_raise("Leerer Kartentext", f"{context}: Kartentext ist leer.")
            continue
        if len(text) > schema.TEXT_MAX:
            handle_skip_or_raise(
                f"Kartentext > {schema.TEXT_MAX} Zeichen",
                f"{context}: Kartentext überschreitet {schema.TEXT_MAX} Zeichen ({len(text)}).",
            )
            continue
        if len(notiz) > schema.NOTE_MAX:
            handle_skip_or_raise(
                f"Notiz > {schema.NOTE_MAX} Zeichen",
                f"{context}: 'notiz' überschreitet {schema.NOTE_MAX} Zeichen ({len(notiz)}).",
            )
            continue

        cloze_keys = schema.parse_cloze_keys(text)
        if not cloze_keys:
            handle_skip_or_raise(
                "Keine gültige Cloze-Lücke",
                f"{context}: Cloze-Notiz enthält keine gültige Lücke (z. B. '{{{{c1::Antwort}}}}').",
            )
            continue

        # Quelle & Stand im Medizin-Preset bevorzugt aus Kartenfeldern lesen
        card_quelle = quelle
        card_stand = stand
        if is_medizin and fmap:
            for src_key in _MEDIZIN_SOURCE_FIELDS:
                candidate = schema.single_line(fmap.get(src_key, ""))
                if schema.is_visible(candidate):
                    card_quelle = candidate[: schema.SOURCE_MAX]
                    break
            for ed_key in _MEDIZIN_EDITION_FIELDS:
                candidate = schema.single_line(fmap.get(ed_key, ""))
                if schema.is_visible(candidate):
                    card_stand = candidate[: schema.EDITION_MAX]
                    break
            if not schema.is_visible(card_quelle):
                any_missing_quelle = True
            if not schema.is_visible(card_stand):
                any_missing_stand = True

        # Thema bestimmen
        thema = ""
        if include_deck_topic:
            if is_medizin:
                deck_parts = [p.strip() for p in deck_name.split("::") if p.strip()]
                # Einzeldeck (z. B. Dellas Pharma) -> Thema aus Kapitel-Tag ableiten
                if len(deck_parts) <= 1:
                    thema = _extract_topic_from_tags(raw_tags)
                else:
                    # Unterdeck-Name ohne Root/Prüfungsebene lesbar aufbereiten
                    group_key = _deck_group_key(deck_name, split_depth)
                    group_parts = group_key.split("::")
                    sub_parts = deck_parts[len(group_parts) :]
                    if sub_parts:
                        thema = " – ".join(p.lstrip("!#$§").replace("_", " ").strip() for p in sub_parts)
                    else:
                        thema = _extract_topic_from_tags(raw_tags) or deck_parts[-1].replace("_", " ")
                thema = schema.single_line(thema)
                if len(thema) > schema.TOPIC_MAX:
                    thema = thema[: schema.TOPIC_MAX - 1].rstrip() + "…"
            elif deck_name and deck_name.lower() != "default":
                thema = deck_name

        tags = _normalize_hierarchical_tags(raw_tags) if eff_normalize_tags else raw_tags

        card_warnings: list[str] = []
        try:
            meta = schema.validate_common_metadata(
                notiz=notiz,
                quelle=card_quelle,
                stand=card_stand,
                thema=thema,
                schlagwoerter=tags,
                anspruch=anspruch,
                neu_einplanen=neu_einplanen,
                context=context,
                warnings=card_warnings,
            )
        except schema.ConversionError as exc:
            handle_skip_or_raise("Ungültige Metadaten", str(exc))
            continue

        default_demand = meta.get("anspruch", "mittel")
        card: dict[str, Any] = {
            "id": card_id,
            "typ": "lueckentext",
            "text": text,
        }
        card.update(meta)
        card["teilfragen"] = [{"schluessel": key, "anspruch": default_demand} for key in cloze_keys]
        group_key = _deck_group_key(deck_name, split_depth)
        grouped_cards.append((group_key, card))

    if is_medizin:
        if any_missing_quelle and not schema.is_visible(quelle):
            report.warnings.append(
                "Hinweis: Einige Karten haben kein Quelle-Feld (optional '--quelle' als Fallback angeben)."
            )
        if any_missing_stand and not schema.is_visible(stand):
            report.warnings.append(
                "Hinweis: Einige Karten haben kein Datum/Stand-Feld (optional '--stand' als Fallback angeben)."
            )

    report.exported_cards = len(grouped_cards)
    return grouped_cards, report


def _chunk_cards_to_lerndateien(
    cards: list[dict[str, Any]],
    *,
    max_cards: int = schema.MAX_CARDS,
    max_bytes: int = schema.MAX_BYTES,
) -> list[bytes]:
    """Teilt eine Kartenliste deterministisch in gültige Lerndateien (≤ max_cards, ≤ max_bytes)."""
    sorted_cards = sorted(cards, key=lambda c: c["id"])
    chunks: list[bytes] = []
    current: list[dict[str, Any]] = []
    # Schnelle Größenschätzung + exakte Prüfung bei Grenzannäherung
    estimated_bytes = 40

    def flush(batch: list[dict[str, Any]]) -> None:
        if not batch:
            return
        chunks.append(schema.serialize_lerndatei(batch))

    for card in sorted_cards:
        card_json_len = len(json.dumps(card, ensure_ascii=False, indent=2).encode("utf-8")) + 8
        would_exceed_count = len(current) >= max_cards
        would_exceed_bytes = bool(current) and (estimated_bytes + card_json_len > max_bytes - 4096)
        if would_exceed_count or would_exceed_bytes:
            # Exakte Prüfung vor dem Flush, falls Schätzung konservativ war
            flush(current)
            current = []
            estimated_bytes = 40
        current.append(card)
        estimated_bytes += card_json_len

    if current:
        try:
            flush(current)
        except schema.ConversionError:
            # Fallback: exakt halbieren falls geschätzter Puffer knapp überschritten wurde
            mid = len(current) // 2
            if mid == 0:
                raise
            chunks.extend(_chunk_cards_to_lerndateien(current[:mid], max_cards=max_cards, max_bytes=max_bytes))
            chunks.extend(_chunk_cards_to_lerndateien(current[mid:], max_cards=max_cards, max_bytes=max_bytes))
    return chunks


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
    preset: str = "",
    include_decks: tuple[str, ...] = (),
    exclude_decks: tuple[str, ...] = (),
    include_tags: tuple[str, ...] = (),
    exclude_tags: tuple[str, ...] = (),
    normalize_tags: bool = False,
    skip_unsupported: bool = False,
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

    grouped, report = _extract_cards_from_db(
        models,
        decks,
        notes,
        note_deck,
        quelle=quelle,
        stand=stand,
        anspruch=anspruch,
        neu_einplanen=neu_einplanen,
        include_deck_topic=include_deck_topic,
        preset=preset,
        include_decks=include_decks,
        exclude_decks=exclude_decks,
        include_tags=include_tags,
        exclude_tags=exclude_tags,
        normalize_tags=normalize_tags,
        skip_unsupported=skip_unsupported,
    )
    cards = [card for _, card in grouped]
    if not cards:
        raise schema.ConversionError("Keine exportierbaren Karten nach Filterung übrig.")
    cards.sort(key=lambda c: c["id"])
    return schema.serialize_lerndatei(cards), report.warnings


def export_apkg_to_directory(
    apkg_source: bytes | pathlib.Path,
    output_dir: pathlib.Path,
    *,
    quelle: str = "",
    stand: str = "",
    anspruch: str = "",
    neu_einplanen: bool = False,
    include_deck_topic: bool = True,
    max_archive_bytes: int = MEDIZIN_MAX_ARCHIVE_BYTES,
    max_db_bytes: int = MEDIZIN_MAX_DB_BYTES,
    max_entries: int = MEDIZIN_MAX_ZIP_ENTRIES,
    preset: str = "medizin",
    include_decks: tuple[str, ...] = (),
    exclude_decks: tuple[str, ...] = (),
    include_tags: tuple[str, ...] = (),
    exclude_tags: tuple[str, ...] = (),
    normalize_tags: bool = True,
    skip_unsupported: bool = True,
    split_depth: int | None = None,
    max_cards_per_file: int = schema.MAX_CARDS,
) -> tuple[list[tuple[pathlib.Path, int]], ConversionReport]:
    """Exportiert ein (auch sehr großes) .apkg nach Fächern/Unterdecks in gültige JSON-Dateien."""
    db_bytes = _extract_sqlite_bytes(
        apkg_source,
        max_archive_bytes=max_archive_bytes,
        max_db_bytes=max_db_bytes,
        max_entries=max_entries,
    )
    models, decks, notes, note_deck = _read_anki_db(db_bytes)
    if not notes:
        raise schema.ConversionError("Anki-Archiv enthält keine Notizen.")

    grouped, report = _extract_cards_from_db(
        models,
        decks,
        notes,
        note_deck,
        quelle=quelle,
        stand=stand,
        anspruch=anspruch,
        neu_einplanen=neu_einplanen,
        include_deck_topic=include_deck_topic,
        preset=preset,
        include_decks=include_decks,
        exclude_decks=exclude_decks,
        include_tags=include_tags,
        exclude_tags=exclude_tags,
        normalize_tags=normalize_tags,
        skip_unsupported=skip_unsupported,
        split_depth=split_depth,
    )
    if not grouped:
        raise schema.ConversionError("Keine exportierbaren Karten nach Filterung übrig.")

    by_group: dict[str, list[dict[str, Any]]] = collections.defaultdict(list)
    for group_key, card in grouped:
        by_group[group_key].append(card)

    output_dir.mkdir(parents=True, exist_ok=True)
    written: list[tuple[pathlib.Path, int]] = []
    used_stems: set[str] = set()

    for group_key in sorted(by_group):
        cards = by_group[group_key]
        base_stem = _slugify_filename(group_key)
        stem = base_stem
        suffix_num = 2
        while stem in used_stems:
            stem = f"{base_stem}_{suffix_num}"
            suffix_num += 1
        used_stems.add(stem)

        file_blobs = _chunk_cards_to_lerndateien(
            cards,
            max_cards=min(max_cards_per_file, schema.MAX_CARDS),
            max_bytes=schema.MAX_BYTES,
        )
        for idx, blob in enumerate(file_blobs, start=1):
            filename = f"{stem}.json" if len(file_blobs) == 1 else f"{stem}_teil{idx}.json"
            target = output_dir / filename
            target.write_bytes(blob)
            count = len(json.loads(blob.decode("utf-8"))["karten"])
            written.append((target, count))

    return written, report


def _format_skip_summary(report: ConversionReport) -> list[str]:
    lines: list[str] = []
    if report.filtered_out:
        lines.append(f"Gefiltert (Deck-/Tag-Filter): {report.filtered_out} Notizen")
    if report.skipped:
        total_skipped = sum(report.skipped.values())
        details = ", ".join(f"{cnt}× {reason}" for reason, cnt in sorted(report.skipped.items(), key=lambda x: -x[1]))
        lines.append(f"Übersprungen: {total_skipped} Notizen ({details})")
    return lines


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
        description="Wandelt Anki-.apkg-Archive deterministisch in EmilysHub-Lerndateien (JSON) um.",
    )
    parser.add_argument("input", type=pathlib.Path, help="Pfad zum Anki-.apkg-Archiv")
    target_group = parser.add_mutually_exclusive_group(required=True)
    target_group.add_argument("-o", "--output", type=pathlib.Path, help="Zielpfad einer einzelnen JSON-Lerndatei")
    target_group.add_argument(
        "--output-dir",
        type=pathlib.Path,
        help="Zielordner für automatische Aufteilung nach Fach/Unterdeck und 5000-Karten-/5-MB-Limit",
    )
    parser.add_argument(
        "--preset",
        choices=("medizin", "ankizin", "ankiphil", "pharma"),
        default="",
        help="Voreinstellung für Ankizin, Ankiphil & Dellas Pharma (Feldmapping ohne Links, Tag-Normalisierung, !DELETE-Filter, höhere Archivlimits)",
    )
    parser.add_argument("--quelle", default="", help="Quellenangabe für alle Karten (oder Fallback im Medizin-Preset)")
    parser.add_argument("--stand", default="", help="Stand/Datum der Quelle, z. B. '2025-02' (oder Fallback)")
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
    parser.add_argument(
        "--deck",
        action="append",
        default=[],
        help="Nur Karten aus diesem Deck/Unterdeck exportieren (mehrfach angebbar)",
    )
    parser.add_argument(
        "--exclude-deck",
        action="append",
        default=[],
        help="Dieses Deck/Unterdeck ausschließen (mehrfach angebbar)",
    )
    parser.add_argument(
        "--include-tag",
        action="append",
        default=[],
        help="Nur Karten einschließen, deren Tags diesen Teilstring enthalten (ODER-verknüpft, mehrfach angebbar)",
    )
    parser.add_argument(
        "--exclude-tag",
        action="append",
        default=[],
        help="Karten ausschließen, deren Tags diesen Teilstring enthalten (mehrfach angebbar)",
    )
    parser.add_argument(
        "--normalize-tags",
        action="store_true",
        help="Hierarchische ::Tags auf kompakte Schlagwörter ≤ 80 Zeichen kürzen",
    )
    parser.add_argument(
        "--skip-unsupported",
        action="store_true",
        help="Inkompatible Notizen (z. B. Bildkarten/fehlende Lücken) überspringen statt abzubrechen",
    )
    parser.add_argument(
        "--split-depth",
        type=int,
        default=None,
        help="Deck-Tiefe für die Aufteilung bei '--output-dir' (Standard: automatisch nach Fach)",
    )
    parser.add_argument(
        "--max-cards-per-file",
        type=int,
        default=schema.MAX_CARDS,
        help=f"Maximale Kartenanzahl pro Datei bei '--output-dir' (Standard: {schema.MAX_CARDS})",
    )
    parser.add_argument(
        "--max-archive-mb",
        type=int,
        default=None,
        help="Maximale .apkg-Größe in MB (Standard: 100 MB, im Medizin-Preset 2048 MB)",
    )
    parser.add_argument(
        "--max-db-mb",
        type=int,
        default=None,
        help="Maximale entpackte SQLite-Größe in MB (Standard: 100 MB, im Medizin-Preset 500 MB)",
    )
    parser.add_argument(
        "--max-zip-entries",
        type=int,
        default=None,
        help="Maximale ZIP-Einträge (Standard: 10000, im Medizin-Preset 50000)",
    )
    try:
        args = parser.parse_args(argv)
    except SystemExit as exc:
        return int(exc.code) if isinstance(exc.code, int) else 2

    is_medizin = bool(args.preset)
    max_archive_bytes = (
        args.max_archive_mb * 1024 * 1024
        if args.max_archive_mb is not None
        else (MEDIZIN_MAX_ARCHIVE_BYTES if is_medizin else MAX_ARCHIVE_BYTES)
    )
    max_db_bytes = (
        args.max_db_mb * 1024 * 1024
        if args.max_db_mb is not None
        else (MEDIZIN_MAX_DB_BYTES if is_medizin else MAX_UNCOMPRESSED_DB_BYTES)
    )
    max_entries = (
        args.max_zip_entries
        if args.max_zip_entries is not None
        else (MEDIZIN_MAX_ZIP_ENTRIES if is_medizin else MAX_ZIP_ENTRIES)
    )

    try:
        if args.output_dir is not None:
            written, report = export_apkg_to_directory(
                args.input,
                args.output_dir,
                quelle=args.quelle,
                stand=args.stand,
                anspruch=args.anspruch,
                neu_einplanen=args.neu_einplanen,
                include_deck_topic=not args.kein_deck_thema,
                max_archive_bytes=max_archive_bytes,
                max_db_bytes=max_db_bytes,
                max_entries=max_entries,
                preset=args.preset,
                include_decks=tuple(args.deck),
                exclude_decks=tuple(args.exclude_deck),
                include_tags=tuple(args.include_tag),
                exclude_tags=tuple(args.exclude_tag),
                normalize_tags=args.normalize_tags,
                skip_unsupported=args.skip_unsupported,
                split_depth=args.split_depth,
                max_cards_per_file=args.max_cards_per_file,
            )
            for warning in report.warnings:
                err_stream.write(f"{warning}\n")
            for summary_line in _format_skip_summary(report):
                err_stream.write(f"{summary_line}\n")
            out_stream.write(
                f"OK: {len(written)} Lerndatei(en) mit insgesamt {report.exported_cards} Karten in {args.output_dir} geschrieben:\n"
            )
            for path, count in written:
                out_stream.write(f"  - {path.name}: {count} Karten\n")
            return 0

        db_bytes = _extract_sqlite_bytes(
            args.input,
            max_archive_bytes=max_archive_bytes,
            max_db_bytes=max_db_bytes,
            max_entries=max_entries,
        )
        models, decks, notes, note_deck = _read_anki_db(db_bytes)
        if not notes:
            raise schema.ConversionError("Anki-Archiv enthält keine Notizen.")
        grouped, report = _extract_cards_from_db(
            models,
            decks,
            notes,
            note_deck,
            quelle=args.quelle,
            stand=args.stand,
            anspruch=args.anspruch,
            neu_einplanen=args.neu_einplanen,
            include_deck_topic=not args.kein_deck_thema,
            preset=args.preset,
            include_decks=tuple(args.deck),
            exclude_decks=tuple(args.exclude_deck),
            include_tags=tuple(args.include_tag),
            exclude_tags=tuple(args.exclude_tag),
            normalize_tags=args.normalize_tags,
            skip_unsupported=args.skip_unsupported,
        )
        cards = [card for _, card in grouped]
        if not cards:
            raise schema.ConversionError("Keine exportierbaren Karten nach Filterung übrig.")
        cards.sort(key=lambda c: c["id"])
        json_bytes = schema.serialize_lerndatei(cards)
        args.output.write_bytes(json_bytes)
    except OSError as exc:
        err_stream.write(f"Fehler beim Dateizugriff: {exc}\n")
        return 1
    except schema.ConversionError as exc:
        err_stream.write(f"Fehler: {exc}\n")
        return 1

    for warning in report.warnings:
        err_stream.write(f"{warning}\n")
    for summary_line in _format_skip_summary(report):
        err_stream.write(f"{summary_line}\n")
    out_stream.write(f"OK: {args.output} geschrieben ({report.exported_cards} Karten).\n")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())

#!/usr/bin/env python3
"""Deterministischer CSV/TSV-zu-Lerndatei-Konverter für EmilysHub (#201).

Liest UTF-8-CSV/TSV-Dateien (z. B. aus LibreOffice Calc) ohne KI und ohne
inhaltliche Textänderung und schreibt eine schemageprüfte JSON-Lerndatei.
"""

from __future__ import annotations

import argparse
import csv
import io
import pathlib
import sys
from typing import Any, TextIO

try:
    from . import schema
except ImportError:
    import schema  # type: ignore[no-redef]

SUPPORTED_TYPES = frozenset({"lueckentext", "reihenfolge", "tabelle", "regelkreis", "screening"})

_TYPE_ALIASES = {
    "": "lueckentext",
    "lueckentext": "lueckentext",
    "lückentext": "lueckentext",
    "cloze": "lueckentext",
    "reihenfolge": "reihenfolge",
    "sequence": "reihenfolge",
    "tabelle": "tabelle",
    "table": "tabelle",
    "regelkreis": "regelkreis",
    "prediction": "regelkreis",
    "control_loop": "regelkreis",
    "screening": "screening",
}


def _detect_delimiter(sample: str, path: pathlib.Path | None = None, explicit: str | None = None) -> str:
    if explicit is not None:
        return "\t" if explicit == "\\t" else explicit
    if path is not None and path.suffix.lower() == ".tsv":
        return "\t"
    first_line = sample.splitlines()[0] if sample.splitlines() else sample
    counts = {sep: first_line.count(sep) for sep in ("\t", ";", ",")}
    best = max(counts, key=lambda sep: counts[sep])
    return best if counts[best] > 0 else ","


def _normalize_header(raw: str) -> str:
    return schema.single_line(raw).lower().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue")


def _split_list(raw: str, sep: str = ";") -> list[str]:
    if not raw.strip():
        return []
    return [part.strip() for part in raw.split(sep) if part.strip()]


def _parse_subquestion_overrides(raw: str, context: str) -> dict[str, str]:
    overrides: dict[str, str] = {}
    if not raw.strip():
        return overrides
    for entry in raw.split(";"):
        entry = entry.strip()
        if not entry:
            continue
        if ":" not in entry:
            raise schema.ConversionError(
                f"{context}: Ungültiges Teilfragen-Format '{entry}' (erwartet 'schluessel:anspruch')."
            )
        key_raw, demand_raw = entry.split(":", 1)
        key = schema.single_line(key_raw)
        if not schema.is_visible(key) or len(key) > schema.SUBQUESTION_KEY_MAX:
            raise schema.ConversionError(f"{context}: Ungültiger Teilfragen-Schlüssel '{key_raw}'.")
        overrides[key] = schema.parse_demand(demand_raw, f"{context} (teilfragen:{key})")
    return overrides


def _build_cloze_card(row: dict[str, str], card_id: str, meta: dict[str, Any], context: str) -> dict[str, Any]:
    text = row.get("text", "")
    schema.check_no_nul(text, f"{context} (text)")
    if not schema.is_visible(text):
        raise schema.ConversionError(f"{context}: Pflichtfeld 'text' fehlt oder ist leer.")
    if len(text) > schema.TEXT_MAX:
        raise schema.ConversionError(
            f"{context}: 'text' überschreitet {schema.TEXT_MAX} Zeichen ({len(text)})."
        )
    cloze_keys = schema.parse_cloze_keys(text)
    if not cloze_keys:
        raise schema.ConversionError(
            f"{context}: Lückentext enthält keine gültige Lücke (z. B. '{{{{c1::Antwort}}}}')."
        )

    overrides = _parse_subquestion_overrides(row.get("teilfragen", ""), context)
    default_demand = meta.get("anspruch", "mittel")
    teilfragen = [
        {"schluessel": key, "anspruch": overrides.get(key, default_demand)}
        for key in cloze_keys
    ]

    card: dict[str, Any] = {
        "id": card_id,
        "typ": "lueckentext",
        "text": text,
    }
    card.update(meta)
    card["teilfragen"] = teilfragen
    return card


_TABLE_MODES = frozenset({"zeilenweise", "zellenweise"})
_PHASES = frozenset({"DR", "RR", "SS"})
_DIRECTIONS = frozenset({"↑", "↓", "=", "unbestimmt"})
_TRIAGE_LEVELS = frozenset({"notfall", "red_flag", "kein_red_flag"})


def _check_field_len(value: str, field_name: str, context: str, limit: int = schema.TEXT_MAX) -> None:
    schema.check_no_nul(value, f"{context} ({field_name})")
    if len(value) > limit:
        raise schema.ConversionError(
            f"{context}: '{field_name}' überschreitet {limit} Zeichen ({len(value)})."
        )


def _split_pipe_or_lines(raw: str) -> list[str]:
    if "|" in raw:
        parts = raw.split("|")
    else:
        parts = raw.splitlines()
    return [p.strip() for p in parts if p.strip()]


def _build_reihenfolge_card(row: dict[str, str], card_id: str, meta: dict[str, Any], context: str) -> dict[str, Any]:
    raw_steps = row.get("schritte", "")
    _check_field_len(raw_steps, "schritte", context)
    steps = _split_pipe_or_lines(raw_steps)
    if len(steps) < 2:
        raise schema.ConversionError(
            f"{context}: Reihenfolge benötigt mindestens 2 Schritte in 'schritte' (getrennt durch '|')."
        )
    text = row.get("text", "")
    _check_field_len(text, "text", context)

    card: dict[str, Any] = {"id": card_id, "typ": "reihenfolge"}
    if schema.is_visible(text):
        card["text"] = text
    card["schritte"] = steps
    card.update(meta)
    return card


def _build_tabelle_card(row: dict[str, str], card_id: str, meta: dict[str, Any], context: str) -> dict[str, Any]:
    raw_modus = schema.single_line(row.get("modus", "")).lower() or "zeilenweise"
    if raw_modus not in _TABLE_MODES:
        raise schema.ConversionError(
            f"{context}: Ungültiger Tabellen-Modus '{row.get('modus', '')}' (erlaubt: zeilenweise, zellenweise)."
        )
    raw_cols = row.get("spalten", "")
    _check_field_len(raw_cols, "spalten", context)
    columns = [c.strip() for c in raw_cols.split("|") if c.strip()]
    if len(columns) < 2:
        raise schema.ConversionError(f"{context}: Tabelle benötigt mindestens 2 Spalten in 'spalten'.")

    raw_rows = row.get("zeilen", "")
    _check_field_len(raw_rows, "zeilen", context)
    row_lines = [line for line in raw_rows.splitlines() if line.strip()]
    if not row_lines:
        raise schema.ConversionError(f"{context}: Tabelle benötigt mindestens eine Datenzeile in 'zeilen'.")

    rows: list[list[str]] = []
    for idx, line in enumerate(row_lines, start=1):
        cells = [cell.strip() for cell in line.split("|")]
        if len(cells) != len(columns):
            raise schema.ConversionError(
                f"{context}: Tabellenzeile {idx} hat {len(cells)} Zellen, erwartet {len(columns)}."
            )
        rows.append(cells)

    text = row.get("text", "")
    _check_field_len(text, "text", context)

    card: dict[str, Any] = {"id": card_id, "typ": "tabelle"}
    if schema.is_visible(text):
        card["text"] = text
    card["modus"] = raw_modus
    card["spalten"] = columns
    card["zeilen"] = rows
    card.update(meta)
    return card


def _build_regelkreis_card(row: dict[str, str], card_id: str, meta: dict[str, Any], context: str) -> dict[str, Any]:
    raw_nodes = row.get("knoten", "")
    _check_field_len(raw_nodes, "knoten", context)
    nodes = [n.strip() for n in raw_nodes.split("|") if n.strip()]
    if len(nodes) < 2:
        raise schema.ConversionError(f"{context}: Regelkreis benötigt mindestens 2 Knoten in 'knoten'.")

    raw_edges = row.get("pfeile", "")
    _check_field_len(raw_edges, "pfeile", context)
    edges: list[dict[str, str]] = []
    for part in [p.strip() for p in raw_edges.split("|") if p.strip()]:
        if "->" not in part:
            raise schema.ConversionError(
                f"{context}: Ungültiger Pfeil '{part}' (erwartet 'Von -> Nach (+)' oder 'Von -> Nach (-)')."
            )
        left, right = part.split("->", 1)
        von = left.strip()
        right = right.strip()
        if right.endswith("(+)") or right.endswith("(-)"):
            sign = right[-2]
            nach = right[:-3].strip()
        else:
            raise schema.ConversionError(
                f"{context}: Pfeil '{part}' benötigt Vorzeichen '(+)' oder '(-)'."
            )
        if not schema.is_visible(von) or not schema.is_visible(nach):
            raise schema.ConversionError(f"{context}: Pfeil '{part}' hat leeren Start- oder Zielknoten.")
        edges.append({"von": von, "nach": nach, "vorzeichen": sign})
    if not edges:
        raise schema.ConversionError(f"{context}: Regelkreis benötigt mindestens einen Pfeil in 'pfeile'.")

    stoergroesse = row.get("stoergroesse", "").strip()
    _check_field_len(stoergroesse, "stoergroesse", context)
    if not schema.is_visible(stoergroesse):
        raise schema.ConversionError(f"{context}: Pflichtfeld 'stoergroesse' fehlt.")

    phase = schema.single_line(row.get("phase", "")).upper()
    if phase not in _PHASES:
        raise schema.ConversionError(
            f"{context}: Ungültige Phase '{row.get('phase', '')}' (erlaubt: DR, RR, SS)."
        )

    raw_expected = row.get("erwartung", "")
    _check_field_len(raw_expected, "erwartung", context)
    expected: dict[str, str] = {}
    for entry in _split_list(raw_expected, ";"):
        if ":" not in entry:
            raise schema.ConversionError(
                f"{context}: Ungültige Erwartung '{entry}' (erwartet 'Knoten:↑|↓|=|unbestimmt')."
            )
        target, direction = entry.split(":", 1)
        target = target.strip()
        direction = direction.strip()
        if not schema.is_visible(target) or direction not in _DIRECTIONS:
            raise schema.ConversionError(
                f"{context}: Ungültige Richtung '{direction}' für '{target}' (erlaubt: ↑, ↓, =, unbestimmt)."
            )
        expected[target] = direction
    if not expected:
        raise schema.ConversionError(f"{context}: Regelkreis benötigt mindestens eine Erwartung in 'erwartung'.")

    text = row.get("text", "")
    _check_field_len(text, "text", context)

    card: dict[str, Any] = {"id": card_id, "typ": "regelkreis"}
    if schema.is_visible(text):
        card["text"] = text
    card["knoten"] = nodes
    card["pfeile"] = edges
    card["szenarien"] = [{"stoergroesse": stoergroesse, "phase": phase, "erwartung": expected}]
    card.update(meta)
    return card


def _build_screening_card(row: dict[str, str], card_id: str, meta: dict[str, Any], context: str) -> dict[str, Any]:
    triage = schema.single_line(row.get("triage", "")).lower()
    if triage not in _TRIAGE_LEVELS:
        raise schema.ConversionError(
            f"{context}: Ungültige Triage '{row.get('triage', '')}' (erlaubt: notfall, red_flag, kein_red_flag)."
        )
    leitsymptom = row.get("leitsymptom", "").strip()
    _check_field_len(leitsymptom, "leitsymptom", context)
    if not schema.is_visible(leitsymptom):
        raise schema.ConversionError(f"{context}: Pflichtfeld 'leitsymptom' fehlt.")

    raw_hints = row.get("hinweise", "")
    _check_field_len(raw_hints, "hinweise", context)
    hints = _split_pipe_or_lines(raw_hints)
    if not hints:
        raise schema.ConversionError(f"{context}: Pflichtfeld 'hinweise' benötigt mindestens einen Hinweis.")

    diagnose = row.get("diagnose", "").strip()
    _check_field_len(diagnose, "diagnose", context)
    if not schema.is_visible(diagnose):
        raise schema.ConversionError(f"{context}: Pflichtfeld 'diagnose' fehlt.")

    dd_raw = row.get("dd", "")
    _check_field_len(dd_raw, "dd", context)
    dd = _split_list(dd_raw.replace("|", ";"), ";")

    unterscheidung = row.get("unterscheidung", "").strip()
    _check_field_len(unterscheidung, "unterscheidung", context)

    card: dict[str, Any] = {
        "id": card_id,
        "typ": "screening",
        "triage": triage,
        "leitsymptom": leitsymptom,
        "hinweise": hints,
        "diagnose": diagnose,
    }
    if dd:
        card["dd"] = dd
    if schema.is_visible(unterscheidung):
        card["unterscheidung"] = unterscheidung
    card.update(meta)
    return card


def convert_csv_bytes(
    raw_bytes: bytes,
    *,
    source_path: pathlib.Path | None = None,
    delimiter: str | None = None,
) -> tuple[bytes, list[str]]:
    """Konvertiert UTF-8-CSV/TSV-Bytes in Lerndatei-JSON-Bytes und gibt (json_bytes, warnungen) zurück."""
    if len(raw_bytes) > schema.MAX_BYTES:
        raise schema.ConversionError(
            f"Eingabedatei überschreitet {schema.MAX_BYTES} Bytes ({len(raw_bytes)} Bytes)."
        )
    if b"\x00" in raw_bytes:
        raise schema.ConversionError("Eingabedatei enthält unzulässige NUL-Bytes.")
    try:
        decoded = raw_bytes.decode("utf-8-sig")
    except UnicodeDecodeError as exc:
        raise schema.ConversionError(f"Eingabedatei ist kein gültiges UTF-8: {exc}") from exc

    if not decoded.strip():
        raise schema.ConversionError("Eingabedatei ist leer.")

    sep = _detect_delimiter(decoded, path=source_path, explicit=delimiter)
    reader = csv.reader(io.StringIO(decoded, newline=""), delimiter=sep)
    try:
        raw_headers = next(reader)
    except StopIteration as exc:
        raise schema.ConversionError("Eingabedatei enthält keine Kopfzeile.") from exc

    headers = [_normalize_header(h) for h in raw_headers]
    if "id" not in headers:
        raise schema.ConversionError("Pflichtspalte 'id' fehlt in der Kopfzeile.")

    cards: list[dict[str, Any]] = []
    warnings: list[str] = []
    seen_ids: dict[str, str] = {}

    for row_num, raw_row in enumerate(reader, start=2):
        if not raw_row or all(not cell.strip() for cell in raw_row):
            continue
        if len(raw_row) > len(headers):
            raise schema.ConversionError(
                f"Zeile {row_num}: Mehr Spalten ({len(raw_row)}) als Kopfzeile ({len(headers)})."
            )
        row = {headers[i]: (raw_row[i] if i < len(raw_row) else "") for i in range(len(headers))}
        context = f"Zeile {row_num}"

        card_id = schema.validate_card_id(row.get("id", ""), context, seen_ids)
        context = f"Zeile {row_num} ({card_id})"

        raw_typ = schema.single_line(row.get("typ", "")).lower()
        if raw_typ not in _TYPE_ALIASES:
            raise schema.ConversionError(
                f"{context}: Unbekannter Kartentyp '{row.get('typ', '')}' "
                f"(erlaubt: {', '.join(sorted(SUPPORTED_TYPES))})."
            )
        typ = _TYPE_ALIASES[raw_typ]

        keywords_raw = row.get("schlagwoerter", "") or row.get("keywords", "")
        neu_einplanen = schema.parse_bool(row.get("neu_einplanen", ""), f"{context} (neu_einplanen)")
        meta = schema.validate_common_metadata(
            notiz=row.get("notiz", ""),
            quelle=row.get("quelle", ""),
            stand=row.get("stand", ""),
            thema=row.get("thema", ""),
            schlagwoerter=_split_list(keywords_raw, ";"),
            anspruch=row.get("anspruch", ""),
            neu_einplanen=neu_einplanen,
            context=context,
            warnings=warnings,
        )

        if typ == "lueckentext":
            cards.append(_build_cloze_card(row, card_id, meta, context))
        elif typ == "reihenfolge":
            cards.append(_build_reihenfolge_card(row, card_id, meta, context))
        elif typ == "tabelle":
            cards.append(_build_tabelle_card(row, card_id, meta, context))
        elif typ == "regelkreis":
            cards.append(_build_regelkreis_card(row, card_id, meta, context))
        elif typ == "screening":
            cards.append(_build_screening_card(row, card_id, meta, context))

    if not cards:
        raise schema.ConversionError("Eingabedatei enthält keine Kartenzeilen.")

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
        prog="csv_to_lerndatei.py",
        description="Wandelt UTF-8-CSV/TSV-Tabellen deterministisch in eine EmilysHub-Lerndatei (JSON) um.",
    )
    parser.add_argument("input", type=pathlib.Path, help="Pfad zur Eingabe-CSV oder -TSV (UTF-8)")
    parser.add_argument("-o", "--output", type=pathlib.Path, required=True, help="Zielpfad der JSON-Lerndatei")
    parser.add_argument(
        "-d", "--delimiter", default=None, help="Trennzeichen erzwingen (z. B. ',', ';', '\\t')"
    )
    try:
        args = parser.parse_args(argv)
    except SystemExit as exc:
        return int(exc.code) if isinstance(exc.code, int) else 2

    try:
        raw_bytes = args.input.read_bytes()
        json_bytes, warnings = convert_csv_bytes(
            raw_bytes, source_path=args.input, delimiter=args.delimiter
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

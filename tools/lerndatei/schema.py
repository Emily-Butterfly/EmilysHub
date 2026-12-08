"""Gemeinsame Schemaprüfung und JSON-Ausgabe für EmilysHub-Lerndateien (#200, #201).

Spiegelt exakt die Grenzen und Regeln aus LearningFile.kt, LearningEntities.kt,
ClozeText.kt und InputText.kt (SPEC §9) – rein mit der Python-Standardbibliothek.
"""

from __future__ import annotations

import json
import re
import unicodedata
from typing import Any

SCHEMA_VERSION = 1

MAX_BYTES = 5 * 1024 * 1024  # 5 MB
MAX_CARDS = 5_000
KEY_MAX = 200
TEXT_MAX = 10_000
NOTE_MAX = 10_000
SOURCE_MAX = 1_000
EDITION_MAX = 200
TOPIC_MAX = 200
KEYWORD_MAX = 80
SUBQUESTION_KEY_MAX = 64

_STRAY_CHARS = frozenset("\u200b\u2060\ufeff\u00ad")
_WHITESPACE_RE = re.compile(r"\s+")
CLOZE_RE = re.compile(r"\{\{(?:[cC]([1-9]\d*)::)?([^{}]+?)\}\}")

_DEMAND_MAP = {
    "": "mittel",
    "mittel": "mittel",
    "medium": "mittel",
    "leicht": "leicht",
    "easy": "leicht",
    "low": "leicht",
    "schwer": "schwer",
    "hard": "schwer",
    "high": "schwer",
}

_BOOL_TRUE = frozenset({"1", "true", "ja", "yes", "wahr"})
_BOOL_FALSE = frozenset({"", "0", "false", "nein", "no", "falsch"})


class ConversionError(Exception):
    """Klare, benutzerlesbare Fehlermeldung bei ungültigen oder manipulierten Eingaben."""


def is_format_char(ch: str) -> bool:
    return unicodedata.category(ch) == "Cf"


def is_visible(text: str) -> bool:
    return any(not ch.isspace() and not is_format_char(ch) for ch in text)


def single_line(text: str) -> str:
    cleaned = "".join(ch for ch in text if ch not in _STRAY_CHARS).strip()
    return unicodedata.normalize("NFC", _WHITESPACE_RE.sub(" ", cleaned))


def comparable(text: str) -> str:
    normalized = unicodedata.normalize("NFKC", text)
    return "".join(ch for ch in normalized if not is_format_char(ch)).lower()


def check_no_nul(text: str, context: str) -> None:
    if "\x00" in text:
        raise ConversionError(f"{context}: NUL-Byte im Text ist nicht zulässig.")


def parse_cloze_keys(raw: str) -> list[str]:
    """Extrahiert die stabilen Teilfragen-Schlüssel (z. B. ['c1', 'c2']) exakt wie ClozeText.kt."""
    matches = list(CLOZE_RE.finditer(raw))
    explicit_numbers = {int(m.group(1)) for m in matches if m.group(1) is not None}
    next_auto = 1

    def allocate_auto_key() -> str:
        nonlocal next_auto
        while next_auto in explicit_numbers:
            next_auto += 1
        key = f"c{next_auto}"
        next_auto += 1
        return key

    keys: list[str] = []
    seen: set[str] = set()
    for match in matches:
        body = match.group(2)
        sep = body.find("::")
        answer = (body[:sep] if sep >= 0 else body).strip()
        if not is_visible(answer):
            continue
        explicit = match.group(1)
        key = f"c{int(explicit)}" if explicit is not None else allocate_auto_key()
        if key not in seen:
            seen.add(key)
            keys.append(key)
    return keys


def parse_demand(raw: str, context: str) -> str:
    key = single_line(raw).lower()
    if key not in _DEMAND_MAP:
        raise ConversionError(
            f"{context}: Ungültiger Anspruch '{raw}' (erlaubt: leicht, mittel, schwer)."
        )
    return _DEMAND_MAP[key]


def parse_bool(raw: str, context: str) -> bool:
    key = single_line(raw).lower()
    if key in _BOOL_TRUE:
        return True
    if key in _BOOL_FALSE:
        return False
    raise ConversionError(
        f"{context}: Ungültiger Wahrheitswert '{raw}' (erlaubt: true/false, ja/nein, 1/0)."
    )


def parse_keywords(items: list[str], context: str) -> list[str]:
    seen: set[str] = set()
    result: list[str] = []
    for raw in items:
        check_no_nul(raw, context)
        cleaned = single_line(raw)
        if not cleaned:
            continue
        if not is_visible(cleaned):
            raise ConversionError(f"{context}: Schlagwort enthält keinen sichtbaren Text.")
        if len(cleaned) > KEYWORD_MAX:
            raise ConversionError(
                f"{context}: Schlagwort '{cleaned[:30]}…' überschreitet {KEYWORD_MAX} Zeichen."
            )
        comp = comparable(cleaned)
        if comp not in seen:
            seen.add(comp)
            result.append(cleaned)
    return result


def validate_card_id(raw_id: str, context: str, seen_ids: dict[str, str]) -> str:
    check_no_nul(raw_id, context)
    card_id = single_line(raw_id)
    if not is_visible(card_id):
        raise ConversionError(f"{context}: Pflichtfeld 'id' fehlt oder ist leer.")
    if len(card_id) > KEY_MAX:
        raise ConversionError(f"{context}: 'id' überschreitet {KEY_MAX} Zeichen.")
    comp = comparable(card_id)
    if comp in seen_ids:
        raise ConversionError(
            f"{context}: Doppelte id '{card_id}' (bereits verwendet in {seen_ids[comp]})."
        )
    seen_ids[comp] = context
    return card_id


def validate_common_metadata(
    *,
    notiz: str = "",
    quelle: str = "",
    stand: str = "",
    thema: str = "",
    schlagwoerter: list[str] | None = None,
    anspruch: str = "",
    neu_einplanen: bool = False,
    context: str,
    warnings: list[str],
) -> dict[str, Any]:
    for field_name, value in (("notiz", notiz), ("quelle", quelle), ("stand", stand), ("thema", thema)):
        check_no_nul(value, f"{context} ({field_name})")

    if len(notiz) > NOTE_MAX:
        raise ConversionError(f"{context}: 'notiz' überschreitet {NOTE_MAX} Zeichen ({len(notiz)}).")

    clean_quelle = single_line(quelle)
    if len(clean_quelle) > SOURCE_MAX:
        raise ConversionError(f"{context}: 'quelle' überschreitet {SOURCE_MAX} Zeichen ({len(clean_quelle)}).")
    if not is_visible(clean_quelle):
        warnings.append(f"Warnung ({context}): Feld 'quelle' fehlt oder ist leer.")

    clean_stand = single_line(stand)
    if len(clean_stand) > EDITION_MAX:
        raise ConversionError(f"{context}: 'stand' überschreitet {EDITION_MAX} Zeichen ({len(clean_stand)}).")
    if not is_visible(clean_stand):
        warnings.append(f"Warnung ({context}): Feld 'stand' fehlt oder ist leer.")

    clean_thema = single_line(thema)
    if len(clean_thema) > TOPIC_MAX:
        raise ConversionError(f"{context}: 'thema' überschreitet {TOPIC_MAX} Zeichen ({len(clean_thema)}).")

    keywords = parse_keywords(schlagwoerter or [], context)
    demand = parse_demand(anspruch, context)

    meta: dict[str, Any] = {}
    if notiz:
        meta["notiz"] = notiz
    meta["quelle"] = clean_quelle
    meta["stand"] = clean_stand
    if is_visible(clean_thema):
        meta["thema"] = clean_thema
    if keywords:
        meta["schlagwoerter"] = keywords
    if demand != "mittel":
        meta["anspruch"] = demand
    if neu_einplanen:
        meta["neu_einplanen"] = True
    return meta


def serialize_lerndatei(cards: list[dict[str, Any]]) -> bytes:
    """Validiert Gesamtgrenzen (≤ 5 000 Karten, ≤ 5 MB) und serialisiert deterministisches UTF-8 JSON."""
    if len(cards) > MAX_CARDS:
        raise ConversionError(
            f"Zu viele Karten: {len(cards)} (maximal {MAX_CARDS} pro Lerndatei erlaubt)."
        )
    payload = {
        "version": SCHEMA_VERSION,
        "karten": cards,
    }
    encoded = (json.dumps(payload, ensure_ascii=False, indent=2) + "\n").encode("utf-8")
    if len(encoded) > MAX_BYTES:
        raise ConversionError(
            f"Ausgabedatei überschreitet das Limit von {MAX_BYTES} Bytes ({len(encoded)} Bytes)."
        )
    if b"\x00" in encoded:
        raise ConversionError("Ausgabedatei enthält unzulässige NUL-Bytes.")
    return encoded

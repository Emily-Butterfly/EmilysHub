# 201 – Tools: Deterministische PC-Konverter für CSV/Calc und Anki .apkg → Lerndatei

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #201  
**Blockiert durch:** #200

## Was gebaut wird

Stellt zwei rein deterministische, abhängigkeitsfreie Python-3-Werkzeuge bereit (0 % KI, 0 % Textumformulierung), mit denen eigene Tabellen aus LibreOffice Calc/CSV (Lehrbuch- und AWMF-Exzerpte) sowie menschlich gepflegte Anki-Decks (.apkg) verlustfrei und wiederholbar aktualisierbar in gültige JSON-Lerndateien umgewandelt werden.

## Akzeptanzkriterien

- [ ] Der CSV-Konverter liest UTF-8-CSV/TSV-Vorlagen (für Lückentexte sowie vorbereitete Vorlagen für Reihenfolgen, Tabellen, Regelkreise und Screening), verlangt stabile ids, prüft Pflichtfelder, Längen sowie Quelle und Stand (mit Warnung bei fehlender Quelle) und schreibt eine gültige Lerndatei ohne inhaltliche Textänderung.
- [ ] Der Anki-Konverter liest .apkg-Archive rein mit Python-Standardbibliothek (ZIP + SQLite), bildet jede Karte über Ankis unveränderliche Notiz-GUID als stabilen Schlüssel ab, übernimmt Cloze-Syntax 1:1 und bewahrt stabile Teilfragen-Schlüssel bei späteren Deck-Updates.
- [ ] Beide Werkzeuge nutzen ausschließlich die Python-Standardbibliothek (keine Drittpakete), weisen ungültige/manipulierte Eingaben sauber mit klarer Fehlermeldung ab und enthalten vollständige Python-unittest-Suites mit echten Minimal-Fixtures inkl. Update-Stabilitätstests.

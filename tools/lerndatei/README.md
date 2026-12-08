# Lerndatei-Konverter (CSV/TSV & Anki `.apkg`)

Zwei rein deterministische Python-3-Werkzeuge (**ausschließlich Python-Standardbibliothek**, 0 % KI, 0 % Textumformulierung) zum Erzeugen gültiger JSON-**Lerndateien** für EmilysHub ([SPEC.md §9](../../SPEC.md), #200, #201).

## 1. CSV / TSV → Lerndatei (`csv_to_lerndatei.py`)

Liest UTF-8-Dateien (Komma, Semikolon aus LibreOffice Calc oder Tab bei `.tsv`, mit oder ohne UTF-8-BOM), prüft Pflichtfelder, Längen (≤ 10 000 Zeichen/Feld, ≤ 5 000 Karten, ≤ 5 MB) sowie eindeutige `id`s, warnt bei fehlender `quelle` oder fehlendem `stand` und schreibt eine schemageprüfte Lerndatei.

```bash
python3 tools/lerndatei/csv_to_lerndatei.py physiologie.csv -o physiologie.json
python3 tools/lerndatei/csv_to_lerndatei.py notfall.tsv -o notfall.json
python3 tools/lerndatei/csv_to_lerndatei.py calc_export.csv -d ';' -o karten.json
```

### Unterstützte Spalten & Vorlagen

Gemeinsame Spalten für alle Typen: `id` *(Pflicht, stabil, ≤ 200 Zeichen)*, `typ` *(Standard: `lueckentext`)*, `notiz`, `quelle`, `stand`, `thema`, `schlagwoerter` *(mit `;` getrennt)*, `anspruch` *(`leicht` | `mittel` | `schwer`)*, `neu_einplanen` *(`true` | `false`)*.

| `typ` | Pflichtspalten | Optionale Spalten |
|---|---|---|
| `lueckentext` | `id`, `text` (mind. eine Lücke `{{c1::...}}` oder `{{...}}`) | `teilfragen` (z. B. `c1:leicht;c2:schwer`) |
| `reihenfolge` | `id`, `schritte` (≥ 2 Schritte, getrennt durch `\|`) | `text` |
| `tabelle` | `id`, `spalten` (≥ 2, `\|`-getrennt), `zeilen` (Zeilen per Umbruch, Zellen `\|`-getrennt) | `modus` (`zeilenweise` \| `zellenweise`), `text` |
| `regelkreis` | `id`, `knoten` (`\|`), `pfeile` (`Von -> Nach (+)` / `(-)`), `stoergroesse`, `phase` (`DR`/`RR`/`SS`), `erwartung` (`Knoten:↑\|↓\|=\|unbestimmt`, `;`-getrennt) | `text` |
| `screening` | `id`, `triage` (`notfall` \| `red_flag` \| `kein_red_flag`), `leitsymptom`, `hinweise` (`\|`-getrennt), `diagnose` | `dd` (`;`-getrennt), `unterscheidung` |

## 2. Anki `.apkg` → Lerndatei (`anki_to_lerndatei.py`)

Liest `.apkg`-Archive (`collection.anki21` bevorzugt vor `collection.anki2`), weist unsichere/beschädigte Archive (Zip-Slip, Zip-Bomb, ungültiges SQLite) ab, nutzt Ankis unveränderliche Notiz-GUID als stabilen Schlüssel `anki:<guid>`, übernimmt Cloze-Syntax 1:1 und bewahrt stabile Teilfragen-Schlüssel (`c1`, `c2`, …) über Deck-Updates hinweg.

```bash
python3 tools/lerndatei/anki_to_lerndatei.py deck.apkg \
  -o physiologie.json \
  --quelle "Eigenes Anki-Deck Physiologie" \
  --stand "2025-02"
```

Optionen: `--anspruch leicht|mittel|schwer`, `--neu-einplanen`, `--kein-deck-thema`.

> Hinweis für Anki ≥ 23.10: Bitte beim Export die Option **„Ältere Anki-Versionen unterstützen“** aktivieren, damit `collection.anki21` im Archiv liegt (die Python-Standardbibliothek enthält keinen Zstandard-Decoder für `.anki21b`).

## Tests ausführen

```bash
python3 -m unittest discover -s tools -v
```

# 172 – Vokabeltrainer: Wortwurzel als Feld, mit Wortfamilie

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §15 (Vokabeltrainer)  
**GitHub-Issue:** #172  
**Blockiert durch:** –

## Was gebaut wird

Im Arabischen hängen Wörter an ihrer Wurzel (ك-ت-ب: كتب، كتاب، مكتب). Bisher steht sie beim Abgleich (#165) nur in der Notiz. Als eigenes Feld zeigt sie die **Wortfamilie**: die anderen Karten mit derselben Wurzel.

## Akzeptanzkriterien

- [x] Neues optionales Feld **„Wurzel“** an der Karte, bis 100 Zeichen; mehrere Wurzeln einer Wendung getrennt mit „/“; im Editor unter der Notiz, Text von rechts nach links wie die anderen Felder
- [x] Je Sprache im Menü des Reiters Karten **„Wurzeln“** an/aus: bei einer Sprache namens „Arabisch“ (auch „Arabic“) von selbst an, sonst aus; ein Abgleich mit `wurzel` schaltet es ein. Aus, zeigen Editor, Abfrage und Suche keine Wurzel; gespeicherte bleiben
- [x] Verglichen wird ohne Trennzeichen und Leerzeichen: „ك-ت-ب“, „ك ت ب“ und „كتب“ sind dieselbe Wurzel
- [x] Abgleich (#165): `wurzel` füllt die Wurzel statt der Notiz, die Notiz nennt nur noch die Wortart; der erste Abgleich danach zeigt diese Änderung bei allen Karten aus der Datei
- [x] Aufgedeckt zeigt die Abfrage „Gleiche Wurzel: كتاب · مكتب“, bis zu fünf andere Karten der Sprache mit einer gemeinsamen Wurzel; ohne solche nichts
- [x] Der Karten-Editor zeigt dieselbe Zeile; ein Eintrag öffnet die Karte
- [x] Die Suche (§8) und das Suchfeld im Reiter Karten finden Karten nach Wurzel, mit und ohne Trennzeichen
- [x] Import aus Datei (#105): sechstes optionales Feld nach dem Beispielsatz
- [x] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [x] SPEC.md §15 nennt das Feld

## Tests

- [x] Unit: „Wurzeln“ von selbst an bei Arabisch, aus bei anderen, an nach einem Abgleich mit `wurzel`; Vergleich mit und ohne Trennzeichen, mehrere Wurzeln, Wortfamilie (ohne die Karte selbst, höchstens fünf), Abgleich mit `wurzel`, Import mit sechstem Feld
- [x] UI: aufgedeckt mit Wortfamilie; Suche nach Wurzel

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: Das Feld lässt sich je Sprache an- und ausschalten, damit Sprachen ohne Wurzeln (etwa Thai) kein leeres Feld zeigen.
- Abgestimmt am 30.11.2026 nach der Durchsicht des Codes: Ein Abgleich mit `wurzel` schaltet „Wurzeln“ auch dann ein, wenn es von Hand ausgeschaltet war.

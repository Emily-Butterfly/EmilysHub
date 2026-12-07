# 212 – Beide: Leichtes Üben (Auswahl ohne FSRS), gemischte Themen-Runde, Vorab-Fragen & Themen-Voraussetzungen

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #212  
**Blockiert durch:** #198, #202

## Was gebaut wird

Rundet die Lernmethodik in beiden Bereichen ab: Auswahl-Aufgaben (Multiple Choice) als rein leichtes Üben ohne FSRS-Verzerrung, gezieltes Mischen verwandter Themen (Interleaving), Vorab-Fragen vor neuem Stoff (Pretesting) und optionale Themen-Voraussetzungen.

## Akzeptanzkriterien

- [ ] Auswahl-Aufgaben ziehen falsche Optionen zur Laufzeit aus Nachbarkarten desselben Themas (0 Extraspeicher), geben sofortiges Feedback und zählen weder in FSRS noch ins FSRS-Protokoll (fällige Teilfragen bleiben fällig; gilt ebenso bei Auswahl-Nutzung in Generatoren).
- [ ] „Thema üben“ bietet optional „Mit verwandten Themen mischen“, um verwechselbare Kategorien (z. B. Verbformen, Säure-Basen, Differentialdiagnosen) gezielt gemischt zu üben.
- [ ] Im Menü eines Themas startet „Vorab ansehen (ohne Planung)“ 3–5 ungesehene Teilfragen mit direktem Feedback, ohne FSRS-Planung und ohne Protokoll-Eintrag.
- [ ] Themen können optional 1+ vorausgesetzte Themen erhalten; neue Teilfragen des Folgethemas rücken ins Tagespensum nach, sobald die Voraussetzungen zu mindestens 70 % mindestens einmal gewusst und nicht hakend sind – jederzeit per Schalter „Trotzdem freigeben“ übersteuerbar.
- [ ] Tests decken FSRS-Neutralität von Auswahl und Vorab-Fragen, Misch-Runden und Freischalt-/Übersteuerungslogik der Voraussetzungen ab.

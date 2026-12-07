# 196 – Lernkern: Gemeinsame FSRS-6-, Teilfragen-, Runden-Logik & Zufalls-Naht herauslösen

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #196  
**Blockiert durch:** –

## Was gebaut wird

Bevor Lernen neben Sprachen entsteht, wird die wiederverwendbare Lernlogik aus dem Vokabeltrainer in einen gemeinsamen Lernkern herausgelöst (ADR 0005). Für Nutzerinnen bleibt das Verhalten von Sprachen vollständig unverändert, während FSRS-6, allgemeines Teilfragen-Planen, Runden-Ablauf, Anspruch-Filter und eine injizierbare Zufallsquelle als saubere Grundlage für beide Bereiche bereitstehen.

## Akzeptanzkriterien

- [ ] FSRS-6-Berechnung, Teilfragen-Planung (Stabilität, Schwierigkeit, Erst-/Letztabfrage, Fälligkeit, Intervall), Status „sicher“ (ab 21 Tagen) und „hakt“ (mindestens 4× „Nochmal“ unter den letzten 8 Antworten ohne die allererste) sind bereichsunabhängig im Lernkern gekapselt.
- [ ] Der gemeinsame Runden-Zustandsautomat unterstützt Rückgängig (eine Stufe), „Nochmal“ in derselben Runde, „Nicht gewusste üben“, kleine Runde („5 Teilfragen“), Filter nach Anspruch („Nur leicht“) sowie das Schontag-Verhalten (keine neuen Teilfragen).
- [ ] Die Geschwister-Regel ist allgemein umgesetzt: höchstens eine neue Teilfrage derselben Karte pro Tag; fällige Teilfragen derselben Karte dürfen am selben Tag kommen, sofern sie einander nicht verraten.
- [ ] Eine injizierbare Zufallsquelle steht an der Grenze des Lernkerns bereit, damit Mischen, Generatoren und Kontrollfall-Auswahl deterministisch testbar sind.
- [ ] Alle bestehenden Tests von Sprachen und Vokabeltrainer laufen ohne Verhaltensänderung grün.

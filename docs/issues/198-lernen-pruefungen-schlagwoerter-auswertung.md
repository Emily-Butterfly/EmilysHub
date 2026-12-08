# 198 – Lernen: Prüfungen, bereichsinterne Schlagwörter & Auswertung

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #198  
**Blockiert durch:** #197

## Was gebaut wird

Erweitert jedes Fach in Lernen um Prüfungsplanung, fachübergreifende Schlagwörter (getrennt von den Alltags-Tags nach ADR 0001 und ADR 0005) und eine ruhige Auswertung. Damit lassen sich z. B. physiologische Kernkonzepte oder klinische Leitsymptome quer über mehrere Fächer verknüpfen und gezielt als eigene Runde üben.

## Akzeptanzkriterien

- [x] Je Fach lassen sich beliebig viele Prüfungen (Name, Datum, optional abgelegt mit Ergebnis) anlegen, Themen zuordnen, das Tempo bis zur nächsten Prüfung („noch X Tage · Y von Z offen · etwa N Themen pro Woche“) anzeigen und alle Karten der zugeordneten Themen über „Prüfung üben“ abfragen.
- [x] Lernen besitzt eigene, fachübergreifende Schlagwörter an Themen und Karten, streng getrennt von den gemeinsamen Alltags-Tags von Routinen, To-dos, Zielen und Notizen (ADR 0001 bleibt unberührt).
- [x] Kartenlisten lassen sich nach Thema, Schlagwort und „Hakt“ filtern; über „Schlagwort üben“ startet eine Runde über alle Karten dieses Schlagworts (auch quer über Fächer in Lernen, ohne Einfluss auf das Tagespensum).
- [x] Der Reiter Auswertung je Fach zeigt Gesamt- und sichere Teilfragen, heute fällige und hakende Teilfragen, geübte Tage, gewusst-Quote (ohne allererste Antwort je Teilfrage) sowie die Vorschau für morgen und die nächsten 7 Tage – ohne Lehrer, Stunden, Preise oder Diagramme.
- [x] Prüfungen und Schlagwörter kommen in Suche und Backup (inkl. Migration) und sind durch Modul- und UI-Tests abgesichert.

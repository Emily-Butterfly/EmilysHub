# 204 – Beide: Kartentyp Reihenfolge & Ablauf (Physiologie/Notfall-Algorithmen & Satzbau aus Beispielsatz)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #204  
**Blockiert durch:** #200, #202

## Was gebaut wird

Fügt den einhandtauglichen, leichten Kartentyp Reihenfolge in Lernen und Sprachen hinzu: in Lernen für physiologische Abläufe (Erregungsleitung, Nerven-AP, Querbrückenzyklus) und Notfall-Algorithmen (xABCDE, BLS/ALS), in Sprachen zusätzlich als Satzbau-Übung direkt aus vorhandenen Beispielsätzen ohne zusätzlichen Speicher.

## Akzeptanzkriterien

- [ ] In Lernen lassen sich Reihenfolge-Karten (geordnete Liste von Schritten, Anspruch leicht) im Editor und über den Lerndatei-Abgleich anlegen und aktualisieren.
- [ ] In der Runde erscheinen die Schritte deterministisch gemischt (über die Zufalls-Naht testbar) und lassen sich einhändig durch Antippen oder Ziehen ordnen; „Prüfen“ hebt den Bewertungsvorschlag hervor (alles richtig → Gut, ein Vertauschen → Schwer, mehr Fehler → Nochmal), während die FSRS-Bewertung von Hand bleibt.
- [ ] In Sprachen lässt sich für Karten mit Beispielsatz optional eine Satzbau-Reihenfolge üben, die die Wörter des vorhandenen Beispielsatzes mischt, ohne doppelten Text zu speichern.
- [ ] Reihenfolge-Karten sind über den Suchtext durchsuchbar, werden im Backup gesichert und durch UI- und Modul-Tests geprüft.

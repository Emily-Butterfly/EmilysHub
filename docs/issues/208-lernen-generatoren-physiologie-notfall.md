# 208 – Lernen: Generator-Rahmen (Lösungsbeispiele & 3–5er Mini-Serie) + Physiologie- & Notfall-Score-Generatoren

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #208  
**Blockiert durch:** #197

## Was gebaut wird

Führt den gemeinsamen, extrem speichersparsamen Generator-Rahmen ein (0 Byte Aufgabenspeicher, 1–2 Lösungsbeispiele beim Erststart, 3–5er Mini-Serie je Fälligkeit) und liefert sofort nutzbare Physiologie-Rechen- und Notfall-Score-Generatoren mit fachlich exakten Toleranzen.

## Akzeptanzkriterien

- [ ] Der Generator-Rahmen plant jede Regelstufe als eigene Teilfrage in FSRS, zeigt beim allerersten Start 1–2 durchgerechnete Lösungsbeispiele (Worked-Example-Effekt), fragt pro Fälligkeit eine Mini-Serie aus 3–5 zufälligen Aufgaben ab (über die Zufalls-Naht testbar) und markiert Generator-Antworten im Protokoll getrennt vom py-fsrs-Vokabelexport.
- [ ] Physiologie-Generatoren decken ab: MAP (Ruhe-Faustformel, ±2 mmHg), HZV & Poiseuille/Widerstand (Faktoren exakt), Nieren-Clearance (±2–3 ml/min), Henderson-Hasselbalch (konsistente Tripel aus zwei vorgegebenen Werten, pH ±0,02 absolut, inkl. Einordnung resp./metab.) und Nernst-Gleichung bei 37 °C (±2–3 mV absolut, Vorzeichen zählt).
- [ ] Notfall-Generatoren decken ab: Glasgow Coma Scale (Augen/Verbal/Motorik → exakte Summe & Einordnung), Neuner-Regel nach Wallace (exakte KOF %), Schockindex (±0,05, inkl. Hinweis auf Verfälschung unter Betablockern) und Wells-Score TVT (exakt) – jeweils mit sichtbarer Quellen- und Stand-Angabe.
- [ ] Reine JVM-Referenztests verifizieren alle Formeln, Toleranzen und Randfälle; UI-Tests prüfen Lösungsbeispiele und eine komplette Mini-Serie.

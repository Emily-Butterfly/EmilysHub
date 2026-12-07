# 205 – Lernen: Symptom-Screening & Differentialdiagnose (Red-Flag-Ampel, schrittweise Aufdeckung, Leitlinien-Hinweis)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #205  
**Blockiert durch:** #200

## Was gebaut wird

Führt den zentralen medizinischen Kartentyp für Krankheitslehre (Neurologie, Orthopädie, Innere Medizin) und Notfallmedizin ein: kompakte Illness-Script-Karten ermöglichen Red-Flag-Triage (mit unauffälligen Kontrollfällen), schrittweise Befundaufdeckung mit Differentialdiagnosen und fachübergreifende Kontrast-Runden nach Leitsymptom-Schlagwort – ergänzt um den stillen 5-Jahres-Hinweis bei Leitlinien.

## Akzeptanzkriterien

- [ ] Screening-Karten speichern strukturiert Triage-Stufe (Notfall 112 · Red Flag / abklären · Kein Red Flag), Leitsymptom, gestufte Hinweise (Anamnese, Untersuchung/Tests, Vitalwerte), Hauptdiagnose, 2–3 Differentialdiagnosen, entscheidendes Unterscheidungsmerkmal sowie Quelle und Stand – im Editor und über Lerndatei-Abgleich.
- [ ] Modus 1 (Red-Flag-Ampel): Fragt erst die Dringlichkeitsstufe ab (automatischer Vorschlag) und zeigt dann Diagnose, DD und Erstmaßnahme; reine Ampel-Runden mischen automatisch ~30–40 % vorhandene „Kein Red Flag“-Kontrollfälle bei.
- [ ] Modus 2 (Schrittweise Aufdeckung): Zeigt zunächst nur Leitsymptom/Verlauf und erlaubt das schrittweise Aufdecken weiterer Befund-Hinweise vor der Auflösung mit Checkliste (Hauptverdacht + wichtigste DD erkannt).
- [ ] Modus 3 (Kontrast-Runde): Über „Schlagwort üben“ (z. B. Leitsymptom Thoraxschmerz, Rückenschmerz, Beinschmerz, Schwindel) werden Verwechslungspaare quer über Fächer gemischt geübt.
- [ ] Karten mit Schlagwort „Leitlinie“ und einem Stand älter als 5 Jahre zeigen in der Kartenliste und im Editor den stillen Hinweis „Stand prüfen“ (ohne Rot und ohne Zwang).
- [ ] Ein klarer Hinweis stellt sicher, dass es sich ausschließlich um allgemeine Lehrfälle handelt; es besteht keinerlei Verbindung zur Patienten-Dokumentation.
- [ ] Tests prüfen alle drei Modi, Kontrollfall-Mischung über die Zufalls-Naht, 5-Jahres-Hinweis, Lerndatei-Update und UI-Ablauf.

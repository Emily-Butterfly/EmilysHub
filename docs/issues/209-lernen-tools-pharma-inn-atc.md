# 209 – Lernen & Tools: Pharmakologie INN-Wirkstoffstamm-Generator + BfArM/WIdO-ATC-PC-Konverter

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #209  
**Blockiert durch:** #200, #208

## Was gebaut wird

Verbindet die amtliche, 100 % halluzinationsfreie BfArM/WIdO-ATC-Klassifikation mit einem Pharmakologie-Generator für INN-Wirkstoffstämme (-olol, -pril, -sartan, -statin, -prazol, -xaban, -dipin, -triptan), sodass Wirkstoffe und Gruppen jährlich verlustfrei aktualisiert und systematisch trainiert werden können.

## Akzeptanzkriterien

- [ ] Der abhängigkeitsfreie Python-Konverter liest amtliche BfArM/WIdO-ATC-Tabellen, erzeugt stabile Schlüssel auf Basis des amtlichen ATC-Codes samt Quelle und Jahres-Stand (z. B. BfArM/WIdO ATC 2026) und erlaubt verlustfreie jährliche Updates über den Lerndatei-Abgleich.
- [ ] Der INN-Wirkstoffstamm-Generator in Lernen nutzt die vorhandenen Wirkstoffkarten des Fachs, fragt systematisch Stamm → Gruppe und Wirkung in 3–5er Mini-Serien (mit Lösungsbeispielen zu Beginn) und zeigt verwandte Wirkstoffe desselben Stamms.
- [ ] Python-unittest-Suite (inkl. Update-Test auf neuer Jahresfassung) sowie JVM- und UI-Tests prüfen Konverter und Generator.

# 210 – Sprachen: Arabisch-Generatoren (Verbformen inkl. Form VIII & Zahl/Gezähltes + Vokabeldatei-Felder)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #210  
**Blockiert durch:** #203, #208

## Was gebaut wird

Bringt zwei speichersparsame Grammatik-Generatoren nach Sprachen: zuerst Verbformen (gesunde Wurzeln aus bezeugten eigenen Karten oder Musterwurzel ف-ع-ل, inkl. Form-VIII-Angleichung) und danach Zahl und Gezähltes über die eigenen Nomen-Karten (mit optionalen Feldern in der Vokabeldatei).

## Akzeptanzkriterien

- [ ] Verbformen-Generator (Formen II–X, Perfekt/Imperfekt/Partizip) arbeitet standardmäßig nur auf gesunden Wurzeln aus bezeugten eigenen Karten oder der Musterwurzel ف-ع-ل, wendet die Form-VIII-Angleichung des ت (nach ص ض ط ظ → ط, nach د ذ ز → د) exakt an, erkennt schwache Wurzeln (hohl, defektiv, assimiliert, verdoppelt, Hamza, doppelt schwach/Lafīf) automatisch und überlässt sie Tabellenkarten.
- [ ] Zahl-und-Gezähltes-Generator filtert echte Nomen (keine Phrasen/Idāfa/Adjektive), nutzt Genus sowie die neuen optionalen Felder plural_vokalisiert und diptoton (im Editor und im Vokabeldatei-Abgleich abwärtskompatibel unterstützt) und trainiert stufenweise 1–2, 3–10, 11–19, 20–99 und 100/1000.
- [ ] Beide Generatoren nutzen den gemeinsamen Generator-Rahmen (Lösungsbeispiele, 3–5er Mini-Serie, getrennt vom py-fsrs-Vokabelexport) sowie strengen Vokalzeichen-/Shadda-Vergleich bzw. Muster-/Endungs-Chips.
- [ ] Reine JVM-Referenztests decken alle Verbform-Muster, Form-VIII-Angleichungen, Schwachwurzel-Erkennung und Zahlenstufen (inkl. Diptota wie fünf Schulen) ab.

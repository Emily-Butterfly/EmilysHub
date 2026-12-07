# 207 – Lernen: Regelkreise & Vorhersagen (Prediction Tables DR/RR/SS auf Compose Canvas)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #207  
**Blockiert durch:** #200

## Was gebaut wird

Macht physiologische und pathophysiologische Regelkreise (z. B. Barorezeptorreflex inkl. Vagus und Sympathikus, RAAS, Atemantrieb, Blutzucker) interaktiv lernbar: die App zeichnet den Regelkreis ohne Bilddateien direkt aus Text auf Compose Canvas und fragt gezielt Vorhersagen (↑ / ↓ / = / unbestimmt) für Störgröße und Phase (DR / RR / SS) ab.

## Akzeptanzkriterien

- [ ] Regelkreis-Karten speichern Knoten, gerichtete Vorzeichen-Pfeile (+ / −) sowie explizit hinterlegte, fachlich geprüfte Szenarien (Störgröße, Phase DR / RR / SS, Sollwerte ↑ / ↓ / = / unbestimmt je Zielgröße) – im Editor und über Lerndatei-Abgleich.
- [ ] Bei geschlossenen Kreisen oder konkurrierenden Pfaden verwendet die App ausschließlich explizit hinterlegte Sollwerte; automatische Ableitung ist nur auf eindeutigen azyklischen Pfaden zulässig.
- [ ] In der Runde wird der Regelkreis klar und zoombar direkt auf Compose Canvas gezeichnet (0 Bilddateien); Nutzerinnen tippen ↑ / ↓ / = / unbestimmt je Zielgröße und erhalten sofortiges Feedback samt automatischem Bewertungsvorschlag bei manueller FSRS-Wahl.
- [ ] Tests prüfen Canvas-Aufruf/UI-Ablauf, Ableitung auf azyklischen Pfaden, strikte Ablehnung ungeprüfter zyklischer Automatik und Lerndatei-Abgleich.

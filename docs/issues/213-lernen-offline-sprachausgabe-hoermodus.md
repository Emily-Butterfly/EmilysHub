# 213 – Lernen: Offline-Sprachausgabe & augenschonender Hör-Modus (Standard Deutsch + Überschreibung je Fach/Thema)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #213  
**Blockiert durch:** #197

## Was gebaut wird

Ermöglicht das kraft- und augenschonende Üben in Lernen (z. B. im Liegen oder mit geschlossenen Augen) über dieselbe streng netzfreie Offline-Sprachausgabe wie in Sprachen – mit deutschem Standard und optionaler Sprach-/Stimmen-Überschreibung je Fach oder Thema (etwa Englisch für OpenStax-Kapitel oder englische Leitlinien).

## Akzeptanzkriterien

- [ ] In den Einstellungen von Lernen lässt sich eine installierte Stimme ohne Netz als Standard wählen (Vorbelegung Deutsch); Online-Stimmen werden nie angeboten und nie genutzt.
- [ ] Je Fach und je Thema lässt sich optional eine abweichende Offline-Stimme (z. B. Englisch) wählen, die die Standard-Stimme für dessen Karten überschreibt.
- [ ] Karten zeigen bei verfügbarer Stimme einen Lautsprecher-Knopf; im optionalen Hör-Modus wird die Frage beim Erscheinen vorgelesen, nach Tippen die Antwort vorgelesen und mit großen Knöpfen bewertet; fällt die Stimme weg, fällt die Runde sauber auf Lesen zurück.
- [ ] SPEC §9 ergänzt den Hinweis, dass bei Lernen ausschließlich allgemeiner Lernstoff (strikt getrennt von Dokumentation) an die Offline-Sprachausgabe geht; Tests mit Fake-Sprachausgabe prüfen Standard, Fach-/Themen-Überschreibung und Wegfall der Stimme.

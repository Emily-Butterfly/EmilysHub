# 200 – Lernen: JSON-Lerndatei-Abgleich (stabile Schlüssel, „Neu einplanen“) & Notiz-Übernahme

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #200  
**Blockiert durch:** #198

## Was gebaut wird

Ermöglicht das halluzinationsfreie, vollständig offline laufende Einspielen und verlustfreie Aktualisieren von Fachinhalten über EmilysHubs eigenes JSON-Format (Lerndatei) sowie das direkte Erstellen von Lückentext-Karten aus eigenen Notizen. Updates von Leitlinien, eigenen Exzerpten oder Decks lassen sich vorher genau prüfen, inklusive optionalem „Neu einplanen“ bei wesentlichen inhaltlichen Änderungen.

## Akzeptanzkriterien

- [x] „Lerndatei abgleichen“ im Menü eines Fachs liest JSON-Dateien über den Dateiwähler (am Inhalt erkannt, strenge Schemaprüfung nach SPEC §9, bis 5 MB und 5 000 Karten, Einzelfelder bis 10 000 Zeichen).
- [x] Karten werden über ihre stabile id zugeordnet, Teilfragen über ihren stabilen Schlüssel; doppelte ids werden übersprungen und in der Vorschau genannt; fehlende Themen und Schlagwörter werden angelegt; Quelle und Stand werden übernommen.
- [x] Die Vorschau zeigt „X neu · Y geändert · Z unverändert“ mit alt → neu; bestehende FSRS-Planung bleibt standardmäßig erhalten, aber jede geänderte Karte bietet ein optionales Häkchen „Neu einplanen“ (auch per Feld in der Lerndatei vorwählbar), um bei inhaltlichen Leitlinien-Änderungen die Planung gezielt zurückzusetzen.
- [x] Karten, die in einer neuen Fassung der Lerndatei fehlen, werden nie still gelöscht (die Vorschau weist optional „nicht mehr in Datei: N“ zum bewussten Archivieren/Löschen aus); entfallene Teilfragen einer geänderten Karte werden in der Vorschau genannt und deaktiviert, während ihr historisches Protokoll erhalten bleibt.
- [x] Aus eigenen Notizen lässt sich markierter Text direkt als neue Lückentext-Karte in ein Fach übernehmen.
- [x] Tests decken Erstimport, verlustfreies Update, „Neu einplanen“, entfallene Teilfragen, fehlende Karten und fehlerhafte/übergroße Dateien ab.

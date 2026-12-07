# 215 – Lernen & Tools: Gehärteter 2-Pass-.zip-Abgleich für Lernbilder & Anki-Image-Occlusion-Konverter

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #215  
**Blockiert durch:** #201, #214

## Was gebaut wird

Ermöglicht das offline Einspielen und Aktualisieren ganzer Anatomie-Bildverdeckungs-Pakete (z. B. aus menschlich gepflegten Anki-Image-Occlusion-Decks oder eigenen OpenStax-/Wikimedia-Sammlungen) über ein streng gehärtetes .zip-Format im 2-Pass-Streaming.

## Akzeptanzkriterien

- [ ] „Lerndatei abgleichen“ in Lernen akzeptiert neben reinem JSON auch .zip-Pakete (lerndatei.json + flacher Bilder-Ordner) im strikten 2-Pass-Streaming ohne alle Bilder gleichzeitig im RAM zu halten.
- [ ] Sicherheits-Härtung nach SPEC §9: strikte Zählung tatsächlich entpackter Bytes gegen Zip-Bombs (JSON ≤ 5 MB, Rohbild ≤ 10 MB, gesamt ≤ 60 MB, max. 500 Einträge), strikte Path-Traversal-Sperre, Ablehnung doppelter ZIP-Einträge, Nutzung von source_sha256 zur Vermeidung unnötiger Neukodierung bei Updates sowie atomares Aufräumen gestagter Dateien bei Fehler oder Abbruch.
- [ ] Der Anki-PC-Konverter wird deterministisch um das Auslesen von Image-Occlusion-Rechtecken (relative Koordinaten) und das Erzeugen gültiger .zip-Pakete erweitert (ohne KI, Python-Standardbibliothek).
- [ ] Tests decken regulären .zip-Abgleich, verlustfreies Update, Zip-Bomb, Path Traversal, Budget-Überschreitung mit sauberem Rollback sowie den erweiterten Anki-Konverter ab.

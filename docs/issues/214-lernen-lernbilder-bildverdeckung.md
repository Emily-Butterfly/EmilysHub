# 214 – Lernen: Lernbilder in der Ablage & Bildverdeckung am Handy (ADR 0007)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #214  
**Blockiert durch:** #197

## Was gebaut wird

Bringt ab Etappe 8 Bildverdeckungs-Karten (v. a. für Anatomie) ausschließlich nach Lernen – vollständig verschlüsselt in der Ablage, immer im 1-Datei-Backup, mit harter Größen- und Stückzahlgrenze, Deduplizierung und Finger-Rechtecken direkt am Handy, während Sprachen dauerhaft bilderfrei bleibt.

## Akzeptanzkriterien

- [ ] Eine normalisierte Tabelle verwaltet Lernbilder eindeutig über SHA-256, Quell-Hash, Dateiname und Bytegröße, sodass jede Zeile genau eine zufällig benannte verschlüsselte Datei in der Ablage besitzt (1:1-Eigentum und Dateinamen-AAD bleiben intakt) und mehrere Karten per Bild-ID deduplizieren.
- [ ] Jedes importierte oder aufgenommene Bild wird gegen Pixel-Bomben geprüft (max. 12 000 px Kante, max. 60 MP), auf weißem Hintergrund flachgezeichnet (Schutz für transparente PNGs im dunklen Design), auf max. 1200 px lange Kante skaliert und einheitlich als WEBP_LOSSY (q75–80) gespeichert.
- [ ] Ein Kombi-Deckel begrenzt Lernbilder auf höchstens 25 MB gesamt, höchstens 500 Lernbilder und höchstens 512 KB je Bild (mit sichtbarer Anzeige inkl. geschätztem 7×-Backup-Bedarf); beim Löschen der letzten verweisenden Karte wird die Datei aufgeräumt.
- [ ] Jedes Lernbild wandert vollständig in jedes nächtliche und manuelle 1-Datei-Backup; ist eine Datei beim Export unlesbar, setzt das Export-Prüfen abhängige Bild-Referenzen FK-sicher auf leer, sodass der Restore nie an Fremdschlüssel-Prüfungen scheitert.
- [ ] Im Editor lassen sich per Finger relative Rechtecke (0..1) auf dem Lernbild aufziehen, die jeweils eine oder gruppierte Teilfragen erzeugen; in der Runde werden sie verdeckt und beim Aufdecken freigegeben.
- [ ] Backup-, Restore-, FK-Fehler-, Deckel-, Deduplizierungs- und UI-Tests decken alle Invarianten aus ADR 0007 ab.

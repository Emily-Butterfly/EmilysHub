# 197 – Lernen: Grundgerüst unter Sonstiges mit Fächern, Themen, Lückentext-Karten & Üben

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #197  
**Blockiert durch:** #195, #196

## Was gebaut wird

Der neue Bereich Lernen erscheint als eigener Punkt unter Sonstiges (neben Sprachen, hinter der normalen App-Sperre, bleibt beim Tab-Wechsel offen). Nutzerinnen können beliebige Fächer (z. B. Physiologie, Anatomie, Neurologie) und Themen anlegen, Lückentext-Karten mit einer oder mehreren Teilfragen samt Quelle und Stand pflegen, vollständige Runden (aufdeckend oder eintippend) üben, über die globale Suche finden und alles sauber im Backup sichern.

## Akzeptanzkriterien

- [x] Im Tab Sonstiges erscheint der Eintrag „Lernen“; er bleibt beim Tab-Wechsel offen und liegt hinter der normalen App-Sperre ohne eigene Insel-Sperre.
- [x] Fächer lassen sich anlegen, umbenennen, archivieren und (leer bzw. nach ausdrücklicher Bestätigung) löschen; archivierte Fächer behalten ihre Daten, werden aber nicht abgefragt.
- [x] Die Startseite von Lernen zeigt je aktivem Fach getrennt die heute fälligen und neuen Teilfragen mit direktem Knopf „Üben“.
- [x] Je Fach stehen die Reiter Themen und Karten bereit; Themen lassen sich anlegen, abhaken, wieder öffnen und als „Thema üben“ abfragen; gelöschte Themen belassen ihre Karten ohne Thema.
- [x] Lückentext-Karten (1..n Lücken als einzeln geplante Teilfragen) lassen sich manuell anlegen („Speichern und neue“), bearbeiten und löschen, inklusive optionaler Felder Quelle und Stand, einer Klartext-Suchspalte und großzügigen Feldgrenzen (bis 10 000 Zeichen) ohne harte Text-Duplikatsperre (nur Hinweis bei identischem Text).
- [x] Status „sicher“ zählt bei mehrteiligen Lückentext-Karten je Teilfrage (z. B. „2 von 3 sicher“); die Runde unterstützt Aufdecken, Eintippen, Rückgängig, Stift „Karte ändern“, „Nicht gewusste üben“, kleine Runde („5 Teilfragen“) und Schontag (keine neuen Teilfragen).
- [x] Lernen ist vollständig von Dokumentation und Tracking isoliert, wird über die globale Suche gefunden und vollständig im Backup gesichert (inkl. Antwort-Protokoll im eigenen Protokoll-Record aus ADR 0006 sowie Schema- und Backup-Migration).
- [x] UI-Ende-zu-Ende-Tests und Modul-/Backup-Tests prüfen Anlegen, Üben, Suchen und Backup/Restore.

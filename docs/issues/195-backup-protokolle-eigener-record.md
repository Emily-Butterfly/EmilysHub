# 195 – Backup: Gepuffertes Schreiben & Antwort-Protokolle als eigenen Record auslagern (ADR 0006)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #195  
**Blockiert durch:** –

## Was gebaut wird

Antwort-Protokolle aus dem täglichen Üben wachsen über Jahre linear und dürfen nicht länger das 20-MB-Limit des Haupt-Backup-Inhalts gefährden. Dieses Ticket lagert das bestehende Sprach-Protokoll beim Sichern in einen eigenen authentifizierten Backup-Record aus (erweiterbar für Lernen), puffert das Schreiben auf den SAF-Ausgabestrom und vermeidet das doppelte Lesen und Entschlüsseln von Ablage-Dateien beim Backup-Export. Ältere Backups, in denen das Protokoll noch im Haupt-JSON lag, bleiben vollständig wiederherstellbar.

## Akzeptanzkriterien

- [x] Das Schreiben eines Backups puffert den Ausgabestrom, sodass nicht pro Feld einzelne ungepufferte SAF-Schreibzugriffe entstehen.
- [x] Beim Backup-Export wird jede Datei der Ablage nur noch einmal statt zweimal gelesen und entschlüsselt.
- [x] Neue Backups schreiben das Antwort-Protokoll von Sprachen in einen eigenen authentifizierten Backup-Record außerhalb der 20-MB-Inhaltsgrenze (mit eigener expliziter Größenbegrenzung und Vorbereitung für das Lernen-Protokoll nach ADR 0006).
- [x] Ältere Backups, deren Antwort-Protokoll noch im Haupt-JSON enthalten ist, lassen sich weiterhin fehlerfrei prüfen und vollständig wiederherstellen.
- [x] Ein manipulierter, fehlender oder abgeschnittener Protokoll-Record wird beim Öffnen zuverlässig als beschädigt abgewiesen.
- [x] Backup-, Restore-, Passwortwechsel- und Alt-Backup-Integrationstests decken das neue Format und die Rückwärtskompatibilität ab.

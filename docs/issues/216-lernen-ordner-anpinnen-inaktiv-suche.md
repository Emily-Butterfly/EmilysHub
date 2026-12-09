# 216 – Lernen: Fächer-Ordner & Anpinnen, inaktive Karten (Suche & themenweise/einzeln aktivieren), Schlagwörter eingeklappt & durchsuchbar

**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**GitHub-Issue:** #216  

## Was gebaut wird

Macht den Bereich **Lernen** für große importierte Decks (z. B. Ankizin, Ankiphil, Dellas Pharma) übersichtlich und alltagstauglich:

- **Inaktive Karten & themenweises/einzelnes Aktivieren:**
  - Beim Abgleich einer Lerndatei können neue Karten direkt inaktiv importiert werden (ab 50 neuen Karten vorausgewählt).
  - Im Fach-Menü lassen sich alle Karten auf einmal deaktivieren oder aktivieren; im Reiter **Themen** zeigt jedes Thema die Zahl inaktiver Karten und bietet direkt „Karten aktivieren“ bzw. „Karten deaktivieren“.
  - Eine Suchfunktion innerhalb der deaktivierten Karten im Fach ermöglicht Volltextsuche (inkl. Thema) und das gezielte **Aktivieren einzelner Karten**.
- **Verschachtelbare Fächer-Ordner & Anpinnen (analog Notizen):**
  - Fächer lassen sich in beliebig verschachtelbaren Ordnern (`lern_ordner`, z. B. *Klinik → Chirurgie*) organisieren (anlegen, umbenennen, verschieben mit Zyklusschutz, löschen hebt enthaltene Fächer/Unterordner eine Ebene hoch).
  - Fächer lassen sich **anpinnen** (`pinned`); angepinnte Fächer stehen oben auf der Startseite von **Lernen** immer griffbereit.
  - Vollständige Room-Migration (81 → 82), Backup/Restore-Abdeckung und Export-Schema.
- **Schlagwörter in Lernen übersichtlich & durchsuchbar:**
  - Der Schlagwörter-Block unten auf der Startseite von **Lernen** ist standardmäßig **eingeklappt** und lässt sich per Tipp aufklappen.
  - Sowohl im aufgeklappten Block auf der Startseite als auch unter **„Schlagwörter verwalten“** gibt es eine **Suchfunktion** für Schlagwörter.

## Akzeptanzkriterien

- [x] Lerndatei-Abgleich erlaubt „Neue Karten erstmal inaktiv importieren“ (ab 50 neuen Karten vorausgewählt); Fächer und Themen bieten Massen-Aktivierung/-Deaktivierung ohne FSRS-Verlust.
- [x] Verschachtelbare Ordner (`lern_ordner`) und `folder_id`/`pinned` auf `lern_faecher` mit Room-Migration 81 → 82, exportiertem Schema, `BackupDao`/`Backups.readBack` und Migrations-/Backup-Tests.
- [x] Startseite von Lernen & „Fächer verwalten“ zeigen angepinnte Fächer oben, erlauben Ordner-Navigation (inkl. Brotkrumen/Zurück), Ordner anlegen/umbenennen/verschieben/löschen sowie Fächer anpinnen/in Ordner verschieben.
- [x] Schlagwörter unten in Lernen starten eingeklappt, lassen sich aufklappen und durchsuchen; auch „Schlagwörter verwalten“ ist durchsuchbar.
- [x] Im Fach gibt es eine Suchfunktion innerhalb der deaktivierten (inaktiven) Karten, über die sich einzelne Karten gezielt aktivieren lassen.
- [x] Unit-Tests, Backup-Tests und `:app:lintDebug` sind grün.

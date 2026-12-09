# Slices

Vertikale Slices aus [SPEC.md](../../SPEC.md). Jede Datei entspricht einem GitHub-Issue mit derselben Nummer; Sammel-Issues: #29 **EmilysHub v1** (Etappen 1–7), #49 **EmilysHub v1.1** (Etappe 8), #64 **Etappe 10**, #77 **Etappe 11**, #85 **Etappe 12**, #86 **Etappe 13**, #110 **Etappe 14**, #122 **Etappe 15**, #135 **Etappe 16**, #142 **Etappe 17**, #160 **Etappe 18**, #167 **Etappe 19**, #182 **Etappe 20** und #194 **Etappe 21**; Etappe 9 hat keins.

## Etappe 1 – Grundgerüst & Sicherheit

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 01 | [Projektgerüst](01-projektgeruest.md) | 🤖 | – |
| 02 | [Signierte Release-APK](02-release-signierung.md) | 🙋 | 01 |
| 03 | [Verschlüsselte Datenbank](03-verschluesselte-datenbank.md) | 🤖 | 01 |
| 04 | [App-Sperre & Design-Umschalter](04-app-sperre.md) | 🤖 | 03 |

## Etappe 2 – Routinen & Erinnerungen

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 05 | [Einfache Routine anlegen & abhaken](05-einfache-routine.md) | 🤖 | 03 |
| 06 | [Wiederholungsregeln & mehrere Uhrzeiten](06-wiederholungsregeln.md) | 🤖 | 05 |
| 07 | [Erinnerungs-Pop-up zur Uhrzeit](07-erinnerungs-popup.md) | 🤖 | 05 |
| 08 | [„Später“ & Wiederholungs-Erinnerungen](08-spaeter-und-nachfassen.md) | 🤖 | 07 |
| 09 | [Vollbild-Alarm pro Routine](09-vollbild-alarm.md) | 🤖 | 07 |
| 10 | [Zeitfenster & automatisch „verpasst“](10-zeitfenster-und-verpasst.md) | 🤖 | 07 |
| 11 | [Priorität, Checkliste, Pausieren & Archivieren](11-routinen-extras.md) | 🤖 | 05 |
| 12 | [Gemeinsame Tags](12-gemeinsame-tags.md) | 🤖 | 05 |

## Etappe 3 – Orte

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 13 | [WLAN-Orte verwalten](13-wlan-orte.md) | 🤖 | 03 |
| 14 | [Ortsgebundene Routinen (WLAN)](14-ortsgebundene-routinen.md) | 🤖 | 10, 13 |
| 15 | [GPS-Orte mit Ankunftserkennung](15-gps-orte.md) | 🤖 | 14 |
| 16 | [Statusseite „Funktioniert alles?“](16-statusseite.md) | 🤖 | 07 |

## Etappe 4 – To-dos

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 17 | [To-dos](17-todos.md) | 🤖 | 11, 12 |
| 18 | [To-do-Erinnerungen zur Uhrzeit & am Ort](18-todo-erinnerungen.md) | 🤖 | 15, 17 |
| 30 | [Wiederkehrende To-dos](30-wiederkehrende-todos.md) | 🤖 | 17, 18, 20 |

## Etappe 5 – Wunschliste / Ziele

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 19 | [Wunschliste](19-wunschliste.md) | 🤖 | 12 |
| 20 | [Mehrstufige Ziele mit To-dos & Fortschritt](20-mehrstufige-ziele.md) | 🤖 | 17, 19 |
| 21 | [Routinen an Ziele hängen](21-routinen-an-zielen.md) | 🤖 | 20, 25 |

## Etappe 6 – Notizen

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 22 | [Notiz-Tabs & Markdown-Notizen](22-notiz-tabs-markdown.md) | 🤖 | 03 |
| 23 | [Verschachtelte Notiz-Ordner](23-notiz-ordner.md) | 🤖 | 22 |
| 24 | [Anpinnen & Verknüpfen von Notizen](24-anpinnen-und-verknuepfen.md) | 🤖 | 20, 23 |

## Etappe 7 – Statistik, Suche & Backups

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 25 | [Statistik: Streak, Kalender & Quoten](25-statistik.md) | 🤖 | 10, 11 |
| 26 | [Suche über alle Bereiche](26-suche.md) | 🤖 | 17, 19, 22 |
| 27 | [Verschlüsseltes Backup: Export & Import](27-backup-manuell.md) | 🤖 | 03 |
| 28 | [Automatisches tägliches Backup](28-backup-automatisch.md) | 🤖 | 27 |

## Etappe 8 – Erweiterungen (v1.1)

Abgestimmt im Interview vom 31.10.2026; Sammel-Issue #49. Die Reihenfolge der Nummern ist die vorgeschlagene Reihenfolge fürs Umsetzen.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 31 | [App-Icon: „E“ im Haus](31-icon-e-im-haus.md) | 🤖 | – |
| 32 | [„Wunschliste“ heißt „Ziele“](32-ziele-statt-wunschliste.md) | 🤖 | – |
| 33 | [Routine für heute auslassen („Heute nicht“)](33-heute-nicht.md) | 🤖 | – |
| 34 | [Wiederholungen begrenzen](34-wiederholungen-begrenzen.md) | 🤖 | – |
| 35 | [To-dos vorher in Heute („Demnächst“)](35-todos-vorher-in-heute.md) | 🤖 | – |
| 36 | [Vollbild-Wecker für To-dos](36-todo-wecker.md) | 🤖 | – |
| 37 | [Eigene Weckzeit für To-dos](37-todo-weckzeit.md) | 🤖 | 36 |
| 38 | [Name auf dem Sperrbildschirm](38-name-auf-sperrbildschirm.md) | 🤖 | 36 |
| 39 | [Klingelton je Routine und To-do](39-klingelton.md) | 🤖 | 36 |
| 40 | [Eigene Audiodatei als Ton](40-eigene-tondatei.md) | 🤖 | 39 |
| 41 | [Routinen koppeln: eine reicht](41-routinen-koppeln.md) | 🤖 | 33 |
| 42 | [Streak-Flamme in Heute](42-streak-flamme.md) | 🤖 | – |
| 43 | [Heatmap in Heute](43-heatmap.md) | 🤖 | – |
| 44 | [Haushaltsbuch: Buchungen, Kategorien, Monatsansicht](44-haushaltsbuch.md) | 🤖 | – |
| 45 | [Haushaltsbuch: Fixbuchungen](45-haushaltsbuch-fixbuchungen.md) | 🤖 | 44 |
| 46 | [Haushaltsbuch: Monatsabschluss & Archiv](46-haushaltsbuch-abschluss-archiv.md) | 🤖 | 44, 45 |
| 47 | [Haushaltsbuch: Budget je Kategorie](47-haushaltsbuch-budget.md) | 🤖 | 44, 46 |
| 48 | [Haushaltsbuch: Jahresübersicht](48-haushaltsbuch-jahresuebersicht.md) | 🤖 | 44 |

## Etappe 9 – Erweiterungen

Abgestimmt im Interview vom 02.11.2026.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 50 | [Haushaltsbuch: Saldo übertragen, Anfangssaldo & Knopf in Notizen](50-haushaltsbuch-saldo-uebertrag.md) | 🤖 | – |
| 51 | [Haushaltsbuch: voraussichtlicher Endsaldo](51-haushaltsbuch-voraussichtlicher-endsaldo.md) | 🤖 | 50 |
| 52 | [Haushaltsbuch: Fixbuchungen mit Ende](52-haushaltsbuch-fixbuchungen-mit-ende.md) | 🤖 | – |
| 53 | [Haushaltsbuch: Budget für einzelne Monate](53-haushaltsbuch-monatsbudget.md) | 🤖 | – |
| 54 | [Notizen: Archiv für Notizen und Ordner](54-notizen-archiv.md) | 🤖 | – |

## Etappe 10 – Sonstiges, Heute & Dokumentation

Abgestimmt im Interview vom 07.11.2026; Sammel-Issue #64. #55–#57 hängen nicht voneinander ab; die Dokumentation baut aufeinander auf.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 55 | [Sonstiges: Ziele wandern unter „Sonstiges“](55-sonstiges-mit-zielen.md) | 🤖 | – |
| 56 | [Heute: „€“ öffnet das Haushaltsbuch](56-heute-haushaltsbuch-knopf.md) | 🤖 | – |
| 57 | [Heute: Gestern nachtragen](57-heute-gestern-nachtragen.md) | 🤖 | – |
| 58 | [Dokumentation: eigener verschlüsselter Bereich mit Passwort & Fingerabdruck](58-doku-sperre.md) | 🤖 | 55 |
| 59 | [Dokumentation: Patienten, Archiv & Löschhinweis](59-doku-patienten.md) | 🤖 | 58 |
| 60 | [Dokumentation: Termine mit Dokumentation & Vorlage](60-doku-termine.md) | 🤖 | 59 |
| 61 | [Dokumentation: Tests zentral anlegen](61-doku-tests.md) | 🤖 | 58 |
| 62 | [Dokumentation: Testwerte am Termin & Verlauf](62-doku-messungen-und-verlauf.md) | 🤖 | 60, 61 |
| 63 | [Dokumentation im Backup, doppelt verschlüsselt](63-doku-backup.md) | 🤖 | 58 |

Die zurückgestellten **Assessmentbögen** wurden im Interview vom 08.11.2026 geklärt (Etappe 11); einen **Export** je Patient gibt es nicht.

## Etappe 11 – Dokumentation: Assessmentbögen

Abgestimmt im Interview vom 08.11.2026; Sammel-Issue #77. #66 braucht #65, weil sonst der Wortlaut der Bögen öffentlich gepusht würde. #67–#76 hängen nur an #66, nicht voneinander.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 65 | [Repo privat schalten](65-repo-privat.md) | 🙋 | – |
| 66 | [Bögen: Grundgerüst, Anamnesebogen & PHQ-9](66-boegen-grundgeruest.md) | 🤖 | 65 |
| 67 | [Bögen: Wirbelsäule](67-boegen-wirbelsaeule.md) | 🤖 | 66 |
| 68 | [Bögen: Untere Extremität – Knie & Hüfte](68-boegen-knie-huefte.md) | 🤖 | 66 |
| 69 | [Bögen: Untere Extremität – Fuß, Sprunggelenk & Übrige](69-boegen-fuss-sprunggelenk.md) | 🤖 | 66 |
| 70 | [Bögen: Obere Extremität](70-boegen-obere-extremitaet.md) | 🤖 | 66 |
| 71 | [Bögen: Schmerz](71-boegen-schmerz.md) | 🤖 | 66 |
| 72 | [Bögen: Psychosoziales](72-boegen-psychosoziales.md) | 🤖 | 66 |
| 73 | [Bögen: Kiefer / CMD](73-boegen-kiefer-cmd.md) | 🤖 | 66 |
| 74 | [Bögen: Neurologie](74-boegen-neurologie.md) | 🤖 | 66 |
| 75 | [Bögen: Schlafverhalten](75-boegen-schlaf.md) | 🤖 | 66 |
| 76 | [Bögen: Verschiedenes](76-boegen-verschiedenes.md) | 🤖 | 66 |

## Etappe 12 – Budget-Rechner, Abos & Sprachen

Abgestimmt im Interview vom 11.11.2026; Sammel-Issue #85. Gebaut wird in der Reihenfolge der Tabelle. #78, #79 und #81 hängen von nichts ab.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 78 | [Haushaltsbuch: Gesamtbudget & Budget-Rechner](78-haushaltsbuch-gesamtbudget-budget-rechner.md) | 🤖 | – |
| 79 | [Haushaltsbuch: Abos mit Kündigungsfrist](79-haushaltsbuch-abos.md) | 🤖 | – |
| 80 | [Abos: Erinnerung zum Kündigen & „Demnächst“ in Heute](80-abos-erinnerung.md) | 🤖 | 79 |
| 81 | [Sprachen: Sessions, Sprachen, Lehrer & Auswertung](81-sprachen-sessions.md) | 🤖 | – |
| 82 | [Sprachen: Themen & Prüfungen](82-sprachen-themen-pruefungen.md) | 🤖 | 81 |
| 83 | [Sprachen: Session-Notizen importieren – Textdatei, Foto, PDF](83-sprachen-import-anhaenge.md) | 🤖 | 81 |
| 84 | [Sprachen: Suche & Prüfungen an Zielen](84-sprachen-suche-ziele.md) | 🤖 | 82 |

## Etappe 13 – Absichern, Eingang, Heute, Ablauf-Modus & Vokabeltrainer

Aus dem Gutachten vom 12.11.2026; Sammel-Issue #86. Die Reihenfolge und die Entscheidungen zu #95, #96, #98, #104 und #109 sind vom 12.11.2026; die Einzelheiten der Slices sind nicht in einem Interview abgestimmt. Gebaut wird in der Reihenfolge der Tabelle. #91 und #92 sind der Rest von „UX 1“ und können auch später gebaut werden; #108 ist dran, sobald Heute merklich zäh wird.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 87 | [Editoren: Rückfrage statt stillem Verwerfen](87-editoren-rueckfrage.md) | 🤖 | – |
| 88 | [Notizen & Sessions: beim Verlassen von selbst speichern](88-notizen-sessions-selbstspeichern.md) | 🤖 | 87 |
| 89 | [Backups: ans Auslagern erinnern](89-backups-auslagern-erinnern.md) | 🤖 | – |
| 90 | [Versionsnummer aus dem Build, sichtbar in den Einstellungen](90-versionsnummer.md) | 🤖 | – |
| 91 | [Editoren: Titel im Fokus & „Speichern“ unten](91-editoren-fokus-speichern-unten.md) | 🤖 | – |
| 92 | [Routine & To-do: das Nötige zuerst, der Rest unter „Mehr Optionen“](92-editoren-das-noetige-zuerst.md) | 🤖 | 91 |
| 93 | [Eingang: Gedanken festhalten & einsortieren](93-eingang.md) | 🤖 | – |
| 94 | [Eingang: Kurzbefehl am App-Symbol](94-eingang-kurzbefehl.md) | 🤖 | 93 |
| 95 | [Eingang: Benachrichtigung mit Antwortfeld](95-eingang-benachrichtigung.md) | 🤖 | 93 |
| 96 | [Heute: Kopfzeile & drei Blöcke](96-heute-drei-bloecke.md) | 🤖 | – |
| 97 | [Heute: Menü je Eintrag – verschieben, öffnen, überspringen](97-heute-menue-je-eintrag.md) | 🤖 | 96 |
| 98 | [Erinnerungen: „Später“ für To-dos bis heute Abend und morgen früh](98-spaeter-fuer-todos.md) | 🤖 | – |
| 99 | [Flamme: bei null stehen bleiben, letzter Streak in der Statistik](99-flamme-bei-null.md) | 🤖 | – |
| 109 | [Gesamt-Streak: ab wann ein Tag zählt (Anzahl oder Quote), einstellbar](109-gesamt-streak-quote.md) | 🤖 | 99 |
| 100 | [Rettungsbildschirm, wenn sich die Daten nicht öffnen lassen](100-rettungsbildschirm.md) | 🤖 | – |
| 101 | [Ablauf-Modus: eine Routine Schritt für Schritt](101-ablauf-modus.md) | 🤖 | 97 |
| 102 | [Ablauf-Modus: Minuten je Schritt, Restzeit & laufende Benachrichtigung](102-ablauf-modus-zeit.md) | 🤖 | 101 |
| 103 | [Ablauf-Modus: Start aus Erinnerung und Vollbild-Alarm](103-ablauf-modus-start-aus-erinnerung.md) | 🤖 | 101 |
| 104 | [Vokabeltrainer: Karten, FSRS & Abfrage](104-vokabeltrainer-karten.md) | 🤖 | – |
| 105 | [Vokabeltrainer: Karten aus Session-Notiz und Textdatei](105-vokabeltrainer-karten-anlegen.md) | 🤖 | 104 |
| 106 | [Vokabeltrainer: Routine und Ziel zählen mit](106-vokabeltrainer-routine-und-ziel.md) | 🤖 | 104 |
| 107 | [Vokabeltrainer: Zahlen an Themen, Thema üben & Suche](107-vokabeltrainer-themen-suche.md) | 🤖 | 104 |
| 108 | [Heute & To-dos: nur laden, was gebraucht wird](108-nur-laden-was-gebraucht-wird.md) | 🤖 | – |

## Etappe 14 – Kleinigkeiten aus dem Gutachten

Die fünf kleinen Themen aus dem Gutachten vom 12.11.2026, die in Etappe 13 kein Ticket hatten; die offenen Fragen dazu sind am 14.11.2026 entschieden. Sammel-Issue #110. Keins hängt von einem anderen ab; gebaut wird in der Reihenfolge der Tabelle.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 111 | [Backup-Passwort ändern](111-backup-passwort-aendern.md) | 🤖 | – |
| 112 | [Orte: einen neuen Ort direkt im Feld anlegen](112-orte-im-feld-anlegen.md) | 🤖 | – |
| 113 | [Haushaltsbuch: ein Menü mit Text statt vier Symbolen](113-haushaltsbuch-menue.md) | 🤖 | – |
| 114 | [Untere Leiste: Tab-Namen bei großer Schrift ohne Umbruch](114-tab-namen-grosse-schrift.md) | 🤖 | – |
| 115 | [Abhängigkeiten: Dependabot schlägt neue Versionen vor](115-dependabot.md) | 🤖 | – |

## Etappe 15 – Tracking

Abgestimmt im Interview vom 15.11.2026; Sammel-Issue #122. Spezifikation §17. Gebaut wird in der Reihenfolge der Tabelle. Im öffentlichen Repo nur die allgemeine Funktion, nie persönliche Werte, Medikamente oder Beschwerden.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 123 | [eigener Bereich mit Passwort, Backup & „Akute Beschwerden?“](123-tracking-bereich.md) | 🤖 | – |
| 124 | [Morgen- und Abendeintrag, eigene Symptome & Nachtragen](124-tracking-tageseintraege.md) | 🤖 | 123 |
| 125 | [Grunddaten & Medikamente mit Zeitleiste](125-tracking-medikamente.md) | 🤖 | 124 |
| 126 | [Garmin-Werte über Health Connect & Stufen](126-tracking-garmin-health-connect.md) | 🤖 | 124 |
| 127 | [Stehtest-Assistent mit Auswertung](127-tracking-stehtest.md) | 🤖 | 125, 126 |
| 128 | [Ereignisse mit Puls-Timer & Hautangaben](128-tracking-ereignisse.md) | 🤖 | 127 |
| 129 | [Anstrengungen, Vorschläge, PEM- & Crash-Episoden](129-tracking-anstrengungen-episoden.md) | 🤖 | 125, 126 |
| 130 | [Wochenauswertung & Verlauf](130-tracking-wochenauswertung.md) | 🤖 | 127, 128, 129 |
| 131 | [Hinweise mit Quellen](131-tracking-hinweise.md) | 🤖 | 130 |
| 132 | [Arzt-Zusammenfassung als PDF](132-tracking-arzt-pdf.md) | 🤖 | 131 |
| 133 | [Fotos an Ereignissen](133-tracking-fotos.md) | 🤖 | 128 |

## Etappe 16 – Tracking, zweite Stufe

Abgestimmt im Interview vom 16.11.2026; Sammel-Issue #135. Spezifikation §17 (Garmin-Export, Monatsfragebogen). #140 kann sofort gebaut werden; der Garmin-Teil wartet auf den echten Export (#136). Kein Stability-Wert, er bleibt später möglich ([ohne-ticket.md](ohne-ticket.md) §1).

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 136 | [Garmin-Export: Struktur des echten Exports](136-garmin-export-struktur.md) | 🙋 | – |
| 137 | [Garmin-Export: Import der Tageswerte](137-garmin-export-import.md) | 🤖 | 136 |
| 138 | [Garmin-Export: FIT-Decoder & feine Werte](138-garmin-export-fit.md) | 🤖 | 136, 137 |
| 139 | [Garmin-Export: Wochenauswertung, Verlauf, Tagesansicht & PDF](139-garmin-export-anzeige.md) | 🤖 | 137, 138 |
| 140 | [Monatsfragebogen FUNCAP55](140-monatsfragebogen-funcap.md) | 🤖 | – |

## Etappe 17 – Vokabeltrainer: Bedienung & Erweiterungen

Aus der UX-Durchsicht des Vokabeltrainers vom 16.11.2026 (Commit 32ce029); nicht in einem Interview abgestimmt. Sammel-Issue #142. Erst die Verbesserungen (#143–#147), dann die Features; gebaut wird in der Reihenfolge der Tabelle. Die Entscheidungen zu #156 und #157 sind vom 16.11.2026; Slices mit Schemaänderung (#153–#157) nacheinander. Hausaufgaben aus der Session-Notiz bekommen bewusst kein Ticket.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 143 | [Vokabeltrainer: fällig und neu getrennt zählen](143-vokabeln-startseite-faellig-neu.md) | 🤖 | – |
| 144 | [Vokabeltrainer: Kartenliste mit voller Breite für Vorder- und Rückseite](144-vokabeln-kartenliste-zeilen.md) | 🤖 | – |
| 145 | [Vokabeltrainer: letzte Antwort zurücknehmen](145-vokabeln-antwort-zuruecknehmen.md) | 🤖 | – |
| 146 | [Vokabeltrainer: Karte aus der Abfrage heraus ändern](146-vokabeln-karte-aus-abfrage-aendern.md) | 🤖 | – |
| 147 | [Vokabeltrainer: Bilanz am Ende der Runde und weiter zur nächsten Sprache](147-vokabeln-ende-der-runde.md) | 🤖 | – |
| 148 | [Vokabeltrainer: Prüfung üben](148-vokabeln-pruefung-ueben.md) | 🤖 | – |
| 149 | [Vokabeltrainer: hakende Karten erkennen](149-vokabeln-hakende-karten.md) | 🤖 | – |
| 150 | [Vokabeltrainer: Übe-Bilanz und Vorschau in der Auswertung](150-vokabeln-uebe-bilanz.md) | 🤖 | – |
| 151 | [Sprachen: Tempo bis zur Prüfung](151-sprachen-pruefungsplan.md) | 🤖 | – |
| 152 | [Eingang: als Karte einsortieren](152-eingang-als-karte.md) | 🤖 | – |
| 153 | [Vokabeltrainer: Antwort eintippen](153-vokabeln-antwort-eintippen.md) | 🤖 | – |
| 154 | [Vokabeltrainer: Vokalzeichen in der Abfrage ausblenden](154-vokabeln-vokalzeichen-ausblenden.md) | 🤖 | – |
| 155 | [Vokabeltrainer: Beispielsatz mit Lücke](155-vokabeln-beispielsatz.md) | 🤖 | – |
| 156 | [Vokabeltrainer: Rückstand nach einer Pause verteilen](156-vokabeln-rueckstand-verteilen.md) | 🤖 | 143 |
| 157 | [Vokabeltrainer: Vorlesen mit der Sprachausgabe des Handys](157-vokabeln-sprachausgabe.md) | 🤖 | – |
| 158 | [Heute: Vokabeln üben aus der oberen Leiste](158-heute-vokabeln-ueben.md) | 🤖 | – |

## Etappe 18 – Mein Warum

Ein Board mit den Gründen, weiterzuleben (SPEC.md §18), am 24.11.2026 mit der Nutzerin abgestimmt. Sammel-Issue #160. Nacheinander gebaut; #161 und #162 zählen die Schema-Version hoch.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 161 | [Mein Warum: Board mit Text-Gründen](161-mein-warum-board.md) | 🤖 | – |
| 162 | [Mein Warum: Gründe mit Foto](162-mein-warum-fotos.md) | 🤖 | 161 |
| 163 | [Mein Warum: Schriften und Farben](163-mein-warum-schriften-farben.md) | 🤖 | 162 |
| 164 | [Mein Warum: als Bild exportieren](164-mein-warum-export.md) | 🤖 | 163 |

## Etappe 19 – Entlastung, Vokabeln & Rückblick

Aus der Durchsicht der App vom 30.11.2026; die Nutzerin hat den Ideen zugestimmt und die offenen Einzelheiten am selben Tag mit abgestimmt. Sammel-Issue #167. Nacheinander gebaut, weil #168, #169, #172, #174, #175 und #177 die Schema-Version hochzählen; #176 hat niedrige Priorität, #177 kommt zuletzt.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 168 | [Heute: Schontag](168-schontag.md) | 🤖 | – |
| 169 | [Routinen: Tracking-Eintrag direkt aus der Routine öffnen](169-tracking-aus-routine.md) | 🤖 | – |
| 170 | [Heute: Wochenrückblick](170-wochenrueckblick.md) | 🤖 | – |
| 171 | [Eingang: Datum und Uhrzeit im Text erkennen](171-eingang-datum-erkennen.md) | 🤖 | – |
| 172 | [Vokabeltrainer: Wortwurzel als Feld, mit Wortfamilie](172-vokabeln-wurzel.md) | 🤖 | – |
| 173 | [Vokabeltrainer: Lernstand in die Vokabeldatei schreiben](173-vokabeln-lernstand-in-datei.md) | 🤖 | – |
| 174 | [Vokabeltrainer: Vokalzeichen bei sicheren Karten weglassen](174-vokalzeichen-bei-sicheren-karten.md) | 🤖 | – |
| 175 | [Vokabeltrainer: Hör-Abfrage (optional)](175-hoer-abfrage.md) | 🤖 | – |
| 176 | [Mein Warum: ruhige Diashow (niedrige Priorität)](176-mein-warum-diashow.md) | 🤖 | – |
| 177 | [Mein Warum: Plan für schwere Momente](177-mein-warum-plan.md) | 🤖 | – |

## Etappe 20 – Energie & schnelles Einsortieren

Aus der Durchsicht von Code und App vom 01.12.2026; die Nutzerin hat zwei der vorgeschlagenen Features gewählt und die offenen Einzelheiten am selben Tag abgestimmt. Sammel-Issue #182. #183 zählt die Schema-Version hoch und kommt zuerst; #184 und #185 bauen darauf auf, #186 und #189 sind unabhängig.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 183 | [Heute: Energie je Routine und To-do, mit Tagesbudget](183-energie-je-eintrag.md) | 🤖 | – |
| 184 | [Heute: Energie im Schontag-Dialog und im Wochenrückblick](184-energie-schontag-wochenrueckblick.md) | 🤖 | 183 |
| 185 | [Tracking: schwere Einträge als Vorschlag einer Anstrengung](185-tracking-vorschlag-aus-energie.md) | 🤖 | 183 |
| 186 | [Eingang: erkannten Termin in einem Tippen als To-do anlegen](186-eingang-todo-mit-einem-tippen.md) | 🤖 | – |
| 189 | [Heute: großer Knopf für Morgen- und Abendeintrag](189-heute-tracking-knopf.md) | 🤖 | – |

## Etappe 21 – Bereich Lernen & Grammatik in Sprachen

Abgestimmt im `/grill-with-docs`-Interview am 07.12.2026 (23 Entscheidungen, Glossar in [CONTEXT.md](../../CONTEXT.md), [ADR 0005](../adr/0005-lernen-beside-sprachen-shared-engine.md), [ADR 0006](../adr/0006-review-logs-in-backup-record-of-their-own.md), [ADR 0007](../adr/0007-lernbilder-in-ablage-single-file-backup.md)). Spezifikations- und Sammel-Issue #194. #195 und #196 sind sofort startbar; alle weiteren Abhängigkeitskanten stehen auch nativ auf GitHub.

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 195 | [Backup: Gepuffertes Schreiben & Antwort-Protokolle als eigenen Record auslagern (ADR 0006)](195-backup-protokolle-eigener-record.md) | 🤖 | – |
| 196 | [Lernkern: Gemeinsame FSRS-6-, Teilfragen-, Runden-Logik & Zufalls-Naht herauslösen](196-lernkern-fsrs-teilfragen-runden.md) | 🤖 | – |
| 197 | [Lernen: Grundgerüst unter Sonstiges mit Fächern, Themen, Lückentext-Karten & Üben](197-lernen-grundgeruest-lueckentext.md) | 🤖 | 195, 196 |
| 198 | [Lernen: Prüfungen, bereichsinterne Schlagwörter & Auswertung](198-lernen-pruefungen-schlagwoerter-auswertung.md) | 🤖 | 197 |
| 199 | [Lernen: Einbindung in Heute, Routinen, Ziele, Wochenrückblick & eigene Pausen-Grenzen](199-lernen-integration-heute-routinen-ziele-grenzen.md) | 🤖 | 198 |
| 200 | [Lernen: JSON-Lerndatei-Abgleich (stabile Schlüssel, „Neu einplanen“) & Notiz-Übernahme](200-lernen-lerndatei-abgleich-notizen.md) | 🤖 | 198 |
| 201 | [Tools: Deterministische PC-Konverter für CSV/Calc und Anki .apkg → Lerndatei](201-tools-konverter-csv-anki.md) | 🤖 | 200 |
| 202 | [Sprachen: Planung auf Teilfragen-Struktur umstellen (Migration, Alt-Backups & py-fsrs-Export)](202-sprachen-migration-teilfragen.md) | 🤖 | 195, 196 |
| 203 | [Sprachen: Grammatik-Lückentext (strenge Vokalzeichen & Endungs-Chips) & Zielsprache in der Hör-Abfrage](203-sprachen-grammatik-lueckentext-vokalzeichen.md) | 🤖 | 202 |
| 204 | [Beide: Kartentyp Reihenfolge & Ablauf (Physiologie/Notfall-Algorithmen & Satzbau aus Beispielsatz)](204-kartentyp-reihenfolge-ablauf.md) | 🤖 | 200, 202 |
| 205 | [Lernen: Symptom-Screening & Differentialdiagnose (Red-Flag-Ampel, schrittweise Aufdeckung, Leitlinien-Hinweis)](205-lernen-symptom-screening-differentialdiagnose.md) | 🤖 | 200 |
| 206 | [Beide: Tabellen- und Paradigmenkarten (zeilen- & zellenweise ohne Verraten)](206-kartentyp-tabellen-paradigmen.md) | 🤖 | 200, 202 |
| 207 | [Lernen: Regelkreise & Vorhersagen (Prediction Tables DR/RR/SS auf Compose Canvas)](207-lernen-regelkreise-prediction-tables.md) | 🤖 | 200 |
| 208 | [Lernen: Generator-Rahmen (Lösungsbeispiele & 3–5er Mini-Serie) + Physiologie- & Notfall-Score-Generatoren](208-lernen-generatoren-physiologie-notfall.md) | 🤖 | 197 |
| 209 | [Lernen & Tools: Pharmakologie INN-Wirkstoffstamm-Generator + BfArM/WIdO-ATC-PC-Konverter](209-lernen-tools-pharma-inn-atc.md) | 🤖 | 200, 208 |
| 210 | [Sprachen: Arabisch-Generatoren (Verbformen inkl. Form VIII & Zahl/Gezähltes + Vokabeldatei-Felder)](210-sprachen-generatoren-arabisch.md) | 🤖 | 203, 208 |
| 211 | [Beide: Vertiefungs-Kartentypen (Erklärkarten, Fehler finden, Fallbeispiele) & Tageslimit für Anspruch = schwer](211-beide-vertiefung-erklaeren-fehler-faelle.md) | 🤖 | 200, 202 |
| 212 | [Beide: Leichtes Üben (Auswahl ohne FSRS), gemischte Themen-Runde, Vorab-Fragen & Themen-Voraussetzungen](212-beide-auswahl-mischen-vorab-voraussetzungen.md) | 🤖 | 198, 202 |
| 213 | [Lernen: Offline-Sprachausgabe & augenschonender Hör-Modus (Standard Deutsch + Überschreibung je Fach/Thema)](213-lernen-offline-sprachausgabe-hoermodus.md) | 🤖 | 197 |
| 214 | [Lernen: Lernbilder in der Ablage & Bildverdeckung am Handy (ADR 0007)](214-lernen-lernbilder-bildverdeckung.md) | 🤖 | 197 |
| 215 | [Lernen & Tools: Gehärteter 2-Pass-.zip-Abgleich für Lernbilder & Anki-Image-Occlusion-Konverter](215-lernen-tools-zip-abgleich-anki-occlusion.md) | 🤖 | 201, 214 |

## Einzeltickets

| # | Slice | Art | Blockiert durch |
|---|---|---|---|
| 141 | [Vokabeltrainer: Karten in beide Richtungen abfragen](141-vokabeln-beide-richtungen.md) | 🤖 | – |
| 159 | [To-dos: „Am Wochenende“ gilt Samstag und Sonntag](159-todos-wochenende.md) | 🤖 | – |
| 165 | [Vokabeltrainer: Vokabeldatei abgleichen](165-vokabeln-vokabeldatei-abgleichen.md) | 🤖 | – |
| 166 | [Vokabeltrainer: nicht gewusste Karten nach Verlassen weiter üben](166-vokabeln-nicht-gewusste-ueben.md) | 🤖 | – |
| 178 | [Vokabeltrainer: Protokoll der Antworten als Datei exportieren](178-vokabeln-protokoll-export.md) | 🤖 | – |
| 188 | [Build: Prüfsummen der Abhängigkeiten festhalten](188-build-pruefsummen.md) | 🤖 | – |
| 216 | [Lernen: Fächer-Ordner & Anpinnen, inaktive Karten (Suche & aktivieren), Schlagwörter eingeklappt & durchsuchbar](216-lernen-ordner-anpinnen-inaktiv-suche.md) | 🤖 | 200 |
| 217 | [Lernen: Schneller Kartenwechsel nach dem Bewerten in der Runde](217-lernen-kartenwechsel-performance.md) | 🤖 | 199 |

## Ohne Ticket

Was aus dem Gutachten noch kein Ticket hat, steht in [ohne-ticket.md](ohne-ticket.md), mit Befund, Fundstelle und Vorschlag, damit es sich in einem neuen Chat aufgreifen lässt.

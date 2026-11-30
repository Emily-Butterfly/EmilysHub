# Ohne Ticket

Themen aus dem Gutachten vom 12.11.2026, die noch kein Ticket haben. Jedes steht hier mit Befund, Fundstelle und Vorschlag, damit es sich in einem neuen Chat aufgreifen lässt, ohne das Gutachten noch einmal zu lesen.

**So geht es weiter:** Ein Thema wird ein Ticket wie die anderen (`docs/agents/issue-tracker.md`: GitHub-Issue und Datei `docs/issues/NN-*.md` mit derselben Nummer, Zeile in `README.md`), oder es wird, wenn es klein ist, mit einem anderen Ticket zusammen erledigt. Danach verschwindet es aus dieser Datei. Was unter „Zu entscheiden“ steht, braucht vorher eine Antwort von Emily.

Das Gutachten: https://claude.ai/artifact/49Q6Zngame3CUwHUE5S2nF. Die Tickets der Etappe 13 hängen an #86; die übrigen kleinen Themen aus dem Gutachten sind seit dem 14.11.2026 die Etappe 14 (#110).

## 1. Tracking: Stability-Wert (später)

- **Stand:** Die zweite Stufe von Tracking (Garmin-Export mit HRV, Monatsfragebogen FUNCAP55) ist seit dem Interview vom 16.11.2026 die Etappe 16 ([SPEC.md](../../SPEC.md) §17, Sammel-Issue in [README.md](README.md)). Ein Stability-Wert kommt dort nicht vor, weder als Note noch als Faktorkarten.
- **Offen gehalten:** Er soll später möglich bleiben. Die Faktoren, die Visible nennt (Ruhepuls am Morgen, Nacht-HRV, Schlafqualität, Symptome des Vorabends), liegen je Tag in der Tracking-Datenbank; die HRV ungerundet. Gewichte, Schwellen und Aggregation von Visible sind nicht öffentlich (`docs/research/visible-apk-hrv-symptomtracking.md` §5), daher wäre er eine eigene, versionierte Berechnung („Stability V1“) mit eigenem Namen und Tests, gekennzeichnet als eigene Festlegung.
- **Zu entscheiden, wenn es so weit ist:** Faktorkarten oder Note 1–5, Baseline (Zeitraum, Spannweite), Umgang mit fehlenden Faktoren; Hinweis- oder nur Anzeigewert.
- **Öffentliches Repo:** In Spezifikation, Tickets, Code und Tests nur die allgemeine Funktion, nie persönliche Werte, Medikamente oder Beschwerden (§17, Grundsatz).

## 2. Haushaltsbuch: Kontoauszug einlesen (später)

- **Stand:** Am 30.11.2026 in der Durchsicht der App vorgeschlagen; die Nutzerin will es für später festhalten, noch ohne Ticket.
- **Befund:** Jede Buchung wird im Haushaltsbuch (SPEC.md §13) von Hand eingetragen; nur Fixbuchungen kommen von selbst.
- **Vorschlag:** Den CSV-Export der Bank über den Dateiwähler einlesen (ohne Internet, §9), mit einer Vorschau wie beim Abgleich der Vokabeldatei (#165) und Regeln für Kategorien („REWE → Lebensmittel“), die die App sich merkt; schon Eingetragenes (gleicher Tag, gleicher Betrag) wird erkannt und nicht verdoppelt.
- **Zu entscheiden, wenn es so weit ist:** welche Bank bzw. welches CSV-Format; ob Fixbuchungen mit eingelesenen Buchungen zusammengeführt werden; wie Regeln angelegt und geändert werden.

## 3. Vokabeltrainer: eigene FSRS-Parameter (später)

- **Stand:** Am 30.11.2026 mit der Nutzerin festgehalten, beim Schließen der Etappe 17 (#142), deren Abschluss danach fragte. Das Protokoll lässt sich seit #178 je Sprache als Datei im Format von `py-fsrs` exportieren.
- **Befund:** Die App plant fest mit den 21 Standardparametern von FSRS-6 (#104; `docs/research/spaced-repetition.md`). Ob sie zu den eigenen Karten passen, zeigt erst das eigene Protokoll (§11 dort).
- **Wann:** sobald eine Sprache mindestens 512 Antworten hat; darunter gibt der Optimierer von `py-fsrs` 6.3.4 die Standardparameter zurück (`optimizer.py`, `mini_batch_size`).
- **Vorschlag:** Die Nutzerin exportiert das Protokoll; die Parameter werden außerhalb der App mit dem Optimierer von `py-fsrs` gerechnet. Die App bekommt je Sprache „eigene Parameter“ (21 Zahlen, eingefügt oder aus einer Datei, mit Prüfung der Grenzen), mit „Standard wiederherstellen“; danach werden die Karten aus dem Protokoll neu durchgerechnet (§10 dort).
- **Zu entscheiden, wenn es so weit ist:** je Sprache oder für alle; ob neu durchgerechnet wird oder nur künftige Antworten mit den neuen Parametern planen; ob die Behaltensquote (90 %) dabei einstellbar wird, was eine feste Entscheidung von #104 berührt.

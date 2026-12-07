# EmilysHub – Spezifikation

Persönliche, vollständig offline arbeitende Android-App als zentrale Anlaufstelle für Routinen, Erinnerungen, To-dos, Ziele, Notizen, Haushaltsbuch, Sprachunterricht und eine gesperrte Dokumentation zu Patienten.

## 1. Grundlagen

| Thema | Entscheidung |
|---|---|
| Zielgerät | Samsung Galaxy A52 5G, Android 14 (One UI 6) |
| Mindestversion | Android 11 (API 30) |
| Technik | Kotlin, Jetpack Compose, Room + SQLCipher |
| Sprache | Deutsch |
| Name | EmilysHub |
| Icon | Haus mit ausgestanztem „E“ (schlichte Blockform), adaptives Icon mit einfarbiger Variante, selbst erstellt (keine externen Grafiken); das Symbol in der Statusleiste zeigt dasselbe |
| Farben | Festes Farbschema: hell = Flieder, dunkel = Lila (kein Material You) |
| Hell/Dunkel | Folgt dem System, in der App umstellbar |

### Navigation

Untere Leiste mit den Tabs **Heute · Routinen · To-dos · Notizen · Sonstiges**.
Startbildschirm ist **Heute**. **Sonstiges** ist eine Liste mit **Ziele** (§6; hieß bis v1 „Wunschliste“ und war bis Etappe 10 ein eigener Tab), **Dokumentation** (§14), **Sprachen** (§15), **Tracking** (§17) und **Mein Warum** (§18). Alle öffnen im Tab: Die untere Leiste bleibt, der Zurück-Pfeil führt zur Liste. Ziele, Sprachen und Mein Warum bleiben beim Wechsel des Tabs offen, Dokumentation und Tracking sperren sich dabei (§14, §17). Orte, Statusseite, Backups und Sicherheit liegen in den **Einstellungen**. Das **Haushaltsbuch** (§13) öffnet im Tab Notizen ein Knopf in der Mitte der oberen Leiste, direkt unter der Kamera: 1/4 der Bildschirmbreite, beschriftet „Haushaltsbuch“, bei zu wenig Platz „€“. In Heute öffnet es ein kleines „€“ links neben der Flamme. Der **Eingang** (§16) hat seine Zeile oben in Heute.

### Heute-Übersicht

- **Kopfzeile** mit dem Datum und dem Stand des Tages („Fr., 23. Okt. · 2 von 13 erledigt“), darunter **„Schontag“** (unten)
- Direkt unter der Kopfzeile, noch vor der Zeile des Eingangs, ein **großer Knopf** über die ganze Breite, gefüllt: von 6:00 bis 9:59 **„Morgeneintrag“**, von 20:00 bis 23:59 **„Abendeintrag“**, sonst keiner. Er öffnet Tracking (nach dessen Sperre, §17) direkt im Morgen- bzw. Abendeintrag des Tages, wie „Öffnet in Tracking“ einer Routine (§2); Zurück führt nach Heute. Wird der Eintrag über den Knopf oder über eine Routine mit „Öffnet in Tracking“ gespeichert, verschwindet der Knopf bis zum nächsten Zeitfenster. Heute merkt sich dafür nur, dass der Eintrag des Tages über die App gespeichert wurde, nichts aus Tracking; das bleibt auf dem Gerät, nicht im Backup. Ein direkt in Tracking gemachter Eintrag ist Heute nicht bekannt: Der Knopf bleibt dann im Zeitfenster stehen. Auch am Schontag, nicht in „Gestern nachtragen“. Über eine Grenze des Zeitfensters erscheint oder verschwindet er, während Heute offen ist.
- Unter der Kopfzeile, nach dem großen Knopf, **„Energie heute: 7“**: die Summe der Energie (§2, §5; leicht 1 · mittel 2 · schwer 3) aller Einträge des Tages, Offenes und Erledigtes (eine erledigte Routine mit der Energie, mit der sie erledigt wurde, §8), auch Verpasstes, ohne Übersprungenes (auch durch eine gekoppelte Routine), Ruhendes (Schontag) und Weggelassenes („Heute nicht“). Jeder Eintrag zählt nur für seinen eigenen Tag: ein To-do für den Tag, an dem es fällig ist (ein überfälliges nicht noch einmal), eine Routine für den Tag ihrer Fälligkeit (eine des Vortags, deren Zeitfenster noch läuft, nicht noch einmal heute). Ohne einen solchen Eintrag mit Energie fehlt die Zeile. Mit einem **Energie-Budget pro Tag** (Einstellungen, Heute: aus (Standard) oder 1–30, bleibt auf dem Gerät wie die Einstellung zum Gesamt-Streak, §8) heißt sie „Energie heute: 7 von 10“. Darüber keine Warnfarbe, kein Hinweis, keine Benachrichtigung: die Zahl sagt es („12 von 10“).
- Ein Eintrag mit Energie nennt sie in seiner kleinen Zeile über dem Namen („13:00 · mittel“, „To-do · schwer“); die Listen der Tabs Routinen und To-dos zeigen sie nicht
- Die Zeile des **Eingangs** (§16): ein Gedanke, mit Enter festgehalten; darunter „Eingang (3)“, solange etwas darin liegt
- Alle heute fälligen Routinen und To-dos, direkt abhakbar, in **drei Blöcken** (unten)
- Einträge, die auf das Erreichen eines Ortes warten
- Angepinnte Notizen
- Abschnitt **Demnächst**: To-dos, die schon vor ihrer Fälligkeit gezeigt werden (§5), und Abos, deren Kündigungsfrist näher rückt (§13)
- **Heatmap** der letzten 6 Monate unter den Einträgen: je Tag ein Kästchen, je mehr Routinen und To-dos erledigt, desto kräftiger
- **Flamme** in der oberen Leiste mit den Tagen des Gesamt-Streaks (§8); grau mit dem Streak bis gestern, solange der heutige Tag noch nicht zählt, und grau mit „0“, wenn kein Streak läuft; es gibt sie, sobald in der Geschichte etwas für oder gegen einen Tag zählt; Tippen öffnet die Statistik
- **„€“** in der oberen Leiste links neben der Flamme: öffnet den laufenden Monat im Haushaltsbuch (§13)
- **„Vokabeln üben“** in der oberen Leiste links vom „€“ (Sprach-Symbol A/文, ohne Zahl): nur solange eine nicht archivierte Sprache heute im Tagespensum noch Offenes hat (§15). Bei einer Sprache öffnet Tippen ihre Abfrage, bei mehreren ein kleines Menü „Arabisch (18) · Italienisch (12)“, das meiste Offene zuerst, bei gleich viel nach Name. Zurück aus der Abfrage führt nach Heute. Nicht in „Gestern“
- **„‹ Gestern“** über der Liste: der Vortag zum Nachtragen (unten)
- **„Deine Woche“** von Sonntag 16:00 bis Montag Mitternacht, unter den Warnbannern: öffnet den **Wochenrückblick** der Woche (Mo–So), die gerade endet bzw. endete (§8). Keine Benachrichtigung, keine Erinnerung.
- Warnbanner bei fehlenden Berechtigungen, fehlgeschlagenem oder veraltetem Backup und wenn die Backups zu lange nicht vom Handy wegkopiert wurden (§10)

### Schontag

- An einem schlechten Tag (Crash, PEM, krank) macht ein Tippen auf „Schontag“ in der Kopfzeile den Tag zum **Schontag**, mit kurzer Bestätigung („Heute ist ein Schontag. Routinen ruhen, keine Serie bricht.“). Er gilt für den ganzen Tag und lässt sich bis Mitternacht mit „Zurücknehmen“ zurücknehmen.
- Am Schontag **ruhen** alle Routinen ohne den Haken „Auch am Schontag“ (§2): Was von ihnen an dem Tag offen, verpasst oder ausgelassen ist, gilt wie ein pausierter Tag, ohne Erinnerung und Vollbild-Alarm, nicht verpasst. Schon Erledigtes und Übersprungenes bleibt, wie es ist; Ruhendes steht unter „Schon vorbei“ („2 ruhen“), zählt nicht im Stand der Kopfzeile und lässt sich trotzdem abhaken.
- Gibt es beim Setzen To-dos von heute (ohne überfällige), fragt ein Dialog nach ihnen, je eins zum Ankreuzen, keins vorab angekreuzt; jedes nennt seine Energie (§5, „Rezept abholen · mittel“), die mit Energie stehen zuerst, die schwersten oben, dann die ohne: Die angekreuzten wandern auf morgen (die Uhrzeit bleibt), der Rest bleibt; danach bietet eine Leiste „Rückgängig“ wie beim Verschieben. Ohne To-dos von heute kein Dialog.
- Auch für **gestern** zu setzen und zurückzunehmen, in „Gestern nachtragen“ (unten), denn an einem Crash-Tag öffnet man die App oft gar nicht; dort ohne Dialog.
- Zurückgenommen kommen die Routinen wieder, deren Zeitfenster noch läuft, mit ihren Erinnerungen; die anderen sind verpasst.
- Ein Schontag zählt für keine Serie und bricht keine (§8). Im Vokabeltrainer nimmt das Tagespensum an ihm keine neuen Karten; Fälliges bleibt übbar, muss aber nicht (§15).

### Drei Blöcke

- **Überfällig (n)**: ganz oben eine einzelne Zeile mit der Zahl der überfälligen To-dos; Antippen klappt sie auf, die am längsten überfälligen zuerst. Zugeklappt bei jedem Öffnen von Heute.
- **Jetzt und als Nächstes**: alles, was heute noch offen ist: die To-dos des Tages ohne Uhrzeit, dann Routinen und To-dos mit Uhrzeit, nach ihr. Dazu gehört auch, was seine Uhrzeit schon hinter sich hat, solange es offen ist.
- **Schon vorbei**: zugeklappt, mit einer Zeile wie „3 erledigt · 1 verpasst“: Erledigtes, Übersprungenes, Ausgelassenes, durch eine gekoppelte Routine Erledigtes und Verpasstes, nach Uhrzeit. Aufgeklappt lässt sich zurücknehmen, was sich zurücknehmen lässt. Eine verpasste Routine zeigt ihre Checkliste nicht.
- Was abgehakt wird, wandert nach „Schon vorbei“; eine Leiste bietet „Rückgängig“. Eine Routine mit Checkliste bleibt oben, bis ihr letzter Unterpunkt abgehakt ist.
- Ist nichts mehr offen, sagt der mittlere Block das („Für heute ist alles erledigt“).
- Der Stand in der Kopfzeile zählt die Einträge des Tages ohne Übersprungenes; erledigt ist, was abgehakt ist.
- Der Vortag (unten) bleibt eine Liste ohne Blöcke.

### Menü je Eintrag

- Jeder Eintrag in Heute hat ein Menü, auch per langem Druck. Antippen der Zeile hakt weiter ab.
- **To-do**: „Morgen · Am Wochenende · Nächste Woche · Datum wählen · Öffnen“. Verschieben ändert nur das Datum der Fälligkeit, die Uhrzeit bleibt; danach bietet eine Leiste „Rückgängig“. „Am Wochenende“ ist der kommende Samstag (an einem Samstag oder Sonntag der nächste), und das To-do gilt dann das ganze Wochenende: Samstag und Sonntag steht es bei Heute als To-do von heute, mit seiner Uhrzeit nur am Samstag; überfällig ist es erst ab Montag. Ein über „Datum wählen“ gewählter Samstag ist nur dieser Tag; ein anderes Datum, im Menü oder im Editor, hebt das Wochenende auf. „Nächste Woche“ ist der kommende Montag. Dasselbe Menü haben die To-dos im Tab To-dos.
- **Routine**: „Überspringen · Heute nicht · Öffnen“; einen eigenen Knopf „Überspringen“ hat die Zeile nicht mehr. Eine offene Routine mit Checkliste zeigt dort „Starten“ (§2, Ablauf-Modus).
- „Öffnen“ führt in den Editor.

### Gestern nachtragen

- „‹ Gestern“ zeigt den Vortag, deutlich markiert („Gestern, Fr. 6. Nov. – nachtragen“), mit „Heute ›“ zurück; die Zurück-Taste führt ebenfalls zurück. Es geht nur einen Tag zurück.
- Gezeigt werden nur die Routinen und To-dos des Vortags, ohne Demnächst, angepinnte Notizen, Heatmap und Warnbanner.
- Verpasste, ausgelassene und noch offene Routinen lassen sich als erledigt abhaken, offene To-dos ebenso; der Haken lässt sich wieder entfernen. Überspringen und „Heute nicht“ gibt es dort nicht.
- Unter der Kopfzeile „Energie gestern: 7“ (mit Budget „7 von 10“), gezählt wie in Heute
- Unter der Kopfzeile „Schontag“: macht den Vortag nachträglich zum Schontag (oben), ohne Dialog; „Zurücknehmen“ nimmt ihn zurück, ruhende Routinen sind dann wieder verpasst. Ruhende Routinen lassen sich auch dort abhaken; ohne Haken ruhen sie wieder.
- Nachgetragenes zählt voll als erledigt am Vortag: für Streak, Flamme, Statistik und Heatmap, ohne Sondermarkierung. Ein To-do gilt als gestern erledigt; bei Wiederholung „ab Erledigung“ rechnet der nächste Termin ab gestern.
- Wechsel des Tabs oder ein neuer Start der App zeigt wieder den heutigen Tag.

## 2. Routinen

| Feld | Details |
|---|---|
| Name | Pflicht |
| Beschreibung | Optional |
| Uhrzeiten | Eine oder mehrere pro Tag |
| Wiederholung | Täglich, bestimmte Wochentage, alle X Tage, einmalig; außer bei „einmalig“ endet sie nie oder an einem Datum (einschließlich), danach wandert die Routine ins Archiv |
| Orte | Keiner („überall“), einer oder mehrere; gilt an einem beliebigen davon |
| Nachhol-Zeitfenster | Pro Routine einstellbar, Standard 4 Stunden; alternativ Checkbox „bis Mitternacht“ |
| Vollbild-Alarm | An/aus pro Routine (Standard: aus) |
| Ton | Ton der Erinnerung und des Vollbild-Alarms (§3); ohne Wahl der Standard aus den Einstellungen |
| Name auf dem Sperrbildschirm | An/aus pro Routine (Standard: aus), §3 |
| Kopplung | Mit anderen Routinen zu einer Gruppe, in der eine erledigte für den Tag reicht; nur Routinen mit genau einer Uhrzeit am Tag |
| Wiederholungs-Erinnerungen | Abstand (Standard 30 min) und Anzahl (Standard 3, max. 5) pro Routine |
| Priorität | Niedrig / Normal / Hoch |
| Energie | Keine (Standard) · leicht · mittel · schwer: was jede Fälligkeit vom Tag verlangt, zählt 0 · 1 · 2 · 3 für „Energie heute“ (§1) |
| Checkliste | Unterpunkte; Routine ist erledigt, wenn alle abgehakt sind, oder direkt komplett abhaken; je Unterpunkt optional Minuten für den Ablauf-Modus (unten) |
| Tags | Gemeinsame Tags (alle Bereiche) |
| Routinen-Ziel (optional) | z. B. „30 Tage Streak“ oder „100 × erledigt“ – für den Fortschritt verknüpfter Ziele (§6) |
| Erledigt durch Vokabeln | Optional eine Sprache: Ist ihr Tagespensum im Vokabeltrainer geschafft, gilt die Routine an dem Tag als erledigt (§15) |
| Auch am Schontag | An/aus pro Routine (Standard: aus): fällig wie sonst, statt am Schontag (§1) zu ruhen, etwa für Medikamente |
| Öffnet in Tracking | Nichts (Standard) · Morgeneintrag · Abendeintrag: „Eintragen“ öffnet den Eintrag des Tages in Tracking (§17, unten) |
| Status | Aktiv, pausiert, archiviert; Statistik bleibt erhalten |

### Tracking

- Jede Fälligkeit endet als **Erledigt**, **Übersprungen**, **Ausgelassen** oder **Verpasst**.
- **Verpasst** wird automatisch gesetzt, wenn das Zeitfenster abläuft.
- **Ausgelassen**: mit „Heute nicht“ bewusst für den Tag fallen gelassen, und zwar alle restlichen Fälligkeiten der Routine von heute. Es kommen keine Erinnerungen mehr; zählt wie Verpasst, wird aber eigens angezeigt. In Heute rückgängig zu machen, solange der Tag läuft.
- Pausierte Tage zählen nicht als verpasst.
- **Ruht**: am Schontag (§1) offen, verpasst oder ausgelassen, bei einer Routine ohne „Auch am Schontag“. Zählt wie ein pausierter Tag weder dafür noch dagegen, erinnert nicht; abgehakt ist sie erledigt wie sonst. Eine Routine „Erledigt durch Vokabeln“ ruht wie die anderen.
- Am Vortag (§1, Gestern nachtragen) lassen sich verpasste, ausgelassene und offene Fälligkeiten nachträglich als **Erledigt** abhaken; ohne Haken sind sie wieder verpasst.

### Öffnet in Tracking

- Eine Routine mit „Öffnet in Tracking“ führt direkt zum Morgen- oder Abendeintrag des Tages (bis 04:00 der des Vortags, wie in Tracking, §17): das Antippen ihrer Benachrichtigung, „Eintragen“ im Vollbild-Alarm (§3) und „Eintragen“ im Menü der offenen Routine in Heute (§1). Immer erst nach App-Sperre und Tracking-Sperre; ist Tracking noch nicht eingerichtet, öffnet sich dessen Einrichtung.
- „Fertig“ im Eintrag speichert ihn, hakt die Fälligkeit ab, über die er geöffnet wurde, und führt zurück, woher man kam. Verlassen ohne „Fertig“ (Zurück, anderer Tab) lässt die Routine offen.
- Tracking speichert nichts über die Routine, die Routine nichts aus Tracking; über den Weg geht nur „gespeichert“. Ein Eintrag, der auf anderem Weg entsteht, hakt nichts ab.
- Auf dem Sperrbildschirm steht weiter nur, was die Routine dort zeigen darf (§3); das Wort „Tracking“ nie. Ein gemeinsamer Alarm gekoppelter Routinen bietet „Eintragen“ nicht.

### Gekoppelte Routinen

- Gekoppelte Routinen bilden eine Gruppe; eine Routine gehört zu höchstens einer.
- Ist eine Routine der Gruppe an einem Tag erledigt, gelten die anderen an dem Tag als **übersprungen** („durch Laufen erledigt“); ihre Erinnerungen kommen nicht mehr. Rückgängig machen bringt sie zurück, solange ihr Zeitfenster läuft.
- Das gilt für alles, was an dem Tag noch offen oder schon **verpasst** ist, und für eine Routine, deren „Überspringen“ an dem Tag rückgängig gemacht wird: Sie gilt dann gleich als durch die erledigte übersprungen.
- Überspringen und „Heute nicht“ betreffen nur die eine Routine, außer im gemeinsamen Alarm (§3).

### Ablauf-Modus

Eine Routine mit Checkliste lässt sich Schritt für Schritt abarbeiten.

- **Starten** an der offenen Routine in Heute, in ihrer Erinnerung und im Vollbild-Alarm (§3). Der Ablauf zeigt einen Unterpunkt groß, „Schritt 2 von 4“, „Fertig“ und „Schritt zurück“; schon Abgehaktes überspringt er.
- „Fertig“ hakt den Unterpunkt ab, wie in Heute. Mit dem letzten ist die Routine erledigt; ein kurzer Abschluss zeigt die Dauer und den Streak.
- Der Ablauf ist nur eine andere Sicht auf die Checkliste: Verlassen lässt die Haken, wie sie sind, und er lässt sich wieder aufnehmen, solange die Fälligkeit offen ist.
- **Zeit**: Hat der Unterpunkt Minuten (1–180), läuft ein Ring mit seiner Restzeit; ohne Minuten eine Stoppuhr. Ist die Zeit um, zählt er weiter und meldet sich einmal; weiter geht es nur mit „Fertig“. Haben alle restlichen Unterpunkte Minuten, steht dabei „noch 3 Schritte, fertig gegen 07:42“.
- **Laufende Benachrichtigung**, solange ein Ablauf läuft: mit dem Countdown und „Fertig“. Der Unterpunkt steht dort nur, wenn die Routine ihren Namen auf dem Sperrbildschirm zeigen darf, sonst „Ablauf läuft“. Kein Dauerdienst; das Ende eines Schritts meldet ein Wecker.
- Der Bildschirm bleibt an, solange der Ablauf offen ist. Ein laufender Ablauf übersteht das Beenden der App.
- Nur für Routinen; To-dos mit Checkliste haben keinen Ablauf-Modus. Der gemeinsame Alarm gekoppelter Routinen bietet „Starten“ nicht.

## 3. Erinnerungen (Pop-ups)

- Standard: Benachrichtigung mit hoher Priorität (Heads-up) und Aktionen **Erledigt · Später · Überspringen**; bei einer Routine mit Checkliste **Starten · Erledigt · Später** (§2, Ablauf-Modus), Überspringen bleibt in Heute und im Vollbild-Alarm.
- Optional pro Routine und To-do: **Vollbild-Alarm** (auch auf dem Sperrbildschirm). Bei Routinen bietet er entsperrt **Erledigt · Später · Überspringen · Heute nicht**, mit Checkliste dazu **Starten**.
- **Keine** Overlays über anderen Apps (`SYSTEM_ALERT_WINDOW` wird nicht verwendet).
- **Später**: Auswahl 10 min / 30 min / 1 h. In der Benachrichtigung einer Routine 10 min / 30 min / **Heute nicht** (§2), da Android dort höchstens drei Knöpfe zeigt; der Vollbild-Alarm bietet alle drei Zeiten. Bei To-dos kommen **Heute Abend** (20:00, angeboten bis 19:00) und **Morgen früh** (08:00 am nächsten Tag, nachts vor 04:00 am selben) dazu: Ihre Benachrichtigung bietet 30 min / Heute Abend / Morgen früh, nach 19:00 statt „Heute Abend“ 1 h; der Vollbild-Alarm bietet alle. „Später“ verschiebt nur die Erinnerung, nicht die Fälligkeit.
- **Ignoriert**: erneute Erinnerung im eingestellten Abstand, höchstens die eingestellte Anzahl (max. 5); danach bleibt die Benachrichtigung still stehen, bis das Zeitfenster abläuft.
- Sperrbildschirm: nur „Erinnerung fällig“, außer der Eintrag erlaubt seinen Namen dort (dann Name und Uhrzeit, im Vollbild-Alarm wie in der Benachrichtigung). Aktionen in jedem Fall erst nach Entsperren.
- **Ton**: je Routine und To-do ein Ton; der Vollbild-Alarm spielt ihn in Schleife, die Benachrichtigung einmal. Zur Wahl stehen die Töne des Handys und eigene Audiodateien, die die App dafür in die Töne des Handys kopiert. In den Einstellungen je ein Standard für Wecker und für Benachrichtigungen; fehlt ein Ton, gilt der Standard. Benachrichtigungen mit eigenem Ton laufen über einen eigenen Kanal je Ton.
- **Gemeinsamer Alarm**: Sind gekoppelte Routinen (§2) zur selben Uhrzeit fällig, kommt eine Erinnerung für alle. Der Vollbild-Alarm hat einen „Erledigt“-Knopf je Routine; „Später“, „Überspringen“ und „Heute nicht“ gelten für alle zusammen. Die Benachrichtigung bietet „Erledigt · Später · Überspringen“ und fragt nach „Erledigt“, welche es war.

## 4. Orte

- Benannte Orte (z. B. „Zuhause“, „Arbeit“, „Gym“), verwaltet in den Einstellungen. Ein neuer Ort lässt sich auch direkt im Feld „Orte“ des Routine- und des To-do-Editors anlegen („Neuer Ort“); er ist danach dort gewählt, und der Entwurf bleibt.
- **WLAN-Ort**: aktuelles WLAN übernehmen oder Name (SSID) eintippen; mehrere WLANs pro Ort.
- **GPS-Ort**: aktuellen Standort übernehmen oder Koordinaten eingeben; Radius einstellbar (50–500 m, Standard 150 m).
- Ortserkennung ohne Google Play Services (Android `LocationManager` / `ConnectivityManager`).

### Ortsgebundene Erinnerung

1. Zur fälligen Uhrzeit am Ort → Pop-up sofort.
2. Nicht am Ort → Eintrag wartet; Pop-up beim Ankommen, solange das Zeitfenster (bzw. „bis Mitternacht“) läuft.
3. Zeitfenster abgelaufen → **Verpasst**.

Ankommen erkennt die App beim Verbinden mit einem WLAN. Solange ein To-do auf einen Ort mit GPS-Bereich wartet, sieht sie zusätzlich alle 30 Minuten nach, ob du dort angekommen bist (in den Einstellungen abschaltbar).

## 5. To-dos

| Feld | Details |
|---|---|
| Titel | Pflicht |
| Beschreibung | Optional |
| Fälligkeit | Ohne / Datum / Datum + Uhrzeit |
| Wiederholung | Optional, nur mit Fälligkeit: täglich, bestimmte Wochentage, alle X Tage, monatlich, jährlich; nächster Termin nach Plan oder ab Erledigung; endet nie, nach N Mal (N zählt die To-dos der Reihe) oder an einem Datum (einschließlich) |
| In Heute zeigen | Am Fälligkeitstag oder 1–30 Tage vorher (Abschnitt „Demnächst“), nur mit Fälligkeit |
| Vollbild-Alarm | An/aus pro To-do (Standard: aus); klingelt, wo die Erinnerung kommt: zur Uhrzeit, nach „Später“ und beim Ankommen an einem Ort |
| Weckzeit | Optional: N Tage vor der Fälligkeit um eine Uhrzeit (wandert bei Wiederholungen mit) oder ein fester Zeitpunkt (auch ohne Fälligkeit, gilt nur für dieses To-do); zur Fälligkeit kommt die Erinnerung trotzdem |
| Ton | Wie bei Routinen (§3) |
| Name auf dem Sperrbildschirm | An/aus pro To-do (Standard: aus), §3 |
| Ort | Optional; Erinnerung beim Ankommen, auch ohne Uhrzeit |
| Priorität | Niedrig / Normal / Hoch |
| Energie | Wie bei Routinen (§2); ein wiederkehrendes To-do gibt sie an das nächste weiter |
| Checkliste | Unterpunkte |
| Tags | Gemeinsame Tags |

- Erinnerungen nutzen dasselbe System wie Routinen.
- Erledigte To-dos wandern ins **Archiv** (wiederherstellen oder endgültig löschen).
- Ein **wiederkehrendes** To-do wandert abgehakt ebenso ins Archiv; zugleich erscheint das nächste mit der nächsten Fälligkeit.
- Überfällige To-dos stehen oben in der Heute-Übersicht.
- Am Vortag (§1, Gestern nachtragen) abgehakt, gilt ein To-do als **gestern erledigt**.
- To-dos mit Vorlauf stehen in Heute unter **Demnächst**, nach Fälligkeit sortiert, bis sie fällig sind; abhaken geht dort sofort. „Demnächst“ erinnert nicht.
- **Verschieben** mit einem Tipp, aus Heute und aus dem Tab To-dos (§1, Menü je Eintrag).

## 6. Ziele

Bis v1 hieß der Bereich „Wunschliste“; überall ist jetzt von Zielen die Rede. Erreichbar über Sonstiges (§1).

| Feld | Details |
|---|---|
| Titel | Pflicht |
| Beschreibung | Optional |
| Tags | Gemeinsame Tags |
| Status | Offen → In Arbeit → Erledigt (mit Datum) |
| Zeitraum | Freitext (z. B. „2027“, „Sommer“), keine Erinnerung |

- **Mehrstufig**: beliebig tief verschachtelte Unterziele, eingerückt und auf-/zuklappbar.
- Verknüpfbar: **To-dos** und **Routinen** (Routinen mit optionalem Routinen-Ziel, z. B. 30 Tage Streak) und **Prüfungen** aus dem Bereich Sprachen (§15), dazu ein **Karten-Ziel** aus dem Vokabeltrainer (§15).
- **Fortschritt**: automatisch aus erledigten Unterpunkten, manuell überschreibbar.
- Ziel mit einem Tipp in verknüpfte To-dos umwandeln.
- **Rückblick**: Liste erreichter Ziele mit Datum.
- Bewusst **keine** Erinnerungen.

Beispiel:

```
🎯 Arabisch A2 erreichen                    [40 %]
 ├─ 🎯 A1 abschließen                        [✓]
 │   ├─ ☑ To-do: Lehrbuch Kapitel 1–6
 │   └─ ☑ To-do: A1-Probetest machen
 ├─ 🎯 Wortschatz 1000 Wörter               [60 %]
 │   └─ 🔁 Routine: täglich 20 min Vokabeln
 └─ ☐ To-do: A2-Prüfung anmelden
```

## 7. Notizen

### Tabs

- Notizen liegen in **Tabs** (eine Ebene); jede Notiz in genau einem Tab.
- Fester Tab **„Alle“** ganz vorne; **„Allgemein“** ist der Standard-Tab und nicht löschbar.
- Tabs anlegen, umbenennen, sortieren, löschen. Beim Löschen Rückfrage: Inhalt nach „Allgemein“ verschieben oder mitlöschen.

### Ordner

- In jedem Tab **beliebig tief verschachtelte Ordner**, auf-/zuklappbar, mit Pfad-Anzeige (z. B. „Arabisch › Grammatik › Verben“).
- „Verschieben nach…“ für Notizen und Ordner, auch zwischen Tabs.
- Beim Löschen Rückfrage: Inhalt eine Ebene höher verschieben oder mitlöschen.

### Reihenfolge innerhalb eines Ordners

1. 📌 Angepinnte Ordner
2. 📌 Angepinnte Notizen
3. 📁 Normale Ordner
4. Normale Notizen

Innerhalb jeder Gruppe gilt die pro Ordner gewählte Sortierung (Name / letzte Änderung / manuell).

### Inhalt

- **Markdown** mit Vorschau; Rendering ohne HTML und ohne ausführbare Links.
- Notizen anpinnen (auch in die Heute-Übersicht).
- Verknüpfung mit Zielen, To-dos und Routinen.
- Der Editor speichert beim Verlassen von selbst (§8, Editoren).
- **Keine Anhänge** an Notizen; Anhänge gibt es nur an den Sessions im Bereich Sprachen (§15).

### Archiv

- Notizen und ganze Ordner lassen sich **archivieren**: Sie verschwinden aus Tabs, Ordnern, „Alle“, Heute, Suche und Verknüpfungen und verlieren ihren Pin.
- Das **Archiv** (Menü der Notizen) zeigt sie nur zum Lesen; „Wiederherstellen“ bringt sie an den alten Ort, sonst in den nächsten Ordner darüber bzw. nach oben; „Endgültig löschen“ mit Rückfrage.
- Löschen eines Ordners oder Tabs löscht nichts Archiviertes mit; es rückt höher bzw. nach „Allgemein“.

## 8. Übergreifend

- **Gemeinsame Tags** für alle Bereiche.
- **Suche** über alle Bereiche (Routinen, To-dos, Ziele, Notizen, Haushaltsbuch mit Abos, Sprachen mit ihren Karten, Eingang); die Dokumentation hat ihre eigene (§14). Mein Warum (§18) wird bewusst nicht durchsucht.
- **Editoren** (alle außer denen der Dokumentation, die beim Schließen schon von selbst speichert):
  - Wer einen geänderten Entwurf verlässt, per Pfeil oder Zurück, wird gefragt: „Speichern · Verwerfen · Weiter bearbeiten“. Ohne Änderung schließt der Editor sofort.
  - Notizen und Sessions speichern beim Verlassen von selbst, wenn sie sich speichern lassen; einer Notiz ohne Titel gibt die erste Zeile ihres Textes den Titel. Sonst gilt die Rückfrage.
  - Bei einem neuen Eintrag steht die Tastatur im Titelfeld. „Speichern“ ist ein gefüllter Knopf unten, über der Tastatur.
  - Die Editoren für Routinen und To-dos zeigen zuerst das Nötige (Name, Uhrzeiten bzw. Fälligkeit, Wiederholung); alles Weitere liegt zugeklappt unter „Mehr Optionen“, mit einer Zeile, die nennt, was gesetzt ist.
- **Wochenrückblick** (#170): ein ruhiger Blick zurück und nach vorn, ohne Bewertung. Aus Heute (§1, „Deine Woche“) und jederzeit oben in der Statistik, dort mit den Wochen davor zum Blättern (bis zur laufenden Woche). Eine Woche läuft von Montag bis Sonntag nach dem Kalender, auch über eine Zeitumstellung.
  - **Diese Woche:** Routinen erledigt („34 von 40“: erledigt von allem Fälligen außer Übersprungenem und Ruhendem), die längste laufende Serie einer in der Woche fälligen Routine am Ende der Woche, abgehakte To-dos (Zahl und die ersten fünf Titel, in der Reihenfolge des Abhakens), Energie erledigt („Energie erledigt: 34“: die Summe der Energie (§2, §5) der in der Woche erledigten Routinen und abgehakten To-dos, ohne Übersprungenes und Ruhendes; jede erledigte Fälligkeit mit der Energie, mit der sie erledigt wurde, sodass eine spätere Änderung an der Routine vergangene Wochen nicht neu rechnet; ohne Vergleich mit dem Budget oder Vorwochen; ohne Energie in der Woche fehlt die Zeile), erreichte Ziele, Sprachen (Stunden Unterricht, Tage mit Karten geübt, Karten neu sicher: Richtungen, die heute sicher sind und deren Antwort in der Woche sie sicher machte), Ausgaben im Haushaltsbuch, Schontage neutral („2 Schontage“).
  - **Nächste Woche:** fällige To-dos (Zahl und die ersten fünf), Abos mit letztem Kündigungstag in der Woche, Prüfungen in der Woche (noch nicht abgelegt).
  - Nur Zahlen und Titel: keine Noten, kein Rot, kein Vergleich mit Vorwochen; was leer ist, fehlt statt „0“. Nicht darin: Dokumentation, Tracking, Mein Warum.
- **Statistik** pro Routine und gesamt:
  - Aktueller und längster Streak
  - Kalender-Ansicht (erledigt / übersprungen / ausgelassen / verpasst)
  - Erledigt-Quote für 7 / 30 / 90 Tage
  - Nur Tage, an denen die Routine fällig war, zählen.
  - **Übersprungen** unterbricht den Streak nicht, **Verpasst** und **Ausgelassen** schon; Ausgelassen zählt in der Erledigt-Quote als nicht erledigt.
  - Durch eine gekoppelte Routine erledigte Fälligkeiten zählen wie Übersprungen.
  - Am Vortag Nachgetragenes zählt wie Erledigt.
  - Ein **Schontag** (§1) zählt für keine Serie und bricht keine: nicht den Streak je Routine, nicht die Routinen-Ziele (§2), nicht den Gesamt-Streak; Ruhendes zählt nicht in der Erledigt-Quote, an ihm Erledigtes zählt wie sonst. Der Kalender zeigt ihn als „Schontag“, die Heatmap lässt ihn neutral (sie zählt nur Erledigtes).
  - Läuft kein Streak, nennt die Statistik den letzten: seine Tage und bis wann er lief.
  - **Gesamt-Streak** (die Flamme in Heute, §1): Für einen Tag zählen erledigte Fälligkeiten der Routinen und abgehakte To-dos, ein To-do an dem Tag, an dem es abgehakt wurde. Gegen einen Tag zählen nur verpasste und ausgelassene Fälligkeiten; ein offenes oder überfälliges To-do zählt nie dagegen, Übersprungenes und Offenes weder dafür noch dagegen. Ab wann ein Tag zählt, bestimmt die Einstellung „Ein Tag zählt für den Gesamt-Streak“ (Einstellungen, Statistik): **ab einer Anzahl Erledigungen** (Standard, 1–30, vorbelegt mit 1) oder **ab einer Quote** (10–100 % in Zehnerschritten: der Anteil der Erledigungen an allem, was dafür oder dagegen zählt). Ein vergangener Tag, an dem etwas dafür oder dagegen zählt und der die Regel nicht erfüllt, bricht den Streak; ein Tag, an dem nichts zählt, zählt nicht und bricht nicht. Der heutige Tag zählt, sobald er die Regel erfüllt, und bricht den Streak nicht vor Mitternacht. Die Einstellung wirkt rückwirkend auf die ganze Geschichte und bleibt auf dem Gerät. Der Streak je Routine und die Routinen-Ziele (§2) folgen ihr nicht; für sie bricht weiter jede verpasste oder ausgelassene Fälligkeit.

## 9. Sicherheit

| Bedrohung | Maßnahme |
|---|---|
| Datenabfluss | **Keine `INTERNET`-Berechtigung**, keine Google-Dienste, keine Analytics, minimale Abhängigkeiten |
| Andere Apps | Keine exportierten Komponenten außer dem Launcher und einem Alias auf ihn, den nur das System starten darf (`START_VIEW_PERMISSION_USAGE`), weil Health Connect ab Android 14 darüber zeigt, wozu Tracking liest (§17; entschieden am 15.11.2026); `PendingIntent`s immutable und explizit, mit einer Ausnahme: Das Antwortfeld der Benachrichtigung „Gedanke festhalten“ (§16) braucht ein veränderliches, wie Android es verlangt; es bleibt explizit und geht nur an den eigenen, nicht exportierten Empfänger (entschieden am 12.11.2026); strikte Eingabeprüfung |
| Diebstahl / Speicher auslesen | Datenbank mit SQLCipher verschlüsselt, Schlüssel im Android Keystore; `allowBackup=false`, Datenextraktionsregeln schließen alles aus |
| Zugriff auf entsperrtes Handy | App-Sperre per Fingerabdruck mit Geräte-PIN als Ersatz; erneute Sperre nach 1 min im Hintergrund |
| Mitlesen | `FLAG_SECURE` (keine Screenshots, ausgeblendet in „Zuletzt verwendet“); Sperrbildschirm zeigt nur „Erinnerung fällig“, Namen nur von Einträgen, die es erlauben (Standard: aus) |
| Manipulierte Dateien | Backup-Import mit Authentifizierung (AES-GCM) und strenger Schemaprüfung; Markdown ohne HTML/Links |
| Unlesbare Daten | Rettungsbildschirm statt Absturz: Backup laden oder neu beginnen; die unlesbaren Dateien werden beiseitegelegt, nicht gelöscht (§10) |
| Vorlesen (Sprachen, §15) | Die Sprachausgabe ist eine andere App, der Text der Karte geht an sie; deshalb nur Stimmen, die ohne Netz auskommen, so verlässt nichts das Handy. Nur auf Knopfdruck, in der gewählten Hör-Abfrage (#175) auch beim Erscheinen oder Aufdecken einer Karte. Keine Berechtigung, nur eine `<queries>`-Angabe, damit die App die Sprachausgabe ab Android 11 sieht (entschieden am 16.11.2026) |
| Mein Warum (§18) | Hinter der App-Sperre, ohne eigene Sperre, damit in einer Krise keine Hürde dazwischen steht. Fotos verschlüsselt wie die Anhänge der Sessions. Nichts hält fest, dass der Bereich geöffnet wurde. Der Export als Bild ist die einzige unverschlüsselte Kopie: über die Dateiauswahl, nach dem Hinweis, dass das Bild nicht verschlüsselt ist; kein Teilen an andere Apps |
| Importierte Dateien (Sprachen, §15) | Anhänge liegen nur verschlüsselt im Speicher der App, nie im Klartext; Fotos werden neu kodiert, PDFs nur angezeigt (Androids eigener Renderer), nichts daraus ausgeführt; Größengrenzen beim Import; keine Kamera-Berechtigung, „Foto aufnehmen“ läuft über die Kamera-App des Handys |
| Gesundheitsdaten (Dokumentation, §14) | Eigene SQLCipher-Datenbank, deren Schlüssel nur Doku-Passwort oder Fingerabdruck freigeben, nicht der Schlüssel der übrigen App; Sperre beim Verlassen, im Hintergrund und nach 5 min ohne Eingabe; nicht in Suche, Heute und Benachrichtigungen; Tastatur ohne Lernen; Zwischenablage vertraulich und beim Sperren geleert; gelöschte Daten überschrieben |
| Gesundheitsdaten (Tracking, §17) | Wie die Dokumentation: eigene SQLCipher-Datenbank mit eigenem Passwort oder Fingerabdruck, gleiche Sperre und Insel-Regeln; Health Connect nur lesend und nur bei entsperrtem Tracking; PDF-Export nur von Hand, mit Hinweis auf die fehlende Verschlüsselung |

Release-Builds mit R8 (Minify + Shrink), keine Debug-Features.

## 10. Backups

- **Backup-Passwort** wird einmal festgelegt; daraus abgeleiteter Schlüssel (Argon2id bzw. PBKDF2) wird im Android Keystore geschützt abgelegt. **„Passwort ändern“** im Backup-Bildschirm verlangt das alte Passwort; daraus wird ein neuer Schlüssel mit neuem Salz, mit dem alle künftigen Backups verschlüsselt werden, auch die nächtlichen. Ist das alte vergessen, lässt sich nach der App-Sperre (auch bei offener App) ein neues festlegen; ohne Displaysperre gibt es diesen Weg nicht, und der Dialog sagt, dass erst eine einzurichten ist. Schon gespeicherte Backups öffnen in beiden Fällen weiter nur mit dem Passwort, mit dem sie gespeichert wurden; der Bildschirm sagt das vorher.
- Verschlüsselung: AES-256-GCM.
- **Automatisch**: täglich nachts in einen vom Nutzer gewählten Ordner (Storage Access Framework); die letzten 7 nächtlichen bleiben erhalten, ältere löscht die App.
- **Manuell**: Export und Import jederzeit; Export in einen beliebigen Ordner, auch den der nächtlichen; von Hand gespeicherte Backups löscht die App nie. Import auf neuem Gerät mit dem Passwort.
- Hinweis in der Heute-Übersicht, wenn das letzte Backup älter als 30 Tage ist oder fehlgeschlagen ist.
- Hinweis an den Nutzer: Backups regelmäßig vom Handy wegkopieren (PC, USB-Stick).
- **Auslagern**: In den Backups bestätigt „Heute weggekopiert“, dass die Backups auch auf einem anderen Gerät liegen; der Bildschirm zeigt „Zuletzt ausgelagert am …“. Ist das über 30 Tage her, oder wurde es 30 Tage nach dem ersten Backup noch nie bestätigt, warnt Heute („Deine Backups liegen nur auf dem Handy“). Die Bestätigung bleibt auf dem Gerät und steht nicht im Backup.
- Gewählte Töne stehen im Backup nur als Wahl, die Tondateien selbst nicht.
- Die **Anhänge** der Sessions im Bereich Sprachen (§15) stehen im Backup, auch im nächtlichen; die Größengrenzen beim Import halten es klein. Ebenso die Gründe von Mein Warum (§18) mit ihren Fotos. Lässt sich eine Datei beim Sichern nicht lesen, fehlt im Backup ein Anhang samt seinem Eintrag; ein Grund behält seinen Text ohne das Foto, ein Grund nur aus Foto fehlt.
- Die **Dokumentation** (§14) liegt im Backup in ihrer eigenen Verschlüsselung, auch im nächtlichen, das sie dafür nicht entsperrt. Mit dem Backup-Passwort allein ist sie nicht lesbar; einspielen braucht zusätzlich das Doku-Passwort, das beim Backup galt.
- **Tracking** (§17) ebenso, mit dem Tracking-Passwort.

### Wenn sich die Daten nicht öffnen lassen

- Geht die Datenbank beim Start nicht auf (Schlüsseldatei beschädigt, Schlüssel im Android Keystore verloren, Datei beschädigt, Daten aus einer neueren Version der App), zeigt die App statt abzustürzen den Bildschirm „Deine Daten lassen sich nicht öffnen“, mit dem Grund in einem Satz und ohne technische Einzelheiten.
- Er bietet „Erneut versuchen“, „Backup laden“ (wie in den Backups, mit dem Passwort des Backups) und „Neu beginnen“ (mit Rückfrage). Bei Daten aus einer neueren Version nennt er stattdessen den Weg: die neuere App installieren.
- „Backup laden“ und „Neu beginnen“ löschen die unlesbaren Dateien nicht, sondern legen sie beiseite; die Backups zeigen sie danach mit „Endgültig löschen“.
- Die Dokumentation (§14) hat ihre eigene Datenbank und bleibt davon unberührt.
- Solange der Bildschirm steht, kommen keine Erinnerungen; er sagt das.

## 11. Berechtigungen

Ausschließlich:

- `POST_NOTIFICATIONS`
- `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM`
- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`
- `ACCESS_WIFI_STATE`, `ACCESS_NETWORK_STATE`
- `USE_FULL_SCREEN_INTENT`
- `VIBRATE` (Vollbild-Alarm vibriert wie ein Wecker)
- `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
- `RECEIVE_BOOT_COMPLETED` (Alarme nach Neustart wiederherstellen)
- `USE_BIOMETRIC`
- `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` (Vollbild-Alarm klingelt wie ein Wecker weiter, auch wenn Android bei benutztem Gerät nur die Benachrichtigung zeigt)
- `FOREGROUND_SERVICE_LOCATION` (nur falls für die Ortserkennung nötig)
- Health Connect nur lesend für Tracking (§17): `android.permission.health.READ_HEART_RATE`, `READ_RESTING_HEART_RATE`, `READ_STEPS`, `READ_SLEEP` und `READ_HEALTH_DATA_HISTORY`

- Abfrage **erst bei Bedarf**, jeweils mit deutscher Erklärung.
- **Statusseite „Funktioniert alles?“** in den Einstellungen: zeigt fehlende Berechtigungen, Samsung-Hinweis („Nie in Standby versetzen“), Testbutton für eine Probe-Erinnerung in 10 s. Was fehlt, richtet sich danach, was Routinen, To-dos und Abos (§13) brauchen.
- Warnbanner in der Heute-Übersicht bei fehlenden wichtigen Berechtigungen.

## 12. Lieferung

- GitHub Actions baut bei jedem Push eine **signierte Release-APK** (Artefakt zum Herunterladen).
- Signaturschlüssel liegt ausschließlich als **GitHub-Secret**, nie im Repo.
- Automatische Tests für die Logik (Wiederholungen, Zeitfenster, Streaks, Verschlüsselung).
- Jeder Build der CI trägt eine eigene, steigende Versionsnummer (`versionCode` = laufende Nummer des Builds), damit sich kein älterer Build über einen neueren installieren lässt. Die Einstellungen zeigen unten Version und Commit („0.1.412 · 2dc38f5“).

### Etappen

| # | Inhalt |
|---|---|
| 1 | Grundgerüst & Sicherheit: Projekt, verschlüsselte DB, App-Sperre, keine Internet-Berechtigung, CI-Build, Tabs + Heute-Gerüst, Theme |
| 2 | Routinen & Erinnerungen: Routinen komplett, Pop-ups, Später, Wiederholungen, Erledigt/Übersprungen/Verpasst |
| 3 | Orte: WLAN- und GPS-Orte, Nachholen beim Ankommen, Zeitfenster, Statusseite |
| 4 | To-dos mit Orten, Erinnerungen und Archiv |
| 5 | Wunschliste / Ziele: mehrstufig, Fortschritt, Rückblick |
| 6 | Notizen: Tabs, Ordner, Markdown, Anpinnen |
| 7 | Statistik, Suche über alle Bereiche, Backups |
| 8 | Erweiterungen (v1.1): Icon, Ziele statt Wunschliste, „Heute nicht“, Wiederholungs-Ende, „Demnächst“, Wecker, Weckzeit und Töne für To-dos, Name auf dem Sperrbildschirm, gekoppelte Routinen, Streak-Flamme, Heatmap, Haushaltsbuch |
| 9 | Erweiterungen: Anfangssaldo und Saldo-Übertrag im Haushaltsbuch, Haushaltsbuch-Knopf in der Mitte der Notizen-Leiste, voraussichtlicher Endsaldo, Fixbuchungen mit Ende |
| 10 | Sonstiges mit Zielen und Dokumentation, „€“ und „Gestern nachtragen“ in Heute, Dokumentation: Sperre, Patienten, Termine, Tests, Backup |
| 11 | Dokumentation: Assessmentbögen (eingebaut, nach Unterkategorie) |
| 12 | Haushaltsbuch: Gesamtbudget und Budget-Rechner, Abos mit Kündigungsfrist und Erinnerung; Sprachen: Sessions, Lehrer, Themen, Prüfungen, Anhänge |
| 13 | Aus dem Gutachten vom 12.11.2026: Editoren mit Rückfrage und Selbstspeichern, Auslagern der Backups, Versionsnummer; Eingang; Heute in drei Blöcken mit Menü je Eintrag; Rettungsbildschirm; Ablauf-Modus für Routinen; Vokabeltrainer; Abfragen eingrenzen |

Nach jeder Etappe: installierbare APK.

## 13. Haushaltsbuch

Einnahmen und Ausgaben je Monat, mit Archiv. Erreichbar über den Knopf in der Mitte der oberen Leiste im Tab Notizen und über das „€“ in Heute (§1). Fixbuchungen, Abos, Kategorien und Archiv öffnet das Menü „⋮“ oben rechts im Haushaltsbuch, in dieser Reihenfolge und mit Text.

| Feld | Details |
|---|---|
| Art | Einnahme oder Ausgabe |
| Betrag | Euro mit Cent, größer als 0 |
| Datum | Pflicht, Standard heute |
| Kategorie | Pflicht; eigene Kategorien je Art |
| Beschreibung | Optional |

- **Kategorien**: zum Start Vorschläge (Ausgaben: Lebensmittel, Wohnen, Mobilität, Freizeit, Gesundheit, Kleidung, Sonstiges; Einnahmen: Gehalt, Sonstiges). Anlegen, umbenennen, löschen; beim Löschen Rückfrage, die Buchungen wandern nach „Sonstiges“ ihrer Art.
- **Fixbuchungen**: Vorlagen (z. B. Miete, Gehalt, Abos) mit Abstand monatlich, vierteljährlich, halbjährlich oder jährlich und einem Tag im Monat. Optional mit Ende: nach einer Anzahl Buchungen ab dem ersten Monat oder an einem Datum (einschließlich). An ihrem Tag automatisch eingetragen, nachgetragen, wenn die App an dem Tag nicht lief; im Monat änderbar und löschbar, ohne die Vorlage zu ändern.
- **Monatsansicht**: Einnahmen, Ausgaben, Saldo (immer Einnahmen − Ausgaben); Ausgaben je Kategorie als Balken und als Tortendiagramm; alle Buchungen nach Datum.
- **Anfangssaldo**: Jeder Monat kann einen haben, einen eigenen Wert am Monat, keine Buchung; Euro mit Cent, auch 0 oder negativ. Hat ein Monat einen, zeigt die Monatsansicht über den Summen den Anfangssaldo mit seiner Herkunft („aus Oktober übertragen“ oder „von Hand festgelegt“) und darunter den **Endsaldo** = Anfangssaldo + Einnahmen − Ausgaben. Der Anfangssaldo zählt nie als Einnahme: nicht in Summen, Diagrammen, Budgets, Archiv- und Jahressummen, nicht in Buchungsliste und Suche.
- **Voraussichtlicher Endsaldo**: nur im laufenden, offenen Monat und nur, solange darin noch Fixbuchungen kommen: Endsaldo (Anfangssaldo, keiner als 0 €, + Einnahmen − Ausgaben) samt den Fixbuchungen, Einnahmen wie Ausgaben, die bis zum Monatsende noch eingetragen werden.
- **Übertrag**: Ein offener Monat ohne Anfangssaldo bietet „Saldo aus Vormonat übertragen“ (aus einem offenen Vormonat mit Rückfrage, sein Endsaldo kann sich noch ändern) und „Anfangssaldo festlegen“. In offenen Monaten lässt er sich von Hand ändern und entfernen. Beim Abschließen fragt der Dialog „Abbrechen · Nur abschließen · Abschließen & übertragen“: Der Endsaldo geht als Anfangssaldo in den Folgemonat (nie in den Kalendermonat von heute) und ersetzt einen vorhandenen, den der Dialog nennt; in einen abgeschlossenen Folgemonat wird nicht übertragen. Ein Übertrag ist ein fester Wert und ändert sich nicht mit dem Vormonat.
- **Budget** je Ausgaben-Kategorie und Monat: Balken ab 80 % orange, darüber rot („12,50 € über Budget“); kurzer Hinweis beim Speichern einer Buchung, die es überschreitet. Keine Benachrichtigungen.
- **Monatsbudget**: In der Monatsansicht eines offenen Monats lässt sich das Budget einer Ausgaben-Kategorie nur für diesen Monat ändern: ein anderer Betrag, ein neues oder keins. Es geht dem monatlichen vor, sieht aber aus wie jedes Budget; „Wie sonst“ nimmt es zurück. Beim Abschließen hält der Monat es fest.
- **Gesamtbudget** für alle Ausgaben eines Monats, als Standard für alle offenen und kommenden Monate eins von dreien:
  - **keins** (wie bisher),
  - ein **fester Betrag**, Euro mit Cent, größer als 0,
  - **aus Einnahmen**: die im Monat eingetragenen Einnahmen samt den Fixbuchungen, die bis zum Monatsende noch als Einnahme kommen, minus einem **Sparbetrag** (Standard 0 €); nie unter 0 €. Der Anfangssaldo zählt nicht.

  Jeder offene Monat kann abweichen: ein eigener Betrag, „aus Einnahmen“ mit eigenem Sparbetrag oder keins; „Wie sonst“ nimmt es zurück. Beim Abschließen hält der Monat sein Gesamtbudget als Betrag fest; wieder geöffnet gilt die Einstellung von damals, auch der Standard von damals, nicht ein inzwischen geänderter.
  - Monatsansicht: oben ein **Gesamtbalken** „ausgegeben von Gesamtbudget“ mit den Farben der Kategorie-Balken (ab 80 % orange, darüber rot); ohne Gesamtbudget keiner.
  - Kurzer Hinweis beim Speichern einer Buchung, die das Gesamtbudget ihres Monats überschreitet. Keine Benachrichtigungen.
- **Budget-Rechner**: eine Seite mit allen Ausgaben-Kategorien, je einem Budget-Feld, der laufenden Summe, dem Gesamtbudget und der Differenz („50 € frei“ oder rot „120 € drüber“). Neben jedem Feld steht als Hilfe der Durchschnitt der Ausgaben der letzten drei abgeschlossenen Monate. Kategorien ohne Budget heißen „ohne Budget“ und zählen 0 €. Gespeichert wird alles auf einmal, auch über dem Gesamtbudget; gekürzt wird nichts von selbst. Zwei Einstiege:
  - aus den **Kategorien**: die monatlichen Budgets gegen das Standard-Gesamtbudget (ist das „aus Einnahmen“, mit dem Wert des laufenden Monats, was die Seite sagt); hier lässt sich auch das Standard-Gesamtbudget ändern,
  - aus einer **offenen Monatsansicht**: die Budgets dieses Monats gegen sein Gesamtbudget; was vom monatlichen abweicht, wird ein Monatsbudget. Hier lässt sich auch das Gesamtbudget des Monats ändern.
- **Monatsabschluss** von Hand: abgeschlossene Monate liegen im **Archiv**, nur zum Lesen, und lassen sich mit Rückfrage wieder öffnen. Mehrere Monate können gleichzeitig offen sein. Ein abgeschlossener Monat behält seine Budgets und sein Gesamtbudget von damals; sein Anfangssaldo ist nur zu lesen. Das Archiv zeigt je Monat auch den Endsaldo, wenn er einen Anfangssaldo hat, und neben den Ausgaben das Gesamtbudget mit der Differenz („1 840 € von 2 000 € · 160 € frei“ oder rot „… · 75 € drüber“), wenn er eins hat.
- **Jahresübersicht**: Summen je Monat und je Kategorie über ein Jahr; dazu oben der Anfangssaldo des Januars und unten der Endsaldo des Dezembers, wo vorhanden. Unter den Ausgaben eine Zeile **Gesamtbudget** je Monat (offene Monate mit ihrem von jetzt) und in der Jahresspalte deren Summe neben den Ausgaben derselben Monate; Monate ohne Gesamtbudget bleiben leer und zählen in diesem Vergleich auf keiner Seite mit.
- Buchungen und Abos kommen in die Backups und in die Suche.

### Abos

Verträge, die gekündigt werden müssen, bevor sie sich verlängern. Eine eigene Liste **Abos** im Haushaltsbuch neben den Fixbuchungen, sortiert nach dem nächsten letzten Kündigungstag; oben die Summe der laufenden Abos, auf den Monat umgerechnet (Abos ohne Betrag zählen nicht).

| Feld | Details |
|---|---|
| Name | Pflicht |
| Betrag und Abstand | Optional; Abstand monatlich, vierteljährlich, halbjährlich oder jährlich |
| Fixbuchung | Optional verknüpft; dann kommen Betrag und Abstand von ihr und sind am Abo nicht änderbar |
| Notiz | Optional (Kundennummer, Kündigungsweg) |
| Frist | Ein Datum „kündigen bis“, oder gerechnet (unten) |
| Vorlauf | Tage vor dem letzten Kündigungstag, an denen die Erinnerung beginnt; Standard 14 |

- **Gerechnete Frist**: „Laufzeit bis“ (Datum), Kündigungsfrist (eine Anzahl Tage, Wochen oder Monate vor dem Ende der Laufzeit) und Verlängerung um eine Anzahl Monate. Der letzte Kündigungstag ergibt sich daraus. Verstreicht er ohne Kündigung, rückt das Abo von selbst auf die nächste Laufzeit vor.
- **Einzelnes Datum**: Verstreicht es ohne Kündigung, zeigt das Abo „Frist verstrichen“ und erinnert nicht mehr, bis ein neues Datum eingetragen ist.
- **Verknüpfung**: Eine Fixbuchung gehört zu höchstens einem Abo. Der Editor der Fixbuchung bietet „Als Abo führen“, das ein verknüpftes Abo anlegt. Wird die Fixbuchung gelöscht, bleibt das Abo und behält Betrag und Abstand als eigene Angabe.
- **Erinnerung**: eine Benachrichtigung um 21:00 Uhr, mit dem Standard-Ton für Benachrichtigungen, kein Vollbild-Alarm: am ersten Tag des Vorlaufs und noch einmal am letzten Kündigungstag. Auf dem Sperrbildschirm steht nur „Ein Abo ist zu kündigen“, ohne Namen. Antippen öffnet das Abo. Knöpfe „Gekündigt“ (öffnet das Abo und fragt dort wie in der App nach dem Enddatum) und „Läuft weiter“. Lief das Handy um 21:00 nicht, kommt sie beim nächsten Start nach, solange die Frist nicht verstrichen ist. Vom ersten Tag des Vorlaufs bis zum letzten Kündigungstag steht das Abo in Heute unter **Demnächst** (§1).
- **Gekündigt**: Das Abo wandert in den Abschnitt „Gekündigt“ mit seinem Enddatum (dem Ende der Laufzeit, beim einzelnen Datum einem selbst gewählten) und erinnert nicht mehr. Ist eine Fixbuchung verknüpft, fragt die App, ob sie deren Ende auf dieses Datum setzen soll. Zurücknehmen lässt es sich.
- **Läuft weiter**: beendet die Erinnerungen dieser Laufzeit; ein gerechnetes Abo rückt auf die nächste vor, eins mit einzelnem Datum wartet auf ein neues.
- Löschen jederzeit, mit Rückfrage; die Fixbuchung bleibt.

## 14. Dokumentation

Persönliche Arbeitsnotizen zu Patienten, **keine** offizielle Behandlungsdokumentation (Patientenakte nach §630f BGB): frei änderbar und löschbar, ohne Aufbewahrungsfrist. Es sind Gesundheitsdaten (Art. 9 DSGVO), daher ist die Dokumentation eine Insel mit eigener Sperre. Erreichbar über Sonstiges (§1).

### Sperre & Verschlüsselung

- **Doku-Passwort** (mindestens 8 Zeichen): beim ersten Öffnen festgelegt, zweimal eingegeben, mit dem Hinweis, dass es sich nicht wiederherstellen lässt. **Fingerabdruck** optional als Abkürzung, das Passwort als Ersatz; die Geräte-PIN gilt nicht. Ein am Handy neu eingerichteter Fingerabdruck verlangt einmal das Passwort.
- Eigene, mit SQLCipher verschlüsselte Datenbank. Ihr Schlüssel lässt sich nur mit dem Doku-Passwort oder dem Fingerabdruck öffnen, nicht mit dem Schlüssel der übrigen App; ohne beides kommt niemand an die Daten.
- Sperrt sich **sofort** beim Verlassen (anderer Tab, zurück zu Sonstiges), wenn die App in den Hintergrund geht oder der Bildschirm ausgeht, und nach **5 Minuten** ohne Eingabe. Was gerade getippt wird, wird vorher gespeichert.
- Doku-Passwort ändern und Fingerabdruck an/aus im Menü der Dokumentation, nicht in den Einstellungen.

### Insel

- Nicht in der Suche über alle Bereiche, nicht in Heute, keine Pins, gemeinsamen Tags oder Verknüpfungen, keine Erinnerungen oder Benachrichtigungen, nicht in Statistik und Heatmap.
- Die Tastatur wird gebeten, in der Dokumentation keine Wörter zu lernen.
- Kopierter Text ist als vertraulich markiert (keine Vorschau) und wird beim Sperren aus der Zwischenablage gelöscht.
- Kein Export, auch nicht je Patient (entschieden am 08.11.2026); nur das Backup (§10) verlässt das Gerät, in der eigenen Verschlüsselung.

### Startseite

- Oben ein **Löschhinweis**, sobald Patienten seit über 12 Monaten abgeschlossen sind („3 Personen seit über 12 Monaten abgeschlossen – jetzt löschen?“); nur hier, keine Benachrichtigung
- Eigene **Suche** über Patienten, ihre Felder, Termin-Dokumentationen und Bemerkungen
- Die **aktiven Patienten**, zuletzt behandelte zuerst (umschaltbar auf Name), je mit dem letzten Termin; „+ Patient“
- Menü: Tests · Bögen · Termin-Vorlage · Archiv · Doku-Passwort ändern · Fingerabdruck

### Patienten

| Feld | Details |
|---|---|
| Name / Kürzel | Pflicht, freier Text |
| Geburtsjahr | Optional, nur das Jahr |
| Diagnose | Optional, Markdown |
| Anamnese | Optional, Markdown |
| Therapeutische Zielsetzung | Optional, Markdown |
| Sonstiges | Optional, Markdown |
| Status | Aktiv oder abgeschlossen |

- Die Seite eines Patienten hat vier Reiter: **Übersicht** (die Felder) · **Termine** · **Tests** · **Bögen**.
- **Abschließen**: ins Doku-Archiv, nur zum Lesen, wiederherstellbar.
- **Endgültig löschen** mit Rückfrage, mit allen Terminen und Messungen; die Datenbank überschreibt Gelöschtes. In älteren Backups steckt es noch: die nächtlichen fallen nach 7 Nächten weg, die von Hand gespeicherten bleiben, bis man sie löscht.

### Termine

- Datum (Pflicht, Standard heute), Uhrzeit optional und **eine** Dokumentation als Markdown
- Optionale **Termin-Vorlage**, zentral angelegt, füllt neue Termine vor; im Termin frei änderbar
- Im Reiter Termine die neuesten oben, mit Datum und der ersten Zeile als Vorschau
- Termine sind nur Daten, an denen dokumentiert wird: keine Erinnerungen.

### Tests

- **Zentral angelegt**. Ein Test hat einen oder mehrere **Werte**, optional eine **Summe** daraus.
- Je Wert: Name, Einheit (optional), erlaubter Bereich (optional), Nachkommastellen ja/nein, **Richtung** (höher oder niedriger ist besser); die Reihenfolge ist frei.
- Nur Zahlenwerte; je Messung eine optionale Bemerkung.
- Änderungen an einem Test gelten auch für seine alten Messungen (Hinweis mit ihrer Anzahl). Ein Wert, der schon gemessen wurde, wird beim Entfernen stillgelegt statt gelöscht. Ein Test lässt sich archivieren (für neue Messungen nicht mehr wählbar) oder mit allen Messungen endgültig löschen.
- **Messungen** immer an einem Termin, mit dessen Datum; mehrere Tests je Termin.
- **Entwicklung** im Reiter Tests: je gemessenem Test eine Karte mit dem letzten Wert (bzw. der Summe) und der Veränderung zur ersten Messung, besser oder schlechter nach der Richtung. Der Verlauf zeigt je Wert ein Liniendiagramm über die Zeit und darunter alle Messungen als Tabelle; eine Zeile öffnet ihren Termin. Kein Vergleich zwischen Patienten.

### Assessmentbögen

Abgestimmt im Interview vom 08.11.2026.

- **Eingebaut, nicht änderbar**: die Bögen aus der Kategorie „Scores“ der Downloads von DIGOTOR (digotor.info), übernommen wird ihr Inhalt (Items, Antworten, Punkte, Auswertung), nicht die PDFs. Keine eigenen Bögen; ein neuer Bogen kommt mit einem App-Update. Weggelassen werden Fachtexte (Artikel, Schlafhygiene, Nachbehandlung und Expertenkonsens Spinalstenose), Varianten (Word, mit DIGOTOR-Logo) und der englische Anamnesebogen.
- Der Wortlaut der Bögen steht im Quellcode; das Repo ist deshalb **privat**.
- **Bausteine**: Antwort-Items mit festen Antworten und Punkten; ohne Punkte Ja/Nein, Skala (z. B. 0–10, auch in Schritten wie 0, 10 … 100), „Nicht zutreffend“ als Antwort, die wie keine zählt, Ankreuzliste, Freitext und **Körperregionen** zum Ankreuzen mit Freitext (statt „bitte einzeichnen“).
- **Auswertung wie im Original**: Summe, Prozent, Teilskalen, umgekehrt gepolte Items, Regeln für fehlende Antworten und die Einstufung als Text; live im Bogen. Reicht das Beantwortete nach diesen Regeln nicht, „Ergebnis: –“. Die Richtung (höher oder niedriger ist besser) je Ergebnis kommt aus dem Bogen.
- **Am Termin**: „+ Bogen“ unter den Tests; ein Bogen hat das Datum seines Termins, ein Termin kann mehrere haben. Ändern, mit Rückfrage löschen; ein gelöschter Termin nimmt seine Bögen mit. Beim abgeschlossenen Patienten nur zum Lesen. Ausgefüllt wird nur in der eigenen Hand, kein Patientenmodus zum Weiterreichen des Handys.
- **Auswahl** bei „+ Bogen“: nach Unterkategorie wie bei DIGOTOR, Suche nach Name und Abkürzung, oben „Zuletzt benutzt“ (die letzten 5). Ein Bogen in mehreren Kategorien ist derselbe Bogen. Unter **Bögen** im Menü lassen sich Bögen ausblenden.
- **Reiter Bögen** beim Patienten: je Bogen mit Ergebnis eine Karte wie bei den Tests (letztes Ergebnis, Veränderung zur ersten Ausfüllung, besser oder schlechter); der Verlauf mit einem Liniendiagramm je Ergebnis (bei Teilskalen je Teilskala) und einer Tabelle, eine Zeile öffnet den Bogen am Termin. Darunter die Bögen ohne Ergebnis nach Datum.
- Die Doku-Suche findet die Freitexte der Bögen; Bögen kommen ins Backup; es gelten die Regeln der Insel.

## 15. Sprachen

Sprachunterricht festhalten: gehaltene Sessions mit Zeit, Lehrer, Themen und Notizen, dazu die Themen, die bis zu einer Prüfung noch dran sind. Gedacht für Unterricht über italki, aber für jeden Unterricht brauchbar. Erreichbar über Sonstiges (§1). Die App holt nichts ab (§9: kein Internet); alles wird von Hand eingetragen. Hinter der App-Sperre wie alles andere, ohne eigene Sperre.

### Sprachen & Lehrer

- **Sprachen**: Name (Pflicht, eindeutig). Anlegen, umbenennen, archivieren; eine archivierte wird nicht mehr angeboten, ihre Sessions bleiben.
- **Lehrer**: Name (Pflicht), optionale Notiz, mindestens eine Sprache, die sie unterrichten. Anlegen, ändern, archivieren wie Sprachen. Eine weggenommene Sprache lässt die alten Sessions, wie sie sind; der Lehrer wird für sie nur nicht mehr angeboten.
- Beides lässt sich im Session-Editor nebenbei anlegen und über das Menü der Startseite verwalten.

### Sessions

Nur gehaltene Sessions; geplant wird mit To-dos und Routinen.

| Feld | Details |
|---|---|
| Datum | Pflicht, Standard heute; keine Uhrzeit |
| Dauer | Pflicht, in Minuten; Schnellwahl 30 / 45 / 60 / 90 und freie Eingabe |
| Sprache | Pflicht |
| Lehrer | Pflicht; angeboten werden die Lehrer der gewählten Sprache, dazu „Neuer Lehrer“ (gleich mit dieser Sprache) und „Anderen Lehrer wählen“ (gibt einem vorhandenen die Sprache dazu) |
| Preis | Optional, Euro mit Cent; nur für die Auswertung, keine Buchung im Haushaltsbuch |
| Themen | Die behandelten Themen: aus der Liste der Sprache gewählt oder neu getippt |
| Notiz | Optional, Markdown wie in den Notizen (§7), bis 100 000 Zeichen |
| Anhänge | Bis zu 10 Fotos und PDFs |

- Ändern und, mit Rückfrage, löschen; eine gelöschte Session nimmt ihre Anhänge mit.
- Keine Tags, nichts in Heute, keine Erinnerungen.

### Import & Anhänge

- **Textdatei**: Ihr Text wird an die Notiz der Session angehängt und ist danach wie getippter Text. Was die Notiz über 100 000 Zeichen brächte, wird abgelehnt.
- **Foto und PDF** werden Anhänge: über den Dateiwähler des Handys gewählt, ein Foto auch mit „Foto aufnehmen“ über die Kamera-App des Handys, ohne Kamera-Berechtigung (§11). Das so aufgenommene Foto liegt als einzige Ausnahme von §9 unverschlüsselt im Speicher der App, und nur bis die App es eingelesen hat; gleich danach wird es gelöscht. Hat das Handy keine Kamera-App, steht am Knopf „Keine Kamera-App gefunden.“; ebenso bei den Gründen (§18) und den Ereignissen im Tracking (§17). Fotos werden auf höchstens 2000 px an der langen Kante verkleinert; ein PDF darf höchstens 10 MB haben.
- Anhänge liegen verschlüsselt im Speicher der App (§9) und werden in der App angezeigt: Fotos mit Zoom, PDFs seitenweise. Einzeln löschbar; „Exportieren“ speichert eine Kopie über den Dateiwähler. Kein Teilen an andere Apps, keine Texterkennung.
- Anhänge stehen im Backup (§10).

### Themen & Prüfungen

- **Themen** gehören zu einer Sprache und sind optional einer Prüfung zugeordnet. Anlegen in der Themenliste oder beim Tippen in einer Session; ein dort neu getipptes landet offen und ohne Prüfung auf der Liste.
- Ein Thema ist **offen** oder **abgehakt**. Abgehakt wird nur von Hand, und es lässt sich wieder öffnen; dass eine Session es behandelt hat, hakt es nicht ab. Das Thema zeigt, in wie vielen Sessions es dran war und wann zuletzt.
- **Prüfungen**: je Sprache beliebig viele, mit Name und Datum. Die nächste anstehende steht oben mit den Tagen bis dahin, den offenen Themen und dem Tempo, das sie verlangen („noch 43 Tage · 12 von 30 offen · etwa 2 Themen pro Woche“): offene Themen geteilt durch die verbleibenden Wochen (Tage bis zur Prüfung durch 7, ganze Wochen, mindestens 1), aufgerundet; in der letzten Woche statt dessen „· 12 Themen bis zur Prüfung“. Ohne offene Themen, am Tag der Prüfung und danach kein Tempo; in ihrer Gruppe im Reiter Themen und im Zielbaum steht es nicht.
- Eine Prüfung wird von Hand als **abgelegt** markiert, optional mit einem Ergebnis als Freitext; zurücknehmen lässt es sich. Ihre Themen bleiben bei ihr, nur zum Nachlesen; offene lassen sich einzeln oder alle zusammen zu einer anderen Prüfung verschieben.
- **Ziel**: Eine Prüfung kann an höchstens einem Ziel hängen (§6), gewählt im Editor der Prüfung. Dort ist sie ein Teil wie ein To-do, mit eigener Zeile („Prüfung: Arabisch A2 · 18 von 30 Themen“): Ihr Fortschritt ist der Anteil abgehakter Themen (ohne Themen 0 %), erledigt ist sie, sobald sie abgelegt ist. Nimmt man „abgelegt“ zurück, öffnet das ein dadurch erledigtes Ziel wieder. Eine gelöschte Prüfung verschwindet aus dem Ziel; wird das Ziel gelöscht, bleibt die Prüfung ohne Ziel.

### Auswertung & Aufbau

- **Startseite**: oben Stunden und Anzahl Sessions für diesen Monat, dieses Jahr und insgesamt; darunter je Sprache eine Karte mit ihren Zahlen, ihrer nächsten Prüfung und, sobald sie Karteikarten hat, was das Tagespensum noch offen hat, fällige und neue getrennt, weil neue mehr Zeit brauchen: „Heute: 18 fällig · 5 neu“, ohne neue „Heute: 18 fällig“, nur mit neuen „Heute: 5 neu“, jede Richtung einer Karte für sich, mit „Üben“, geschafft „Für heute geschafft“ (unten, Vokabeltrainer); „+“ legt eine Session an.
- **Seite einer Sprache** mit vier Reitern: **Sessions** (nach Datum, filterbar nach Lehrer), **Themen** (nach Prüfung gruppiert, mit Abhaken), **Karten** (Vokabeltrainer) und **Auswertung** (Stunden, Sessions und, wo Preise stehen, Kosten je Lehrer, für Monat, Jahr und insgesamt; sobald es Karten gibt, darüber „Karten: 312 · sicher 120 · heute fällig 23“, je Zeitraum, wie regelmäßig geübt wurde, „Diesen Monat an 12 von 16 Tagen geübt · 240 Abfragen · 85 % gewusst“, für Jahr und insgesamt „an 120 Tagen geübt · …“, und, außer bei einer archivierten Sprache, „Morgen fällig: 14 · nächste 7 Tage: 60“). Geübt ist ein Tag mit einer Antwort zu einer Karte der Sprache, nach dem Kalender des Handys; „von 16 Tagen“ sind die Tage des Monats bis heute. „Gewusst“ ist der Anteil der Antworten außer „Nochmal“, ohne die allererste Antwort jeder Richtung, da war die Karte noch nicht gelernt. Die Vorschau zählt die Richtungen, die morgen bzw. von morgen an in den nächsten sieben Tagen fällig werden, ohne neue Karten. Unterrichtet ein Lehrer mehrere Sprachen, zählt jede Sprache für sich.
- Keine Diagramme.
- Sessions kommen in die Backups und in die Suche (§8): Notiz, Themen und Name des Lehrers.

### Vokabeltrainer

Karteikarten je Sprache, abgefragt in wachsenden Abständen, die der Algorithmus FSRS-6 plant (Formeln, Parameter und Testwerte: `docs/research/spaced-repetition.md`).

| Feld | Details |
|---|---|
| Vorderseite | Pflicht, bis 200 Zeichen: das Wort oder der Satz in der Sprache |
| Rückseite | Pflicht, bis 500 Zeichen: die Übersetzung |
| Umschrift | Optional |
| Notiz | Optional |
| Thema | Optional, aus den Themen der Sprache |
| Beispielsatz | Optional, bis 500 Zeichen: ein Satz in der Sprache mit der Vorderseite darin |
| Wurzel | Optional, bis 100 Zeichen: die Wortwurzel (etwa ك-ت-ب); mehrere Wurzeln einer Wendung getrennt mit „/“; im Editor unter der Notiz, nur solange die Sprache „Wurzeln“ zeigt |

- **Planung**: FSRS-6 mit seinen 21 Standardparametern und einer gewünschten Behaltensquote von 90 %, in ganzen Kalendertagen, ohne Lernschritte in Minuten und ohne zufällige Streuung; selbst gerechnet, ohne fremde Bibliothek. Je Karte merkt sich die App Stabilität, Schwierigkeit, den Tag der letzten Abfrage und die Fälligkeit, dazu ein Protokoll jeder Abfrage. **Protokoll exportieren** (#178) im Menü des Reiters Karten speichert es je Sprache über den Speicherdialog als JSON, so wie der Optimierer von `py-fsrs` es liest (je Antwort `card_id` für eine Richtung einer Karte, `rating`, `review_datetime` in UTC, `review_duration`), nach dem Hinweis, dass die Datei nicht verschlüsselt ist; darin nur die Antworten zu den Karten dieser Sprache, ohne die Texte der Karten. **Sicher** ist eine Karte, deren zuletzt geplanter Abstand mindestens 21 Tage beträgt.
- **Abfrage**: Die Karte zeigt die Vorderseite, in der Rückrichtung die Rückseite mit dem Vermerk „Rückrichtung“; „Aufdecken“ zeigt den Rest. Vier Antworten: **Nochmal · Schwer · Gut · Leicht**, jede mit dem Abstand, den sie ergäbe: unter einem Monat in Tagen („8 T“), dann in Monaten („4,5 Mon.“), ab einem Jahr in Jahren („2,1 J.“); TalkBack sagt ihn mit der Antwort („Gut, in 8 Tagen“). „Aufdecken“ und die Antworten stehen immer unten, wo der Daumen ist; ein Tippen auf die Karte deckt sie auch auf, außer beim Eintippen. Ein Balken oben zeigt, wie weit die Runde ist. „Schwer“ heißt gewusst, aber mit Mühe; nicht gewusst ist „Nochmal“. Nach „Nochmal“ kommt die Karte in derselben Runde wieder. Oben in der Leiste nimmt „Letzte Antwort zurücknehmen“ die letzte Antwort der Runde zurück, eine Stufe und nur solange die Abfrage offen ist, auch beim Thema üben: die Richtung der Karte steht wieder wie vor der Antwort, ihr Eintrag im Protokoll ist gelöscht, die Karte kommt verdeckt wieder, Position und Runde wie vorher; Karten-Ziele gleichen sich an, eine durch das Pensum erledigte Routine bleibt erledigt. Daneben öffnet ein Stift „Karte ändern“ den Editor der gezeigten Karte, auch beim Thema üben; zurück steht die Abfrage an derselben Stelle, die Karte aufgedeckt oder nicht wie vorher, mit den geänderten Texten, ihre Planung unverändert. Gelöscht, oder die gezeigte Rückrichtung nicht mehr abgefragt, geht die Runde mit der nächsten Karte weiter. Am Ende steht unter „Für heute geschafft: 23 Karten“ die Bilanz „19 gewusst · 4 Nochmal“: je abgefragter Richtung des Tages ihre erste Antwort an diesem Tag, aus dem Protokoll, auch nach Verlassen und Fortsetzen; eine nach „Nochmal“ in der Runde gewusste zählt als „Nochmal“. Hat eine andere nicht archivierte Sprache heute noch Offenes, steht über „Zurück“ „Weiter mit Italienisch (12)“ für die mit dem meisten Offenen (bei gleich viel nach Name); er öffnet deren Abfrage an Stelle dieser. Beim Thema üben nur die Bilanz. **Nicht gewusste** (#166): Eine Richtung, deren letzte Antwort heute „Nochmal“ war, ist heute nicht gewusst. Ist das Tagespensum geschafft und gibt es solche, steht neben „Für heute geschafft“ (Startseite von Sprachen, Reiter Karten) und am Ende der täglichen Abfrage (über „Weiter mit …“) „Nicht gewusste üben (4)“: Es fragt sie je einmal ab, nach „Nochmal“ in der Runde wieder, und endet mit „Nicht gewusste geübt: 4 Karten“, ohne Bilanz. Die Antworten zählen wie beim Thema üben; das Pensum bleibt geschafft.
- **Eintippen**: Je Sprache wählt das Menü des Reiters Karten „Abfrage: aufdecken / eintippen“ (Standard aufdecken), für die tägliche Abfrage wie für Thema und Prüfung üben. Eingetippt steht unter der Frage ein Eingabefeld mit offener Tastatur; „Prüfen“ (oder Enter) deckt auf und vergleicht, „Weiß nicht“ deckt auf wie eine falsche Antwort. Verglichen wird wie in der Suche (§8): Groß- und Kleinschreibung, Leerzeichen am Rand und arabische Vokalzeichen zählen nicht; hat die gesuchte Seite mehrere durch Komma oder Semikolon getrennte Bedeutungen („Buch, Heft“), reicht eine. Richtig: „Richtig“, und „Gut“ ist hervorgehoben; nur in den Vokalzeichen anders: „Richtig, bis auf die Vokalzeichen“ mit beiden Schreibweisen; falsch: die Eingabe durchgestrichen, die richtige Antwort darunter, „Nochmal“ hervorgehoben. Bewertet wird weiter von Hand: Alle vier Antworten bleiben, die Hervorhebung ist nur ein Vorschlag. In der Rückrichtung wird die Seite in der Sprache getippt, und das Feld bittet die Tastatur um die Sprache, die auf Deutsch (oder Englisch, #175) so heißt wie die Sprache der App (wie bei den Stimmen); sonst um keine. Die Eingabe wird nicht gespeichert.
- **Vokalzeichen ausblenden**: Je Sprache, sobald eine ihrer Karten Vokalzeichen hat, im Menü des Reiters Karten „Vokalzeichen ausblenden: nie“, als schwierigere Stufe die Wahl „Vokalzeichen in der Frage ausblenden“: **nie** (Standard) · **bei sicheren Karten** · **immer** (#174). „Immer“ lässt sie in der Frage der Hinrichtung weg, „bei sicheren Karten“ nur, wenn diese Richtung sicher ist (zuletzt geplanter Abstand mindestens 21 Tage), wie ein Lehrer bekannte Wörter unvokalisiert schreibt. Weggelassen steht die Vorderseite in der Frage ohne Vokalzeichen (dieselben Zeichen, die die Suche übergeht, dazu das Tatweel), aufgedeckt immer mit ihnen. In der Rückrichtung ändert sich nichts. An der Karte wird nichts gespeichert.
- **Beispielsatz**: Die Vorderseite wird im Satz gesucht wie in der Suche (§8): Groß- und Kleinschreibung und Vokalzeichen zählen nicht, ein ganzes Wort geht vor einem Teil eines Wortes. In der Hinrichtung steht der Satz aufgedeckt unter der Rückseite, die Vorderseite darin hervorgehoben. In der Rückrichtung steht er schon unter der Frage, mit „…“ an der Stelle der Vorderseite, aufgedeckt mit ihr hervorgehoben; in der Hinrichtung keine Lücke, weil die Frage das Wort schon zeigt. Steht die Vorderseite so nicht im Satz (etwa gebeugt), steht er in beiden Richtungen erst nach dem Aufdecken da, und der Editor sagt: „Die Vorderseite steht so nicht im Satz; er wird erst nach dem Aufdecken gezeigt.“
- **Wurzel** (#172): Je Sprache im Menü des Reiters Karten „Wurzeln“ an/aus: bei einer Sprache namens „Arabisch“ (oder „Arabic“) von selbst an, sonst aus, bis man es umstellt; ein Abgleich mit `wurzel` schaltet es ein, auch wenn es von Hand ausgeschaltet war. Aus, zeigen Editor, Abfrage und Suche keine Wurzel; gespeicherte bleiben. Verglichen wird ohne Trennzeichen, Leerzeichen und Vokalzeichen: „ك-ت-ب“, „ك ت ب“ und „كتب“ sind dieselbe Wurzel; von mehreren reicht eine gemeinsame. Die **Wortfamilie** sind bis zu fünf andere Karten der Sprache mit einer gemeinsamen Wurzel, nach Vorderseite: Aufgedeckt zeigt die Abfrage unter der Notiz „Wurzel ك-ت-ب“ und „Gleiche Wurzel: كتاب · مكتب“, ohne solche Karten nichts davon; der Karten-Editor zeigt dieselbe Zeile unter dem Feld Wurzel, ein Eintrag öffnet die Karte. Die Suche (§8) und das Suchfeld im Reiter Karten finden Karten nach Wurzel, mit und ohne Trennzeichen.
- **Hakt**: Eine Richtung einer Karte hakt, wenn unter ihren letzten 8 Antworten (ohne ihre allererste) mindestens 4-mal „Nochmal“ steht; eine Karte hakt, wenn eine ihrer Richtungen hakt. Gerechnet aus dem Protokoll, ohne eigenes Feld: Wird die Karte danach gewusst, verschwindet die Marke von selbst. Der Karten-Editor sagt oben „Diese Karte hakt: In letzter Zeit oft „Nochmal“. Eine Eselsbrücke in der Notiz oder eine Aufteilung hilft oft.“; die Auswertung nennt „· hakt 3“. Nur eine Marke: Die Abfrage zeigt nichts davon und fragt solche Karten weiter ab.
- **Tagespensum** einer Sprache: alle fälligen Karten und dazu höchstens 10 neue am Tag (je Sprache einstellbar, 0–50), mit einer Grenze nur bis zu ihr (unten, Grenzen nach einer Pause). Geschafft ist es, wenn nichts davon mehr offen ist. An einem Schontag (§1) nimmt es keine neuen Karten; das Fällige bleibt darin. Solange eine Sprache heute Offenes hat, lässt es sich auch direkt aus der oberen Leiste von Heute üben (§1).
- **Grenzen nach einer Pause**: Damit sich ein Rückstand auf mehrere Tage verteilt, gibt es zwei Grenzen der Abfragen am Tag, beide Standard „ohne Grenze“: je Sprache im Menü des Reiters Karten („Höchstens Abfragen am Tag“, 20–500) und über alle Sprachen im Menü der Startseite von Sprachen („Höchstens Abfragen am Tag, alle Sprachen“, 20–1 000), in Schritten von 10. Die Abfragen eines Tages sind die Richtungen, die das Pensum an dem Tag nimmt, abgefragte und offene; eine Wiederholung nach „Nochmal“ zählt nicht noch einmal. Der Rückstand einer Sprache an einem Tag sind ihre an dem Tag schon abgefragten fälligen Richtungen und die noch fälligen; er bleibt so über den Tag gleich. Ihr Anteil an der übergreifenden Grenze ist die Grenze mal ihr Rückstand geteilt durch den aller nicht archivierten Sprachen, so gerundet, dass die Anteile zusammen die Grenze ergeben (größter Rest zuerst, bei Gleichstand nach Name); ohne Rückstand hat sie keinen Anteil und keine Grenze daraus. Ihre Grenze an einem Tag ist das Kleinere aus der eigenen und dem Anteil. Mit Grenze nimmt das Pensum die am längsten fälligen Richtungen bis zur Grenze; wartet Fälliges darüber hinaus, keine neuen Karten, sonst neue wie sonst, soweit die Grenze reicht. Ist die Grenze erreicht, ist das Pensum geschafft, auch für eine Routine „Erledigt durch Vokabeln“; auch wenn eine geänderte oder gelöschte Karte oder eine gesenkte Grenze den Anteil einer anderen Sprache verschiebt, und auch ohne eine Antwort an dem Tag (etwa wenn eine Sprache aus dem Archiv zurückkommt und die Anteile verschiebt): sobald die App sich zeigt, um Mitternacht und wenn sich die Anteile verschieben, je Routine einmal am Tag. Startseite und Reiter Karten nennen, was wartet: „Heute: 30 fällig · 140 warten“, geschafft „Für heute geschafft · 140 warten“. Thema und Prüfung üben kennen keine Grenze und zählen nicht gegen sie; die Auswertung zählt alles Fällige. Die übergreifende Grenze steht im Backup wie die Daten, nicht in den Einstellungen des Geräts.
- **Beide Richtungen**: Der Haken „In beide Richtungen abfragen“ (Standard aus) beim Anlegen und Ändern fragt eine Karte auch von der Rückseite zur Vorderseite ab. Jede Richtung hat ihre eigene Planung (Stabilität, Schwierigkeit, Fälligkeit, Protokoll), wie zwei Karten. Im Tagespensum zählt die Rückrichtung als eigene Abfrage, neu begonnen auch als eigene neue Karte. Hin- und Rückrichtung derselben Karte kommen nie am selben Tag, auch nicht beim Thema üben; eine neue Karte fragt zuerst die Hinrichtung. **Sicher** ist eine solche Karte erst, wenn beide Richtungen sicher sind (auch für Themen und das Karten-Ziel). Ausschalten löscht Planung und Protokoll der Rückrichtung, mit Rückfrage. Beim Import aus Notiz oder Datei gilt ein Haken für alle Karten des Imports.
- **Vorlesen & Audiodateien**: Mit einer für die Sprache gewählten **Stimme** liest ein Lautsprecher-Knopf die Seite in der Sprache (die Vorderseite) mit der Sprachausgabe von Android vor, nur auf Knopfdruck, nie von selbst, auch nicht beim Aufdecken (außer in der Hör-Abfrage, s. u.): in der Abfrage in der Hinrichtung an der Frage, in der Rückrichtung erst nach dem Aufdecken, damit er die Antwort nicht verrät; im Karten-Editor am Feld Vorderseite zum Probehören. Hat eine Karte eine aus einem Vokabelordner importierte Audiodatei, spielt diese statt der Sprachausgabe (auch ohne gewählte Stimme): in der Hinrichtung automatisch beim Erscheinen der Vorderseite, in der Rückrichtung automatisch beim Aufdecken sowie jederzeit erneut über den Lautsprecher-Knopf und im Karten-Editor. Die Audiodateien liegen nur lokal verschlüsselt (AES-256-GCM) auf dem Gerät, werden direkt aus dem Arbeitsspeicher abgespielt (nie im Klartext auf der Platte) und stehen nicht im Backup; nach einem Backup-Restore werden veraltete lokale Audiodateien geleert und bei Bedarf einfach neu aus dem Vokabelordner abgeglichen. Die Stimme wählt man in „Sprachen verwalten“ im Menü der Sprache: „Keine“ (Standard) oder eine der Stimmen des Handys, die **ohne Netz** auskommen, zuerst die, deren Sprache auf Deutsch oder Englisch so heißt wie die Sprache der App; der Dialog sagt, wie man in den Einstellungen von Android weitere lädt. Eine Stimme, die Netz braucht oder nicht installiert ist, wird nie angeboten und nie benutzt, auch nicht als Ersatz; ist die gewählte nicht mehr auf dem Handy, gibt es keinen Knopf, und die Verwaltung sagt es (entschieden am 16.11.2026).
- **Hör-Abfrage** (#175, optional): Je Sprache im Menü des Reiters Karten „Abfrage: lesen / hören“ (Standard lesen); „hören“ wird angeboten, solange für die Sprache eine Stimme ohne Netz gewählt und auf dem Handy ist oder mindestens eine Karte eine importierte Audiodatei hat. Hören, Hinrichtung: Die Vorderseite wird beim Erscheinen der Karte abgespielt bzw. vorgelesen und nicht gezeigt; an ihrer Stelle „Nochmal hören“ und „Langsamer“. „Langsamer“ ist eine feste Stufe, je Sprache im selben Menü einstellbar („Langsamer: 70 %“): 50–90 % des gewohnten Tempos in Zehnerschritten, Standard 70 %. „Aufdecken“ zeigt Vorderseite, Rückseite, Umschrift und Notiz; die vier Antworten wie sonst. Rückrichtung: gefragt wie sonst; aufgedeckt wird die Vorderseite einmal abgespielt bzw. vorgelesen. Karten ohne Audiodatei nutzen die gewählte Stimme als Ersatz oder werden ohne Stimme lesend gefragt. Mit „eintippen“ kombinierbar: getippt wird die Bedeutung. Die Vokalzeichen-Einstellung spielt beim Hören keine Rolle. Fällt die Stimme weg (deinstalliert) und es gibt keine Audiodateien, fragt die Abfrage wieder lesend, stellt die Sprache auf „lesen“ zurück und sagt es einmal über der Karte, an der es auffällt; meldet die Sprachausgabe gar keine Stimmen (etwa weil sie nicht antwortet), fragt die Abfrage dieses Mal lesend, ohne Hinweis, und die Sprache bleibt auf „hören“; wird die Stimme in der Verwaltung auf „Keine“ gestellt, ebenso, ohne Hinweis. Muss mit Arabisch und Thai gehen: Für Tastatur und Stimmen gilt der Name einer Sprache auch auf Englisch, „Thai“ wie „Thailändisch“, „Arabic“ wie „Arabisch“ (abgestimmt am 30.11.2026).
- Keine eigenen Mikrofonaufnahmen, keine Bilder. Die synthetische Stimme beim Vorlesen ist keine Aufnahme; importierte Audiodateien stammen ausschließlich aus dem gewählten Vokabelordner.
- **Anlegen**: von Hand, mit „Speichern und neue“ auch eine nach der anderen, ohne den Editor zu verlassen (Thema und Richtungen bleiben); eine Vorderseite, die es schon gibt, meldet der Editor schon beim Tippen; aus einer Session-Notiz (Zeilen mit „ – “, „ = “ oder Tabulator werden als Vorder- und Rückseite vorgeschlagen, zum Ankreuzen); aus einer Textdatei über den Dateiwähler (je Zeile Vorderseite, Rückseite, Umschrift, Notiz, Beispielsatz, Wurzel, die letzten vier optional, getrennt mit Tabulator oder Semikolon, bis 2 000 Zeilen). Eine Karte, deren Vorderseite es in der Sprache schon gibt, wird übersprungen und gezählt.
- **Abgleich einer Vokabeldatei** (#165): „Vokabeldatei abgleichen“ im Menü des Reiters Karten liest über den Dateiwähler eine Vokabeldatei (JSON mit der Liste `vokabeln`, je Eintrag Pflicht `ar_unvokalisiert` und `bedeutung`, optional `id`, `ar_vokalisiert`, `wortart`, `wurzel`, `kategorie`, `audio`; alles andere wird übergangen; bis 3 MB und 5 000 Vokabeln), erkannt am Inhalt, nicht an der Endung. **„Vokabelordner abgleichen“** wählt stattdessen über den Ordnerwähler den Workspace-Ordner mit `vokabeln.json` und dem dazugehörigen `audio/`-Unterordner: referenzierte relative Pfade (z. B. `audio/v0039.mp3`, bis 2 MB pro Datei, abspielbar geprüft) werden lokal verschlüsselt auf die Karten übernommen, bei Änderung aktualisiert und bei `"audio": null` entfernt; fehlende oder nicht abspielbare Audiodateien nennt die Vorschau; ein Einzeldatei-Abgleich lässt bestehende Audiodateien unberührt. Jede Vokabel findet ihre Karte über ihren Schlüssel (`id`, sonst `ar_unvokalisiert`), den die Karte sich merkt; findet der Schlüssel keine, wird eine von Hand angelegte Karte – und bei einer Vokabel ohne `id` auch eine Karte, deren Schlüssel in der Datei nicht mehr vorkommt – über ihre Vorderseite ohne Vokalzeichen verbunden. Vorderseite ← `ar_vokalisiert` (sonst `ar_unvokalisiert`), Rückseite ← `bedeutung`, Notiz ← `wortart`, Wurzel ← `wurzel` (#172; bis dahin stand sie als „Wortart · Wurzel …“ in der Notiz: der erste Abgleich danach nimmt sie dort heraus und zeigt das bei allen Karten aus der Datei), Thema ← `kategorie` (fehlende Themen werden angelegt). Neue Vokabeln werden neue Karten, Standard „In beide Richtungen abfragen“; bei den anderen ändert der Abgleich nur diese Felder, Planung, Protokoll, Umschrift, Beispielsatz und Richtungen bleiben. Keine Karte wird gelöscht; eine gelöschte wird wieder angeboten. Eine Vokabel, deren Vorderseite schon eine andere Karte hat, und Schlüssel, die doppelt vorkommen, werden übersprungen und genannt. Vorher eine Vorschau „8 neu · 2 geändert · 50 unverändert“ mit den neuen Karten zum Abwählen und den Änderungen alt → neu; übernommen wird alles in einem Zug; ist nichts zu tun: „Alles schon aktuell“.
- **Lernstand in die Vokabeldatei schreiben** (#173): „Lernstand in Vokabeldatei schreiben“ im Menü des Reiters Karten liest über den Dateiwähler die aktuelle Vokabeldatei und speichert nach dem Hinweis, dass die Datei nicht verschlüsselt ist, über den Speicherdialog (Vorschlag „vokabeln.json“) eine neue Fassung; die gewählte Datei bleibt unberührt. In ihr sind nur `status` und `fehler_zaehler` der Vokabeln mit Karte neu gesetzt (zugeordnet wie beim Abgleich: über den Schlüssel, sonst über die Vorderseite ohne Vokalzeichen; fehlen sie, kommen sie ans Ende des Eintrags); alle anderen Felder (insbesondere `id` und `audio`), Vokabeln ohne Karte, die Reihenfolge und die Schreibweise der Datei bleiben, in `meta` werden `gesamt_bekannt` und `gesamt_neu` nachgezählt, wenn es sie gibt. `status`: „bekannt“, wenn die Karte sicher ist (in beiden Richtungen, wenn sie so abgefragt wird), „in_arbeit“, wenn sie schon abgefragt wurde, sonst „neu“. `fehler_zaehler`: die Antworten „Nochmal“ im Protokoll der Karte ohne die allererste Antwort je Richtung. Der Abgleich übergeht `status` und `fehler_zaehler` weiter: Planung, Protokoll und „sicher“ ändert er nie.
- **Reiter Karten** auf der Seite einer Sprache: oben „Heute: 18 fällig · 5 neu“ mit „Üben“ wie auf der Startseite; über der Liste, wie viele Karten sie zeigt („312 Karten“, mit Themenfilter oder Suche „12 von 312 Karten“); alle Karten auf drei Zeilen in voller Breite: Vorderseite (bis zwei Zeilen), Rückseite, darunter klein ihre nächste Fälligkeit („fällig heute“ in der Primärfarbe), „neu“, die Marke „sicher“, ihr Thema und „hakt“ in der Fehlerfarbe; filterbar nach Thema und, solange es solche gibt, nach „Hakt“; ändern und löschen.
- **Routine**: Eine Routine kann „erledigt durch Vokabeln“ einer Sprache sein (§2): Ist deren Tagespensum geschafft, ist die früheste offene Fälligkeit der Routine von heute erledigt, einmal am Tag: Ist heute schon eine erledigt, bleibt es dabei, auch wenn das Pensum am selben Tag (etwa nach einer angehobenen Grenze) noch einmal geschafft wird. Ist an dem Tag nichts fällig und nichts neu, bleibt die Routine offen.
- **Karten-Ziel**: An einem Ziel (§6) hängt optional „N sichere Karten“ einer Sprache, mit eigener Zeile („Karten: Arabisch · 412 von 1 000“). Der Fortschritt ist ihr Anteil; erreicht, ist der Teil erledigt, wie eine abgelegte Prüfung.
- **Themen**: Ein Thema zeigt „12 Karten · 5 sicher“, die nächste Prüfung die Summe ihrer Themen. „Thema üben“ fragt alle Karten des Themas ab; jede Antwort zählt wie sonst, der Algorithmus rechnet ein, wenn eine Karte früh kommt. „Prüfung üben“ im Menü einer Prüfung fragt ebenso alle Karten ihrer Themen ab, in derselben Reihenfolge und nach denselben Regeln, sobald diese Themen Karten haben, auch bei einer abgelegten; am Ende „Prüfung geübt: 23 Karten“.
- Karten einer archivierten Sprache bleiben, werden aber nicht abgefragt. Karten kommen in die Backups und in die Suche (§8), mit allen Feldern bis zum Beispielsatz, die Wurzel nur solange die Sprache „Wurzeln“ zeigt.

## 16. Eingang

Ein Gedanke soll in der App landen, bevor er weg ist; sortiert wird später.

- **Festhalten**: Die Zeile oben in Heute („Was geht dir durch den Kopf?“) nimmt einen Text, Enter legt ihn im Eingang ab. Kein Formular, kein Speichern-Knopf. Bis 1 000 Zeichen.
- **Eingang**: Liegt etwas darin, zeigt Heute unter der Zeile „Eingang (3)“; Antippen öffnet die Liste, das Neueste oben.
- **Einsortieren**: Jeder Eintrag bietet „To-do · Notiz · Routine · Karte · Löschen“, „Karte“ nur, solange es eine nicht archivierte Sprache gibt. Die ersten drei öffnen den bekannten Editor, die erste Zeile des Textes als Titel bzw. Name, der Rest als Beschreibung bzw. Text. „Karte“ öffnet den Karten-Editor (§15), bei mehreren Sprachen nach der Wahl der Sprache, die der zuletzt angelegten Karte oben, die anderen nach Name: Liest sich die erste Zeile wie bei „Karten aus der Notiz“ als Vorder- und Rückseite („kitab – Buch“, „ = “, Tabulator), sind das die Seiten, sonst ist sie die Vorderseite, so lang eine sein darf, gekürzt wie ein Titel; der Rest wird Notiz; „Speichern und neue“ gibt es von hier aus nicht. Der Eintrag verschwindet erst, wenn dort gespeichert ist. Löschen mit „Rückgängig“.
- **Datum und Uhrzeit erkennen** (#171): Beim Einsortieren als To-do (nicht als Routine) sucht die App in der ersten Zeile nach Datum und Uhrzeit: heute, morgen, übermorgen; Wochentage ausgeschrieben und kurz („Donnerstag“, „Do“, „nächsten Montag“; „So“ nur großgeschrieben, weil „so“ ein Wort ist), der nächste solche Tag, heute ausgenommen; „am 3.12.“, „3.12.2026“, „3. Dezember“, ein Datum ohne Jahr, das schon vorbei ist, im nächsten Jahr; „in 3 Tagen“, „in 2 Wochen“; „nächste Woche“ (Montag) und „am Wochenende“ wie im Menü (§1); Uhrzeiten „um 15 Uhr“, „15:30“, „15.30 Uhr“, nicht „halb 4“. Eine Uhrzeit ohne Datum ist heute. Erkanntes wird Fälligkeit und Uhrzeit im Editor und fällt aus dem Titel; der Editor sagt, was erkannt wurde („Erkannt: Do., 3. Dez., 15:00“), alles bleibt änderbar, gespeichert wird erst mit „Speichern“. Bei Zweifel (zwei Daten oder zwei Uhrzeiten, ein Datum, das es nicht gibt) wird nichts erkannt.
- **To-do in einem Tippen** (#186): Erkennt die App so in der ersten Zeile eines Eintrags Datum oder Uhrzeit, zeigt er zusätzlich den Knopf „To-do · Sa., 24. Okt., 15:00“ (über ein Wochenende „To-do · Sa., 24. Okt. bis So., 25. Okt.“). Ein Tippen legt das To-do sofort an, ohne Editor: Titel ohne das Erkannte, der Rest als Beschreibung, Fälligkeit und Uhrzeit wie erkannt, alles Übrige wie bei einem neuen To-do; der Eintrag verschwindet aus dem Eingang. Danach eine Leiste „To-do „…“ angelegt“ mit „Rückgängig“, das das To-do löscht und den Eintrag zurückbringt. „To-do“ öffnet weiter den Editor. Ohne Erkanntes, bei Zweifel oder wenn ohne das Erkannte kein Titel bliebe, gibt es den Knopf nicht.
- **Kurzbefehl**: Langes Drücken auf das App-Symbol bietet „Neuer Gedanke“: Die App öffnet, nach ihrer Sperre, eine schlanke Eingabe mit offener Tastatur, über dem, was offen war.
- **Ohne Entsperren**: Optional (Einstellungen, Standard aus) steht dauerhaft eine stille Benachrichtigung „Gedanke festhalten“ mit Antwortfeld. Was dort getippt wird, landet im Eingang. Sie kann nur schreiben: Sie zeigt nie, was im Eingang liegt, auch nicht das eben Getippte. Auf dem Sperrbildschirm verlangt Android vorher die Entsperrung des Handys, nicht die der App.
- Keine Erinnerungen, keine Tags, keine Verknüpfungen. Der Eingang kommt in die Backups und in die Suche (§8).

## 17. Tracking

Ein eigenes Tagebuch zu Befinden, Puls, Blutdruck und Anstrengung, das Muster sammelt und für Arzttermine aufbereitet. Es stellt **keine Diagnose**, sagt nie „Du hast …“ und gibt keine Anweisungen zu Medikamenten. Es sind Gesundheitsdaten (Art. 9 DSGVO), daher eine Insel wie die Dokumentation (§14). Erreichbar über Sonstiges (§1). Tracking ist die erste Stufe des Tages-Check-ins; der Garmin-Import mit HRV und der Monatsfragebogen sind die zweite (Etappe 16, unten). Ein Stability-Wert ist vorerst nicht vorgesehen, bleibt aber möglich ([ohne-ticket.md](docs/issues/ohne-ticket.md) §1).

**Grundsatz für das öffentliche Repo:** Code, Spezifikation und Tickets beschreiben nur die allgemeine Funktion. Persönliche Werte, Medikamente oder Beschwerden stehen nie im Repo, auch nicht als Beispiel oder Testdaten; Tests benutzen erfundene Werte und Namen wie „Medikament A“.

### Sperre & Insel

- **Tracking-Passwort** (mindestens 8 Zeichen) und optional Fingerabdruck, unabhängig vom Doku-Passwort; eigene SQLCipher-Datenbank, deren Schlüssel nur Passwort oder Fingerabdruck freigeben.
- Sperre, Insel-Regeln und Überschreiben gelöschter Daten wie §14: sofort beim Verlassen, im Hintergrund, bei ausgehendem Bildschirm und nach 5 Minuten ohne Eingabe; nicht in Suche, Heute, Statistik oder Benachrichtigungen; keine Verknüpfung mit Routinen oder anderen Bereichen; Tastatur ohne Lernen; Zwischenablage vertraulich.
- **Ausnahme Messassistent:** Solange ein Stehtest oder eine Ereignismessung läuft, bleibt der Bildschirm an und die 5-Minuten-Sperre ruht. Hintergrund und Bildschirm aus sperren weiter; die Werte bis dahin bleiben erhalten.
- **Ausnahme Kamera und Speicherdialog:** Für ein Foto (Kamera-App) oder die Arzt-PDF (Speicherdialog) bleibt Tracking offen, nur für diesen einen Ausflug, bis das Ergebnis da ist. Kommt die App ohne Ergebnis wieder nach vorn (über den Launcher etwa), sperrt sie. Bildschirm aus sperrt weiter, zurück nach 5 Minuten oder mehr ohne Berührung auch ([ADR 0003](docs/adr/0003-tracking-photos-in-its-database-trips-out-stay-open.md)).
- **Erinnern** tut Tracking nicht. Wer erinnert werden will, legt eine normale Routine an (z. B. „Abendeintrag“); sie weiß nichts von Tracking. Mit „Öffnet in Tracking“ (§2) führt ihre Erinnerung direkt zum Eintrag des Tages, hinter der Tracking-Sperre; gespeichert, ist die Routine erledigt. Tracking erfährt dabei nichts von der Routine, sie nur „gespeichert“. Ebenso öffnet der große Knopf **„Morgeneintrag“/„Abendeintrag“** oben in Heute (§1) den Eintrag des Tages, morgens 6–10 und abends 20–24 Uhr; Heute zeigt dabei nichts aus Tracking und merkt sich nur, dass der Eintrag über die App gespeichert wurde.
- **Backup** in eigener Verschlüsselung wie die Dokumentation (§10); einspielen braucht das Tracking-Passwort, das beim Backup galt. Übernommene Garmin-Werte sind als Kopie im Backup.
- **Export** nur der Arzt-Zusammenfassung als PDF, nur von Hand (unten).
- **Alles löschen** im Menü, mit Rückfrage und Eingabe des Passworts.

### Startseite

- Der heutige Morgen- und Abendeintrag (offen/erledigt), „+ Stehtest“, „+ Ereignis“, „+ Anstrengung“, „+ Episode“ und offene Vorschläge (Anstrengung, laufende Episode).
- **Hinweise**, **Wochenauswertung**, **Verlauf**.
- „Monatsfragebogen fällig“, wenn der letzte mindestens 28 Tage zurückliegt (unten).
- Menü: Symptome · Medikamente · Grunddaten · Pacing-Schwelle · Garmin · Monatsfragebogen · Arzt-Zusammenfassung · Passwort ändern · Fingerabdruck · Alles löschen.

### Tageseinträge

- **Skala** für Symptome und Belastung: 0 = nicht vorhanden, 1 = leicht, 2 = mittel, 3 = schwer. Leer heißt „nicht erfasst“ und zählt nie als 0.
- **Morgens:** Ruhepuls im Liegen, Blutdruck (optional), Schlafdauer, Schlafqualität 0–3 (0 = sehr gut), erholt aufgewacht ja/nein; Hinweis „nach 5 Minuten ruhig liegen, vor Koffein und Medikamenten – sonst vermerken“.
- **Abends:** jedes aktive Symptom 0–3; Belastung körperlich, kognitiv, emotional, sozial 0–3; Arbeitstag, Hitze oder langes Stehen ja/nein; Trinkmenge in Litern, Mahlzeiten, Koffein und Alkohol als Anzahl; je Medikament „wie geplant“ (vorausgewählt) oder abweichend (Uhrzeit oder vergessen); „Crash oder PEM?“ als schneller Einstieg in eine Episode (unten); Notiz (Markdown).
- **Symptome** im Menü: Startliste Erschöpfung, Konzentration, Schlafbedürfnis, Kopfschmerz, Muskelschmerzen, Gelenkschmerzen, Muskelschwäche, Atemnot, Herzrasen, Schwindel im Stehen, Übelkeit, Hautveränderungen, Kälteempfinden, Hitzeempfinden, Stimmung gedrückt, Angst/innere Unruhe; umbenennen, sortieren, ausblenden, eigene ergänzen. Ausgeblendete behalten ihre Werte.
- **Tag:** Bis 04:00 schlägt ein neuer Eintrag den Vortag vor; das Datum lässt sich im Eintrag ändern.
- **Nachtragen** bis 7 Tage zurück. Später als am Folgetag Erfasstes ist still als nachgetragen markiert; die Auswertung zeigt den Anteil.

### Grunddaten & Medikamente

- **Grunddaten:** feste Markdown-Felder mit Leitfragen als Platzhalter: Verlauf (Beginn, Schübe, Infekte oder Belastungen davor, was früher ging), Familie (Thrombosen, Herz, Autoimmunerkrankungen), Schlaf, Ernährung und Substanzen, Sonstiges.
- **Medikamente:** frei eingegeben, ohne Vorschlagsliste: Name, Darreichung, Einnahmezeiten, wofür (optional); eine **Zeitleiste** mit Beginn, Dosisänderungen (Datum, alt → neu) und Ende; Schalter „erhöht laut Beipackzettel das Thromboserisiko“ und „senkt den Puls“; Freitext „Nebenwirkungen, auf die ich achte“.
- Überall der Hinweis: Medikamente nur mit den Behandelnden ändern oder absetzen.

### Garmin über Health Connect

- Liest aus Health Connect, was Garmin Connect dorthin schreibt (ab Android 14): Herzfrequenz, Schlaf, Schritte und, falls vorhanden, Ruhepuls. Nur lesend und nur, solange Tracking entsperrt offen ist; keine Berechtigung für das Lesen im Hintergrund. Beim ersten Einrichten einmal die Berechtigung für ältere Daten, sonst gibt Health Connect nur 30 Tage.
- Die Werte werden als Kopie in der Tracking-Datenbank gespeichert, mit Quelle (App, Gerätetyp) und Zeitpunkt; ein erneutes Lesen ergänzt, ohne zu verdoppeln.
- **„Woher kommen meine Werte?“** im Menü Garmin: je Datentyp die Quellen mit Gerätetyp (Uhr, Brustgurt, unbekannt), Anzahl und letztem Wert.
- **Stufen** nach Aussagekraft; jeder Hinweis nennt die Stufe, die ihn trägt:

| Stufe | Wirkung | Werte |
|---|---|---|
| A – gemessen, gut überprüft | kann einen Hinweis auslösen wie die eigenen Messungen | Herzfrequenz in Ruhe; Herzfrequenz vom Brustgurt (Gerätetyp in Health Connect), auch bei Bewegung; Schritte |
| B – abgeleitet, teilweise überprüft | stützt einen Hinweis, löst allein nichts aus | Herzfrequenz vom Handgelenk oder unbekannter Quelle bei Bewegung; Ruhepuls von Garmin; Nacht-HRV; Schlafdauer |
| C – eigene Garmin-Berechnung oder schwach überprüft | nur in Verlauf und PDF, gekennzeichnet als „Garmin-Schätzung“ | HRV-Status, Schlafphasen, Sleep Score, Intensitätsminuten, Stress, Body Battery, SpO₂ |

- „In Ruhe“ heißt: keine Schritte in der Minute davor und danach, oder ein Stehtest. Die Zuordnung steht mit ihren Quellen an einer Stelle im Code. [GARMIN-HF] [GARMIN-HRV] [GARMIN-SCHLAF] [GARMIN-SCHRITTE] [GARMIN-SCORES]
- Der Ruhepuls von Garmin ist eine eigene Kurve neben dem Morgenwert. Regeln mit Schwellen aus Leitlinien nutzen nur den Morgenwert.
- HRV, Stress, Body Battery, SpO₂ und Intensitätsminuten liefert Garmin nicht über Health Connect; sie kommen über den Garmin-Export (unten).
- **Höchster Puls des Tages:** errechnet aus der Herzfrequenz von Health Connect, mit der Stufe des Messwerts (A vom Brustgurt, sonst B); keine zweite Quelle.
- Datenwege, Validierung je Wert und Pacing-Schwellen mit Quellen: [garmin-health-connect.md](docs/research/garmin-health-connect.md).

### Garmin-Export (HRV, Stress, Body Battery, SpO₂)

- **Import** im Menü Garmin über „Export einlesen“: die Dateiauswahl (Storage Access Framework, keine Berechtigung) nimmt das **Gesamt-ZIP** aus dem Datenexport von Garmin Connect und den **Tagesexport** eines Tages an. Für die Dateiauswahl bleibt Tracking offen wie bei Kamera und Speicherdialog ([ADR 0003](docs/adr/0003-tracking-photos-in-its-database-trips-out-stay-open.md)). Darunter kurz, wie man beide Exporte anfordert.
- Tracking **liest das ZIP nur**, kopiert nichts davon und zeigt danach: „Das ZIP liegt unverschlüsselt in Downloads – jetzt löschen.“
- **Tageswerte** aus den JSON-Dateien (`org.json`, keine neue Bibliothek), **feine Werte** aus den FIT-Dateien (in verschachtelten ZIPs des Gesamt-Exports und im Tagesexport) mit einem eigenen Decoder nur für die nötigen Nachrichten. Erkannt wird nach Inhalt und FIT-Dateityp, nicht nach Pfad oder Dateiname. Was nicht erkannt wird, wird nicht übernommen; am Ende steht „x Tage übernommen, y Dateien nicht erkannt“.
- Ein erneuter Import ergänzt nach Art und Zeitpunkt, ohne zu verdoppeln. Die Werte kommen ins Tracking-Backup und erscheinen in „Woher kommen meine Werte?“ mit Quelle „Garmin-Export“.

| Wert | Herkunft | Stufe |
|---|---|---|
| Nacht-HRV (RMSSD in ms), Mittel der Nacht | JSON | B |
| HRV alle 5 Minuten in der Nacht | FIT | C |
| HRV-Status und Baseline, wenn im Export | FIT | C |
| Stress: Tagesmittel / alle 3 Minuten | JSON / FIT | C |
| Body Battery höchster und niedrigster Wert | JSON | C |
| SpO₂ Tagesmittel; Mittel und niedrigster Wert der Nacht | JSON | C |
| Intensitätsminuten | JSON | C |

- Ruhepuls, Schlaf und Schritte aus dem Export werden **nicht** übernommen; sie kommen über Health Connect.
- **Tag:** Nachtwerte (HRV, SpO₂ der Nacht, Body Battery) gehören zum Tag des Aufwachens, wie der Morgeneintrag; die übrigen zu ihrem Kalendertag.
- Wochenauswertung, Verlauf und PDF nehmen immer **Garmins Tageswert**; die feinen Werte zeigt nur die Tagesansicht (unten). Tracking rechnet keine eigenen Tageswerte daraus.
- Die HRV wird als RMSSD in ms gezeigt, ohne andere Skala. Gespeichert wird ungerundet; gerundet nur in der Anzeige.
- Die neuen Werte lösen **keinen Hinweis** aus und stützen keinen.
- Struktur des Exports und Quellen: [garmin-export.md](docs/research/garmin-export.md).

### Stehtest

- **Varianten:** „Stehen“ mit Messungen nach 1, 3, 5, 8 und 10 Minuten oder „Anlehnen“ (NASA-Lean-Test: Schulterblätter an der Wand, Fersen etwa 15–20 cm davor) mit einer Messung je Minute. [CMAJ-POTS-2022] [LEE-2020] [DGN-SYNK-2020]
- **Vorher** eine Prüfliste zum Abhaken: zweite Person dabei, neben Bett oder Sofa, heute keine akuten Beschwerden, nicht direkt nach heißem Duschen, Alkohol oder großer Mahlzeit, Medikamente wie gewohnt genommen.
- 5–10 Minuten liegen mit Timer, dann Puls und Blutdruck im Liegen; dann aufstehen. Zu jedem Zeitpunkt Ton und Vibration in der App, Eingabe von Puls, Blutdruck (optional), Schwindel, Herzrasen, Atemnot 0–3 und Verfärbung der Beine ja/nein.
- Ein großer Knopf **„Abbrechen – hinlegen“** jederzeit; gespeichert wird bis dahin, mit Minute und Grund.
- Gespeichert werden außerdem Uhrzeit, Stunden seit den heute eingetragenen Einnahmen und Koffein, Mahlzeit und Trinkmenge davor.
- Liegt eine Herzfrequenz von Garmin für den Zeitraum vor, zeigt der Test sie als **Zusatzkurve** (Stufe A); die eigenen Messpunkte bleiben die Hauptwerte. Fehlt ein Messpunkt, füllt ihn die Kurve, gekennzeichnet.
- **Auswertung** je Test: größter Pulsanstieg gegenüber dem Liegen, Messungen mit Anstieg ≥ 30/min, Mittel der letzten drei Minuten (Anlehnen), größter Abfall systolisch/diastolisch innerhalb von 3 Minuten und danach, systolisch < 90 mmHg.
- Auf dem Ergebnis steht, dass ein Heimtest keine ärztliche Untersuchung ersetzt und Medikamente das Ergebnis verändern.

### Ereignisse

Für Situationen, die Beschwerden auslösen (Duschen, Baden, Sauna, Hitze, langes Stehen, Sonstiges):

- Wassertemperatur lauwarm/warm/heiß, Dauer, stehend/sitzend.
- Puls vorher, direkt danach und nach 5 und 10 Minuten mit Timer; Sauerstoffsättigung optional; Atemnot und Schwindel 0–3; hinsetzen nötig (nach wie vielen Minuten).
- **Haut:** wo (Beine, Arme, Rumpf, Finger oder Zehen), Muster (gleichmäßig-geschlossen oder unterbrochen-netzartig), schmerzt ja/nein, verschwindet im Liegen ja/nein, Minuten bis zur Rückbildung; Minuten bis wieder belastbar.
- Herzfrequenz von Garmin von 15 Minuten davor bis 30 Minuten danach als Zusatzkurve, mit ihrer Stufe.
- **Fotos:** aufgenommen mit der Kamera-App (ohne Kameraberechtigung), sofort verschlüsselt (Schlüssel aus dem von Tracking) als eigene Datei von Tracking abgelegt, nie in der Galerie; im Backup, jedes Foto als eigener Teil derselben Backup-Datei, ohne Grenze für ihre Zahl außer dem Speicher des Handys. Höchstens 1600 px an der langen Kante und 6 je Ereignis (eigene Festlegung) ([ADR 0004](docs/adr/0004-tracking-photos-in-files-of-their-own.md)).

### Anstrengungen, PEM & Crash

- **Anstrengung:** Datum, Uhrzeit, Art (körperlich, kognitiv, emotional, sozial, Stehen/Wärme), Dauer, Stärke 0–3. Sie entsteht auf fünf Wegen:
  - von Hand mit „+ Anstrengung“;
  - **direkt aus dem Abendeintrag:** Belastung körperlich, kognitiv, emotional oder sozial ≥ 2 gilt als Anstrengung des Tages, mit dieser Art und Stärke;
  - als **Vorschlag aus den Schritten**, wenn ein Tag mehr als 150 % des Mittels der letzten 14 Tage hat;
  - als **Vorschlag aus der Herzfrequenz**, wenn die Minuten über der Pacing-Schwelle mehr als 150 % des Mittels der letzten 14 Tage betragen;
  - als **Vorschlag aus Heute** (#185), wenn an einem Tag Routinen oder To-dos mit der Energie „schwer“ (§1) erledigt wurden: höchstens einer je Tag, „Erledigt, schwer: Wäsche, Einkaufen“ (bis drei Namen, sonst „und 2 weitere“). Ein in „Gestern nachtragen“ abgehakter Eintrag zählt für seinen Tag, ein nach Mitternacht vor 4:00 abgehaktes To-do für den Vortag, wie der Tag in Tracking. Beim Bestätigen wird die Art gewählt, die Stärke ist mit 2 vorbelegt und änderbar, die Dauer bleibt leer; die Herkunft heißt „aus Heute“. Gelesen wird nur bei entsperrtem Tracking; die Namen der Einträge kommen nicht in die Tracking-Datenbank, nur die bestätigte Anstrengung und die Entscheidung. Heute zeigt nichts aus Tracking.
  Vorschläge erscheinen im Abendeintrag und auf der Startseite; bestätigt werden sie eine Anstrengung, verworfene kommen für ihren Tag nicht wieder. Die 150 % und die 14 Tage sind eigene Arbeitswerte.
- **Pacing-Schwelle** im Menü: ein eigener Wert in Schlägen/min, z. B. die anaerobe Schwelle aus einer Spiroergometrie (am besten vom zweiten Testtag). Ohne eigenen Wert gilt das Mittel der Morgen-Ruhepulse der letzten 7 Tage + 15, gekennzeichnet als „Faustregel, schwach belegt“. [WORKWELL-15] [KELLER-2024] Jeder Tag rechnet mit der Schwelle, die an ihm galt: der eigene Wert ab dem Tag, an dem er gesetzt wurde, sonst die Faustregel aus den 7 Tagen bis zu ihm; eine Änderung rechnet frühere Wochen nicht neu. Die Minuten über der Schwelle erzeugen nur Vorschläge, nie einen Hinweis. Ohne eigenen Wert und mit einem Medikament „senkt den Puls“ steht dabei: „Medikamente, die den Puls senken, verschieben die Schwelle; eine individuelle Schwelle (Spiroergometrie) ärztlich erfragen.“ [DIAZ-BUSCHMANN-2014]
- **Folgetage:** Nach einer Anstrengung der Stärke 2–3 fragen die Abendeinträge der folgenden drei Tage „Schlechter als vor der Anstrengung?“.
- **Episode** („+ Episode“ oder „Crash oder PEM?“ im Abendeintrag): Art PEM (spürbare Verschlechterung) oder Crash (schwer, Tag weitgehend abgebrochen); Beginn mit Datum und ungefährer Uhrzeit; Ende (solange offen „läuft noch“); Schwere 1–3; **vermutete Auslöser:** Anstrengungen der letzten 3 Tage vor dem Beginn auswählen oder direkt neu anlegen; je Auslöser die Sicherheit sicher, wahrscheinlich oder unklar. Die App zeigt den Abstand „Beginn x Stunden nach der Anstrengung“.

### Monatsfragebogen (FUNCAP55)

- **FUNCAP55** in der offiziellen deutschen Fassung: 55 Fragen in 8 Bereichen (Körperpflege, Gehen, Aufrecht sein, Haushalt, Kommunikation, Aktivitäten außer Haus, Licht und Geräusche, Konzentration), je 0–6, höher ist besser; Zeitraum „ein durchschnittlicher Tag im letzten Monat“. [FUNCAP]
- Lizenz CC BY 4.0: die Fragen stehen im Code; im Bogen und unter den Quellen stehen Namensnennung, Lizenz und „für die App-Darstellung umformatiert“. PROMIS ist ausgeschlossen (deutsche Fassung und App-Einbindung lizenzpflichtig), ebenso andere Bögen ohne freie Lizenz ([fragebogen-lizenzen.md](docs/research/fragebogen-lizenzen.md)).
- **Fällig** nach 28 Tagen seit dem letzten (Startseite); ausfüllen jederzeit. Ein angefangener Bogen bleibt als Entwurf; ist er älter als 7 Tage, wird er beim nächsten Öffnen mit Rückfrage verworfen. Der Bogen zählt für den Tag, an dem er abgeschlossen wird; zurückdatieren geht nicht.
- **Auswertung:** Bereichswert = Mittel der beantworteten Fragen des Bereichs; ein Bereich ohne Antwort bleibt leer; ein Gesamtwert (Mittel der 8 Bereiche) nur, wenn alle 8 Bereiche einen Wert haben (eigene Festlegung, FUNCAP regelt fehlende Antworten nicht). Keine Schweregrade (FUNCAP setzt keine Grenzwerte), kein Hinweis.
- Erinnert wird wie sonst über eine normale Routine.

### Wochenauswertung & Verlauf

- Je Woche (Mo–So): Ruhepuls am Morgen Mittel, Minimum, Maximum und Tage über 100/min; Stehtests mit größtem Anstieg, Anzahl mit Anstieg ≥ 30/min in mindestens zwei Messungen, Anzahl mit Abfall ≥ 20/10 mmHg innerhalb von 3 Minuten und später; Ereignisse mit Atemnot ≥ 2 und mit Hautveränderung, mittlere Rückbildungszeit; Anstrengungen und Episoden mit mittlerem Abstand zum Beginn; Mittel je Symptom; Tage mit weniger als 1,5 l Trinkmenge (eigener Arbeitswert, keine Leitlinie); Nächte mit Schlafqualität ≥ 2; Abweichungen bei Medikamenten; Schritte und Minuten über der Pacing-Schwelle; Mittel der Nacht-HRV (Stufe B) und höchster Puls der Woche; Anteil nachgetragener Einträge. Werte der Stufe C stehen nicht in der Wochenauswertung.
- **Verlauf:** je Symptom, für den Ruhepuls am Morgen und die Garmin-Werte ein Liniendiagramm über 4 oder 12 Wochen, wie die Diagramme der Dokumentation (§14); Medikamentenänderungen als senkrechte Markierung, Episoden als Band; Werte der Stufe C sind als „Garmin-Schätzung“ beschriftet. Jeder Wert aus dem Garmin-Export hat eine eigene Tageslinie; der Monatsfragebogen erscheint als Monatspunkte (Gesamtwert und je Bereich).
- **Tagesansicht:** Tippen auf einen Tag im Verlauf zeigt die feinen Werte dieses Tages aus dem Export: HRV alle 5 Minuten in der Nacht und Stress alle 3 Minuten, mit ihrer Stufe.

### Hinweise

Regeln, die aus den Einträgen Muster erkennen und den nächsten Schritt für das Arztgespräch vorschlagen. Jeder Hinweis nennt das Muster („passt zu“, „spricht für“), worauf er sich stützt (Anzahl Einträge, Zeitraum, Stufe der Garmin-Werte), was ärztlich als Nächstes sinnvoll ist (Fachrichtung und Frage) und seine Quelle. Fehlen Daten, sagt er, wie viele noch („noch 2 Stehtests“). Werte der Stufe A zählen wie eigene Messungen, Stufe B nur als Stütze eines Hinweises, der schon ausgelöst ist, Stufe C nie. Die Regeln sind reine Logik ohne Android, mit Schwellen und Quellen an einer Stelle.

- **Mindestdaten** (eigene Festlegung): 14 Tage Einträge, 3 Stehtests an verschiedenen Tagen, 5 Ereignisse, 3 Anstrengungen der Stärke 2–3 mit den Tagen danach.
- **Immer:** Erinnerung an die Basisuntersuchungen (EKG mit QTc, Elektrolyte), abhakbar, wenn erledigt. [HRS-2015] [NIH-POTS-2021]
- **Atemnot** bei Belastung oder Wärme an mindestens 3 Tagen und ein Medikament mit Thromboserisiko → zeitnah ärztlich die Wahrscheinlichkeit einer Lungenembolie klären lassen. [ESC-LE-2019]
- **Ruhepuls am Morgen** an der Mehrzahl der Tage über 100/min → Langzeit-EKG, Abklärung einer inadäquaten Sinustachykardie. [HRS-2015]
- **Medikamente:** Verschlechterung innerhalb von 6 Wochen (eigener Arbeitswert) nach Beginn oder Erhöhung eines Medikaments → mit den Verordnenden besprechen, nichts selbst ändern.
- **Stehtest, Pulsanstieg:** in mindestens 2 von mindestens 3 Tests ≥ 30/min in mindestens zwei Messungen innerhalb von 10 Minuten (beim Anlehnen: Mittel der letzten drei Minuten > 30/min über dem Liegen oder > 120/min), ohne Abfall ≥ 20/10 mmHg, Liegendpuls ≥ 60/min, mit Beschwerden im Stehen → passt zu einem POTS-Muster; Kardiologie oder autonome Ambulanz, ärztlicher Stehtest über 10 Minuten, bei negativem Ergebnis Kipptisch; Medikamente können die Ursache sein. [NIH-POTS-2021] [CMAJ-POTS-2022] [DGN-SYNK-2020] [LEE-2020]
- **Stehtest, Blutdruckabfall** ≥ 20 mmHg systolisch, ≥ 10 mmHg diastolisch oder systolisch < 90 mmHg innerhalb von 3 Minuten → passt zu orthostatischer Hypotonie, Medikamente prüfen lassen; erst danach → verzögerte Form, Kipptisch erfragen. [ESC-SYNK-2018] [DGN-SYNK-2020]
- **Stehtest, Beschwerden ohne Messauffälligkeit** → morgens wiederholen, ärztlichen Test erfragen. [CMAJ-POTS-2022]
- **PEM:** Verschlechterung an Tag +1 oder +2 nach mindestens 2 von 3 Anstrengungen der Stärke 2–3, oder mindestens 2 Episoden mit einem Auslöser „sicher“ oder „wahrscheinlich“ und Beginn 12–72 Stunden danach → passt zu Verschlechterung nach Belastung (PEM); ME/CFS-Abklärung ansprechen, Belastung nicht austesten. [IOM-2015] [NICE-NG206]
- **Haut:** bleibt über 30 Minuten (eigener Arbeitswert), ist unterbrochen-netzartig oder schmerzt → Dermatologie oder Rheumatologie, Antiphospholipid-Antikörper erfragen; Finger oder Zehen betroffen → Raynaud ansprechen; verschwindet im Liegen rasch und betrifft die Beine → passt zu Blutansammlung in den Beinen, stützt den Stehtest. [SAJJAN-2015]
- **Schlaf:** Schlafqualität ≥ 2 an der Mehrzahl der Nächte → Schlaf ansprechen, auch Schnarchen und Atempausen. [DEGAM-MUEDIGKEIT]
- **Stimmung:** gedrückt oder Angst ≥ 2 an der Mehrzahl der Tage → ansprechen, parallel zur körperlichen Abklärung, nicht danach. [DEGAM-MUEDIGKEIT]
- **Trinkmenge** an der Mehrzahl der Tage unter 1,5 l → ansprechen (eigener Arbeitswert).

### Arzt-Zusammenfassung

- Eine Seite, vorausgefüllt für einen Zeitraum in **Wochen**, frei wählbar von 1 bis zur Zahl der Wochen, die schon getrackt sind (Standard: 4 oder weniger): stärkste Symptome mit Mittelwert, Kennzahlen der Wochenauswertung, Stehtests als Tabelle, Ereignisse, Anstrengungen und Episoden, Medikamente mit Zeitleiste, Garmin-Werte mit ihrer Stufe (aus dem Export je Woche das Mittel, bei Intensitätsminuten die Summe); der letzte Monatsfragebogen mit Vorwert je Bereich und daneben die Mittel der Abendwerte für Erschöpfung, Muskel- und Gelenkschmerzen über die 28 Tage bis zu ihm; die aktuellen Hinweise mit ihren Fragen; eigene Fragen frei (Markdown).
- Vorschau, dann **„Als PDF speichern“** in einen gewählten Ordner (Storage Access Framework), mit Android-eigenen Mitteln ohne neue Bibliothek, A4, schwarz auf weiß. Fotos optional (Standard: ohne). Die eigenen Fragen bleiben für den nächsten Termin gespeichert.
- Vor dem Speichern der Hinweis: Die PDF ist **nicht verschlüsselt**; nach dem Termin löschen.

### Quellen der Schwellen

Die Kürzel verweisen auf Primärquellen; im Code stehen sie mit Fundstelle neben der Schwelle.

| Kürzel | Quelle |
|---|---|
| CMAJ-POTS-2022 | Raj SR, Fedorowski A, Sheldon RS: Diagnosis and management of postural orthostatic tachycardia syndrome. CMAJ 2022; 194: E378–E385. doi:10.1503/cmaj.211373 |
| DEGAM-MUEDIGKEIT | DEGAM: S3-Leitlinie Müdigkeit, AWMF-Register 053-002, Stand 12/2022 |
| DGN-SYNK-2020 | Diehl RR et al.: Synkopen, S1-Leitlinie der DGN, 2020, AWMF-Register 030/072 |
| ESC-LE-2019 | Konstantinides SV et al.: 2019 ESC Guidelines for the diagnosis and management of acute pulmonary embolism. Eur Heart J 2020; 41: 543–603. doi:10.1093/eurheartj/ehz405 |
| ESC-SYNK-2018 | Brignole M et al.: 2018 ESC Guidelines for the diagnosis and management of syncope. Eur Heart J 2018; 39: 1883–1948. doi:10.1093/eurheartj/ehy037 |
| HRS-2015 | Sheldon RS et al.: 2015 Heart Rhythm Society Expert Consensus Statement on the Diagnosis and Treatment of Postural Tachycardia Syndrome, Inappropriate Sinus Tachycardia, and Vasovagal Syncope. Heart Rhythm 2015; 12: e41–e63. doi:10.1016/j.hrthm.2015.03.029 |
| IOM-2015 | Institute of Medicine: Beyond Myalgic Encephalomyelitis/Chronic Fatigue Syndrome: Redefining an Illness. National Academies Press 2015. doi:10.17226/19012 |
| LEE-2020 | Lee J et al.: Hemodynamics during the 10-minute NASA Lean Test: evidence of circulatory decompensation in a subset of ME/CFS patients. J Transl Med 2020; 18: 314. doi:10.1186/s12967-020-02481-y |
| NICE-NG206 | NICE: Myalgic encephalomyelitis (or encephalopathy)/chronic fatigue syndrome: diagnosis and management, NG206, 2021 |
| NIH-POTS-2021 | Vernino S et al.: Postural orthostatic tachycardia syndrome (POTS): State of the science and clinical care from a 2019 National Institutes of Health Expert Consensus Meeting – Part 1. Auton Neurosci 2021; 235: 102828. doi:10.1016/j.autneu.2021.102828 |
| SAJJAN-2015 | Sajjan VV et al.: Livedo reticularis: A review of the literature. Indian Dermatol Online J 2015; 6: 315–321. doi:10.4103/2229-5178.164493 |
| DIAZ-BUSCHMANN-2014 | Díaz-Buschmann I et al.: Programming exercise intensity in patients on beta-blocker treatment. Eur J Prev Cardiol 2014. doi:10.1177/2047487313500214 |
| GARMIN-HF | Gillinov et al.: Variable accuracy of wearable heart rate monitors during aerobic exercise. Med Sci Sports Exerc 2017 (PubMed 28709155); Merrigan et al. 2023, doi:10.1080/1091367X.2022.2161820 (Brustgurt gegen EKG); Casanova-Lizón et al. 2026, doi:10.3390/s26206549 (Ruhe) |
| GARMIN-HRV | Dial et al. 2025, doi:10.14814/phy2.70527 (Nacht-RMSSD gegen EKG); Miller et al. 2022, doi:10.3390/s22166317 |
| GARMIN-SCHLAF | Schyvens et al. 2025, doi:10.1093/sleepadvances/zpaf021 (gegen Polysomnographie) |
| GARMIN-SCHRITTE | Evenson KR, Spade CL: Review of validity and reliability of Garmin activity trackers. J Meas Phys Behav 2020. doi:10.1123/jmpb.2019-0035 |
| GARMIN-SCORES | Siepe et al. 2025, doi:10.1037/abn0001013 (Stress, Body Battery); Rosenbach et al. 2025, doi:10.1002/smi.70125 (Stress); Schiefer et al. 2021, doi:10.3390/s21196363 (SpO₂); Garmin: Accuracy disclaimer, garmin.com/legal/atdisclaimer |
| KELLER-2024 | Keller et al.: Zwei-Tages-Spiroergometrie bei ME/CFS. J Transl Med 2024. doi:10.1186/s12967-024-05410-5 |
| FUNCAP | Entwicklung und Prüfung von FUNCAP, J Clin Med 2024; 13: 3486. doi:10.3390/jcm13123486; deutsche Fassung und Lizenz (CC BY 4.0): funcap.no |
| WORKWELL-15 | Faustregel der Workwell Foundation (Ruhepuls + 15); nur eine Studie belegt, laut Erhebung in Work 2023, doi:10.3233/WOR-220512 – Primärdokument offen |

### Entscheidungen

Abgestimmt im Interview vom 15.11.2026.

- Tracking ist die erste Stufe des Tages-Check-ins; Garmin-Export mit HRV und Monatsfragebogen kommen als zweite Stufe in denselben Bereich (Etappe 16).
- Eigene Sperre wie die Dokumentation; der Name „Tracking“ verrät auf dem Bildschirm nichts.
- Export nur der Arzt-Zusammenfassung als PDF, Zeitraum in Wochen bis zur getrackten Dauer.
- Nachtragen bis 7 Tage; bis 04:00 der Vortag als Vorschlag.
- Medikamente getrennt von den Routinen; erinnert wird über eine normale Routine.
- Standardwerte und Arbeitswerte fest, als eigene Festlegung gekennzeichnet; Schmerzen getrennt in Muskel- und Gelenkschmerzen.
- PEM und Crash als Episode mit vermuteten Auslösern; Abendbelastung ≥ 2 zählt direkt als Anstrengung, Schritte und Herzfrequenz schlagen vor, ebenso in Heute schwer Erledigtes (#185, 01.12.2026); Folgetage nur nach Stärke 2–3.
- Garmin über Health Connect jetzt, FIT-Import mit HRV, Stress, Body Battery und SpO₂ in der HRV-Etappe; Gewichtung über drei Stufen statt Zahlen; Brustgurt nach Gerätetyp; Garmin-Ruhepuls neben, nicht statt des Morgenwerts.
- Pacing-Schwelle: eigener Wert, sonst Ruhepuls + 15 als schwach belegte Faustregel; daraus nur Vorschläge.
- Fotos kommen zuletzt.
- Keine Box „Akute Beschwerden?“ mit Warnzeichen und „112 anrufen“ auf der Startseite (entfernt am 16.11.2026, auf eigenen Wunsch).

Abgestimmt im Interview vom 16.11.2026 (Etappe 16):

- HRV nur aus dem Garmin-Export, keine eigene Messung mit Kamera oder Brustgurt; RMSSD in ms, keine Visible-Skala.
- Gesamt-ZIP und Tagesexport über die Dateiauswahl; Tageswerte aus JSON, feine Werte aus FIT mit eigenem Decoder; Erkennen nach Inhalt; das ZIP wird nur gelesen, danach der Hinweis zum Löschen.
- Übernommen wird, was Health Connect fehlt, dazu Intensitätsminuten; der höchste Puls kommt aus Health Connect.
- Garmins Tageswert gilt; feine Werte nur in der Tagesansicht; keine neue Hinweisregel.
- Kein Stability-Wert, auch keine Faktorkarten; er bleibt als spätere, eigene Berechnung möglich.
- Monatsfragebogen FUNCAP55 (CC BY) statt PROMIS (lizenzpflichtig); kein DSQ-PEM, weil PEM täglich erfasst wird; Fatigue und Schmerz über die Monatsmittel der täglichen Werte.

## 18. Mein Warum

Ein Board mit den Gründen, weiterzuleben, zum Anschauen in schweren Momenten, auch bei Suizidgedanken. Erreichbar über Sonstiges (🌱, §1), hinter der App-Sperre wie alles andere, ohne eigene Sperre. Nichts hält fest, dass es geöffnet wurde: keine Zähler, keine Erinnerungen, nichts in Heute oder im Tracking, nicht in der Suche (§8). Die Gründe und Mein Plan stehen im Backup (§10).

### Gründe

Ein **Grund** ist ein Eintrag auf dem Board:

| Feld | Details |
|---|---|
| Foto | Optional: aus der Galerie oder mit „Foto aufnehmen“ über die Kamera-App des Handys, ohne Kamera-Berechtigung wie bei den Sessions (§15); auf höchstens 2000 px an der langen Kante verkleinert, verschlüsselt gespeichert. Höchstens 100 Gründe mit Foto |
| Text | Optional, schlicht, bis 500 Zeichen; bei einem Foto als Streifen darunter |
| Schrift | Eine von acht Schriften: Standard, die des Designs der App, und sieben in der App mitgebrachte (frei lizenziert, SIL Open Font License; ihre Lizenzen im Editor unter „Lizenzen der Schriften“): Libre Baskerville als Serifenschrift, Varela Round als runde, Patrick Hand und Great Vibes als Handschriften (locker und schönschriftlich), Anton als kräftige Plakatschrift, Cormorant Garamond als schmale elegante, Courier Prime als Schreibmaschinenschrift; in klein, mittel oder groß. Zeichen, die sie nicht hat (etwa arabische), zeigt eine passende Schrift des Handys |
| Farben | Hintergrund und Schrift aus derselben Palette von 35 Farben: sieben Farbtöne (Rot, Orange, Gelb, Grün, Türkis, Blau, Lila) in je vier Stufen von zart bis kräftig und sieben Neutrale (Weiß, Creme, Sand, drei Grautöne, Schwarz); dazu „Standard“, das dem Design der App folgt. Gewählte Farben bleiben in hellem und dunklem Design gleich |

- Ein Grund braucht einen Text oder ein Foto; ganz leer wird er nicht gespeichert.
- Der Text steht immer mittig, von rechts nach links, wenn er so beginnt. Haben Schrift und Hintergrund zu wenig Kontrast (weniger als 3:1, wie WCAG es für großen Text verlangt, in dem Design, das die App gerade zeigt), sagt der Editor „Schwer zu lesen“, erlaubt es aber. Der Editor zeigt den Grund beim Wählen so, wie er auf dem Board steht.

### Board

- **Ansicht**: Beim Öffnen immer die ruhige Ansicht, ohne Knöpfe außer dem Stift für „Bearbeiten“ und dem Menü (⋮) mit „Mein Plan“ und, solange das Board einen Grund hat, „Diashow“ und „Als Bild exportieren“; beim Bearbeiten kein Menü. Zwei Spalten, jede Kachel so hoch wie ihr Inhalt; die Reihenfolge ist die selbst gelegte, ein neuer Grund kommt oben dazu. Antippen öffnet einen Grund groß, ein Foto bildschirmfüllend mit Zoom, einen Text in großer Schrift; Wischen führt zum nächsten.
- **Leer**: „Hier sammelst du, was dich hält: Menschen, Momente, Pläne, Sätze.“ und „Ersten Grund hinzufügen“.
- **Bearbeiten**: hinzufügen, ändern, verschieben durch langes Drücken und Ziehen und über „Nach vorn“ und „Nach hinten“ im Menü eines Grundes (auch für TalkBack), löschen mit Rückfrage („Diesen Grund löschen?“), samt Foto.

### Diashow

- Im Menü (⋮) der Ansicht, solange das Board einen Grund hat; beim Bearbeiten nicht. Für einen schweren Moment, in dem nichts zu entscheiden sein soll.
- Ein Grund nach dem anderen, groß wie beim Öffnen eines Grundes, in der eigenen Reihenfolge, endlos: nach dem letzten wieder der erste. Alle 8 Sekunden geht er weich in den nächsten über; ist auf dem Handy „Animationen entfernen“ eingeschaltet, ohne Übergang.
- Antippen hält an und lässt weiterlaufen; Wischen blättert; Zurück beendet die Diashow. Knöpfe („Diashow beenden“, „Anhalten“ oder „Weiterlaufen“) zeigen sich nur kurz nach dem Antippen; TalkBack bietet das Antippen selbst an. Fotos lassen sich hier nicht zoomen. Ein einzelner Grund bleibt stehen. Der Bildschirm bleibt an, solange sie läuft. Nichts hält fest, dass sie lief.

### Mein Plan

Ein **Plan für schwere Momente** neben dem Board: in eigenen Worten, was in einer Krise der Reihe nach hilft, nach dem Vorbild der Safety Planning Intervention (Stanley B, Brown GK, Cognitive and Behavioral Practice 2012; 19(2): 256–264).

- Im Menü (⋮) der Ansicht „Mein Plan“, auch bei leerem Board. Solange er keinen Eintrag hat, steht dort „Hier schreibst du in eigenen Worten auf, was dir in einem schweren Moment hilft, eins nach dem anderen.“ und „Plan schreiben“.
- Sechs Abschnitte, der Reihe nach: **Woran ich merke, dass es schwer wird** · **Was ich selbst tun kann** · **Menschen und Orte, die mich ablenken** · **Menschen, die ich um Hilfe bitten kann** · **Fachliche Hilfe** · **Was mich sicherer macht**. Jeder ist optional; im Menü seiner Überschrift „Umbenennen“ (bis 100 Zeichen, leer wieder die vorgegebene) und „Ausblenden“ oder „Einblenden“.
- Je Abschnitt eine Liste kurzer Einträge in eigenen Worten, einzeilig, bis 300 Zeichen; ein leerer wird nicht gespeichert. Ein neuer kommt über „+“ neben der Überschrift ans Ende seines Abschnitts; geschrieben werden Einträge und Überschriften auf einer eigenen Seite. Antippen oder „Ändern“ ändert einen Eintrag, verschoben wird er in seinem Abschnitt durch langes Drücken und Ziehen und über „Nach vorn“ und „Nach hinten“ im Menü (auch für TalkBack), „Löschen“ fragt zuvor („Diesen Eintrag löschen?“).
- **Ansicht**: ruhig und groß lesbar, ein Abschnitt unter dem anderen; leere und ausgeblendete fehlen. Bearbeitet wird über den Stift wie beim Board; Zurück beendet zuerst das Bearbeiten.
- Nichts ist vorbelegt: keine Nummern, keine Links, keine Ratschläge der App. Wie das Board hinter der App-Sperre ohne eigene Sperre, nicht in der Suche, nichts hält fest, dass er geöffnet wurde; im Backup (§10). Kein Export, kein Teilen.

### Als Bild exportieren

- Im Menü (⋮) der Ansicht, solange das Board einen Grund hat; beim Bearbeiten nicht.
- Das ganze Board als PNG, 1080 px breit, im Design, das die App gerade zeigt. Wird es höher als etwa 16 000 px, teilt es sich auf mehrere Bilder: jedes mit den nächsten Gründen in ihrer Reihenfolge, für sich neu angeordnet, nie durch einen Grund hindurch.
- Gespeichert über die Dateiauswahl von Android, zuvor mit dem Hinweis „Das Bild ist nicht verschlüsselt.“; ein Bild als „Mein Warum 2026-11-24.png“, mehrere in einen einmal gewählten Ordner als „Mein Warum 2026-11-24 (1 von 3).png“ usw. Kein Teilen an andere Apps. Das Bild entsteht im Arbeitsspeicher und geht von dort in die gewählte Datei; nichts davon bleibt unverschlüsselt im Speicher der App.

### Entscheidungen

Mit der Nutzerin am 24.11.2026 abgestimmt:

- Kein fester Bereich mit Hilfe-Nummern im Board; erreichbar nur über Sonstiges, nicht über einen Kurzbefehl oder Heute.
- Keine eigene Sperre; Ansehen und Bearbeiten getrennt.
- Schlichter Text statt Markdown, dafür Schriften, Größen und Farben.
- Bildschirmfotos bleiben gesperrt wie überall; der Export als Bild ist der Weg nach draußen.

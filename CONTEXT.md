# EmilysHub

Eine private App für den eigenen Alltag: Routinen, To-dos, Notizen, Ziele und die Bereiche unter Sonstiges.

## Language

### Mein Warum

**Mein Warum**:
Ein Bereich unter Sonstiges: ein Board mit den Gründen, weiterzuleben, zum Anschauen in schweren Momenten, auch bei Suizidgedanken.
_Avoid_: Mood Board (beschreibt nur die Form), Hope Box

**Grund**:
Ein Eintrag in Mein Warum: ein Text, ein Foto oder ein Foto mit Text.
_Avoid_: Kachel, Karte, Eintrag

**Mein Plan**:
Der Plan für schwere Momente in Mein Warum: in eigenen Worten, was in einer Krise der Reihe nach hilft, in sechs Abschnitten nach der Safety Planning Intervention (Stanley und Brown); jeder Inhalt kommt von der Nutzerin. Im Code `SafetyPlan`.
_Avoid_: Notfallplan, Krisenplan (klingt nach einem Dienst), Sicherheitsplan (nur als Herkunft)

**Diashow**:
Die Gründe von Mein Warum, einer nach dem anderen bildschirmfüllend, langsam und ohne Knöpfe, damit in einem schweren Moment nichts zu entscheiden ist.
_Avoid_: Slideshow (nur im Code), Präsentation

### Heute

**Schontag**:
Ein Tag, an dem es schlecht geht (Crash, PEM, krank), mit einem Tippen in Heute gesetzt, für heute oder gestern: Die Routinen ohne „Auch am Schontag“ ruhen, und keine Serie bricht. Erledigtes zählt weiter.
_Avoid_: Ruhetag, Pausentag, Krankentag, Rest day (nur im Code)

**Energie**:
Wie viel eine Routine oder ein To-do vom Tag verlangt: leicht, mittel oder schwer (zählt 1, 2, 3), ohne Angabe nichts. Eine erledigte Fälligkeit behält die Energie, mit der sie erledigt wurde. Heute zählt sie als „Energie heute“ zusammen, auf Wunsch neben dem **Energie-Budget** pro Tag, der **Wochenrückblick** das Erledigte als „Energie erledigt“; der Schontag-Dialog nennt die schwersten To-dos zuerst; nur eine Zahl, keine Wertung, keine Warnung. Im Code `Energy`.
_Avoid_: Aufwand, Anstrengung (heißt die nachträgliche in Tracking), Löffel, Spoons

**Wochenrückblick**:
Ein ruhiger Blick auf eine Woche (Montag bis Sonntag): was in ihr geschafft wurde und was in der nächsten kommt, nur Zahlen und Titel, ohne Bewertung und ohne Vergleich mit Vorwochen. In Heute als „Deine Woche“ von Sonntag 16:00 bis Montag.
_Avoid_: Wochenbericht, Wochenauswertung (heißt die in Tracking), Bilanz

**Ruhen**:
Was eine Routine am Schontag tut: Ihre offenen, verpassten oder ausgelassenen Fälligkeiten des Tages erinnern nicht und zählen weder dafür noch dagegen, wie pausierte Tage.
_Avoid_: Pausieren (ist der Status einer Routine), Überspringen

### Vokabeltrainer

**Tagespensum**:
Was eine Sprache heute zu üben hat: alle fälligen Richtungen ihrer Karten und dazu höchstens so viele neue wie eingestellt, bis zur Grenze des Tages. Geschafft, wenn nichts davon mehr offen ist; dann ist eine Routine „Erledigt durch Vokabeln“ dieser Sprache erledigt, je Routine einmal am Tag.
_Avoid_: Workload (nur im Code), Pensum allein, Tagesziel

**Runde**:
Eine Abfrage vom Öffnen bis zum Verlassen: die Karten des Tagespensums oder eines Themas, die Antworten darauf, die letzte Antwort, die sich noch zurücknehmen lässt.
_Avoid_: Session (heißt in Sprachen eine Unterrichtsstunde), Durchgang

**Vokabeldatei**:
Die Liste der Vokabeln einer Sprache, die außerhalb der App gepflegt wird (etwa von einem Tutor) und immer wieder in neuer Fassung kommt. Jede Vokabel darin hat einen Schlüssel, an dem sie ihre Karte wiederfindet.
_Avoid_: Wortschatz-Datei, Vokabelliste, Textdatei (die liest der Import, #105)

**Abgleich**:
Das Übernehmen einer Vokabeldatei: Vokabeln, die noch keine Karte haben, werden neue Karten, die anderen ändern ihre Karte; keine Karte wird gelöscht, und was geplant ist, bleibt.
_Avoid_: Import (legt nur an), Sync, Update

**Wurzel**:
Die Wortwurzel einer Karte (etwa ك-ت-ب), ein eigenes Feld, bei einer Wendung auch mehrere; verglichen ohne Trennzeichen und Vokalzeichen. Gezeigt nur, solange die Sprache „Wurzeln“ zeigt (bei Arabisch von selbst).
_Avoid_: Stamm, Wortstamm, Root (nur im Code)

**Wortfamilie**:
Die anderen Karten derselben Sprache mit einer gemeinsamen Wurzel, bis zu fünf, gezeigt unter der aufgedeckten Karte und im Editor.
_Avoid_: Verwandte Wörter, Wortfeld

**Hör-Abfrage**:
Die Art, eine Sprache abzufragen, bei der die Vorderseite vorgelesen statt gezeigt wird, mit „Nochmal hören“ und „Langsamer“; je Sprache wählbar, nur mit einer Stimme ohne Netz. Fällt die Stimme weg, fragt die Abfrage wieder lesend.
_Avoid_: Hörmodus, Listening (nur im Code), Diktat

**Lernstand**:
Wie weit eine Karte gelernt ist, so wie die Vokabeldatei ihn führt: `status` (neu, in_arbeit, bekannt) und `fehler_zaehler`, aus Planung und Protokoll der Karte errechnet und in eine neue Fassung der Vokabeldatei geschrieben. Der Abgleich übernimmt ihn nie.
_Avoid_: Fortschritt, Status allein, Progress (nur im Code)

### Lernen

**Lernen**:
Ein Bereich unter Sonstiges für alle Fächer außer Sprachen (etwa Physiologie, Anatomie, Krankheitslehre, Pharmakologie, Notfallmedizin); nutzt denselben Lernkern wie der Vokabeltrainer, ohne Lehrer und Sessions.
_Avoid_: Kurse, Studium, Trainer

**Fach**:
Ein Themengebiet in **Lernen**, Gegenstück zu einer Sprache in Sprachen.
_Avoid_: Deck, Stapel, Lernbereich, Kurs

**Teilfrage**:
Eine einzeln geplante Frage aus einer Karte (etwa eine Lücke, eine Tabellenzeile oder eine Screening-Stufe); bei Vokabelkarten bleibt die Richtung ihr Sonderfall.
_Avoid_: Abfrage (ist der Vorgang oder die Tageszahl), Item, Subkarte

**Lerndatei**:
Die JSON-Datei mit Fach- oder Grammatikkarten samt Quelle und Stand, die außerhalb der App gepflegt und über den **Abgleich** übernommen wird, Gegenstück zur **Vokabeldatei**.
_Avoid_: Deck-Datei, Paket, Importdatei

**Anspruch**:
Die kognitive Belastung einer Übungsform (leicht, mittel, schwer) zum Filtern vor einer **Runde**; getrennt von **Energie** und zählt nicht in „Energie heute“.
_Avoid_: Energie (gehört zu Routinen und To-dos), Schwierigkeit (ist der FSRS-Wert D)

**Schlagwort**:
Ein fachübergreifendes Merkmal innerhalb von **Lernen** (etwa ein Kernkonzept oder ein Leitsymptom), getrennt von den gemeinsamen Tags der Alltagsbereiche.
_Avoid_: Tag (heißt in den Alltagsbereichen so), Kategorie

### Daten

**Ablage**:
Die verschlüsselten Dateien der Daten neben der Datenbank: die Anhänge der Sessions, die Fotos der Gründe und die **Lernbilder** aus **Lernen**. Die Fotos im Tracking liegen nicht darin, sondern bei ihrer Insel (ADR 0004).
_Avoid_: Anhänge (heißen nur die der Sessions), Speicher, Vault (nur im Code)

**Lernbild**:
Ein verschlüsseltes Bild einer Karte in **Lernen** (etwa für Bildverdeckung in der Anatomie), abgelegt in der **Ablage** mit eigener Größen- und Stückzahlgrenze. **Sprachen** bleibt bilderfrei.
_Avoid_: Anhang (heißt nur bei Sessions so), Foto (heißt bei Gründen und Tracking so)

## Relationships

- **Mein Warum** hält beliebig viele **Gründe** und einen **Mein Plan**; die **Diashow** zeigt die Gründe
- Ein Eintrag in **Mein Plan** ist kein **Grund**
- An einem **Schontag** **ruhen** die Routinen ohne „Auch am Schontag“; das **Tagespensum** (in Sprachen wie in **Lernen**) nimmt an ihm keine neuen **Teilfragen**
- Die **Energie** des Tages zählt Offenes und Erledigtes, nicht Übersprungenes, nicht mit „Heute nicht“ Weggelassenes und nicht, was am **Schontag** **ruht**; jeder Eintrag nur für seinen eigenen Tag
- Eine Sprache und ein **Fach** haben an jedem Tag ihr eigenes **Tagespensum**; eine **Runde** fragt es ab, oder die Karten eines Themas bzw. **Schlagworts**, die zu keinem **Tagespensum** zählen
- Eine Karte erzeugt eine oder mehrere **Teilfragen**; jede **Teilfrage** hat ihre eigene Planung und ihr eigenes Protokoll
- Ein **Abgleich** bringt eine **Vokabeldatei** in die Karten einer Sprache oder eine **Lerndatei** in die Karten eines **Fachs** bzw. einer Sprache; jede Karte kennt ihren Schlüssel
- Karten mit einer gemeinsamen **Wurzel** bilden eine **Wortfamilie**
- Der **Lernstand** geht den umgekehrten Weg des **Abgleichs**: aus den Karten in eine neue Fassung der **Vokabeldatei**, zugeordnet über dieselben Schlüssel
- Die **Ablage** hält die Anhänge der Sessions, die Fotos der **Gründe** und die **Lernbilder** aus **Lernen**, je mit ihrer Höchstzahl

## Flagged ambiguities

- „Karte“ ist im Vokabeltrainer und in **Lernen** schon vergeben (Karteikarte); ein **Grund** heißt deshalb nie Karte.
- „Session“ ist in Sprachen eine Unterrichtsstunde; das Üben der Karten heißt deshalb **Runde**, nie Session.
- Das Foto eines **Grundes** und ein **Lernbild** sind keine Anhänge; alle drei liegen getrennt gezählt in der **Ablage**.
- **Anspruch** (leicht/mittel/schwer einer Übungsform) ist keine **Energie** (Routinen/To-dos) und keine FSRS-Schwierigkeit.
- **Schlagwörter** gehören nur zu **Lernen** und mischen sich nie mit den gemeinsamen Tags von Routinen, To-dos, Zielen und Notizen.
- „Lernstand“ meint nur `status` und `fehler_zaehler` in der **Vokabeldatei**, nicht die FSRS-Planung einer **Teilfrage**.

# 173 – Vokabeltrainer: Lernstand in die Vokabeldatei schreiben

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §15 (Vokabeltrainer, Abgleich)  
**GitHub-Issue:** #173  
**Blockiert durch:** –

## Was gebaut wird

Der Tutor führt in `vokabeln.json` je Vokabel `status` und `fehler_zaehler` von Hand. Die App weiß es genauer. Sie schreibt ihren Lernstand in eine Kopie der Vokabeldatei, die der Tutor danach liest. **Ein neuer Abgleich der Datei von außen überschreibt den Fortschritt in der App nie.**

## Akzeptanzkriterien

- [x] Menü des Reiters Karten: **„Lernstand in Vokabeldatei schreiben“**: Dateiwähler für die aktuelle Vokabeldatei, dann der Speicherdialog (Vorschlag „vokabeln.json“) für die neue Fassung
- [x] Die neue Fassung ist die gewählte Datei, in der nur `status` und `fehler_zaehler` der Vokabeln mit Karte neu gesetzt sind; alle anderen Felder, Vokabeln ohne Karte und die Reihenfolge bleiben; in `meta` werden `gesamt_bekannt` und `gesamt_neu` nachgezählt, wenn es sie gibt
- [x] `status`: „bekannt“, wenn die Karte sicher ist (in beiden Richtungen, wenn sie so abgefragt wird); „in_arbeit“, wenn sie schon abgefragt wurde; sonst „neu“
- [x] `fehler_zaehler`: die Antworten „Nochmal“ im Protokoll der Karte, ohne die allererste Antwort je Richtung (da war sie noch nicht gelernt, wie in der Auswertung)
- [x] Zugeordnet wird wie beim Abgleich über den Schlüssel (`id`, sonst `ar_unvokalisiert`)
- [x] Vor dem Speichern der Hinweis: Die Datei ist nicht verschlüsselt
- [x] **Fortschritt bleibt:** Der Abgleich (#165) übergeht `status` und `fehler_zaehler` weiter; Planung, Protokoll und „sicher“ ändert er nie
- [x] SPEC.md §15 nennt es

## Tests

- [x] Unit: Status je Fall (neu, in Arbeit, sicher, beide Richtungen), Fehlerzähler ohne erste Antwort, Vokabel ohne Karte unverändert, `meta` nachgezählt, Reihenfolge und unbekannte Felder bleiben
- [x] Unit: Lernstand schreiben, Datei mit anderem `status` und `fehler_zaehler` abgleichen → Planung, Protokoll und „sicher“ unverändert
- [x] UI: Datei wählen, neue Fassung speichern

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt, die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

- Abgestimmt am 30.11.2026: nur, wenn ein neuer Import der Datei von außen den Fortschritt nicht überschreibt.
- Abgestimmt am 30.11.2026: eine neue Fassung über den Speicherdialog statt die gewählte Datei zu überschreiben; die Datei des Tutors bleibt unberührt.
- Abgestimmt am 30.11.2026 nach der Durchsicht des Codes: zugeordnet wird genau wie beim Abgleich, also auch eine von Hand angelegte Karte über ihre Vorderseite ohne Vokalzeichen.

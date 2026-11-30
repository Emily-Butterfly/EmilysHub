# 177 – Mein Warum: Plan für schwere Momente

**Etappe:** 19 – Entlastung, Vokabeln & Rückblick (zuletzt)  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §18 (Mein Warum)  
**GitHub-Issue:** #177  
**Blockiert durch:** –

## Was gebaut wird

Neben dem Board ein **Plan für schwere Momente**: in eigenen Worten, was in einer Krise der Reihe nach hilft. Solche Sicherheitspläne sind gut untersucht (Safety Planning Intervention nach Stanley und Brown). Die App gibt nur die Abschnitte vor; jeder Inhalt kommt von der Nutzerin, auch keine vorbelegten Hilfe-Nummern (am 24.11.2026 bewusst weggelassen). **Zuletzt in der Etappe gebaut.**

## Akzeptanzkriterien

- [x] Im Menü (⋮) der Ansicht von Mein Warum „Mein Plan“; beim ersten Öffnen leer, mit einem Satz, wozu er da ist
- [x] Sechs Abschnitte, der Reihe nach, jeder optional und ausblendbar, die Überschriften änderbar: **Woran ich merke, dass es schwer wird** · **Was ich selbst tun kann** · **Menschen und Orte, die mich ablenken** · **Menschen, die ich um Hilfe bitten kann** · **Fachliche Hilfe** · **Was mich sicherer macht**
- [x] Je Abschnitt eine Liste kurzer Einträge in eigenen Worten (bis 300 Zeichen je Eintrag); hinzufügen, ändern, verschieben, löschen wie bei den Gründen
  _Umgesetzt: verschoben wird innerhalb des Abschnitts durch langes Drücken und Ziehen und über „Nach vorn“ und „Nach hinten“ im Menü eines Eintrags (auch für TalkBack). Einträge und Überschriften werden auf einer eigenen Seite geschrieben._
- [x] Ansicht ruhig und groß lesbar, ein Abschnitt unter dem anderen; leere und ausgeblendete fehlen; bearbeitet wird über den Stift wie beim Board
- [x] Nichts ist vorbelegt: keine Nummern, keine Links, keine Ratschläge der App
- [x] Wie das Board: hinter der App-Sperre ohne eigene Sperre, nicht in der Suche, nichts hält fest, dass er geöffnet wurde (§18); im Backup
- [x] Kein Export, kein Teilen
- [x] Schema-Version eins hoch, Migration mit Test, im Backup (`docs/agents/schema-change.md`)
- [x] SPEC.md §18 nennt den Plan; CONTEXT.md erklärt den Begriff

## Tests

- [x] Unit: Abschnitte ausblenden und umbenennen, Einträge verschieben, Länge, Backup hin und zurück
- [x] UI: leer öffnen, Einträge anlegen, ansehen ohne leere Abschnitte, bearbeiten

## Quelle

Stanley B, Brown GK: Safety Planning Intervention: A Brief Intervention to Mitigate Suicide Risk. Cognitive and Behavioral Practice 2012; 19(2): 256–264. doi:10.1016/j.cbpra.2011.01.001

## Entscheidungen

Vorgeschlagen am 30.11.2026 in der Durchsicht der App; die Nutzerin hat der Idee zugestimmt und will das Ticket ans Ende der Etappe; die offenen Einzelheiten am selben Tag mit ihr durchgesprochen.

Abgestimmt am 30.11.2026:

- Erreichbar über das Menü der Ansicht, damit die Ansicht ruhig bleibt (§18).
- Die sechs Abschnitte des Sicherheitsplans als Vorgabe, umbenennbar und ausblendbar.
- Kein Export, anders als beim Board.

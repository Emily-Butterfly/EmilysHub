# 206 – Beide: Tabellen- und Paradigmenkarten (zeilen- & zellenweise ohne Verraten)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #206  
**Blockiert durch:** #200, #202

## Was gebaut wird

Ermöglicht kompakte Tabellen- und Paradigmenkarten in Lernen (z. B. Muskeln mit Ursprung/Ansatz/Innervation/Funktion, Hirnnerven I–XII, Kennmuskeln/Dermatome/Reflexe, Nervenfasern Erlanger/Gasser & Lloyd/Hunt, Arzneistoffgruppen) und in Sprachen (Konjugationen, Verbformen I–X, Pronomen), mit wählbarer zeilen- oder zellenweiser Abfrage ohne Verraten von Geschwister-Antworten.

## Akzeptanzkriterien

- [ ] Tabellenkarten speichern Spaltenköpfe und Zeilen mit stabilen Zeilen-IDs (im Editor und im Lerndatei-Abgleich); Einfügen oder Umordnen von Zeilen verschiebt bestehende FSRS-Planung nicht.
- [ ] Je Tabelle ist wählbar zwischen zeilenweiser Abfrage (ganze Zeile als eine Teilfrage) und zellenweiser Abfrage (eine Zielspalte je Teilfrage, wobei alle übrigen Zellen derselben Zeile verdeckt bleiben, damit keine Geschwister-Antwort verraten wird).
- [ ] Geschwister-Regel und „sicher“ je Teilfrage greifen vollständig; in Sprachen gilt bei Bedarf die strenge Vokalzeichen-Option.
- [ ] Tabellen sind über die Klartext-Suchspalte durchsuchbar, bleiben im Backup erhalten und sind durch Modul-, Abgleich- und UI-Tests abgesichert.

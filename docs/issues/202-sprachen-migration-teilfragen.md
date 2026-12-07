# 202 – Sprachen: Planung auf Teilfragen-Struktur umstellen (Migration, Alt-Backups & py-fsrs-Export)

**Etappe:** 21 – Bereich Lernen & Grammatik in Sprachen  
**Typ:** Feature  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** GitHub-Issue #194 · [CONTEXT.md](../../CONTEXT.md) · ADR 0005–0007  
**GitHub-Issue:** #202  
**Blockiert durch:** #195, #196

## Was gebaut wird

Stellt die interne FSRS-Planung bestehender Sprachkarten verlustfrei von den festen Hin-/Rück-Spalten auf die gemeinsame Teilfragen-Struktur um, sodass Sprachen künftig Grammatik-Kartentypen mit beliebig vielen Teilfragen tragen kann – ohne dass sich für laufende Vokabelkarten, Vokabeldatei-Abgleich, Lernstand oder py-fsrs-Export irgendetwas verschlechtert.

## Akzeptanzkriterien

- [ ] Hin- und Rückrichtung aller bestehenden Sprachkarten werden per Datenbank-Migration verlustfrei in die Teilfragen-Struktur überführt; bestehende Vokabelfelder (Vorderseite, Rückseite, Umschrift, Notiz, Beispielsatz, Wurzel, Vokabelschlüssel) bleiben unverändert erhalten.
- [ ] Die Backup-Migration liest ältere Backups mit den bisherigen Reverse-Spalten weiterhin fehlerfrei ein und stellt Planung, Protokoll und Rückrichtungen exakt wieder her.
- [ ] Der Export für py-fsrs behält für Vokabel-Hin- und Rückrichtungen exakt die bisherigen Karten-IDs (cardId × 2 + 0/1) bei und trennt künftige nicht-Vokabel-Teilfragen sauber davon.
- [ ] Vokabeldatei- und Vokabelordner-Abgleich (inkl. lokal verschlüsselter Audiodateien), Lernstand-Export, Wortfamilien, Vokalzeichen-Ausblenden, „Sicher“-Regel für Vokabelkarten, Grenzen nach einer Pause und alle bestehenden Sprachen- und Vokabeltrainer-Tests laufen unverändert grün.

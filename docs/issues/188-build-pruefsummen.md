# 188 – Build: Prüfsummen der Abhängigkeiten festhalten

**Typ:** Sicherheit  
**Art:** 🤖 AFK – kann ohne Rückfragen umgesetzt werden  
**Spezifikation:** [SPEC.md](../../SPEC.md) §9 (Sicherheit), §12 (Lieferung)  
**GitHub-Issue:** #188  
**Blockiert durch:** –

## Was gebaut wird

Seit d4c89a7 holt Gradle Abhängigkeiten zuerst von Googles Spiegel von Maven Central. Gradle prüft aber nicht, ob die geladenen Archive die erwarteten sind: Es gibt keine Prüfsummenliste. Eine **Prüfsummenliste** (`gradle/verification-metadata.xml`, Gradle Dependency Verification) hält für jedes Archiv, das der Build lädt, die SHA-256 fest; ein Archiv mit anderer Prüfsumme bricht den Build ab, gleich von welcher Quelle es kommt. Damit sind Spiegel, Maven Central und Google Maven gleich sicher, und eine manipulierte Abhängigkeit fällt auf.

## Akzeptanzkriterien

- [ ] `gradle/verification-metadata.xml` mit SHA-256 aller Archive, die der Build lädt: App, `build-logic`, Plugins und Buildscript, für die Aufgaben, die CI ausführt (Debug- und Release-Build, Unit-Tests, Lint, Instrumented-Tests kompilieren und auf dem Emulator ausführen, Job `dependencies`)
- [ ] Erzeugt mit `./gradlew --write-verification-metadata sha256 …` über genau diese Aufgaben; die Datei wird nur von Hand (bzw. vom Agenten) neu erzeugt, nie von CI
- [ ] CI grün mit der Liste, alle Jobs; ein Archiv mit falscher Prüfsumme lässt den Build scheitern (einmal von Hand nachgewiesen, etwa mit einer absichtlich verfälschten Zeile, nicht eingecheckt)
- [ ] `docs/agents/dependabot.md`: Beim Übernehmen eines Dependabot-PRs wird die Liste auf seinem Branch in einem eigenen Commit nachgezogen; neue Einträge nur für die Versionen, die der PR bringt, und vorher geprüft, dass sie von der erwarteten Quelle kommen
- [ ] Eine neue Abhängigkeit in einem Ticket bringt ihre Zeilen in der Liste mit; `docs/agents/` sagt das an der passenden Stelle
- [ ] Was Robolectric zur Laufzeit selbst lädt (die `android-all`-Archive), liegt außerhalb von Gradle; die Doku nennt das

## Tests

- [ ] CI auf dem Branch: alle Jobs grün
- [ ] Nachweis von Hand: eine verfälschte Prüfsumme lässt `./gradlew help` bzw. den Build mit einem Verifizierungsfehler scheitern

## Entscheidungen

Vorgeschlagen am 01.12.2026, nachdem Googles Spiegel von Maven Central ins Repo kam (d4c89a7, PR #187); die Nutzerin wollte die Prüfsummenliste als Ticket.

Nicht einzeln bestätigt:

- Nur SHA-256, ohne PGP-Signaturen (die bräuchten eine Liste vertrauenswürdiger Schlüssel und deren Pflege); PGP bleibt als späterer Schritt möglich.
- Dependabot-PRs scheitern mit der Liste, bis sie nachgezogen ist; das passt zum Ablauf „Claude prüft und repariert, Emily merged“ (`docs/agents/dependabot.md`).

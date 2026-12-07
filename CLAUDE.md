# EmilysHub

## Agent skills

### Issue tracker

GitHub Issues on Emily-Butterfly/EmilysHub; slice tickets are mirrored as markdown in `docs/issues/`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `CONTEXT.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.

### Local checks

Run tests (`./gradlew fastCheck` or targeted `:app:testDebugUnitTest --tests ...`) and `:app:lintDebug` as separate commands. See `docs/agents/checks.md`.

## Navigation

- **Spec & constraints:** `SPEC.md` (behavior, security §9, backups §10, permissions §11, features).
- **Schema changes:** `docs/agents/schema-change.md` (Room migrations, exported schemas, backup tests).
- **Composition root & test ports:** `app/src/main/java/de/emilyshub/EmilysHubApplication.kt` ↔ `app/src/test/java/de/emilyshub/TestApplication.kt` (UI helpers in `UserSteps.kt`).

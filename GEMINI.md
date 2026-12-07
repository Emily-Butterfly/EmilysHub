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

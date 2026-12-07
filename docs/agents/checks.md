# Local checks

Run tests and Android lint as **separate** Gradle commands. `:app:lintDebug` analyzes main, unitTest, and androidTest sources together (~5–6 min); combining it with Robolectric UI tests in a single invocation risks hitting a 10-minute command timeout.

## Iteration loop

1. **Targeted tests (tight loop):**
   ```bash
   ./gradlew :app:testDebugUnitTest --tests "de.emilyshub.<package>.<TestClass>"
   ```
2. **Manifest/resource changes (seconds):**
   ```bash
   ./gradlew :app:verifyDebugManifestPolicy
   ```
3. **Full fast check (all unit tests + manifest policy, without full lint):**
   ```bash
   ./gradlew fastCheck
   ```
4. **Final pre-PR lint pass (own command, after tests are green):**
   ```bash
   ./gradlew :app:lintDebug
   ```
   `app/build.gradle.kts` sets `warningsAsErrors = true` for Android lint.

## Conditional checks

- **`build-logic/` changed:** `./gradlew :build-logic:test`
- **Room schema changed:** check `git status -- app/schemas` is committed and see `docs/agents/schema-change.md`.
- **CI parity:** `.github/workflows/build.yml` runs `:build-logic:test`, `lint`, `testDebugUnitTest`, `assembleDebug`, `assembleRelease`, schema-export check, and emulator `connectedDebugAndroidTest`.

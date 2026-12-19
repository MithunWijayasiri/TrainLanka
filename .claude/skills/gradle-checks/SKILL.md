---
name: gradle-checks
description: Run the Train Lanka app's CI checks and builds — ktlint, unit tests, Android lint, release APK — or fix ktlint with ktlintFormat. Use when asked to run checks, tests, lint, ktlint, build the APK, or reproduce a CI (`app.yml`) failure. Never run after edits unless asked.
---

# Gradle checks

Same checks as CI (`.github/workflows/app.yml`). Run as 4 separate commands, continuing even if an earlier one fails:

```bash
./gradlew --console=plain ktlintCheck
./gradlew --console=plain :app:testDebugUnitTest
./gradlew --console=plain :app:lintRelease
./gradlew --console=plain :app:assembleRelease
```

PowerShell: use `.\gradlew.bat` instead of `./gradlew`.

- APK → `app/build/outputs/apk/release/TrainLanka-<version>-release.apk`.
- Reports → `app/build/reports/tests/testDebugUnitTest/index.html`, `app/build/reports/lint-results-release.html` (and `.sarif`), ktlint `app/build/reports/ktlint/` (app) and `build/reports/ktlint/` (root Gradle scripts).
- Release = R8 minify + shrinkResources. Signed with debug key unless `RELEASE_KEYSTORE*` env vars set (only `release.yml` sets them). Types R8 must not rename need `@Keep` (e.g. `PickerField`: Navigation resolves enum route args by class name).
- Unit tests live in `app/src/test` (JUnit 4, pure JVM).
- Needs JDK 17 and `sdk.dir` in `local.properties`.

## ktlint

- No baseline: all code is `ktlintFormat`-clean, so any violation fails `ktlintCheck`.
- Fix → `./gradlew --console=plain ktlintFormat`. Run before committing, **never** while uncommitted `debugLog` lines exist (it wraps long calls and breaks `debug-logs` line-based removal).
- `.editorconfig`: function naming rule ignores `@Composable`.

## Debug code

- Working tree may hold uncommitted `debugLog` lines (`debug-logs` skill); checks run on them as-is, CI only on committed code.
- Local failures only in uncommitted debug code (e.g. lint `RestrictedApi` on `nav.currentBackStack` in `AppNav.kt` debug block, ktlint line-length on long `debugLog(...)` calls) → not real. Committed debug code fails CI like any other code.
- CI-equivalent run → debug-free `git worktree` of the branch (copy `local.properties` into it).

# Build and validation

Run commands from the repository root with the committed Gradle wrapper
(`.\gradlew.bat` in Windows PowerShell).

## CI gates

[ci.yml](../.github/workflows/ci.yml) runs on pushes and PRs to `main`, on
Ubuntu with Temurin 17, as two jobs:

```bash
./gradlew spotlessCheck
./gradlew assembleDebug lintDebug assembleRelease
```

CI does not run unit tests. Keep the task sets of the jobs equal to these
commands when editing the workflow.

## Local full gate

Run before handing off:

```bash
./gradlew spotlessCheck assembleDebug lintDebug testDebugUnitTest assembleRelease
```

- Fix formatting with `spotlessApply`, then re-run `spotlessCheck`.
- `installDebug` needs an emulator or device; it is a manual check, not a gate.
- Reports: `app/build/reports/` and `app/build/test-results/`.

## JDK

CI uses Temurin 17. Locally, if `JAVA_HOME` is unset or wrong, point it at
Android Studio's bundled JBR; that works. The project compiles for Java 11
bytecode, see [app/build.gradle.kts](../app/build.gradle.kts).

## Configuration

- Library and plugin versions live in
  [libs.versions.toml](../gradle/libs.versions.toml); Dependabot bumps them.
- Do not change `versionCode` or `versionName` in feature work.
- Keep signing material and `local.properties` out of version control.

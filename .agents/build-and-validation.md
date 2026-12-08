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

## Release signing

Without `keystore.properties`, as on CI, `assembleRelease` builds an unsigned
`app-release-unsigned.apk`. With it, Gradle signs
`app/build/outputs/apk/release/app-release.apk` and copies it to
`release/skinholder-app-<versionName>.apk`. Release/version work is the
maintainer's, not part of a feature or fix.

Keep the release keystore outside the repository and back it up with its
passwords: every release must use the same key to update installed copies.
Generate it once:

```bash
keytool -genkeypair -v -keystore /path/outside/repository/skinholder-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias skinholder
```

Create the ignored `keystore.properties` in the repository root. A relative
`storeFile` resolves against the repository root:

```properties
storeFile=C:/path/outside/repository/skinholder-release.jks
storePassword=...
keyAlias=skinholder
keyPassword=...
```

Use `signingReport` to inspect the variant keys.

# Testing

JVM unit tests live in
[app/src/test/java/](../app/src/test/java/dev/jagoba/skinholder/), mirroring the
production packages, one `<Type>Test.kt` per type. They use JUnit 4
(`org.junit.Test`); versions are in
[libs.versions.toml](../gradle/libs.versions.toml). `app/src/androidTest/` only
holds the template instrumented test.

- Testable without a device: the auth logic (`AuthInterceptor`,
  `TokenAuthenticator`, `SessionRefreshCoordinator`, `ProblemDetailsParser`),
  repositories and model mapping. Keep new logic behind plain Kotlin types or
  small interfaces (such as `SessionTokenStore` and `TokenRefresher`) so it can
  be tested this way.
- Android-dependent classes (`AuthSessionManager`, `KeystoreCipher`, Fragments)
  need a device. There is no Robolectric or emulator test in CI; verify these
  manually when you change them and say so.
- Change behavior and tests together. Do not delete or weaken a test to pass.
- Name test methods so they read as the behavior; no comments.
- Run one class while iterating:
  `./gradlew testDebugUnitTest --tests "*TokenAuthenticatorTest*"`.

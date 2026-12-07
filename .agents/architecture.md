# Architecture

Single Gradle module `:app`: Kotlin, Views with ViewBinding, Navigation
component, Hilt, Retrofit/OkHttp with Gson, DataStore. It is a client of
SkinHolderAPI. Versions: [libs.versions.toml](../gradle/libs.versions.toml).

Packages live under
[dev/jagoba/skinholder/](../app/src/main/java/dev/jagoba/skinholder/) and each
has a README: [views](../app/src/main/java/dev/jagoba/skinholder/views/README.md),
[logic](../app/src/main/java/dev/jagoba/skinholder/logic/README.md),
[dataservice](../app/src/main/java/dev/jagoba/skinholder/dataservice/README.md),
[models](../app/src/main/java/dev/jagoba/skinholder/models/README.md),
[core](../app/src/main/java/dev/jagoba/skinholder/core/README.md),
[di](../app/src/main/java/dev/jagoba/skinholder/di/README.md).

| Layer | Location | Must not |
| --- | --- | --- |
| Views | `views/<feature>/` (Fragment + ViewModel) | contain HTTP or storage code |
| Logic | `logic/` | depend on views |
| Data | `dataservice/repository/`, `dataservice/api/` | depend on views or logic |
| Models | `models/<domain>/` | carry behavior |
| Core | `core/` (base classes, auth stack) | depend on views |
| DI | `di/` | be bypassed by ad hoc construction |

- ViewModels extend `BaseViewModel` (`StateFlow` UI state) and are
  `@HiltViewModel`. Fragments use ViewBinding and one navigation graph,
  `res/navigation/mobile_navigation.xml`.
- `logic/README.md` says ViewModels do not use `dataservice/` directly, yet
  several ViewModels use repositories. Do not widen that exception without a
  reason.
- Retrofit interfaces live in `dataservice/api/`; repositories wrap them.
  `ProblemDetailsParser` reads RFC 7807 error bodies.

## Hilt

[AppModule](../app/src/main/java/dev/jagoba/skinholder/di/AppModule.kt)
provides repositories and logic;
[NetworkModule](../app/src/main/java/dev/jagoba/skinholder/di/NetworkModule.kt)
provides OkHttp, Retrofit and the API services. Both install in
`SingletonComponent`. Register new services next to the existing ones.

## Authentication

The contract is `docs/auth.md` in the SkinHolderAPI repository (a sibling
repository, not part of this one). Read it before changing the pieces below
and keep client and contract consistent.

- `AuthInterceptor` adds the bearer token except for `/auth/login`,
  `/auth/refresh` and `/auth/logout`.
- `TokenAuthenticator` refreshes on 401 under a `Mutex`. It is the same mutex
  held by `SessionRefreshCoordinator` (startup restore); keep them sharing it,
  or the two refreshes race on a rotating refresh token.
- Login, refresh and logout use the `@Unauthenticated` OkHttp/Retrofit pair,
  which has no interceptor or authenticator. Never route them through the
  authenticated client.
- `AuthSessionManager` owns session state: access token in memory; refresh
  token encrypted by `KeystoreCipher` and persisted in DataStore only when the
  user chose to stay signed in, see
  [ADR 0001](decisions/0001-refresh-token-storage-datastore-keystore.md).
  `LegacyAuthCleaner` removes the previous storage.
- `SessionExpiredNotifier` signals expiry; `GlobalViewModel` relays it and
  `MainActivity` navigates to login.
- JVM tests cover this stack; update them with any change, see
  [testing.md](testing.md).

## Known state

Registros Steam prices are fetched directly from Steam by
[SteamPriceLogic](../app/src/main/java/dev/jagoba/skinholder/logic/SteamPriceLogic.kt)
through
[SteamPriceApi](../app/src/main/java/dev/jagoba/skinholder/dataservice/api/SteamPriceApi.kt),
not through SkinHolderAPI, see
[ADR 0002](decisions/0002-steam-market-requests.md).

Registros price collection uses
[RegistroPriceLogic](../app/src/main/java/dev/jagoba/skinholder/logic/RegistroPriceLogic.kt).
It uses Steam market hash names and passes every position's prices to
[RegistroRepository](../app/src/main/java/dev/jagoba/skinholder/dataservice/repository/RegistroRepository.kt)
for a single atomic record creation. Historical details come from the API.

[CSFloatApi](../app/src/main/java/dev/jagoba/skinholder/dataservice/api/CSFloatApi.kt)
and [BuffPriceApi](../app/src/main/java/dev/jagoba/skinholder/dataservice/api/BuffPriceApi.kt)
use separate public feeds and share one EUR lookup per query.
[ADR 0004](decisions/0004-buff-market-and-api-v2.md) describes the v2 endpoints,
market name matching and missing prices.

[ItemsRepository](../app/src/main/java/dev/jagoba/skinholder/dataservice/repository/ItemsRepository.kt)
shares one catalog download per authenticated session. The position picker
filters on `Dispatchers.Default` and displays results in a `RecyclerView`.

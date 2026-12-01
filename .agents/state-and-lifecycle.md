# State and lifecycle

- Expose immutable UI state through `StateFlow` (`BaseViewModel.uiState`).
  Collect it in Fragments with
  `viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED)`, as the
  existing Fragments do.
- One-off global events (errors, session expiry) go through `GlobalViewModel`'s
  shared flow, collected in `MainActivity` under `STARTED`.
- Navigate only while the lifecycle is `STARTED`. Startup restore waits for
  `lifecycle.withStarted` before mounting the navigation graph; do not set the
  graph or call `navigate` from a coroutine that may resume in the background.
- Use `viewModelScope` for ViewModel work. Work that must outlive a screen
  belongs in a singleton such as `SessionRefreshCoordinator`.
- When catching failures around suspending code, rethrow `CancellationException`.
- Do not block the main thread. `TokenAuthenticator` uses `runBlocking` only
  because OkHttp authenticators are synchronous; do not copy that elsewhere.
- Session state is guarded by the mutexes in `AuthSessionManager` and
  `SessionRefreshCoordinator`; do not bypass them.
- Process death: the access token is not persisted. Startup restores the session
  from the persisted refresh token through
  `SessionRefreshCoordinator.restoreSession` and falls back to login otherwise.
  `RegistroDetailViewModel` reads its arguments through `SavedStateHandle`; keep
  screen arguments there rather than in fields.

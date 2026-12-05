# 0001 Refresh token storage with DataStore and Android Keystore

## Status

Accepted.

## Context

The API issues rotating refresh tokens and the client must restore a session
after process death. `androidx.security:security-crypto` is deprecated.

## Decision

- The refresh token is persisted only when the user chooses to stay signed in.
- It is encrypted with AES-GCM using a key held in the Android Keystore
  ([KeystoreCipher](../../app/src/main/java/dev/jagoba/skinholder/core/KeystoreCipher.kt))
  and stored in DataStore
  ([AuthSessionManager](../../app/src/main/java/dev/jagoba/skinholder/core/AuthSessionManager.kt)).
- The DataStore file is excluded from backups and device transfer.
- The access token lives in memory only. Passwords are never saved.

## Consequences

- Without keep-me-signed-in, a process restart requires login.
- Stored data that cannot be decrypted is treated as no session.
- Do not add other places that persist tokens or credentials.

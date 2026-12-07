package dev.jagoba.skinholder.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jagoba.skinholder.models.auth.TokenResponse
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(name = "auth_session")

@Singleton
class AuthSessionManager @Inject constructor(
    @ApplicationContext context: Context,
    private val keystoreCipher: KeystoreCipher,
) : SessionTokenStore {

    private val dataStore: DataStore<Preferences> = context.applicationContext.authDataStore
    private val stateMutex = Mutex()

    @Volatile
    private var sessionLifetime: Job? = null

    @Volatile
    private var accessToken: String? = null

    @Volatile
    private var refreshToken: String? = null

    @Volatile
    private var persistRefreshToken: Boolean = false

    @Volatile
    private var persistedRefreshLoaded: Boolean = false

    @Volatile
    private var username: String? = null

    @Volatile
    private var userId: Int = 0

    @Volatile
    private var appStartTimeMillis: Long = 0L

    fun getSessionLifetime(): Job? = sessionLifetime

    override fun getAccessToken(): String? = accessToken

    override fun getRefreshToken(): String? = refreshToken

    fun getUsername(): String? = username

    fun getUserId(): Int = userId

    fun isLoggedIn(): Boolean = !accessToken.isNullOrBlank()

    fun getOrInitAppStartTime(): Long {
        val current = appStartTimeMillis
        if (current > 0L) return current
        val now = System.currentTimeMillis()
        appStartTimeMillis = now
        return now
    }

    suspend fun getLastUsername(): String? = readPreferences()[KEY_LAST_USERNAME]

    override suspend fun loadPersistedRefreshToken(): String? = stateMutex.withLock {
        refreshToken?.takeIf { it.isNotBlank() }?.let { return@withLock it }
        if (persistedRefreshLoaded) return@withLock null
        persistedRefreshLoaded = true

        val encrypted = readPreferences()[KEY_ENCRYPTED_REFRESH_TOKEN]
        if (encrypted.isNullOrBlank()) return@withLock null
        val decrypted = keystoreCipher.decrypt(encrypted)
        if (decrypted.isNullOrBlank()) {
            clearPersistedRefreshToken()
            return@withLock null
        }
        refreshToken = decrypted
        persistRefreshToken = true
        decrypted
    }

    suspend fun saveSession(tokens: TokenResponse, keepSession: Boolean) = stateMutex.withLock {
        sessionLifetime?.cancel()
        sessionLifetime = SupervisorJob()
        accessToken = tokens.accessToken
        refreshToken = tokens.refreshToken
        persistRefreshToken = keepSession
        persistedRefreshLoaded = true
        username = tokens.user.username
        userId = tokens.user.id
        getOrInitAppStartTime()
        persistState(tokens.user.username, tokens.refreshToken, keepSession)
    }

    override suspend fun updateTokens(tokens: TokenResponse, expectedRefreshToken: String?): Boolean =
        stateMutex.withLock {
            if (expectedRefreshToken != null && refreshToken != expectedRefreshToken) {
                return@withLock false
            }
            if (sessionLifetime == null) sessionLifetime = SupervisorJob()
            accessToken = tokens.accessToken
            refreshToken = tokens.refreshToken
            persistedRefreshLoaded = true
            username = tokens.user.username
            userId = tokens.user.id
            getOrInitAppStartTime()
            persistState(tokens.user.username, tokens.refreshToken, persistRefreshToken)
            true
        }

    override suspend fun clearSession(keepLastUsername: Boolean): Boolean = stateMutex.withLock {
        clearSessionLocked(keepLastUsername)
        true
    }

    override suspend fun clearSession(keepLastUsername: Boolean, expectedRefreshToken: String?): Boolean =
        stateMutex.withLock {
            if (refreshToken != expectedRefreshToken) {
                return@withLock false
            }
            clearSessionLocked(keepLastUsername)
            true
        }

    private suspend fun clearSessionLocked(keepLastUsername: Boolean) {
        sessionLifetime?.cancel()
        sessionLifetime = null
        accessToken = null
        refreshToken = null
        persistRefreshToken = false
        persistedRefreshLoaded = true
        username = null
        userId = 0
        appStartTimeMillis = 0L
        runCatching {
            dataStore.edit { prefs ->
                prefs.remove(KEY_ENCRYPTED_REFRESH_TOKEN)
                if (!keepLastUsername) {
                    prefs.remove(KEY_LAST_USERNAME)
                }
            }
        }
    }

    private suspend fun persistState(username: String, refreshToken: String, keepSession: Boolean) {
        val encryptedRefresh = if (keepSession) {
            runCatching { keystoreCipher.encrypt(refreshToken) }.getOrNull()
        } else {
            null
        }
        runCatching {
            dataStore.edit { prefs ->
                prefs[KEY_LAST_USERNAME] = username
                if (encryptedRefresh != null) {
                    prefs[KEY_ENCRYPTED_REFRESH_TOKEN] = encryptedRefresh
                } else {
                    prefs.remove(KEY_ENCRYPTED_REFRESH_TOKEN)
                }
            }
        }
    }

    private suspend fun clearPersistedRefreshToken() {
        runCatching {
            dataStore.edit { prefs ->
                prefs.remove(KEY_ENCRYPTED_REFRESH_TOKEN)
            }
        }
    }

    private suspend fun readPreferences(): Preferences = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .first()

    companion object {
        private val KEY_ENCRYPTED_REFRESH_TOKEN = stringPreferencesKey("encrypted_refresh_token")
        private val KEY_LAST_USERNAME = stringPreferencesKey("last_username")
    }
}

package dev.jagoba.skinholder.core

import android.content.Context
import java.io.File
import java.security.KeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object LegacyAuthCleaner {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val LEGACY_PREFS_NAME = "auth_prefs"
    private const val LEGACY_MASTER_KEY_ALIAS = "_androidx_security_master_key_"

    suspend fun cleanup(context: Context) = withContext(Dispatchers.IO) {
        val legacyPrefsFile = File(context.dataDir, "shared_prefs/$LEGACY_PREFS_NAME.xml")
        if (!legacyPrefsFile.exists()) return@withContext

        runCatching { context.deleteSharedPreferences(LEGACY_PREFS_NAME) }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(LEGACY_MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(LEGACY_MASTER_KEY_ALIAS)
            }
        }
    }
}

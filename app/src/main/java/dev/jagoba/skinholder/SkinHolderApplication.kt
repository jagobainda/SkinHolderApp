package dev.jagoba.skinholder

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.core.LegacyAuthCleaner
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class SkinHolderApplication : Application() {

    @Inject
    lateinit var authSessionManager: AuthSessionManager

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            LegacyAuthCleaner.cleanup(this@SkinHolderApplication)
        }
        applicationScope.launch {
            authSessionManager.loadPersistedRefreshToken()
        }
    }
}

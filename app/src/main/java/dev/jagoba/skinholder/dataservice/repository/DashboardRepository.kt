package dev.jagoba.skinholder.dataservice.repository

import dev.jagoba.skinholder.core.AuthSessionManager
import dev.jagoba.skinholder.core.SessionExpiredException
import dev.jagoba.skinholder.dataservice.api.StatsApiService
import dev.jagoba.skinholder.models.dashboard.ConnectionStats
import dev.jagoba.skinholder.models.dashboard.DashboardStats
import dev.jagoba.skinholder.models.dashboard.LastRegistryStats
import dev.jagoba.skinholder.models.dashboard.LatencyStats
import dev.jagoba.skinholder.models.dashboard.VarianceStats
import dev.jagoba.skinholder.models.dashboard.toVarianceStats
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class DashboardRepository @Inject constructor(
    private val registroRepository: RegistroRepository,
    private val statsApiService: StatsApiService,
    private val authSessionManager: AuthSessionManager,
) {

    private val pingClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PING_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    val registroUpdates = registroRepository.updates

    suspend fun getDashboardStats(): DashboardStats = coroutineScope {
        val lastRegistroDeferred = async { registroRepository.getLatestRegistro() }
        val varianceDeferred = async { fetchVarianceStats() }
        val dbPingDeferred = async { measureDatabaseLatency() }
        val externalLatenciesDeferred = async { measureAllLatencies() }

        val lastRegistroResult = lastRegistroDeferred.await()
        val variance = varianceDeferred.await()
        val dbPing = dbPingDeferred.await()
        val externalLatencies = externalLatenciesDeferred.await()

        val isActive = dbPing != PING_FAILED && dbPing < ACTIVE_THRESHOLD_MS
        val connection = ConnectionStats(
            status = if (isActive) ConnectionStats.STATUS_ACTIVE else ConnectionStats.STATUS_INACTIVE,
            ping = dbPing,
            uptime = calculateUptimeHours(),
        )

        val lastRegistry = lastRegistroResult.getOrElse { if (it is SessionExpiredException) throw it else null }?.let {
            LastRegistryStats(
                totalSteam = it.totalSteam,
                totalCsFloat = it.totalCsFloat,
                totalBuff = it.totalBuff,
            )
        }

        DashboardStats(
            connection = connection,
            lastRegistry = lastRegistry,
            latency = externalLatencies,
            variance = variance,
        )
    }

    private suspend fun fetchVarianceStats(): VarianceStats = try {
        val response = statsApiService.getSummary()
        if (response.isSuccessful) {
            response.body()?.toVarianceStats() ?: VarianceStats()
        } else {
            VarianceStats()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        VarianceStats()
    }

    private fun calculateUptimeHours(): Long {
        val start = authSessionManager.getOrInitAppStartTime()
        val elapsedMs = System.currentTimeMillis() - start
        return Math.round(elapsedMs / (1000.0 * 60.0 * 60.0))
    }

    private suspend fun measureDatabaseLatency(): Long = withContext(Dispatchers.IO) {
        measureGet(BASE_URL)
    }

    private suspend fun measureAllLatencies(): LatencyStats = coroutineScope {
        val steam = async(Dispatchers.IO) { measureHead(URL_STEAM) }
        val csfloat = async(Dispatchers.IO) { measureHead(URL_CSFLOAT) }
        val buff = async(Dispatchers.IO) { measureHead(URL_BUFF) }
        LatencyStats(
            steam = steam.await(),
            csfloat = csfloat.await(),
            buff = buff.await(),
        )
    }

    private fun measureHead(url: String): Long = runCatching {
        val request = Request.Builder().url(url).head().build()
        measureTimeMillis {
            pingClient.newCall(request).execute().close()
        }
    }.getOrDefault(PING_FAILED)

    private fun measureGet(url: String): Long = runCatching {
        val request = Request.Builder().url(url).get().build()
        measureTimeMillis {
            pingClient.newCall(request).execute().close()
        }
    }.getOrDefault(PING_FAILED)

    companion object {
        private const val BASE_URL = "https://shapi.jagoba.dev/"
        private const val URL_STEAM = "https://steamcommunity.com"
        private const val URL_BUFF = "https://prices.csgotrader.app"
        private const val URL_CSFLOAT = "https://csfloat.com"

        private const val PING_TIMEOUT_MS = 5_000L
        private const val ACTIVE_THRESHOLD_MS = 5_000L
        const val PING_FAILED = -1L
    }
}

package dev.jagoba.skinholder.models.dashboard

import java.math.BigDecimal

data class ConnectionStats(val status: String, val ping: Long, val uptime: Long) {
    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_INACTIVE = "inactive"
    }
}

data class LastRegistryStats(val totalSteam: BigDecimal?, val totalCsFloat: BigDecimal?, val totalBuff: BigDecimal?)

data class LatencyStats(val steam: Long, val csfloat: Long, val buff: Long)

data class VarianceStats(
    val weeklyVariancePercentSteam: Double = NA_VALUE,
    val monthlyVariancePercentSteam: Double = NA_VALUE,
    val yearlyVariancePercentSteam: Double = NA_VALUE,
    val weeklyVariancePercentCSFloat: Double = NA_VALUE,
    val monthlyVariancePercentCSFloat: Double = NA_VALUE,
    val yearlyVariancePercentCSFloat: Double = NA_VALUE,
    val weeklyVariancePercentBuff: Double = NA_VALUE,
    val monthlyVariancePercentBuff: Double = NA_VALUE,
    val yearlyVariancePercentBuff: Double = NA_VALUE,
) {
    companion object {
        const val NA_VALUE = -101.0
    }
}

data class StatsSummaryResponse(val changes: Map<String, PortfolioChangeResponse?>? = null)

data class PortfolioChangeResponse(val markets: Map<String, ChangeResponse?>? = null)

data class ChangeResponse(val absolute: BigDecimal? = null, val percent: Double? = null)

fun StatsSummaryResponse.toVarianceStats(): VarianceStats {
    fun percent(period: String, market: String): Double =
        changes?.get(period)?.markets?.get(market)?.percent ?: VarianceStats.NA_VALUE

    return VarianceStats(
        weeklyVariancePercentSteam = percent("7d", "steam"),
        monthlyVariancePercentSteam = percent("30d", "steam"),
        yearlyVariancePercentSteam = percent("1y", "steam"),
        weeklyVariancePercentCSFloat = percent("7d", "csfloat"),
        monthlyVariancePercentCSFloat = percent("30d", "csfloat"),
        yearlyVariancePercentCSFloat = percent("1y", "csfloat"),
        weeklyVariancePercentBuff = percent("7d", "buff"),
        monthlyVariancePercentBuff = percent("30d", "buff"),
        yearlyVariancePercentBuff = percent("1y", "buff"),
    )
}

data class DashboardStats(
    val connection: ConnectionStats,
    val lastRegistry: LastRegistryStats?,
    val latency: LatencyStats,
    val variance: VarianceStats,
)

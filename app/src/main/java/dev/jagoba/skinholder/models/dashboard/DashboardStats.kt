package dev.jagoba.skinholder.models.dashboard

data class ConnectionStats(val status: String, val ping: Long, val uptime: Long) {
    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_INACTIVE = "inactive"
    }
}

data class LastRegistryStats(val totalSteam: Double, val totalGamepay: Double, val totalCsfloat: Double)

data class LatencyStats(val steam: Long, val gamerpay: Long, val csfloat: Long)

data class VarianceStats(
    val weeklyVariancePercentSteam: Double = NA_VALUE,
    val monthlyVariancePercentSteam: Double = NA_VALUE,
    val yearlyVariancePercentSteam: Double = NA_VALUE,
    val weeklyVariancePercentGamerPay: Double = NA_VALUE,
    val monthlyVariancePercentGamerPay: Double = NA_VALUE,
    val yearlyVariancePercentGamerPay: Double = NA_VALUE,
    val weeklyVariancePercentCSFloat: Double = NA_VALUE,
    val monthlyVariancePercentCSFloat: Double = NA_VALUE,
    val yearlyVariancePercentCSFloat: Double = NA_VALUE,
) {
    companion object {
        const val NA_VALUE = -101.0
    }
}

data class StatsSummaryResponse(val changes: Map<String, PortfolioChangeResponse?>? = null)

data class PortfolioChangeResponse(val markets: Map<String, ChangeResponse?>? = null)

data class ChangeResponse(val absolute: Double? = null, val percent: Double? = null)

fun StatsSummaryResponse.toVarianceStats(): VarianceStats {
    fun percent(period: String, market: String): Double =
        changes?.get(period)?.markets?.get(market)?.percent ?: VarianceStats.NA_VALUE

    return VarianceStats(
        weeklyVariancePercentSteam = percent("7d", "steam"),
        monthlyVariancePercentSteam = percent("30d", "steam"),
        yearlyVariancePercentSteam = percent("1y", "steam"),
        weeklyVariancePercentGamerPay = percent("7d", "gamerpay"),
        monthlyVariancePercentGamerPay = percent("30d", "gamerpay"),
        yearlyVariancePercentGamerPay = percent("1y", "gamerpay"),
        weeklyVariancePercentCSFloat = percent("7d", "csfloat"),
        monthlyVariancePercentCSFloat = percent("30d", "csfloat"),
        yearlyVariancePercentCSFloat = percent("1y", "csfloat"),
    )
}

data class DashboardStats(
    val connection: ConnectionStats,
    val lastRegistry: LastRegistryStats?,
    val latency: LatencyStats,
    val variance: VarianceStats,
)

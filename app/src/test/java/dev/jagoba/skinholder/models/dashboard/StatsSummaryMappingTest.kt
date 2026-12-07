package dev.jagoba.skinholder.models.dashboard

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsSummaryMappingTest {

    @Test
    fun mapsWeeklyMonthlyAndYearlyChangesForAllMarkets() {
        val summary = StatsSummaryResponse(
            changes = mapOf(
                "7d" to PortfolioChangeResponse(
                    markets = mapOf(
                        "steam" to ChangeResponse(absolute = "10.0".toBigDecimal(), percent = 5.5),
                        "buff" to ChangeResponse(absolute = "-2.0".toBigDecimal(), percent = -1.25),
                        "csfloat" to ChangeResponse(absolute = "0.0".toBigDecimal(), percent = 0.0),
                    ),
                ),
                "30d" to PortfolioChangeResponse(
                    markets = mapOf(
                        "steam" to ChangeResponse(absolute = "20.0".toBigDecimal(), percent = 12.0),
                        "buff" to ChangeResponse(absolute = "5.0".toBigDecimal(), percent = 3.0),
                        "csfloat" to ChangeResponse(absolute = "-8.0".toBigDecimal(), percent = -4.5),
                    ),
                ),
                "1y" to PortfolioChangeResponse(
                    markets = mapOf(
                        "steam" to ChangeResponse(absolute = "100.0".toBigDecimal(), percent = 50.0),
                        "buff" to ChangeResponse(absolute = "-10.0".toBigDecimal(), percent = -10.0),
                        "csfloat" to ChangeResponse(absolute = "40.0".toBigDecimal(), percent = 25.0),
                    ),
                ),
            ),
        )

        val stats = summary.toVarianceStats()

        assertEquals(5.5, stats.weeklyVariancePercentSteam, 0.0001)
        assertEquals(12.0, stats.monthlyVariancePercentSteam, 0.0001)
        assertEquals(50.0, stats.yearlyVariancePercentSteam, 0.0001)
        assertEquals(-1.25, stats.weeklyVariancePercentBuff, 0.0001)
        assertEquals(3.0, stats.monthlyVariancePercentBuff, 0.0001)
        assertEquals(-10.0, stats.yearlyVariancePercentBuff, 0.0001)
        assertEquals(0.0, stats.weeklyVariancePercentCSFloat, 0.0001)
        assertEquals(-4.5, stats.monthlyVariancePercentCSFloat, 0.0001)
        assertEquals(25.0, stats.yearlyVariancePercentCSFloat, 0.0001)
    }

    @Test
    fun mapsMissingPeriodsNullMarketsAndNullPercentsToNaValue() {
        val summary = StatsSummaryResponse(
            changes = mapOf(
                "7d" to PortfolioChangeResponse(
                    markets = mapOf(
                        "steam" to ChangeResponse(absolute = "10.0".toBigDecimal(), percent = null),
                        "buff" to null,
                    ),
                ),
                "30d" to null,
            ),
        )

        val stats = summary.toVarianceStats()

        assertEquals(VarianceStats.NA_VALUE, stats.weeklyVariancePercentSteam, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.weeklyVariancePercentBuff, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.weeklyVariancePercentCSFloat, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.monthlyVariancePercentSteam, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.yearlyVariancePercentSteam, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.yearlyVariancePercentCSFloat, 0.0001)
    }

    @Test
    fun deserializesRealStatsSummaryJsonWithGson() {
        val realJson = """
            {
              "invested": 1250.50,
              "profitLossIsApproximation": true,
              "distinctItems": 14,
              "units": 22,
              "registroCount": 48,
              "firstRegistro": { "registroId": 1, "date": "2025-01-10T10:00:00+01:00" },
              "lastRegistro": { "registroId": 48, "date": "2026-12-01T11:30:00+01:00" },
              "bestMarkets": ["steam"],
              "markets": {
                "steam": { "value": 1800.00, "profitLoss": { "absolute": 549.50, "percent": 43.94 } }
              },
              "changes": {
                "previous": {
                  "baseline": { "registroId": 47, "date": "2026-11-30T11:30:00+01:00" },
                  "markets": { "steam": { "absolute": 5.0, "percent": 0.28 } }
                },
                "7d": {
                  "baseline": { "registroId": 41, "date": "2026-11-24T11:30:00+01:00" },
                  "markets": {
                    "steam": { "absolute": 42.5, "percent": 2.42 },
                    "buff": null,
                    "csfloat": { "absolute": -15.0, "percent": -1.15 }
                  }
                },
                "30d": {
                  "baseline": { "registroId": 28, "date": "2026-11-01T11:30:00+01:00" },
                  "markets": {
                    "steam": { "absolute": 120.0, "percent": 7.14 },
                    "buff": { "absolute": null, "percent": null },
                    "csfloat": { "absolute": 80.0, "percent": 6.25 }
                  }
                },
                "90d": null,
                "1y": {
                  "baseline": { "registroId": 5, "date": "2025-12-01T11:30:00+01:00" },
                  "markets": {
                    "steam": { "absolute": 450.0, "percent": 33.33 },
                    "buff": { "absolute": -50.0, "percent": -5.0 },
                    "csfloat": { "absolute": 300.0, "percent": 28.57 }
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = Gson().fromJson(realJson, StatsSummaryResponse::class.java)
        val stats = parsed.toVarianceStats()

        assertEquals(2.42, stats.weeklyVariancePercentSteam, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.weeklyVariancePercentBuff, 0.0001)
        assertEquals(-1.15, stats.weeklyVariancePercentCSFloat, 0.0001)
        assertEquals(7.14, stats.monthlyVariancePercentSteam, 0.0001)
        assertEquals(VarianceStats.NA_VALUE, stats.monthlyVariancePercentBuff, 0.0001)
        assertEquals(6.25, stats.monthlyVariancePercentCSFloat, 0.0001)
        assertEquals(33.33, stats.yearlyVariancePercentSteam, 0.0001)
        assertEquals(-5.0, stats.yearlyVariancePercentBuff, 0.0001)
        assertEquals(28.57, stats.yearlyVariancePercentCSFloat, 0.0001)
    }
}

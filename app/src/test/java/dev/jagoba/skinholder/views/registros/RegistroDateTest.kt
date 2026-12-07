package dev.jagoba.skinholder.views.registros

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegistroDateTest {

    @Test
    fun displaysTheMadridWallDateAndTimeFromTheResponse() {
        val winter = "2026-12-07T00:15:12.123+01:00"
        val summer = "2026-07-07T00:15:12+02:00"
        assertEquals("07/12/2026 00:15", formatRegistroDate(winter))
        assertEquals("07/07/2026 00:15", formatRegistroDate(summer))
        assertEquals(LocalDate.of(2026, 12, 7), parseRegistroDate(winter)?.toLocalDate())
        assertEquals(ZoneOffset.ofHours(2), parseRegistroDate(summer)?.offset)
        assertNull(parseRegistroDate("2026-12-07T00:15:12"))
    }
}

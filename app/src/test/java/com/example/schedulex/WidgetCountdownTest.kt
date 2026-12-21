package com.example.schedulex

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WidgetCountdownTest {
    private val now = LocalDateTime.of(2026, 12, 7, 9, 30)

    @Test fun formatsShortCountdownWithSeconds() {
        assertEquals("14:32", liveCountdownText(now.plusMinutes(14).plusSeconds(32), now))
        assertEquals("00:09", liveCountdownText(now.plusSeconds(9), now))
    }

    @Test fun formatsHoursAndMultiDayCountdownWithoutWrapping() {
        assertEquals("1:02:03", liveCountdownText(now.plusHours(1).plusMinutes(2).plusSeconds(3), now))
        assertEquals("48:00:00", liveCountdownText(now.plusDays(2), now))
    }

    @Test fun expiredBoundaryIsNotShownAsTimeStillRemaining() {
        assertEquals("00:00", liveCountdownText(now, now))
        assertEquals("−00:01", liveCountdownText(now.minusSeconds(1), now))
        assertEquals("−1:00:00", liveCountdownText(now.minusHours(1), now))
    }
}

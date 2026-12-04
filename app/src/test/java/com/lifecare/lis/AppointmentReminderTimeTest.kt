package com.lifecare.lis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class AppointmentReminderTimeTest {
    @Test fun reminderIsScheduledOneDayBeforeVisit() {
        val now = Instant.parse("2026-01-01T10:00:00Z")
        assertEquals(3600000L, reminderDelayMillis("2026-01-02T11:00:00Z", now))
    }
    @Test fun appointmentsLessThanOneDayAwayCannotScheduleDayBeforeReminder() {
        val now = Instant.parse("2026-01-01T10:00:00Z")
        assertNull(reminderDelayMillis("2026-01-02T09:00:00Z", now))
        assertNull(reminderDelayMillis("not-a-date", now))
    }
}

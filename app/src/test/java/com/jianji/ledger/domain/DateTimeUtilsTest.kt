package com.jianji.ledger.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class DateTimeUtilsTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test fun newRecordUsesSelectedDateAndCurrentClock() {
        val now = Instant.parse("2026-12-25T08:34:00Z") // 北京时间 16:34
        val t = DateTimeUtils.newRecordOccurredAt(LocalDate.of(2026, 11, 28), now, zone)
        assertEquals(LocalDate.of(2026, 11, 28), DateTimeUtils.localDateOf(t, zone))
        assertEquals(LocalTime.of(16, 34), Instant.ofEpochMilli(t).atZone(zone).toLocalTime())
    }

    @Test fun editingDateKeepsOriginalTime() {
        val original = LocalDateTime.of(2026, 12, 25, 8, 12).atZone(zone).toInstant().toEpochMilli()
        val updated = DateTimeUtils.replaceDateKeepingTime(original, LocalDate.of(2027, 1, 3), zone)
        assertEquals(
            LocalDateTime.of(2027, 1, 3, 8, 12),
            Instant.ofEpochMilli(updated).atZone(zone).toLocalDateTime()
        )
    }

    @Test fun datePickerMillisRoundTripsUtcDate() {
        val d = LocalDate.of(2026, 12, 25)
        assertEquals(
            d,
            DateTimeUtils.datePickerMillisToLocalDate(DateTimeUtils.localDateToDatePickerMillis(d))
        )
    }
}

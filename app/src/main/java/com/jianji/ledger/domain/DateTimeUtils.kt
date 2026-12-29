package com.jianji.ledger.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

object DateTimeUtils {
    /** 新记录：日期取所选日期，时间部分取当前时刻。 */
    fun newRecordOccurredAt(
        selectedDate: LocalDate,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val time = now.atZone(zone).toLocalTime()
        return selectedDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    /** 编辑日期：替换日期部分，保留原记录的时分秒。 */
    fun replaceDateKeepingTime(
        occurredAt: Long,
        newDate: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val time = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalTime()
        return newDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
    }

    fun localDateOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    fun yearMonthOf(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): YearMonth =
        YearMonth.from(localDateOf(epochMillis, zone))

    /** Material3 DatePicker 按 UTC 零点表示所选日期。 */
    fun datePickerMillisToLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

    /** Material3 DatePicker 按 UTC 零点表示所选日期。 */
    fun localDateToDatePickerMillis(date: LocalDate): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
}

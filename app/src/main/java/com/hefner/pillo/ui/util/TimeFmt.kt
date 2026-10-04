package com.hefner.pillo.ui.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Central time formatting honoring the user's 12/24-hour setting. */
object TimeFmt {

    fun pattern(clock24h: Boolean): String = if (clock24h) "HH:mm" else "h:mm a"

    private fun formatter(clock24h: Boolean): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern(clock24h))

    fun format(time: LocalTime, clock24h: Boolean): String = time.format(formatter(clock24h))

    fun format(millis: Long, clock24h: Boolean, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(formatter(clock24h))

    fun format(date: LocalDate, pattern: String = "EEE, MMM d"): String =
        date.format(DateTimeFormatter.ofPattern(pattern))
}

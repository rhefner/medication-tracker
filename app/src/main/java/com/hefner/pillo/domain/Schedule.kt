package com.hefner.pillo.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class ScheduleType { DAILY, WEEKLY, INTERVAL, PRN }

/**
 * Pure schedule model. No Android dependencies — unit testable on the JVM.
 *
 * An *occurrence* is one moment a dose is due, e.g. DAILY with times [08:00, 20:00]
 * fires twice a day. PRN (as-needed) medications have no scheduled occurrences.
 */
/** The window's walk bound (see [Schedule.recentOccurrences]). */
private const val MAX_RECENT_SLOTS = 64L

data class Schedule(
    val type: ScheduleType,
    val times: List<LocalTime> = emptyList(),
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val intervalDays: Int = 1,
    val anchor: LocalDate? = null,
) {
    private val step: Int get() = if (intervalDays < 1) 1 else intervalDays

    private fun hasTimes(): Boolean = times.isNotEmpty()

    /** DAILY/WEEKLY/INTERVAL with at least one time can have occurrences. PRN can not. */
    fun isActive(): Boolean = type != ScheduleType.PRN && hasTimes() && !isDormant()

    /** True when the schedule structurally can never fire (e.g. WEEKLY with no weekdays,
     *  INTERVAL whose anchor is still in the future). */
    private fun isDormant(): Boolean = when (type) {
        ScheduleType.WEEKLY -> daysOfWeek.isEmpty()
        ScheduleType.INTERVAL -> (anchor ?: LocalDate.now()).isAfter(LocalDate.now())
        else -> false
    }

    fun isOccurrenceDay(date: LocalDate): Boolean = when (type) {
        ScheduleType.PRN -> false
        ScheduleType.DAILY -> true
        ScheduleType.WEEKLY -> date.dayOfWeek in daysOfWeek
        ScheduleType.INTERVAL -> {
            val a = anchor ?: return false
            if (date.isBefore(a)) false
            else ChronoUnit.DAYS.between(a, date).rem(step) == 0L
        }
    }

    /** All occurrence moments on [date], sorted. Empty for PRN / non-occurrence days. */
    fun occurrencesOn(date: LocalDate): List<LocalDateTime> =
        if (!hasTimes() || !isOccurrenceDay(date)) emptyList()
        else times.sorted().map { LocalDateTime.of(date, it) }

    /**
     * Resolve a local date-time in [zone] to a real instant, DST-safe (iter18 R4):
     * - GAP (spring-forward): the local time doesn't exist; fire at the instant the
     *   clock jumps (start of the gap) so the dose is not an hour late.
     * - OVERLAP (fall-back, folded hour): pin to the EARLIER offset so the repeated
     *   local time resolves to the first wall-clock pass — deterministic, no skip.
     * Normal times pass through [LocalDateTime.atZone] untouched (UTC unchanged).
     */
    private fun resolve(ldt: LocalDateTime, zone: ZoneId): ZonedDateTime {
        val transition = zone.rules.getTransition(ldt)
        return when {
            transition != null && transition.isGap -> transition.instant.atZone(zone)
            transition != null && transition.isOverlap ->
                ldt.atZone(zone).withEarlierOffsetAtOverlap()
            else -> ldt.atZone(zone)
        }
    }

    /** Earliest occurrence moment strictly after [after], or null if the schedule is exhausted. */
    fun nextOccurrenceAfter(after: ZonedDateTime): ZonedDateTime? {
        if (!isActive()) return null
        var date = after.toLocalDate()
        val limit = if (type == ScheduleType.INTERVAL) step * 2L + 2L else 8L
        var guard = 0
        while (guard <= limit) {
            if (isOccurrenceDay(date)) {
                for (t in times.sorted()) {
                    val candidate = resolve(LocalDateTime.of(date, t), after.zone)
                    if (candidate.isAfter(after)) return candidate
                }
            }
            date = date.plusDays(1)
            guard++
        }
        return null
    }

    /**
     * ux37 issue 2: the slots of a schedule in (since, upTo] — the alarm's own slot
     * is `upTo`, so including it is what makes "Skip all" honest about the dose that
     * is actually ringing; a slot already logged is not excluded here, the CALLER
     * checks the log table for that — used by the alarm's
     * "Skip all" to enumerate the window it is actually responsible for. Bounded
     * walk (never more than [MAX_RECENT_SLOTS]) so an INTERVAL med with a long gap
     * can't make the alarm loop over months of dates.
     */
    fun recentOccurrences(upTo: ZonedDateTime, since: ZonedDateTime): List<ZonedDateTime> {
        if (!isActive()) return emptyList()
        val out = mutableListOf<ZonedDateTime>()
        // Walk the chain of occurrences backwards: `cursor` is one second after the
        // slot we already collected, so previousOccurrence walks the schedule back
        // one real slot each pass instead of returning the same slot forever.
        // `upTo` is INCLUSIVE, so the walk starts one second after it and the first
        // previousOccurrence lands on (or before) the ceiling slot itself.
        var cursor = upTo.plusSeconds(1)
        var steps = 0
        while (steps++ < MAX_RECENT_SLOTS) {
            val prev = previousOccurrence(cursor) ?: break
            if (prev < since) break
            out += prev
            cursor = prev.minusSeconds(1)
        }
        return out.distinctBy { it.toInstant().toEpochMilli() }.sortedBy { it.toInstant().toEpochMilli() }
    }

    fun previousOccurrence(at: ZonedDateTime): ZonedDateTime? {
        if (!isActive()) return null
        var date = at.toLocalDate()
        var guard = 0
        while (guard < 40) {
            if (isOccurrenceDay(date)) {
                for (t in times.sortedDescending()) {
                    val candidate = resolve(LocalDateTime.of(date, t), at.zone)
                    if (candidate.isBefore(at)) return candidate
                }
            }
            date = date.minusDays(1)
            guard++
        }
        return null
    }
}

/** Encoding helpers between Room entity columns and the pure [Schedule] model. */
object ScheduleCodec {

    fun decode(
        type: String,
        timesCsv: String,
        daysBits: Int,
        intervalDays: Int,
        anchorEpochDay: Long,
    ): Schedule {
        val times = timesCsv.split(',')
            .map { it.trim() }
            .filter { it.length >= 4 }
            .mapNotNull { runCatching { LocalTime.parse(it) }.getOrNull() }
            .distinct()
            .sorted()
        val days = (0..6).filter { (daysBits shr it) and 1 == 1 }
            .map { DayOfWeek.of(it + 1) }
            .toSet()
        val anchor = if (anchorEpochDay >= 0) LocalDate.ofEpochDay(anchorEpochDay) else null
        return Schedule(
            type = runCatching { ScheduleType.valueOf(type) }.getOrDefault(ScheduleType.DAILY),
            times = times,
            daysOfWeek = days,
            intervalDays = intervalDays,
            anchor = anchor,
        )
    }

    fun encodeDays(days: Set<DayOfWeek>): Int =
        if (days.isEmpty()) 0 else days.sumOf { 1 shl (it.value - 1) }

    fun encodeTimes(times: List<LocalTime>): String =
        times.sorted().distinct().joinToString(",") { it.toString() }

    fun encodeAnchor(date: LocalDate?): Long = date?.toEpochDay() ?: -1L

    fun atZone(ldt: LocalDateTime, zone: ZoneId): ZonedDateTime = ldt.atZone(zone)
}

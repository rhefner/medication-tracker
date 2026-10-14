package com.hefner.pillo.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One day's adherence summary: how many doses were scheduled vs. taken. */
data class DayAdherence(val date: LocalDate, val scheduled: Int, val taken: Int)

/**
 * Pure adherence math used by History/Home. Takes lists ordered newest-day first.
 */
object Adherence {

    /**
     * Current streak = consecutive days with ALL scheduled doses taken, counting back
     * from today (index 0). Rules:
     *  - days with scheduled == 0 (rest days) are skipped, they do not break the chain;
     *  - if TODAY is partially done (taken < scheduled) it is skipped, not a break —
     *    so the streak does not reset mid-morning while doses are still pending;
     *  - any earlier incomplete day breaks the chain.
     */
    fun currentStreak(daysDescending: List<DayAdherence>): Int {
        var streak = 0
        for ((index, day) in daysDescending.withIndex()) {
            if (day.scheduled == 0) continue
            if (index == 0 && day.taken < day.scheduled) continue
            if (day.taken >= day.scheduled) streak++ else break
        }
        return streak
    }

    /** Taken/scheduled over the window, rounded to nearest percent. No doses ⇒ -1 (UI shows an honest dash, not a fake 100%). */
    fun percent(days: List<DayAdherence>): Int {
        val scheduled = days.sumOf { it.scheduled }
        val taken = days.sumOf { it.taken }
        if (scheduled == 0) return NO_DOSES
        return Math.round((taken * 100.0) / scheduled).toInt().coerceAtMost(100)
    }

    /** ux44 (delight/usability): sentinel for "nothing was ever scheduled" — a real 100% is impossible at 0 doses. */
    const val NO_DOSES = -1

    /**
     * Builds the rolling window (newest first) from raw data: scheduled count comes from
     * each medication's schedule occurrences on the day, taken count from TAKEN logs
     * (scheduled doses only — PRN self-logs are excluded from the ratio).
     */
    fun windowDays(
        meds: List<Medication>,
        logs: List<DoseLog>,
        today: LocalDate,
        zone: ZoneId,
        window: Int = 30,
    ): List<DayAdherence> {
        val takenByDay = logs
            .filter { !it.prn && it.action == DoseAction.TAKEN && it.scheduledAt >= 0 }
            // ux37 issue 6: a manually back-dated dose is an honest History entry
            // but NOT streak credit — nothing reminded the user that day, so letting
            // a late memory complete a day would buy the streak with memory instead
            // of adherence (the same reason the calendar blocks past-day Take/Skip).
            // ux46: the same-day carve-out — a take recorded on the slot's OWN day
            // was reminded that day; it is a late take, not a memory, and counts.
            .filter { !it.manual || UxDecision.isSameDayLate(it.scheduledAt, it.actionAt, zone) }
            .groupBy {
                // Credit the dose to the day of its SCHEDULED slot, not when it was taken,
                // so a dose taken after midnight counts for the correct day.
                Instant.ofEpochMilli(it.scheduledAt).atZone(zone).toLocalDate()
            }
        return (0 until window).map { offset ->
            val date = today.minusDays(offset.toLong())
            var scheduled = 0
            for (m in meds) {
                if (!m.active) continue
                // Don't penalize days before the medication existed.
                if (m.createdAtEpochDay > 0 && date.toEpochDay() < m.createdAtEpochDay) continue
                scheduled += m.schedule.occurrencesOn(date).size
            }
            val taken = (takenByDay[date] ?: emptyList())
                .filter { log -> meds.any { it.id == log.medId } }
                .size
            DayAdherence(date, scheduled, taken.coerceIn(0, scheduled))
        }
    }
}

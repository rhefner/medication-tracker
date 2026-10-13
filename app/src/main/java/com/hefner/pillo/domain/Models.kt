package com.hefner.pillo.domain

/** Actions a user can take on a dose. */
enum class DoseAction { TAKEN, SKIPPED, SNOOZED, EXPIRED }

/**
 * ux37 issue 6: was a log written out of band? So the log can be honest without
 * letting a late memory buy a better score. One rule, shared by every consumer
 * (the streak math skips it, History labels it) — nothing is stored that could
 * contradict what the timestamps already say.
 */
object LogKinds {
    /** How far past its slot a scheduled log must be written to be back-dated. A
     *  minute of clock skew is not a back-fill; one full hour is. */
    const val BACKDATED_SLACK_MILLIS = 60L * 60_000L

    fun isBackdated(scheduledAt: Long, actionAt: Long, prn: Boolean): Boolean =
        !prn && scheduledAt > 0 && actionAt - scheduledAt > BACKDATED_SLACK_MILLIS
}

/** One recorded dose event (scheduled slot or PRN self-log). */
data class DoseLog(
    val id: Long,
    val medId: Long,
    val medName: String,
    /** Epoch millis of the scheduled slot; -1 for PRN logs. */
    val scheduledAt: Long,
    /** Epoch millis of when the action was recorded. */
    val actionAt: Long,
    val action: DoseAction,
    val prn: Boolean,
    /**
     * True when this row exists out of band — a past dose entered from History
     * after the slot passed (ux37 issue 6). Excluded from the streak; shown honestly.
     */
    val manual: Boolean = false,
)

/** Pure domain view of a medication (no Android/Room types). */
data class Medication(
    val id: Long,
    val name: String,
    val strength: String,
    val amount: String,
    val notes: String,
    val colorArgb: Long,
    val iconKey: String,
    val active: Boolean,
    val schedule: Schedule,
    val stockTrackingEnabled: Boolean,
    val stockCount: Int,
    val refillThreshold: Int,
    /** Epoch-day the medication was created; adherence windows start here. 0 = unknown. */
    val createdAtEpochDay: Long = 0L,
)

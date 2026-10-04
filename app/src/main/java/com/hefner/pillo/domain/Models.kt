package com.hefner.pillo.domain

/** Actions a user can take on a dose. */
enum class DoseAction { TAKEN, SKIPPED, SNOOZED, EXPIRED }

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

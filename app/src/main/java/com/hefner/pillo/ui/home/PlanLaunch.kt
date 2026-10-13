package com.hefner.pillo.ui.home

/**
 * ux38 issue 2 (c) (vs play-02): the alarm poster's "View N medications" counts a
 * window and then sends the user somewhere to read it. ux37's launch landed on plain
 * Home with no argument, so the poster's promise ended at the door: N was claimed but
 * nothing in the app pointed at the N.
 *
 * The slots ride on the intent as `EXTRA_PLAN_SLOTS`. Delivery has two shapes —
 * `onNewIntent` (warm app, the common case) and `onCreate` (cold start) — and the
 * screen's ViewModel only exists after the first composition, so a direct VM call from
 * the Activity would race it. This is a one-shot mailbox: the Activity hands the slots
 * over, Home takes them exactly once on its next composition. Nothing here is a second
 * source of truth — the slot set is transient UI intent, never persisted, and a tap
 * that navigates away clears it.
 */
object PlanLaunch {
    @Volatile
    private var pending: List<Long> = emptyList()
    private var pendingMeds: List<Long> = emptyList()

    /**
     * ux39 issue 1 (3): the day the poster's window belongs to, only when it is not
     * today. ux38 shipped `EXTRA_PLAN_DAY` written on every launch and read by nobody,
     * which is an argument the intent advertises and the app ignores — so either the
     * extra becomes a fact the landing surface states, or it goes away. It stays only
     * in the one case where a day label is information rather than noise.
     */
    @Volatile
    private var pendingDay: String? = null

    /** Called from the Activity with the slots (and meds) the poster enumerated. */
    @Synchronized
    fun offer(slots: List<Long>, meds: List<Long> = emptyList(), day: String? = null) {
        pending = slots.toList()
        pendingMeds = meds.toList()
        pendingDay = day
    }

    /** Read-once: the act of reading is the act of clearing, so a rebuild can't re-show it. */
    @Synchronized
    fun take(): Triple<List<Long>, List<Long>, String?> {
        val out = Triple(pending, pendingMeds, pendingDay)
        pending = emptyList()
        pendingMeds = emptyList()
        pendingDay = null
        return out
    }
}

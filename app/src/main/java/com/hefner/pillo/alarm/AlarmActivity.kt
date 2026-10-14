package com.hefner.pillo.alarm

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.TelephonyManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.verticalScroll
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.lifecycleScope
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.SettingsStore
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.theme.PilloTheme
import com.hefner.pillo.ui.theme.brandPosterInkMuted
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.panel
import com.hefner.pillo.ui.util.TimeFmt
import kotlinx.coroutines.launch

/**
 * Full-screen ringing alarm: keeps playing until the user takes, skips or snoozes.
 * Launches over the lock screen (showWhenLocked + turnScreenOn in the manifest).
 *
 * ux37 issue 2 (vs play-02): the poster now answers three questions, not one. The
 * next action (view the day's plan), the way out (Skip all / Reschedule), and an
 * elapsed line that stays true while the alarm rings. None of it changes what gets
 * logged — every control still writes an honest row, and "view" writes none.
 */
private const val TICK_EVERY_MILLIS = UxDecision.TICK_EVERY_MILLIS

/** The window the alarm owns — the same 30 minutes the expiry is armed for, so
 *  "Skip all" resolves exactly what the poster could still have reminded about. */
private val AlarmExpiryWindow = 30L * 60_000L
class AlarmActivity : ComponentActivity() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    private var medId: Long = -1L
    private var slotMillis: Long = 0L

    /** True once the user (or the auto-expiry) has resolved the dose. */
    @Volatile
    private var isResolved: Boolean = false

    /** ux38 issue 2 (e): the chip the user picked (epoch millis), or 0 for none. Drives
     *  the strip's single selection so one control cannot have two answers. */
    private var plannedReminderMillis by mutableStateOf(0L)

    /**
     * ux42 issue 2 (1) (vs play-02): the scheduler's own planned record, read alongside
     * the poster. `planned_<medId>` is what survives the ladder being rebuilt, so the
     * lit/unlit comparison has a durable anchor: the poster's frozen ladder says WHAT it
     * would arm now, this says WHAT WAS armed — and the lit chip is where they agree.
     */
    private var plannedRecordMillis by mutableStateOf(0L)

    private val expiryHandler = Handler(Looper.getMainLooper())
    private var expiryRunnable: Runnable? = null

    /** ux37 issue 2 (d): the poster's own 30s clock tick. */
    private val tickerHandler = Handler(Looper.getMainLooper())
    private var tickerRunnable: Runnable? = null

    private var med by mutableStateOf<Medication?>(null)
    /**
     * ux37 issue 2 (vs play-02): how many slots in this window are still unresolved,
     * so the poster can say honestly what "Skip all" will end. Recomputed lazily.
     */
    private var unresolvedSlots by mutableStateOf(1)
    /**
     * ux38 issue 2 (b): the OTHER meds sitting in this window, named in the poster's
     * caption so the "Skip all" promise is provable at the moment it is made. A bare
     * count claims a decision about meds the user cannot see; names are the honest
     * version of the same number.
     */
    private var unresolvedNames by mutableStateOf<List<String>>(emptyList())
    /**
     * ux37 issue 2: the alarm's own 30s tick — see the note on [AlarmScreen].
     */
    private var ticker by mutableStateOf(0)

    /**
     * ux40 issue 0 (1) (vs play-02): the poster's 'later' ladder, computed ONCE per
     * ticker pass instead of inside the composition. Before this the composable derived
     * `at = System.currentTimeMillis() + minutes * 60_000L` on every recomposition, so
     * the 30s tick slid each chip's armed epoch away from the value its own label
     * printed — after three ticks '5 min' promised 5 minutes from a clock 90 seconds
     * newer. The ladder is now a frozen value the ticker refreshes, so the label, the
     * epoch and the lit/unlit test all resolve to one decision (see
     * [com.hefner.pillo.domain.UxDecision.planLadder]).
     */
    private var planChips by mutableStateOf<List<UxDecision.PlanChip>>(emptyList())
    private var themeMode by mutableStateOf("system")
    private var dynamicColor by mutableStateOf(false)
    private var snoozeDefault by mutableStateOf(10)
    private var autoSnoozeInCall by mutableStateOf(true)
    private var clock24h by mutableStateOf(false)
    private var alarmSoundUri by mutableStateOf("")
    /**
     * ux40 issue 5 (3) (vs play-02): the poster's speaker chip is a control, so it owns
     * the state it shows. `true` = ringing (the default: a ringing poster sounds), and
     * tapping it stops/starts the same MediaPlayer `startRinging` owns.
     */
    private var soundOn by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        )
        medId = intent.getLongExtra(AlarmReceiver.EXTRA_MED_ID, -1L)
        slotMillis = intent.getLongExtra(AlarmReceiver.EXTRA_SLOT, System.currentTimeMillis())

        lifecycleScope.launch {
            val container = PilloApp.get()?.container ?: return@launch
            // Await persisted settings before reading them: without this a cold-start
            // alarm could ring with system sound/theme/12h defaults while the async
            // DataStore refresh was still in flight. refresh() is cheap and idempotent.
            runCatching { container.settings.refresh() }
            med = container.repository.getMed(medId)
            // ux42 issue 2 (2) (vs play-02): read the scheduler's planned record in on
            // arrival so the poster's first frame can already say which rung is lit —
            // the record outlives this activity's ladder, which starts empty.
            plannedRecordMillis = runCatching {
                container.scheduler.plannedReminders().firstOrNull { it.first == medId }?.second ?: 0L
            }.getOrDefault(0L)
            val snap = container.settings.snapshot
            snoozeDefault = snap.snoozeDefaultMinutes
            autoSnoozeInCall = snap.autoSnoozeInCall
            clock24h = snap.clock24h
            alarmSoundUri = snap.alarmSoundUri
            themeMode = snap.themeMode
            dynamicColor = snap.dynamicColor
            if (autoSnoozeInCall && isInCall()) {
                // Top Pillo complaint fixed: never block an ongoing phone call.
                doSnooze(snoozeDefault)
            }
            // ux37 issue 2 (b): prime the "N doses waiting" count once, at load, so
            // the poster is honest even before its first tick.
            if (!isResolved) refreshWindow()
        }

        // Auto-expire the alarm after 30 min: write an EXPIRED log and arm the NEXT
        // slot — the dose stops ringing entirely instead of re-snoozing forever.
        val expiry = Runnable {
            if (!isResolved) complete(DoseAction.EXPIRED, snoozeMinutes = null)
        }
        expiryRunnable = expiry
        expiryHandler.postDelayed(expiry, 30 * 60_000L)

        setContent {
            PilloTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
                AlarmScreen(
                    med = med,
                    slotMillis = slotMillis,
                    clock24h = clock24h,
                    snoozeDefault = snoozeDefault,
                    unresolvedCount = unresolvedSlots,
                    otherMedNames = unresolvedNames,
                    elapsedTick = ticker,
                    // ux40 issue 0 (1): the ladder the poster renders is the
                    // ladder the Activity armed — the composable no longer
                    // derives any epoch from a live clock.
                    planChips = planChips,
                    // ux38 issue 2 (d) (vs play-02): the 30-minute EXPIRED write was a
                    // silent event; the tick now makes it visible while it is still a
                    // choice the user can make.
                    minutesToExpiry = ((slotMillis + AlarmExpiryWindow - System.currentTimeMillis()) / 60_000L)
                        .coerceAtLeast(0L),
                    onTaken = { complete(DoseAction.TAKEN, snoozeMinutes = null) },
                    // ux37 issue 2 (vs play-02): 'Skip all' resolves EVERY slot still
                    // unresolved in the window, so one tap ends the whole alarm rather
                    // than leaving the next med ringing underneath.
                    onSkipAll = { skipAllUnresolved() },
                    // ux39 issue 0 (vs play-02): ux38 left `onReschedule` wired to the
                    // SNOOZED write while every visible control routed to the
                    // reminder-only verb, so the poster carried a dead third answer its
                    // own caption had to disclaim. It is gone: one reminder verb, and
                    // the log that was its only writer moves to a labelled control
                    // below.
                    onPlanReminder = { atMillis -> planReminder(atMillis) },
                    // ux39 issue 0 (2) (vs play-02): the SNOOZED row now has a control
                    // that states what it writes. play-02's poster is one card with
                    // honest controls, and a snooze that logs is honest about logging.
                    onSnoozeNow = { minutes -> snoozeAndLog(minutes) },
                    rescheduleSlotMillis = plannedReminderMillis,
                    // ux42 issue 2 (1) (vs play-02): the scheduler's planned record —
                    // not a second in-memory copy. The lit rung compares it against the
                    // ladder's frozen value, so the poster still knows which control it
                    // armed even after the ladder has been rebuilt by a tick.
                    plannedSlotMillis = plannedRecordMillis,
                    onViewMedications = { openDayPlan() },
                            // ux40 issue 5 (3): the speaker chip's handler. Same effect as
                            // Settings' preview (play / stop the chosen alarm sound) and
                            // the same `stopRinging` semantics the poster already owns.
                            onToggleSound = { on -> applySoundOn(on) },
                            soundOn = soundOn,
                        )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        startRinging()
        // ux37 issue 2 (d) (vs HomeViewModel's tick): the poster's "Due N min ago"
        // line and its headline branch were computed ONCE, so a ringing alarm showed
        // a clock that quietly froze — the same honesty bug Home fixed with its own
        // 30s tick. Reuse that mechanism here instead of inventing a second one.
        startTicker()
    }

    private fun startTicker() {
        stopTicker()
        tickerRunnable = Runnable {
            if (isResolved) return@Runnable
            ticker += 1
            // ux43 issue 4 (vs play-02): the tick refreshes COPY only — elapsed line,
            // headline branch, the honest "N waiting" count, and the scheduler's planned
            // record. The LADDER is built once per ringing session (see below) because
            // ux42's lit test is an equality against the epoch that was armed, and a
            // ladder rebuilt off `currentTimeMillis()` re-stamps every chip's `at` one
            // tick after the tap — so the chip the user answered silently read unlit.
            // play-02's rule, restated: the poster may age its language, it may not age
            // its own answer. (ux40's "one decision per tick" note described the old
            // drift; the seam moved exactly as ux41 moved sheetPlan's.)
            // The tick refreshes the elapsed clock and the honest "N waiting"
            // count (a user may have resolved something from a notification).
            lifecycleScope.launch { refreshWindow() }
            tickerHandler.postDelayed(tickerRunnable!!, TICK_EVERY_MILLIS)
        }
        tickerHandler.postDelayed(tickerRunnable!!, TICK_EVERY_MILLIS)
        // ux43 issue 4: the ONE ladder build per ringing session, off one clock reading.
        planChips = UxDecision.planLadder(SettingsStore.SNOOZE_OPTIONS, snoozeDefault, System.currentTimeMillis())
    }

    private fun stopTicker() {
        tickerRunnable?.let { tickerHandler.removeCallbacks(it) }
        tickerRunnable = null
    }

    /** The pairs enumerated by the last refresh of [unresolvedSlotsToday]. */
    private var unresolvedWindow: List<Pair<Long, Long>> = emptyList()

    /** Recompute the window once and publish it to the poster (count only, no UI). */
    private suspend fun refreshWindow() {
        val window = unresolvedSlotsToday()
        unresolvedWindow = window
        unresolvedSlots = window.size
        // ux42 issue 2 (2) (vs play-02): the poster's lit rung reads the scheduler's
        // planned record, so the ticker keeps it honest — a decision made from a
        // notification between ticks must not leave the ladder lit for a plan that no
        // longer exists. It is a read of prefs, not an alarm or a clock.
        runCatching {
            val container = PilloApp.get()?.container
            if (container != null) {
                plannedRecordMillis = container.scheduler.plannedReminders()
                    .firstOrNull { it.first == medId }?.second ?: 0L
            }
        }
        // Distinct med names beyond the one already on screen. The ringing med is
        // named by the poster's headline, so repeating it in the caption would read
        // like a second dose of the same thing.
        val self = med?.name
        unresolvedNames = window.mapNotNull { (id, _) ->
            runCatching { PilloApp.get()?.container?.repository?.getMed(id)?.name }.getOrNull()
        }.distinct().filter { it != self }
    }

    /**
     * ux37 issue 2 (b): the (medId, slot) pairs the poster is still responsible for —
     * every active med's scheduled slots inside its own 30-minute expiry window that
     * still have no log row. Counted off the log table, so a slot already resolved
     * (in-app, from a notification, or by an earlier ring) is never touched twice.
     */
    private suspend fun unresolvedSlotsToday(): List<Pair<Long, Long>> {
        val container = PilloApp.get()?.container ?: return listOf(medId to slotMillis)
        val zone = java.time.ZoneId.systemDefault()
        val since = java.time.Instant.ofEpochMilli(slotMillis - AlarmExpiryWindow).atZone(zone)
        val ceiling = java.time.Instant.ofEpochMilli(slotMillis).atZone(zone)
        val out = mutableListOf<Pair<Long, Long>>()
        for (m in container.repository.getAllMeds()) {
            if (!m.active) continue
            if (!m.schedule.isActive()) continue
            for (slot in m.schedule.recentOccurrences(ceiling, since)) {
                val millis = slot.toInstant().toEpochMilli()
                if (millis < slotMillis - AlarmExpiryWindow || millis > slotMillis) continue
                if (container.repository.findLog(m.id, millis) == null) out += m.id to millis
            }
        }
        unresolvedWindow = if (out.isEmpty()) listOf(medId to slotMillis) else out
        return unresolvedWindow
    }


    /**
     * ux37 issue 2 (b): "Skip all" — resolves each unresolved slot with an honest
     * SKIPPED log and tears the reminder down, then finishes. Adherence stays honest
     * because every skipped slot gets its own row, exactly like the single Skip did.
     */
    private fun skipAllUnresolved() {
        if (isResolved) return
        val container = PilloApp.get()?.container
        isResolved = true
        expiryRunnable?.let { expiryHandler.removeCallbacks(it) }
        stopRinging()
        AlarmNotifier.cancel(this, medId)
        if (container == null) {
            finish()
            return
        }
        lifecycleScope.launch {
            // ux37 issue 2 (b): every unresolved slot gets its OWN honest SKIPPED row
            // — the very row a single Skip used to write — plus its reminder torn
            // down, so "Skip all" ends the whole alarm without inventing a coarser
            // log shape. Slots already resolved elsewhere are skipped over.
            var skipped = 0
            // Enumerate once more inside the same scope: the user may have resolved
            // something from a notification between the last tick and this tap.
            for ((id, millis) in unresolvedSlotsToday()) {
                val m = container.repository.getMed(id) ?: continue
                container.repository.logDose(m, millis, DoseAction.SKIPPED)
                container.scheduler.cancel(id, m.schedule)
                AlarmNotifier.cancel(this@AlarmActivity, id)
                skipped++
            }
            // ux38 issue 2 (a) (vs play-02): the caption now has to be true. ux37's
            // enumeration resolved every OTHER med's chain, but the med that is
            // actually ringing armed an SNOOZE re-fire for its own slot (onStop's
            // 2-minute re-fire, or a user's earlier snooze), and `cancel(id, schedule)`
            // only rebuilds FORWARD candidates from the schedule — the slot that
            // already passed is not in that set. Cancelling it explicitly is what
            // makes "no more reminders" provable rather than a promise.
            // ux38 issue 2 (a) (vs play-02): two things have to die for the caption to
            // be true. (1) cancelRinging tears down the SNOOZE re-fire armed for this
            // very slot (forward-looking `cancel` is blind to a slot already passed);
            // (2) the med's own MAIN chain must go too, or the NEXT scheduled slot
            // rings behind the promise. Both, then finish.
            med?.let { m ->
                container.scheduler.cancel(medId, m.schedule)
                container.scheduler.cancelRinging(medId, slotMillis)
                // ux40 issue 2 (1) (vs play-01/04): `cancelRinging` removes intents and
                // armed pairs, NOT the plan key, so the ringing med's own plan record
                // used to survive "Skip all" and keep the widget's "reminds" claim alive
                // for a med whose whole window just got skipped. Third caller, same owner.
                container.scheduler.clearPlanned(medId)
            }
            // ux38 issue 4 (2) (vs play-01/04): a metric always ships its action, and
            // the home-screen widget is that metric. logDose already repaints it; a
            // Skip-all never goes through logDose's widget hook for THIS process, so
            // without this the widget reads "due 8:00 AM" for up to 30 minutes after
            // the user already resolved that dose.
            com.hefner.pillo.ui.widget.refreshNextDoseWidgets(applicationContext)
            finish()
        }
    }

    /**
     * ux37 issue 2 (a): the poster's next action. Opens the app on the day's plan and
     * ends the alarm WITHOUT logging anything — a user going to look is not a dose
     * decision, so writing a log row here would be a lie. The ring stops (so nothing
     * keeps firing while they read) and the 30-minute expiry is still armed, so the
     * dose is not silently abandoned.
     */
    /**
     * ux38 issue 2 (e) (vs play-02): one control path for "later". play-02's poster
     * resolves the moment as one card with two controls; ux37's had an outlined
     * 'Reschedule' button that opened a sheet AND a chip strip that wrote a different
     * thing. Both now call this. It plans a reminder through the only writer
     * (AlarmScheduler.schedule) and resolves nothing: the dose row stays unwritten, so
     * "Pick a time later - logs nothing, reminds then" is exactly what happens.
     */
    private fun planReminder(atMillis: Long) {
        // ux38 issue 2 (e): the poster's own selection state (which chip is lit) is set
        // first so a dismissed poster can never re-light a chip it no longer shows.
        plannedReminderMillis = atMillis
        // ux39 issue 3 (2) (vs play-01/04): the widget IS this verb's metric — "next
        // dose" — and ux38 repainted it BEFORE the write, so the redraw carried the
        // pre-plan schedule and the claim was one beat stale. logDose's own hook (see
        // complete()) repaints AFTER the decision commits; the plan does the same.
        val m = med
        val container = PilloApp.get()?.container
        if (m != null && container != null) {
            // ux38 issue 2 (e): atMillis == 0 means re-tapping the lit chip — clear the
            // plan and let the schedule's own next occurrence stand.
            runCatching {
                container.scheduler.planReminder(medId, m.schedule, slotMillis, atMillis)
            }
            // ux39 issue 3 (1) (vs play-02): clearing the plan is not "disarm the med".
            // `cancel` tears the whole chain down and rebuilds nothing, so a re-tapped
            // chip stopped the poster AND killed tomorrow's reminder. complete()
            // resolves a cleared decision with scheduleNext — so does this.
            if (atMillis <= 0L) {
                runCatching {
                    container.scheduler.scheduleNext(medId, m.schedule, java.time.ZonedDateTime.now())
                }
                // ux40 issue 2 (1) (vs play-01/04): one owner, three callers. A plan
                // cleared by a re-tap must not survive as the widget's "reminds" line —
                // `planReminder`'s own early-return covers the stale tap, this covers
                // the deliberate one, and both route through `clearPlanned`.
                runCatching { container.scheduler.clearPlanned(medId) }
            }
            // ux42 issue 2 (2) (vs play-02): read the record back through the scheduler's
            // own accessor. If the write was rejected as stale, the record is what the
            // poster should be lit against — not what the tap thought it armed. A clear
            // path leaves 0, which is every chip unlit.
            plannedRecordMillis = runCatching {
                container.scheduler.plannedReminders().firstOrNull { it.first == medId }?.second ?: 0L
            }.getOrDefault(0L)
            if (atMillis <= 0L) plannedRecordMillis = 0L
            // ux39 issue 3 (2): the repaint now rides AFTER the scheduler write, so the
            // number it shows is the plan the user just made, not the plan they left.
            com.hefner.pillo.ui.widget.refreshNextDoseWidgets(applicationContext)
        }
        // The ringing stops because the poster's job is done; the slot's own expiry
        // timer is cancelled so the planned reminder is what rings.
        isResolved = true
        stopRinging()
        AlarmNotifier.cancel(this@AlarmActivity, medId)
        finish()
    }

    private fun openDayPlan() {
        if (isResolved) {
            runCatching { startActivity(planIntent()) }
            return
        }
        isResolved = true
        stopRinging()
        AlarmNotifier.cancel(this, medId)
        runCatching { startActivity(planIntent()) }
        finish()
    }

    /**
     * ux38 issue 2 (c) (vs play-02): "View N medications" used to land on plain Home,
     * which is not the window it sent the user to read. The day and the unresolved
     * slots ride along as extras, and Home's `onNewIntent` reads them to select that
     * day and surface exactly those rows — the poster's promise is kept by the app.
     */
    /**
     * ux40 issue 4 (2) / issue 6 (2) (vs play-05): "View N medications" puts a day marker
     * on Home when the poster's window belongs to another date. ux39's rule was "the slot
     * is not today"; this extends it honestly to "the WINDOW crosses today", which is
     * what the enumeration actually straddles — a 23:45 slot with a 30-minute window
     * reaches across midnight, so the pairs the poster counted live on two dates and
     * calling them today's would be the lie. Pure so PlanDayHandoffTest can assert it.
     */
    private fun shouldSend(slotMillis: Long, today: java.time.LocalDate, windowMillis: Long): Boolean =
        UxDecision.windowCrossesDay(slotMillis, windowMillis, java.time.ZoneId.systemDefault()) ||
            java.time.Instant.ofEpochMilli(slotMillis).atZone(java.time.ZoneId.systemDefault())
                .toLocalDate() != today

    private fun planIntent(): android.content.Intent =
        android.content.Intent(this, com.hefner.pillo.ui.PilloMainActivity::class.java).apply {
            addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
            // ux39 issue 1 (3) (vs play-02): the day this window belongs to, only when
            // the marker is information rather than noise — see [shouldSend].
            if (shouldSend(slotMillis, java.time.LocalDate.now(), AlarmExpiryWindow)) {
                putExtra(
                    EXTRA_PLAN_DAY,
                    java.time.Instant.ofEpochMilli(slotMillis).atZone(java.time.ZoneId.systemDefault())
                        .toLocalDate().toString(),
                )
            }
            putExtra(EXTRA_PLAN_SLOTS, unresolvedWindow.map { it.second }.distinct().toLongArray())
            // ux38 issue 2 (c): the meds behind those slots, so the callout names
            // them instead of reciting the poster's number back at the user.
            putExtra(EXTRA_PLAN_MEDS, unresolvedWindow.map { it.first }.distinct().toLongArray())
        }
    companion object {
        /**
         * ux38 issue 2 (c): the window the poster sent the user to.
         *
         * ux39 issue 1 (3): ux38 wrote the day on EVERY launch and nobody read it, so
         * the intent advertised an argument that did nothing. The poster's window is
         * always today (the ringing slot plus its own 30-minute window), so the extra
         * now rides only when the slot is genuinely not today; `PilloMainActivity`
         * reads it and says so on the callout, which is what makes it a fact rather
         * than an unused literal.
         */
        const val EXTRA_PLAN_DAY = "plan_day"
        const val EXTRA_PLAN_SLOTS = "plan_slots"
        const val EXTRA_PLAN_MEDS = "plan_meds"
    }


    override fun onStop() {
        // Background apps can't play alarm audio reliably, so stop ringing here, but
        // re-fire the ring in 2 minutes while the dose is unresolved. Without this,
        // pressing Home silently killed the alarm and the dose would expire unfired.
        if (!isResolved) {
            val container = PilloApp.get()?.container
            if (container != null && medId > 0) {
                container.scheduler.scheduleSnooze(
                    medId,
                    slotMillis,
                    System.currentTimeMillis() + 2 * 60_000L,
                )
            }
        }
        stopRinging()
        // ux37 issue 2 (d): a backgrounded alarm must not keep ticking a label
        // nobody can see (the 2-minute re-fire re-arms it on the next onStart).
        stopTicker()
        super.onStop()
    }

    override fun onDestroy() {
        expiryRunnable?.let { expiryHandler.removeCallbacks(it) }
        expiryRunnable = null
        stopTicker()
        stopRinging()
        super.onDestroy()
    }

    private fun complete(action: DoseAction, snoozeMinutes: Int?) {
        val container = PilloApp.get()?.container
        if (isResolved) return
        isResolved = true
        expiryRunnable?.let { expiryHandler.removeCallbacks(it) }
        stopRinging()
        AlarmNotifier.cancel(this, medId)
        if (container != null) {
            val m = med
            lifecycleScope.launch {
                // Every path writes an honest log row: TAKEN/SKIPPED as the action,
                // SNOOZED for a re-fire, EXPIRED for the 30-min cap. findLog() checks
                // medId+slot regardless of action, so a logged snooze/expiry stops
                // later re-fires from re-notifying.
                if (m != null) {
                    container.repository.logDose(m, slotMillis, action)
                    // ux40 issue 2 (1) (vs play-01/04): a terminal decision settles the
                    // plan too. Until now `planned_<medId>` survived every decision and
                    // `NextDoseCalc` kept printing "reminds 3:17" for an alarm that would
                    // never fire. The decision is what clears the claim.
                    if (action != DoseAction.SNOOZED) {
                        runCatching { container.scheduler.clearPlanned(medId) }
                    }
                    // ux38 issue 4 (2) (vs play-01/04): logDose repaints the widget for
                    // the log write; a SNOOZED re-fire is a different next-dose and is
                    // armed after that hook runs, so the repaint would read the old
                    // slot. Re-paint once the decision is fully committed.
                    com.hefner.pillo.ui.widget.refreshNextDoseWidgets(applicationContext)
                    if (snoozeMinutes == null) {
                        // ux44 issue 1 (usability, sev5): the terminal decision settles
                        // the FUTURE too, not only the plan. Before this the armed-fire
                        // record survived every decision that armed nothing for
                        // tomorrow, so Home kept printing "Next alarm / Due in ..." for
                        // a chain the user had just ended.
                        if (!container.scheduler.scheduleNext(
                                medId, m.schedule, java.time.ZonedDateTime.now()
                            )
                        ) {
                            container.scheduler.clearNextFire(medId)
                        }
                    } else {
                        container.scheduler.scheduleSnooze(
                            medId, slotMillis,
                            System.currentTimeMillis() + snoozeMinutes * 60_000L,
                        )
                    }
                }
                finish()
            }
        } else {
            finish()
        }
    }

    /**
     * ux39 issue 0 (2) (vs play-02): the SNOOZED log's only writer, restored behind a
     * control that says so. play-02's poster owns one moment and two honest controls;
     * ux38's poster owned the SNOOZED row as a dead callback no control could reach,
     * which made History's 'Snoozed' status reachable only from the in-call
     * auto-snooze. Here the row exists for a deliberate tap and the caption says it.
     */
    private fun snoozeAndLog(minutes: Int) {
        complete(DoseAction.SNOOZED, snoozeMinutes = minutes)
    }

    private fun doSnooze(minutes: Int) {
        complete(DoseAction.SNOOZED, snoozeMinutes = minutes)
    }

    /**
     * ux40 issue 5 (3) (vs play-02): the poster's speaker chip is a CONTROL. `on` stops
     * or starts the very MediaPlayer `startRinging`/`stopRinging` own — the same effect
     * Settings' preview achieves with its own Ringtone handle, reached here through the
     * poster's existing audio path rather than a second player.
     */
    private fun applySoundOn(on: Boolean) {
        soundOn = on
        if (on) {
            // A resolved poster does not restart audio; a ringing one does.
            if (!isResolved) startRinging()
        } else {
            stopRinging()
        }
    }

    private fun startRinging() {
        runCatching {
            val custom = alarmSoundUri.takeIf { it.isNotBlank() }?.let { u ->
                runCatching { Uri.parse(u) }.getOrNull()
            }
            val uri = custom
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            player = MediaPlayer().apply {
                setDataSource(this@AlarmActivity, uri)
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                isLooping = true
                prepare()
                start()
            }
        }
        runCatching {
            vibrator = obtainVibrator()
            val timings = longArrayOf(0, 600, 500)
            val amplitudes = intArrayOf(0, 255, 0)
            vibrator?.vibrate(VibrationEffect.createWaveform(timings, amplitudes, 0))
        }
    }

    private fun obtainVibrator(): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(VibratorManager::class.java))?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? Vibrator
        }

    private fun stopRinging() {
        runCatching { player?.stop(); player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    @Suppress("DEPRECATION")
    // NOTE: READ_PHONE_STATE was removed (iter15): since API 31 TelephonyManager.callState
    // requires a privileged permission, so this throws SecurityException -> getOrDefault
    // yields false and auto-snooze degrades to a no-op on modern Android instead of
    // requesting a sensitive permission that could never work.
    private fun isInCall(): Boolean = runCatching {
        val tm = getSystemService(TelephonyManager::class.java) ?: return false
        tm.callState == TelephonyManager.CALL_STATE_OFFHOOK ||
            tm.callState == TelephonyManager.CALL_STATE_RINGING
    }.getOrDefault(false)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmScreen(
    med: Medication?,
    slotMillis: Long,
    clock24h: Boolean,
    snoozeDefault: Int,
    unresolvedCount: Int,
    otherMedNames: List<String>,
    elapsedTick: Int,
    /**
     * ux40 issue 0 (1) (vs play-02): the poster's 'later' ladder, built ONCE per ticker
     * pass by the Activity. Each chip carries the epoch its tap arms, so the printed
     * label and the armed value are one decision rather than two derivations of a live
     * clock. Passing `0` for an epoch is not valid: an empty list means "not laddered
     * yet", and the strip renders nothing rather than a live-computed promise.
     */
    planChips: List<UxDecision.PlanChip>,
    minutesToExpiry: Long,
    onTaken: () -> Unit,
    onSkipAll: () -> Unit,
    onPlanReminder: (Long) -> Unit,
    // ux39 issue 0 (2): the SNOOZED write's only route. `snoozeDefault` above is the
    // one copy of Settings' persisted choice the poster reads; no second parameter.
    onSnoozeNow: (Int) -> Unit,
    /**
     * The ladder's own frozen decision (what this pass armed) — the value the lit test
     * compares, not the scheduler record and not the wall clock (ux42 issue 2 (2)).
     */
    rescheduleSlotMillis: Long,
    /**
     * What the scheduler has on record as planned (`planned_<medId>`), or 0. The lit
     * rung is `rescheduleSlotMillis == plannedSlotMillis` — two stored epochs compared,
     * so the answer cannot age while the plan lives (ux42 issue 2 (1)).
     */
    plannedSlotMillis: Long,
    onViewMedications: () -> Unit,
    // ux40 issue 5 (3) (vs play-02): the speaker chip is a CONTROL, not an indicator —
    // same handler semantics as Settings' preview (play the sound / stop it).
    onToggleSound: (Boolean) -> Unit,
    soundOn: Boolean,
) {
    val time = TimeFmt.format(slotMillis, clock24h)
    // ux37 issue 2 (d) (vs ux28 C1b): this line used to be computed ONCE, so while
    // the alarm rang the clock lied — "Due 1 min ago" held forever. The Activity now
    // ticks (TICK_EVERY_MILLIS) and passes new state down, so recomposition happens
    // and overdueMin is genuinely elapsed time. Read as: how far past the SLOT are we.
    val overdueMin = ((System.currentTimeMillis() - slotMillis) / 60_000L).coerceAtLeast(0L)
    var showReschedule by remember { mutableStateOf(false) }
    val dueLabel = UxDecision.posterDueLabel(overdueMin)
    // ux42 issue 3 (1) (vs play-02): the poster's announcement is keyed on the MINUTE
    // VALUE, not the tick. The 30s handler recomposes the poster about twice a minute;
    // announcing per recomposition would be the loop's own "loud about nothing" failure,
    // so the sentence is rebuilt only when the counter the reader is being told about
    // actually moves. `remember` keyed on nothing: the first frame states the current
    // sentence once (a reader who arrives must know what the poster says), and after
    // that only a changed minute reaches them.
    // ux43 issue 0 (vs play-02): the sentence is UxDecision's now, and it names the
    // SCHEDULED TIME the poster also renders. Before this an arrive-and-hear reader got
    // "Aspirin is waiting - Due 5 min ago" while the screen showed a 30sp clock the
    // sentence never spoke; the visual and the announcement disagreed about what the
    // poster was showing. One function, both surfaces' copy.
    val announceSentence = UxDecision.posterAnnouncement(
        medName = med?.name ?: "Your dose",
        timeLabel = time,
        overdueMin = overdueMin,
    )
    // UxDecision.announceOn's rule as composed: rewrite the sentence only when it moved,
    // so a recomposition that changes nothing stays silent and the frame that crosses
    // into "5 min ago" is the one that speaks.
    val announced = remember { mutableStateOf<Pair<String?, Boolean>?>(null) }
    val nextAnnounce = UxDecision.announceOn(announced.value?.first, announceSentence)
    // ux43 issue 0: the caller publishes on `second` ALONE. ux42's rule could not flag
    // the first read (previous != null was baked into `changed`), so both consumers had
    // to fold the null case back in with an OR; here `current != previous` is the whole
    // rule, a reader who arrives is legitimately told, and an equal read stays silent.
    if (nextAnnounce.second) announced.value = nextAnnounce
    val announceText = announced.value?.first ?: nextAnnounce.first
    // ux33 F2 (vs play-02): poster treatment — full-bleed royal-blue gradient,
    // huge UPPERCASE headline with one yellow-emphasis word, pale circular speaker
    // chip, and a rounded (24dp) off-white action dock. These colors are
    // DELIBERATELY constant (audited decorative): the alarm must read as a poster
    // in both themes — dark-blue gradient + white text keeps contrast in light
    // theme, and the off-white dock carries dark ink, so nothing scheme-dependent
    // rides on them. ux35 F0: the ramp now comes from the shared brand tokens.
    val brand = pilloBrand()
    // ux42 issue 4 (vs play-02): the two stops come from the brand's own poster ramp
    // instead of being derived here from `navy`. Dark's ramp now climbs instead of
    // starting from the canvas, so the gradient is visible on a dark theme — play-02's
    // poster is legible because it rises while you read it, and the urgency it shows
    // is the urgency this screen IS. Chrome (inks/wash) unchanged.
    val posterTop = brand.posterRampTop
    val posterBottom = brand.posterRampBottom
    val posterInk = Color(0xFFFFFFFF)
    val posterAccent = brand.yellow
    val dockBase = Color(0xFFF7F3EA)
    val dockInk = Color(0xFF14213D)
    // ux40 issue 5 (3) (vs play-02): the poster's audited-decorative set is ONE place,
    // four numbers, on the poster's own ramp — `posterDim` is what a resting chip/wash
    // wears (was `Color(0xFFE3E9FB)`), `posterWash` is the translucent pill fill (was
    // `Color.White.copy(alpha = 0.16f)`), `posterMute` is the icon-that-leads-the-label
    // tint (was `posterInk.copy(alpha = 0.8f)`), `posterOnInk` is dark ink worn ON the
    // gradient (was `0xFF14213D` used as the chip's unlit contentColor). Nothing here
    // reads off the color scheme, so the poster stays a poster in both themes; what
    // changed is that there is no longer a literal per call site to drift apart.
    val posterDim = Color(0xFFE3E9FB)
    val posterWash = Color.White.copy(alpha = 0.16f)
    // ux43 issue 3 (vs play-02): the muted poster ink is the brand's token now, not an
    // alpha. White-at-0.8 measured BELOW plain white over the same colour, so the rung
    // that led the label's icon was quietly the least legible thing on the poster.
    // ux43 issue 3 (vs play-02): the muted rung is the poster's own ink now. The old
    // white-at-0.8 measured BELOW plain white over the same colour, so the least legible
    // ink on the poster was the one that led the label's icon.
    val posterMute = brandPosterInkMuted()
    val posterOnInk = dockInk
    val headline = if (overdueMin >= 1) "YOUR DOSE IS " to "WAITING" else "TIME TO TAKE YOUR " to "MEDS"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(posterTop, posterBottom))),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Identity block (scrolls; weight(1f) so it can never crowd the dock).
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
            ) {
                // ux40 issue 5 (3) (vs play-02): play-02's speaker chip is a CONTROL, not
                // an indicator — it sits in the poster's corner, apart from the text, the
                // way a button does. It now taps: same semantics as Settings' preview
                // (play the alarm sound / stop it), so the poster's sound is answerable
                // without leaving the screen. ux33 F2's "audited decorative" claim stays
                // true for the poster's CHROME (gradient + inks, audited constant); this
                // chip is no longer chrome, so it states its own state for a reader.
                // 48dp floor per ux40 issue 1 (3) — one floor, everywhere.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // ux37 issue 2 (a) + ux39: the honest status word (RINGING / STILL
                    // WAITING) is a caption about the moment, not an affordance.
                    Text(
                        text = if (overdueMin >= 1) "STILL WAITING" else "RINGING",
                        color = posterAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        onClick = { onToggleSound(!soundOn) },
                        shape = CircleShape,
                        color = posterWash,
                        contentColor = posterInk,
                        modifier = Modifier.semantics {
                            contentDescription =
                                if (soundOn) "Alarm sound on - tap to stop"
                                else "Alarm sound off - tap to play"
                        },
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (soundOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                                contentDescription = null,
                                tint = posterInk,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                // ux40 issue 5 (2) (vs play-02): play-02's loudest thing is the WORD, and
                // it is TWO lines with a step — a small uppercase lead-in over a much
                // bigger emphasis line. Ours was one 34sp line with the TIME at 44sp,
                // which made the poster loud about a clock. Now: lead-in 20sp uppercase,
                // emphasis 60sp Black, and the scheduled time sits below as the detail.
                //
                // ux42 issue 3 (1) (vs play-02): the headline and the elapsed line are
                // ONE container with ONE sentence, announced when the value it names
                // changes and silent when it does not. play-02's poster is the one screen
                // whose whole job is changing over time; a reader that is told it once has
                // not been told it is ringing. The sentence is UxDecision's, so the copy
                // and the announcement cannot disagree.
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics {
                        contentDescription = announceText
                        // ux42 issue 3 (1): mode comes from UxDecision, not from the
                        // screen's preference (LIVE_REGION_ASSERTIVE is the ring's case).
                        liveRegion = if (UxDecision.posterLiveRegionAssertive() ==
                            UxDecision.LIVE_REGION_ASSERTIVE
                        ) LiveRegionMode.Assertive else LiveRegionMode.Polite
                    },
                ) {
                    Text(
                        text = headline.first.trim().uppercase(),
                        color = posterInk,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = headline.second.uppercase(),
                        color = posterInk,
                        fontSize = 60.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(24.dp))
                Text(
                    med?.name ?: "Medication",
                    color = posterInk,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (med != null && (med.strength.isNotBlank() || med.amount.isNotBlank())) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        listOf(med.strength, med.amount).filter { it.isNotBlank() }.joinToString(" · "),
                        color = posterMute,
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    time,
                    color = posterMute,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    dueLabel,
                    color = posterMute,
                    fontSize = 14.sp,
                )
                // ux37 issue 2 (a) (vs play-02): the poster's next action. Pillo puts
                // an eye + 'View medications' + chevron pill under the headline; it
                // opens the day's plan and ends the ring WITHOUT logging, because
                // looking is not a dose decision.
                Spacer(Modifier.height(20.dp))
                Surface(
                    onClick = onViewMedications,
                    shape = CircleShape,
                    // ux40 issue 5 (3): the pill fill is the poster's own wash token now,
                    // not a literal alpha written into a fourth call site.
                    color = posterWash,
                    contentColor = posterInk,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Default.Visibility,
                            contentDescription = null,
                            tint = posterInk,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            if (unresolvedCount > 1) "View ${unresolvedCount} medications"
                            else "View medications",
                            color = posterInk,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = posterMute,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            // ux33 F2/F4 + ux29 D1 unchanged in structure: the dock stays pinned,
            // 24dp, inset from the navbar/IME (ux37 issue 2 (c) keeps the 56dp pin
            // explicitly). ux37 issue 2 (b) renames the exits to what they resolve:
            // 'Skip all' ends EVERY unresolved slot in the window (each with its own
            // honest SKIPPED row) and 'Reschedule' is the explicit time sheet, so a
            // user is never offered a single-dose Skip that leaves the next med
            // ringing behind the poster.
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 12.dp),
                // ux36 issue 6 (vs play-03): the dock radius is a LADDER rung, not a
                // literal. ux38 named it `large`, which is the word the CARD rung also
                // answers to — ux39 issue 4: it asks for `shapes.panel` (24dp), so an
                // edit moves the poster's dock with the panels and not the cards.
                shape = MaterialTheme.shapes.panel,
                color = dockBase,
                contentColor = dockInk,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // ux38 issue 2 (e) + ux40 issue 5 (1) (vs play-02): play-02's dock is
                    // ONE wide filled action and exactly TWO circular icon controls with
                    // their labels UNDER them — not three labelled buttons in a row. The
                    // three LOGIC paths are exactly what ux39 shipped and stay untouched
                    // (Taken / plan-later / Skip-all); only the shape changed. The card
                    // itself stays off-white on purpose: on the gradient the two exits'
                    // labels would sit on brand blue and the icon fills would lose the
                    // dark-ink contrast that light theme needs, and the loop's stated
                    // rule (play-01: honesty) outranks the reference's canvas.
                    Button(
                        onClick = onTaken,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = posterBottom,
                            contentColor = posterInk,
                        ),
                    ) { Text("Taken", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(
                            24.dp,
                            Alignment.CenterHorizontally,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Two filled circular icon buttons, label beneath, 48dp floor
                        // (ux40 issue 1 (3): the floor is one number, not one per screen).
                        ExitCircleButton(
                            icon = Icons.Default.Schedule,
                            // ux54/DC-04 (delight): the welcome promises "take it,
                            // skip it, or snooze it" and Settings says "Default
                            // snooze" — the poster chip was the only surface calling
                            // it "Later". One vocabulary: Snooze.
                            label = "Snooze",
                            onClick = { showReschedule = true },
                            fill = posterDim,
                            ink = posterOnInk,
                            description = "Pause this alarm - pick a new time, nothing is logged",
                        )
                        ExitCircleButton(
                            icon = Icons.Default.Close,
                            label = if (unresolvedCount > 1) "Skip ($unresolvedCount)" else "Skip",
                            onClick = onSkipAll,
                            fill = posterDim,
                            ink = posterOnInk,
                            description = if (unresolvedCount > 1) {
                                "Skip all $unresolvedCount doses - logs each as skipped"
                            } else {
                                "Skip this dose - logs it as skipped"
                            },
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    // ux38 issue 2 (b) (vs play-02): the count used to be the whole
                    // claim. "also skipping: Metformin, Lisinopril" makes it provable
                    // — the user can check the promise against meds they recognise.
                    Text(
                        when {
                            unresolvedCount > 1 && otherMedNames.isNotEmpty() ->
                                "Also skipping: ${otherMedNames.take(2).joinToString(", ")}" +
                                    if (otherMedNames.size > 2) " +${otherMedNames.size - 2}" else ""
                            unresolvedCount > 1 ->
                                "Skip all logs $unresolvedCount doses as skipped - no more reminders"
                            else -> "Skipped - won't remind again"
                        },
                        color = dockInk.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                    )
                    // ux38 issue 2 (d) (vs play-02): play-02 states what happens next
                    // rather than letting a timeout do it in the dark. Driven by the
                    // poster's OWN 30s tick, so it counts down instead of freezing.
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (minutesToExpiry > 0) "Will log as missed in ${minutesToExpiry}m"
                        else "Logging this as missed",
                        color = dockInk.copy(alpha = 0.5f),
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    // ux39 issue 0 (2/4) (vs play-02): play-02 states each consequence.
                    // Two verbs, two captions, no shared claim: the chips PLAN a reminder
                    // and write nothing, the snooze row RESOLVES the slot as snoozed.
                    // ux38 shipped the caption that said "logs nothing" beside an
                    // unreachable verb that logged something; now the two facts sit in
                    // their own labelled rows, so each is falsifiable on its own line.
                    Text("Log this for later", color = dockInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                    ) {
                        // ux39 issue 0 (4) + ux40 issue 0 (1)/(3) (vs play-02): the chip
                        // ladder IS Settings' vocabulary (default + SNOOZE_OPTIONS, kept
                        // in sync) — but the ladder itself is built by the ACTIVITY once
                        // per ticker pass, so the label a chip prints, the epoch its tap
                        // arms, and the lit/unlit test all resolve to ONE decision. The
                        // composable used to derive `at` from a live clock inside every
                        // recomposition, so the 30s tick slid the armed value away from
                        // the promised value, and the ±30s `selected` test had a tolerance
                        // exactly as wide as the drift — a lit chip could read unlit, and
                        // its re-tap then silently armed a time the label never said.
                        planChips.forEach { chip ->
                            // ux42 issue 2 (2)/(3) (vs play-02): lit means "this is what
                            // I armed", decided from two STORED EPOCHS — the ladder's
                            // frozen value for this pass and the scheduler's planned
                            // record — not from an age window against the wall clock.
                            // Neither side moves with elapsed time, so the ladder can
                            // never silently change its own answer because 30 seconds
                            // passed, and a plan armed through the sheet (whose instant
                            // is not a chip's epoch) leaves every chip unlit rather than
                            // lying about which control answered it.
                            val selected = chip.isTheArmedChoice(rescheduleSlotMillis, plannedSlotMillis)
                            Surface(
                                // ux38 issue 2 (e): the chips and the sheet are ONE
                                // control now — same callback, same write, one lit
                                // chip. Re-tapping the lit one clears the plan.
                                onClick = {
                                    if (selected) onPlanReminder(UxDecision.CLEAR_PLAN_SIGNAL_MILLIS)
                                    else onPlanReminder(chip.at)
                                },
                                shape = CircleShape,
                                color = if (selected) posterBottom else posterDim,
                                contentColor = if (selected) posterInk else posterOnInk,
                                // ux40 issue 1 (3): the app's ONE touch floor, not the
                                // last control in it that was still on 44.
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(
                                    chip.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    // ux38 issue 2 (e) (vs play-02): play-02 states the consequence
                    // plainly. 'logs nothing, reminds then' is that phrasing — the chip
                    // is a reminder, not a decision, and it says so.
                    Text(
                        "Pick a time later - logs nothing, reminds you then. " +
                            "Default ${snoozeDefault} min - change in Settings",
                        color = dockInk.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                    )
                    // ux39 issue 0 (2) (vs play-02): the one control that writes the
                    // SNOOZED row, labelled with what it does. Before this, a user who
                    // chose 'later' never produced that row at all, so History's
                    // 'Snoozed' status was reachable only from the in-call auto-snooze.
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onSnoozeNow(snoozeDefault) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = dockInk),
                    ) {
                        Text(
                            "Snooze $snoozeDefault min - logs this dose as snoozed",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
    // ux37 issue 2 (b) (vs play-02's 'Reschedule'): an explicit time sheet rather
    // than only the 5 preset pills. It calls the SAME scheduler.scheduleSnooze the
    // snooze chips do, so a chosen time is a real re-fire of this slot — no new
    // scheduling primitive, and the log row says SNOOZED like every other re-fire.
    if (showReschedule) {
        val timeState = rememberTimePickerState(is24Hour = clock24h)
        // ux41 issue 0 (vs play-02): the sheet is the chip ladder's sibling, so it gets
        // the same rule: ONE frozen decision per render/tick, armed verbatim. Before
        // this the epoch was computed inside the onClick from a live
        // System.currentTimeMillis() + minutesUntil(ZonedDateTime.now() per call), so
        // recomposition between render and tap silently shifted what the printed clock
        // time actually armed. The ladder freezes per ticker pass (:290/:299) and arms
        // chip.at verbatim (:1057); this sheet now reads UxDecision.sheetPlan.
        val sheetAt = UxDecision.sheetPlan(System.currentTimeMillis(), timeState.hour, timeState.minute).first
        ModalBottomSheet(onDismissRequest = { showReschedule = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Log this for later", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                // ux38 issue 2 (e) (vs play-02): the sheet used to promise "logs this
                // dose as snoozed" while the chips next to it logged nothing. One
                // control, one claim: pick a time, nothing is written, you're reminded.
                Text(
                    "Pick a time later - logs nothing, reminds you then.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimePicker(state = timeState)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        // ux41 issue 0 (vs play-02): arms the sheet's OWN frozen decision
                        // verbatim, exactly like the chips arm chip.at. (ux40's "offset
                        // first" note described this same intent while the code still
                        // read a live clock at tap time — the seam is what moved.)
                        onClick = {
                            showReschedule = false
                            onPlanReminder(sheetAt)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Ring then") }
                }
            }
        }
    }
}

/**
 * ux40 issue 5 (1) (vs play-02): the poster's exits — a FILLED circular icon button with
 * its label UNDER it. play-02 measures as exactly two of these; ours had three labelled
 * buttons in a row. The affordance is the circle, so the icon carries no description of
 * its own and the label + the state it resolves live in `contentDescription` (ux40 issue
 * 1: a control's text result must be readable by a reader, not only by an eye).
 */
@Composable
private fun ExitCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    fill: Color,
    ink: Color,
    description: String,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .semantics { contentDescription = "$label - $description" },
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = fill,
            contentColor = ink,
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}

// ux41 issue 0: this private helper is deleted. It owned the plusDays(1)-means-tomorrow
// rule while re-reading ZonedDateTime.now() per invocation, so the epoch a sheet tap
// armed drifted against the clock time the sheet printed. UxDecision.sheetPlan is now
// that rule, frozen per render/tick and asserted in Ux40DecisionTest.

// ux39 issue 0 (4): this private ladder is deleted. The chip strip used to own a
// copy of Settings' snooze vocabulary (5/10/15/30/60) while Settings owned the
// choice, so one setting had two dialects and the poster's caption could name a
// default the user never picked. The poster now reads SettingsStore.SNOOZE_OPTIONS
// plus the persisted default itself.

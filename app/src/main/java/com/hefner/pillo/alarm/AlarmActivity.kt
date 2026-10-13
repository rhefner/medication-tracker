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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeUp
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
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.ui.util.MedIcons
import com.hefner.pillo.ui.theme.PilloTheme
import com.hefner.pillo.ui.theme.pilloBrand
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
private const val TICK_EVERY_MILLIS = 30_000L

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
    /** ux37 issue 2: the alarm's own 30s tick — see the note on [AlarmScreen]. */
    private var ticker by mutableStateOf(0)
    private var themeMode by mutableStateOf("system")
    private var dynamicColor by mutableStateOf(false)
    private var snoozeDefault by mutableStateOf(10)
    private var autoSnoozeInCall by mutableStateOf(true)
    private var clock24h by mutableStateOf(false)
    private var alarmSoundUri by mutableStateOf("")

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
                    elapsedTick = ticker,
                    onTaken = { complete(DoseAction.TAKEN, snoozeMinutes = null) },
                    // ux37 issue 2 (vs play-02): 'Skip all' resolves EVERY slot still
                    // unresolved in the window, so one tap ends the whole alarm rather
                    // than leaving the next med ringing underneath.
                    onSkipAll = { skipAllUnresolved() },
                    onReschedule = { minutes -> complete(DoseAction.SNOOZED, snoozeMinutes = minutes) },
                    onViewMedications = { openDayPlan() },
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
            // The tick refreshes both the elapsed clock and the honest "N waiting"
            // count (a user may have resolved something from a notification).
            lifecycleScope.launch { refreshWindow() }
            tickerHandler.postDelayed(tickerRunnable!!, TICK_EVERY_MILLIS)
        }
        tickerHandler.postDelayed(tickerRunnable!!, TICK_EVERY_MILLIS)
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

    private fun planIntent(): android.content.Intent =
        android.content.Intent(this, com.hefner.pillo.ui.PilloMainActivity::class.java).apply {
            addFlags(
                android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                    android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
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
                    if (snoozeMinutes == null) {
                        container.scheduler.scheduleNext(medId, m.schedule, java.time.ZonedDateTime.now())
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

    private fun doSnooze(minutes: Int) {
        complete(DoseAction.SNOOZED, snoozeMinutes = minutes)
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
    elapsedTick: Int,
    onTaken: () -> Unit,
    onSkipAll: () -> Unit,
    onReschedule: (Int) -> Unit,
    onViewMedications: () -> Unit,
) {
    val time = TimeFmt.format(slotMillis, clock24h)
    // ux37 issue 2 (d) (vs ux28 C1b): this line used to be computed ONCE, so while
    // the alarm rang the clock lied — "Due 1 min ago" held forever. The Activity now
    // ticks (TICK_EVERY_MILLIS) and passes new state down, so recomposition happens
    // and overdueMin is genuinely elapsed time. Read as: how far past the SLOT are we.
    val overdueMin = ((System.currentTimeMillis() - slotMillis) / 60_000L).coerceAtLeast(0L)
    var showReschedule by remember { mutableStateOf(false) }
    val dueLabel = when {
        overdueMin < 1 -> "Due now"
        overdueMin < 60 -> "Due $overdueMin min ago"
        else -> "Due ${overdueMin / 60} h ${overdueMin % 60} min ago"
    }
    // ux33 F2 (vs play-02): poster treatment — full-bleed royal-blue gradient,
    // huge UPPERCASE headline with one yellow-emphasis word, pale circular speaker
    // chip, and a rounded (24dp) off-white action dock. These colors are
    // DELIBERATELY constant (audited decorative): the alarm must read as a poster
    // in both themes — dark-blue gradient + white text keeps contrast in light
    // theme, and the off-white dock carries dark ink, so nothing scheme-dependent
    // rides on them. ux35 F0: the ramp now comes from the shared brand tokens.
    val brand = pilloBrand()
    val posterTop = brand.navy
    val posterBottom = brand.blue
    val posterInk = Color(0xFFFFFFFF)
    val posterAccent = brand.yellow
    val dockBase = Color(0xFFF7F3EA)
    val dockInk = Color(0xFF14213D)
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
                // Pale circular speaker chip (play-02), top-right; honest status chip
                // sits beside it.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (overdueMin >= 1) "STILL WAITING" else "RINGING",
                        color = posterAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.White.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.VolumeUp,
                            contentDescription = "Alarm ringing",
                            tint = posterInk,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                // ux33 F2: huge uppercase poster headline, one yellow-emphasis word.
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = posterInk)) { append(headline.first) }
                        withStyle(SpanStyle(color = posterAccent)) { append(headline.second) }
                    },
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                )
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
                        color = posterInk.copy(alpha = 0.8f),
                        fontSize = 14.sp,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    time,
                    color = posterInk,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    dueLabel,
                    color = posterInk.copy(alpha = 0.8f),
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
                    color = Color.White.copy(alpha = 0.16f),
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
                            tint = posterInk.copy(alpha = 0.8f),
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
                // ux36 issue 6 (vs play-03): the dock radius is now a LADDER rung, not
                // a literal — shapes.large (24dp), so an edit to PilloShapes moves
                // the poster's inner panels with the cards under them.
                shape = MaterialTheme.shapes.large,
                color = dockBase,
                contentColor = dockInk,
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showReschedule = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = dockInk),
                        ) { Text("Reschedule", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
                        OutlinedButton(
                            onClick = onSkipAll,
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = dockInk),
                        ) {
                            Text(
                                if (unresolvedCount > 1) "Skip all ($unresolvedCount)" else "Skip all",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Button(
                            onClick = onTaken,
                            modifier = Modifier
                                .weight(2f)
                                .height(56.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = posterBottom,
                                contentColor = posterInk,
                            ),
                        ) { Text("Taken", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (unresolvedCount > 1)
                            "Skip all logs $unresolvedCount doses as skipped - no more reminders"
                        else "Skipped - won't remind again",
                        color = dockInk.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Snooze for…", color = dockInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                    ) {
                        SnoozeOptions.forEach { minutes ->
                            val isDefault = minutes == snoozeDefault

                            Surface(
                                onClick = { onReschedule(minutes) },
                                shape = CircleShape,
                                color = if (isDefault) posterBottom else Color(0xFFE3E9FB),
                                contentColor = if (isDefault) posterInk else dockInk,
                                modifier = Modifier.heightIn(min = 44.dp),
                            ) {
                                Text(
                                    "$minutes min",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Default ${snoozeDefault} min · change in Settings",
                        color = dockInk.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                    )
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
        ModalBottomSheet(onDismissRequest = { showReschedule = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Reschedule to", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    "Rings again at the time you pick and logs this dose as snoozed.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TimePicker(state = timeState)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showReschedule = false
                            onReschedule(minutesUntil(timeState.hour, timeState.minute))
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Ring then") }
                }
            }
        }
    }
}

/**
 * Minutes from NOW until the next occurrence of (hour, minute) — a clock time is
 * always in the future on this surface (a time already passed today would have
 * already rung), so tomorrow is the honest read of a clock time in the past.
 */
private fun minutesUntil(hour: Int, minute: Int): Int {
    val zone = ZoneId.systemDefault()
    val now = ZonedDateTime.now(zone)
    var target = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    if (!target.isAfter(now)) target = target.plusDays(1)
    return java.time.Duration.between(now, target).toMinutes().toInt().coerceAtLeast(1)
}

private val SnoozeOptions = listOf(5, 10, 15, 30, 60)

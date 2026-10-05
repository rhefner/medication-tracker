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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.hefner.pillo.ui.util.TimeFmt
import kotlinx.coroutines.launch

/**
 * Full-screen ringing alarm: keeps playing until the user takes, skips or snoozes.
 * Launches over the lock screen (showWhenLocked + turnScreenOn in the manifest).
 */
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

    private var med by mutableStateOf<Medication?>(null)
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
                    onTaken = { complete(DoseAction.TAKEN, snoozeMinutes = null) },
                    onSkip = { complete(DoseAction.SKIPPED, snoozeMinutes = null) },
                    onSnooze = { minutes -> complete(DoseAction.SNOOZED, snoozeMinutes = minutes) },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        startRinging()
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
        super.onStop()
    }

    override fun onDestroy() {
        expiryRunnable?.let { expiryHandler.removeCallbacks(it) }
        expiryRunnable = null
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

@Composable
private fun AlarmScreen(
    med: Medication?,
    slotMillis: Long,
    clock24h: Boolean,
    snoozeDefault: Int,
    onTaken: () -> Unit,
    onSkip: () -> Unit,
    onSnooze: (Int) -> Unit,
) {
    val time = TimeFmt.format(slotMillis, clock24h)
    // ux28 C1b: one honest elapsed line under the clock. The big clock shows the SLOT
    // time, so this says how overdue that slot is instead of repeating the clock.
    val overdueMin = ((System.currentTimeMillis() - slotMillis) / 60_000L).coerceAtLeast(0L)
    val dueLabel = when {
        overdueMin < 1 -> "Due now"
        overdueMin < 60 -> "Due $overdueMin min ago"
        else -> "Due ${overdueMin / 60} h ${overdueMin % 60} min ago"
    }
    // ux28 C1a: only the identity block (icon, name, strength, clock) scrolls now —
    // Take/Skip + snooze are pinned in a fixed bottom block, so they can never
    // scroll off-screen with long content or large font scale.
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
        ) {
            // Gentle pulse draws the eye without fighting the ringtone (ux20 T7).
            val pulse = rememberInfiniteTransition(label = "medPulse")
            val pulseAlpha by pulse.animateFloat(
                initialValue = 0.85f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
                label = "medPulseAlpha",
            )
            // ux21 V1: alpha-only pulse was imperceptible; add a 0.92→1 scale breath.
            val pulseScale by pulse.animateFloat(
                initialValue = 0.92f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Reverse),
                label = "medPulseScale",
            )
            // ux28 C1d: theme-aware circle (was hardcoded errorContainerDark + White,
            // which read as a muddy brick in light theme).
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .graphicsLayer {
                        alpha = pulseAlpha
                        scaleX = pulseScale
                        scaleY = pulseScale
                    }
                    .background(
                        MaterialTheme.colorScheme.errorContainer,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    MedIcons.icon(med?.iconKey ?: "pill"),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(56.dp),
                )
            }
            // ux28 C1c: 8/16dp spacer rhythm (was cramped 4-6dp between name/strength/time).
            Spacer(Modifier.height(24.dp))
            Text(
                med?.name ?: "Medication",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
            )
            if (med != null && (med.strength.isNotBlank() || med.amount.isNotBlank())) {
                Spacer(Modifier.height(8.dp))
                Text(
                    listOf(med.strength, med.amount).filter { it.isNotBlank() }.joinToString(" · "),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 18.sp,
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                time,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 56.sp,
                fontWeight = FontWeight.Black,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                dueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // ux28 C1a: pinned action dock — status line, Take/Skip, snooze pills.
        // ux29 D1: insets first so Take/Skip can never sit under the navbar/IME;
        // padding normalized to the 8/16 rhythm (20 outer -> 16, trailing 12 -> 8).
        // Landscape: the identity column above keeps weight(1f)+verticalScroll, so it
        // shrinks and scrolls and the dock always keeps its height.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(16.dp),
        ) {
            Text("Time for your meds", color = MaterialTheme.colorScheme.primary, fontSize = 16.sp)
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) { Text("Skip") }
                Button(
                    onClick = onTaken,
                    modifier = Modifier.weight(2f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text("Taken", fontSize = 18.sp) }
            }
            Spacer(Modifier.height(16.dp))
            Text("Snooze for…", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            // ux23 X4: the pills read as controls now — filled pills (secondaryContainer;
            // primaryContainer + SemiBold for the snoozeDefault preset) that can't be
            // confused with the outline Skip button above, wrapped in a Box whose 24dp
            // edge fades hint that the 30/60 durations scroll off-screen on ~360dp.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 8.dp)
                        .horizontalScroll(rememberScrollState()),
                ) {
                    SnoozeOptions.forEach { minutes ->
                        val isDefault = minutes == snoozeDefault
                        Surface(
                            onClick = { onSnooze(minutes) },
                            shape = CircleShape,
                            color = if (isDefault) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (isDefault) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                "$minutes min",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                            )
                        }
                    }
                }
                // Edge fades: transparent -> surfaceVariant, 24dp, at each edge.
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(24.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color.Transparent, MaterialTheme.colorScheme.surfaceVariant),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(24.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.horizontalGradient(
                                listOf(MaterialTheme.colorScheme.surfaceVariant, Color.Transparent),
                            ),
                        ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Default ${snoozeDefault} min · change in Settings",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
    }
}

private val SnoozeOptions = listOf(5, 10, 15, 30, 60)

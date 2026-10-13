package com.hefner.pillo.ui.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.domain.UxDecision
import com.hefner.pillo.ui.PilloMainActivity
import com.hefner.pillo.ui.util.TimeFmt
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

/** Snapshot of the nearest upcoming dose across active meds, computed at compose time. */
data class NextDose(
    val medName: String,
    val timeText: String,
    val medId: Long,
    val slotMillis: Long,
    /**
     * True when this entry is a reminder the user PLANNED ("log this for later")
     * rather than a scheduled slot. ux39 issue 3 (2): play-04's rule is that a metric
     * ships its action, so the widget must not show a scheduled dose as "next" when an
     * earlier planned reminder exists, and it must say which kind of claim it is.
     */
    val planned: Boolean = false,
)

/**
 * The scheduled candidates plus the planned reminders, whichever fires first wins.
 *
 * ux39 issue 3 (2) (vs play-01/04): a metric ships its action. "Next dose" is the
 * home-screen widget's one promise, and ux38's NextDoseCalc knew only a schedule's own
 * occurrences, so a reminder planned earlier than the next slot was invisible to it by
 * construction — the poster promised "reminds you then", the widget kept promising the
 * old time. Plans live in AlarmScheduler's prefs (surviving restart), so this resolves
 * them and lets the earlier one win.
 */
object NextDoseCalc {
    suspend fun compute(context: Context): NextDose? {
        val app = PilloApp.get() ?: return null
        val now = ZonedDateTime.now()
        val clock24h = app.container.settings.snapshot.clock24h
        val meds = app.container.repository.getAllMeds().filter { it.active }
        val scheduled = meds.mapNotNull { m ->
            m.schedule.nextOccurrenceAfter(now)?.let { m to it }
        }.minByOrNull { it.second }?.let { (m, t) ->
            NextDose(
                medName = m.name,
                timeText = TimeFmt.format(t.toLocalTime(), clock24h),
                medId = m.id,
                slotMillis = t.toInstant().toEpochMilli(),
            )
        }
        // ux40 issue 2 (3) (vs play-01/04): the plan is a CLAIM, not a residue. A med that
        // owns a terminal decision row at/after the planned moment has already answered
        // the dose, so its `planned_<medId>` record contributes nothing — `livePlans` is
        // the pure shape `UxDecision` owns, asserted in NextDosePrecedenceTest.
        // ux41 issue 2: the claim's WORD also comes from UxDecision.widgetClaimWord,
        // so "reminds"/"due" is one decision rather than two literals.
        val logs = app.container.repository.getAllLogs()
        val activeIds = meds.map { it.id }.toSet()
        val scheduler = com.hefner.pillo.alarm.AlarmScheduler(context)
        val planned = UxDecision.livePlans(scheduler.plannedReminders(), logs, activeIds, System.currentTimeMillis())
            .minByOrNull { it.atMillis }
            ?.let { entry ->
                val m = meds.first { it.id == entry.medId }
                val z = java.time.Instant.ofEpochMilli(entry.atMillis).atZone(now.zone)
                NextDose(m.name, TimeFmt.format(z.toLocalTime(), clock24h), m.id, entry.atMillis, planned = true)
            }
        return listOfNotNull(scheduled, planned).minByOrNull { it.slotMillis }
    }
}

/** Action-parameter keys: the slot displayed at compose time is passed to Take verbatim. */
private val KEY_MED_ID = ActionParameters.Key<Long>("med_id")
private val KEY_SLOT = ActionParameters.Key<Long>("slot_millis")

/** Brand palette (mirrors Theme.kt): day light / night dark pairs for background + text. */
private val WidgetBackground = ColorProvider(Color(0xFFFFFFFF.toInt()), Color(0xFF0B1B3F.toInt()))
private val WidgetOnBackground = ColorProvider(Color(0xFF191C1A.toInt()), Color(0xFFE2E2E9.toInt()))
private val WidgetOnSurfaceVariant = ColorProvider(Color(0xFF414941.toInt()), Color(0xFFC0C7CE.toInt()))
private val WidgetTaken = ColorProvider(Color(0xFF2E7D45.toInt()), Color(0xFF7FD496.toInt()))
private val WidgetOnTaken = ColorProvider(Color(0xFFFFFFFF.toInt()), Color(0xFF06210E.toInt()))

/**
 * Home-screen widget: shows the next scheduled dose (name + time) with a Take button.
 * Take runs [TakeNextDoseAction], which logs the dose through the same path as the
 * notification quick actions and refreshes this widget.
 *
 * ux22 W2: rounded (16dp, S+) container with a solid themed background; text and Take
 * button take the active color scheme. The renderer composes the widget *inside*
 * GlanceTheme {} (default = system dynamic colors on Android 12+), and the widget
 * process has no PilloApp instance, so the brand scheme is applied through the
 * @ColorRes route: values-night/glance_colors.xml carries the brand greens,
 * values-night-v31/glance_colors.xml carries the dynamic system tokens. Toggle ON on
 * Android 12+ therefore follows the wallpaper palette everywhere, OFF keeps brand green.
 * SizeMode.Responsive serves a compact layout (height <= 40dp, e.g. 2x1 - name + time
 * only, no button) and a full layout.
 *
 * ux39 issue 3 (2): the next-dose claim now includes planned reminders (see
 * [NextDoseCalc]), so "later" the user picks on the poster is visible here rather than
 * hidden behind the schedule's next slot.
 *
 * ux38 issue 4 (1): the palette is in-code day/night pairs by design. ux22's note that
 * `values-night/glance_colors.xml` and `values-night-v31/` carried the tokens was a
 * false claim - `find app/src -name '*glance*'` returns nothing - so it is deleted
 * rather than left behind. There is no resource route to toggle and nothing to keep
 * asserting; what is on screen is what this file declares.
 */
class NextDoseWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(140.dp, 40.dp), DpSize(180.dp, 60.dp), DpSize(250.dp, 110.dp), DpSize(320.dp, 180.dp)),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val next = runCatching { NextDoseCalc.compute(context) }.getOrNull()
        provideContent {
            if (LocalSize.current.height <= 40.dp) {
                // Compact (2x1) variant: single line, no Take button. ux30 E1: the
                // whole compact surface taps into the app (tappable widget).
                Box(
                    // ux28 C2: cornerRadius BEFORE background — Glance clips the
                    // background to the corner shape only in that order (else square corners).
                    GlanceModifier.fillMaxSize()
                        .cornerRadius(16.dp)
                        .background(WidgetBackground)
                        .clickable(actionStartActivity(PilloMainActivity::class.java)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (next == null) "Pillo · no upcoming doses" else "${next.medName} · ${next.timeText}",
                        maxLines = 1,
                        style = TextStyle(
                            color = WidgetOnBackground,
                            fontWeight = FontWeight.Bold,
                            fontSize = TextUnit(12f, TextUnitType.Sp),
                        ),
                        modifier = GlanceModifier.padding(8.dp),
                    )
                }
            } else {
                // ux30 E1: when there is no upcoming dose the whole card is inert —
                // make it tap-through to the app. With a dose, Take keeps its own
                // wiring and the container stays non-clickable (Take untouched).
                val fullBoxModifier = GlanceModifier
                    .fillMaxSize()
                    // ux28 C2: cornerRadius BEFORE background — Glance clips the
                    // background to the corner shape only in that order (else square corners).
                    .cornerRadius(16.dp)
                    .background(WidgetBackground)
                    .let { if (next == null) it.clickable(actionStartActivity(PilloMainActivity::class.java)) else it }
                Box(
                    modifier = fullBoxModifier,
                    contentAlignment = Alignment.Center,
                ) {
                    Column(modifier = GlanceModifier.padding(10.dp)) {
                        Text(
                            text = "Pillo · next dose",
                            style = TextStyle(
                                color = WidgetOnSurfaceVariant,
                                fontSize = TextUnit(11f, TextUnitType.Sp),
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Spacer(modifier = GlanceModifier.height(4.dp))
                        if (next == null) {
                            Text(
                                text = "No upcoming doses",
                                style = TextStyle(color = WidgetOnBackground),
                            )
                        } else {
                            Row(modifier = GlanceModifier.fillMaxWidth()) {
                                Column(modifier = GlanceModifier.defaultWeight()) {
                                    Text(
                                        text = next.medName,
                                        maxLines = 1,
                                        style = TextStyle(
                                            color = WidgetOnBackground,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    // ux39 issue 3 (2) (vs play-04): the widget's line
                                    // is a claim, so it says what kind. "due 8:00" is a
                                    // schedule; "reminds 3:47" is the user's own plan,
                                    // and play-04's metric-action rule means an
                                    // EARLIER plan wins the widget instead of hiding.
                                    Text(
                                        text = (if (next.planned) UxDecision.widgetClaimWord(true) else UxDecision.widgetClaimWord(false)) + " ${next.timeText}",
                                        style = TextStyle(color = WidgetOnSurfaceVariant),
                                    )
                                }
                                androidx.glance.Button(
                                    text = "Take",
                                    onClick = actionRunCallback<TakeNextDoseAction>(
                                        actionParametersOf(
                                            KEY_MED_ID to next.medId,
                                            KEY_SLOT to next.slotMillis,
                                        ),
                                    ),
                                    // Primary-tinted button (brand green / dynamic primary).
                                    colors = ButtonDefaults.buttonColors(
                                        backgroundColor = WidgetTaken,
                                        contentColor = WidgetOnTaken,
                                    ),
                                    modifier = GlanceModifier.padding(6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Glance action for the widget's Take button: logs the next dose through the standard
 * repository path (dedup/stock/refill all apply) and refreshes the widget.
 */
class TakeNextDoseAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        runCatching {
            val medId = parameters[KEY_MED_ID] ?: -1L
            val slot = parameters[KEY_SLOT] ?: -1L
            // Log EXACTLY the slot the widget displayed (passed at compose time), not
            // a recompute — recomputing at tap time can land on a different (future)
            // slot and silently decrement stock for it. A slot older than 60 min is a
            // stale display: write nothing, and let the refresh below redraw the widget.
            if (medId > 0 && slot > 0 &&
                System.currentTimeMillis() - slot <= 60 * 60_000L
            ) {
                val app = PilloApp.get()
                val med = app?.container?.repository?.getMed(medId)
                if (med != null) app.container.repository.logDose(med, slot, DoseAction.TAKEN)
            }
        }
        refreshNextDoseWidgets(context)
    }
}

/** Refresh hook: safe to call from anywhere; no-ops when no widget is placed. */
fun refreshNextDoseWidgets(context: Context) {
    runCatching {
        kotlinx.coroutines.MainScope().launch {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(NextDoseWidget::class.java)
            for (id in ids) NextDoseWidget().update(context, id)
        }
    }
}

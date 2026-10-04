package com.hefner.pillo.ui.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.hefner.pillo.PilloApp
import com.hefner.pillo.domain.DoseAction
import com.hefner.pillo.ui.util.TimeFmt
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/** Snapshot of the nearest upcoming dose across active meds, computed at compose time. */
data class NextDose(
    val medName: String,
    val timeText: String,
    val medId: Long,
    val slotMillis: Long,
)

/** Shared next-dose computation for the widget and its Take callback. */
object NextDoseCalc {
    suspend fun compute(context: Context): NextDose? {
        val app = PilloApp.get() ?: return null
        val now = ZonedDateTime.now()
        val clock24h = app.container.settings.snapshot.clock24h
        val (med, time) = app.container.repository.getAllMeds()
            .filter { it.active && it.schedule.isActive() }
            .mapNotNull { m -> m.schedule.nextOccurrenceAfter(now)?.let { m to it } }
            .minByOrNull { it.second }
            ?: return null
        return NextDose(
            medName = med.name,
            timeText = TimeFmt.format(time.toLocalTime(), clock24h),
            medId = med.id,
            slotMillis = time.toInstant().toEpochMilli(),
        )
    }
}

/** Action-parameter keys: the slot displayed at compose time is passed to Take verbatim. */
private val KEY_MED_ID = ActionParameters.Key<Long>("med_id")
private val KEY_SLOT = ActionParameters.Key<Long>("slot_millis")

/**
 * Home-screen widget: shows the next scheduled dose (name + time) with a Take button.
 * Take runs [TakeNextDoseAction], which logs the dose through the same path as the
 * notification quick actions and refreshes this widget.
 */
class NextDoseWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Single

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val next = runCatching { NextDoseCalc.compute(context) }.getOrNull()
        provideContent {
            Column(modifier = GlanceModifier.padding(10.dp)) {
                Text(
                    text = "Pillo · next dose",
                    style = TextStyle(
                        fontSize = TextUnit(11f, TextUnitType.Sp),
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Spacer(modifier = GlanceModifier.height(4.dp))
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        if (next == null) {
                            Text(text = "No upcoming doses")
                        } else {
                            Text(
                                text = next.medName,
                                style = TextStyle(fontWeight = FontWeight.Bold),
                            )
                            Text(text = "due ${next.timeText}")
                        }
                    }
                    if (next != null) {
                        androidx.glance.Button(
                            text = "Take",
                            onClick = actionRunCallback<TakeNextDoseAction>(
                                actionParametersOf(
                                    KEY_MED_ID to next.medId,
                                    KEY_SLOT to next.slotMillis,
                                ),
                            ),
                            modifier = GlanceModifier.padding(6.dp),
                        )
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
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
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


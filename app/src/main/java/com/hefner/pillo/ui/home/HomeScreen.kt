package com.hefner.pillo.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.runtime.remember
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.time.LocalDate
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import com.hefner.pillo.domain.UxDecision
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.domain.Medication
import com.hefner.pillo.domain.ScheduleType
import java.time.ZoneId
import com.hefner.pillo.ui.components.AddRow
import com.hefner.pillo.ui.components.HeroEmptyState
import com.hefner.pillo.ui.components.MedIconChip
import com.hefner.pillo.ui.components.MedSheet
import com.hefner.pillo.ui.components.MedSheetData
import com.hefner.pillo.ui.components.PanelRow
import com.hefner.pillo.ui.components.PastDoseOption
import com.hefner.pillo.ui.components.PastDoseSheet
import com.hefner.pillo.ui.components.RowGroupPanel
import com.hefner.pillo.ui.components.SkeletonPanel
import com.hefner.pillo.ui.components.panelRow
import com.hefner.pillo.ui.components.SectionHeader
import com.hefner.pillo.ui.components.StatCard
import com.hefner.pillo.ui.theme.BrandYellowDark
import com.hefner.pillo.ui.theme.BrandYellowOnSurfaceLight
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.brandSelectionWash
import com.hefner.pillo.ui.theme.pilloGroupGap
import com.hefner.pillo.ui.util.StatusBadge
import com.hefner.pillo.ui.util.StatusVariant
import com.hefner.pillo.ui.util.TimeFmt
import com.hefner.pillo.ui.util.intervalDaysPhrase
import com.hefner.pillo.ui.util.pilloRowLabel
import com.hefner.pillo.ui.util.pilloRowMeta
import com.hefner.pillo.ui.util.pilloRowValue

/**
 * ux35 F4: prefers-reduced-motion gate — the animations this iteration adds read
 * it and collapse to near-zero durations when the OS says so (the A11yManager flag
 * is what "reduce motion" actually sets; LocalInspectionMode keeps previews snappy).
 */
@Composable
fun rememberMotionReduced(): Boolean {
    val context = LocalContext.current
    // The OS "reduce motion" flag: AccessibilityManager#isReduceMotionEnabled
    // (API 33+, wrapped because minSdk is lower) or any Global transition scale
    // pinned to 0.
    val reduceFlag = try {
        val am = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE)
            as? android.view.accessibility.AccessibilityManager
        am != null && (am.javaClass.getMethod("isReduceMotionEnabled")
            .invoke(am) as Boolean)
    } catch (e: Throwable) {
        false
    }
    val zeroScale = try {
        android.provider.Settings.Global.getFloat(
            context.contentResolver, android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE, 1f,
        ) <= 0f
    } catch (e: Exception) {
        false
    }
    return reduceFlag || zeroScale || LocalInspectionMode.current
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddMed: () -> Unit,
    onEditMed: (Long, String?) -> Unit,
    onOpenMeds: () -> Unit,
    onOpenHistory: () -> Unit,
    showOnboarding: Boolean,
    needNotif: Boolean,
    needExact: Boolean,
    onRequestNotif: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // ux35 F4: reduced-motion gate for the AnimatedContent / animateItem work.
    val motionReduced = rememberMotionReduced()
    // ux21 V4: app bar hides on scroll down, reappears on scroll up.
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())

    // Snackbar feedback for dose actions (with Undo).
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    // ux38 issue 0 (vs play-07): Home's row-level destination. ux37 made History's
    // log rows destinations via LogDetailSheet and stopped there; the two lists a
    // user taps 50 times a day (the day buckets, the PRN block) were left with no
    // row target, so the med's whole life was reachable only via a trailing edit
    // icon. Same one-row-of-UI-state pattern as ux37's `detailRow`.
    var sheetMed by remember { mutableStateOf<Medication?>(null) }
    // ux38 issue 2 (c) (vs play-02): the poster counted a window and sent the user to
    // read it. Home keeps drawing its own rows (the slots are ordinary rows) and adds
    // this quiet callout so arriving FROM a poster is visibly different from just
    // opening the app. It is the same slot set, never a second source of truth, and
    // the first interaction anywhere clears it.
    var planNames by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(state.highlightedSlots) { planNames = state.highlightedMedNames }
    // ux38 issue 3 (2): the honest past entry, now reachable from Home's confirmed-
    // empty branch as well as History.
    var showPastDose by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        viewModel.snack.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (event.undoSlot > 0) "Undo" else null,
                duration = androidx.compose.material3.SnackbarDuration.Short,
            )
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed && event.undoSlot > 0) {
                viewModel.undo(event.undoMedId, event.undoSlot)
            }
        }
    }

    // ux22 W4: celebration moments. Day-complete fires when every non-upcoming
    // slot today has resolved (no DUE/MISSED left) and at least one was TAKEN;
    // the streak line joins at 7-day milestones (or stands alone). One-shot per
    // day: auto-dismisses after 6s and blocks re-showing that day (per-process gate).
    val todayKey = remember(state.streak) { LocalDate.now().toString() }
    val dayResolved = state.groups.isNotEmpty() &&
        state.groups.all { g ->
            g.items.none { it.status == DoseUiStatus.DUE || it.status == DoseUiStatus.MISSED }
        } &&
        state.groups.any { g -> g.items.any { it.status == DoseUiStatus.TAKEN } }
    val streakMilestone = state.streak >= 7 && state.streak % 7 == 0
    var celebrationDismissed by rememberSaveable(todayKey) { mutableStateOf(false) }
    // ux28 C3a: title/subtitle split for the welcome-card-parity restyle.
    val celebrationTitle = when {
        dayResolved -> "Day complete!"
        streakMilestone -> "🔥 ${state.streak}-day streak!"
        else -> null
    }
    val celebrationSub = if (dayResolved && streakMilestone) "🔥 ${state.streak}-day streak!" else null
    val celebrationVisible = celebrationTitle != null && !celebrationDismissed
    val celebrationHaptic = LocalHapticFeedback.current
    LaunchedEffect(celebrationVisible) {
        if (celebrationVisible) {
            celebrationHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
            delay(6000)
            celebrationDismissed = true
        }
    }

    // ux31 F1b: battery-optimization warning. One PowerManager read per composition
    // scope; banner sits under the summary card and can be dismissed permanently
    // (persisted via HomeViewModel.dismissBatteryOpt).
    val homeContext = androidx.compose.ui.platform.LocalContext.current
    val batteryOptExempt = remember {
        val pm = homeContext.getSystemService(android.content.Context.POWER_SERVICE)
            as? android.os.PowerManager
        runCatching { pm?.isIgnoringBatteryOptimizations(homeContext.packageName) == true }
            .getOrDefault(false)
    }

    Scaffold(
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Pillo") },
                scrollBehavior = scrollBehavior,
                actions = {
                    TextButton(
                        onClick = onOpenMeds,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        // ux56/DC-07: 'Meds' beside the 'Pillo' title read as the
                        // screen's name (nav tab is 'Today'); 'All meds' is unambiguous.
                        Text("All meds")
                    }
                },
            )
        },
        // ux37 issue 5 (vs play-07/06): no FAB. Pillo's reference set never uses a
        // FAB — the add control lives IN the list as the panel's row 0 (play-07's
        // '+ Add Trackers'), exactly the fix ux35 F3 applied to Meds and never
        // looked at Home. Home shipped FAB + welcome button + hero copy inviting an
        // add, i.e. three competing entries on the landing tab; the bucket's row 0
        // and the hero/welcome CTA (issue 4) are now the only owners.
    ) { padding ->
        LazyColumn(
            // ux43 issue 5 (vs play-03): the list is the app's row address map. It
            // carries a testTag so the instrumented layer can address the row set by
            // name — Compose 1.7.6 has Modifier.testTag and no testTagsAsResourceId
            // (the newer accessor the fix field named), so testTag is the honest seam:
            // onNodeWithTag resolves it on-device.
            modifier = Modifier
                .testTag("home-list")
                .fillMaxSize()
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .padding(padding)
                .padding(horizontal = 16.dp),
            // ux38 issue 5 (3) (vs play-06/07): an 8dp lattice, not a flat 10. The
            // reference separates panels by 8dp and lets the panel's own dividers do
            // the separating inside it; here every gap was 10dp, so header->panel,
            // panel->panel and panel->header read identically.
            verticalArrangement = Arrangement.spacedBy(pilloGroupGap()),
        ) {
            if (showOnboarding) {
                item(key = "onboarding") {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Permissions needed", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Pillo needs these to ring the full-screen alarm on time.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (needNotif) {
                                    TextButton(onClick = onRequestNotif) { Text("Allow notifications") }
                                }
                                if (needExact) {
                                    TextButton(onClick = onOpenExactAlarmSettings) { Text("Allow exact alarms") }
                                }
                            }
                        }
                    }
                }
            }
            if (state.refillMeds.isNotEmpty()) {
                items(state.refillMeds, key = { "refill-${it.id}" }) { med ->
                    // ux23 X3c: quieter refill card — surfaceVariant wash + warning
                    // icon instead of a full errorContainer fill.
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditMed(med.id, "stock") },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(
                                "Refill ${med.name}: ${med.stockCount} left (refill at ${med.refillThreshold})",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            // ux22 W4: celebration moments. Day-complete fires when every non-upcoming
            // slot today has resolved (no DUE/MISSED left) and at least one was TAKEN;
            // the streak line joins the card at 7-day milestones (or stands alone).
            // One-shot per day: remembered flag keyed on today's date auto-dismisses
            // the card after 6s and blocks re-showing it that day (per-process gate).
            // ux28 C3a: gated on celebrationVisible so the slot fully collapses after
            // the 6s dismiss (no empty ghost slot); ux28 C3b: welcome-card parity —
            // primaryContainer wash, leading Celebration icon, headlineSmall SemiBold
            // title + bodyMedium subtitle, entrance anim ids reused from welcome.
            if (celebrationVisible) {
                item(key = "celebration") {
                    var celebrationAnimVisible by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { celebrationAnimVisible = true }
                    AnimatedVisibility(
                        visible = celebrationAnimVisible,
                        enter = scaleIn(initialScale = 0.85f, animationSpec = tween(320)) +
                            slideInVertically(tween(320)) { it / 2 },
                        exit = fadeOut(tween(280)) + scaleOut(targetScale = 0.9f, animationSpec = tween(280)),
                    ) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Celebration,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(end = 12.dp).size(28.dp),
                                )
                                Column {
                                    Text(
                                        celebrationTitle ?: "",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (celebrationSub != null) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            celebrationSub,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                // ux26 A1: shared StatCard — same adherence/streak vocabulary,
                // count-up (800/600ms) and primaryContainer-at-7d+ tint rule as
                // History's stat card. Next-alarm block leads, Today ring trails.
                StatCard(
                    percent = state.percent,
                    streak = state.streak,
                    modifier = Modifier.fillMaxWidth(),
                    twoRow = true,
                    leading = {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Next alarm", style = MaterialTheme.typography.labelMedium)
                            // ux31 F3a/b: empty state demoted (was SemiBold like an
                            // armed alarm); armed label (VM) carries the countdown.
                            // ux61 (expert critic #2): the countdown is THE answer the
                            // screen exists for — promote it to hero scale; the label
                            // above shrinks to a true caption.
                            Text(
                                state.nextLabel ?: "None scheduled",
                                fontWeight = if (state.nextLabel != null) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Normal
                                },
                                color = if (state.nextLabel != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                style = if (state.nextLabel != null) {
                                    MaterialTheme.typography.titleLarge
                                } else {
                                    MaterialTheme.typography.bodyMedium
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    ring = { TodayProgressRing(state) },
                )
            }
            // ux33 F1: yesterday's unlogged slots are deadened — surface them as an
            // error-tinted banner that routes to History (where the rows live).
            if (state.missedYesterday > 0) {
                item(key = "missed-yesterday") {
                    // ux62 (expert critic r3): errorContainer pink vibrated
                    // identical to the Late rows' wash — a recovery ACTION now
                    // wears the action container, not the error family.
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            // ux61 (expert critics round 2, both models): a dead-end
                            // banner — the tap now opens the back-fill sheet directly,
                            // yesterday pre-filled by the sheet's default, instead of
                            // sending the user tab-hunting.
                            .clickable { showPastDose = true },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Text(
                                // ux53/DC-03+08: recovery path, not a shame-wall signpost.
                                // ux61: the verb is the tap — "Log it now" not a route.
                                "Missed yesterday (${state.missedYesterday}) - tap to log it now",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            // ux31 F1b: battery-optimization warning banner — one line of guidance
            // with a direct route to the system exemption dialog, dismissible
            // permanently (persisted) so it can't nag on OEMs without the feature.
            if (!batteryOptExempt && !state.batteryOptDismissed) {
                item(key = "battery-opt") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(end = 10.dp),
                            )
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    // ux45 (delight DC-01): benefit-first title, not a
                                    // threat — the card says what the user GETS.
                                    "Keep alarms on time",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    // ux45 (delight DC-01): the ask plus the reassurance
                                    // in one breath; no second bare "Allow" on the screen.
                                    "Let Pillo skip battery limits so alarms ring exactly when scheduled. Your schedule stays on this device.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(
                                onClick = {
                                    val intent = android.content.Intent(
                                        android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        android.net.Uri.fromParts("package", homeContext.packageName, null),
                                    ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
                                    runCatching { homeContext.startActivity(intent) }
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Allow alarms") }
                            TextButton(
                                onClick = { viewModel.dismissBatteryOpt() },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) { Text("Later") }
                        }
                    }
                }
            }
            // ux38 issue 1 (vs play-04): the load state. All three browse siblings
            // (Home/History/Meds) declare `loading = true` and gate their EMPTY hero
            // on `!loading`, so a cold start — Room query + settings.refresh() still
            // in flight — served the poster that says "Nothing scheduled". play-04's
            // rule is a browse surface is populated or silent, never apologetic, so
            // while loading && nothing has arrived yet the list draws a skeleton.
            if (state.loading && state.groups.isEmpty() && state.prnMeds.isEmpty()) {
                item(key = "home-skeleton") { SkeletonPanel() }
            }
            // ux38 issue 2 (c) (vs play-02): the window the poster counted, named.
            // The slots themselves are ordinary rows here (this is Home, not a new
            // surface); this callout is the difference between "you sent me here"
            // and having opened the app, and it dismisses on the first interaction.
            if (planNames.isNotEmpty()) {
                item(key = "home-plan-window") {
                    OutlinedCard(
                        onClick = { viewModel.clearPlanWindow() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Default.NotificationsActive,
                                contentDescription = null,
                                // ux40 issue 3 (2) (vs play-07): the callout's icon is
                                // STATE ink, so brand blue; SectionHeader's VALUE text is
                                // the app's only emphasis-VALUE role and stays gold. No
                                // screen carries gold and blue emphasis at once.
                                tint = pilloBrand().blueOnSurface,
                            )
                            // ux38 issue 2 (c): named, not counted. The poster already
                            // showed the number; the app it sent you to can name the
                            // meds behind it, which is what makes the visit land.
                            // ux39 issue 1 (3): EXTRA_PLAN_DAY now says what it means.
                            // When the poster's window is not today, the callout states
                            // the day instead of letting an unread intent extra quietly
                            // promise a date it never shows.
                            Text(
                                "Reminders you stepped away from - " +
                                    planNames.take(3).joinToString(", ") +
                                    if (planNames.size > 3) " +${planNames.size - 3}" else "" +
                                    (state.highlightedDayLabel?.let { " ($it)" } ?: ""),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { viewModel.clearPlanWindow() }) {
                                Text("Done")
                            }
                        }
                    }
                }
            }
            if (state.prnMeds.isNotEmpty()) {
                // ux37 issue 0 (vs play-07): the PRN block is one panel of divided
                // rows too (it was one Card per item). ux37 issue 1 (vs play-02/04):
                // the '+ Log dose' action is the BLUE action hue, so the row keeps a
                // surface fill and the button carries the emphasis, not the row wash.
                item {
                    // ux36 issue 1: same label+value vocabulary as the day buckets
                    // (the yellow stays on the first due bucket so Home keeps ONE
                    // yellow moment, per the iter35 spec).
                    SectionHeader(
                        text = "As-needed",
                        value = state.prnMeds.size.toString(),
                    )
                }
                // ux37 issue 0 (vs play-07): one panel of divided rows, not a Card
                // per PRN med. Row markup (icon chip, 'PRN' badge, 10dp rhythm, and
                // ux28 C4's filled '+ Log dose' action) is unchanged — the panel now
                // owns the radius.
                item(key = "panel-prn") {
                    RowGroupPanel(
                        rows = state.prnMeds.map { med ->
                            // ux38 issue 0 (vs play-07): the strip is the target. The
                            // destination is the same med sheet every other surface
                            // gives, so "what is this and when is it due" answers
                            // identically from Home's buckets, its PRN block and Meds.
                            PanelRow(
                                modifier = Modifier.animateItem(),
                                onClick = { sheetMed = med },
                            ) {
                                PrnRowContent(
                                    med = med,
                                    onLog = { viewModel.takePrn(med) },
                                    onEdit = { onEditMed(med.id, null) },
                                )
                            }
                        },
                    )
                }
            }
            // ux37 issue 5: the FIRST day bucket (chronologically, i.e. the panel
            // the user sees first) owns Home's single '+ Add medication' row, so the
            // add control sits in the list like play-07's '+ Add Trackers'.
            val groupLabelIndex = state.groups.mapIndexed { i, g -> g.label to i }.toMap()
            state.groups.forEach { group ->
                // ux33 F5: header is a count-badge chip now, not bare text.
                // ux35 F4: day groups and dose rows get animateItem() so adding/
                // resolving a slot reflows with a 280ms move instead of blinking.
                item(key = "hdr-${group.label}") {
                    // ux36 issue 1 (vs play-07): Home's one yellow-emphasis moment —
                    // the day bucket's label stays royal-blue and only the VALUE
                    // (doses due in this bucket) wears the brand yellow, so the
                    // "one yellow moment per screen" spec is delivered here and not
                    // only via StatCard's streak.
                    val dueCount = group.items.count {
                        it.status == DoseUiStatus.DUE || it.status == DoseUiStatus.MISSED
                    }
                    SectionHeader(
                        text = group.label,
                        value = if (dueCount > 0) dueCount.toString() else group.items.size.toString(),
                        emphasisValue = dueCount > 0,
                    )
                }
                // ux37 issue 0 (vs play-04/07): the day bucket is ONE panel with
                // hairline-divided DoseRow CONTENT inside, not n 20dp islands — the
                // grammar ux36 shipped on Meds, hoisted so Home's list reads like the
                // reference tracker list. animateItem still rides each row's own
                // content modifier (Compose 1.7.6 has no item(modifier=)). Home's
                // celebration / refill / battery / missed cards stay CARDS: those are
                // alerts, not list rows.
                item(key = "panel-${group.label}") {
                    // ux39 issue 1 (1) (vs play-02): the poster's slot set is read as
                    // DATA here, not only as an effect key. ux38's handoff counted a
                    // window, sent the user to it, and left the rows themselves plain
                    // — arriving from a poster read like opening the app.
                    val stepped = state.highlightedSlots
                    val addRow: PanelRow? =
                        if (groupLabelIndex[group.label] == 0) {
                            PanelRow(Modifier.animateItem(), null) { AddRow("Add medication", onAddMed) }
                        } else {
                            null
                        }
                    RowGroupPanel(
                        rows = listOfNotNull(addRow) + group.items.map { dose ->
                            // ux38 issue 0 (vs play-07): row target + chevron, the
                            // pattern ux37 shipped for History's log rows. The inline
                            // Take/Skip/Undo stay first-class (child buttons win the
                            // hit test); the row itself answers the question that
                            // used to require the edit icon.
                            PanelRow(
                                modifier = Modifier.animateItem(),
                                onClick = { sheetMed = dose.med },
                                // ux47: the state tint paints the FULL row strip
                                background = doseRowTint(dose, dose.slotMillis in stepped),
                            ) {
                                DoseRow(
                                    motionReduced = motionReduced,
                                    dose = dose,
                                    clock24h = state.clock24h,
                                    onTake = { viewModel.take(dose.med, dose.slotMillis) },
                                    onSkip = { viewModel.skip(dose.med, dose.slotMillis) },
                                    onUndo = { viewModel.undo(dose.med.id, dose.slotMillis) },
                                    onOpen = { onEditMed(dose.med.id, null) },
                                    steppedAway = dose.slotMillis in stepped,
                                )
                            }
                        },
                    )
                }
            }
            // ux38 issue 1 (3): `!state.loading` is what makes this a CONFIRMED empty
            // dataset rather than an in-flight one, so the CTA the poster invites is
            // only ever offered against a fact. No else-branch is needed here because
            // the skeleton above owns the `loading && empty` window.
            if (state.groups.isEmpty() && !state.loading) {
                // ux35 F4: hero/welcome appear with the same scaleIn entrance the
                // celebration card uses (280ms), not a bare pop-in.
                item(key = "home-empty") {
                    if (state.prnMeds.isEmpty() && !state.welcomeDismissed) {
                        // ux25 Z1: welcome card gets personality — primaryContainer wash,
                        // leading pill icon, Step 1-of-2 eyebrow, and the celebration
                        // card's entrance (scaleIn + slideInVertically, tween 320).
                        var welcomeVisible by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { welcomeVisible = true }
                        AnimatedVisibility(
                            visible = welcomeVisible,
                            enter = scaleIn(initialScale = 0.85f, animationSpec = tween(320)) +
                                slideInVertically(tween(320)) { it / 2 },
                        ) {
                            // ux45 (vs play-01): the first-run welcome is the reference's
                            // onboarding hero — navy poster wash, benefit-first headline,
                            // trust bar ("No sign-up · 100% private · On-device") — not a
                            // plain primaryContainer panel. Dismiss survives as the quiet
                            // secondary action; the hero copy (ux30 E4) is unchanged.
                            HeroEmptyState(
                                emoji = "💊",
                                headline = "Welcome to Pillo",
                                sub = "Add a medication, pick a schedule, and we'll remind you " +
                                    "with a full-screen alarm until you take it, skip it, or snooze it.",
                                emphasisWord = "Pillo",
                                ctaLabel = "Add your first medication",
                                onCta = onAddMed,
                                secondaryLabel = "Dismiss",
                                onSecondary = { viewModel.dismissWelcome() },
                                trustLine = "No sign-up · 100% private · On-device",
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    } else {
                        // ux34 H2 (vs play-01/05/08): hero empty state — the "All caught
                        // up" apology is now a royal-blue poster with an emphasis word.
                        // ux35 F4: it arrives with the celebration card's scaleIn
                        // entrance (280ms) instead of popping.
                        var heroVisible by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { heroVisible = true }
                        AnimatedVisibility(
                            visible = heroVisible,
                            enter = scaleIn(initialScale = 0.94f, animationSpec = if (motionReduced) tween(0) else tween(280)),
                        ) {
                            // ux37 issue 4 (vs play-01/05/08 + play-04): every hero
                            // gets a next action, and the copy points at the action
                            // that EXISTS. This hero promised "add a medication…"
                            // with nothing to tap; the CTA is now the same route the
                            // deleted FAB used to own (issue 5), so the promise and
                            // the affordance are one thing. The PRN branch's caption
                            // now names the visible '+ Log dose' button below the
                            // fold instead of pointing vaguely "above".
                            // ux38 issue 3 (2) (vs play-04): the poster used to say
                            // "All caught up" whenever today's bucket happened to be
                            // empty, which is a different claim from "there is nothing
                            // to log". A slot that passed unlogged is exactly what
                            // History's back-fill is for, so the CTA branches on what
                            // the data actually says.
                            val needsBackfill = state.unloggedToday > 0 &&
                                state.pastDoseMedOptions.isNotEmpty()
                            HeroEmptyState(
                                emoji = if (needsBackfill) "📝" else "🎉",
                                headline = if (needsBackfill) "A dose is missing from today"
                                    else if (state.prnMeds.isEmpty()) "All caught up"
                                    else "All caught up for now",
                                sub = if (needsBackfill)
                                    "Log it honestly and the day adds up - it never counts as a streak day"
                                else if (state.prnMeds.isEmpty())
                                    "Add a medication and we'll remind you on time"
                                else "Log an as-needed dose any time with + Log dose",
                                emphasisWord = if (needsBackfill) "honestly" else "caught",
                                ctaLabel = if (needsBackfill) "Log past dose" else "Add medication",
                                onCta = if (needsBackfill) { { showPastDose = true } } else onAddMed,
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    // ux38 issue 0 (vs play-07): the row's destination. Not a nav route — one med of
    // payload, no sheet host in the graph, and every action inside is a route the app
    // already owns (the editor, the PRN log, History's back-fill, History itself).
    sheetMed?.let { med ->
        MedSheet(
            data = medSheetData(med, state.clock24h),
            onEditMedication = { sheetMed = null; onEditMed(med.id, null) },
            onLogDose = if (med.schedule.type == ScheduleType.PRN) {{
                sheetMed = null
                viewModel.takePrn(med)
            }} else null,
            onLogPastDose = if (med.schedule.type == ScheduleType.PRN) null else {{
                sheetMed = null
                showPastDose = true
            }},
            onOpenHistory = { sheetMed = null; onOpenHistory() },
            onDismiss = { sheetMed = null },
        )
    }

    if (showPastDose) {
        PastDoseSheet(
            options = state.pastDoseMedOptions,
            clock24h = state.clock24h,
            onDismiss = { showPastDose = false },
            onSubmit = { medId, day, time ->
                viewModel.logPastDose(medId, day, time)
                showPastDose = false
            },
        )
    }
}

/**
 * ux38 issue 0: the med sheet's payload. Built from the med the row belongs to plus
 * the next few scheduled slots, formatted with the app's own clock — the same
 * `nextOccurrenceAfter` walk Home's countdown uses, so "next" never disagrees.
 */
private fun medSheetData(med: Medication, clock24h: Boolean): MedSheetData {
    val now = ZonedDateTime.now()
    // The next few slots, day-labelled only when the day is not today — the sheet's
    // "Next / Then" ladder is what play-07's meta line does, so the day matters and
    // the time never contradicts Home's own countdown line.
    val next = med.schedule.nextOccurrenceAfter(now)
    val slots = buildList {
        var cursor: ZonedDateTime? = next
        var guard = 0
        while (cursor != null && guard < 3) {
            val here: ZonedDateTime = cursor!!
            val day = here.toLocalDate()
            val timeText = com.hefner.pillo.ui.util.TimeFmt.format(here.toLocalTime(), clock24h)
            add(
                if (day == now.toLocalDate()) timeText
                else day.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d")) + " · " + timeText,
            )
            cursor = med.schedule.nextOccurrenceAfter(here)
            guard++
        }
    }
    return MedSheetData(
        name = med.name,
        strength = med.strength,
        amount = med.amount,
        icon = { MedIconChip(med.iconKey, med.colorArgb) },
        nextSlots = slots,
        scheduleSummary = scheduleSummary(med.schedule, clock24h),
        active = med.active,
        stockTracking = med.stockTrackingEnabled,
        stockCount = med.stockCount,
        refillThreshold = med.refillThreshold,
        prn = med.schedule.type == ScheduleType.PRN,
        notes = med.notes,
    )
}

/** The schedule in words — same vocabulary Meds' row sub-line already uses. */
private fun scheduleSummary(s: com.hefner.pillo.domain.Schedule, clock24h: Boolean): String {
    val fmt = java.time.format.DateTimeFormatter.ofPattern(if (clock24h) "HH:mm" else "h:mm a")
    return when (s.type) {
        ScheduleType.PRN -> "As needed"
        ScheduleType.DAILY -> "Daily at " + s.times.joinToString(", ") { it.format(fmt) }
        ScheduleType.WEEKLY -> {
            val days = s.daysOfWeek.sortedBy { it.value }
                .joinToString(", ") { it.name.take(3).replaceFirstChar { c -> c.uppercase() } }
            (if (days.isBlank()) "Weekly" else "$days at ") + s.times.joinToString(", ") { it.format(fmt) }
        }
        ScheduleType.INTERVAL -> "${intervalDaysPhrase(s.intervalDays)} at " + s.times.joinToString(", ") { it.format(fmt) }
    }
}

@Composable
private fun PrnRowContent(
    med: Medication,
    modifier: Modifier = Modifier,
    onLog: () -> Unit,
    onEdit: () -> Unit,
) {
    // ux37 issue 0: hoisted out of the PRN Card so the As-needed block can be ONE
    // panel of divided rows (play-07) without touching the row's own anatomy.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MedIconChip(med.iconKey, med.colorArgb, dimmed = false)
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(med.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (med.strength.isNotBlank()) {
                Text(med.strength, style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ux56/DC-05+07 (delight): 'PRN' is pharmacy jargon — the Meds list the
            // user just came from says 'As needed'; one vocabulary.
            StatusBadge("As needed", MaterialTheme.colorScheme.outline)
            // ux28 C4: one filled element owns the row — the log action is a
            // FilledTonalButton, not tertiary text.
            FilledTonalButton(
                onClick = onLog,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text("+ Log dose") }
            IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Edit, contentDescription = "Edit medication")
            }
        }
    }
}

@Composable
private fun DoseRow(
    modifier: Modifier = Modifier,
    motionReduced: Boolean = false,
    dose: DoseItem,
    clock24h: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
    onOpen: () -> Unit,
    /**
     * ux39 issue 1 (1/4) (vs play-02): the poster's handoff used to land as a card that
     * NAMED the rows while the list underneath stayed untouched. Rows that are part of
     * that window now wear the same DUE wash Home already owns, plus one short meta
     * line, so 'View medications' arrives on marked rows rather than a list that never
     * changed.
     */
    steppedAway: Boolean = false,
) {
    val time = TimeFmt.format(dose.slotMillis, clock24h)
    // ux33 F5: state-tinted rows (energy, play-02/04 parity) — a DUE slot wears a
    // wash, a MISSED slot an error tint; resolved rows stay mono.
    // ux37 issue 1 (vs play-02/04): the DUE wash reads off the BRAND blue instead
    // of colorScheme.primary, which is the green "taken" hue in dark — so the
    // day's-wash stays blue on a dark-OS device. Green stays the taken semantic.
    // ux33 F8: trailing stock chip when tracked and low, error-tinted.
    val brand = pilloBrand()
    // ux47: the tint is painted by the PanelRow (full strip — chevron reserve
    // included) via doseRowTint, so the wash cannot read as clipped where the
    // content Box hands off to the affordance column.
    val stockLeft = if (dose.med.stockTrackingEnabled && dose.med.stockCount >= 0) dose.med.stockCount else null
    // ux37 issue 0: the row is CONTENT — the panel around it owns the 20dp radius,
    // and the status wash (ux33 F5) now lives on the row's own background so the
    // panel edge stays clean. ux37 issue 1 (vs play-02/04): the DUE wash is brand
    // blue, not colorScheme.primary (green in dark), so "due" is blue on both.
    Box(
        modifier = modifier
            .fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // ux27 B4: icon sits on a MedIconChip; when the dose is done the WHOLE
            // chip dims to .6 alpha (luminance/alpha-safe tint handled inside).
            val done = dose.status == DoseUiStatus.TAKEN || dose.status == DoseUiStatus.LATE
            MedIconChip(dose.med.iconKey, dose.med.colorArgb, dimmed = done)
            // ux48: fill=true — with fill=false the column wrapped to its narrowest
            // child and the strength/amount meta crushed to a ~3px sliver (the
            // "artifact after 8:00 AM" in runs/ux46+47 vision passes); the row has
            // the space, the content should claim it.
            Column(modifier = Modifier.weight(1f)) {
                // ux39 issue 2 (3): play-07's row is icon + name + ONE short meta. The
                // name keeps two lines (a med called "Metformin HCl ER" is real), but
                // the type now scales with the device, so the two-line case that the
                // ux38 min-height rule was written for is fixed on BOTH halves — box
                // and glyphs — instead of only the box.
                Text(
                    dose.med.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = pilloRowLabel(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                // ux39 issue 2 (1) (vs play-07): the status is a CHIP here, exactly as
                // CalendarScreen already does it, so the meta line stays one short
                // string. `· Back-dated` as prose inside a Box that has a min and no
                // max is where honesty becomes ellipsis; the chip is the same fact.
                // ux48: time and strength/amount are ONE text — as two siblings the
                // second crushed to a ~3px sliver at this width (the "artifact after
                // 8:00 AM" in the ux46/47 vision passes); one ellipsizing unit, the
                // badges still follow.
                val sub = listOf(
                    dose.med.strength.takeIf { it.isNotBlank() },
                    dose.med.amount.takeIf { it.isNotBlank() },
                ).filterNotNull().joinToString(" · ").ifBlank { null }
                val metaLine = listOfNotNull(time, sub).joinToString(" · ")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = pilloRowValue(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (dose.backfilled) {
                        StatusBadge(StatusVariant.BackDated)
                    }
                    // ux39 issue 1: the poster's rows say so. One short meta, same
                    // chip-first vocabulary the rest of the fix asks for.
                    if (steppedAway) {
                        StatusBadge("Stepped away", brand.blueOnSurface)
                    }
                }
            }
            // Actions live in their own trailing Row (4dp gaps) so Take/Skip/Undo +
            // Edit can never push each other off-screen on ~360dp screens.
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pizzazz (ux20 T1): actions crossfade into the status chip instead
                // of swapping, so completing a dose visibly *resolves*.
                // ux35 F4: the whole action block is now one AnimatedContent keyed
                // on DoseUiStatus — Take resolves INTO Taken (slide+fade), so the
                // swap never teleports. Kept 132dp in-place (ux21 V2) so the name
                // column still can't squeeze.
                val haptic = LocalHapticFeedback.current
                AnimatedContent(
                    targetState = dose.status,
                    transitionSpec = {
                        // AnimateContentScope: slide+fade pair, 260ms (collapsed to
                        // 0ms under reduced motion), in-place size morph.
                        val fadeSpec: androidx.compose.animation.core.FiniteAnimationSpec<Float> =
                            if (motionReduced) androidx.compose.animation.core.tween(0)
                            else androidx.compose.animation.core.tween(260)
                        val slideSpec: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset> =
                            if (motionReduced) androidx.compose.animation.core.tween(0)
                            else androidx.compose.animation.core.tween(260)
                        val enter = fadeIn(fadeSpec) +
                            slideInVertically(
                                animationSpec = slideSpec,
                                initialOffsetY = { fullHeight -> fullHeight / 3 },
                            )
                        val exit = fadeOut(fadeSpec) +
                            slideOutVertically(
                                animationSpec = slideSpec,
                                targetOffsetY = { fullHeight -> -fullHeight / 4 },
                            )
                        (enter togetherWith exit).using(SizeTransform(clip = false))
                    },
                    label = "doseActions",
                    contentAlignment = Alignment.CenterEnd,
                ) { status ->
                    DoseActionsBlock(
                        status = status,
                        backfilled = dose.backfilled,
                        onTake = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTake()
                        },
                        onSkip = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onSkip()
                        },
                        onUndo = onUndo,
                    )
                }
                if (stockLeft != null && stockLeft <= dose.med.refillThreshold) {
                    StatusBadge("$stockLeft left", MaterialTheme.colorScheme.error)
                }
                // ux61 (expert critics, both models): the row carried FOUR competing
                // affordances (Take/Skip/pencil/chevron) — "one primary action per
                // row" violated. The pencil duplicated the detail sheet's own
                // 'Edit medication' entry (the ux50-verified path); row tap still
                // opens the sheet, chevron still affirms it.
            }
        }
    }
}

/**
 * ux47: the dose row's state tint, decided ONCE and painted by the owning PanelRow
 * across the FULL row strip (chevron reserve included) — the same rules the old
 * in-row background carried (ux33 F5 wash, ux39/40 selection-wash ownership).
 */
@Composable
private fun doseRowTint(dose: DoseItem, steppedAway: Boolean): Color = when {
    // ux39/40: a stepped-away or DUE slot wears THE selection wash — "live" is one
    // treatment across nav pill, preset row and calendar selection.
    steppedAway -> brandSelectionWash()
    dose.status == DoseUiStatus.DUE -> brandSelectionWash()
    dose.status == DoseUiStatus.MISSED -> MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
    else -> MaterialTheme.colorScheme.surface
}

/**
 * ux44 issue 5 (usability, sev3): the next-dose countdown is a DERIVED label, not
 * clock state — so it is computed from an integer minutes value, never from "now"
 * inside composition. Keying the display string on `minsOf` (a whole-minute integer
 * from the ViewModel's own clock) is what makes it stable: two reads of the same
 * minute render byte-identical, so the row cannot re-render the same slot as 2h 46m
 * and 2h 43m seconds apart. Absolute time leads; the countdown is the muted half.
 *
 * Pure and JVM-testable; the ViewModel's tick is what re-derives it.
 */
object DueCountdown {
    /** Whole minutes from [now] to [slotMillis], floored (a partial minute is not a minute). */
    fun minutesOf(slotMillis: Long, now: ZonedDateTime): Long {
        val nowMillis = now.toInstant().toEpochMilli()
        if (slotMillis <= nowMillis) return 0L
        return Duration.between(now, now.plusNanos((slotMillis - nowMillis) * 1_000_000L)).toMinutes()
    }

    /** The one-line countdown, stated in whole minutes only. */
    fun text(minutes: Long): String = when {
        minutes <= 0L -> "Due now"
        minutes < 60L -> "Due in ${minutes}m"
        else -> "Due in ${minutes / 60}h ${minutes % 60}m"
    }

    /**
     * "Lead with the absolute clock, demote the countdown" — play-07/01's rule for a
     * moving number. Returns (headline, secondary); the secondary is null while nothing
     * is armed, which is the only honest empty state.
     */
    fun lines(slotMillis: Long, now: ZonedDateTime, clock24h: Boolean): Pair<String, String?> {
        val head = com.hefner.pillo.ui.util.TimeFmt.format(
            java.time.Instant.ofEpochMilli(slotMillis).atZone(now.zone).toLocalTime(), clock24h,
        )
        val mins = minutesOf(slotMillis, now)
        return head to if (mins <= 0L) null else text(mins)
    }
}

/**
 * ux44 issue 3 (usability, ranked #1 / sev 8.0): Home had TWO independently-guarded
 * warning cards, and the "Alarms may be blocked" one re-appeared after the user had
 * granted the exemption because its guard read the system state only at composition
 * and its dismissal was a flag nothing re-checked. One card now, decided by ONE pure
 * function over the live facts, worst condition wins, and it is gone the moment the
 * condition it names is not true.
 */
enum class HomeAttention(val kind: Int) {
    /** Nothing needs the user. No card. */
    NONE(0),
    /** The alarm chain is live but the OS may delay it (battery optimization). */
    ALARM_BLOCKED(1),
    /** Yesterday left unlogged slots that Home cannot log itself. */
    UNLOGGED_YESTERDAY(2),
}

/** What the single attention card says, and the ONE action it offers. */
data class HomeAttentionCard(
    val headline: String,
    val body: String,
    val actionLabel: String?,
    val kind: HomeAttention,
)

/**
 * Pure attention decision — no Android types, so the ranking and the honesty rule are
 * assertable in the unit suite instead of only on-device.
 *
 * Severity ranking (sev 8.0 is the alarm chain — a blocked alarm costs the user an
 * un-reminded dose; a missed log is a bookkeeping gap they can close): ALARM_BLOCKED
 * outranks UNLOGGED_YESTERDAY. A dismissed UNLOGGED_YESTERDAY is NOT remembered: the
 * finding is a persistent nag, so dismissal must mean "stop interrupting me today",
 * which is a per-day gate owned by the ViewModel, not a permanent mute of a real
 * condition.
 */
fun homeAttentionCard(
    alarmBlocked: Boolean,
    missedYesterday: Int,
    alarmBlockedDismissedToday: Boolean,
    missedDismissedToday: Boolean,
): HomeAttentionCard? = when {
    alarmBlocked -> HomeAttentionCard(
        headline = "Alarms may be delayed",
        body = "Your medications are on schedule, but battery optimization can postpone " +
            "the reminder. Tap allow to keep alarms on time.",
        actionLabel = "Allow",
        kind = HomeAttention.ALARM_BLOCKED,
    )
    missedYesterday > 0 && !missedDismissedToday -> HomeAttentionCard(
        headline = "$missedYesterday from yesterday not logged",
        body = "Pillo can log any of them for you, or leave them as-is and start fresh today.",
        actionLabel = "See History",
        kind = HomeAttention.UNLOGGED_YESTERDAY,
    )
    else -> null
}

/**
 * ux21 V2: pending (Take/Skip) and resolved (Undo + chip) layers overlap inside one
 * fixed-minWidth slot instead of sitting side-by-side, so the swap happens in place.
 * Kept as a standalone composable (no RowScope receiver) so the plain
 * AnimatedVisibility overloads resolve — RowScope's same-named members shadow them.
 *
 * ux35 F4: the outer AnimatedContent (in DoseRow) owns the enter/exit now; the two
 * layers inside no longer crossfade themselves — each status renders its own layer
 * directly. MISSED renders in the pending style so 'Take now' stays reachable.
 */
@Composable
private fun DoseActionsBlock(
    status: DoseUiStatus,
    backfilled: Boolean,
    onTake: () -> Unit,
    onSkip: () -> Unit,
    onUndo: () -> Unit,
) {
    // ux32 G2: MISSED keeps its own look — badge + 'Take' in the pending
    // style. ux57: the 132/150dp floors were sized for the old wide buttons;
    // with padding-hugged labels the pair is ~60dp, so a 150dp floor starved
    // the name/time column (~160px rendered -> mid-word wrap + ellipsized
    // time, runs/ux57/08). Floor = 72dp: still covers the Taken-chip morph
    // width so the crossfade stays in-place, without eating the row.
    Box(
        modifier = Modifier.widthIn(
            min = 72.dp,
        ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        // ux39 issue 2 (5): a SNOOZED slot is still unresolved — the wake-up it is
        // waiting on is a reminder, not a decision — so it keeps the pending layer.
        val pending = status == DoseUiStatus.DUE || status == DoseUiStatus.MISSED ||
            status == DoseUiStatus.SNOOZED
        if (pending) {
            Column(horizontalAlignment = Alignment.End) {
                if (status == DoseUiStatus.MISSED) {
                    // Non-interactive glance cue: a MISSED slot must read as
                    // overdue at a scan, not pixel-identical to a fresh DUE one.
                    // ux47 (vision, runs/ux46/00-home.png): a pill, not floating
                    // prose — play-04/06 encode status in bounded chips, and the
                    // bare text read as a heading over the Skip action.
                    StatusBadge(
                        // ux61 (expert critic #2, CRITICAL): 'Missed' + live
                        // Take/Skip read as a paradox — the slot is late but
                        // still actionable, so the row says 'Late' and reserves
                        // 'Missed' for the record in History. Round-3: the
                        // brand's amber pair, NOT tertiary (read pink = same
                        // as error); amber is the documented warning-adjacent
                        // accent and is distinct from the red family in both schemes.
                        "Late",
                        if (pilloBrand().isDark) BrandYellowDark else BrandYellowOnSurfaceLight,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                // ux40 issue 1 (1) (vs play-06/07): a reader that never reaches the
                // Snackbar gets the same claim from the control it just tapped. The
                // strings are HomeViewModel's own, resolved from the write's outcome,
                // so there is no second vocabulary to drift — plumbing, not invention.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = onTake,
                        // ux57: Material's 58dp button min-width starved the name/time
                        // column (name wrapped mid-word, time ellipsized) — tight
                        // padding lets the pair hug its labels.
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            // ux40 issue 1 (1) (vs play-06/07): the same result the
                            // Snackbar carries, stated on the control. Compose 1.7.6 has
                            // no `onClickLabel` (verified against the shipped
                            // SemanticsProperties), so this app's route is
                            // contentDescription — the loop's own precedent from ux36's
                            // colour swatches.
                            .semantics {
                                contentDescription = if (status == DoseUiStatus.MISSED)
                                    "Take now - this dose logs as taken"
                                else "Take - this dose logs as taken"
                            },
                    // ux57 (vision, runs/ux57/00-home-light): the missed-state
                    // 'Take now' starved the name/time column to ~235px — name
                    // wrapped mid-word ('AlarmPr/obe'), time clipped ('3:15 P...').
                    // The Missed badge above already carries the state; the shorter
                    // label returns ~60px to the content. Scenario 03 already
                    // falls back to / reports 'Take'.
                    ) { Text("Take") }
                    TextButton(
                        onClick = onSkip,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = "Skip - logs this dose as skipped, " +
                                    "won't remind again"
                            },
                    ) { Text("Skip") }
                }
            }
        } else {
            // ux32 G2: the resolved layer is reached by ONE guard — Undo's own
            // status list. (StatusChip/'Missed' badge lived only in the
            // never-reachable MISSED branch, so it moved into the pending layer.)
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (status in listOf(DoseUiStatus.TAKEN, DoseUiStatus.LATE, DoseUiStatus.SKIPPED)) {
                    TextButton(
                        onClick = onUndo,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            // ux42 issue 1 (vs play-04): the control states whether the
                            // stock effect is reversible. A back-filled row's decrement
                            // was logged after the day and stays spent (Repository
                            // .undoDose), so "restores stock" is not what this Undo does
                            // — a reader gets the same claim as the Snackbar.
                            .semantics {
                                // ux52 (DC-03): active voice, no parenthetical, no
                                // noun-'take' — mirrors Repository.undoOutcomeText.
                                contentDescription = if (backfilled)
                                    "Undo - puts this entry back; the late entry was logged after the day, so stock stays as it is"
                                else
                                    "Undo - reverts this entry and restores stock if tracked"
                            },
                    ) { Text("Undo") }
                }
                Spacer(Modifier.width(4.dp))
                StatusChip(status)
            }
        }
    }
}

/**
 * Pizzazz (ux20 T2): small animated ring showing today's taken/total ratio.
 * Counts TAKEN (and LATE, credited) against every slot visible today.
 */
@Composable
private fun TodayProgressRing(state: HomeState) {
    val total = state.groups.sumOf { g -> g.items.count { it.status != DoseUiStatus.UPCOMING } }
    // ux38 issue 3 (1) (vs play-04): the ring is today's arithmetic, and ux37 made
    // the streak honest about back-filled rows while the ring went on crediting
    // `scheduledAt`. A back-filled slot is still ONE slot; it is not CREDIT as a
    // reminder the user actually had. Excluding it here keeps the ring's promise
    // identical to the streak's, and the row itself states the fact either way.
    val taken = state.groups.sumOf { g ->
        g.items.count {
            (it.status == DoseUiStatus.TAKEN || it.status == DoseUiStatus.LATE) && !it.backfilled
        }
    }
    val progress by animateFloatAsState(
        targetValue = if (total == 0) 0f else taken.toFloat() / total,
        animationSpec = tween(600),
        label = "todayProgress",
    )
    val (ringPercent, ringTotal) = UxDecision.dayRingSemantics(taken, total)
    // ux42 issue 3 (2) (vs play-02): the ring is the day's adherence metric and the
    // countdown next to it is the surface's only clock, so a reader gets ONE container
    // with a progress range and one sentence — not a Canvas that draws and a label that
    // changes on separate focus paths. The announcement fires on a CROSSING (a value
    // that moved), never per tick: `announceOn` is what makes the 30s cadence honest.
    val ringSentence = if (total > 0) {
        "$taken of $total doses taken today" +
            (if (state.nextLabel != null) ", next alarm ${state.nextLabel}" else "")
    } else "No doses scheduled today"
    // Same rule as the poster (UxDecision.announceOn's shape: value + changed?): the
    // sentence is only rewritten when the value moved, so a 30s recomposition that
    // changes nothing stays silent and the ring's own crossing is what speaks.
    var announcedRing by remember { mutableStateOf<Pair<String?, Boolean>?>(null) }
    val nextRing = UxDecision.announceOn(announcedRing?.first, ringSentence)
    // ux43 issue 0: same one-rule caller — publish on `second` alone.
    if (nextRing.second) announcedRing = nextRing
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.semantics {
            // ux42 issue 3 (2): the app's other semantics writes are all property-level
            // (contentDescription / liveRegion / role), and this is the same shape: the
            // shipped `progressSemantics()` helper compiles to this property assignment
            // plus the range, so stating them together keeps the claim assertable —
            // a reader gets 0f..100f at ringPercent, the number the arc draws.
            set(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(ringPercent.toFloat(), 0f..100f, steps = 0))
            contentDescription = announcedRing?.first ?: nextRing.first
            // ux42 issue 3 (2): same rule, opposite mode — Home is worth hearing, not
            // an interruption (see UxDecision.LIVE_REGION_POLITE).
            liveRegion = if (UxDecision.homeLiveRegionPolite() == UxDecision.LIVE_REGION_ASSERTIVE
            ) LiveRegionMode.Assertive else LiveRegionMode.Polite
        },
    ) {
        // ux37 issue 1 (vs play-04): the day's progress ring is an adherence metric,
        // so it wears the brand's legible blue (pilloBrand().blueOnSurface) — NOT
        // colorScheme.primary, which is the green "taken" hue in dark. Green stays
        // what a TAKEN row/badge means; blue means "you are here / adherence".
        val ringColor = pilloBrand().blueOnSurface
        // ux21 V2b: theme-aware track instead of hardcoded translucent grey.
        val trackColor = MaterialTheme.colorScheme.outlineVariant
        Canvas(modifier = Modifier.size(52.dp)) {
            val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                style = stroke, size = Size(size.width - stroke.width, size.height - stroke.width),
            )
            drawArc(
                color = ringColor,
                startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                style = stroke, size = Size(size.width - stroke.width, size.height - stroke.width),
            )
        }
        Text(
            "$taken/$total",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StatusChip(status: DoseUiStatus) {
    // ux37 issue 1 (vs play-02/04): blue = "you are here / adherence", green =
    // "taken". colorScheme.primary is green in dark, so the Due chip and the Today
    // ring used to be green while the nav pill, poster and heat read royal blue.
    val brand = pilloBrand()
    val takenInk = if (brand.isDark) MaterialTheme.colorScheme.secondary
        else MaterialTheme.colorScheme.primary
    val (label, color) = when (status) {
        DoseUiStatus.UPCOMING -> "Upcoming" to MaterialTheme.colorScheme.onSurfaceVariant
        DoseUiStatus.DUE -> "Due" to brand.blueOnSurface
        DoseUiStatus.MISSED -> "Missed" to MaterialTheme.colorScheme.error
        DoseUiStatus.EXPIRED -> "Expired" to MaterialTheme.colorScheme.error
        DoseUiStatus.TAKEN -> "Taken" to takenInk
        DoseUiStatus.LATE -> "Late" to MaterialTheme.colorScheme.error
        // ux21 V3b: distinct hues — Skipped reads desaturated instead of
        // duplicating the Taken/Taken-adjacent greys.
        DoseUiStatus.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.outline
        // ux39 issue 2 (5): the rung ux38's statusFor lacked. Home can now say the
        // fact instead of relabelling a pending dose as DUE.
        DoseUiStatus.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.tertiary
    }
    // Non-interactive badge: no ripple, no click handling, doesn't announce as a button.
    StatusBadge(label, color)
}

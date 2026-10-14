package com.hefner.pillo.ui

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.outlined.ListAlt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hefner.pillo.PilloApp
import com.hefner.pillo.data.SettingsStore
import com.hefner.pillo.ui.calendar.CalendarScreen
import com.hefner.pillo.ui.history.HistoryScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hefner.pillo.ui.home.PlanLaunch
import com.hefner.pillo.ui.home.HomeScreen
import com.hefner.pillo.ui.home.HomeViewModel
import com.hefner.pillo.ui.home.rememberMotionReduced
import com.hefner.pillo.ui.medit.MedEditScreen
import com.hefner.pillo.ui.meds.MedsScreen
import com.hefner.pillo.ui.settings.SettingsScreen
import com.hefner.pillo.ui.theme.PilloTheme
import com.hefner.pillo.ui.theme.pilloBrand
import com.hefner.pillo.ui.theme.panel
import com.hefner.pillo.ui.theme.brandSelectionWash
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally

class PilloMainActivity : ComponentActivity() {

    private var permsGranted by mutableStateOf(true)
    private var needNotif by mutableStateOf(false)
    private var needExact by mutableStateOf(false)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshPerms() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPerms()
        // ux38 issue 2 (c): a cold start arrives here, not via onNewIntent.
        offerPlanSlots(intent)
        setContent {
            val settings = PilloApp.get()?.container?.settings
            val snapshot by (settings?.flow ?: remember {
                MutableStateFlow(SettingsStore.Snapshot())
            }).collectAsStateWithLifecycle()
            PilloTheme(themeMode = snapshot.themeMode, dynamicColor = snapshot.dynamicColor) {
                val nav = rememberNavController()
                PilloScaffold(nav)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPerms()
    }

    /**
     * ux38 issue 2 (c) (vs play-02): the alarm's "View medications" used to be a bare
     * launch that landed on ordinary Home, which is not the window the poster counted.
     * The day + slot set ride on the intent now, and Home reads them on its next
     * composition. Parked outside the Activity because the screen's ViewModel is
     * created lazily inside the composition, and a cold start reaches the composable
     * before (or without) any second intent delivery.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        offerPlanSlots(intent)
    }

    /** ux38 issue 2 (c): parks the poster's window for Home's next composition. */
    private fun offerPlanSlots(intent: Intent?) {
        val slots = intent?.getLongArrayExtra(
            com.hefner.pillo.alarm.AlarmActivity.EXTRA_PLAN_SLOTS,
        )?.toList().orEmpty()
        val meds = intent?.getLongArrayExtra(
            com.hefner.pillo.alarm.AlarmActivity.EXTRA_PLAN_MEDS,
        )?.toList().orEmpty()
        val day = intent?.getStringExtra(
            com.hefner.pillo.alarm.AlarmActivity.EXTRA_PLAN_DAY,
        )
        if (slots.isNotEmpty()) PlanLaunch.offer(slots, meds, day)
    }

    private fun refreshPerms() {
        needNotif = Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        val am = getSystemService(AlarmManager::class.java)
        needExact = Build.VERSION.SDK_INT >= 31 && am?.canScheduleExactAlarms() != true
        permsGranted = !needNotif && !needExact
    }

    @Composable
    private fun PilloScaffold(nav: NavHostController) {
        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route ?: "home"
        val showBar = !route.startsWith("edit")
        // ux35 F4: reduced-motion gate for the retuned route transition.
        val motionReduced = rememberMotionReduced()
        // ux34 M3: remember the tab-rank jump so the transition knows if the user moved
        // forward (slide in from the right) or backward (slide in from the left).
        val rankNow = tabRank(route)
        if (rankNow != lastTabRank) {
            lastTabForward = rankNow > lastTabRank
            lastTabRank = rankNow
        }
        Scaffold(
            bottomBar = {
                if (showBar) {
                    // ux34 M3 (vs play-04/07): floating bar — the stock full-bleed
                    // NavigationBar read as platform chrome; Pillo's surfaces float on
                    // rounded panels, so the bar now does too.
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        // ux39 issue 4 (2): named by its rung, not by the word that
                        // happens to resolve to 24. The bar is a panel.
                        shape = MaterialTheme.shapes.panel,
                        tonalElevation = 3.dp,
                        shadowElevation = 8.dp,
                        color = MaterialTheme.colorScheme.surface,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(72.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            // ux25 Z4: M3 icon-pair convention (outlined -> filled).
                            // ux34 M3: the selected icon wears a 44dp primaryContainer
                            // pill; the label shows ONLY when selected so five items
                            // never crowd the row.
                            NavTab(
                                selected = route == "home",
                                label = "Today",
                                onClick = { nav.navigate("home") { launchSingleTop = true; popUpTo("home") { inclusive = true } } },
                                onIcon = Icons.Filled.Home,
                                offIcon = Icons.Outlined.Home,
                            )
                            NavTab(
                                selected = route == "calendar",
                                label = "Calendar",
                                onClick = { nav.navigate("calendar") { launchSingleTop = true } },
                                onIcon = Icons.Filled.CalendarMonth,
                                offIcon = Icons.Outlined.CalendarMonth,
                            )
                            // ux24 Y4: Meds tab (ListAlt is already taken by History).
                            NavTab(
                                selected = route == "meds",
                                label = "Meds",
                                onClick = { nav.navigate("meds") { launchSingleTop = true } },
                                onIcon = Icons.Filled.Medication,
                                offIcon = Icons.Outlined.Medication,
                            )
                            NavTab(
                                selected = route == "history",
                                label = "History",
                                onClick = { nav.navigate("history") { launchSingleTop = true } },
                                onIcon = Icons.AutoMirrored.Filled.ListAlt,
                                offIcon = Icons.AutoMirrored.Outlined.ListAlt,
                            )
                            NavTab(
                                selected = route == "settings",
                                label = "Settings",
                                onClick = { nav.navigate("settings") { launchSingleTop = true } },
                                onIcon = Icons.Filled.Settings,
                                offIcon = Icons.Outlined.Settings,
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                nav,
                startDestination = "home",
                modifier = Modifier.padding(padding),
                // ux34 M3 (replaces the old symmetric 5%-slide near-no-op): a real
                // direction-aware push — the entering page slides in horizontally.
                // ux35 F4 (vs play-02/07): retuned per review — enter slides it/2..3it/4
                // (real travel, not a nudge) over it/3 on exit, both fades 240ms so
                // enter and exit overlap instead of the exit's fade ending early.
                // Direction logic (tabRank/lastTabForward) is exactly as shipped.
                enterTransition = {
                    if (motionReduced) {
                        fadeIn(tween(90))
                    } else {
                        slideInHorizontally(tween(240)) {
                            if (lastTabForward) (it * 3) / 4 else -(it / 2)
                        } + fadeIn(tween(240))
                    }
                },
                exitTransition = {
                    if (motionReduced) {
                        fadeOut(tween(90))
                    } else {
                        fadeOut(tween(240)) + slideOutHorizontally(tween(160)) {
                            if (lastTabForward) -it / 3 else it / 3
                        }
                    }
                },
                popExitTransition = {
                    if (motionReduced) {
                        fadeOut(tween(90))
                    } else {
                        fadeOut(tween(240)) + slideOutHorizontally(tween(160)) {
                            if (lastTabForward) it / 3 else -it / 3
                        }
                    }
                },
            ) {
                composable("home") {
                    // ux38 issue 2 (c): take the parked window exactly once, then let
                    // Home's own state drive everything from here.
                    val plan = remember { PlanLaunch.take() }
                    val homeViewModel: HomeViewModel = viewModel()
                    LaunchedEffect(plan) {
                        if (plan.first.isNotEmpty()) {
                            homeViewModel.showPlanWindow(plan.first, plan.second, plan.third)
                        }
                    }
                    // ux39 issue 1 (2) (vs play-02): the callout advertises "the first
                    // interaction anywhere clears it". ux38 could only clear it from
                    // the card's own two taps, so leaving Home and coming back kept the
                    // mailbox alive. Leaving the route is an interaction too, so it
                    // clears here — which is what the sentence always claimed.
                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching { homeViewModel.onHomeLeft() }
                        }
                    }
                    HomeScreen(
                        viewModel = homeViewModel,
                        onAddMed = { nav.navigate("edit?medId=0") },
                        onEditMed = { id, focus -> nav.navigate(if (focus == null) "edit?medId=$id" else "edit?medId=$id&focus=$focus") },
                        onOpenMeds = { nav.navigate("meds") { launchSingleTop = true } },
                        onOpenHistory = { nav.navigate("history") { launchSingleTop = true } },
                        showOnboarding = !permsGranted,
                        needNotif = needNotif,
                        needExact = needExact,
                        onRequestNotif = {
                            if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onOpenExactAlarmSettings = {
                            runCatching {
                                startActivity(
                                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                        .setData(android.net.Uri.parse("package:$packageName")),
                                )
                            }
                        },
                    )
                }
                composable(
                    route = "edit?medId={medId}&focus={focus}",
                    arguments = listOf(
                        navArgument("medId") { defaultValue = "0" },
                        navArgument("focus") { defaultValue = "" },
                    ),
                ) { entry ->
                    val medId = entry.arguments?.getString("medId")?.toLongOrNull() ?: 0L
                    val focus = entry.arguments?.getString("focus")?.takeIf { it.isNotBlank() }
                    MedEditScreen(medId = medId, focus = focus, onDone = { nav.popBackStack() })
                }
                composable("calendar") { CalendarScreen() }
                composable("meds") { MedsScreen(onEditMed = { id -> nav.navigate("edit?medId=$id") }) }
                composable("history") { HistoryScreen() }
                composable("settings") { SettingsScreen() }
            }
        }
    }
}

/** ux34 M3: tab order used by the direction-aware route transition. */
private fun tabRank(route: String): Int = when {
    route == "home" -> 0
    route == "calendar" -> 1
    route == "meds" -> 2
    route == "history" -> 3
    route == "settings" -> 4
    else -> 99
}

// Direction bookkeeping lives outside the composition; rank jumps are rare and
// idempotent, and the transition lambdas read them lazily.
private var lastTabRank = 0
private var lastTabForward = true

/**
 * ux34 M3 (vs play-04/07): floating-bar item — a weight(1f) cell in the 72dp bar,
 * the selected icon wearing a 44dp primaryContainer pill, and the label rendered
 * ONLY when selected so five items never crowd the row.
 */
@Composable
private fun RowScope.NavTab(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    onIcon: ImageVector,
    offIcon: ImageVector,
) {
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        // ux36 issue 1 (vs play-04): the SELECTED tab is the app's primary selection
        // cue, and play-04's selection is royal blue. colorScheme.primary is royal
        // blue in light (ux35 F0) but the green "taken" hue in dark, so the pill
        // turned green on a dark-OS device. It now wears pilloBrand().blue — the one
        // blue that is blue in both schemes — with the same white ink.
        val brand = pilloBrand()
        // ux40 issue 3 (3) (vs play-03): selection is ONE wash, and the nav pill is
        // one of its four consumers — 0.22 was this screen's private opinion.
        val pillFill = if (selected) brandSelectionWash() else Color.Transparent
        // ux49 (dark audit, runs/ux48/02-home-dark.png): the selected tab's ink wears
        // the legible-blue rung (blueOnSurface), not the bright fill blue — the same
        // two-rung rule the Due chip and progress ink already follow (ux37/43): the
        // bright blue is a FILL color and reads ~1.6:1 on the dark canvas.
        val iconInk = if (selected) brand.blueOnSurface
        else MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(pillFill, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val scale by animateFloatAsState(if (selected) 1.1f else 1f, tween(200), label = "nav$label")
            Icon(
                if (selected) onIcon else offIcon,
                contentDescription = null,
                tint = iconInk,
                modifier = Modifier.scale(scale),
            )
        }
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            // ux49: same legible-ink rung as the icon (see above).
            color = if (selected) brand.blueOnSurface else Color.Transparent,
        )
    }
}

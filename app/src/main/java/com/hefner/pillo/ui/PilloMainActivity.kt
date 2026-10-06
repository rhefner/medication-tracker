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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.draw.scale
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
import com.hefner.pillo.ui.home.HomeScreen
import com.hefner.pillo.ui.medit.MedEditScreen
import com.hefner.pillo.ui.meds.MedsScreen
import com.hefner.pillo.ui.settings.SettingsScreen
import com.hefner.pillo.ui.theme.PilloTheme
import kotlinx.coroutines.flow.MutableStateFlow

class PilloMainActivity : ComponentActivity() {

    private var permsGranted by mutableStateOf(true)
    private var needNotif by mutableStateOf(false)
    private var needExact by mutableStateOf(false)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshPerms() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshPerms()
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
        Scaffold(
            bottomBar = {
                if (showBar) {
                    NavigationBar {
                        // ux25 Z4: M3 icon pair convention — outlined = unselected,
                        // filled = selected. ListAlt uses its AutoMirrored pair.
                        // ux26 A2: selected icon scales 1.0 -> 1.1 (tween 200ms) so
                        // the bar animates with the page instead of teleporting.
                        val homeSel = route == "home"
                        NavigationBarItem(
                            selected = homeSel,
                            onClick = { nav.navigate("home") { launchSingleTop = true; popUpTo("home") { inclusive = true } } },
                            icon = {
                                val scale by animateFloatAsState(if (homeSel) 1.1f else 1f, tween(200), label = "navHome")
                                Icon(
                                    if (homeSel) Icons.Filled.Home else Icons.Outlined.Home,
                                    contentDescription = "Today",
                                    modifier = Modifier.scale(scale),
                                )
                            },
                            label = { Text("Today") },
                        )
                        val calSel = route == "calendar"
                        NavigationBarItem(
                            selected = calSel,
                            onClick = { nav.navigate("calendar") { launchSingleTop = true } },
                            icon = {
                                val scale by animateFloatAsState(if (calSel) 1.1f else 1f, tween(200), label = "navCalendar")
                                Icon(
                                    if (calSel) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth,
                                    contentDescription = "Calendar",
                                    modifier = Modifier.scale(scale),
                                )
                            },
                            label = { Text("Calendar") },
                        )
                        val medsSel = route == "meds"
                        NavigationBarItem(
                            selected = medsSel,
                            onClick = { nav.navigate("meds") { launchSingleTop = true } },
                            // ux24 Y4: Meds promoted to a 5th tab; pill icon (ListAlt is
                            // already taken by History) — material-icons-extended is on the classpath.
                            icon = {
                                val scale by animateFloatAsState(if (medsSel) 1.1f else 1f, tween(200), label = "navMeds")
                                Icon(
                                    if (medsSel) Icons.Filled.Medication else Icons.Outlined.Medication,
                                    contentDescription = "Meds",
                                    modifier = Modifier.scale(scale),
                                )
                            },
                            label = { Text("Meds") },
                        )
                        val histSel = route == "history"
                        NavigationBarItem(
                            selected = histSel,
                            onClick = { nav.navigate("history") { launchSingleTop = true } },
                            icon = {
                                val scale by animateFloatAsState(if (histSel) 1.1f else 1f, tween(200), label = "navHistory")
                                Icon(
                                    if (histSel) Icons.AutoMirrored.Filled.ListAlt else Icons.AutoMirrored.Outlined.ListAlt,
                                    contentDescription = "History",
                                    modifier = Modifier.scale(scale),
                                )
                            },
                            label = { Text("History") },
                        )
                        val setSel = route == "settings"
                        NavigationBarItem(
                            selected = setSel,
                            onClick = { nav.navigate("settings") { launchSingleTop = true } },
                            icon = {
                                val scale by animateFloatAsState(if (setSel) 1.1f else 1f, tween(200), label = "navSettings")
                                Icon(
                                    if (setSel) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Settings",
                                    modifier = Modifier.scale(scale),
                                )
                            },
                            label = { Text("Settings") },
                        )
                    }
                }
            },
        ) { padding ->
            NavHost(
                nav,
                startDestination = "home",
                modifier = Modifier.padding(padding),
                enterTransition = {
                    fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 20 }
                },
                exitTransition = {
                    fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 20 }
                },
            ) {
                composable("home") {
                    HomeScreen(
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

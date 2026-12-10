package com.scamalarm.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import com.scamalarm.app.onboarding.Onboarding
import com.scamalarm.app.ui.theme.SaColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.scamalarm.app.AppGraph
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import com.scamalarm.core.ReportWeek
import java.time.Instant
import java.time.ZoneId

enum class Route { Home, History, Settings, TestWarning }

/** The app shell: moves between screens with Back. Home and History read the phone's own records. */
@Composable
fun AppShell() {
    val context = LocalContext.current
    val graph = remember { AppGraph.from(context) }
    val now = remember { System.currentTimeMillis() }
    val zone = remember { ZoneId.systemDefault() }
    val weekStart = remember(now) { AppGraph.weekStart(now, zone) }
    val lastWeekStart = remember(now) { ReportWeek.previousStart(Instant.ofEpochMilli(now), zone).toEpochMilli() }
    val read = graph.db.read()
    val checked by remember(weekStart) { read.checkedInWeek(weekStart) }.collectAsState(0)
    val found by remember(weekStart) { read.foundSince(weekStart) }.collectAsState(0)
    val alerts by remember { read.alerts() }.collectAsState(emptyList())

    // Null until the saved settings are read (a moment at start-up).
    val settings by remember { graph.settings.flow }.collectAsState(null)

    var route by rememberSaveable { mutableStateOf(Route.Home) }
    ScamAlarmTheme {
        val s = settings
        if (s == null) {
            Box(Modifier.fillMaxSize().background(SaColors.Background))
            return@ScamAlarmTheme
        }
        if (!s.onboardingDone) {
            Onboarding(graph.settings, s)
            return@ScamAlarmTheme
        }
        BackHandler(enabled = route != Route.Home) { route = Route.Home }
        when (route) {
            Route.Home -> HomeScreen(checked, found, guardianName = s.guardianName, onSettings = { route = Route.Settings }, onHistory = { route = Route.History }, onTestWarning = { route = Route.TestWarning })
            Route.History -> HistoryScreen(HistoryData.items(alerts, now, weekStart, lastWeekStart, zone), onBack = { route = Route.Home }, onOpen = {})
            Route.Settings -> SettingsPlaceholder(onBack = { route = Route.Home })
            Route.TestWarning -> HighWarningOverlay(onOk = { route = Route.Home }, onWhy = { route = Route.Home }) { BlankAppBehind() }
        }
    }
}

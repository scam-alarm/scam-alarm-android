package com.scamalarm.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.scamalarm.app.ui.theme.ScamAlarmTheme

enum class Route { Home, History, Settings, TestWarning }

/** The app shell: moves between screens with Back. Real data comes in step 4. */
@Composable
fun AppShell() {
    var route by rememberSaveable { mutableStateOf(Route.Home) }
    ScamAlarmTheme {
        BackHandler(enabled = route != Route.Home) { route = Route.Home }
        when (route) {
            Route.Home -> HomeScreen(0, 0, guardianName = null, onSettings = { route = Route.Settings }, onHistory = { route = Route.History }, onTestWarning = { route = Route.TestWarning })
            Route.History -> HistoryScreen(emptyList(), onBack = { route = Route.Home }, onOpen = {})
            Route.Settings -> SettingsPlaceholder(onBack = { route = Route.Home })
            Route.TestWarning -> HighWarningOverlay(onOk = { route = Route.Home }, onWhy = { route = Route.Home }) { BlankAppBehind() }
        }
    }
}

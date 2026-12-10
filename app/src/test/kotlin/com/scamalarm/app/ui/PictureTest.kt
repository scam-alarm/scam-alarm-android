package com.scamalarm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.scamalarm.app.ui.components.ButtonKind
import com.scamalarm.app.ui.components.GuardianCard
import com.scamalarm.app.ui.components.HeadsUpWarning
import com.scamalarm.app.ui.components.MessageCard
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.PlanRow
import com.scamalarm.app.ui.components.Protection
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScamRow
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.components.StatusLine
import com.scamalarm.app.ui.components.StepDots
import com.scamalarm.app.ui.components.TaskCard
import com.scamalarm.app.ui.components.WarningPanel
import com.scamalarm.app.ui.components.WeekCard
import com.scamalarm.app.ui.shell.BlankAppBehind
import com.scamalarm.app.ui.shell.HistoryItem
import com.scamalarm.app.ui.shell.HighWarningOverlay
import com.scamalarm.app.ui.shell.HistoryScreen
import com.scamalarm.app.ui.shell.HomeKind
import com.scamalarm.app.ui.shell.HomeScreen
import com.scamalarm.app.ui.shell.HomeState
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.RobolectricTestRunner

/** Renders the design system at the canvas phone size (390 x 844) so it can be checked against the canvas. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class PictureTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { ScamAlarmTheme { content() } }
        compose.onRoot().captureRoboImage("build/pictures/$name.png")
    }

    private val scams = listOf(
        HistoryItem(1, SourceApp.WhatsApp, "WhatsApp", "Hi Mum, new number…", "Today 14:32", Risk.High, "This week"),
        HistoryItem(2, SourceApp.Sms, "Messages", "Royal Mail: your parcel is on hold, pay £1.99", "Tue 09:10", Risk.High, "This week"),
        HistoryItem(3, SourceApp.Gmail, "Gmail", "Your account is locked. Verify now", "Mon 18:40", Risk.Medium, "This week"),
        HistoryItem(4, SourceApp.Messenger, "Messenger", "Is this you in the video?", "Thu 3 Dec", Risk.Medium, "Last week"),
        HistoryItem(5, SourceApp.Other, "Royal Bank", "Your card has been frozen. Call us now", "Tue 1 Dec", Risk.High, "Last week"),
    )

    private val homeScams = listOf(
        HistoryItem(1, SourceApp.WhatsApp, "WhatsApp", "Hi Mum, new number…", "Today 14:32", Risk.High, "This week"),
        HistoryItem(2, SourceApp.Sms, "SMS", "Royal Mail: your parcel…", "Mon 09:10", Risk.High, "This week"),
    )

    @Test fun home_first_day() = shot("home_first_day") { HomeScreen(HomeState(HomeKind.FirstDay, 0, 0, guardianName = "Sarah")) }
    @Test fun home_with_finds() = shot("home_with_finds") { HomeScreen(HomeState(HomeKind.Normal, 214, 2, recent = homeScams, quietApp = "Viber", guardianName = "Sarah")) }
    @Test fun history() = shot("history") { HistoryScreen(scams, {}, {}) }
    @Test fun history_empty() = shot("history_empty") { HistoryScreen(emptyList(), {}, {}) }
    @Test fun warning_high() = shot("warning_high") { HighWarningOverlay({}, {}) { BlankAppBehind() } }

    @Test fun warning_medium() = shot("warning_medium") {
        Box(Modifier.background(SaColors.Behind).padding(12.dp)) {
            HeadsUpWarning("NOW", "Possible scam", "A text from +44 7700 900123 asks you to pay a small fee. Be careful.", {}, {})
        }
    }

    @Test fun parts() = shot("parts") {
        Column(Modifier.fillMaxWidth().background(SaColors.Background).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StatusLine(Protection.On); StatusLine(Protection.Off)
            WeekCard(212, 3)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("Dark", {}); PillButton("Soft", {}, kind = ButtonKind.Soft); PillButton("Off", {}, kind = ButtonKind.Disabled)
            }
            PillButton("Continue", {}, Modifier.fillMaxWidth(), tall = true)
            StepDots(2, 4)
            ScamRow(SourceApp.Telegram, "Crypto investment, 300% returns", "Sun", Risk.High, {}, divider = false)
            MessageCard(SourceApp.WhatsApp, "+44 7700 900456", "Hi Dad, my phone broke")
            TaskCard(SaIcons.Chat, "Read your messages", null, done = true, current = false, onOpen = {})
            TaskCard(SaIcons.Settings, "Allow notifications", "So we can warn you", done = false, current = true, onOpen = {})
            PlanRow("Family", "Up to 5 phones", "£4.99/mo", selected = true, onSelect = {}, badge = "BEST VALUE")
            GuardianCard("Sarah", "Sarah gets a weekly summary", "ALERT HER INSTANTLY", {})
        }
    }

    @Test fun big_text() {
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(3f, 2f),
            ) { ScamAlarmTheme { HomeScreen(HomeState(HomeKind.FirstDay, 0, 0, guardianName = "Sarah")) } }
        }
        compose.onRoot().captureRoboImage("build/pictures/home_big_text_capped.png")
    }
}

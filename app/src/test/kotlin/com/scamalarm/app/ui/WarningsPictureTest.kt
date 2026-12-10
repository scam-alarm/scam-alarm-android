package com.scamalarm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.scamalarm.app.apps.CoveredApp
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.components.WarningPanel
import com.scamalarm.app.ui.shell.BlankAppBehind
import com.scamalarm.app.ui.shell.CoveredAppsScreen
import com.scamalarm.app.ui.shell.HistoryItem
import com.scamalarm.app.ui.shell.HomeKind
import com.scamalarm.app.ui.shell.HomeNotice
import com.scamalarm.app.ui.shell.HomeScreen
import com.scamalarm.app.ui.shell.HomeState
import com.scamalarm.app.ui.shell.WhyData
import com.scamalarm.app.ui.shell.WhyScreen
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import com.scamalarm.core.ReasonText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/** Step 6 screens in the states the canvas shows, at the canvas phone size (390 x 844). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class WarningsPictureTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { ScamAlarmTheme { content() } }
        compose.onRoot().captureRoboImage("build/pictures/$name.png")
    }

    private val royalMail = WhyData(
        risk = Risk.High, time = "Today 14:32", app = SourceApp.Sms, appLabel = "Messages", sender = "+44 7700 900123",
        preview = "Royal Mail: your parcel is on hold. Pay the £1.45 fee today at royalmail-redelivery.top",
        linkDomains = listOf("royalmail-redelivery.top"),
        reasons = ReasonText.list(listOf("blocklisted_domain", "delivery_toll_fee", "impersonation_scam")),
        maybeCutOff = false,
    )

    @Test fun why_high() = shot("why_high") { WhyScreen(royalMail, false, {}, {}, {}, {}) }

    @Test fun why_medium_trusted() = shot("why_medium_trusted") {
        WhyScreen(
            royalMail.copy(
                risk = Risk.Medium, app = SourceApp.Gmail, appLabel = "Gmail", sender = "PayPal Service",
                preview = "Your account is locked. Verify your details now to keep using…", linkDomains = emptyList(),
                reasons = ReasonText.list(listOf("account_threat_scam", "credential_phishing")), maybeCutOff = true,
            ),
            true, {}, {}, {}, {},
        )
    }

    @Test fun warning_whatsapp() = shot("warning_whatsapp") {
        Box(Modifier.fillMaxSize()) {
            BlankAppBehind()
            Box(Modifier.fillMaxSize().background(SaColors.Scrim))
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                WarningPanel(
                    "14:32", SourceApp.WhatsApp, "+44 7700 900456",
                    "Hi Mum, it's me. I dropped my phone and this is my new number. Can you send £340 for a bill today? I'll pay you back tomorrow. Can't talk, mic is broken x",
                    {}, {}, label = "WHATSAPP", previewLines = 8,
                )
            }
        }
    }

    private val scams = listOf(
        HistoryItem(1, SourceApp.WhatsApp, "WhatsApp", "Hi Mum, new number…", "Today 14:32", Risk.High, "This week"),
        HistoryItem(2, SourceApp.Sms, "SMS", "Royal Mail: your parcel…", "Mon 09:10", Risk.High, "This week"),
    )

    @Test fun home_normal() = shot("home_normal") {
        HomeScreen(HomeState(HomeKind.Normal, 214, 2, recent = scams, quietApp = "Viber", guardianName = "Sarah"))
    }

    @Test fun home_normal_no_finds() = shot("home_normal_no_finds") {
        HomeScreen(HomeState(HomeKind.Normal, 37, 0, guardianName = "Sarah", watchingApps = 6))
    }

    @Test fun home_off() = shot("home_off") {
        HomeScreen(HomeState(HomeKind.Off, 214, 2, guardianName = "Sarah", lastChecked = "2 days ago"))
    }

    @Test fun home_link_off() = shot("home_link_off") {
        HomeScreen(HomeState(HomeKind.FirstDay, 0, 0, guardianName = "Sarah", linkCheckerOff = true))
    }

    @Test fun home_panel_off() = shot("home_panel_off") {
        HomeScreen(HomeState(HomeKind.Normal, 214, 2, recent = scams, guardianName = "Sarah", notice = HomeNotice.PanelOff))
    }

    @Test fun covered_apps() = shot("covered_apps") {
        val now = TimeUnit.DAYS.toMillis(100)
        fun ago(days: Long) = now - TimeUnit.DAYS.toMillis(days)
        CoveredAppsScreen(
            listOf(
                CoveredApp("com.whatsapp", "WhatsApp", ago(0), false),
                CoveredApp("com.google.android.apps.messaging", "Messages", ago(0), false),
                CoveredApp("com.google.android.gm", "Gmail", ago(0), false),
                CoveredApp("com.facebook.orca", "Messenger", ago(1), false),
                CoveredApp("org.telegram.messenger", "Telegram", ago(3), false),
                CoveredApp("com.viber.voip", "Viber", ago(16), quiet = true),
            ),
            now, {}, {},
        )
    }
}

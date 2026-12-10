package com.scamalarm.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.scamalarm.app.links.Browser
import com.scamalarm.app.onboarding.AccessScreen
import com.scamalarm.app.onboarding.AccessState
import com.scamalarm.app.onboarding.DoneScreen
import com.scamalarm.app.onboarding.GuardianScreen
import com.scamalarm.app.onboarding.LinksScreen
import com.scamalarm.app.onboarding.Plan
import com.scamalarm.app.onboarding.PremiumScreen
import com.scamalarm.app.onboarding.PrivacyScreen
import com.scamalarm.app.onboarding.TeenScreen
import com.scamalarm.app.onboarding.WhoScreen
import com.scamalarm.app.onboarding.WhoState
import com.scamalarm.app.settings.PersonType
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Each onboarding screen in the state the canvas shows, at the canvas phone size (390 x 844). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class OnboardingPictureTest {
    @get:Rule val compose = createComposeRule()

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { ScamAlarmTheme { content() } }
        compose.onRoot().captureRoboImage("build/pictures/$name.png")
    }

    private val chrome = Browser("com.android.chrome", "Chrome")

    @Test fun who() = shot("onboard_1_who") { WhoScreen(WhoState(PersonType.Relative, "Mum"), {}, {}) }
    @Test fun who_empty() = shot("onboard_1_who_empty") { WhoScreen(WhoState(), {}, {}) }
    @Test fun who_typed() = shot("onboard_1_who_typed") { WhoScreen(WhoState(PersonType.Relative, typing = true, typedName = "Auntie Jo"), {}, {}) }
    @Test fun teen() = shot("onboard_1b_teen") { TeenScreen(true, {}, {}, {}, {}) }
    @Test fun privacy() = shot("onboard_2_privacy") { PrivacyScreen({}, {}, {}) }
    @Test fun access() = shot("onboard_3_access") { AccessScreen(AccessState(true, true, false), true, {}, {}, {}, {}, {}, {}) }
    @Test fun access_help() = shot("onboard_3_access_help") { AccessScreen(AccessState(false, false, false), true, {}, {}, {}, {}, {}, {}, helpOpen = true) }
    @Test fun access_done() = shot("onboard_3_access_done") { AccessScreen(AccessState(true, true, true), true, {}, {}, {}, {}, {}, {}) }
    @Test fun links() = shot("onboard_4_links") { LinksScreen(false, chrome, listOf(chrome), {}, {}, {}, {}, {}) }
    @Test fun links_done() = shot("onboard_4_links_done") { LinksScreen(true, chrome, listOf(chrome), {}, {}, {}, {}, {}) }
    @Test fun guardian() = shot("onboard_5_guardian") { GuardianScreen("Sarah", "sarah@email.com", {}, {}, {}, {}) }
    @Test fun premium() = shot("onboard_6_premium") { PremiumScreen("Sarah", Plan.Yearly, {}, {}, {}, {}) }
    @Test fun done() = shot("onboard_7_done") { DoneScreen("Sarah", true) {} }
}

package com.scamalarm.app.apps

import com.scamalarm.app.ui.shell.HomeKind
import com.scamalarm.app.ui.shell.HomeLogic
import com.scamalarm.app.ui.shell.HomeNotice
import com.scamalarm.app.ui.shell.underlineDomains
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.TimeUnit

class CoveredAppsTest {
    private val day = TimeUnit.DAYS.toMillis(1)
    private val now = 100 * day
    private val installed = mapOf(
        "com.whatsapp" to "WhatsApp", "com.viber.voip" to "Viber", "com.google.android.gm" to "Gmail",
        "com.example.sms" to "My Texts", "com.example.chat" to "Chatty", "com.example.game" to "Game",
    )

    @Test fun lists_known_apps_default_sms_and_apps_that_showed_a_message() {
        val seen = mapOf("com.whatsapp" to now - 2 * day, "com.viber.voip" to now - 16 * day, "com.example.chat" to now, "com.uninstalled" to now)
        val apps = CoveredApps.build(installed, seen, defaultSms = "com.example.sms", now = now)
        // Most recent first (as the canvas), so quiet apps come last before apps not seen yet. Uninstalled apps and apps that never showed a message are left out.
        assertEquals(listOf("Chatty", "WhatsApp", "Viber", "Gmail", "My Texts"), apps.map { it.label })
        assertEquals(listOf(false, false, true, false, false), apps.map { it.quiet })
    }

    @Test fun quiet_after_about_two_weeks() {
        fun quiet(daysAgo: Long) = CoveredApps.build(installed, mapOf("com.whatsapp" to now - daysAgo * day), null, now).first { it.label == "WhatsApp" }.quiet
        assertEquals(false, quiet(13))
        assertEquals(true, quiet(14))
    }

    @Test fun last_seen_words() {
        assertEquals("Today", CoveredApps.lastSeenText(now - 1000, now))
        assertEquals("Yesterday", CoveredApps.lastSeenText(now - day - 1000, now))
        assertEquals("16 days ago", CoveredApps.lastSeenText(now - 16 * day, now))
        assertEquals("No messages yet", CoveredApps.lastSeenText(null, now))
    }

    @Test fun home_state_follows_access_and_history() {
        assertEquals(HomeKind.Off, HomeLogic.kind(notificationAccess = false, everChecked = true, anyFound = true))
        assertEquals(HomeKind.FirstDay, HomeLogic.kind(true, everChecked = false, anyFound = false))
        assertEquals(HomeKind.Normal, HomeLogic.kind(true, everChecked = true, anyFound = false))
        assertEquals(HomeNotice.WarningsOff, HomeLogic.notice(appNotifications = false, overlay = false))
        assertEquals(HomeNotice.PanelOff, HomeLogic.notice(appNotifications = true, overlay = false))
        assertNull(HomeLogic.notice(true, true))
    }

    @Test fun off_line_reads_like_the_canvas() {
        assertEquals("Last checked 2 days ago · 214 messages · 2 scams found", HomeLogic.offLine("2 days ago", 214, 2))
        assertEquals("1 message · 1 scam found", HomeLogic.offLine(null, 1, 1))
        assertEquals("Last checked today · 1,204 messages · 0 scams found", HomeLogic.offLine("Today", 1204, 0))
    }

    @Test fun web_link_domains_are_underlined_wherever_they_appear() {
        val text = underlineDomains("Pay at royalmail-redelivery.top or ROYALMAIL-REDELIVERY.TOP/pay", listOf("royalmail-redelivery.top"))
        assertEquals(listOf(7 to 31, 35 to 59), text.getStringAnnotations(com.scamalarm.app.ui.theme.UNDERLINE_TAG, 0, text.length).map { it.start to it.end })
    }
}

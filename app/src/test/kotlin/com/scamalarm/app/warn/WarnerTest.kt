package com.scamalarm.app.warn

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import com.scamalarm.core.FoundScam
import com.scamalarm.core.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WarnerTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val nm = context.getSystemService(NotificationManager::class.java)
    private val message = "Royal Mail: your parcel is on hold. Pay the £1.45 fee today at royalmail-redelivery.top"

    private fun warning(level: RiskLevel) = Warning(
        alertId = 7,
        scam = FoundScam(
            createdAt = 1_000L, packageName = "com.google.android.apps.messaging", sender = "+44 7700 900123",
            preview = message.take(40), score = 90, level = level,
            reasons = listOf("delivery_toll_fee", "blocklisted_domain"), linkDomains = listOf("royalmail-redelivery.top"),
            rulesVersion = 3, fingerprint = "f", maybeCutOff = false,
        ),
        appLabel = "Messages",
        text = message,
    )

    private fun posted(): Notification = shadowOf(nm).allNotifications.single()

    @Test fun medium_risk_is_a_heads_up_with_app_sender_and_reason_only() {
        assertEquals(Warner.Shown.HeadsUp, Warner.warn(context, warning(RiskLevel.MEDIUM)))
        val n = posted()
        val extras = n.extras
        assertEquals("Possible scam in Messages", extras.getString(Notification.EXTRA_TITLE))
        assertEquals("From +44 7700 900123. Asks you to pay a fee.", extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        val all = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_BIG_TEXT).joinToString { extras.getCharSequence(it).toString() }
        assertFalse("never the message itself: $all", all.contains("parcel is on hold"))
        assertTrue(all.contains("A known scam website"))
        assertEquals(listOf("Why?", "OK"), n.actions.map { it.title.toString() })
        assertEquals(Warner.CHANNEL, n.channelId)
        assertNotNull(n.contentIntent)
    }

    @Test fun lock_screen_shows_only_possible_scam_message() {
        Warner.warn(context, warning(RiskLevel.MEDIUM))
        val n = posted()
        assertEquals(Notification.VISIBILITY_PRIVATE, n.visibility)
        assertEquals("Possible scam message", n.publicVersion.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(null, n.publicVersion.extras.getCharSequence(Notification.EXTRA_TEXT))
    }

    @Test fun warnings_channel_pops_up() {
        Warner.ensureChannel(context)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, nm.getNotificationChannel(Warner.CHANNEL).importance)
    }

    @Test fun high_risk_without_display_over_other_apps_falls_back_to_a_heads_up() {
        ShadowSettings.setCanDrawOverlays(false)
        assertEquals(Warner.Shown.HeadsUp, Warner.warn(context, warning(RiskLevel.HIGH)))
        assertEquals("Looks like a scam in Messages", posted().extras.getString(Notification.EXTRA_TITLE))
    }

    @Test fun high_risk_shows_the_panel_over_other_apps() {
        ShadowSettings.setCanDrawOverlays(true)
        try {
            assertEquals(Warner.Shown.Panel, Warner.warn(context, warning(RiskLevel.HIGH)))
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(WarningOverlay.isShowing)
            assertTrue(shadowOf(nm).allNotifications.isEmpty())
            WarningOverlay.hide(context)
            assertFalse(WarningOverlay.isShowing)
        } finally {
            ShadowSettings.setCanDrawOverlays(false)
        }
    }

    @Test fun ok_closes_the_notification() {
        Warner.warn(context, warning(RiskLevel.MEDIUM))
        val id = Warner.notificationId(warning(RiskLevel.MEDIUM))
        WarningActionReceiver().onReceive(context, android.content.Intent(Warner.ACTION_OK).putExtra(Warner.EXTRA_NOTIFICATION_ID, id))
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
    }

    @Test fun no_sender_or_reason_still_reads_well() {
        assertEquals("Tap Why? to see what we spotted.", WarningText.of(RiskLevel.MEDIUM, "Gmail", " ", emptyList()).text)
        assertEquals("From Bank.", WarningText.of(RiskLevel.MEDIUM, "Gmail", "Bank", emptyList()).text)
    }
}

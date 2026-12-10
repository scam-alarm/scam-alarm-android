package com.scamalarm.app.data

import androidx.room.Room
import com.scamalarm.core.MessageOutcome
import com.scamalarm.core.MessagePipeline
import com.scamalarm.core.RawNotification
import com.scamalarm.core.RuleSet
import com.scamalarm.core.ScamScorer
import com.scamalarm.core.ScoringMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/** The pipeline end to end with the real Room database (in memory). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomPipelineStoreTest {
    private val db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), ScamAlarmDatabase::class.java)
        .allowMainThreadQueries().build()
    private val store = RoomPipelineStore(db) { pkg -> if (pkg == "com.google.android.apps.messaging") "Messages" else pkg }
    private val rules = RuleSet.loadBundledV2()
    private val scorer = ScamScorer(rules, ScoringMode.MOBILE)
    private val week = 1_000_000L
    private val pipeline = MessagePipeline({ scorer }, { rules.version }, store, weekStart = { week })
    private val day = TimeUnit.DAYS.toMillis(1)

    private val scam = "Royal Mail: your parcel is on hold. Pay the £1.99 redelivery fee now at http://royalmail-redelivery.top/pay or it will be returned"
    private fun sms(text: String, sender: String = "+44 7700 900123") =
        RawNotification("com.google.android.apps.messaging", "com.scamalarm.app", title = sender, text = text)

    @After fun close() = db.close()

    @Test fun scam_is_kept_with_preview_and_counted() = runBlocking {
        val now = week + day
        assertTrue(pipeline.handle(sms(scam), now).single() is MessageOutcome.Found)
        pipeline.handle(sms("See you at 6"), now + 1)

        val a = db.read().alerts().first().single()
        assertEquals("Messages", a.appLabel)
        assertEquals("+44 7700 900123", a.sender)
        assertEquals("HIGH", a.level)
        assertTrue(a.preview.startsWith("Royal Mail: your parcel is on hold") && a.preview.length <= 80)
        assertTrue(a.linkDomains.contains("royalmail-redelivery.top"))
        assertEquals(rules.version, a.rulesVersion)
        assertEquals(2, db.read().checkedInWeek(week).first())
        assertEquals(1, db.read().foundSince(week).first())
    }

    @Test fun repeat_after_restart_is_ignored() = runBlocking {
        pipeline.handle(sms(scam), week + 1)
        // A new pipeline (as after the app restarts) still sees the fingerprint in Room.
        val again = MessagePipeline({ scorer }, { rules.version }, RoomPipelineStore(db) { it }, weekStart = { week })
        assertEquals(MessageOutcome.Repeat, again.handle(sms(scam), week + 2).single())
        assertEquals(1, db.read().alerts().first().size)
        assertEquals(1, db.read().checkedInWeek(week).first())
    }

    @Test fun apps_seen_and_alert_id_for_the_warning() = runBlocking {
        var clock = 1_000L
        val store = RoomPipelineStore(db, clock = { clock }) { it }
        val p = MessagePipeline({ scorer }, { rules.version }, store, weekStart = { week })
        val found = p.handle(sms(scam), week + 1).single() as MessageOutcome.Found
        clock = 5_000L
        p.handle(sms("2 new messages", "WhatsApp"), week + 2)
        val seen = db.read().appsSeen().first().single()
        assertEquals("com.google.android.apps.messaging", seen.packageName)
        assertEquals(1_000L to 5_000L, seen.firstSeenAt to seen.lastSeenAt)
        assertEquals(db.read().alerts().first().single().id, store.alertId(found.scam.fingerprint))
    }

    @Test fun trusting_and_untrusting_from_the_why_screen() = runBlocking {
        val key = RoomPipelineStore.senderKey("+44 7700 900123")
        db.read().addTrustedSender(TrustedSender(packageName = "com.google.android.apps.messaging", senderKey = key, addedAt = 0))
        assertTrue(db.read().isTrusted("com.google.android.apps.messaging", key).first())
        db.read().removeTrustedSender("com.google.android.apps.messaging", key)
        assertEquals(false, db.read().isTrusted("com.google.android.apps.messaging", key).first())
    }

    @Test fun hidden_counts_per_app() {
        pipeline.handle(sms("2 new messages", "WhatsApp"), week + 1)
        pipeline.handle(sms("Contents hidden", "WhatsApp"), week + 2)
        val w = db.read().week(week).single()
        assertEquals(2, w.hidden)
        assertEquals(0, w.checked)
    }

    @Test fun trusted_sender_is_skipped_whatever_the_spacing() = runBlocking {
        db.read().addTrustedSender(TrustedSender(packageName = "com.google.android.apps.messaging", senderKey = RoomPipelineStore.senderKey("+44 7700 900123"), addedAt = 0))
        assertEquals(MessageOutcome.TrustedSender, pipeline.handle(sms(scam, " +44  7700 900123 "), week + 1).single())
        assertEquals(0, db.read().alerts().first().size)
    }

    @Test fun purge_forgets_fingerprints_after_3_days_and_finds_after_30() = runBlocking {
        val t0 = week + 1
        pipeline.handle(sms(scam), t0)
        store.purge(t0 + 3 * day + 1)
        // Fingerprint gone: the same message would be checked again; the find is still kept.
        assertEquals(1, db.read().alerts().first().size)
        assertTrue(pipeline.handle(sms(scam), t0 + 3 * day + 2).single() is MessageOutcome.Found)
        // The second find has the same fingerprint, so History still holds one row.
        assertEquals(1, db.read().alerts().first().size)
        store.purge(t0 + 31 * day)
        assertEquals(0, db.read().alerts().first().size)
    }
}

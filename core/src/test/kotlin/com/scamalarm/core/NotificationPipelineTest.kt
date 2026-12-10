package com.scamalarm.core

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class NotificationParserTest {
    private val own = "com.scamalarm.app"
    private fun raw(pkg: String = "com.whatsapp", block: RawNotification.() -> RawNotification = { this }) =
        RawNotification(packageName = pkg, ownPackage = own).block()

    private fun messages(r: ParseResult) = assertIs<ParseResult.Messages>(r).messages

    @Test fun skips_own_app_ongoing_and_group_summaries() {
        assertEquals(ParseResult.Skip(NotificationParser.SKIP_OWN), NotificationParser.parse(raw(own) { copy(text = "x") }))
        assertEquals(ParseResult.Skip(NotificationParser.SKIP_ONGOING), NotificationParser.parse(raw { copy(ongoing = true, text = "x") }))
        assertEquals(ParseResult.Skip(NotificationParser.SKIP_SUMMARY), NotificationParser.parse(raw { copy(groupSummary = true, text = "x") }))
        assertEquals(ParseResult.Skip(NotificationParser.SKIP_EMPTY), NotificationParser.parse(raw()))
    }

    @Test fun big_text_wins_over_short_text() {
        val m = messages(NotificationParser.parse(raw { copy(title = "+44 7700 900123", text = "Royal Mail: your parcel…", bigText = "Royal Mail: your parcel is on hold, pay £1.99 at royal-mail-redelivery.com") }))
        assertEquals(listOf(ParsedMessage("+44 7700 900123", "Royal Mail: your parcel is on hold, pay £1.99 at royal-mail-redelivery.com")), m)
    }

    @Test fun short_text_ending_in_dots_is_marked_cut_off() {
        val m = messages(NotificationParser.parse(raw { copy(title = "Bank", text = "Your account has been locked. Verify at…") })).single()
        assertTrue(m.maybeCutOff)
        assertFalse(m.hidden)
    }

    @Test fun messaging_style_drops_own_replies_and_uses_each_sender() {
        val m = messages(NotificationParser.parse(raw {
            copy(title = "Family", conversationTitle = "Family", messages = listOf(
                RawMessage("Mum", "Hi love"), RawMessage(null, "Hi!", fromSelf = true), RawMessage("Unknown", "Hi Mum this is my new number"),
            ))
        }))
        assertEquals(listOf("Mum" to "Hi love", "Unknown" to "Hi Mum this is my new number"), m.map { it.sender to it.text })
    }

    @Test fun only_own_replies_is_skipped() {
        assertEquals(ParseResult.Skip(NotificationParser.SKIP_OWN_REPLY),
            NotificationParser.parse(raw { copy(messages = listOf(RawMessage("Me", "on my way", fromSelf = true))) }))
    }

    @Test fun messaging_style_without_sender_uses_the_chat_title() {
        val m = messages(NotificationParser.parse(raw { copy(title = "+44 7700 900456", messages = listOf(RawMessage(null, "hello"))) })).single()
        assertEquals("+44 7700 900456", m.sender)
    }

    @Test fun inbox_lines_are_separate_messages() {
        val m = messages(NotificationParser.parse(raw("com.google.android.gm") { copy(title = "2 new emails", textLines = listOf("HMRC  You are owed a refund", " ", "Netflix  Payment failed")) }))
        assertEquals(listOf("HMRC  You are owed a refund", "Netflix  Payment failed"), m.map { it.text })
    }

    @Test fun hidden_previews_are_marked_hidden() {
        for (t in listOf("2 new messages", "New message", "Contents hidden", "Sensitive notification content hidden", "3 messages from 2 chats", "Tap to view message", "You have a new message.")) {
            assertTrue(messages(NotificationParser.parse(raw { copy(title = "WhatsApp", text = t) })).single().hidden, t)
        }
        assertTrue(messages(NotificationParser.parse(raw { copy(title = "Sam") })).single().hidden, "title only")
    }

    @Test fun ordinary_texts_are_not_hidden() {
        for (t in listOf("New message from your bank: verify now", "Are you free for lunch?", "I have 2 new messages for you lol")) {
            assertFalse(NotificationParser.isHiddenText(t), t)
        }
    }
}

class MessageFingerprintTest {
    @Test fun same_message_same_fingerprint_despite_case_and_spaces() {
        assertEquals(MessageFingerprint.of("a", "Bob", "Pay  NOW"), MessageFingerprint.of("a", " bob ", "pay now"))
    }

    @Test fun app_sender_and_text_all_matter() {
        val base = MessageFingerprint.of("a", "Bob", "hello")
        assertNotEquals(base, MessageFingerprint.of("b", "Bob", "hello"))
        assertNotEquals(base, MessageFingerprint.of("a", "Ann", "hello"))
        assertNotEquals(base, MessageFingerprint.of("a", "Bob", "hello there"))
        assertEquals(64, base.length)
    }
}

class ReportWeekTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(s: String) = Instant.parse(s)

    @Test fun week_starts_sunday_18_local() {
        // Thu 10 Dec 2026 -> week started Sun 6 Dec 18:00 GMT.
        assertEquals(at("2026-12-06T18:00:00Z"), ReportWeek.start(at("2026-12-10T12:00:00Z"), london))
        // Sunday 13 Dec 17:59 is still the old week; 18:00 starts a new one.
        assertEquals(at("2026-12-06T18:00:00Z"), ReportWeek.start(at("2026-12-13T17:59:00Z"), london))
        assertEquals(at("2026-12-13T18:00:00Z"), ReportWeek.start(at("2026-12-13T18:00:00Z"), london))
        assertEquals(at("2026-11-29T18:00:00Z"), ReportWeek.previousStart(at("2026-12-10T12:00:00Z"), london))
    }

    @Test fun summer_time_uses_local_18_00() {
        // Wed 15 Jul 2026, BST (UTC+1): Sunday 12 Jul 18:00 local = 17:00 UTC.
        assertEquals(at("2026-07-12T17:00:00Z"), ReportWeek.start(at("2026-07-15T09:00:00Z"), london))
    }
}

class MessagePipelineTest {
    private class FakeStore : PipelineStore {
        val seen = mutableSetOf<String>(); val trusted = mutableSetOf<Pair<String, String>>()
        val checked = mutableMapOf<Pair<Long, String>, Int>(); val hidden = mutableMapOf<Pair<Long, String>, Int>()
        val found = mutableListOf<FoundScam>()
        override fun markSeen(fingerprint: String, at: Long) = seen.add(fingerprint)
        override fun isTrustedSender(packageName: String, sender: String) = (packageName to sender) in trusted
        override fun countChecked(weekStart: Long, packageName: String) { checked.merge(weekStart to packageName, 1, Int::plus) }
        override fun countHidden(weekStart: Long, packageName: String) { hidden.merge(weekStart to packageName, 1, Int::plus) }
        override fun saveFound(scam: FoundScam) { found += scam }
    }

    private val rules = RuleSet.loadBundledV2()
    private val scorer = ScamScorer(rules, ScoringMode.MOBILE)
    private val store = FakeStore()
    private val pipeline = MessagePipeline({ scorer }, { rules.version }, store, weekStart = { 1000L })
    private val scamText = "Royal Mail: your parcel is on hold. Pay the £1.99 redelivery fee now at http://royalmail-redelivery.top/pay or it will be returned"

    private fun sms(text: String, sender: String = "+44 7700 900123") =
        RawNotification("com.google.android.apps.messaging", "com.scamalarm.app", title = sender, text = text)

    @Test fun scam_is_found_kept_and_counted() {
        val out = pipeline.handle(sms(scamText), now = 5000).single()
        val f = assertIs<MessageOutcome.Found>(out)
        assertEquals(RiskLevel.HIGH, f.scam.level)
        assertEquals(listOf(f.scam), store.found)
        assertEquals(1, store.checked[1000L to "com.google.android.apps.messaging"])
        assertTrue(f.scam.linkDomains.contains("royalmail-redelivery.top"), f.scam.linkDomains.toString())
        assertTrue(f.scam.reasons.isNotEmpty())
        assertEquals(rules.version, f.scam.rulesVersion)
        assertTrue(f.scam.preview.length <= MessagePipeline.PREVIEW_CHARS && f.scam.preview.endsWith("…"))
        // The whole message is passed on for the warning panel, but only the preview is kept.
        assertEquals(scamText, f.text)
        assertFalse(store.found.single().toString().contains("or it will be returned"))
    }

    @Test fun everyday_text_is_counted_not_kept() {
        assertIs<MessageOutcome.Checked>(pipeline.handle(sms("Are you still OK for lunch on Sunday?"), 5000).single())
        assertEquals(emptyList(), store.found)
        assertEquals(1, store.checked.values.sum())
    }

    @Test fun repeats_are_ignored_and_not_counted_twice() {
        pipeline.handle(sms(scamText), 5000)
        assertEquals(MessageOutcome.Repeat, pipeline.handle(sms(scamText), 6000).single())
        assertEquals(1, store.found.size)
        assertEquals(1, store.checked.values.sum())
    }

    @Test fun hidden_content_is_counted_separately_and_never_scored() {
        assertEquals(MessageOutcome.Hidden, pipeline.handle(sms("2 new messages", "WhatsApp"), 5000).single())
        assertEquals(1, store.hidden.values.sum())
        assertEquals(0, store.checked.values.sum())
    }

    @Test fun trusted_sender_is_counted_but_not_scored() {
        store.trusted += "com.google.android.apps.messaging" to "+44 7700 900123"
        assertEquals(MessageOutcome.TrustedSender, pipeline.handle(sms(scamText), 5000).single())
        assertEquals(emptyList(), store.found)
        assertEquals(1, store.checked.values.sum())
    }

    @Test fun chat_history_in_messaging_style_only_scores_new_messages() {
        val first = RawNotification("com.whatsapp", "com.scamalarm.app", title = "+44 7700 900456", messages = listOf(RawMessage("+44 7700 900456", "hello")))
        val second = first.copy(messages = first.messages + RawMessage("+44 7700 900456", scamText))
        pipeline.handle(first, 5000)
        val out = pipeline.handle(second, 6000)
        assertEquals(MessageOutcome.Repeat, out[0])
        assertIs<MessageOutcome.Found>(out[1])
        assertEquals(2, store.checked.values.sum())
    }

    @Test fun preview_keeps_short_texts_whole_on_one_line() {
        assertEquals("Hi Mum, this is my new number", MessagePipeline.preview("Hi Mum,\n this is   my new number"))
    }
}

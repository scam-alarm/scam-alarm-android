package com.scamalarm.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReasonTextTest {
    @Test fun every_bundled_category_and_check_has_plain_words() {
        val ids = RuleSet.loadBundledV2().categories.map { it.id } + listOf(
            HeuristicMatch.IP_ADDRESS, HeuristicMatch.LINK_DOMAIN_MISMATCH, HeuristicMatch.DISPLAY_NAME_MISMATCH,
            HeuristicMatch.BLOCKLISTED_DOMAIN, HeuristicMatch.BLOCKLISTED_SENDER, HeuristicMatch.WEB_LINK,
        )
        for (id in ids) assertTrue(ReasonText.has(id), "no words for $id")
    }

    @Test fun copy_rules_hold() {
        val ids = RuleSet.loadBundledV2().categories.map { it.id } + HeuristicMatch.WEB_LINK
        for (id in ids) {
            val text = ReasonText.of(id).text
            assertFalse(Regex("""(?<!web )\blinks?\b""", RegexOption.IGNORE_CASE).containsMatchIn(text), "say web link: $text")
            assertFalse(Regex("""stopped|blocked""", RegexOption.IGNORE_CASE).containsMatchIn(text), text)
            assertTrue(text.length <= 48, "keep it short: $text")
        }
    }

    @Test fun unknown_ids_from_a_later_update_still_read_well() {
        assertEquals("Looks like a known scam", ReasonText.of("brand_new_category").text)
    }

    @Test fun at_most_four_heaviest_first_and_no_repeats() {
        val ids = listOf("delivery_toll_fee", HeuristicMatch.WEB_LINK, HeuristicMatch.BLOCKLISTED_DOMAIN, "urgency_tactics", "unknown_a", "unknown_b", "impersonation_scam")
        val reasons = ReasonText.list(ids)
        assertEquals(listOf("Asks you to pay a fee", "A known scam website", "Rushes you to act now", "Looks like a known scam"), reasons.map { it.text })
    }

    @Test fun plain_web_link_reason_stays_when_nothing_stronger() {
        assertEquals(listOf("Asks you to pay a fee", "Has a web link"), ReasonText.list(listOf("delivery_toll_fee", HeuristicMatch.WEB_LINK)).map { it.text })
    }

    @Test fun found_scams_get_words_for_every_reason() {
        val scorer = ScamScorer(RuleSet.loadBundledV2(), ScoringMode.MOBILE)
        val r = scorer.score("Royal Mail: your parcel is on hold. Pay the £1.99 fee now at http://royalmail-redelivery.top/pay", SenderInfo())
        val reasons = ReasonText.list(MessagePipeline.reasons(r))
        assertTrue(reasons.isNotEmpty())
        assertTrue(reasons.none { it.text == "Looks like a known scam" }, reasons.toString())
    }
}

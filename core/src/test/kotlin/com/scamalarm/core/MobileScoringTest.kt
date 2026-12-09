package com.scamalarm.core

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The spec's mobile profile (Tech tab). */
class MobileScoringTest {

    private fun cat(id: String, weight: Int, vararg keywords: String, hard: Boolean = false) =
        Category(id, weight, "", keywords.toList(), hard)

    private fun mobile(vararg categories: Category, profile: MobileProfile = MobileProfile(), blocklist: Blocklist = Blocklist()) =
        ScamScorer(RuleSet(categories.toList(), version = 1, mobileProfile = profile, blocklist = blocklist), ScoringMode.MOBILE)

    @Nested
    inner class RepeatHits {
        @Test fun `the second hit in a category adds half the weight`() {
            val r = mobile(cat("love", 40, "soulmate", "destiny")).score("soulmate destiny")
            assertEquals(60, r.score)
            assertEquals(listOf(40, 20), r.findings.filterIsInstance<KeywordMatch>().map { it.weight })
        }

        @Test fun `a category never adds more than twice its weight`() {
            val r = mobile(cat("love", 30, "a1", "a2", "a3", "a4", "a5")).score("a1 a2 a3 a4 a5")
            assertEquals(60, r.score)
            assertEquals(listOf(30, 15, 15, 0, 0), r.findings.filterIsInstance<KeywordMatch>().map { it.weight })
        }

        @Test fun `in a hard-signal category every hit adds the full weight, uncapped`() {
            val r = mobile(cat("money", 40, "a1", "a2", "a3", hard = true)).score("a1 a2 a3")
            assertEquals(120, r.score)
            assertEquals(listOf(40, 40, 40), r.findings.filterIsInstance<KeywordMatch>().map { it.weight })
        }

        @Test fun `separate categories add in full`() {
            val r = mobile(cat("a", 30, "one", hard = true), cat("b", 30, "two")).score("one two")
            assertEquals(60, r.score)
        }

        @Test fun `half weights round to the nearest whole point per category`() {
            // 25 + 12.5 = 37.5 -> 38
            assertEquals(38, mobile(cat("id", 25, "general", "captain")).score("general captain").score)
        }

        @Test fun `extension mode still adds the full weight for every hit`() {
            val rules = RuleSet(listOf(cat("money", 40, "bitcoin", "wallet")))
            assertEquals(80, ScamScorer(rules, ScoringMode.EXTENSION_COMPATIBLE).score("bitcoin wallet").score)
        }
    }

    @Nested
    inner class SoftCap {
        @Test fun `without a hard signal the score stops at 70`() {
            val r = mobile(cat("love", 50, "soulmate", "destiny", "my queen")).score("my queen, my soulmate, destiny")
            assertEquals(70, r.score)
            assertEquals(RiskLevel.MEDIUM, r.level)
            assertFalse(r.hardSignal)
        }

        @Test fun `a hard-signal category lifts the cap`() {
            val r = mobile(cat("love", 50, "soulmate", "destiny"), cat("money", 45, "gift card", hard = true))
                .score("soulmate destiny, buy a gift card")
            assertEquals(75 + 45, r.score)
            assertEquals(RiskLevel.HIGH, r.level)
            assertTrue(r.hardSignal)
        }

        @Test fun `a web link is a hard signal by default`() {
            val r = mobile(cat("love", 50, "soulmate", "destiny")).score("soulmate destiny see evil-site.com/x")
            assertTrue(r.hardSignal)
            assertEquals(75, r.score)
            assertTrue(r.findings.contains(HeuristicMatch(HeuristicMatch.WEB_LINK, 0)))
        }

        @Test fun `an IP address web link is a hard signal`() {
            val r = mobile(cat("love", 50, "soulmate", "destiny"),
                profile = MobileProfile(hardSignalHeuristics = setOf(HeuristicMatch.IP_ADDRESS)))
                .score("soulmate destiny 10.0.0.1")
            assertEquals(75 + 30, r.score)
        }

        @Test fun `heuristics left off the list do not lift the cap`() {
            val r = mobile(cat("love", 50, "soulmate", "destiny"), profile = MobileProfile(hardSignalHeuristics = emptySet()))
                .score("soulmate destiny see evil-site.com/x")
            assertEquals(70, r.score)
        }
    }

    @Nested
    inner class DisplayScore {
        @Test fun `display score is capped at 100, the level uses the raw score`() {
            val r = mobile(cat("a", 60, "one", hard = true), cat("b", 60, "two")).score("one two")
            assertEquals(120, r.score)
            assertEquals(100, r.displayScore)
            assertEquals(RiskLevel.HIGH, r.level)
        }

        @Test fun `extension mode shows the uncapped score`() {
            val r = ScamScorer(RuleSet(listOf(cat("a", 60, "one"), cat("b", 60, "two")))).score("one two")
            assertEquals(120, r.displayScore)
        }
    }

    @Nested
    inner class Demoted {
        @Test fun `a phrase demoted to 0 is ignored`() {
            val r = mobile(cat("pay", 50, "can you help", hard = true), profile = MobileProfile(demotedPhrases = mapOf("can you help" to 0)))
                .score("Can you help me move the sofa?")
            assertEquals(0, r.score)
            assertTrue(r.findings.isEmpty())
        }

        @Test fun `a demoted phrase adds its own weight, is not a repeat hit and not a hard signal`() {
            val r = mobile(cat("pay", 50, "help me with", "send money", hard = true),
                profile = MobileProfile(demotedPhrases = mapOf("help me with" to 10)))
            val just = r.score("help me with the shopping")
            assertEquals(10, just.score)
            assertFalse(just.hardSignal)
            // send money is the first real hit: full 50, plus the demoted 10.
            assertEquals(60, r.score("help me with this, send money").score)
        }
    }

    @Nested
    inner class BlocklistChecks {
        private val s = mobile(cat("x", 10, "unused"),
            blocklist = Blocklist(domains = setOf("royalmail-redeliver.info"), senders = setOf("+447700900123")))

        @Test fun `a blocklisted web domain makes it high`() {
            val r = s.score("Pay at royalmail-redeliver.info/pay")
            assertEquals(RiskLevel.HIGH, r.level)
            assertTrue(r.findings.any { it is HeuristicMatch && it.id == HeuristicMatch.BLOCKLISTED_DOMAIN })
        }

        @Test fun `subdomains of a blocklisted domain match, lookalikes do not`() {
            assertEquals(RiskLevel.HIGH, s.score("pay.royalmail-redeliver.info/x").level)
            assertEquals(RiskLevel.LOW, s.score("notroyalmail-redeliver.info/x").level)
        }

        @Test fun `a blocklisted sender makes it high`() {
            assertEquals(RiskLevel.HIGH, s.score("hello", SenderInfo(address = "+447700900123")).level)
            assertEquals(RiskLevel.LOW, s.score("hello", SenderInfo(address = "+447700900999")).level)
        }
    }

    @Nested
    inner class Thresholds_ {
        @Test fun `levels follow the rule set's thresholds`() {
            val s = ScamScorer(RuleSet(listOf(cat("a", 30, "one", hard = true)), version = 1,
                thresholds = Thresholds(25, 60), mobileProfile = MobileProfile()), ScoringMode.MOBILE)
            assertEquals(RiskLevel.MEDIUM, s.score("one").level)
        }
    }

    @Nested
    inner class BundledV2 {
        private val scorer = ScamScorer(RuleSet.loadBundledV2(), ScoringMode.MOBILE)

        @Test fun `chat messages the extension flags stay low on the phone`() {
            assertEquals(RiskLevel.LOW, scorer.score("Can you help me move the sofa on Saturday? I'll buy pizza").level)
            assertEquals(RiskLevel.LOW, scorer.score("Can't wait for the wedding next month! What are you wearing?").level)
            assertEquals(RiskLevel.LOW, scorer.score("NHS: Your flu vaccine is due. Book at your GP surgery.").level)
            assertEquals(RiskLevel.LOW, scorer.score("The captain played well but the general feeling is we need a major change").level)
            assertEquals(RiskLevel.LOW, scorer.score("Can you help me with my maths homework later?").level)
        }

        @Test fun `the phone scam types from the spec are found`() {
            assertEquals(RiskLevel.HIGH, scorer.score("Hi, I sent you a 6 digit code by mistake, can you send it back to me please?").level)
            assertEquals(RiskLevel.HIGH, scorer.score("Lloyds: transfer your funds to a new secure account we have set up for you.").level)
            assertEquals(RiskLevel.HIGH, scorer.score("Earn £300 a day liking videos from home, paid daily. Reply YES to get started").level)
            assertEquals(RiskLevel.HIGH, scorer.score("DVLA: You have an unpaid road toll charge of £3.50. Pay now to avoid a penalty").level)
            assertTrue(scorer.score("Mum I lost my phone, this is my new number").level != RiskLevel.LOW)
        }

        @Test fun `a new-number text alone is not high, it is not a hard signal`() {
            assertEquals(RiskLevel.MEDIUM, scorer.score("Mum I lost my phone, this is my new number, save this number").level)
        }

        @Test fun `clear scams are still high on the phone`() {
            val r = scorer.score("Do not tell anyone. Buy Google Play gift cards and send me the codes, then wire transfer the rest")
            assertEquals(RiskLevel.HIGH, r.level)
        }

        @Test fun `two gift card phrases alone are high on the phone, as in the extension`() {
            val text = "I need you to buy Google Play gift cards for a client and send me the codes, it's urgent"
            assertEquals(RiskLevel.HIGH, scorer.score(text).level)
            assertEquals(100, scorer.score(text).displayScore)
            assertEquals(100, ScamScorer(RuleSet.loadBundled()).score(text).score)
        }
    }
}

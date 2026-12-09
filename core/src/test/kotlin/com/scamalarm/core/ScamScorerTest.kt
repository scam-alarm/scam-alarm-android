package com.scamalarm.core

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScamScorerTest {

    private fun rules(vararg categories: Category) = RuleSet(categories.toList())
    private fun cat(id: String, weight: Int, vararg keywords: String) = Category(id, weight, "", keywords.toList())
    private fun ext(vararg categories: Category) = ScamScorer(rules(*categories), ScoringMode.EXTENSION_COMPATIBLE)
    private fun mobile(vararg categories: Category) = ScamScorer(rules(*categories), ScoringMode.MOBILE)

    @Nested
    inner class Levels {
        @Test fun `39 is low, 40 is medium`() {
            assertEquals(RiskLevel.LOW, ScamScorer.levelFor(39))
            assertEquals(RiskLevel.MEDIUM, ScamScorer.levelFor(40))
        }

        @Test fun `79 is medium, 80 is high`() {
            assertEquals(RiskLevel.MEDIUM, ScamScorer.levelFor(79))
            assertEquals(RiskLevel.HIGH, ScamScorer.levelFor(80))
        }

        @Test fun `nothing found is a score of 0 and low`() {
            val r = ext(cat("a", 50, "gift card")).score("See you at lunch")
            assertEquals(0, r.score)
            assertEquals(RiskLevel.LOW, r.level)
            assertTrue(r.findings.isEmpty())
        }

        @Test fun `null and empty text score 0`() {
            val s = ext(cat("a", 50, "gift card"))
            assertEquals(0, s.score(null).score)
            assertEquals(0, s.score("").score)
        }

        @Test fun `score is not capped at 100`() {
            val r = ext(cat("a", 60, "one", "two"), cat("b", 60, "three")).score("one two three")
            assertEquals(180, r.score)
            assertEquals(RiskLevel.HIGH, r.level)
        }
    }

    @Nested
    inner class Keywords {
        @Test fun `each matching keyword adds its category weight`() {
            val r = ext(cat("money", 45, "bitcoin", "wire transfer"), cat("rush", 15, "right now")).score(
                "Send bitcoin by wire transfer right now"
            )
            assertEquals(45 + 45 + 15, r.score)
        }

        @Test fun `a keyword counts once however often it appears`() {
            assertEquals(45, ext(cat("money", 45, "bitcoin")).score("bitcoin bitcoin BITCOIN").score)
        }

        @Test fun `overlapping keywords both count`() {
            // "amazon gift card" also contains "gift card", as in the real rules.
            assertEquals(100, ext(cat("cards", 50, "gift card", "amazon gift card")).score("buy an amazon gift card").score)
        }

        @Test fun `the same keyword in two categories counts in both`() {
            assertEquals(95, ext(cat("money", 45, "gift card"), cat("cards", 50, "gift card")).score("gift card").score)
        }

        @Test fun `matches whole words only`() {
            val s = ext(cat("id", 25, "army"))
            assertEquals(0, s.score("swarmy").score)
            assertEquals(0, s.score("army_base").score)
            assertEquals(25, s.score("the army.").score)
            assertEquals(25, s.score("army").score)
        }

        @Test fun `matching ignores case`() {
            assertEquals(40, ext(cat("imp", 40, "hmrc")).score("HMRC refund").score)
        }

        @Test fun `regex characters in keywords are literal`() {
            val s = ext(cat("x", 10, "gov.uk", "50/50"))
            assertEquals(10, s.score("visit gov.uk now").score)
            assertEquals(0, s.score("visit govxuk now").score)
            assertEquals(10, s.score("split it 50/50").score)
        }

        @Test fun `findings list longest keywords first within a category, categories in rules order`() {
            val r = ext(cat("b", 10, "gift", "gift card code"), cat("a", 5, "code")).score("gift card code")
            assertEquals(
                listOf(KeywordMatch("b", "gift card code", 10), KeywordMatch("b", "gift", 10), KeywordMatch("a", "code", 5)),
                r.findings,
            )
        }
    }

    @Nested
    inner class Duplicates {
        private val dup = cat("payment_request_tactics", 50, "next of kin", "lottery", "next of kin")

        @Test fun `extension mode counts a keyword listed twice in one category twice`() {
            assertEquals(100, ext(dup).score("you are his next of kin").score)
        }

        @Test fun `mobile mode counts it once`() {
            assertEquals(50, mobile(dup).score("you are his next of kin").score)
        }

        @Test fun `real rules - next of kin alone is high in extension mode, medium in mobile mode`() {
            val rules = RuleSet.loadBundled()
            val text = "I am writing to the next of kin"
            assertEquals(RiskLevel.HIGH, ScamScorer(rules, ScoringMode.EXTENSION_COMPATIBLE).score(text).level)
            assertEquals(RiskLevel.MEDIUM, ScamScorer(rules, ScoringMode.MOBILE).score(text).level)
        }
    }

    @Nested
    inner class ApostropheAndPercentQuirk {
        private val rules = RuleSet.loadBundled()

        @Test fun `extension mode never matches don't tell anyone`() {
            val found = ScamScorer(rules, ScoringMode.EXTENSION_COMPATIBLE).score("Don't tell anyone").findings
            assertTrue(found.none { it is KeywordMatch && it.phrase.contains("'") }, found.toString())
        }

        @Test fun `mobile mode matches don't tell anyone, with straight or curly apostrophe`() {
            val s = ScamScorer(rules, ScoringMode.MOBILE)
            for (text in listOf("Don't tell anyone", "Don\u2019t tell anyone")) {
                val phrases = s.score(text).findings.filterIsInstance<KeywordMatch>().map { it.phrase }
                assertTrue("don't tell anyone" in phrases && "don't tell" in phrases, "$text -> $phrases")
            }
        }

        @Test fun `300 percent match only matches in mobile mode`() {
            val text = "Get a 300% match bonus"
            fun phrases(mode: ScoringMode) =
                ScamScorer(rules, mode).score(text).findings.filterIsInstance<KeywordMatch>().map { it.phrase }
            assertTrue("300% match" !in phrases(ScoringMode.EXTENSION_COMPATIBLE))
            assertTrue("300% match" in phrases(ScoringMode.MOBILE))
        }

        @Test fun `accented Spanish only matches in mobile mode`() {
            val text = "Actualiza tu información de pago"
            fun phrases(mode: ScoringMode) =
                ScamScorer(rules, mode).score(text).findings.filterIsInstance<KeywordMatch>().map { it.phrase }
            assertTrue("actualiza tu informacion de pago" !in phrases(ScoringMode.EXTENSION_COMPATIBLE))
            assertTrue("actualiza tu informacion de pago" in phrases(ScoringMode.MOBILE))
        }
    }

    @Nested
    inner class Heuristics {
        private val empty = ext()

        @Test fun `an IP address adds 30, once`() {
            val r = empty.score("go to 10.0.0.1 or 192.168.1.1")
            assertEquals(30, r.score)
            assertEquals(listOf(HeuristicMatch(HeuristicMatch.IP_ADDRESS, 30)), r.findings)
        }

        @Test fun `version numbers with more than three digits per part are not IP addresses`() {
            assertEquals(0, empty.score("build 1234.5.6.7").score)
            assertEquals(0, empty.score("call 01.02.03").score)
        }

        @Test fun `no sender domain means no link or display name checks`() {
            // This is how the live extension always runs.
            assertEquals(0, empty.score("pay at evil.com/x", SenderInfo(displayName = "Your Bank")).score)
        }

        @Test fun `a link to another domain adds 15`() {
            val r = empty.score("pay at secure-paypa1.com/login", SenderInfo(senderDomain = "paypal.com"))
            assertEquals(listOf(HeuristicMatch(HeuristicMatch.LINK_DOMAIN_MISMATCH, 15)), r.findings)
        }

        @Test fun `a link on the sender's own domain or subdomain adds nothing`() {
            assertEquals(0, empty.score("see www.monzo.com/statements", SenderInfo(senderDomain = "monzo.com")).score)
            assertEquals(0, empty.score("see https://help.monzo.com/x", SenderInfo(senderDomain = "monzo.com")).score)
        }

        @Test fun `a display name without the sender's brand adds 25`() {
            val r = empty.score("hello", SenderInfo(senderDomain = "mail-delivery.ru", displayName = "Amazon"))
            assertEquals(listOf(HeuristicMatch(HeuristicMatch.DISPLAY_NAME_MISMATCH, 25)), r.findings)
        }

        @Test fun `a display name with the brand adds nothing`() {
            assertEquals(0, empty.score("hello", SenderInfo(senderDomain = "email.amazon.com", displayName = "Amazon.com")).score)
        }

        @Test fun `known quirk - two-part endings check the wrong label`() {
            // "amazon.co.uk" is checked as "co", so "Costco" passes and "Amazon UK" fails.
            assertEquals(0, empty.score("hi", SenderInfo(senderDomain = "amazon.co.uk", displayName = "Costco")).score)
            assertEquals(25, empty.score("hi", SenderInfo(senderDomain = "amazon.co.uk", displayName = "Amazon UK")).score)
        }

        @Test fun `heuristics add to keyword scores`() {
            val s = ext(cat("phish", 45, "verify your identity"))
            val r = s.score(
                "Verify your identity at http://1.2.3.4/login",
                SenderInfo(senderDomain = "bank.com", displayName = "Security Team"),
            )
            assertEquals(45 + 30 + 15 + 25, r.score)
        }
    }

    @Test fun `bundled rules score a long message in under 50 ms on average`() {
        val scorer = ScamScorer(RuleSet.loadBundled(), ScoringMode.MOBILE)
        val text = "Hi Mum, I lost my phone. ".repeat(40) + "Can you help with a payment today? http://evil.example/pay"
        repeat(20) { scorer.score(text) } // warm up
        val runs = 100
        val start = System.nanoTime()
        repeat(runs) { scorer.score(text) }
        val avgMs = (System.nanoTime() - start) / 1_000_000.0 / runs
        println("Average scoring time: %.2f ms".format(avgMs))
        assertTrue(avgMs < 50.0, "average $avgMs ms")
    }
}

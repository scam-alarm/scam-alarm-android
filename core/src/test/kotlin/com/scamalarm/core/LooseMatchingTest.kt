package com.scamalarm.core

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Looser keyword matching on the phone (Jon, 10 Dec 2026). */
class LooseMatchingTest {

    private val m = LooseMatcher(extraWindow = 3)
    private fun hit(keyword: String, text: String) =
        m.matches(m.pattern(keyword)!!, m.text(TextNormaliser.mobile(text)))

    @Nested
    inner class Stems {
        @Test fun `plurals, -ed, -ing and a final e reduce to the same stem`() {
            for ((a, b) in listOf("code" to "codes", "code" to "coded", "card" to "cards", "charge" to "charges",
                "charge" to "charged", "pay" to "paying", "renew" to "renews", "transfer" to "transferring",
                "company" to "companies", "box" to "boxes")) {
                assertEquals(LooseMatcher.stem(a), LooseMatcher.stem(b), "$a / $b")
            }
        }

        @Test fun `common irregular forms`() {
            assertEquals(LooseMatcher.stem("pay"), LooseMatcher.stem("paid"))
            assertEquals(LooseMatcher.stem("send"), LooseMatcher.stem("sent"))
            assertEquals(LooseMatcher.stem("buy"), LooseMatcher.stem("bought"))
        }

        @Test fun `numbers and short words are left alone`() {
            assertEquals("300", LooseMatcher.stem("300"))
            assertEquals("bus", LooseMatcher.stem("bus"))
        }
    }

    @Nested
    inner class Matching {
        @Test fun `any order, close together`() {
            assertTrue(hit("send the codes", "the codes, send them now"))
            assertTrue(hit("send the codes", "send me the codes"))
            assertTrue(hit("gift cards", "buy 4 cards, a gift for a client"))
        }

        @Test fun `word endings are ignored`() {
            assertTrue(hit("pay the fee", "the fee was paid"))
            assertTrue(hit("gift card code", "gift cards codes"))
        }

        @Test fun `too far apart does not match`() {
            // 2 main words + 3 = a window of 5 words.
            assertTrue(hit("send codes", "send a b c codes"))
            assertFalse(hit("send codes", "send a b c d codes"))
        }

        @Test fun `never across two sentences`() {
            assertFalse(hit("need surgery", "No further action needed. Your GP surgery"))
            assertTrue(hit("need surgery", "you need surgery urgently"))
        }

        @Test fun `a negation just before stops a loose match`() {
            assertFalse(hit("share code", "Never share this code with anyone"))
            assertFalse(hit("share code", "Don't share this code"))
            assertTrue(hit("share code", "please share the code"))
        }

        @Test fun `me, my, you and your count as main words`() {
            assertFalse(hit("share the code with me", "Don't share this code with anyone"))
            assertFalse(hit("share the code with me", "share the code with anyone"))
            assertTrue(hit("share the code with me", "can you share the code with me"))
        }

        @Test fun `a repeated word must appear twice`() {
            assertFalse(hit("pay pay", "pay now"))
            assertTrue(hit("pay pay", "pay now pay"))
        }
    }

    @Nested
    inner class NoLoosePattern {
        @Test fun `phrases with one main word only match exactly`() {
            assertNull(m.pattern("help me with"))
            assertNull(m.pattern("it is"))
        }

        @Test fun `phrases with fewer than two words besides me or you only match exactly`() {
            assertNull(m.pattern("you will get"))
        }

        @Test fun `a single word still matches its endings`() {
            assertTrue(hit("bitcoin", "send bitcoins"))
        }
    }

    @Nested
    inner class Scoring {
        private fun cat(id: String, weight: Int, vararg keywords: String, hard: Boolean = false) =
            Category(id, weight, "", keywords.toList(), hard)
        private fun scorer(vararg c: Category, profile: MobileProfile = MobileProfile()) =
            ScamScorer(RuleSet(c.toList(), version = 1, mobileProfile = profile), ScoringMode.MOBILE)

        @Test fun `a loose match adds 75 percent of the weight and is marked loose`() {
            val r = scorer(cat("codes", 40, "send the codes", hard = true)).score("the codes, send them")
            assertEquals(30, r.score)
            assertEquals(listOf(KeywordMatch("codes", "send the codes", 30, loose = true)), r.findings)
        }

        @Test fun `an exact match adds the full weight`() {
            assertEquals(40, scorer(cat("codes", 40, "send the codes", hard = true)).score("send the codes").score)
        }

        @Test fun `the same words never count twice in one category`() {
            // "gift card" matches exactly; "gift cards" would match the same words loosely.
            val r = scorer(cat("gift", 50, "gift cards", "gift card", hard = true)).score("a gift card for you")
            assertEquals(50, r.score)
        }

        @Test fun `loose hits in a money category follow the half-weight and 2x cap rule`() {
            val r = scorer(cat("gift", 40, "buy gift cards", "gift card code", "send gift card", "get gift cards", hard = true))
                .score("cards gift: get them, buy them, send the codes")
            // 30 + 15 + 15 + 15 would be 75, capped at 2 x 40 = 80; every hit here is loose.
            assertTrue(r.score <= 80, r.toString())
        }

        @Test fun `turned-down chat words match exactly only`() {
            val s = scorer(cat("pay", 50, "help me move", hard = true),
                profile = MobileProfile(demotedPhrases = mapOf("help me move" to 10)))
            assertEquals(0, s.score("move it, help me").score)
            assertEquals(10, s.score("help me move").score)
        }

        @Test fun `a turned-down phrase matched exactly also blocks a loose match on the same words`() {
            val s = scorer(cat("gift", 50, "gift cards", "gift card", hard = true),
                profile = MobileProfile(demotedPhrases = mapOf("gift card" to 15)))
            assertEquals(15, s.score("a little gift card in your card").score)
        }

        @Test fun `loose matching can be switched off in the rules file`() {
            val s = scorer(cat("codes", 40, "send the codes", hard = true), profile = MobileProfile(looseMatching = false))
            assertEquals(0, s.score("the codes, send them").score)
        }

        @Test fun `extension mode never matches loosely`() {
            val rules = RuleSet(listOf(cat("codes", 40, "send the codes")))
            assertEquals(0, ScamScorer(rules, ScoringMode.EXTENSION_COMPATIBLE).score("the codes, send them").score)
        }
    }

    @Nested
    inner class Bundled {
        private val scorer = ScamScorer(RuleSet.loadBundledV2(), ScoringMode.MOBILE)

        @Test fun `reworded scams are found`() {
            assertTrue(scorer.score("Hi it's me, a code was sent to your phone by mistake, can you send it to me?").level != RiskLevel.LOW)
            assertTrue(scorer.score("Pop to the shop and get 4 Apple cards, gift for a client. Scratch off and send the code").level != RiskLevel.LOW)
        }

        @Test fun `everyday texts from proposal 0003 stay low`() {
            assertEquals(RiskLevel.LOW, scorer.score("Happy birthday love! There's a little gift card in your card x").level)
            assertEquals(RiskLevel.LOW, scorer.score("I'll pay you back for the concert tickets on Friday!").level)
            assertEquals(RiskLevel.LOW, scorer.score("Hi everyone, Sam here, this is my new number, please save it").level)
        }

        @Test fun `hi mum new number scams still warn after proposal 0003`() {
            val r = scorer.score("Hi Mum, it's me, I dropped my phone in the toilet so this is my new number. Can you help me with a bill? I need to pay it today, I'll pay you back tomorrow x")
            assertEquals(RiskLevel.MEDIUM, r.level)
        }

        @Test fun `real security code texts stay low`() {
            assertEquals(RiskLevel.LOW, scorer.score("Your Barclays code is 551204. Never share this code with anyone, even us.").level)
            assertEquals(RiskLevel.LOW, scorer.score("Your WhatsApp code is 482-913. Don't share this code with anyone.").level)
        }

        @Test fun `the bundled file has loose matching on at 75 percent`() {
            val p = RuleSet.loadBundledV2().mobileProfile!!
            assertTrue(p.looseMatching)
            assertEquals(0.75, p.looseFactor)
            assertEquals(3, p.looseExtraWindow)
        }

        @Test fun `scoring stays fast with loose matching`() {
            val text = "Hi Mum, it's me, I dropped my phone in the toilet so this is my new number. " +
                "Can you help me with a bill? I need to pay it today, I'll pay you back tomorrow x"
            repeat(20) { scorer.score(text) }
            val start = System.nanoTime()
            repeat(200) { scorer.score(text) }
            val avgMs = (System.nanoTime() - start) / 200 / 1e6
            assertTrue(avgMs < 50, "average $avgMs ms")
        }
    }
}

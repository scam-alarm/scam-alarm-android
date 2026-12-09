package com.scamalarm.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProposalTest {

    private val base = RuleSet(
        listOf(Category("money", 40, "", listOf("bitcoin", "wallet")), Category("rush", 15, "", listOf("now"))),
        version = 4, mobileProfile = MobileProfile(),
    )

    private fun apply(json: String) = Proposal.parse(json).applyTo(base)

    @Test fun `add keywords cleans them and skips ones already there`() {
        val r = apply("""{"id":"p","changes":[{"op":"add_keywords","category":"money","keywords":["  Gift   Card ","bitcoin"]}]}""")
        assertEquals(listOf("bitcoin", "wallet", "gift card"), r.category("money")!!.keywords)
    }

    @Test fun `remove keywords`() {
        val r = apply("""{"id":"p","changes":[{"op":"remove_keywords","category":"money","keywords":["Wallet"]}]}""")
        assertEquals(listOf("bitcoin"), r.category("money")!!.keywords)
    }

    @Test fun `set weight`() {
        assertEquals(55, apply("""{"id":"p","changes":[{"op":"set_weight","category":"rush","weight":55}]}""").category("rush")!!.weight)
    }

    @Test fun `add category goes at the end`() {
        val r = apply("""{"id":"p","changes":[{"op":"add_category","category":"otp","weight":45,"hard_signal":true,
            "description":"codes","keywords":["Reply with the code","reply with the code"]}]}""")
        assertEquals(Category("otp", 45, "codes", listOf("reply with the code"), true), r.categories.last())
    }

    @Test fun `demote and blocklist changes`() {
        val r = apply("""{"id":"p","changes":[{"op":"demote","phrase":"NHS","weight":10},
            {"op":"blocklist_add","domains":["Bad.Example"],"senders":[" +447700900123 "]}]}""")
        assertEquals(mapOf("nhs" to 10), r.mobileProfile!!.demotedPhrases)
        assertEquals(Blocklist(setOf("bad.example"), setOf("+447700900123")), r.blocklist)
        val removed = Proposal.parse("""{"id":"q","changes":[{"op":"blocklist_remove","domains":["bad.example"]}]}""").applyTo(r)
        assertEquals(emptySet(), removed.blocklist.domains)
    }

    @Test fun `applying keeps the version, the publisher sets the next one`() {
        assertEquals(4, apply("""{"id":"p","changes":[]}""").version)
    }

    @Test fun `changes that do not fit are refused`() {
        assertThrows<IllegalArgumentException> { apply("""{"id":"p","changes":[{"op":"set_weight","category":"nope","weight":5}]}""") }
        assertThrows<IllegalArgumentException> { apply("""{"id":"p","changes":[{"op":"add_category","category":"money","weight":5,"keywords":["x"]}]}""") }
        assertThrows<IllegalArgumentException> { apply("""{"id":"p","changes":[{"op":"explode"}]}""") }
    }

    @Test fun `blocklist-only proposals are marked`() {
        assertTrue(Proposal.parse("""{"id":"p","changes":[{"op":"blocklist_add","domains":["x.example"]}]}""").isBlocklistOnly)
        assertFalse(Proposal.parse("""{"id":"p","changes":[{"op":"demote","phrase":"x","weight":0}]}""").isBlocklistOnly)
    }

    @Test fun `the example proposal in the repo parses and applies to the bundled rules`() {
        val json = java.io.File("../proposals/example-mobile-categories.json").readText()
        val r = Proposal.parse(json).applyTo(RuleSet.loadBundledV2())
        assertEquals(30, r.categories.size)
        assertEquals(emptyList(), RuleUpdateValidator.contentProblems(r.copy(version = 2), RuleSet.loadBundledV2()))
    }
}

package com.scamalarm.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleSetTest {

    private val bundled = RuleSet.loadBundled()

    @Test fun `bundled rules have the extension's 25 categories and 2049 keywords`() {
        assertEquals(25, bundled.categories.size)
        assertEquals(2049, bundled.categories.sumOf { it.keywords.size })
    }

    @Test fun `bundled rules keep the extension's category order`() {
        assertEquals("financial_high_risk", bundled.categories.first().id)
        assertEquals("fake_software", bundled.categories.last().id)
    }

    @Test fun `all 16 required categories are in the bundled rules`() {
        assertEquals(16, RuleSet.REQUIRED_CATEGORIES.size)
        assertEquals(emptyList(), bundled.missingRequiredCategories())
    }

    @Test fun `a rule set missing required categories reports them`() {
        val trimmed = RuleSet(bundled.categories.filterNot { it.id == "gift_card_scam" || it.id == "fake_software" })
        assertEquals(listOf("gift_card_scam", "fake_software"), trimmed.missingRequiredCategories())
    }

    @Test fun `bundled weights match the extension`() {
        val expected = mapOf(
            "financial_high_risk" to 45, "urgency_tactics" to 15, "relationship_manipulation" to 35,
            "location_red_flags" to 20, "language_patterns" to 10, "identity_red_flags" to 25,
            "business_wealth_claims" to 15, "payment_request_tactics" to 50, "scarcity_exclusivity" to 10,
            "trust_building_deception" to 20, "isolation_control" to 35, "victim_blaming_guilt" to 25,
            "fake_emergencies" to 35, "fake_invoice_scam" to 45, "account_threat_scam" to 40,
            "credential_phishing" to 45, "gift_card_scam" to 50, "impersonation_scam" to 40,
            "crypto_investment_scam" to 45, "document_sharing_phishing" to 40, "sextortion_scam" to 50,
            "fake_job_scam" to 40, "gambling_spam" to 35, "health_scam" to 40, "fake_software" to 35,
        )
        assertEquals(expected, bundled.categories.associate { it.id to it.weight })
    }

    @Test fun `the 4 duplicate keywords are kept, all in payment_request_tactics`() {
        val dups = bundled.categories.associate { c -> c.id to c.keywords.groupingBy { it }.eachCount().filterValues { it > 1 } }
            .filterValues { it.isNotEmpty() }
        assertEquals(
            mapOf("payment_request_tactics" to mapOf("next of kin" to 2, "sole beneficiary" to 2, "deceased client" to 2, "died intestate" to 2)),
            dups,
        )
    }

    @Test fun `missing or zero weight becomes 10, missing description becomes empty`() {
        val r = RuleSet.parse("""{"a":{"keywords":["x"]},"b":{"weight":0,"keywords":[]}}""")
        assertEquals(10, r.category("a")!!.weight)
        assertEquals(10, r.category("b")!!.weight)
        assertEquals("", r.category("a")!!.description)
    }

    @Test fun `bad rules are rejected`() {
        assertThrows<IllegalArgumentException> { RuleSet.parse("[]") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"a":5}""") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"a":{"weight":"high"}}""") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"a":{"weight":1.5}}""") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"a":{"keywords":[1]}}""") }
    }

    @Test fun `every bundled keyword is lowercase ASCII`() {
        val bad = bundled.categories.flatMap { c -> c.keywords.filter { k -> k != k.lowercase() || k.any { it.code > 127 } } }
        assertTrue(bad.isEmpty(), bad.toString())
    }
}

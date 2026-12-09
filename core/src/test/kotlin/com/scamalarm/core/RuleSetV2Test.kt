package com.scamalarm.core

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleSetV2Test {

    private val v2 = RuleSet.loadBundledV2()

    @Test fun `bundled v2 starts with the extension's categories and keywords in the same order`() {
        val v1 = RuleSet.loadBundled()
        assertEquals(3, v2.version)
        assertEquals(v1.categories.map { it.copy(hardSignal = false) }, v2.categories.take(25).map { it.copy(hardSignal = false) })
    }

    @Test fun `bundled v2 has the 5 phone categories Jon approved`() {
        assertEquals(
            listOf("verification_code_theft", "new_number_family", "delivery_toll_fee", "bank_safe_account", "task_job_scam"),
            v2.categories.drop(25).map { it.id },
        )
        val keywords = v2.categories.flatMap { it.keywords }
        assertTrue("earn 300" in keywords)
        assertTrue("to avoid a" !in keywords)
    }

    @Test fun `hard-signal categories are the 7 Jon confirmed plus 4 of the new phone ones`() {
        assertEquals(
            setOf("financial_high_risk", "payment_request_tactics", "fake_invoice_scam", "credential_phishing",
                "gift_card_scam", "crypto_investment_scam", "document_sharing_phishing",
                "verification_code_theft", "delivery_toll_fee", "bank_safe_account", "task_job_scam"),
            v2.categories.filter { it.hardSignal }.map { it.id }.toSet(),
        )
    }

    @Test fun `bundled v2 has the mobile profile from the spec`() {
        val p = v2.mobileProfile!!
        assertEquals(0.5, p.repeatHitFactor)
        assertEquals(2.0, p.categoryCapFactor)
        assertEquals(70, p.softCap)
        assertEquals(100, p.displayCap)
        assertEquals(
            mapOf("can you help" to 0, "wedding" to 0, "nhs" to 10, "general" to 5, "captain" to 5, "major" to 5, "help me with" to 10,
                // Proposal 0003, approved by Jon
                "gift card" to 15, "i'll pay you back" to 15, "this is my new number" to 15, "my new number" to 5, "save this number" to 5),
            p.demotedPhrases,
        )
        assertEquals(Thresholds(40, 80), v2.thresholds)
    }

    @Test fun `bundled v2 passes the update checks`() {
        assertEquals(emptyList(), RuleUpdateValidator.contentProblems(v2, null))
    }

    @Test fun `writing and reading back gives the same rules`() {
        val withBlocklist = v2.copy(version = 7, publishedAt = "2026-12-09T10:00:00Z",
            blocklist = Blocklist(setOf("bad.example"), setOf("+447700900123")))
        val again = RuleSet.parse(withBlocklist.toV2Json())
        assertEquals(withBlocklist.categories, again.categories)
        assertEquals(7, again.version)
        assertEquals("2026-12-09T10:00:00Z", again.publishedAt)
        assertEquals(withBlocklist.mobileProfile, again.mobileProfile)
        assertEquals(withBlocklist.blocklist, again.blocklist)
        assertEquals(withBlocklist.toV2Json(), again.toV2Json())
    }

    @Test fun `legacy files have version 0 and no mobile profile`() {
        val legacy = RuleSet.parse("""{"a":{"weight":20,"keywords":["x"]}}""")
        assertEquals(0, legacy.version)
        assertNull(legacy.mobileProfile)
    }

    @Test fun `a minimal v2 file uses the defaults`() {
        val r = RuleSet.parse("""{"format":2,"version":3,"thresholds":{"medium":40,"high":80},
            "categories":[{"id":"a","weight":20,"keywords":["x"]}]}""")
        assertEquals(3, r.version)
        assertEquals(false, r.categories[0].hardSignal)
        assertEquals(Blocklist(), r.blocklist)
    }

    @Test fun `bad v2 files are refused`() {
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"format":3}""") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"format":2,"thresholds":{"medium":40,"high":80},"categories":[]}""") }
        assertThrows<IllegalArgumentException> { RuleSet.parse("""{"format":2,"version":1,"categories":[]}""") }
        val dup = """{"format":2,"version":1,"thresholds":{"medium":40,"high":80},
            "categories":[{"id":"a","keywords":["x"]},{"id":"a","keywords":["y"]}]}"""
        assertTrue(assertThrows<IllegalArgumentException> { RuleSet.parse(dup) }.message!!.contains("twice"))
    }
}

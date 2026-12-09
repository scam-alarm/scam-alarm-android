package com.scamalarm.core

import org.junit.jupiter.api.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RuleUpdateValidatorTest {

    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val validator = RuleUpdateValidator(pair.public)
    private val current = RuleSet.loadBundledV2()
    private val next = current.version + 1

    private fun signed(rules: RuleSet): Pair<ByteArray, String> {
        val bytes = rules.toV2Json().toByteArray()
        return bytes to RulesSignature.signRawBase64(bytes, pair.private)
    }

    private fun reasons(rules: RuleSet): List<String> {
        val (bytes, sig) = signed(rules)
        return (validator.check(bytes, sig, current) as RuleUpdateValidator.Result.Rejected).reasons
    }

    @Test fun `a newer, signed, complete file is accepted`() {
        val (bytes, sig) = signed(current.copy(version = next))
        val result = validator.check(bytes, sig, current)
        assertIs<RuleUpdateValidator.Result.Accepted>(result)
        assertEquals(next, result.rules.version)
    }

    @Test fun `a wrong signature is refused before anything else`() {
        val (bytes, _) = signed(current.copy(version = next))
        val (_, otherSig) = signed(current.copy(version = next + 1))
        assertEquals(listOf("The signature is wrong"),
            (validator.check(bytes, otherSig, current) as RuleUpdateValidator.Result.Rejected).reasons)
    }

    @Test fun `the same or an older version is refused`() {
        assertTrue(reasons(current.copy(version = current.version)).any { "not newer" in it })
        assertTrue(reasons(current.copy(version = 1)).any { "not newer" in it })
    }

    @Test fun `a missing required category is refused`() {
        val r = reasons(current.copy(version = next, categories = current.categories.filterNot { it.id == "gift_card_scam" }))
        assertTrue(r.any { "gift_card_scam" in it })
    }

    @Test fun `a sharp drop in keywords is refused, a small one is allowed`() {
        fun trimmed(share: Double) = current.copy(version = next, categories = current.categories.map {
            it.copy(keywords = it.keywords.take(maxOf(1, (it.keywords.size * share).toInt())))
        })
        assertTrue(reasons(trimmed(0.5)).any { "drops" in it })
        val (bytes, sig) = signed(trimmed(0.9))
        assertIs<RuleUpdateValidator.Result.Accepted>(validator.check(bytes, sig, current))
    }

    @Test fun `bad thresholds are refused`() {
        assertTrue(reasons(current.copy(version = next, thresholds = Thresholds(80, 40))).any { "Thresholds" in it })
        assertTrue(reasons(current.copy(version = next, thresholds = Thresholds(0, 80))).any { "Thresholds" in it })
    }

    @Test fun `weights out of range, empty categories and uppercase keywords are refused`() {
        val first = current.categories[0]
        val r = reasons(current.copy(version = next, categories = listOf(
            first.copy(weight = 500), first.copy(id = "empty", keywords = emptyList()),
            first.copy(id = "shouty", keywords = listOf("Bitcoin")),
        ) + current.categories.drop(1)))
        assertTrue(r.any { "weight 500" in it })
        assertTrue(r.any { "'empty' has no keywords" in it })
        assertTrue(r.any { "Bitcoin" in it })
    }

    @Test fun `a soft cap at or above high is refused`() {
        val r = reasons(current.copy(version = next, mobileProfile = current.mobileProfile!!.copy(softCap = 80)))
        assertTrue(r.any { "soft_cap" in it })
    }

    @Test fun `bad loose matching settings are refused`() {
        val p = current.mobileProfile!!
        assertTrue(reasons(current.copy(version = next, mobileProfile = p.copy(looseFactor = 1.5))).any { "loose_matching.factor" in it })
        assertTrue(reasons(current.copy(version = next, mobileProfile = p.copy(looseExtraWindow = 50))).any { "extra_window" in it })
    }

    @Test fun `a legacy file is refused as an update`() {
        val legacy = RuleSet.loadBundled()
        val bytes = RuleSet::class.java.getResourceAsStream(RuleSet.BUNDLED_RESOURCE)!!.readBytes()
        val r = validator.check(bytes, RulesSignature.signRawBase64(bytes, pair.private), current)
        assertTrue((r as RuleUpdateValidator.Result.Rejected).reasons.any { "format 2" in it })
        assertEquals(25, legacy.categories.size)
    }

    @Test fun `unreadable files are refused`() {
        val bytes = "{not json".toByteArray()
        val r = validator.check(bytes, RulesSignature.signRawBase64(bytes, pair.private), current)
        assertTrue((r as RuleUpdateValidator.Result.Rejected).reasons.single().startsWith("The file could not be read"))
    }
}

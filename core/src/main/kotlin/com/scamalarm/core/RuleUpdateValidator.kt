package com.scamalarm.core

import java.security.PublicKey

/**
 * Decides whether a downloaded rules file may replace the rules the phone has now
 * (spec, Tech tab, update checks). On any problem the phone keeps its last good file.
 * Rolling back is done by publishing an old file again with a higher version number.
 */
class RuleUpdateValidator(
    private val publicKey: PublicKey,
    /** Most a new file may lose, as a share of the current keyword count. */
    private val maxKeywordDrop: Double = 0.20,
) {
    sealed interface Result {
        data class Accepted(val rules: RuleSet) : Result
        data class Rejected(val reasons: List<String>) : Result
    }

    fun check(fileBytes: ByteArray, signatureBase64: String, current: RuleSet?): Result {
        if (!RulesSignature.verify(fileBytes, signatureBase64, publicKey)) {
            return Result.Rejected(listOf("The signature is wrong"))
        }
        val rules = try {
            RuleSet.parse(fileBytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            return Result.Rejected(listOf("The file could not be read: ${e.message}"))
        }
        val reasons = contentProblems(rules, current, maxKeywordDrop)
        return if (reasons.isEmpty()) Result.Accepted(rules) else Result.Rejected(reasons)
    }

    companion object {
        const val MAX_WEIGHT = 100

        /** Every check except the signature. Also used by the rules CLI before signing. */
        fun contentProblems(rules: RuleSet, current: RuleSet?, maxKeywordDrop: Double = 0.20): List<String> {
            val reasons = ArrayList<String>()
            if (rules.version <= 0) reasons += "Not a format 2 file with a version number"
            if (current != null && rules.version <= current.version) {
                reasons += "Version ${rules.version} is not newer than ${current.version}"
            }
            rules.missingRequiredCategories().takeIf { it.isNotEmpty() }?.let {
                reasons += "Required categories missing: ${it.joinToString()}"
            }
            if (!rules.thresholds.isValid) {
                reasons += "Thresholds must be 0 < medium < high (got ${rules.thresholds.medium}, ${rules.thresholds.high})"
            }
            for (c in rules.categories) {
                if (c.weight !in 1..MAX_WEIGHT) reasons += "Category '${c.id}' weight ${c.weight} is outside 1 to $MAX_WEIGHT"
                if (c.keywords.isEmpty()) reasons += "Category '${c.id}' has no keywords"
                c.keywords.firstOrNull { it.isBlank() || it != it.trim() || it != it.lowercase() }?.let {
                    reasons += "Category '${c.id}' has a keyword that is blank, padded or not lowercase: \"$it\""
                }
            }
            rules.mobileProfile?.let { p ->
                if (p.repeatHitFactor !in 0.0..1.0) reasons += "repeat_hit_factor must be 0 to 1"
                if (p.categoryCapFactor < 1.0) reasons += "category_cap_factor must be at least 1"
                if (p.softCap !in 1 until rules.thresholds.high) reasons += "soft_cap must be below the high threshold"
                if (p.displayCap < rules.thresholds.high) reasons += "display_cap must be at least the high threshold"
                if (p.looseFactor !in 0.0..1.0) reasons += "loose_matching.factor must be 0 to 1"
                if (p.looseExtraWindow !in 0..10) reasons += "loose_matching.extra_window must be 0 to 10"
                p.demotedPhrases.filterValues { it !in 0..MAX_WEIGHT }.keys.firstOrNull()?.let {
                    reasons += "Demoted phrase \"$it\" has a weight outside 0 to $MAX_WEIGHT"
                }
            }
            if (current != null && current.keywordCount > 0) {
                val drop = 1.0 - rules.keywordCount.toDouble() / current.keywordCount
                if (drop > maxKeywordDrop) {
                    reasons += "Keyword count drops from ${current.keywordCount} to ${rules.keywordCount} " +
                        "(more than ${(maxKeywordDrop * 100).toInt()}%)"
                }
            }
            return reasons
        }
    }
}

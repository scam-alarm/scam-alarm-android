package com.scamalarm.core

import java.util.Locale

enum class RiskLevel { LOW, MEDIUM, HIGH }

/** Why a score went up. */
sealed interface Finding {
    val weight: Int
}

/** A keyword from the rules matched the message. */
data class KeywordMatch(val category: String, val phrase: String, override val weight: Int) : Finding

/** One of the extra checks fired: [IP_ADDRESS], [LINK_DOMAIN_MISMATCH] or [DISPLAY_NAME_MISMATCH]. */
data class HeuristicMatch(val id: String, override val weight: Int) : Finding {
    companion object {
        const val IP_ADDRESS = "link_ip_found"
        const val LINK_DOMAIN_MISMATCH = "link_domain_mismatch"
        const val DISPLAY_NAME_MISMATCH = "display_vs_email_mismatch"
    }
}

data class ScoreResult(val score: Int, val level: RiskLevel, val findings: List<Finding>)

/**
 * Who sent the message, when known. Both checks that use it only run when
 * [senderDomain] is set. The Chrome extension never passes it, so in the live
 * extension these checks never fire.
 */
data class SenderInfo(val senderDomain: String? = null, val displayName: String? = null)

/**
 * Port of content.js's scorer (function K):
 * each keyword that matches as a whole word adds its category weight once;
 * an IP address adds 30; with a sender domain, a link to another domain adds 15,
 * and a display name that does not contain the sender's brand adds 25.
 * Medium from 40, high from 80. The score is not capped.
 */
class ScamScorer(
    rules: RuleSet,
    val mode: ScoringMode = ScoringMode.EXTENSION_COMPATIBLE,
) {
    private class CompiledKeyword(val phrase: String, val needle: String, val regex: Regex)
    private class CompiledCategory(val id: String, val weight: Int, val patterns: List<CompiledKeyword>)

    private val compiled: List<CompiledCategory> = rules.categories.map { category ->
        val keywords = when (mode) {
            ScoringMode.EXTENSION_COMPATIBLE -> category.keywords
            ScoringMode.MOBILE -> category.keywords.distinct()
        }
        // content.js sorts longest first (stable sort), which only affects the order of findings.
        val patterns = keywords.sortedByDescending { it.length }
            .map { CompiledKeyword(it, it.lowercase(Locale.ROOT), keywordPattern(it)) }
        CompiledCategory(category.id, category.weight, patterns)
    }

    fun score(text: String?, sender: SenderInfo = SenderInfo()): ScoreResult {
        val normalised = TextNormaliser.normalise(text, mode)
        val findings = ArrayList<Finding>()
        var score = 0

        for (category in compiled) {
            for (k in category.patterns) {
                // Normalised text is lowercase, so a keyword can only match where its
                // lowercase text appears. The cheap check skips most regex runs.
                if (normalised.contains(k.needle) && k.regex.containsMatchIn(normalised)) {
                    score += category.weight
                    findings.add(KeywordMatch(category.id, k.phrase, category.weight))
                }
            }
        }

        if (LinkAnalyser.containsIpAddress(normalised)) {
            score += IP_ADDRESS_WEIGHT
            findings.add(HeuristicMatch(HeuristicMatch.IP_ADDRESS, IP_ADDRESS_WEIGHT))
        }

        val senderDomain = sender.senderDomain
        if (!senderDomain.isNullOrEmpty()) {
            val hosts = LinkAnalyser.hostNames(normalised)
            if (hosts.any { !it.contains(senderDomain) && !senderDomain.contains(it) }) {
                score += LINK_DOMAIN_MISMATCH_WEIGHT
                findings.add(HeuristicMatch(HeuristicMatch.LINK_DOMAIN_MISMATCH, LINK_DOMAIN_MISMATCH_WEIGHT))
            }
            val displayName = sender.displayName
            if (!displayName.isNullOrEmpty()) {
                // content.js takes the last two labels and then the first of those, so
                // "amazon.co.uk" is checked as "co". Kept as is for the same scores.
                val brand = senderDomain.split(".").takeLast(2).joinToString(".").split(".")[0]
                if (!displayName.lowercase().contains(brand)) {
                    score += DISPLAY_NAME_MISMATCH_WEIGHT
                    findings.add(HeuristicMatch(HeuristicMatch.DISPLAY_NAME_MISMATCH, DISPLAY_NAME_MISMATCH_WEIGHT))
                }
            }
        }

        return ScoreResult(score, levelFor(score), findings)
    }

    companion object {
        const val MEDIUM_AT = 40
        const val HIGH_AT = 80
        const val IP_ADDRESS_WEIGHT = 30
        const val LINK_DOMAIN_MISMATCH_WEIGHT = 15
        const val DISPLAY_NAME_MISMATCH_WEIGHT = 25

        fun levelFor(score: Int): RiskLevel = when {
            score >= HIGH_AT -> RiskLevel.HIGH
            score >= MEDIUM_AT -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        /** content.js: new RegExp("(^|[^A-Za-z0-9_])" + escaped + "($|[^A-Za-z0-9_])", "i"). */
        internal fun keywordPattern(keyword: String): Regex =
            Regex("(?:^|[^A-Za-z0-9_])" + Regex.escape(keyword) + "(?:\\z|[^A-Za-z0-9_])", RegexOption.IGNORE_CASE)
    }
}

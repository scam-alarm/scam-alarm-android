package com.scamalarm.core

import java.util.Locale

enum class RiskLevel { LOW, MEDIUM, HIGH }

/** Why a score went up. */
sealed interface Finding {
    val weight: Int
}

/** A keyword from the rules matched the message. */
data class KeywordMatch(
    val category: String,
    val phrase: String,
    override val weight: Int,
    /** True when it matched loosely (other word order, gaps or endings), phone only. */
    val loose: Boolean = false,
) : Finding

/** One of the extra checks fired: [IP_ADDRESS], [LINK_DOMAIN_MISMATCH] or [DISPLAY_NAME_MISMATCH]. */
data class HeuristicMatch(val id: String, override val weight: Int) : Finding {
    companion object {
        const val IP_ADDRESS = "link_ip_found"
        const val LINK_DOMAIN_MISMATCH = "link_domain_mismatch"
        const val DISPLAY_NAME_MISMATCH = "display_vs_email_mismatch"

        // Mobile only.
        const val BLOCKLISTED_DOMAIN = "blocklisted_domain"
        const val BLOCKLISTED_SENDER = "blocklisted_sender"
        /** A web link is in the message (weight 0: it only counts as a hard signal). */
        const val WEB_LINK = "web_link"
    }
}

/**
 * [score] is the raw score and sets [level]. [displayScore] is what people see:
 * the same as [score] in extension mode, capped (at 100 by default) in mobile mode.
 * [hardSignal] is true when money, codes, logins or a risky web link were found.
 */
data class ScoreResult(
    val score: Int,
    val level: RiskLevel,
    val findings: List<Finding>,
    val displayScore: Int = score,
    val hardSignal: Boolean = false,
)

/**
 * Who sent the message, when known. Both checks that use it only run when
 * [senderDomain] is set. The Chrome extension never passes it, so in the live
 * extension these checks never fire.
 */
data class SenderInfo(
    val senderDomain: String? = null,
    val displayName: String? = null,
    /** Phone number, short code or email address as the notification shows it (mobile blocklist check). */
    val address: String? = null,
)

/**
 * Port of content.js's scorer (function K), plus the phone's mobile profile.
 *
 * Extension mode (exactly as content.js): each keyword that matches as a whole word
 * adds its category weight once; an IP address adds 30; with a sender domain, a link
 * to another domain adds 15, and a display name that does not contain the sender's
 * brand adds 25. The score is not capped.
 *
 * Mobile mode (spec, Tech tab): duplicate keywords count once; extra hits in one
 * category add half the weight each, up to 2x the weight, except in hard-signal
 * categories, where every hit adds the full weight; chat-noisy phrases are
 * demoted; blocklisted web domains and senders add a high-level weight; with no hard
 * signal the total is capped at 70 (so at most medium); the display score is capped at 100.
 *
 * Levels come from the rule set's thresholds (medium 40, high 80 by default).
 */
class ScamScorer(
    rules: RuleSet,
    val mode: ScoringMode = ScoringMode.EXTENSION_COMPATIBLE,
) {
    private class CompiledKeyword(
        val phrase: String,
        val needle: String,
        val regex: Regex,
        val demotedWeight: Int?,
        val loose: LooseMatcher.Pattern?,
    ) {
        // Turned-down chat words match exactly only: they are already noisy. Their pattern
        // is still kept, so an exact hit blocks a loose hit on the same words.
        val looseAllowed: Boolean get() = demotedWeight == null
    }
    private class CompiledCategory(val id: String, val weight: Int, val hardSignal: Boolean, val patterns: List<CompiledKeyword>)

    val thresholds: Thresholds = rules.thresholds
    private val profile: MobileProfile = rules.mobileProfile ?: MobileProfile()
    private val blocklist: Blocklist = rules.blocklist
    private val looseMatcher: LooseMatcher? =
        if (mode == ScoringMode.MOBILE && profile.looseMatching) LooseMatcher(profile.looseExtraWindow) else null

    private val compiled: List<CompiledCategory> = rules.categories.map { category ->
        val keywords = when (mode) {
            ScoringMode.EXTENSION_COMPATIBLE -> category.keywords
            ScoringMode.MOBILE -> category.keywords.distinct()
        }
        // content.js sorts longest first (stable sort), which only affects the order of findings.
        val patterns = keywords.sortedByDescending { it.length }.map {
            val demoted = if (mode == ScoringMode.MOBILE) profile.demotedPhrases[it.lowercase(Locale.ROOT)] else null
            CompiledKeyword(it, it.lowercase(Locale.ROOT), keywordPattern(it), demoted, looseMatcher?.pattern(it))
        }
        CompiledCategory(category.id, category.weight, category.hardSignal, patterns)
    }

    fun levelFor(score: Int): RiskLevel = when {
        score >= thresholds.high -> RiskLevel.HIGH
        score >= thresholds.medium -> RiskLevel.MEDIUM
        else -> RiskLevel.LOW
    }

    fun score(text: String?, sender: SenderInfo = SenderInfo()): ScoreResult = when (mode) {
        ScoringMode.EXTENSION_COMPATIBLE -> scoreExtension(text, sender)
        ScoringMode.MOBILE -> scoreMobile(text, sender)
    }

    private fun matches(normalised: String, k: CompiledKeyword): Boolean =
        // Normalised text is lowercase, so a keyword can only match where its
        // lowercase text appears. The cheap check skips most regex runs.
        normalised.contains(k.needle) && k.regex.containsMatchIn(normalised)

    private fun scoreExtension(text: String?, sender: SenderInfo): ScoreResult {
        val normalised = TextNormaliser.normalise(text, mode)
        val findings = ArrayList<Finding>()
        var score = 0

        for (category in compiled) {
            for (k in category.patterns) {
                if (matches(normalised, k)) {
                    score += category.weight
                    findings.add(KeywordMatch(category.id, k.phrase, category.weight))
                }
            }
        }
        score += senderAndLinkChecks(normalised, sender, findings)
        return ScoreResult(score, levelFor(score), findings)
    }

    private fun scoreMobile(text: String?, sender: SenderInfo): ScoreResult {
        val normalised = TextNormaliser.normalise(text, mode)
        val findings = ArrayList<Finding>()
        var score = 0
        var hard = false
        val looseText = looseMatcher?.text(normalised)

        for (category in compiled) {
            var hits = 0
            var categoryScore = 0.0
            // Exact matches first, then loose ones. A loose match is skipped when a keyword in
            // this category with the same main words already matched ("gift card" / "gift cards").
            val exactHits = category.patterns.filter { matches(normalised, it) }
            val seen = exactHits.mapNotNullTo(HashSet()) { it.loose?.signature }
            val looseHits = if (looseText == null) emptyList() else category.patterns.filter { k ->
                k !in exactHits && k.looseAllowed && k.loose != null && k.loose.signature !in seen &&
                    looseMatcher!!.matches(k.loose, looseText) && seen.add(k.loose.signature)
            }
            for (k in exactHits + looseHits) {
                val loose = k in looseHits
                val demoted = k.demotedWeight
                if (demoted != null) {
                    if (demoted > 0) {
                        score += demoted
                        findings.add(KeywordMatch(category.id, k.phrase, demoted, loose))
                    }
                    continue
                }
                val base = if (loose) category.weight * profile.looseFactor else category.weight.toDouble()
                // Hard-signal categories (money, codes, logins) add the full weight for every
                // phrase, as in the extension (Jon, 10 Dec 2026). Others: half for extra hits, capped.
                // Exact hits in money/code/login categories add the full weight, uncapped (Jon).
                // Loose hits always follow the half-weight and 2x cap rule, so overlapping
                // phrases matched loosely ("gift card code", "buy gift cards"...) can't pile up.
                val counted = if (category.hardSignal && !loose) base else {
                    val add = if (hits == 0) base else base * profile.repeatHitFactor
                    minOf(add, maxOf(category.weight * profile.categoryCapFactor - categoryScore, 0.0))
                }
                hits++
                categoryScore += counted
                findings.add(KeywordMatch(category.id, k.phrase, Math.round(counted).toInt(), loose))
            }
            if (hits > 0) {
                score += Math.round(categoryScore).toInt()
                if (category.hardSignal) hard = true
            }
        }

        val before = findings.size
        score += senderAndLinkChecks(normalised, sender, findings)

        val hosts = LinkAnalyser.hostNames(normalised)
        if (hosts.isNotEmpty()) findings.add(HeuristicMatch(HeuristicMatch.WEB_LINK, 0))
        if (hosts.any { blocklist.hasDomain(it) }) {
            score += thresholds.high
            findings.add(HeuristicMatch(HeuristicMatch.BLOCKLISTED_DOMAIN, thresholds.high))
        }
        val address = sender.address
        if (!address.isNullOrBlank() && blocklist.hasSender(address)) {
            score += thresholds.high
            findings.add(HeuristicMatch(HeuristicMatch.BLOCKLISTED_SENDER, thresholds.high))
        }
        if (findings.drop(before).any { it is HeuristicMatch && it.id in profile.hardSignalHeuristics }) hard = true

        if (!hard) score = minOf(score, profile.softCap)
        return ScoreResult(score, levelFor(score), findings, minOf(score, profile.displayCap), hard)
    }

    /** The IP-address check and the two sender checks, shared by both modes. Returns the points added. */
    private fun senderAndLinkChecks(normalised: String, sender: SenderInfo, findings: MutableList<Finding>): Int {
        var score = 0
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

        return score
    }

    companion object {
        const val MEDIUM_AT = 40
        const val HIGH_AT = 80
        const val IP_ADDRESS_WEIGHT = 30
        const val LINK_DOMAIN_MISMATCH_WEIGHT = 15
        const val DISPLAY_NAME_MISMATCH_WEIGHT = 25

        /** Level for the default thresholds (medium 40, high 80). */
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

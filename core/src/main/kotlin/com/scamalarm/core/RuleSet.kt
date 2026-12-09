package com.scamalarm.core

/** One keyword category. [hardSignal] marks money, code, login or risky-link categories (mobile scoring). */
data class Category(
    val id: String,
    val weight: Int,
    val description: String,
    val keywords: List<String>,
    val hardSignal: Boolean = false,
)

/** Score levels: medium from [medium], high from [high]. */
data class Thresholds(val medium: Int = 40, val high: Int = 80) {
    val isValid: Boolean get() = medium in 1 until high
}

/**
 * Extra rules for the phone (spec, Tech tab, mobile profile):
 * - each extra keyword hit in one category adds [repeatHitFactor] x the weight,
 *   and a category never adds more than [categoryCapFactor] x its weight
 *   (hard-signal categories are exempt: every hit adds the full weight);
 * - with no hard signal the total is capped at [softCap];
 * - the score shown to people is capped at [displayCap];
 * - [demotedPhrases] are chat-noisy keywords: they add their own weight instead of
 *   the category's (0 ignores them), never count as a repeat hit and never as a hard signal;
 * - [hardSignalHeuristics] lists which extra checks count as a hard signal;
 * - [looseMatching]: keywords also match with words in any order, close together, and
 *   simple endings ignored ([LooseMatcher]); such a match adds [looseFactor] of the weight.
 */
data class MobileProfile(
    val repeatHitFactor: Double = 0.5,
    val categoryCapFactor: Double = 2.0,
    val softCap: Int = 70,
    val displayCap: Int = 100,
    val demotedPhrases: Map<String, Int> = emptyMap(),
    val hardSignalHeuristics: Set<String> = DEFAULT_HARD_SIGNAL_HEURISTICS,
    val looseMatching: Boolean = true,
    val looseFactor: Double = 0.75,
    val looseExtraWindow: Int = 3,
) {
    companion object {
        val DEFAULT_HARD_SIGNAL_HEURISTICS: Set<String> = linkedSetOf(
            HeuristicMatch.IP_ADDRESS,
            HeuristicMatch.LINK_DOMAIN_MISMATCH,
            HeuristicMatch.BLOCKLISTED_DOMAIN,
            HeuristicMatch.BLOCKLISTED_SENDER,
            HeuristicMatch.WEB_LINK,
        )
    }
}

/** Web domains and senders known to be used by scammers. Domains match the host or any subdomain of it. */
data class Blocklist(val domains: Set<String> = emptySet(), val senders: Set<String> = emptySet()) {
    fun hasDomain(host: String): Boolean {
        val h = host.lowercase().trimEnd('.')
        return domains.any { d -> h == d || h.endsWith(".$d") }
    }
    fun hasSender(sender: String): Boolean = sender.trim().lowercase() in senders
}

/**
 * The rules the scorer runs on.
 *
 * Two file formats are read:
 * - format 1 (legacy): the exact rules object from the Chrome extension's content.js,
 *   `{ "<id>": { "weight", "description", "keywords": [...] }, ... }`. Bundled as
 *   `scam_rules.json` for the extension parity tests.
 * - format 2: the phone's rules file, published (signed) by the rules backend. See
 *   docs/rules-format-v2.md.
 */
class RuleSet(
    val categories: List<Category>,
    val version: Long = 0,
    val publishedAt: String? = null,
    val thresholds: Thresholds = Thresholds(),
    val mobileProfile: MobileProfile? = null,
    val blocklist: Blocklist = Blocklist(),
) {
    /** Required categories that are not in this rule set (empty when it is complete). */
    fun missingRequiredCategories(): List<String> {
        val present = categories.mapTo(HashSet()) { it.id }
        return REQUIRED_CATEGORIES.filterNot { it in present }
    }

    fun category(id: String): Category? = categories.firstOrNull { it.id == id }

    val keywordCount: Int get() = categories.sumOf { it.keywords.size }

    fun copy(
        categories: List<Category> = this.categories,
        version: Long = this.version,
        publishedAt: String? = this.publishedAt,
        thresholds: Thresholds = this.thresholds,
        mobileProfile: MobileProfile? = this.mobileProfile,
        blocklist: Blocklist = this.blocklist,
    ) = RuleSet(categories, version, publishedAt, thresholds, mobileProfile, blocklist)

    /** Writes this rule set as a format 2 file (pretty-printed, stable order). */
    fun toV2Json(): String {
        val root = LinkedHashMap<String, Any?>()
        root["format"] = 2
        root["version"] = version
        root["published_at"] = publishedAt
        root["thresholds"] = linkedMapOf("medium" to thresholds.medium, "high" to thresholds.high)
        root["categories"] = categories.map { c ->
            linkedMapOf<String, Any?>(
                "id" to c.id,
                "weight" to c.weight,
                "description" to c.description,
                "hard_signal" to c.hardSignal,
                "keywords" to c.keywords,
            )
        }
        mobileProfile?.let { p ->
            root["mobile_profile"] = linkedMapOf<String, Any?>(
                "repeat_hit_factor" to p.repeatHitFactor,
                "category_cap_factor" to p.categoryCapFactor,
                "soft_cap" to p.softCap,
                "display_cap" to p.displayCap,
                "hard_signal_heuristics" to p.hardSignalHeuristics.toList(),
                "demoted_phrases" to LinkedHashMap(p.demotedPhrases),
                "loose_matching" to linkedMapOf<String, Any?>(
                    "enabled" to p.looseMatching,
                    "factor" to p.looseFactor,
                    "extra_window" to p.looseExtraWindow,
                ),
            )
        }
        root["blocklist"] = linkedMapOf(
            "domains" to blocklist.domains.sorted(),
            "senders" to blocklist.senders.sorted(),
        )
        return MiniJson.stringify(root, indent = 2) + "\n"
    }

    companion object {
        const val BUNDLED_RESOURCE = "/scam_rules.json"
        const val BUNDLED_V2_RESOURCE = "/scam_rules_v2.json"
        const val CURRENT_FORMAT = 2

        /** Default weight when a category has none (or 0), as content.js does with `weight||10`. */
        const val DEFAULT_WEIGHT = 10

        /**
         * Categories every rules file must contain: the 16 that the extension's
         * test_content.js checks for (decided by Jon, 9 Dec 2026).
         */
        val REQUIRED_CATEGORIES: List<String> = listOf(
            "financial_high_risk",
            "urgency_tactics",
            "relationship_manipulation",
            "location_red_flags",
            "payment_request_tactics",
            "fake_invoice_scam",
            "account_threat_scam",
            "credential_phishing",
            "gift_card_scam",
            "impersonation_scam",
            "crypto_investment_scam",
            "sextortion_scam",
            "fake_job_scam",
            "gambling_spam",
            "health_scam",
            "fake_software",
        )

        /** Parses either format: a top-level `"format": 2` means format 2, anything else is the legacy format. */
        fun parse(json: String): RuleSet {
            val root = MiniJson.parse(json) as? Map<*, *>
                ?: throw IllegalArgumentException("Rules must be a JSON object")
            return when (val format = root["format"]) {
                null -> parseLegacy(root)
                2L -> parseV2(root)
                else -> throw IllegalArgumentException("Unsupported rules format: $format")
            }
        }

        private fun parseLegacy(root: Map<*, *>): RuleSet {
            val categories = root.map { (key, value) ->
                val id = key as String
                val obj = value as? Map<*, *>
                    ?: throw IllegalArgumentException("Category '$id' must be an object")
                Category(id, weightOf(id, obj["weight"]), obj["description"] as? String ?: "", keywordsOf(id, obj["keywords"]))
            }
            return RuleSet(categories)
        }

        private fun parseV2(root: Map<*, *>): RuleSet {
            val version = root["version"] as? Long
                ?: throw IllegalArgumentException("version must be a whole number")
            val thresholds = (root["thresholds"] as? Map<*, *>)?.let {
                Thresholds(intOf("thresholds.medium", it["medium"]), intOf("thresholds.high", it["high"]))
            } ?: throw IllegalArgumentException("thresholds are missing")
            val categories = (root["categories"] as? List<*>
                ?: throw IllegalArgumentException("categories must be a list")).map { value ->
                val obj = value as? Map<*, *> ?: throw IllegalArgumentException("Each category must be an object")
                val id = obj["id"] as? String ?: throw IllegalArgumentException("Each category needs an id")
                Category(
                    id = id,
                    weight = weightOf(id, obj["weight"]),
                    description = obj["description"] as? String ?: "",
                    keywords = keywordsOf(id, obj["keywords"]),
                    hardSignal = obj["hard_signal"] as? Boolean ?: false,
                )
            }
            val ids = categories.map { it.id }
            ids.groupBy { it }.filter { it.value.size > 1 }.keys.firstOrNull()?.let {
                throw IllegalArgumentException("Category '$it' appears twice")
            }
            val profile = (root["mobile_profile"] as? Map<*, *>)?.let { p ->
                val defaults = MobileProfile()
                MobileProfile(
                    repeatHitFactor = numberOf("repeat_hit_factor", p["repeat_hit_factor"]) ?: defaults.repeatHitFactor,
                    categoryCapFactor = numberOf("category_cap_factor", p["category_cap_factor"]) ?: defaults.categoryCapFactor,
                    softCap = p["soft_cap"]?.let { intOf("soft_cap", it) } ?: defaults.softCap,
                    displayCap = p["display_cap"]?.let { intOf("display_cap", it) } ?: defaults.displayCap,
                    demotedPhrases = (p["demoted_phrases"] as? Map<*, *>)?.entries?.associate { (k, v) ->
                        (k as String) to intOf("demoted_phrases.$k", v)
                    } ?: emptyMap(),
                    hardSignalHeuristics = (p["hard_signal_heuristics"] as? List<*>)?.mapTo(LinkedHashSet()) {
                        it as? String ?: throw IllegalArgumentException("hard_signal_heuristics must be strings")
                    } ?: defaults.hardSignalHeuristics,
                    looseMatching = (p["loose_matching"] as? Map<*, *>)?.get("enabled") as? Boolean ?: defaults.looseMatching,
                    looseFactor = numberOf("loose_matching.factor", (p["loose_matching"] as? Map<*, *>)?.get("factor"))
                        ?: defaults.looseFactor,
                    looseExtraWindow = (p["loose_matching"] as? Map<*, *>)?.get("extra_window")
                        ?.let { intOf("loose_matching.extra_window", it) } ?: defaults.looseExtraWindow,
                )
            }
            val blocklist = (root["blocklist"] as? Map<*, *>)?.let { b ->
                Blocklist(
                    domains = stringsOf("blocklist.domains", b["domains"]).mapTo(LinkedHashSet()) { it.lowercase() },
                    senders = stringsOf("blocklist.senders", b["senders"]).mapTo(LinkedHashSet()) { it.trim().lowercase() },
                )
            } ?: Blocklist()
            return RuleSet(categories, version, root["published_at"] as? String, thresholds, profile, blocklist)
        }

        private fun weightOf(id: String, w: Any?): Int = when (w) {
            null -> DEFAULT_WEIGHT
            is Long -> if (w == 0L) DEFAULT_WEIGHT else w.toInt()
            is Double -> if (w == 0.0) DEFAULT_WEIGHT else
                throw IllegalArgumentException("Category '$id' weight must be a whole number")
            else -> throw IllegalArgumentException("Category '$id' weight must be a number")
        }

        private fun keywordsOf(id: String, value: Any?): List<String> =
            (value as? List<*> ?: emptyList<Any?>()).map {
                it as? String ?: throw IllegalArgumentException("Category '$id' has a keyword that is not a string")
            }

        private fun stringsOf(name: String, value: Any?): List<String> =
            (value as? List<*> ?: emptyList<Any?>()).map {
                it as? String ?: throw IllegalArgumentException("$name must hold strings")
            }

        private fun intOf(name: String, value: Any?): Int =
            (value as? Long)?.toInt() ?: throw IllegalArgumentException("$name must be a whole number")

        private fun numberOf(name: String, value: Any?): Double? = when (value) {
            null -> null
            is Long -> value.toDouble()
            is Double -> value
            else -> throw IllegalArgumentException("$name must be a number")
        }

        private fun loadResource(path: String): RuleSet {
            val stream = RuleSet::class.java.getResourceAsStream(path)
                ?: throw IllegalStateException("Missing bundled rules $path")
            return parse(stream.use { it.readBytes().toString(Charsets.UTF_8) })
        }

        /** The extension's rules, unchanged (format 1). Used for parity with the Chrome extension. */
        fun loadBundled(): RuleSet = loadResource(BUNDLED_RESOURCE)

        /** The phone's starting rules (format 2): the extension's keywords plus the mobile profile. */
        fun loadBundledV2(): RuleSet = loadResource(BUNDLED_V2_RESOURCE)
    }
}

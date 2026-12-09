package com.scamalarm.core

/** One keyword category, as in the extension's rules object. */
data class Category(
    val id: String,
    val weight: Int,
    val description: String,
    val keywords: List<String>,
)

/**
 * The keyword rules the scorer runs on. The bundled file
 * (`core/src/main/resources/scam_rules.json`) is the exact rules object from the
 * Chrome extension's content.js, so category order and keyword lists match it.
 */
class RuleSet(val categories: List<Category>) {

    /** Required categories that are not in this rule set (empty when it is complete). */
    fun missingRequiredCategories(): List<String> {
        val present = categories.mapTo(HashSet()) { it.id }
        return REQUIRED_CATEGORIES.filterNot { it in present }
    }

    fun category(id: String): Category? = categories.firstOrNull { it.id == id }

    companion object {
        const val BUNDLED_RESOURCE = "/scam_rules.json"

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

        /** Parses the extension's rules format: `{ "<id>": { "weight", "description", "keywords": [...] }, ... }`. */
        fun parse(json: String): RuleSet {
            val root = MiniJson.parse(json) as? Map<*, *>
                ?: throw IllegalArgumentException("Rules must be a JSON object of categories")
            val categories = root.map { (key, value) ->
                val id = key as String
                val obj = value as? Map<*, *>
                    ?: throw IllegalArgumentException("Category '$id' must be an object")
                val weight = when (val w = obj["weight"]) {
                    null -> DEFAULT_WEIGHT
                    is Long -> if (w == 0L) DEFAULT_WEIGHT else w.toInt()
                    is Double -> if (w == 0.0) DEFAULT_WEIGHT else
                        throw IllegalArgumentException("Category '$id' weight must be a whole number")
                    else -> throw IllegalArgumentException("Category '$id' weight must be a number")
                }
                val keywords = (obj["keywords"] as? List<*> ?: emptyList<Any?>()).map {
                    it as? String ?: throw IllegalArgumentException("Category '$id' has a keyword that is not a string")
                }
                Category(id, weight, obj["description"] as? String ?: "", keywords)
            }
            return RuleSet(categories)
        }

        /** Loads the rules bundled with the core module. */
        fun loadBundled(): RuleSet {
            val stream = RuleSet::class.java.getResourceAsStream(BUNDLED_RESOURCE)
                ?: throw IllegalStateException("Missing bundled rules $BUNDLED_RESOURCE")
            return parse(stream.use { it.readBytes().toString(Charsets.UTF_8) })
        }
    }
}

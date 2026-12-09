package com.scamalarm.core

import java.util.Locale

/**
 * A suggested change to the rules, drafted by Jon or the AI agent, applied only after
 * Jon approves it (blocklist entries confirmed by trusted feeds or 3+ households are
 * the exception and go live on their own). See docs/rules-format-v2.md.
 */
data class Proposal(
    val id: String,
    val summary: String,
    val source: String,
    val changes: List<Change>,
) {
    sealed interface Change {
        data class AddKeywords(val category: String, val keywords: List<String>) : Change
        data class RemoveKeywords(val category: String, val keywords: List<String>) : Change
        data class SetWeight(val category: String, val weight: Int) : Change
        data class AddCategory(val category: Category) : Change
        data class Demote(val phrase: String, val weight: Int) : Change
        data class BlocklistAdd(val domains: List<String>, val senders: List<String>) : Change
        data class BlocklistRemove(val domains: List<String>, val senders: List<String>) : Change
    }

    /**
     * Applies every change to [rules] and returns the new rules (same version number:
     * the publisher sets the next one). Throws IllegalArgumentException on a change
     * that does not fit, such as a missing category.
     */
    fun applyTo(rules: RuleSet): RuleSet {
        val cats = rules.categories.toMutableList()
        var profile = rules.mobileProfile ?: MobileProfile()
        var blocklist = rules.blocklist
        fun index(id: String): Int = cats.indexOfFirst { it.id == id }
            .also { require(it >= 0) { "No category '$id'" } }
        for (change in changes) when (change) {
            is Change.AddKeywords -> {
                val i = index(change.category)
                val have = cats[i].keywords.toMutableList()
                for (k in change.keywords.map(::clean)) if (k !in have) have += k
                cats[i] = cats[i].copy(keywords = have)
            }
            is Change.RemoveKeywords -> {
                val i = index(change.category)
                val gone = change.keywords.map(::clean).toSet()
                cats[i] = cats[i].copy(keywords = cats[i].keywords.filterNot { it in gone })
            }
            is Change.SetWeight -> {
                val i = index(change.category)
                cats[i] = cats[i].copy(weight = change.weight)
            }
            is Change.AddCategory -> {
                require(cats.none { it.id == change.category.id }) { "Category '${change.category.id}' already exists" }
                cats += change.category.copy(keywords = change.category.keywords.map(::clean).distinct())
            }
            is Change.Demote ->
                profile = profile.copy(demotedPhrases = profile.demotedPhrases + (clean(change.phrase) to change.weight))
            is Change.BlocklistAdd -> blocklist = Blocklist(
                blocklist.domains + change.domains.map { it.trim().lowercase() },
                blocklist.senders + change.senders.map { it.trim().lowercase() },
            )
            is Change.BlocklistRemove -> blocklist = Blocklist(
                blocklist.domains - change.domains.map { it.trim().lowercase() }.toSet(),
                blocklist.senders - change.senders.map { it.trim().lowercase() }.toSet(),
            )
        }
        return rules.copy(categories = cats, mobileProfile = profile, blocklist = blocklist)
    }

    /** True when every change is a blocklist change, which can go live without Jon (if confirmed). */
    val isBlocklistOnly: Boolean get() = changes.all { it is Change.BlocklistAdd || it is Change.BlocklistRemove }

    companion object {
        private fun clean(k: String) = k.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

        fun parse(json: String): Proposal {
            val root = MiniJson.parse(json) as? Map<*, *> ?: throw IllegalArgumentException("A proposal is a JSON object")
            fun str(m: Map<*, *>, k: String) = m[k] as? String ?: throw IllegalArgumentException("'$k' is missing")
            fun strs(m: Map<*, *>, k: String) = (m[k] as? List<*> ?: emptyList<Any?>()).map {
                it as? String ?: throw IllegalArgumentException("'$k' must hold strings")
            }
            fun int(m: Map<*, *>, k: String) = (m[k] as? Long)?.toInt() ?: throw IllegalArgumentException("'$k' must be a whole number")
            val changes = (root["changes"] as? List<*> ?: throw IllegalArgumentException("'changes' must be a list")).map {
                val c = it as? Map<*, *> ?: throw IllegalArgumentException("Each change is an object")
                when (val op = str(c, "op")) {
                    "add_keywords" -> Change.AddKeywords(str(c, "category"), strs(c, "keywords"))
                    "remove_keywords" -> Change.RemoveKeywords(str(c, "category"), strs(c, "keywords"))
                    "set_weight" -> Change.SetWeight(str(c, "category"), int(c, "weight"))
                    "add_category" -> Change.AddCategory(
                        Category(str(c, "category"), int(c, "weight"), c["description"] as? String ?: "",
                            strs(c, "keywords"), c["hard_signal"] as? Boolean ?: false)
                    )
                    "demote" -> Change.Demote(str(c, "phrase"), int(c, "weight"))
                    "blocklist_add" -> Change.BlocklistAdd(strs(c, "domains"), strs(c, "senders"))
                    "blocklist_remove" -> Change.BlocklistRemove(strs(c, "domains"), strs(c, "senders"))
                    else -> throw IllegalArgumentException("Unknown change '$op'")
                }
            }
            return Proposal(str(root, "id"), root["summary"] as? String ?: "", root["source"] as? String ?: "", changes)
        }
    }
}

package com.scamalarm.app.rules

import android.content.Context
import com.scamalarm.core.FileRulesStorage
import com.scamalarm.core.RuleSet
import com.scamalarm.core.RuleUpdater
import com.scamalarm.core.ScamScorer
import com.scamalarm.core.ScoringMode
import com.scamalarm.core.RulesPublicKey
import com.scamalarm.core.RulesSource
import java.io.File
import java.io.IOException

/** Where the publisher's bucket lives. Null until Jon's Supabase project exists. */
object RulesConfig {
    /** e.g. "https://<project-ref>.supabase.co/storage/v1/object/public/rules/" */
    val BASE_URL: String? = null
}

/**
 * The rules the scorer uses right now. Starts from the saved download (if it still checks out)
 * or the built-in rules, and switches when a background check gets a newer version.
 */
object Rules {
    @Volatile private var rules: RuleSet? = null
    @Volatile private var scorerFor: Pair<RuleSet, ScamScorer>? = null
    private var updater: RuleUpdater? = null

    val current: RuleSet get() = rules ?: error("Rules.init not called")

    /** The phone's scorer for [current], rebuilt only when the rules change. */
    val scorer: ScamScorer get() {
        val r = current
        scorerFor?.let { (forRules, s) -> if (forRules === r) return s }
        return ScamScorer(r, ScoringMode.MOBILE).also { scorerFor = r to it }
    }

    fun init(context: Context) = synchronized(this) {
        if (updater != null) return
        val u = buildUpdater(File(context.filesDir, "rules"), RulesConfig.BASE_URL)
        updater = u
        rules = u.loadCurrent()
    }

    /** One check, run by [RulesCheckWorker]. */
    fun check(): RuleUpdater.Outcome {
        val u = updater ?: error("Rules.init not called")
        val outcome = u.checkNow(current)
        if (outcome is RuleUpdater.Outcome.Updated) rules = outcome.rules
        return outcome
    }

    /** With no web address or no public key, the updater never downloads (UpdatesOff). */
    internal fun buildUpdater(dir: File, baseUrl: String?): RuleUpdater {
        val source: RulesSource = baseUrl?.let(::HttpsRulesSource)
            ?: RulesSource { _, _ -> throw IOException("No rules address set") }
        return RuleUpdater(source, FileRulesStorage(dir), if (baseUrl != null) RulesPublicKey.load() else null)
    }
}

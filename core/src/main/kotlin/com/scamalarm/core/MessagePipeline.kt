package com.scamalarm.core

/** A found scam to keep on the phone (History). Never leaves the phone. */
data class FoundScam(
    val createdAt: Long,
    val packageName: String,
    val sender: String,
    /** The start of the message, for History. */
    val preview: String,
    val score: Int,
    val level: RiskLevel,
    /** Category ids and check ids that matched, most important first. */
    val reasons: List<String>,
    val linkDomains: List<String>,
    val rulesVersion: Long,
    val fingerprint: String,
    val maybeCutOff: Boolean,
)

/** Storage the pipeline needs. The app implements it with Room. */
interface PipelineStore {
    /** Records the fingerprint. False if it was already seen (then the message is skipped). */
    fun markSeen(fingerprint: String, at: Long): Boolean
    fun isTrustedSender(packageName: String, sender: String): Boolean
    fun countChecked(weekStart: Long, packageName: String)
    fun countHidden(weekStart: Long, packageName: String)
    fun saveFound(scam: FoundScam)
}

/** What happened to one message. */
sealed interface MessageOutcome {
    data object Repeat : MessageOutcome
    data object Hidden : MessageOutcome
    data object TrustedSender : MessageOutcome
    data class Checked(val result: ScoreResult) : MessageOutcome
    /**
     * [text] is the whole message as the notification showed it, for the warning panel only.
     * It is never stored or sent: [FoundScam.preview] is what the phone keeps.
     */
    data class Found(val scam: FoundScam, val result: ScoreResult, val text: String) : MessageOutcome
}

/**
 * Spec, Tech tab, detection pipeline: parse, skip repeats, count, skip trusted senders,
 * score, keep medium and high finds. Warnings (step 6) and guardian alerts (step 7) act on
 * [MessageOutcome.Found].
 */
class MessagePipeline(
    private val scorer: () -> ScamScorer,
    private val rulesVersion: () -> Long,
    private val store: PipelineStore,
    private val weekStart: (now: Long) -> Long,
) {
    fun handle(raw: RawNotification, now: Long): List<MessageOutcome> {
        val parsed = when (val r = NotificationParser.parse(raw)) {
            is ParseResult.Skip -> return emptyList()
            is ParseResult.Messages -> r.messages
        }
        val week = weekStart(now)
        return parsed.map { handleOne(raw.packageName, it, now, week) }
    }

    private fun handleOne(pkg: String, m: ParsedMessage, now: Long, week: Long): MessageOutcome {
        val fingerprint = MessageFingerprint.of(pkg, m.sender, m.text)
        if (!store.markSeen(fingerprint, now)) return MessageOutcome.Repeat
        if (m.hidden) {
            store.countHidden(week, pkg)
            return MessageOutcome.Hidden
        }
        store.countChecked(week, pkg)
        if (store.isTrustedSender(pkg, m.sender)) return MessageOutcome.TrustedSender

        val result = scorer().score(m.text, SenderInfo(address = m.sender.takeIf { it.isNotBlank() }))
        if (result.level == RiskLevel.LOW) return MessageOutcome.Checked(result)

        val scam = FoundScam(
            createdAt = now,
            packageName = pkg,
            sender = m.sender,
            preview = preview(m.text),
            score = result.displayScore,
            level = result.level,
            reasons = reasons(result),
            linkDomains = LinkAnalyser.hostNames(TextNormaliser.mobile(m.text)).distinct(),
            rulesVersion = rulesVersion(),
            fingerprint = fingerprint,
            maybeCutOff = m.maybeCutOff,
        )
        store.saveFound(scam)
        return MessageOutcome.Found(scam, result, m.text)
    }

    companion object {
        /** History shows the start of the message; this much is kept (Jon, 10 Dec 2026). */
        const val PREVIEW_CHARS = 80

        fun preview(text: String): String {
            val oneLine = text.replace(Regex("""\s+"""), " ").trim()
            return if (oneLine.length <= PREVIEW_CHARS) oneLine else oneLine.take(PREVIEW_CHARS - 1).trimEnd() + "…"
        }

        /** Heaviest first, each category or check once. */
        fun reasons(result: ScoreResult): List<String> =
            result.findings.filter { it.weight > 0 || it is HeuristicMatch }
                .groupBy { if (it is KeywordMatch) it.category else (it as HeuristicMatch).id }
                .mapValues { (_, fs) -> fs.sumOf { it.weight } }
                .entries.sortedByDescending { it.value }.map { it.key }
    }
}

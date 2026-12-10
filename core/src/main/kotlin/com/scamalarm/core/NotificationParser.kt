package com.scamalarm.core

/**
 * What the Android listener read from one notification. Plain data, so the parsing rules
 * are tested on the JVM; the app fills it from StatusBarNotification extras.
 */
data class RawNotification(
    val packageName: String,
    val ownPackage: String,
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    /** EXTRA_TITLE: usually the sender or chat name. */
    val title: String? = null,
    /** EXTRA_TEXT. */
    val text: String? = null,
    /** EXTRA_BIG_TEXT: the full text when the app gives it. */
    val bigText: String? = null,
    /** EXTRA_TEXT_LINES (inbox style). */
    val textLines: List<String> = emptyList(),
    /** EXTRA_CONVERSATION_TITLE (group chats). */
    val conversationTitle: String? = null,
    /** MessagingStyle messages, oldest first. */
    val messages: List<RawMessage> = emptyList(),
)

data class RawMessage(val sender: String?, val text: String?, val fromSelf: Boolean = false)

/** One message to check. [hidden]: the app hid the content, so it is counted, never scored. */
data class ParsedMessage(
    val sender: String,
    val text: String,
    val hidden: Boolean = false,
    /** The text looks cut off ("…"), so the scam wording may be missing. */
    val maybeCutOff: Boolean = false,
)

sealed interface ParseResult {
    data class Skip(val reason: String) : ParseResult
    data class Messages(val messages: List<ParsedMessage>) : ParseResult
}

/** Spec, Tech tab, detection pipeline: what counts as a message in a notification. */
object NotificationParser {
    const val SKIP_OWN = "own app"
    const val SKIP_ONGOING = "ongoing"
    const val SKIP_SUMMARY = "group summary"
    const val SKIP_EMPTY = "no title or text"
    const val SKIP_OWN_REPLY = "only the person's own replies"

    /** What apps show instead of the message when previews are off. Whole text, any case. */
    private val HIDDEN = listOf(
        Regex("""\d+\s+new\s+messages?"""),
        Regex("""new\s+messages?"""),
        Regex("""\d+\s+messages?\s+from\s+\d+\s+(chats?|conversations?)"""),
        Regex("""(you\s+have\s+)?(a\s+)?new\s+(message|notification)s?"""),
        Regex("""(sensitive\s+)?(notification\s+)?contents?\s+hidden"""),
        Regex("""message\s+hidden"""),
        Regex("""tap\s+to\s+(view|see)(\s+(the\s+)?message)?"""),
    )

    fun parse(n: RawNotification): ParseResult {
        if (n.packageName == n.ownPackage) return ParseResult.Skip(SKIP_OWN)
        if (n.ongoing) return ParseResult.Skip(SKIP_ONGOING)
        if (n.groupSummary) return ParseResult.Skip(SKIP_SUMMARY)

        val fallbackSender = clean(n.conversationTitle) ?: clean(n.title) ?: ""

        if (n.messages.isNotEmpty()) {
            val theirs = n.messages.filter { !it.fromSelf }
            if (theirs.isEmpty()) return ParseResult.Skip(SKIP_OWN_REPLY)
            return ParseResult.Messages(theirs.map { message(clean(it.sender) ?: fallbackSender, it.text) })
        }

        val lines = n.textLines.mapNotNull { clean(it) }
        if (lines.isNotEmpty()) return ParseResult.Messages(lines.map { message(fallbackSender, it) })

        val body = clean(n.bigText) ?: clean(n.text)
        if (body == null && clean(n.title) == null) return ParseResult.Skip(SKIP_EMPTY)
        return ParseResult.Messages(listOf(message(fallbackSender, body)))
    }

    fun isHiddenText(text: String): Boolean {
        val t = text.trim().trimEnd('.', '!', '…').lowercase()
        return t.isEmpty() || HIDDEN.any { it.matches(t) }
    }

    private fun message(sender: String, text: String?): ParsedMessage {
        val body = clean(text) ?: ""
        return ParsedMessage(
            sender = sender,
            text = body,
            hidden = isHiddenText(body),
            maybeCutOff = body.endsWith("…") || body.endsWith("..."),
        )
    }

    private fun clean(s: String?): String? = s?.trim()?.takeIf { it.isNotEmpty() }
}

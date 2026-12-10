package com.scamalarm.app.warn

import com.scamalarm.core.ReasonText
import com.scamalarm.core.RiskLevel

/**
 * The words on Scam Alarm's own warning notification (spec, Design tab: content and copy).
 * Never the message itself: the app, the sender and the reasons only.
 */
data class WarningText(val title: String, val text: String, val reasons: List<String>) {
    companion object {
        /** All the lock screen shows (spec, acceptance criteria). */
        const val LOCK_SCREEN = "Possible scam message"

        fun of(level: RiskLevel, appLabel: String, sender: String, reasonIds: List<String>): WarningText {
            val reasons = ReasonText.list(reasonIds).map { it.text }
            val title = if (level == RiskLevel.HIGH) "Looks like a scam in $appLabel" else "Possible scam in $appLabel"
            val from = sender.trim().ifBlank { null }?.let { "From $it." }
            val top = reasons.firstOrNull()?.let { "$it." }
            return WarningText(title, listOfNotNull(from, top).joinToString(" ").ifBlank { "Tap Why? to see what we spotted." }, reasons)
        }
    }
}

package com.scamalarm.app.listener

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.scamalarm.core.RawMessage
import com.scamalarm.core.RawNotification

/** Reads the parts of a notification the core parser needs. Nothing else is read or kept. */
object NotificationReader {
    fun read(sbn: StatusBarNotification, ownPackage: String): RawNotification = read(sbn.packageName, sbn.notification, ownPackage)

    fun read(packageName: String, n: Notification, ownPackage: String): RawNotification {
        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val messages = style?.messages.orEmpty().map { m ->
            // In MessagingStyle a message with no person is the phone owner's own reply.
            val person = m.person
            val fromSelf = person == null || (style!!.user.key != null && person.key == style.user.key) ||
                (person.name != null && person.name == style!!.user.name && person.key == null && style.user.key == null)
            RawMessage(person?.name?.toString(), m.text?.toString(), fromSelf)
        }
        return RawNotification(
            packageName = packageName,
            ownPackage = ownPackage,
            ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
            textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty(),
            conversationTitle = style?.conversationTitle?.toString()
                ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString(),
            messages = messages,
        )
    }
}

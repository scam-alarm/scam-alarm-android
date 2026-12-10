package com.scamalarm.app.listener

import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import com.scamalarm.core.NotificationParser
import com.scamalarm.core.ParseResult
import com.scamalarm.core.RawMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Real Android notifications, as apps build them, read into what the core parser needs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NotificationReaderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private fun builder() = NotificationCompat.Builder(context, "test").setSmallIcon(android.R.drawable.ic_dialog_info)
    private fun read(n: Notification, pkg: String = "com.whatsapp") = NotificationReader.read(pkg, n, "com.scamalarm.app")

    @Test fun big_text_sms() {
        val n = builder().setContentTitle("+44 7700 900123").setContentText("Royal Mail: your parcel…")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Royal Mail: your parcel is on hold, pay £1.99")).build()
        val raw = read(n, "com.google.android.apps.messaging")
        assertEquals("+44 7700 900123", raw.title)
        assertEquals("Royal Mail: your parcel is on hold, pay £1.99", raw.bigText)
        val m = (NotificationParser.parse(raw) as ParseResult.Messages).messages.single()
        assertEquals("Royal Mail: your parcel is on hold, pay £1.99", m.text)
    }

    @Test fun messaging_style_marks_own_replies() {
        val me = Person.Builder().setName("Me").setKey("me").build()
        val stranger = Person.Builder().setName("+44 7700 900456").setKey("s1").build()
        val style = NotificationCompat.MessagingStyle(me)
            .addMessage("Hi Mum this is my new number", 1L, stranger)
            .addMessage("Who is this?", 2L, me)
            .addMessage("Your son, my phone broke. Can you pay a bill for me?", 3L, stranger)
        val raw = read(builder().setStyle(style).build())
        assertEquals(
            listOf(
                RawMessage("+44 7700 900456", "Hi Mum this is my new number", false),
                RawMessage("Me", "Who is this?", true),
                RawMessage("+44 7700 900456", "Your son, my phone broke. Can you pay a bill for me?", false),
            ),
            raw.messages,
        )
    }

    @Test fun group_chat_title() {
        val me = Person.Builder().setName("Me").build()
        val style = NotificationCompat.MessagingStyle(me).setConversationTitle("Family").setGroupConversation(true)
            .addMessage("Dinner at 6?", 1L, Person.Builder().setName("Dad").build())
        val raw = read(builder().setStyle(style).build())
        assertEquals("Family", raw.conversationTitle)
        assertEquals("Dad", raw.messages.single().sender)
    }

    @Test fun inbox_lines() {
        val n = builder().setContentTitle("2 new emails")
            .setStyle(NotificationCompat.InboxStyle().addLine("HMRC  You are owed a refund").addLine("Netflix  Payment failed")).build()
        assertEquals(listOf("HMRC  You are owed a refund", "Netflix  Payment failed"), read(n, "com.google.android.gm").textLines)
    }

    @Test fun ongoing_and_group_summary_flags() {
        assertTrue(read(builder().setContentTitle("Music").setOngoing(true).build()).ongoing)
        assertTrue(read(builder().setContentTitle("3 chats").setGroup("g").setGroupSummary(true).build()).groupSummary)
    }
}

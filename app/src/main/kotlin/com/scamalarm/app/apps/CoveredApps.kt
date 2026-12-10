package com.scamalarm.app.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import com.scamalarm.app.AppGraph
import java.util.concurrent.TimeUnit

/** One row on Covered apps. [lastSeenAt] is null when the app hasn't shown a message yet. */
data class CoveredApp(val packageName: String, val label: String, val lastSeenAt: Long?, val quiet: Boolean)

/**
 * Covered apps (spec, Design tab): every app's notifications are checked, so this only shows the
 * main messaging and email apps found on the phone, plus any other app that has shown a message.
 * Android doesn't let us read another app's notification settings, so "Notifications off?" is
 * based on silence: nothing for about 2 weeks.
 */
object CoveredApps {
    val QUIET_AFTER_MS: Long = TimeUnit.DAYS.toMillis(14)

    /** Messaging and email apps listed when installed (spec: Gmail, Outlook, Yahoo, AOL, Samsung Email by default). */
    val KNOWN = listOf(
        "com.whatsapp", "com.whatsapp.w4b",
        "com.google.android.apps.messaging", "com.samsung.android.messaging",
        "com.google.android.gm", "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail",
        "com.aol.mobile.aolapp", "com.samsung.android.email.provider",
        "com.facebook.orca", "org.telegram.messenger", "org.thoughtcrime.securesms",
        "com.viber.voip", "com.instagram.android", "com.snapchat.android",
    )

    /**
     * Rows: known apps that are installed, the default SMS app, and other apps once they have
     * shown a message. Most recently seen first, as on the canvas.
     */
    fun build(installed: Map<String, String>, seen: Map<String, Long>, defaultSms: String?, now: Long): List<CoveredApp> {
        val packages = (KNOWN + listOfNotNull(defaultSms) + seen.keys).distinct().filter { it in installed }
        return packages.map { pkg ->
            val last = seen[pkg]
            CoveredApp(pkg, installed.getValue(pkg), last, quiet = last != null && now - last >= QUIET_AFTER_MS)
        }.sortedWith(compareByDescending<CoveredApp> { it.lastSeenAt ?: Long.MIN_VALUE }.thenBy { it.label.lowercase() })
    }

    /** "Today", "Yesterday", "3 days ago". Calendar days are close enough here. */
    fun lastSeenText(lastSeenAt: Long?, now: Long): String {
        if (lastSeenAt == null) return "No messages yet"
        val days = TimeUnit.MILLISECONDS.toDays(now - lastSeenAt)
        return when {
            days <= 0 -> "Today"
            days == 1L -> "Yesterday"
            else -> "$days days ago"
        }
    }

    fun quietDays(app: CoveredApp, now: Long): Long = TimeUnit.MILLISECONDS.toDays(now - (app.lastSeenAt ?: now))

    /** The labels of the candidate apps that are installed. */
    fun installed(context: Context, extra: Collection<String>): Map<String, String> {
        val pm = context.packageManager
        return (KNOWN + extra + listOfNotNull(defaultSms(context))).distinct().mapNotNull { pkg ->
            try {
                pm.getApplicationInfo(pkg, 0)
                pkg to AppGraph.appLabel(pm, pkg)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }.toMap()
    }

    fun defaultSms(context: Context): String? = runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()

    /** That app's own notification settings ("Check"). */
    fun openSettings(context: Context, packageName: String) {
        val intents = listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")),
        )
        for (i in intents) if (runCatching { context.startActivity(i) }.isSuccess) return
    }
}

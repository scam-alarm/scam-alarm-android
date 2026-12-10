package com.scamalarm.app.warn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.scamalarm.app.MainActivity
import com.scamalarm.app.R
import com.scamalarm.core.FoundScam
import com.scamalarm.core.RiskLevel

/** One find, ready to warn about. [text] is the whole message, in memory only. */
data class Warning(
    val alertId: Long,
    val scam: FoundScam,
    val appLabel: String,
    val text: String,
)

/**
 * Warns the person (handoff step 6): medium risk gets a heads-up notification; high risk gets
 * the red panel over other apps, or a heads-up notification if "Display over other apps" is off
 * (handoff, risks). Nothing leaves the phone here.
 */
object Warner {
    const val CHANNEL = "warnings"
    const val ACTION_OK = "com.scamalarm.app.WARNING_OK"
    const val EXTRA_NOTIFICATION_ID = "notificationId"

    private val main = Handler(Looper.getMainLooper())

    /** How a warning was shown, for tests and logs. */
    enum class Shown { HeadsUp, Panel }

    fun warn(context: Context, w: Warning): Shown {
        val app = context.applicationContext
        return if (w.scam.level == RiskLevel.HIGH && Settings.canDrawOverlays(app)) {
            main.post { WarningOverlay.show(app, w) }
            Shown.Panel
        } else {
            headsUp(app, w)
            Shown.HeadsUp
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Scam warnings", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Shows when a message looks like a scam."
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            },
        )
    }

    fun notificationId(w: Warning): Int = (w.alertId.takeIf { it > 0 } ?: w.scam.fingerprint.hashCode().toLong()).toInt()

    /** Opens the Why screen for this find. */
    fun whyIntent(context: Context, alertId: Long): Intent =
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ALERT_ID, alertId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    fun headsUp(context: Context, w: Warning) {
        ensureChannel(context)
        val words = WarningText.of(w.scam.level, w.appLabel, w.scam.sender, w.scam.reasons)
        val id = notificationId(w)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val why = PendingIntent.getActivity(context, id, whyIntent(context, w.alertId), flags)
        val ok = PendingIntent.getBroadcast(
            context, id,
            Intent(context, WarningActionReceiver::class.java).setAction(ACTION_OK).putExtra(EXTRA_NOTIFICATION_ID, id),
            flags,
        )
        // The lock screen shows only "Possible scam message" (spec).
        val public = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_warning)
            .setContentTitle(WarningText.LOCK_SCREEN)
            .build()
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_warning)
            .setColor(if (w.scam.level == RiskLevel.HIGH) 0xFFB42318.toInt() else 0xFFB54708.toInt())
            .setContentTitle(words.title)
            .setContentText(words.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(words.text, "", *words.reasons.map { "• $it" }.toTypedArray()).joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setContentIntent(why)
            .addAction(0, "Why?", why)
            .addAction(0, "OK", ok)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (e: SecurityException) {
            // Notifications were turned off: Home shows "Warnings are off" (step 6).
        }
    }
}

/** "OK" on the warning notification: closes it. */
class WarningActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Warner.ACTION_OK) return
        NotificationManagerCompat.from(context).cancel(intent.getIntExtra(Warner.EXTRA_NOTIFICATION_ID, 0))
    }
}

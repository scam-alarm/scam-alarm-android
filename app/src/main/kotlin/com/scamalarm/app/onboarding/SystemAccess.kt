package com.scamalarm.app.onboarding

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.scamalarm.app.listener.ScamListenerService

/** The three things onboarding step 3 turns on, plus the web link checker (step 4). */
data class AccessState(
    val notificationAccess: Boolean,
    val appNotifications: Boolean,
    val overlay: Boolean,
) {
    val allOn: Boolean get() = notificationAccess && appNotifications && overlay
}

/** Reads and opens Android's own settings. Android asks the person; the app can't switch these on itself. */
object SystemAccess {
    fun read(context: Context) = AccessState(
        notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
        appNotifications = NotificationManagerCompat.from(context).areNotificationsEnabled(),
        overlay = Settings.canDrawOverlays(context),
    )

    /** Android 13+: apps installed outside Google Play can find the notification access switch greyed out. */
    val mayNeedRestrictedSettings: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Opens Scam Alarm's own notification access page (Android 11+), or the list of apps before that. */
    fun openNotificationAccess(context: Context) {
        val component = ComponentName(context, ScamListenerService::class.java).flattenToString()
        val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
        } else null
        start(context, detail, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** Scam Alarm's notification settings, for when the person has turned app notifications off. */
    fun openAppNotifications(context: Context) {
        start(
            context,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            appInfo(context),
        )
    }

    fun openOverlay(context: Context) {
        start(context, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri(context)), appInfo(context))
    }

    /** App info, where ⋮ › Allow restricted settings lives. */
    fun openAppInfo(context: Context) = start(context, appInfo(context), null)

    // ---- web link checker ----------------------------------------------------------------

    /** True when Scam Alarm opens web links (Android's default browser). */
    fun isLinkChecker(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roles = context.getSystemService(RoleManager::class.java)
            if (roles != null && roles.isRoleAvailable(RoleManager.ROLE_BROWSER)) return roles.isRoleHeld(RoleManager.ROLE_BROWSER)
        }
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == context.packageName
    }

    /**
     * Android's own "Set as default" prompt (Android 10+). Start it for a result; null on older
     * phones, which use [openDefaultApps] instead.
     */
    fun linkCheckerRequest(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val roles = context.getSystemService(RoleManager::class.java) ?: return null
        if (!roles.isRoleAvailable(RoleManager.ROLE_BROWSER)) return null
        return roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
    }

    fun openDefaultApps(context: Context) = start(context, Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS), Intent(Settings.ACTION_SETTINGS))

    private fun packageUri(context: Context) = Uri.parse("package:${context.packageName}")

    private fun appInfo(context: Context) = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

    private fun start(context: Context, first: Intent?, fallback: Intent?) {
        for (intent in listOfNotNull(first, fallback)) {
            try {
                context.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // Some phone makers leave out a settings page: try the next one.
            }
        }
    }
}

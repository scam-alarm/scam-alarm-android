package com.scamalarm.app.links

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/** A web browser on the phone that safe web links can open in. */
data class Browser(val packageName: String, val label: String)

/** Finds the phone's other browsers. Scam Alarm itself is never one of them, so a web link can't loop back. */
object Browsers {
    const val CHROME = "com.android.chrome"

    fun installed(context: Context): List<Browser> {
        val pm = context.packageManager
        val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        return pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
            .filter { it != context.packageName }
            .distinct()
            .map { Browser(it, labelOf(pm, it)) }
            .sortedBy { it.label.lowercase() }
    }

    /** The saved choice if it is still installed, else Chrome, else the first browser found. */
    fun choose(saved: String?, installed: List<Browser>): Browser? =
        installed.firstOrNull { it.packageName == saved }
            ?: installed.firstOrNull { it.packageName == CHROME }
            ?: installed.firstOrNull()

    private fun labelOf(pm: PackageManager, pkg: String): String = try {
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }
}

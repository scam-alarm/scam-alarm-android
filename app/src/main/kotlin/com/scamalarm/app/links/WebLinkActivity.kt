package com.scamalarm.app.links

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.scamalarm.app.AppGraph

/**
 * Receives web links when Scam Alarm is the web link checker (onboarding step 4).
 *
 * Until web link checking is built (handoff step 10) every web link goes straight on to the
 * browser chosen in "Open safe web links in", unchanged. Nothing is checked or kept yet.
 */
class WebLinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.data
        if (uri != null && (uri.scheme == "http" || uri.scheme == "https")) openInBrowser(uri)
        finish()
    }

    private fun openInBrowser(uri: android.net.Uri) {
        val saved = AppGraph.from(this).settings.now().safeLinkBrowser
        val browser = Browsers.choose(saved, Browsers.installed(this))
        if (browser == null) {
            Toast.makeText(this, "No web browser found on this phone.", Toast.LENGTH_LONG).show()
            return
        }
        val open = Intent(Intent.ACTION_VIEW, uri)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(browser.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(open)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Couldn't open ${browser.label}.", Toast.LENGTH_LONG).show()
        }
    }
}

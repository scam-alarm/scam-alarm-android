package com.scamalarm.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.scamalarm.app.ui.shell.AppShell

class MainActivity : ComponentActivity() {
    /** A find to open on the Why screen, from a warning's Why? button. */
    private val openAlert = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) take(intent)
        setContent { AppShell(openAlert.value, onAlertOpened = { openAlert.value = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        val id = intent?.getLongExtra(EXTRA_ALERT_ID, 0L) ?: 0L
        if (id > 0) openAlert.value = id
    }

    companion object {
        const val EXTRA_ALERT_ID = "alertId"
    }
}

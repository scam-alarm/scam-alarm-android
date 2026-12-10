package com.scamalarm.app.listener

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.scamalarm.app.AppGraph
import com.scamalarm.app.warn.Warner
import com.scamalarm.app.warn.Warning
import com.scamalarm.core.MessageOutcome
import com.scamalarm.core.RiskLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** Whether Android has connected the listener. Home shows protection on or off from this (step 6). */
object ListenerStatus {
    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected
    internal fun set(value: Boolean) { _connected.value = value }
}

/**
 * Reads every app's notifications (spec, Tech tab). Each one is checked on a single
 * background thread, on the phone, then warned about (step 6). Guardian alerts come in step 7.
 */
class ScamListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        ListenerStatus.set(true)
    }

    override fun onListenerDisconnected() {
        ListenerStatus.set(false)
        // Phone makers sometimes unbind the listener to save battery: ask Android to bind it again.
        requestRebind(ComponentName(this, ScamListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val raw = NotificationReader.read(sbn, packageName)
        val key = sbn.key
        worker.execute {
            val graph = AppGraph.from(applicationContext)
            // A teen's phone is checked only after the teen agrees (onboarding 1b).
            if (!graph.settings.now().protectionAllowed) return@execute
            for (outcome in graph.pipeline.handle(raw, System.currentTimeMillis())) {
                if (outcome !is MessageOutcome.Found) continue
                val scam = outcome.scam
                // High risk: hide the original so it can't be tapped later (spec, acting on a warning).
                if (scam.level == RiskLevel.HIGH) runCatching { cancelNotification(key) }
                Warner.warn(
                    applicationContext,
                    Warning(
                        alertId = graph.store.alertId(scam.fingerprint) ?: 0L,
                        scam = scam,
                        appLabel = AppGraph.appLabel(packageManager, scam.packageName),
                        text = outcome.text,
                    ),
                )
            }
        }
    }

    companion object {
        /** One thread, so messages are checked in the order they arrive. */
        private val worker = Executors.newSingleThreadExecutor { Thread(it, "scam-check").apply { isDaemon = true } }
    }
}

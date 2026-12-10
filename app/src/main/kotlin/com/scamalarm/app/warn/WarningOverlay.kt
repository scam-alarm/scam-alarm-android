package com.scamalarm.app.warn

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.components.WarningPanel
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The high-risk warning: the red panel over the bottom of the screen, on top of whatever app is
 * open ("Display over other apps"). The screen behind is dimmed and can't be tapped until OK, so
 * the scam can't be tapped by mistake. Back works as OK. Main thread only.
 */
object WarningOverlay {
    private var showing: View? = null

    fun show(context: Context, w: Warning) {
        hide(context)
        val wm = context.getSystemService(WindowManager::class.java)
        val owner = OverlayOwner()
        val compose = ComposeView(context).apply {
            setContent {
                ScamAlarmTheme {
                    val app = SourceApp.of(w.scam.packageName)
                    WarningPanel(
                        time = SimpleDateFormat("HH:mm", Locale.UK).format(Date(w.scam.createdAt)),
                        app = app,
                        sender = w.scam.sender,
                        preview = w.text,
                        onOk = { hide(context) },
                        onWhy = {
                            hide(context)
                            context.startActivity(Warner.whyIntent(context, w.alertId))
                        },
                        label = if (app == SourceApp.Other) w.appLabel.uppercase() else app.label,
                        previewLines = 8,
                    )
                }
            }
        }
        val root = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP) hide(context)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }

            override fun onDetachedFromWindow() {
                super.onDetachedFromWindow()
                owner.destroy()
            }
        }
        // Compose looks for these on the window's root view.
        root.setViewTreeLifecycleOwner(owner)
        root.setViewTreeSavedStateRegistryOwner(owner)
        root.addView(compose)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_DIM_BEHIND,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            dimAmount = 0.45f
            title = "Scam Alarm warning"
        }
        owner.start()
        wm.addView(root, params)
        showing = root
    }

    fun hide(context: Context) {
        val view = showing ?: return
        showing = null
        runCatching { context.getSystemService(WindowManager::class.java).removeView(view) }
    }

    val isShowing: Boolean get() = showing != null
}

/** Compose needs a lifecycle; a window added straight to WindowManager has none of its own. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

    fun start() {
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}

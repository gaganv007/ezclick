package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.WindowManager

/**
 * An invisible layer over the whole screen that swallows every touch, so stray touches
 * can't open things or end calls. The buttons keep working because they don't use the screen.
 *
 * Family: hold both volume buttons for 5 seconds to unlock the screen for 5 minutes.
 */
class TouchShield(
    private val service: AccessibilityService,
    private val handler: Handler,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var unlockedUntil = 0L
    private var passThroughUntil = 0L
    private val updater = Runnable { update() }

    @Suppress("DEPRECATION")
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
        PixelFormat.TRANSLUCENT,
    )

    val isLocked: Boolean
        get() = view != null

    /** Show or hide the layer to match the setting and any family unlock. */
    fun update() {
        val now = SystemClock.elapsedRealtime()
        val wanted = Brain.prefs.touchLock && now >= unlockedUntil && now >= passThroughUntil
        if (wanted) show() else hide()
    }

    fun unlockFor(ms: Long) {
        unlockedUntil = SystemClock.elapsedRealtime() + ms
        update()
        handler.removeCallbacks(updater)
        handler.postDelayed(updater, ms + 200)
    }

    fun lockNow() {
        unlockedUntil = 0
        update()
    }

    /** Our own taps inside WhatsApp (e.g. switch camera) must get through the layer. */
    fun letGestureThrough(ms: Long = 1500) {
        passThroughUntil = SystemClock.elapsedRealtime() + ms
        update()
        handler.postDelayed(updater, ms + 100)
    }

    fun remove() = hide()

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (view != null) return
        val v = View(service).apply { setOnTouchListener { _, _ -> true } }
        try {
            wm.addView(v, params)
            view = v
        } catch (e: Exception) {
            Log.w(TAG, "Could not add touch shield: ${e.message}")
        }
    }

    private fun hide() {
        val v = view ?: return
        view = null
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            // Already gone.
        }
    }

    companion object {
        private const val TAG = "EzTouchShield"
        const val FAMILY_UNLOCK_MS = 5 * 60 * 1000L
    }
}

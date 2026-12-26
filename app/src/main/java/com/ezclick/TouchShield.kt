package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.WindowManager

/**
 * An invisible layer over the whole screen that swallows every touch, so stray touches
 * can't open things or end calls. The buttons keep working because they don't use the screen.
 *
 * Off by default. Hold the top and bottom buttons together for 3 seconds to turn it on or off
 * (the phone says which), or use the setup screen.
 */
class TouchShield(
    private val service: AccessibilityService,
    private val handler: Handler,
) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var passThroughUntil = 0L
    private val updater = Runnable { update() }

    @Suppress("DEPRECATION")
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        // Cover the status bar, the camera cut-out and the navigation buttons too.
        if (Build.VERSION.SDK_INT >= 30) {
            fitInsetsTypes = 0
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    val isShowing: Boolean
        get() = view != null

    private fun locked(): Boolean = Brain.prefs.touchLock && Brain.isEzMode()

    /** Show or hide the layer to match the setting. Never locks while the family uses Motorola's home. */
    fun update() {
        val wanted = locked() && SystemClock.elapsedRealtime() >= passThroughUntil
        if (wanted) show() else hide()
    }

    /**
     * Our own taps inside WhatsApp (e.g. to show the switch-camera button) must get through.
     * Returns true when the layer was up, so the caller should wait a moment before tapping.
     */
    fun letGestureThrough(ms: Long = 1500): Boolean {
        val wasShowing = isShowing
        passThroughUntil = SystemClock.elapsedRealtime() + ms
        hide()
        handler.removeCallbacks(updater)
        handler.postDelayed(updater, ms + 100)
        return wasShowing
    }

    /** If the notification shade opens anyway while touch is locked, close it again. */
    fun onSystemWindowOpened() {
        if (locked() && Build.VERSION.SDK_INT >= 31) {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        }
    }

    fun remove() = hide()

    @SuppressLint("ClickableViewAccessibility")
    private fun show() {
        if (view != null) return
        val v = View(service).apply { setOnTouchListener { _, _ -> true } }
        try {
            wm.addView(v, params)
            view = v
            Log.i(TAG, "Touch locked")
        } catch (e: Exception) {
            Log.w(TAG, "Could not add touch shield: ${e.message}")
        }
    }

    private fun hide() {
        val v = view ?: return
        view = null
        try {
            wm.removeView(v)
            Log.i(TAG, "Touch unlocked")
        } catch (e: Exception) {
            // Already gone.
        }
    }

    companion object {
        private const val TAG = "EzTouchShield"
    }
}

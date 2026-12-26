package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * A 1-pixel invisible window that sits above every app (including WhatsApp) and asks Android
 * to keep the screen on. Without it the screen can go to sleep during a call, which looks like
 * a power-button press and would end the call. It never takes touches.
 */
class KeepAwake(private val service: AccessibilityService) {
    private val wm = service.getSystemService(WindowManager::class.java)
    private var view: View? = null

    fun start() {
        if (view != null) return
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val v = View(service).apply { keepScreenOn = true }
        try {
            wm.addView(v, params)
            view = v
        } catch (e: Exception) {
            Log.w("EzKeepAwake", "Could not add keep-awake window: ${e.message}")
        }
    }

    fun stop() {
        val v = view ?: return
        view = null
        try {
            wm.removeView(v)
        } catch (e: Exception) {
            // Already gone.
        }
    }
}

package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Accessibility service. It is the only way an app can catch the volume buttons
 * everywhere on the phone, including during a WhatsApp call. It also lets us press
 * buttons inside WhatsApp (see [WhatsAppScreen]).
 */
class ButtonService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: ButtonService? = null
            private set

        private const val JUST_BOOTED_MS = 3 * 60 * 1000L
    }

    /** Volume keys held down right now, and whether we took the press or left it to Android. */
    private val keysTaken = HashMap<Int, Boolean>()

    private val handler = Handler(Looper.getMainLooper())
    private var buttons: ButtonInterpreter? = null
    private var keepAwake: KeepAwake? = null

    lateinit var screen: WhatsAppScreen
        private set

    /** The touch lock layer (see [TouchShield]). */
    var shield: TouchShield? = null
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        Brain.init(this)
        screen = WhatsAppScreen(this, handler)
        buttons = ButtonInterpreter(handler) { Brain.onButton(it) }
        shield = TouchShield(this, handler).also { it.update() }
        instance = this
        keepAwake = KeepAwake(this).also { if (Brain.prefs.keepScreenOn) it.start() }
        GuardianService.start(this)
        // After a restart always open EzClick, even if another home app is the default.
        if (SystemClock.elapsedRealtime() < JUST_BOOTED_MS) {
            for (delay in longArrayOf(1000, 6000)) {
                handler.postDelayed({
                    if (CallMonitor.state == CallMonitor.State.IDLE) HomeActivity.bringToFront(this)
                }, delay)
            }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // With another home app and no call, the volume buttons just change the volume.
        // Decided on the press, so the release always goes to the same place.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            keysTaken[event.keyCode] =
                Brain.isEzMode() || CallMonitor.state != CallMonitor.State.IDLE
        }
        if (keysTaken[event.keyCode] == false) return false
        val handled = buttons?.onKey(event) ?: false
        if (handled) {
            android.util.Log.d("EzButtons", "key=${event.keyCode} action=${event.action} state=${CallMonitor.state}")
        }
        return handled
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            shield?.onSystemWindowOpened()
        }
        if (pkg in CallMonitor.WHATSAPP_PACKAGES &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            CallMonitor.recheckSoon()
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        keepAwake?.stop()
        shield?.remove()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        keepAwake?.stop()
        shield?.remove()
        super.onDestroy()
    }

    fun goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }
}

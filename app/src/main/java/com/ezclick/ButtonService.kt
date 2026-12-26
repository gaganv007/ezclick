package com.ezclick

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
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
    }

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
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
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

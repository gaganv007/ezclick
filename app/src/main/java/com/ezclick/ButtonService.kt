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

    lateinit var screen: WhatsAppScreen
        private set

    lateinit var shield: TouchShield
        private set

    override fun onServiceConnected() {
        super.onServiceConnected()
        Brain.init(this)
        shield = TouchShield(this, handler)
        screen = WhatsAppScreen(this, handler) { shield.letGestureThrough() }
        shield.update()
        buttons = ButtonInterpreter(handler) { Brain.onButton(it) }
        instance = this
        GuardianService.start(this)
    }

    override fun onKeyEvent(event: KeyEvent): Boolean = buttons?.onKey(event) ?: false

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (pkg in CallMonitor.WHATSAPP_PACKAGES &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            CallMonitor.recheckSoon()
        }
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        if (::shield.isInitialized) shield.remove()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        if (::shield.isInitialized) shield.remove()
        super.onDestroy()
    }

    fun goHome() {
        performGlobalAction(GLOBAL_ACTION_HOME)
    }
}

package com.ezclick

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The phone's home screen. Grandfather never needs to touch it: everything is done
 * with the buttons. It shows big text so family members can see what is happening.
 *
 * Family: tap the top-left corner 7 times quickly to open the setup screen.
 */
class HomeActivity : Activity() {

    companion object {
        private const val SECRET_TAPS = 7
        private const val SECRET_WINDOW_MS = 4000L

        fun bringToFront(context: Context) {
            try {
                context.startActivity(
                    Intent(context, HomeActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                )
            } catch (e: Exception) {
                // Android may block this from the background; the next button press brings it back.
            }
        }
    }

    private lateinit var statusView: TextView
    private lateinit var nameView: TextView
    private lateinit var helpView: TextView
    private var tapCount = 0
    private var firstTapAt = 0L
    private val listener: () -> Unit = { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        statusView = text(28f, Color.parseColor("#25D366"), bold = true)
        nameView = text(56f, Color.WHITE, bold = true)
        helpView = text(16f, Color.LTGRAY, bold = false)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(48, 48, 48, 48)
            addView(statusView)
            addView(nameView)
            addView(helpView)
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        Brain.onChanged = listener
        GuardianService.start(this)
        Kiosk.apply(this)
        Kiosk.enterLockTask(this)
        render()
    }

    override fun onDestroy() {
        if (Brain.onChanged === listener) Brain.onChanged = null
        super.onDestroy()
    }

    @Deprecated("Back does nothing on this phone")
    override fun onBackPressed() {
        // Ignore: there is nowhere to go back to.
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            val notSetUp = ButtonService.instance == null || CallNotificationListener.instance == null
            if (notSetUp) {
                openSetup()
                return true
            }
            val inCorner = ev.x < window.decorView.width * 0.3f && ev.y < window.decorView.height * 0.2f
            if (inCorner) {
                val now = SystemClock.elapsedRealtime()
                if (now - firstTapAt > SECRET_WINDOW_MS) {
                    firstTapAt = now
                    tapCount = 0
                }
                tapCount++
                if (tapCount >= SECRET_TAPS) {
                    tapCount = 0
                    openSetup()
                }
            }
        }
        return true
    }

    private fun openSetup() {
        startActivity(Intent(this, SetupActivity::class.java))
    }

    private fun render() {
        val notSetUp = ButtonService.instance == null || CallNotificationListener.instance == null
        val name = CallMonitor.callerName ?: ""
        when {
            notSetUp -> {
                statusView.text = "SETUP NEEDED"
                nameView.text = "Tap screen"
                helpView.text = "Buttons and call access are not switched on yet."
            }

            CallMonitor.state == CallMonitor.State.RINGING -> {
                statusView.text = "Ringing"
                nameView.text = name
                helpView.text = "Top button: answer\nHold bottom button or power: reject"
            }

            CallMonitor.state == CallMonitor.State.IN_CALL -> {
                statusView.text = "In call"
                nameView.text = name
                helpView.text = "Top: switch camera   Hold top: camera on/off\nHold bottom or power: end call"
            }

            else -> {
                val contact = Brain.currentContact()
                statusView.text = "Ready  (${Brain.prefs.selectedIndex + 1} of ${Brain.contactCount()})"
                nameView.text = contact?.name ?: "No WhatsApp contacts"
                val touch = if (ButtonService.instance?.shield?.isLocked == true) "Touch locked" else "Touch unlocked"
                helpView.text = "Top / bottom: choose person\nHold top: video call   Hold bottom: voice call\n" +
                    "Power: say the time   Both together: help\n" +
                    "$touch (family: hold both buttons 5 s)"
            }
        }
    }

    private fun text(sizeSp: Float, color: Int, bold: Boolean) = TextView(this).apply {
        textSize = sizeSp
        setTextColor(color)
        gravity = Gravity.CENTER
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, 24, 0, 24)
    }
}

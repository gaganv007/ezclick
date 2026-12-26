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
import android.widget.TextView

/**
 * The phone's home screen. Grandfather never needs to touch it: everything is done
 * with the buttons and spoken aloud, so the screen only says "EzClick".
 *
 * Family: tap the top-left corner 7 times quickly to open the setup screen.
 */
class HomeActivity : Activity() {

    companion object {
        private const val SECRET_TAPS = 7
        private const val SECRET_WINDOW_MS = 4000L

        /** True while this screen is showing. */
        @Volatile
        var isVisible = false
            private set

        @Volatile
        private var hiddenAt = 0L

        fun millisSinceHidden(): Long =
            if (hiddenAt == 0L) Long.MAX_VALUE else SystemClock.elapsedRealtime() - hiddenAt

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

    private var tapCount = 0
    private var firstTapAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 56f
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
        }
        setContentView(title)
    }

    override fun onResume() {
        super.onResume()
        GuardianService.start(this)
        Kiosk.apply(this)
        Kiosk.enterLockTask(this)
    }

    override fun onStart() {
        super.onStart()
        isVisible = true
    }

    override fun onStop() {
        isVisible = false
        hiddenAt = SystemClock.elapsedRealtime()
        super.onStop()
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

}

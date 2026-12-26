package com.ezclick

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.TextClock

/**
 * The phone's home screen. Grandfather never needs to touch it: everything is done
 * with the buttons and spoken aloud, so the screen only shows a big clock.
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

        setContentView(clock())
        hideSystemBars()
    }

    /** The time in 12-hour form on one line, as big as the screen allows, with a small AM/PM. */
    private fun clock() = TextClock(this).apply {
        val format = SpannableString("h:mm a").apply {
            setSpan(RelativeSizeSpan(0.25f), 4, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        // The same format for both, so the phone's own 24-hour setting makes no difference.
        format12Hour = format
        format24Hour = format
        maxLines = 1
        setAutoSizeTextTypeUniformWithConfiguration(40, 1000, 4, TypedValue.COMPLEX_UNIT_PX)
        setTextColor(Color.WHITE)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(32, 0, 32, 0)
        setBackgroundColor(Color.BLACK)
    }

    /** Full screen: no status bar and no back/home buttons. A swipe from the edge shows them for a moment. */
    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsets.Type.systemBars())
            }
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Android can bring the bars back while another window is on top.
        if (hasFocus) hideSystemBars()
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

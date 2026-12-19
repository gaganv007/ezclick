package com.ezclick

import android.os.Handler
import android.view.KeyEvent

/** What the user did with the volume buttons. */
enum class ButtonAction { UP_SHORT, UP_LONG, DOWN_SHORT, DOWN_LONG, BOTH, BOTH_LONG }

/**
 * Turns raw volume-button presses into simple actions:
 * a short press, a long press (held for [LONG_PRESS_MS]), both buttons together, or both
 * buttons held for [FAMILY_HOLD_MS] (the family's secret unlock).
 */
class ButtonInterpreter(
    private val handler: Handler,
    private val onAction: (ButtonAction) -> Unit,
) {
    private var upHeld = false
    private var downHeld = false
    private var upLongFired = false
    private var downLongFired = false
    private var comboFired = false

    private val upLong = Runnable {
        if (upHeld && !downHeld && !comboFired) {
            upLongFired = true
            onAction(ButtonAction.UP_LONG)
        }
    }

    private val downLong = Runnable {
        if (downHeld && !upHeld && !comboFired) {
            downLongFired = true
            onAction(ButtonAction.DOWN_LONG)
        }
    }

    private val bothLong = Runnable {
        if (upHeld && downHeld) onAction(ButtonAction.BOTH_LONG)
    }

    /** Returns true when the key was a volume key, so the normal volume change is blocked. */
    fun onKey(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        val isUp = code == KeyEvent.KEYCODE_VOLUME_UP

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return true
                if (isUp) {
                    upHeld = true
                    upLongFired = false
                } else {
                    downHeld = true
                    downLongFired = false
                }
                if (upHeld && downHeld) {
                    if (!comboFired) {
                        comboFired = true
                        handler.removeCallbacks(upLong)
                        handler.removeCallbacks(downLong)
                        onAction(ButtonAction.BOTH)
                        handler.postDelayed(bothLong, FAMILY_HOLD_MS)
                    }
                } else if (!comboFired) {
                    handler.postDelayed(if (isUp) upLong else downLong, LONG_PRESS_MS)
                }
            }

            KeyEvent.ACTION_UP -> {
                if (isUp) {
                    if (!upHeld) return true
                    upHeld = false
                    handler.removeCallbacks(upLong)
                    if (!comboFired && !upLongFired) onAction(ButtonAction.UP_SHORT)
                } else {
                    if (!downHeld) return true
                    downHeld = false
                    handler.removeCallbacks(downLong)
                    if (!comboFired && !downLongFired) onAction(ButtonAction.DOWN_SHORT)
                }
                handler.removeCallbacks(bothLong)
                if (!upHeld && !downHeld) comboFired = false
            }
        }
        return true
    }

    companion object {
        const val LONG_PRESS_MS = 800L
        const val FAMILY_HOLD_MS = 5000L
    }
}

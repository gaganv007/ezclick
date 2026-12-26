package com.ezclick

import android.media.AudioManager
import android.media.ToneGenerator

/** Short beeps so the user knows a button press was felt. */
object Tones {
    private var generator: ToneGenerator? = null

    private fun gen(): ToneGenerator? {
        if (generator == null) {
            generator = try {
                ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
            } catch (e: RuntimeException) {
                null
            }
        }
        return generator
    }

    fun short() {
        gen()?.startTone(ToneGenerator.TONE_PROP_BEEP, 80)
    }

    fun long() {
        gen()?.startTone(ToneGenerator.TONE_PROP_BEEP2, 200)
    }
}

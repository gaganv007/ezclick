package com.ezclick

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.util.Log

/** Talks to the user with the phone's text-to-speech voice. */
class Speaker(context: Context, private var rate: Float) :
    TextToSpeech.OnInitListener {

    private val tts = TextToSpeech(context.applicationContext, this)

    @Volatile
    private var ready = false
    private var pending: (() -> String)? = null

    /** False when the Telugu voice is not installed on the phone. */
    @Volatile
    var languageOk: Boolean = true
        private set

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "Text to speech failed to start: $status")
            return
        }
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        tts.setSpeechRate(rate)
        applyLanguage()
        ready = true
        pending?.let { pending = null; speakNow(it()) }
    }

    fun setRate(newRate: Float) {
        rate = newRate
        if (ready) tts.setSpeechRate(newRate)
    }

    private fun applyLanguage() {
        val result = tts.setLanguage(Phrases.LOCALE)
        languageOk = result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        if (!languageOk) Log.w(TAG, "Telugu voice is missing on this phone")
    }

    /** Speak text. If the voice is still starting, the text is spoken as soon as it is ready. */
    fun say(text: () -> String) {
        if (!ready) {
            pending = text
            return
        }
        speakNow(text())
    }

    fun say(text: String) = say { text }

    private fun speakNow(text: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ez-${System.nanoTime()}")
    }

    fun stop() {
        if (ready) tts.stop()
    }

    companion object {
        private const val TAG = "EzSpeaker"
    }
}

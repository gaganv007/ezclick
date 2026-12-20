package com.ezclick

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log

/** Talks to the user with the phone's text-to-speech voice. */
class Speaker(context: Context, initialLanguage: String, private var rate: Float) :
    TextToSpeech.OnInitListener {

    private val tts = TextToSpeech(context.applicationContext, this)

    @Volatile
    private var ready = false
    private var wantedLanguage = initialLanguage
    private var pending: Pair<() -> String, (() -> Unit)?>? = null
    private val main = Handler(Looper.getMainLooper())
    private val doneCallbacks = HashMap<String, () -> Unit>()

    /** Language actually being spoken. Falls back to English if the voice is missing. */
    @Volatile
    var effectiveLanguage: String = initialLanguage
        private set

    /** False when the chosen language's voice is not installed on the phone. */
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
        applyLanguage(wantedLanguage)
        ready = true
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) = finished(utteranceId)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = finished(utteranceId)
            override fun onStop(utteranceId: String?, interrupted: Boolean) = finished(utteranceId)
        })
        pending?.let { (text, done) -> pending = null; speakNow(text(), done) }
    }

    fun setLanguage(code: String) {
        wantedLanguage = code
        effectiveLanguage = code
        if (ready) applyLanguage(code)
    }

    fun setRate(newRate: Float) {
        rate = newRate
        if (ready) tts.setSpeechRate(newRate)
    }

    private fun applyLanguage(code: String) {
        val result = tts.setLanguage(Phrases.locale(code))
        languageOk = result != TextToSpeech.LANG_MISSING_DATA &&
            result != TextToSpeech.LANG_NOT_SUPPORTED
        effectiveLanguage = if (languageOk) {
            code
        } else {
            Log.w(TAG, "Voice for $code is missing, using English")
            tts.setLanguage(Phrases.locale("en"))
            "en"
        }
    }

    /** Speak text. The text is built only once the voice is ready, so it uses the right language. */
    fun say(text: () -> String) = say(text, null)

    /** Speak, then run [onDone] (on the main thread) when the sentence has finished or was cut off. */
    fun say(text: () -> String, onDone: (() -> Unit)?) {
        if (!ready) {
            pending = text to onDone
            return
        }
        speakNow(text(), onDone)
    }

    fun say(text: String) = say { text }

    private fun speakNow(text: String, onDone: (() -> Unit)?) {
        val id = "ez-${System.nanoTime()}"
        if (onDone != null) synchronized(doneCallbacks) { doneCallbacks[id] = onDone }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    private fun finished(id: String?) {
        val cb = synchronized(doneCallbacks) { doneCallbacks.remove(id ?: return) } ?: return
        main.post(cb)
    }

    fun stop() {
        if (ready) tts.stop()
    }

    companion object {
        private const val TAG = "EzSpeaker"
    }
}

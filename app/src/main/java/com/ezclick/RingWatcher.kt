package com.ezclick

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.util.Log

/**
 * While a WhatsApp call rings, Android keeps the volume buttons for itself: any press only
 * silences the ringing, and EzClick never sees the key. What we *can* see is WhatsApp's
 * ringtone stopping. So: if the ringtone stops while the call is still ringing, a volume
 * button was pressed, and we answer the call.
 */
class RingWatcher(
    private val am: AudioManager,
    private val handler: Handler,
    private val onButtonWhileRinging: () -> Unit,
) {
    /** True while WhatsApp's ringtone is playing (even if we have muted it). */
    var ringtonePlaying = false
        private set
    private var ringtoneStartedAt = 0L

    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val playing = configs.any { isRingtone(it) }
            if (playing && !ringtonePlaying) {
                ringtonePlaying = true
                ringtoneStartedAt = SystemClock.elapsedRealtime()
                Log.i(TAG, "Ringtone started")
                if (CallMonitor.state == CallMonitor.State.RINGING) Brain.volume.silenceRing()
            } else if (!playing && ringtonePlaying) {
                ringtonePlaying = false
                val playedFor = SystemClock.elapsedRealtime() - ringtoneStartedAt
                Log.i(TAG, "Ringtone stopped after ${playedFor}ms, call state ${CallMonitor.state}")
                if (CallMonitor.state == CallMonitor.State.RINGING && playedFor > 700) {
                    // Wait a moment: if the caller hung up, the call notification disappears too.
                    handler.postDelayed({
                        val stillRinging = CallMonitor.state == CallMonitor.State.RINGING &&
                            CallNotificationListener.instance?.findCallNotification() != null
                        if (stillRinging) {
                            Log.i(TAG, "Ringtone was silenced by a button: answering")
                            onButtonWhileRinging()
                        }
                    }, 600)
                }
            }
        }
    }

    fun start() {
        am.registerAudioPlaybackCallback(callback, handler)
    }

    private fun isRingtone(c: AudioPlaybackConfiguration): Boolean {
        val usage = c.audioAttributes.usage
        val isRingUsage = usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE
        if (!isRingUsage) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) c.isActive else true
    }

    companion object {
        private const val TAG = "EzRingWatcher"
    }
}

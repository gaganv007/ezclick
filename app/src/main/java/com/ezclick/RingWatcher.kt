package com.ezclick

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.SystemClock
import android.util.Log

/**
 * Watches for WhatsApp's ringtone starting while a call rings, and mutes it so only the
 * spoken announcement ("Call from ...") is heard. (Button presses while ringing are caught
 * by [EzInCallService.onSilenceRinger].)
 */
class RingWatcher(
    private val am: AudioManager,
    private val handler: Handler,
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
                Log.i(TAG, "Ringtone stopped")
            }
        }
    }

    fun start() {
        am.registerAudioPlaybackCallback(callback, handler)
    }

    private fun isRingtone(c: AudioPlaybackConfiguration): Boolean {
        val usage = c.audioAttributes.usage
        // The callback only lists players that are playing right now.
        return usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE
    }

    companion object {
        private const val TAG = "EzRingWatcher"
    }
}

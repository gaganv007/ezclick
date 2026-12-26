package com.ezclick

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log

/** Puts every volume at maximum, and can switch calls to the loudspeaker. */
class VolumeKeeper(context: Context) {
    private val am = context.getSystemService(AudioManager::class.java)

    private val streams = intArrayOf(
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
        AudioManager.STREAM_SYSTEM,
        AudioManager.STREAM_ACCESSIBILITY,
    )

    /**
     * While a call rings, WhatsApp's ringtone is silenced so only the spoken announcement
     * ("Call from ...") is heard. It goes back to full volume when the ringing stops.
     */
    @Volatile
    var ringSilenced = false
        private set

    fun silenceRing() {
        ringSilenced = true
        try {
            am.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, 0)
            // Belt and braces: also turn the ringtone volume all the way down.
            am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMinVolume(AudioManager.STREAM_RING), 0)
        } catch (e: Exception) {
            Log.w(TAG, "Could not silence ringtone: ${e.message}")
        }
    }

    fun restoreRing() {
        if (!ringSilenced) return
        ringSilenced = false
        maxAll()
    }

    /** The family's own volumes, remembered while a call borrows full volume. */
    private var savedVolumes: Map<Int, Int>? = null

    fun saveVolumes() {
        if (savedVolumes != null) return
        savedVolumes = streams.associateWith { am.getStreamVolume(it) }
    }

    fun forgetSavedVolumes() {
        savedVolumes = null
    }

    fun restoreSavedVolumes() {
        val saved = savedVolumes ?: return
        savedVolumes = null
        for ((stream, level) in saved) {
            try {
                am.setStreamVolume(stream, level, 0)
            } catch (e: Exception) {
                // Some streams are locked on some phones. Keep going with the rest.
            }
        }
    }

    fun maxAll() {
        if (!ringSilenced && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) {
            try {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            } catch (e: SecurityException) {
                Log.w(TAG, "Cannot leave silent mode: ${e.message}")
            }
        }
        for (stream in streams) {
            // On many phones the system and notification sounds share the ringtone's volume,
            // so leave all three alone while the ringtone is silenced.
            if (ringSilenced && stream in RING_LINKED) continue
            try {
                if (am.isStreamMute(stream)) {
                    am.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
                }
                val max = am.getStreamMaxVolume(stream)
                if (am.getStreamVolume(stream) < max) {
                    am.setStreamVolume(stream, max, 0)
                }
            } catch (e: Exception) {
                // Some streams are locked on some phones. Keep going with the rest.
            }
        }
    }

    /** True while WhatsApp (or any app) has a call going. */
    fun audioInCall(): Boolean =
        am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_IN_CALL

    /** True when call sound already goes to the loudspeaker. */
    @Suppress("DEPRECATION")
    fun isSpeakerOn(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        } else {
            am.isSpeakerphoneOn
        }

    @Suppress("DEPRECATION")
    fun speakerOn() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.availableCommunicationDevices
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { am.setCommunicationDevice(it) }
            } else {
                am.isSpeakerphoneOn = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Speaker on failed: ${e.message}")
        }
    }

    fun clearSpeaker() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) am.clearCommunicationDevice()
        } catch (e: Exception) {
            // Nothing to undo.
        }
    }

    companion object {
        private const val TAG = "EzVolume"
        private val RING_LINKED = setOf(
            AudioManager.STREAM_RING, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION,
        )
    }
}

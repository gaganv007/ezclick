package com.ezclick

import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log

/**
 * EzClick is the phone's "calling app" (dialer role). That makes Android hand it every
 * WhatsApp call too (INCLUDE_SELF_MANAGED_CALLS), and, most importantly, tell it when a
 * volume button is pressed while a call rings ([onSilenceRinger]). That is the only way an
 * app can notice the buttons while ringing: Android keeps the key press for itself.
 *
 * WhatsApp still shows its own call screen; this service shows nothing.
 */
class EzInCallService : InCallService() {

    companion object {
        private const val TAG = "EzInCall"

        @Volatile
        var instance: EzInCallService? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        Brain.init(this)
        instance = this
        Log.i(TAG, "Connected to Telecom")
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        Log.i(TAG, "Call added: state=${stateOf(call)} video=${call.details.videoState}")
        CallMonitor.recheckSoon(300)
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        Log.i(TAG, "Call removed")
        CallMonitor.recheckSoon(300)
    }

    /** Android calls this when a volume (or power) button is pressed while a call rings. */
    override fun onSilenceRinger() {
        super.onSilenceRinger()
        Log.i(TAG, "Button pressed while ringing")
        Brain.onButtonWhileRinging()
    }

    @Suppress("DEPRECATION")
    private fun stateOf(call: Call): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) call.details.state else call.state

    private fun ringingCall(): Call? = calls.firstOrNull { stateOf(it) == Call.STATE_RINGING }

    private fun liveCall(): Call? = calls.firstOrNull {
        when (stateOf(it)) {
            Call.STATE_ACTIVE, Call.STATE_DIALING, Call.STATE_CONNECTING,
            Call.STATE_HOLDING, Call.STATE_PULLING_CALL -> true
            else -> false
        }
    } ?: calls.firstOrNull()

    fun answer(): Boolean {
        val call = ringingCall() ?: return false
        Log.i(TAG, "Answering through Telecom")
        call.answer(call.details.videoState)
        return true
    }

    fun hangUp(): Boolean {
        val call = liveCall() ?: return false
        call.disconnect()
        return true
    }

    /** Null when Android hasn't told us where the call sound goes. */
    @Suppress("DEPRECATION")
    fun isSpeakerOn(): Boolean? = callAudioState?.let { it.route == CallAudioState.ROUTE_SPEAKER }

    @Suppress("DEPRECATION")
    fun speakerOn() {
        try {
            setAudioRoute(CallAudioState.ROUTE_SPEAKER)
        } catch (e: Exception) {
            Log.w(TAG, "Speaker route failed: ${e.message}")
        }
    }
}

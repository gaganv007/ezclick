package com.ezclick

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Knows whether a WhatsApp call is ringing, going on, or not happening.
 * It reads WhatsApp's call notification, and double-checks with the phone's audio mode.
 */
object CallMonitor {
    enum class State { IDLE, RINGING, IN_CALL }

    val WHATSAPP_PACKAGES = setOf("com.whatsapp", "com.whatsapp.w4b")

    private const val TAG = "EzCallMonitor"

    // Keys used by Android's CallStyle notifications (Android 12 and newer).
    private const val EXTRA_CALL_TYPE = "android.callType"
    private const val EXTRA_CALL_IS_VIDEO = "android.callIsVideo"
    private const val EXTRA_CALL_PERSON = "android.callPerson"
    private const val EXTRA_ANSWER_INTENT = "android.answerIntent"
    private const val EXTRA_DECLINE_INTENT = "android.declineIntent"
    private const val EXTRA_HANG_UP_INTENT = "android.hangUpIntent"
    private const val CALL_TYPE_INCOMING = 1
    private const val CALL_TYPE_ONGOING = 2

    private val ANSWER_WORDS = listOf("answer", "accept", "उठा", "स्वीकार", "జవాబు", "ఆన్సర్", "ಉತ್ತರ", "பதில்")
    private val DECLINE_WORDS = listOf("decline", "reject", "dismiss", "अस्वीकार", "తిరస్కరించు", "ನಿರಾಕರಿಸು", "நிராகரி")
    private val HANG_UP_WORDS = listOf("hang up", "end call", "end", "leave", "समाप्त", "కాల్ ముగించు", "ಕೊನೆಗೊಳಿಸಿ", "முடி")

    @Volatile
    var state: State = State.IDLE
        private set
    var callerName: String? = null
        private set
    var isVideo: Boolean = false
        private set
    var answerIntent: PendingIntent? = null
        private set
    var declineIntent: PendingIntent? = null
        private set
    var hangUpIntent: PendingIntent? = null
        private set

    /** Key of the WhatsApp call notification on screen right now, if any. */
    var activeKey: String? = null
        private set

    private var outgoingUntil = 0L
    private val listeners = CopyOnWriteArrayList<(State, State) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    private val recheckRunnable = Runnable { recheck() }

    fun addListener(listener: (old: State, new: State) -> Unit) {
        listeners.add(listener)
    }

    private class CallInfo(
        val incoming: Boolean,
        val video: Boolean,
        val name: String?,
        val answer: PendingIntent?,
        val decline: PendingIntent?,
        val hangUp: PendingIntent?,
    )

    fun isCallNotification(sbn: StatusBarNotification): Boolean =
        sbn.packageName in WHATSAPP_PACKAGES && parse(sbn) != null

    fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName !in WHATSAPP_PACKAGES) return
        val info = parse(sbn) ?: return
        activeKey = sbn.key
        if (!info.name.isNullOrBlank()) callerName = info.name
        isVideo = info.video
        answerIntent = info.answer
        declineIntent = info.decline
        hangUpIntent = info.hangUp ?: if (!info.incoming) info.decline else null
        setState(if (info.incoming) State.RINGING else State.IN_CALL)
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == activeKey) {
            activeKey = null
            recheckSoon(1500)
        }
    }

    /** Called when we start a call ourselves, before WhatsApp shows its notification. */
    fun markOutgoing(name: String, video: Boolean) {
        callerName = name
        isVideo = video
        outgoingUntil = SystemClock.elapsedRealtime() + 20_000
        setState(State.IN_CALL)
    }

    fun recheckSoon(delayMs: Long = 800) {
        main.removeCallbacks(recheckRunnable)
        main.postDelayed(recheckRunnable, delayMs)
    }

    /** Looks at the notifications again and decides if the call is still going. */
    fun recheck() {
        val found = CallNotificationListener.instance?.findCallNotification()
        if (found != null) {
            onNotificationPosted(found)
            return
        }
        activeKey = null
        val audioBusy = Brain.volume.audioInCall()
        val waitingForOutgoing = SystemClock.elapsedRealtime() < outgoingUntil
        if (state == State.RINGING) {
            if (audioBusy) setState(State.IN_CALL) else endCall()
        } else if (state == State.IN_CALL && !audioBusy && !waitingForOutgoing) {
            endCall()
        }
    }

    /** True once WhatsApp's call audio has started for the current call. */
    private var audioSeenThisCall = false
    private var quietPolls = 0

    /** Called every second by the guardian service. */
    fun poll() {
        val audioBusy = Brain.volume.audioInCall()
        if (audioBusy) {
            quietPolls = 0
            if (state == State.IN_CALL) audioSeenThisCall = true
        } else {
            quietPolls++
        }
        if (state == State.IDLE && audioBusy) {
            setState(State.IN_CALL)
            audioSeenThisCall = true
        } else if (state == State.IN_CALL && audioSeenThisCall && quietPolls >= 2) {
            // The call audio was on and has now stopped: the call is over, even if
            // WhatsApp hasn't removed its notification yet.
            endCall()
        } else if (state == State.IN_CALL && !audioBusy && activeKey == null &&
            SystemClock.elapsedRealtime() >= outgoingUntil
        ) {
            recheck()
        }
    }

    /** We just ended the call ourselves: go back to idle as soon as the call audio stops. */
    fun endedByUs() {
        for (delay in longArrayOf(800, 1600, 2600)) {
            main.postDelayed({
                if (state != State.IDLE && !Brain.volume.audioInCall()) endCall()
            }, delay)
        }
    }

    private fun endCall() {
        answerIntent = null
        declineIntent = null
        hangUpIntent = null
        outgoingUntil = 0
        audioSeenThisCall = false
        activeKey = null
        setState(State.IDLE)
    }

    private fun setState(newState: State) {
        val old = state
        if (old == newState) return
        state = newState
        Log.i(TAG, "Call state $old -> $newState ($callerName, video=$isVideo)")
        for (l in listeners) {
            try {
                l(old, newState)
            } catch (e: Exception) {
                Log.e(TAG, "Listener failed", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun parse(sbn: StatusBarNotification): CallInfo? {
        val n = sbn.notification ?: return null
        val extras = n.extras
        val callType = extras.getInt(EXTRA_CALL_TYPE, 0)
        var answer = extras.getParcelable<PendingIntent>(EXTRA_ANSWER_INTENT)
        var decline = extras.getParcelable<PendingIntent>(EXTRA_DECLINE_INTENT)
        var hangUp = extras.getParcelable<PendingIntent>(EXTRA_HANG_UP_INTENT)

        n.actions?.forEach { action ->
            val title = action.title?.toString()?.lowercase() ?: return@forEach
            when {
                ANSWER_WORDS.any { title.contains(it) } -> if (answer == null) answer = action.actionIntent
                DECLINE_WORDS.any { title.contains(it) } -> if (decline == null) decline = action.actionIntent
                HANG_UP_WORDS.any { title.contains(it) } -> if (hangUp == null) hangUp = action.actionIntent
            }
        }

        // WhatsApp names its answer button "Video" for video calls. If the call is ringing and
        // we found a decline button but no answer button, the other button is "answer".
        if (callType == CALL_TYPE_INCOMING && answer == null) {
            answer = n.actions?.firstOrNull { it.actionIntent != null && it.actionIntent != decline }?.actionIntent
        }

        val ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isCallCategory = n.category == Notification.CATEGORY_CALL
        val looksLikeCall = callType == CALL_TYPE_INCOMING || callType == CALL_TYPE_ONGOING ||
            answer != null || hangUp != null || (isCallCategory && ongoing)
        if (!looksLikeCall) return null

        val incoming = when (callType) {
            CALL_TYPE_INCOMING -> true
            CALL_TYPE_ONGOING -> false
            else -> answer != null
        }

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val video = extras.getBoolean(EXTRA_CALL_IS_VIDEO, false) ||
            text.contains("video", ignoreCase = true) ||
            title.orEmpty().contains("video", ignoreCase = true)

        var name: String? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            name = extras.getParcelable<Person>(EXTRA_CALL_PERSON)?.name?.toString()
        }
        if (name.isNullOrBlank()) name = title
        return CallInfo(incoming, video, name, answer, decline, hangUp)
    }
}

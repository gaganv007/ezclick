package com.ezclick

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.util.Calendar

/**
 * Decides what each button press does, depending on whether a call is ringing,
 * going on, or not happening.
 *
 * No call:      top = next person, bottom = previous person,
 *               hold top = video call, hold bottom = voice call, both = help,
 *               power = say the time.
 * Any time:     hold both for 5 seconds = family unlocks / locks the touchscreen.
 * Ringing:      top = answer, hold bottom = reject, bottom = say who is calling,
 *               power = reject, both = help.
 * During call:  top = switch front/back camera, hold top = camera on/off,
 *               bottom = say who you're talking to, hold bottom = end call,
 *               power = end call, both = help.
 */
object Brain {
    private const val TAG = "EzBrain"
    private const val CONTACTS_MAX_AGE_MS = 10 * 60 * 1000L
    private const val RING_REPEAT_MS = 8000L

    lateinit var app: Context
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var speaker: Speaker
        private set
    lateinit var volume: VolumeKeeper
        private set

    private val handler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var contacts: List<WaContact> = emptyList()
    private var contactsLoadedAt = 0L
    private var frontCamera = true

    /** The home screen sets this so it can redraw when something changes. */
    var onChanged: (() -> Unit)? = null

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        prefs = Prefs(app)
        speaker = Speaker(app, prefs.language, prefs.speechRate)
        volume = VolumeKeeper(app)
        CallMonitor.addListener(::onCallStateChanged)
        initialized = true
        reloadContacts()
    }

    // ---- Speaking ----

    fun phrase(p: Phrase, vararg args: Any): String =
        Phrases.get(speaker.effectiveLanguage, p, *args)

    fun say(p: Phrase, vararg args: Any) = speaker.say { phrase(p, *args) }

    fun setLanguage(code: String) {
        prefs.language = code
        speaker.setLanguage(code)
    }

    // ---- Contacts ----

    fun reloadContacts() {
        contacts = ContactsRepo.load(app, prefs.favoritesOnly)
        contactsLoadedAt = SystemClock.elapsedRealtime()
        if (prefs.selectedIndex >= contacts.size) prefs.selectedIndex = 0
        notifyChanged()
    }

    fun contactCount(): Int = contacts.size

    fun currentContact(): WaContact? = contacts.getOrNull(prefs.selectedIndex)

    private fun ensureContacts() {
        if (contacts.isEmpty() || SystemClock.elapsedRealtime() - contactsLoadedAt > CONTACTS_MAX_AGE_MS) {
            reloadContacts()
        }
    }

    // ---- Buttons ----

    fun onButton(action: ButtonAction) {
        if (action == ButtonAction.UP_LONG || action == ButtonAction.DOWN_LONG) Tones.long() else Tones.short()
        volume.maxAll()
        if (action == ButtonAction.BOTH_LONG) {
            toggleFamilyTouch()
            return
        }
        when (CallMonitor.state) {
            CallMonitor.State.IDLE -> onIdleButton(action)
            CallMonitor.State.RINGING -> onRingingButton(action)
            CallMonitor.State.IN_CALL -> onCallButton(action)
        }
    }

    private fun onIdleButton(action: ButtonAction) {
        when (action) {
            ButtonAction.UP_SHORT -> moveSelection(+1)
            ButtonAction.DOWN_SHORT -> moveSelection(-1)
            ButtonAction.UP_LONG -> startCall(video = true)
            ButtonAction.DOWN_LONG -> startCall(video = false)
            ButtonAction.BOTH -> say(Phrase.HELP_IDLE)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    private fun onRingingButton(action: ButtonAction) {
        when (action) {
            ButtonAction.UP_SHORT, ButtonAction.UP_LONG -> answer()
            ButtonAction.DOWN_SHORT -> announceIncoming()
            ButtonAction.DOWN_LONG -> reject()
            ButtonAction.BOTH -> say(Phrase.HELP_RINGING)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    private fun onCallButton(action: ButtonAction) {
        when (action) {
            ButtonAction.UP_SHORT -> flipCamera()
            ButtonAction.UP_LONG -> toggleVideo()
            ButtonAction.DOWN_SHORT -> say(Phrase.IN_CALL_WITH, callerOrSomeone())
            ButtonAction.DOWN_LONG -> hangUp()
            ButtonAction.BOTH -> say(Phrase.HELP_CALL)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    /** The guardian service calls this when the power button turns the screen off. */
    fun onPowerPressed() {
        when (CallMonitor.state) {
            CallMonitor.State.RINGING -> if (prefs.powerEndsCall) reject()
            CallMonitor.State.IN_CALL -> if (prefs.powerEndsCall) hangUp()
            // Wait until the screen is back on: Android mutes speech while the screen is off.
            CallMonitor.State.IDLE -> handler.postDelayed({ sayTime() }, 1000)
        }
    }

    /** Speak the current time, e.g. "the time is 10 15, in the morning". */
    fun sayTime() {
        speaker.say {
            val now = Calendar.getInstance()
            val hour24 = now.get(Calendar.HOUR_OF_DAY)
            val minute = now.get(Calendar.MINUTE)
            val hour12 = if (hour24 % 12 == 0) 12 else hour24 % 12
            val partOfDay = phrase(
                when (hour24) {
                    in 5..11 -> Phrase.MORNING
                    in 12..15 -> Phrase.AFTERNOON
                    in 16..19 -> Phrase.EVENING
                    else -> Phrase.NIGHT
                }
            )
            if (minute == 0) {
                phrase(Phrase.TIME_EXACT_HOUR, partOfDay, hour12)
            } else {
                phrase(Phrase.TIME, partOfDay, hour12, minute)
            }
        }
    }

    /** Family's secret: hold both volume buttons for 5 seconds to unlock or lock the touchscreen. */
    private fun toggleFamilyTouch() {
        val shield = ButtonService.instance?.shield ?: return
        if (shield.isLocked) {
            shield.unlockFor(TouchShield.FAMILY_UNLOCK_MS)
            say(Phrase.TOUCH_ON)
        } else {
            shield.lockNow()
            say(Phrase.TOUCH_OFF)
        }
        notifyChanged()
    }

    // ---- What each action does ----

    private fun moveSelection(delta: Int) {
        ensureContacts()
        if (contacts.isEmpty()) {
            say(if (ButtonService.instance == null) Phrase.NOT_SET_UP else Phrase.NO_CONTACTS)
            return
        }
        val size = contacts.size
        val next = ((prefs.selectedIndex + delta) % size + size) % size
        prefs.selectedIndex = next
        speaker.say(contacts[next].name)
        notifyChanged()
    }

    fun startCall(video: Boolean) {
        ensureContacts()
        val contact = currentContact()
        if (contact == null) {
            say(Phrase.NO_CONTACTS)
            return
        }
        if (!WhatsAppCaller.isInstalled(app)) {
            say(Phrase.NO_WHATSAPP)
            return
        }
        say(if (video) Phrase.CALLING_VIDEO else Phrase.CALLING_VOICE, contact.name)
        CallMonitor.markOutgoing(contact.name, video)
        // Give the voice time to finish before WhatsApp starts its own sounds.
        handler.postDelayed({
            if (!WhatsAppCaller.call(app, contact, video)) {
                say(Phrase.NO_WHATSAPP)
                return@postDelayed
            }
            // If WhatsApp shows a chat or a "Start call?" question instead of calling, press call.
            for (delay in longArrayOf(2500, 4500, 7000)) {
                handler.postDelayed({
                    if (CallMonitor.activeKey == null && !volume.audioInCall()) {
                        ButtonService.instance?.screen?.confirmOutgoing(video)
                    }
                }, delay)
            }
        }, 2200)
    }

    fun answer() {
        stopRingAnnouncements()
        speaker.stop()
        val sent = CallMonitor.answerIntent?.let { send(it) } ?: false
        if (!sent) ButtonService.instance?.screen?.answer()
        // If it is still ringing after a moment, try pressing the screen button as well.
        handler.postDelayed({
            if (CallMonitor.state == CallMonitor.State.RINGING) ButtonService.instance?.screen?.answer()
        }, 2500)
    }

    fun reject() {
        stopRingAnnouncements()
        val sent = CallMonitor.declineIntent?.let { send(it) } ?: false
        if (!sent) ButtonService.instance?.screen?.decline()
        say(Phrase.REJECTED)
    }

    fun hangUp() {
        val sent = CallMonitor.hangUpIntent?.let { send(it) } ?: false
        if (!sent) {
            ButtonService.instance?.screen?.endCall { ok ->
                if (!ok) CallMonitor.declineIntent?.let { send(it) }
            }
        }
        handler.postDelayed({ CallMonitor.recheck() }, 2000)
    }

    private fun flipCamera() {
        val screen = ButtonService.instance?.screen ?: return
        screen.flipCamera { ok ->
            if (ok) {
                frontCamera = !frontCamera
                say(if (frontCamera) Phrase.FRONT_CAMERA else Phrase.BACK_CAMERA)
            }
        }
    }

    private fun toggleVideo() {
        val screen = ButtonService.instance?.screen ?: return
        screen.toggleVideo { ok -> if (ok) say(Phrase.CAMERA_ON_OFF) }
    }

    private fun send(pi: PendingIntent): Boolean = try {
        if (Build.VERSION.SDK_INT >= 34) {
            val options = ActivityOptions.makeBasic()
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
            pi.send(app, 0, null, null, null, null, options.toBundle())
        } else {
            pi.send()
        }
        true
    } catch (e: Exception) {
        Log.w(TAG, "Notification button failed: ${e.message}")
        false
    }

    // ---- Reacting to calls starting and ending ----

    private val ringAnnouncer = object : Runnable {
        override fun run() {
            if (CallMonitor.state != CallMonitor.State.RINGING) return
            announceIncoming()
            handler.postDelayed(this, RING_REPEAT_MS)
        }
    }

    private fun announceIncoming() {
        volume.maxAll()
        say(if (CallMonitor.isVideo) Phrase.INCOMING_VIDEO else Phrase.INCOMING, callerOrSomeone())
    }

    private fun stopRingAnnouncements() {
        handler.removeCallbacks(ringAnnouncer)
    }

    private fun callerOrSomeone(): String =
        CallMonitor.callerName?.takeIf { it.isNotBlank() } ?: phrase(Phrase.UNKNOWN_CALLER)

    private fun onCallStateChanged(old: CallMonitor.State, new: CallMonitor.State) {
        handler.post {
            volume.maxAll()
            when (new) {
                CallMonitor.State.RINGING -> {
                    GuardianService.instance?.wakeScreen()
                    frontCamera = true
                    stopRingAnnouncements()
                    handler.postDelayed(ringAnnouncer, 1200)
                }

                CallMonitor.State.IN_CALL -> {
                    stopRingAnnouncements()
                    frontCamera = true
                    if (prefs.autoSpeaker) {
                        for (delay in longArrayOf(2000, 5000)) {
                            handler.postDelayed({
                                if (CallMonitor.state == CallMonitor.State.IN_CALL) {
                                    volume.speakerOn()
                                    ButtonService.instance?.screen?.ensureSpeakerOn()
                                }
                            }, delay)
                        }
                    }
                }

                CallMonitor.State.IDLE -> {
                    stopRingAnnouncements()
                    volume.clearSpeaker()
                    if (old != CallMonitor.State.IDLE) say(Phrase.CALL_ENDED)
                    handler.postDelayed({
                        if (CallMonitor.state == CallMonitor.State.IDLE) {
                            ButtonService.instance?.goHome() ?: HomeActivity.bringToFront(app)
                        }
                    }, 1500)
                }
            }
            notifyChanged()
        }
    }

    private fun notifyChanged() {
        handler.post { onChanged?.invoke() }
    }
}

package com.ezclick

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.media.AudioManager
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
 * No call:      top = next person (back to the first after the last),
 *               bottom = asks "should I call <name>?", bottom again = voice call,
 *               both = help, power = say the time.
 * Ringing:      top or bottom = answer (voice or video, whichever is coming). Power does
 *               nothing. The caller's name and the call type are repeated with a 2-second
 *               pause until the call is answered.
 * During call:  top = switch front/back camera, hold bottom = end call,
 *               power = end call, both = help.
 * Any time:     hold top and bottom together for 3 seconds = touch screen lock on/off.
 */
object Brain {
    private const val TAG = "EzBrain"
    private const val CONTACTS_MAX_AGE_MS = 10 * 60 * 1000L
    private const val CONFIRM_CALL_MS = 10 * 1000L
    private const val RING_PAUSE_MS = 2000L
    private const val RING_SAFETY_MS = 12000L

    lateinit var app: Context
        private set
    lateinit var prefs: Prefs
        private set
    lateinit var speaker: Speaker
        private set
    lateinit var volume: VolumeKeeper
        private set
    private lateinit var ringWatcher: RingWatcher

    private val handler = Handler(Looper.getMainLooper())
    private var initialized = false
    private var contacts: List<WaContact> = emptyList()
    private var contactsLoadedAt = 0L
    private var frontCamera = true

    /** Whether the current (or last) call started while the phone was in EzClick mode. */
    @Volatile
    private var callFromEz = true

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        prefs = Prefs(app)
        speaker = Speaker(app, prefs.language, prefs.speechRate)
        volume = VolumeKeeper(app)
        CallMonitor.addListener(::onCallStateChanged)
        ringWatcher = RingWatcher(app.getSystemService(AudioManager::class.java), handler)
        ringWatcher.start()
        initialized = true
        reloadContacts()
    }

    // ---- EzClick mode or normal phone ----

    /** True while the phone is his. During a call this stays what it was when the call started. */
    fun isEzMode(): Boolean =
        PhoneMode.isEzClick(app) || (CallMonitor.state != CallMonitor.State.IDLE && callFromEz)

    /** Called every second. Full volume in EzClick mode and in every call; otherwise hands off. */
    fun keepVolume() {
        val idle = CallMonitor.state == CallMonitor.State.IDLE
        val ez = isEzMode()
        if (idle && ez) volume.forgetSavedVolumes()
        if (ez || !idle) volume.maxAll()
    }

    /** Called every second. WhatsApp starts voice calls on the earpiece, so put them back on the speaker. */
    fun keepSpeakerOn() {
        if (!prefs.autoSpeaker || CallMonitor.state != CallMonitor.State.IN_CALL || !volume.audioInCall()) return
        val inCall = EzInCallService.instance
        if (inCall?.isSpeakerOn() ?: volume.isSpeakerOn()) return
        Log.i(TAG, "Call is not on the loudspeaker, switching")
        volume.speakerOn()
        inCall?.speakerOn()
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
        if (action == ButtonAction.UP_LONG || action == ButtonAction.DOWN_LONG || action == ButtonAction.BOTH_LONG) {
            Tones.long()
        } else {
            Tones.short()
        }
        volume.maxAll()
        if (action == ButtonAction.BOTH_LONG) {
            toggleTouchLock()
            return
        }
        when (CallMonitor.state) {
            CallMonitor.State.IDLE -> onIdleButton(action)
            CallMonitor.State.RINGING -> onRingingButton(action)
            CallMonitor.State.IN_CALL -> onCallButton(action)
        }
    }

    /** The person we just asked "should I call?" about, and until when a second press means yes. */
    private var confirmContact: WaContact? = null
    private var confirmUntil = 0L

    private fun onIdleButton(action: ButtonAction) {
        // Any press other than bottom drops the question.
        if (action != ButtonAction.DOWN_SHORT && action != ButtonAction.DOWN_LONG) confirmContact = null
        when (action) {
            ButtonAction.UP_SHORT, ButtonAction.UP_LONG -> moveSelection(+1)
            ButtonAction.DOWN_SHORT, ButtonAction.DOWN_LONG -> confirmThenCall()
            ButtonAction.BOTH -> say(Phrase.HELP_IDLE)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    private fun onRingingButton(action: ButtonAction) {
        when (action) {
            ButtonAction.UP_SHORT, ButtonAction.UP_LONG,
            ButtonAction.DOWN_SHORT, ButtonAction.DOWN_LONG -> answer()
            ButtonAction.BOTH -> say(Phrase.HELP_RINGING)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    private fun onCallButton(action: ButtonAction) {
        when (action) {
            ButtonAction.UP_SHORT -> flipCamera()
            ButtonAction.UP_LONG -> flipCamera()
            ButtonAction.DOWN_SHORT -> Unit
            ButtonAction.DOWN_LONG -> hangUp()
            ButtonAction.BOTH -> say(Phrase.HELP_CALL)
            ButtonAction.BOTH_LONG -> Unit
        }
    }

    /** The guardian service calls this when the power button turns the screen off. */
    fun onPowerPressed() {
        confirmContact = null
        when (CallMonitor.state) {
            // Power does not reject. It only must not count as "answer" (see pendingAnswer).
            CallMonitor.State.RINGING -> {
                lastPowerAt = SystemClock.elapsedRealtime()
                handler.removeCallbacks(pendingAnswer)
            }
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
    }

    /** The call we announced but have not handed to WhatsApp yet. Ending the call cancels it. */
    private var pendingCall: Runnable? = null

    /** First press asks "should I call <name>?". A second press within 10 seconds calls. */
    private fun confirmThenCall() {
        ensureContacts()
        val contact = currentContact()
        val confirmed = contact != null && contact == confirmContact &&
            SystemClock.elapsedRealtime() < confirmUntil
        if (contact == null || confirmed) {
            confirmContact = null
            startCall(video = false) // Also says so when there is nobody to call.
            return
        }
        confirmContact = contact
        confirmUntil = SystemClock.elapsedRealtime() + CONFIRM_CALL_MS
        say(Phrase.CONFIRM_CALL, contact.name)
    }

    fun startCall(video: Boolean) {
        ensureContacts()
        val contact = currentContact()
        if (contact == null) {
            say(Phrase.NO_CONTACTS)
            return
        }
        if (!WhatsAppCaller.isInstalled(app)) {
            Log.w(TAG, "WhatsApp not found on the phone")
            say(Phrase.NO_WHATSAPP)
            return
        }
        say(if (video) Phrase.CALLING_VIDEO else Phrase.CALLING_VOICE, contact.name)
        CallMonitor.markOutgoing(contact.name, video)
        // Give the voice time to finish before WhatsApp starts its own sounds.
        val launch = Runnable {
            pendingCall = null
            if (!WhatsAppCaller.call(app, contact, video)) {
                Log.w(TAG, "WhatsApp refused to start the call (see EzCaller log)")
                say(Phrase.NO_WHATSAPP)
                return@Runnable
            }
            // If WhatsApp shows a chat or a "Start call?" question instead of calling, press call.
            for (delay in longArrayOf(2500, 4500, 7000)) {
                handler.postDelayed({
                    if (CallMonitor.state == CallMonitor.State.IN_CALL &&
                        CallMonitor.activeKey == null && !volume.audioInCall()
                    ) {
                        ButtonService.instance?.screen?.confirmOutgoing(video)
                    }
                }, delay)
            }
        }
        pendingCall = launch
        handler.postDelayed(launch, 2200)
    }

    private var lastAnswerAt = 0L

    private var lastPowerAt = 0L
    private val pendingAnswer = Runnable {
        // Android reports the power button here too, then turns the screen off a moment later.
        // If that happened, it was power (which does nothing while ringing); otherwise a volume button.
        if (SystemClock.elapsedRealtime() - lastPowerAt > 1500 && CallMonitor.state == CallMonitor.State.RINGING) {
            Tones.short()
            answer()
        }
    }

    /** A button was pressed while a call rings (from [EzInCallService]). Top or bottom answers. */
    fun onButtonWhileRinging() {
        handler.removeCallbacks(pendingAnswer)
        handler.postDelayed(pendingAnswer, 800)
    }

    fun answer() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastAnswerAt < 2500) return
        lastAnswerAt = now
        stopRingAnnouncements()
        speaker.stop()
        // 1. WhatsApp's own Answer button in its notification.
        var sent = CallMonitor.answerIntent?.let { send(it) } ?: false
        // 2. Android's call system (works because EzClick is the calling app).
        if (!sent) sent = EzInCallService.instance?.answer() ?: false
        if (!sent) sent = acceptThroughTelecom()
        if (!sent) ButtonService.instance?.screen?.answer()
        // Still ringing a moment later? Try the other ways too.
        handler.postDelayed({
            if (CallMonitor.state == CallMonitor.State.RINGING) {
                if (EzInCallService.instance?.answer() != true) acceptThroughTelecom()
            }
        }, 1500)
        handler.postDelayed({
            if (CallMonitor.state == CallMonitor.State.RINGING) ButtonService.instance?.screen?.answer()
        }, 3000)
    }

    /** Android's own "answer the ringing call", which WhatsApp calls also go through. */
    @Suppress("DEPRECATION")
    private fun acceptThroughTelecom(): Boolean = try {
        if (app.checkSelfPermission(android.Manifest.permission.ANSWER_PHONE_CALLS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            app.getSystemService(android.telecom.TelecomManager::class.java).acceptRingingCall()
            true
        } else {
            false
        }
    } catch (e: Exception) {
        Log.w(TAG, "Telecom answer failed: ${e.message}")
        false
    }

    fun hangUp() {
        pendingCall?.let {
            // WhatsApp hasn't been asked to call yet, so there is nothing to press.
            handler.removeCallbacks(it)
            pendingCall = null
            CallMonitor.endedByUs()
            return
        }
        var sent = CallMonitor.hangUpIntent?.let { send(it) } ?: false
        if (!sent) sent = EzInCallService.instance?.hangUp() ?: false
        if (!sent) {
            ButtonService.instance?.screen?.endCall { ok ->
                if (!ok) CallMonitor.declineIntent?.let { send(it) }
            }
        }
        CallMonitor.endedByUs()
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

    /** Touch screen lock on or off, from the buttons or the setup screen. */
    fun toggleTouchLock() = setTouchLock(!prefs.touchLock)

    fun setTouchLock(on: Boolean) {
        prefs.touchLock = on
        ButtonService.instance?.shield?.update()
        say(if (on) Phrase.TOUCH_LOCKED else Phrase.TOUCH_UNLOCKED)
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

    private var announcementsMade = 0

    /** Says "Video call from Gagan" (plus, the first time, which buttons to press), waits 2 seconds, repeats. */
    private val ringAnnouncer = object : Runnable {
        override fun run() {
            if (CallMonitor.state != CallMonitor.State.RINGING) return
            handler.removeCallbacks(this)
            // Keep the ringtone muted every time, in case WhatsApp restarted it.
            volume.silenceRing()
            val first = announcementsMade == 0
            announcementsMade++
            speaker.say({
                val who = phrase(
                    if (CallMonitor.isVideo) Phrase.INCOMING_VIDEO else Phrase.INCOMING,
                    callerOrSomeone(),
                )
                if (first) who + " " + phrase(Phrase.HELP_RINGING) else who
            }) {
                if (CallMonitor.state == CallMonitor.State.RINGING) {
                    handler.removeCallbacks(this)
                    handler.postDelayed(this, RING_PAUSE_MS)
                }
            }
            // If the voice never reports that it finished, still repeat.
            handler.postDelayed(this, RING_SAFETY_MS)
        }
    }

    private fun stopRingAnnouncements() {
        handler.removeCallbacks(ringAnnouncer)
        volume.restoreRing()
    }

    private fun callerOrSomeone(): String =
        CallMonitor.callerName?.takeIf { it.isNotBlank() } ?: phrase(Phrase.UNKNOWN_CALLER)

    private fun onCallStateChanged(old: CallMonitor.State, new: CallMonitor.State) {
        confirmContact = null
        if (old == CallMonitor.State.IDLE) {
            callFromEz = PhoneMode.wasEzClickJustNow(app)
            if (!callFromEz) volume.saveVolumes()
        }
        handler.post {
            volume.maxAll()
            when (new) {
                CallMonitor.State.RINGING -> {
                    GuardianService.instance?.wakeScreen()
                    frontCamera = true
                    handler.removeCallbacks(ringAnnouncer)
                    // Only the spoken announcement should be heard, not the ringtone.
                    volume.silenceRing()
                    announcementsMade = 0
                    handler.postDelayed(ringAnnouncer, 800)
                }

                CallMonitor.State.IN_CALL -> {
                    stopRingAnnouncements()
                    frontCamera = true
                    if (prefs.autoSpeaker) {
                        for (delay in longArrayOf(1500, 3000, 5000, 8000, 12000)) {
                            handler.postDelayed({
                                if (CallMonitor.state == CallMonitor.State.IN_CALL) {
                                    volume.speakerOn()
                                    EzInCallService.instance?.speakerOn()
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
                    if (!callFromEz) {
                        // The family was using the phone normally: leave them where they were.
                        handler.postDelayed({
                            if (CallMonitor.state == CallMonitor.State.IDLE) volume.restoreSavedVolumes()
                        }, 3000)
                        return@post
                    }
                    // Open EzClick itself (not just "home", which may be another launcher).
                    // Tried twice, in case WhatsApp is still closing its call screen the first time.
                    for (delay in longArrayOf(1500, 4000)) {
                        handler.postDelayed({
                            if (CallMonitor.state == CallMonitor.State.IDLE) {
                                HomeActivity.bringToFront(ButtonService.instance ?: app)
                            }
                        }, delay)
                    }
                }
            }
        }
    }
}

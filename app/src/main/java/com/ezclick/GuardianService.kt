package com.ezclick

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log

/**
 * Runs all the time in the background:
 *  - keeps every volume at maximum while the phone is in EzClick mode (see [PhoneMode]),
 *  - keeps calls on the loudspeaker,
 *  - keeps the screen awake (the volume buttons only reach apps while the screen is on),
 *  - treats a power-button press during a call as "end call", then wakes the screen again,
 *  - double-checks whether a call is going on.
 */
class GuardianService : Service() {

    companion object {
        private const val TAG = "EzGuardian"
        private const val CHANNEL_ID = "guardian"
        private const val NOTIFICATION_ID = 1
        private const val TICK_MS = 1000L

        @Volatile
        var instance: GuardianService? = null
            private set

        fun start(context: Context) {
            try {
                val intent = Intent(context, GuardianService::class.java)
                context.startForegroundService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start guardian: ${e.message}")
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var screenLock: PowerManager.WakeLock? = null
    private var announcedReady = false

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) onScreenOff()
        }
    }

    override fun onCreate() {
        super.onCreate()
        Brain.init(this)
        instance = this
        startInForeground()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, filter)
        }
        Kiosk.apply(this)
        holdScreenOn()
        handler.post(ticker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!announcedReady) {
            announcedReady = true
            handler.postDelayed({
                if (CallMonitor.state == CallMonitor.State.IDLE) {
                    Brain.say(if (ButtonService.instance == null) Phrase.NOT_SET_UP else Phrase.READY)
                }
            }, 4000)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        start(applicationContext)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        try {
            unregisterReceiver(screenReceiver)
        } catch (e: Exception) {
            // Already gone.
        }
        screenLock?.let { if (it.isHeld) it.release() }
        instance = null
        super.onDestroy()
        start(applicationContext)
    }

    private fun tick() {
        Brain.keepVolume()
        CallMonitor.poll()
        Brain.keepSpeakerOn()
        // The touch lock only applies in EzClick mode, which may just have changed.
        ButtonService.instance?.shield?.update()
        if (Brain.prefs.keepScreenOn && screenLock?.isHeld != true) holdScreenOn()
        if (!Brain.prefs.keepScreenOn && screenLock?.isHeld == true) screenLock?.release()
    }

    private fun onScreenOff() {
        Log.i(TAG, "Screen turned off (power button)")
        Brain.onPowerPressed()
        handler.postDelayed({
            wakeScreen()
            if (CallMonitor.state == CallMonitor.State.IDLE) HomeActivity.bringToFront(this)
        }, 400)
    }

    /** Keep the screen on (dim) forever so the volume buttons keep working. */
    @Suppress("DEPRECATION")
    private fun holdScreenOn() {
        if (!Brain.prefs.keepScreenOn) return
        val pm = getSystemService(PowerManager::class.java)
        screenLock?.let { if (it.isHeld) it.release() }
        screenLock = pm.newWakeLock(
            PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "ezclick:screen"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    /** Turn the screen on right now, e.g. when a call starts ringing or after the power button. */
    @Suppress("DEPRECATION")
    fun wakeScreen() {
        try {
            val pm = getSystemService(PowerManager::class.java)
            pm.newWakeLock(
                PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "ezclick:wake"
            ).acquire(5000)
            holdScreenOn()
        } catch (e: Exception) {
            Log.w(TAG, "Wake failed: ${e.message}")
        }
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "EzClick running", NotificationManager.IMPORTANCE_MIN)
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("EzClick is running")
            .setContentText("Volume buttons control WhatsApp calls")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }
}

package com.ezclick

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Starts everything again after the phone restarts or the app is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Brain.init(context)
        GuardianService.start(context)
        Kiosk.apply(context)
        HomeActivity.bringToFront(context)
    }
}

package com.ezclick

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/** Android talks to this when the app becomes device owner (full-phone control). */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Kiosk.apply(context)
    }

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        Kiosk.apply(context)
    }
}

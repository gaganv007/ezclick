package com.ezclick

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.UserManager
import android.provider.Settings
import android.util.Log

/**
 * Full-phone takeover. Works only after the app is made "device owner" from the Mac
 * (see scripts/setup-phone.sh). Then the phone:
 *  - always opens this app as its home screen,
 *  - is locked to this app and WhatsApp (no notification shade, no other apps, no power menu),
 *  - has no lock screen,
 *  - keeps the screen on while charging,
 *  - can't uninstall this app or WhatsApp.
 */
object Kiosk {
    private const val TAG = "EzKiosk"

    private val LOCK_TASK_PACKAGES = arrayOf(
        "com.ezclick",
        "com.whatsapp",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
    )

    private fun dpm(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

    fun admin(context: Context) = ComponentName(context, AdminReceiver::class.java)

    fun isDeviceOwner(context: Context): Boolean =
        dpm(context).isDeviceOwnerApp(context.packageName)

    fun apply(context: Context) {
        if (!isDeviceOwner(context)) return
        val prefs = Prefs(context)
        val dpm = dpm(context)
        val admin = admin(context)

        if (prefs.kioskEnabled) {
            safe("lock task packages") { dpm.setLockTaskPackages(admin, LOCK_TASK_PACKAGES) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                safe("lock task features") {
                    dpm.setLockTaskFeatures(admin, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
                }
            }
            safe("status bar") { dpm.setStatusBarDisabled(admin, true) }
        }
        safe("keyguard") { dpm.setKeyguardDisabled(admin, true) }
        safe("home screen") {
            val filter = IntentFilter(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            dpm.addPersistentPreferredActivity(admin, filter, ComponentName(context, HomeActivity::class.java))
        }

        // Permissions for us and for WhatsApp, so no pop-up ever asks the blind user anything.
        val ours = mutableListOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ours += Manifest.permission.POST_NOTIFICATIONS
        for (p in ours) grant(dpm, admin, context.packageName, p)
        val whatsapp = mutableListOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_PHONE_STATE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) whatsapp += Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) whatsapp += Manifest.permission.BLUETOOTH_CONNECT
        for (p in whatsapp) grant(dpm, admin, WhatsAppCaller.PACKAGE, p)

        safe("stay on while charging") {
            dpm.setGlobalSetting(admin, Settings.Global.STAY_ON_WHILE_PLUGGED_IN, "7")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            safe("screen timeout") {
                dpm.setSystemSetting(admin, Settings.System.SCREEN_OFF_TIMEOUT, "1800000")
            }
        }
        // He can't see the screen, so keep it as dim as possible to save battery.
        safe("brightness mode") { dpm.setSystemSetting(admin, Settings.System.SCREEN_BRIGHTNESS_MODE, "0") }
        safe("brightness") { dpm.setSystemSetting(admin, Settings.System.SCREEN_BRIGHTNESS, "5") }

        safe("uninstall block") { dpm.setUninstallBlocked(admin, context.packageName, true) }
        safe("uninstall block whatsapp") { dpm.setUninstallBlocked(admin, WhatsAppCaller.PACKAGE, true) }
        safe("safe boot") { dpm.addUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT) }
    }

    /** Start locking the phone to this app, if allowed. Called from the home screen. */
    fun enterLockTask(activity: Activity) {
        if (!isDeviceOwner(activity) || !Prefs(activity).kioskEnabled) return
        val dpm = dpm(activity)
        val am = activity.getSystemService(ActivityManager::class.java)
        if (dpm.isLockTaskPermitted(activity.packageName) &&
            am.lockTaskModeState == ActivityManager.LOCK_TASK_MODE_NONE
        ) {
            safe("start lock task") { activity.startLockTask() }
        }
    }

    /** Undo the lock so the family can use the phone normally. App stays device owner. */
    fun release(activity: Activity) {
        Prefs(activity).kioskEnabled = false
        safe("stop lock task") { activity.stopLockTask() }
        if (!isDeviceOwner(activity)) return
        val dpm = dpm(activity)
        val admin = admin(activity)
        safe("lock task packages") { dpm.setLockTaskPackages(admin, emptyArray()) }
        safe("status bar") { dpm.setStatusBarDisabled(admin, false) }
        safe("keyguard") { dpm.setKeyguardDisabled(admin, false) }
        safe("home screen") { dpm.clearPackagePersistentPreferredActivities(admin, activity.packageName) }
        safe("safe boot") { dpm.clearUserRestriction(admin, UserManager.DISALLOW_SAFE_BOOT) }
        safe("uninstall block") { dpm.setUninstallBlocked(admin, activity.packageName, false) }
        safe("uninstall block whatsapp") { dpm.setUninstallBlocked(admin, WhatsAppCaller.PACKAGE, false) }
    }

    /** Remove device owner completely (needed before the app can be uninstalled). */
    @Suppress("DEPRECATION")
    fun removeDeviceOwner(activity: Activity) {
        release(activity)
        safe("clear device owner") { dpm(activity).clearDeviceOwnerApp(activity.packageName) }
    }

    private fun grant(dpm: DevicePolicyManager, admin: ComponentName, pkg: String, permission: String) {
        safe("grant $permission to $pkg") {
            dpm.setPermissionGrantState(
                admin, pkg, permission, DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
            )
        }
    }

    private inline fun safe(what: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "Could not set $what: ${e.message}")
        }
    }
}

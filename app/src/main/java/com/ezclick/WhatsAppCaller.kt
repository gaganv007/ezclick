package com.ezclick

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log

/** Starts WhatsApp voice and video calls without touching the screen. */
object WhatsAppCaller {
    const val PACKAGE = "com.whatsapp"
    private const val TAG = "EzCaller"

    fun isInstalled(context: Context): Boolean {
        val pm = context.packageManager
        return try {
            pm.getApplicationInfo(PACKAGE, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            // Some phones hide package details; a launch intent still proves it is there.
            pm.getLaunchIntentForPackage(PACKAGE) != null
        }
    }

    /**
     * Tries every way we know to start the call, and logs why each one failed.
     * The accessibility service is used to start it when it is running, because Android
     * lets it open apps from the background; the app context may be blocked.
     */
    fun call(context: Context, contact: WaContact, video: Boolean): Boolean {
        val launcher: Context = ButtonService.instance ?: context
        val attempts = buildList {
            if (video) contact.videoDataId?.let { add(it to ContactsRepo.VIDEO_MIME) }
            contact.voiceDataId?.let { add(it to ContactsRepo.VOICE_MIME) }
            if (!video) contact.videoDataId?.let { add(it to ContactsRepo.VIDEO_MIME) }
        }
        if (attempts.isEmpty()) {
            Log.w(TAG, "${contact.name} has no WhatsApp call entry in Contacts")
            return false
        }
        for ((dataId, mime) in attempts) {
            val uri = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataId)
            for (withPackage in listOf(true, false)) {
                val intent = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (withPackage) intent.setPackage(PACKAGE)
                try {
                    launcher.startActivity(intent)
                    Log.i(TAG, "Started WhatsApp call: $uri $mime package=$withPackage")
                    return true
                } catch (e: Exception) {
                    Log.w(TAG, "Call attempt failed: $uri $mime package=$withPackage", e)
                }
            }
        }
        return false
    }
}

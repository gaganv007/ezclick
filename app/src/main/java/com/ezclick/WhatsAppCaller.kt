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

    fun isInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun call(context: Context, contact: WaContact, video: Boolean): Boolean {
        val voiceId = contact.voiceDataId
        val videoId = contact.videoDataId
        val (dataId, mime) = when {
            video && videoId != null -> videoId to ContactsRepo.VIDEO_MIME
            voiceId != null -> voiceId to ContactsRepo.VOICE_MIME
            videoId != null -> videoId to ContactsRepo.VIDEO_MIME
            else -> return false
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, dataId), mime)
            .setPackage(PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w("EzCaller", "WhatsApp call failed", e)
            false
        }
    }
}

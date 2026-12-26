package com.ezclick

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.util.Log

/** One person who can be called on WhatsApp. */
data class WaContact(
    val contactId: Long,
    val name: String,
    val voiceDataId: Long?,
    val videoDataId: Long?,
    val starred: Boolean,
)

/**
 * Reads the people WhatsApp has added to the phone's contacts.
 * WhatsApp stores a "voice call" and a "video call" row for each of its contacts.
 */
object ContactsRepo {
    const val VOICE_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.voip.call"
    const val VIDEO_MIME = "vnd.android.cursor.item/vnd.com.whatsapp.video.call"

    fun load(context: Context, favoritesOnly: Boolean): List<WaContact> {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return emptyList()
        }
        val byContact = LinkedHashMap<Long, WaContact>()
        try {
            context.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf("_id", "contact_id", "mimetype", "display_name", "starred"),
                "mimetype IN (?, ?)",
                arrayOf(VOICE_MIME, VIDEO_MIME),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val dataId = c.getLong(0)
                    val contactId = c.getLong(1)
                    val mime = c.getString(2) ?: continue
                    val name = c.getString(3)?.trim().orEmpty()
                    if (name.isEmpty()) continue
                    val starred = c.getInt(4) == 1
                    val old = byContact[contactId] ?: WaContact(contactId, name, null, null, starred)
                    byContact[contactId] = if (mime == VOICE_MIME) {
                        old.copy(voiceDataId = old.voiceDataId ?: dataId)
                    } else {
                        old.copy(videoDataId = old.videoDataId ?: dataId)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("EzContacts", "Could not read contacts", e)
        }
        var list = byContact.values.toList()
        if (favoritesOnly && list.any { it.starred }) list = list.filter { it.starred }
        return list.sortedWith(
            compareByDescending<WaContact> { it.starred }.thenBy { it.name.lowercase() }
        )
    }
}

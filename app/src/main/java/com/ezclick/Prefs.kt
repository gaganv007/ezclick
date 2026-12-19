package com.ezclick

import android.content.Context

/** Settings the family can change on the setup screen. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("ezclick", Context.MODE_PRIVATE)

    /** Language the phone speaks in: te (Telugu) or en (English). */
    var language: String
        get() = sp.getString("language", "te") ?: "te"
        set(v) = sp.edit().putString("language", v).apply()

    /** Which person in the contact list is chosen right now. */
    var selectedIndex: Int
        get() = sp.getInt("selectedIndex", 0)
        set(v) = sp.edit().putInt("selectedIndex", v).apply()

    /** Only list contacts that are starred (favourites) in the Contacts app. */
    var favoritesOnly: Boolean
        get() = sp.getBoolean("favoritesOnly", false)
        set(v) = sp.edit().putBoolean("favoritesOnly", v).apply()

    /** Pressing the power button ends (or rejects) a call. */
    var powerEndsCall: Boolean
        get() = sp.getBoolean("powerEndsCall", true)
        set(v) = sp.edit().putBoolean("powerEndsCall", v).apply()

    /** Turn on the loudspeaker in every call. */
    var autoSpeaker: Boolean
        get() = sp.getBoolean("autoSpeaker", true)
        set(v) = sp.edit().putBoolean("autoSpeaker", v).apply()

    /** Lock the phone to this app and WhatsApp (needs device owner). */
    var kioskEnabled: Boolean
        get() = sp.getBoolean("kioskEnabled", true)
        set(v) = sp.edit().putBoolean("kioskEnabled", v).apply()

    /** Keep the screen awake all the time so the volume buttons always work. */
    var keepScreenOn: Boolean
        get() = sp.getBoolean("keepScreenOn", true)
        set(v) = sp.edit().putBoolean("keepScreenOn", v).apply()

    /** Off unless the family turns it on in setup. Blocks the touchscreen so stray touches do nothing. Family unlocks it by holding both volume buttons. */
    var touchLock: Boolean
        get() = sp.getBoolean("touchLock", false)
        set(v) = sp.edit().putBoolean("touchLock", v).apply()

    /** How fast the phone talks. 1.0 is normal. */
    var speechRate: Float
        get() = sp.getFloat("speechRate", 0.85f)
        set(v) = sp.edit().putFloat("speechRate", v).apply()
}

package com.ezclick

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Is the phone his (EzClick) or being used normally by the family?
 *
 * It is his while EzClick is the default home app, or while the EzClick screen is open
 * (for example right after a restart). Otherwise another home app, such as Motorola's, is in
 * use: the volume buttons then change the volume as on any phone and nothing is forced to max.
 */
object PhoneMode {
    /** WhatsApp's screen may already cover ours when we hear about a call, so look back a little. */
    private const val JUST_LEFT_MS = 5000L

    fun isEzClick(context: Context): Boolean =
        HomeActivity.isVisible || isDefaultHome(context)

    /** Like [isEzClick], also true when the EzClick screen was covered only a moment ago. */
    fun wasEzClickJustNow(context: Context): Boolean =
        isEzClick(context) || HomeActivity.millisSinceHidden() < JUST_LEFT_MS

    private fun isDefaultHome(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        }
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName == context.packageName
    }
}

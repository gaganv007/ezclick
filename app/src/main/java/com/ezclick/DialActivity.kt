package com.ezclick

import android.app.Activity
import android.os.Bundle

/**
 * Android only lets an app be the "calling app" if it can open a dial pad. This phone has
 * no SIM and grandfather can't use a dial pad, so this just shows the EzClick home screen.
 */
class DialActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        HomeActivity.bringToFront(this)
        finish()
    }
}

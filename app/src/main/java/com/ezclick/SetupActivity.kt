package com.ezclick

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView

/** Setup screen for the family. Grandfather never sees this. */
class SetupActivity : Activity() {

    private lateinit var statusView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 40, 40, 80)
            setBackgroundColor(Color.BLACK)
        }

        column.addView(header("EzClick setup"))
        statusView = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 8, 0, 24)
        }
        column.addView(statusView)

        column.addView(header("1. Switch things on"))
        column.addView(button("Allow contacts and calls") {
            val perms = mutableListOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.ANSWER_PHONE_CALLS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms += Manifest.permission.POST_NOTIFICATIONS
            requestPermissions(perms.toTypedArray(), 1)
        })
        column.addView(button("Make EzClick the phone's calling app (needed to answer)") { askDialerRole() })
        column.addView(button("Turn on \"EzClick buttons\" (Accessibility)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        column.addView(button("Turn on \"EzClick call watcher\" (Notification access)") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })
        column.addView(button("Choose the home app (EzClick, or Motorola for normal use)") {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        })
        column.addView(button("Never stop EzClick (battery)") { askBatteryExemption() })

        column.addView(header("2. Language he understands"))
        val group = RadioGroup(this)
        for ((code, label) in Phrases.LANGUAGES) {
            group.addView(RadioButton(this).apply {
                text = label
                textSize = 18f
                setTextColor(Color.WHITE)
                id = code.hashCode() and 0x7fffffff
                isChecked = Brain.prefs.language == code
                setOnClickListener {
                    Brain.setLanguage(code)
                    Brain.say(Phrase.READY)
                    refresh()
                }
            })
        }
        column.addView(group)

        column.addView(header("3. Options"))
        column.addView(check("Power button ends calls", Brain.prefs.powerEndsCall) { Brain.prefs.powerEndsCall = it })
        column.addView(check("Loudspeaker on in every call", Brain.prefs.autoSpeaker) { Brain.prefs.autoSpeaker = it })
        column.addView(check("Only starred (favourite) contacts", Brain.prefs.favoritesOnly) {
            Brain.prefs.favoritesOnly = it
            Brain.reloadContacts()
            refresh()
        })
        column.addView(check("Keep screen on all the time (needed for buttons)", Brain.prefs.keepScreenOn) {
            Brain.prefs.keepScreenOn = it
        })
        column.addView(check("Lock the touch screen (hold both volume buttons 3 seconds to change)", Brain.prefs.touchLock) {
            Brain.setTouchLock(it)
        })
        column.addView(check("Slow voice", Brain.prefs.speechRate < 0.95f) {
            Brain.prefs.speechRate = if (it) 0.85f else 1.0f
            Brain.speaker.setRate(Brain.prefs.speechRate)
        })

        column.addView(header("4. Test"))
        column.addView(button("Reload WhatsApp contacts") {
            Brain.reloadContacts()
            refresh()
        })
        column.addView(button("Say the button help") { Brain.say(Phrase.HELP_IDLE) })
        column.addView(button("Say the time") { Brain.sayTime() })
        column.addView(button("Voice call the chosen person (${Brain.currentContact()?.name ?: "nobody"})") {
            Brain.startCall(video = false)
        })

        column.addView(header("5. Full phone lock (kiosk)"))
        column.addView(button("Lock phone to EzClick + WhatsApp") {
            Brain.prefs.kioskEnabled = true
            Kiosk.apply(this)
            goHome()
        })
        column.addView(button("Unlock phone for family use") {
            Kiosk.release(this)
            refresh()
        })
        column.addView(button("Remove full control (before uninstalling)") {
            Kiosk.removeDeviceOwner(this)
            refresh()
        })

        column.addView(header(""))
        column.addView(button("Done - back to home screen") { goHome() })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Brain.reloadContacts()
        refresh()
    }

    private fun refresh() {
        val pm = getSystemService(PowerManager::class.java)
        val lines = listOf(
            "Contacts allowed" to (checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED),
            "Calls allowed (needed for WhatsApp)" to (checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED),
            "Calling app (needed to answer with buttons)" to isDialer(),
            "Buttons (accessibility) on" to (ButtonService.instance != null),
            "Call watcher (notification access) on" to (CallNotificationListener.instance != null),
            "Battery: never stopped" to pm.isIgnoringBatteryOptimizations(packageName),
            "WhatsApp installed" to WhatsAppCaller.isInstalled(this),
            "Voice for chosen language installed" to Brain.speaker.languageOk,
            "Full phone control (device owner)" to Kiosk.isDeviceOwner(this),
        )
        val text = StringBuilder()
        for ((label, ok) in lines) text.append(if (ok) "✅ " else "❌ ").append(label).append('\n')
        text.append("\nWhatsApp contacts found: ${Brain.contactCount()}")
        if (!Brain.speaker.languageOk) {
            text.append("\n\nThe voice for this language is missing. Open Settings > System > Languages > Text-to-speech > Google > Install voice data.")
        }
        statusView.text = text
    }

    private fun isDialer(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val rm = getSystemService(android.app.role.RoleManager::class.java)
        return rm.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER)
    }

    private fun askDialerRole() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val rm = getSystemService(android.app.role.RoleManager::class.java)
        startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER), 2)
    }

    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        try {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
            )
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun goHome() {
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun header(t: String) = TextView(this).apply {
        text = t
        textSize = 22f
        setTextColor(Color.parseColor("#25D366"))
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, 32, 0, 12)
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 16f
        setOnClickListener { onClick() }
    }

    private fun check(label: String, initial: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
        text = label
        textSize = 16f
        setTextColor(Color.WHITE)
        isChecked = initial
        setOnCheckedChangeListener { _, checked -> onChange(checked) }
    }
}

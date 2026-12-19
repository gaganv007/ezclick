# EzClick: a button-only WhatsApp phone

EzClick turns an Android phone (built for a Moto G) into a phone a blind person can use
with only the **volume up**, **volume down** and **power** buttons. It makes, answers and
ends **WhatsApp** voice and video calls, switches the front and back camera, keeps every
volume at maximum, and talks out loud in Telugu (or English).

No SIM card is needed. Everything goes through WhatsApp over Wi-Fi.

## The buttons

"Top" is volume up, "bottom" is volume down. "Hold" means press for about one second.

| When | Button | What happens |
|---|---|---|
| No call | Top | Next person (the phone says the name) |
| No call | Bottom | Previous person |
| No call | Hold top | **Video call** that person |
| No call | Hold bottom | **Voice call** that person |
| No call | Power | **Say the time** |
| Call ringing | Top | **Answer** |
| Call ringing | Bottom | Say again who is calling |
| Call ringing | Hold bottom, or Power | Reject |
| In a call | Top | **Switch front / back camera** (the phone says which) |
| In a call | Hold top | Camera on / off |
| In a call | Bottom | Say who he is talking to |
| In a call | Hold bottom, or Power | **End the call** |
| Any time | Both together | Speak the help for that moment |
| Any time | Hold both for 5 seconds | **Family only:** unlock the touchscreen for 5 minutes (do it again to lock) |

Every press beeps, so he knows it was felt. While a call rings, the phone keeps saying
who is calling. All volumes are forced to maximum all the time, and the loudspeaker is
turned on in every call.

## Touchscreen lock

The touchscreen is switched off by an invisible layer, so stray touches can't open apps or end
calls. The buttons still work. To change anything, hold both volume buttons for 5 seconds: the
phone says the screen is unlocked for 5 minutes. Then tap the top-left corner 7 times for the
setup screen. Leaving the setup screen locks it again. The lock can be turned off on the setup screen.

## How it works

* `ButtonService` is an accessibility service. It is the only way an app can catch the
  volume buttons everywhere, also during a WhatsApp call. It also presses buttons inside
  WhatsApp's call screen (switch camera, speaker, end call).
* `CallNotificationListener` reads WhatsApp's call notification. Its Answer, Decline and
  Hang up buttons are pressed directly, so the screen does not need to be touched.
* `GuardianService` runs forever. It keeps volume at max, keeps the screen awake (Android
  only sends volume buttons to apps while the screen is on), and treats a power press during
  a call as "end call", then wakes the screen again.
* `WhatsAppCaller` starts calls the same way the Contacts app does, using WhatsApp's own
  contact entries.
* `Kiosk` (optional, needs "device owner") locks the phone to EzClick and WhatsApp, removes
  the lock screen, hides the notification shade and power menu, and blocks uninstalling.

## Get the app

Every push to GitHub builds the app. Download `ezclick.apk` from the
[latest release](../../releases/tag/latest), or from the build's Artifacts on the Actions tab.

## Set up the phone (about 15 minutes)

**On the phone first**

1. Connect to Wi-Fi, install WhatsApp and register it with his number.
2. Add the family to the phone's Contacts app (Google Contacts). Save the names the way he
   should hear them, for example "Beta Gagan". Star the people he calls most: starred people
   come first in the list.
3. Open WhatsApp once so it picks up the contacts. In WhatsApp, allow camera, microphone,
   contacts and notifications. Leave WhatsApp call notifications on.
4. Turn on USB debugging: Settings > About phone > tap **Build number** 7 times. Then
   Settings > System > Developer options > **USB debugging** on.
5. Keep the phone's own language as English. That keeps WhatsApp's button names predictable.
   EzClick speaks Telugu (or English, chosen on its setup screen), whatever the phone's language is.
6. Install the Telugu voice: Settings > System > Languages > Text-to-speech output >
   Google (gear) > Install voice data > Telugu.

**On the Mac**

```bash
brew install --cask android-platform-tools   # adb
git clone https://github.com/gaganv007/ezclick && cd ezclick
./scripts/setup-phone.sh
```

Plug in the phone, tap **Allow** on the phone when it asks about USB debugging.
The script installs the app, switches on the button service and call watcher, stops
Android from ever closing it, and makes it the home screen. Then the setup screen opens:
every line should show a green tick. Tap **Done**.

**Full phone lock (recommended once everything works)**

```bash
./scripts/setup-phone.sh --owner
```

Android only allows this when the phone has no accounts. If it refuses, remove the Google
account and the WhatsApp entry under Settings > Passwords & accounts, run it again, then add
the Google account back. After this the phone only ever shows EzClick and WhatsApp.

**To get into the setup screen later:** hold both volume buttons for 5 seconds to unlock the touchscreen, then tap the top-left corner of the screen 7 times quickly.
"Unlock phone for family use" there turns the lock off.

## Updating

Push to GitHub, wait for the "Build APK" action to finish, plug the phone in and run
`./scripts/setup-phone.sh` again. Settings are kept.

## Good to know

* **Keep it charging when possible.** The screen stays on (very dim) all the time, because
  Android ignores the volume buttons while the screen is off. Expect about a day on battery.
* If he presses power by mistake, the screen comes straight back on. During a call, power ends
  the call (this can be turned off on the setup screen).
* WhatsApp updates sometimes rename buttons. Answering, rejecting and ending calls use
  WhatsApp's notification and are the most reliable. Camera switching presses WhatsApp's
  on-screen button; if a WhatsApp update breaks it, the names to look for are in
  `WhatsAppScreen.kt`.
* The signing key `app/ezclick-debug.keystore` is kept in the repo on purpose, so every build
  can update the app that is already on the phone.

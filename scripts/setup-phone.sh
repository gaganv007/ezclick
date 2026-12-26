#!/usr/bin/env bash
# Sets up the Moto G for grandfather. Run on the Mac with the phone plugged in by USB.
#
#   ./scripts/setup-phone.sh                 install the newest app from GitHub and switch everything on
#   ./scripts/setup-phone.sh path/to.apk     same, with an APK file you already have
#   ./scripts/setup-phone.sh --owner         also give the app full control of the phone (kiosk)
#   ./scripts/setup-phone.sh --unlock        remove full control so the phone works normally again
#
# Before the first run, on the phone: Settings > About phone > tap "Build number" 7 times,
# then Settings > System > Developer options > turn on "USB debugging". Plug in and tap "Allow".

set -euo pipefail

PKG="com.ezclick"
REPO="gaganv007/ezclick"
A11Y="$PKG/$PKG.ButtonService"
LISTENER="$PKG/$PKG.CallNotificationListener"
ADMIN="$PKG/.AdminReceiver"

OWNER=0
UNLOCK=0
APK=""
for arg in "$@"; do
  case "$arg" in
    --owner) OWNER=1 ;;
    --unlock) UNLOCK=1 ;;
    *) APK="$arg" ;;
  esac
done

say() { printf '\n\033[1;32m==> %s\033[0m\n' "$*"; }
warn() { printf '\033[1;33m%s\033[0m\n' "$*"; }

if ! command -v adb >/dev/null 2>&1; then
  echo "adb is missing. Install it with:  brew install --cask android-platform-tools"
  exit 1
fi

say "Waiting for the phone (unlock it and tap 'Allow' if asked)"
adb wait-for-device
adb devices -l

if [ "$UNLOCK" = 1 ]; then
  say "Removing full control"
  adb shell am start -n "$PKG/.SetupActivity" >/dev/null
  adb shell dpm remove-active-admin "$ADMIN" || warn "Use 'Remove full control' on the EzClick setup screen instead."
  exit 0
fi

if [ -z "$APK" ]; then
  say "Downloading the newest app from GitHub"
  TMP="$(mktemp -d)"
  curl -fL --progress-bar -o "$TMP/ezclick.apk" \
    "https://github.com/$REPO/releases/download/latest/ezclick.apk" ||
    gh release download latest -R "$REPO" -p ezclick.apk -D "$TMP" --clobber
  APK="$TMP/ezclick.apk"
fi

say "Installing EzClick"
adb install -r -g "$APK"

say "Giving permissions"
adb shell pm grant "$PKG" android.permission.READ_CONTACTS || true
adb shell pm grant "$PKG" android.permission.CALL_PHONE || true
adb shell pm grant "$PKG" android.permission.ANSWER_PHONE_CALLS || true
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb shell appops set "$PKG" ACCESS_RESTRICTED_SETTINGS allow 2>/dev/null || true

say "Switching on the button service (accessibility)"
CURRENT="$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')"
if [ -z "$CURRENT" ] || [ "$CURRENT" = "null" ]; then
  NEW="$A11Y"
elif printf '%s' "$CURRENT" | grep -q "$A11Y"; then
  NEW="$CURRENT"
else
  NEW="$CURRENT:$A11Y"
fi
adb shell settings put secure enabled_accessibility_services "$NEW"
adb shell settings put secure accessibility_enabled 1

say "Making EzClick the calling app (so a volume button can answer WhatsApp calls)"
adb shell cmd role add-role-holder android.app.role.DIALER "$PKG" 0 || warn "Use 'Make EzClick the phone's calling app' on the setup screen."

say "Switching on the call watcher (notification access)"
adb shell cmd notification allow_listener "$LISTENER"

say "Never let Android stop EzClick or WhatsApp"
adb shell dumpsys deviceidle whitelist +"$PKG" >/dev/null
adb shell dumpsys deviceidle whitelist +com.whatsapp >/dev/null 2>&1 || true
adb shell cmd appops set "$PKG" RUN_IN_BACKGROUND allow || true
adb shell cmd appops set "$PKG" RUN_ANY_IN_BACKGROUND allow || true
adb shell cmd appops set com.whatsapp RUN_ANY_IN_BACKGROUND allow 2>/dev/null || true

say "Making EzClick the home screen"
adb shell cmd package set-home-activity "$PKG/.HomeActivity" || true

say "Turning off phone gestures that could confuse him"
adb shell settings put secure camera_double_tap_power_gesture_disabled 1 || true
adb shell settings put global stay_on_while_plugged_in 7 || true
# On-screen back/home buttons instead of swipes: the touch lock can cover buttons, but not swipes.
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton || true
# The screen must never sleep: a sleeping screen looks like a power press and would end calls.
adb shell settings put system screen_off_timeout 2147483647 || true
adb shell settings put secure adaptive_sleep 0 || true

if [ "$OWNER" = 1 ]; then
  say "Giving EzClick full control of the phone (device owner)"
  if ! adb shell dpm set-device-owner "$ADMIN"; then
    warn "Android refused. This only works when the phone has NO accounts on it."
    warn "On the phone: Settings > Passwords & accounts > remove the Google account AND the WhatsApp account,"
    warn "then run this script again with --owner. You can add the Google account back afterwards."
    warn "(WhatsApp itself keeps working; its account entry comes back on its own.)"
    exit 1
  fi
fi

say "Opening EzClick"
adb shell am force-stop "$PKG" || true
adb shell am start -n "$PKG/.HomeActivity" >/dev/null
sleep 2
adb shell am start -n "$PKG/.SetupActivity" >/dev/null

say "Done. Check the setup screen on the phone: every line should have a green tick."
echo "Then tap 'Done'."

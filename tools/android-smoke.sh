#!/usr/bin/env bash
# Installs an APK on a running emulator, starts it the way a person does and checks that it comes up: the first screen offers "Find my devices"
# (it is only drawn once Bootstrap has finished), tapping that makes Android 17 ask for the local network permission (the script says no),
# nothing crashes or stops responding, and afterwards the same process is still running with Patchbay in front. With a debug APK it also
# reads the session log: "ready", the Android Keystore protecting the key, the agreed file name, no errors. Then it uninstalls the app.
#
#   tools/android-smoke.sh <APK> [output folder]              a debug APK
#   RELEASE=1 tools/android-smoke.sh <APK> [output folder]    a minified release APK (its log can't be read, so only what is on screen counts)
#
# CI runs both on an AOSP system image, which has no Google services, like a phone without Play. It refuses to run if Patchbay is already
# installed on the device, so it can't touch real data. The adb to use can be set with ADB (tests use a stand-in).
set -u
APK="${1:?usage: android-smoke.sh <APK> [output folder]}"
OUT="${2:-android-smoke-out}"
ADB="${ADB:-adb}"
RELEASE="${RELEASE:-0}"
PKG=dev.patchbay
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
failures=0
fail() { echo "FAIL: $*"; failures=$((failures + 1)); }
pass() { echo "PASS: $*"; }
sh_() { "$ADB" shell "$@" 2>/dev/null | tr -d '\r'; }
app_() { "$ADB" exec-out run-as "$PKG" "$@" 2>/dev/null; }

"$ADB" wait-for-device
if sh_ pm list packages "$PKG" | grep -qx "package:$PKG"; then
  echo "android-smoke: $PKG is already installed on this device; refusing to touch someone's data"; exit 2
fi

# 1. It installs.
if "$ADB" install "$APK" > "$OUT/install.txt" 2>&1; then pass "installed $(basename "$APK")"
else fail "install failed: $(tail -1 "$OUT/install.txt")"; echo "android smoke test: 1 check(s) failed"; exit 1; fi

# 2. It starts, from the activity a home screen would open.
ACTIVITY="$(sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$PKG" | tail -1)"
if [[ "$ACTIVITY" == "$PKG/"* ]]; then pass "launcher activity: $ACTIVITY"; else fail "no launcher activity found (got '$ACTIVITY')"; ACTIVITY="$PKG/.android.MainActivity"; fi
"$ADB" logcat -c > /dev/null 2>&1
sh_ am start -W -n "$ACTIVITY" > "$OUT/start.txt"
if grep -q "^Status: ok" "$OUT/start.txt"; then pass "started $ACTIVITY ($(grep -E '^(LaunchState|TotalTime):' "$OUT/start.txt" | tr '\n' ' ' | sed 's/ *$//'))"
else fail "the activity did not start:"; sed 's/^/    /' "$OUT/start.txt" | head -10; fi

# 3. The first screen is drawn. Finds a button by its text and taps the middle of it.
where() { # prints "x y" for the text $1, or nothing
  sh_ uiautomator dump /sdcard/pb-smoke.xml > /dev/null; sh_ cat /sdcard/pb-smoke.xml > "$OUT/screen.xml"
  tr '>' '\n' < "$OUT/screen.xml" | grep -F "text=\"$1\"" | head -1 | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'
}
FIND="Find my devices"
at=""
for _ in $(seq 1 30); do at="$(where "$FIND")"; [ -n "$at" ] && break; sleep 2; done
if [ -n "$at" ]; then pass "the first screen offers \"$FIND\""; else fail "the first screen never offered \"$FIND\" (screen.xml)"; fi
pid="$(sh_ pidof "$PKG")"

if [ "$RELEASE" != 1 ]; then
  log_name() { app_ ls files/logs | tr -d '\r' | grep -E '^patchbay_android_[0-9]{8}-[0-9]{6}\.log$' | head -1; }
  read_log() { local n; n="$(log_name)"; [ -n "$n" ] && app_ cat "files/logs/$n" > "$OUT/session.log"; }
  ready=0
  for _ in $(seq 1 30); do
    if read_log && grep -q " boot *: ready:" "$OUT/session.log"; then ready=1; break; fi
    sleep 1
  done
  if [ "$ready" = 1 ]; then pass "bootstrap finished: $(grep -h ' boot *: ready:' "$OUT/session.log" | head -1 | sed 's/^[^ ]* *//')"
  else fail "bootstrap did not finish (files/logs holds: $(app_ ls files/logs | tr -d '\r' | tr '\n' ' '))"; fi
  start_line="$(grep -h " boot *: patchbay " "$OUT/session.log" 2>/dev/null | head -1)"
  [ -n "$start_line" ] && echo "INFO: $(sed 's/^[^ ]* *//' <<< "$start_line")"
  if grep -q "keystore=android-keystore" <<< "$start_line" && ! grep -q "NOT OS-protected" <<< "$start_line"; then pass "the database key is wrapped by the Android Keystore"
  else fail "the database key is not wrapped by the Android Keystore"; fi
fi

# 4. Android asks for the local network permission when the person looks for devices, and not before. Say no (Back): Patchbay must still be there.
front_() { sh_ dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
asking() { front_ | grep -qE "permissioncontroller/[^ ]*GrantPermissionsActivity"; }
sdk="$(sh_ getprop ro.build.version.sdk)"
if asking; then fail "Android asked for a permission before anything was tapped"; "$ADB" shell input keyevent KEYCODE_BACK; sleep 3; fi
if [ -n "$at" ]; then
  # shellcheck disable=SC2086
  "$ADB" shell input tap $at
  asked=0; for _ in $(seq 1 10); do sleep 1; if asking; then asked=1; break; fi; [ "${sdk:-0}" -lt 37 ] && break; done
  if [ "$asked" = 1 ]; then "$ADB" shell input keyevent KEYCODE_BACK; sleep 3; fi
  if [ "${sdk:-0}" -ge 37 ]; then
    if [ "$asked" = 1 ]; then pass "API $sdk: tapping it asks for the local network permission; answered no"; else fail "API $sdk: tapping it did not ask for the local network permission"; fi
  elif [ "$asked" = 1 ]; then fail "API ${sdk:-?}: Android asked for a permission this version doesn't have"; fi
fi
# 5. The widget is on offer, and the Quick Settings tile can be added and tapped without bringing the app down (nothing is set up yet, so it says so).
if sh_ dumpsys appwidget | grep -q "$PKG/.*ShortcutWidget"; then pass "the home screen widget is offered"; else fail "Android doesn't list the home screen widget"; fi
TILE="$PKG/dev.patchbay.android.ShortcutTile"
sh_ cmd statusbar add-tile "$TILE" > /dev/null; sleep 2; sh_ cmd statusbar click-tile "$TILE" > /dev/null; sleep 2; sh_ cmd statusbar collapse > /dev/null
sleep 8
# Leaving and joining Wi-Fi: Patchbay notices both (its log says so; the release build's log can't be read from here).
if [ "$RELEASE" != 1 ]; then
  heard() { # waits up to $2 seconds until the log's last word on the network is $1
    for _ in $(seq 1 "$2"); do
      read_log; grep -h " home *: .*on a local network" "$OUT/session.log" 2>/dev/null | tail -1 | grep -q "$1" && return 0; sleep 1
    done; return 1
  }
  sh_ svc wifi disable > /dev/null
  if heard "not on a local network" 20; then pass "it notices that Wi-Fi is gone"; else fail "it did not notice that Wi-Fi was switched off"; fi
  sh_ svc wifi enable > /dev/null
  if heard "back on a local network" 60; then pass "it notices that Wi-Fi is back"; else fail "it did not notice that Wi-Fi came back"; fi
fi
pid_after="$(sh_ pidof "$PKG")"
if [ -n "$pid" ] && [ "$pid" = "$pid_after" ]; then pass "still running afterwards (same process)"
else fail "the process did not stay up (before: '${pid:-none}', after: '${pid_after:-none}')"; fi
front_ > "$OUT/front.txt"
if grep -q " $PKG/" "$OUT/front.txt"; then pass "Patchbay is the app in front"
else fail "Patchbay is not in front: $(sed 's/^ *//' "$OUT/front.txt")"; fi

# 6. Nothing crashed or stopped responding, and the log has no errors.
"$ADB" logcat -d -b crash > "$OUT/logcat-crash.txt" 2>/dev/null
"$ADB" logcat -d -b main -b system > "$OUT/logcat.txt" 2>/dev/null
# Only reports that name Patchbay's process count: other apps on the emulator may crash on their own.
if grep -q "Process: $PKG, PID" "$OUT/logcat-crash.txt" || grep -qE "ANR in $PKG( |$)|Process: $PKG, PID" "$OUT/logcat.txt"; then
  fail "a crash or a not-responding report for $PKG is in logcat (logcat-crash.txt, logcat.txt)"
else
  pass "no crash or not-responding report in logcat"
fi
if [ "$RELEASE" != 1 ]; then
  read_log
  if grep -E "^[0-9TZ:.+-]+ +ERROR " "$OUT/session.log" > "$OUT/errors.txt" 2>/dev/null && [ -s "$OUT/errors.txt" ]; then
    fail "the log has errors:"; sed 's/^/    /' "$OUT/errors.txt" | head -20
  else
    pass "no errors in the log"
  fi
  grep -E "^[0-9TZ:.+-]+ +WARN " "$OUT/session.log" 2>/dev/null | head -10 | sed 's/^/NOTE (warning): /'
fi

# 7. Remove it again.
"$ADB" uninstall "$PKG" > /dev/null 2>&1

if [ "$failures" -gt 0 ]; then echo "android smoke test: $failures check(s) failed"; exit 1; fi
echo "android smoke test: OK"

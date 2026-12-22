#!/usr/bin/env bash
# Installs the debug APK on a running emulator, starts it the way a person does and checks that it comes up: Bootstrap finishes and logs
# "ready" with the Android Keystore protecting the database key, the session log has the agreed name and no errors, on API 37+ Android
# asks for the local network permission (the script says no), nothing crashes or stops responding, and afterwards the same process is
# still running with Patchbay in front. Then it uninstalls the app.
#
#   tools/android-smoke.sh <debug APK> [output folder]
#
# CI runs it on an AOSP system image, which has no Google services, like a phone without Play. It needs a debuggable APK: the session
# log is in the app's private files and is read with `run-as`. It refuses to run if Patchbay is already installed on the device, so it
# can't touch real data. The adb to use can be set with ADB (tests use a stand-in).
set -u
APK="${1:?usage: android-smoke.sh <debug APK> [output folder]}"
OUT="${2:-android-smoke-out}"
ADB="${ADB:-adb}"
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

# 3. Bootstrap finishes, with the session log named as agreed and the key protected by the OS.
log_name() { app_ ls files/logs | tr -d '\r' | grep -E '^patchbay_android_[0-9]{8}-[0-9]{6}\.log$' | head -1; }
read_log() { local n; n="$(log_name)"; [ -n "$n" ] && app_ cat "files/logs/$n" > "$OUT/session.log"; }
ready=0
for _ in $(seq 1 120); do
  if read_log && grep -q " boot *: ready:" "$OUT/session.log"; then ready=1; break; fi
  sleep 1
done
if [ "$ready" = 1 ]; then pass "bootstrap finished: $(grep -h ' boot *: ready:' "$OUT/session.log" | head -1 | sed 's/^[^ ]* *//')"
else fail "bootstrap did not finish (files/logs holds: $(app_ ls files/logs | tr -d '\r' | tr '\n' ' '))"; fi
start_line="$(grep -h " boot *: patchbay " "$OUT/session.log" 2>/dev/null | head -1)"
[ -n "$start_line" ] && echo "INFO: $(sed 's/^[^ ]* *//' <<< "$start_line")"
if grep -q "keystore=android-keystore" <<< "$start_line" && ! grep -q "NOT OS-protected" <<< "$start_line"; then pass "the database key is wrapped by the Android Keystore"
else fail "the database key is not wrapped by the Android Keystore"; fi

# 4. On API 37 and later, the first thing on screen is Android asking for the local network ("Nearby devices") permission, without which
#    Patchbay can't reach anything on the LAN. Answer it the way someone who says no would (Back). Then Patchbay itself must be in front,
#    and still the same process.
pid="$(sh_ pidof "$PKG")"
sleep 15
sdk="$(sh_ getprop ro.build.version.sdk)"
front_() { sh_ dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1; }
asked=0
for _ in 1 2 3; do
  if front_ | grep -qE "permissioncontroller/[^ ]*GrantPermissionsActivity"; then asked=$((asked + 1)); "$ADB" shell input keyevent KEYCODE_BACK; sleep 3
  else break; fi
done
perm="$(sh_ dumpsys package "$PKG" | grep -m1 "android.permission.ACCESS_LOCAL_NETWORK: granted=" | sed 's/^ *//; s/,.*//')"
if [ "${sdk:-0}" -ge 37 ]; then
  if [ "$asked" -ge 1 ] && [ "$perm" = "android.permission.ACCESS_LOCAL_NETWORK: granted=false" ]; then pass "API $sdk: Android asked for the local network permission at first start; answered no"
  else fail "API $sdk: expected Android to ask for the local network permission at first start (asked $asked time(s); ${perm:-not requested})"; fi
elif [ "$asked" -ge 1 ]; then echo "NOTE: API ${sdk:-?}: Android asked for a permission $asked time(s); answered no"; fi
pid_after="$(sh_ pidof "$PKG")"
if [ -n "$pid" ] && [ "$pid" = "$pid_after" ]; then pass "still running after 15 seconds and the answer (same process)"
else fail "the process did not stay up (before: '${pid:-none}', after: '${pid_after:-none}')"; fi
front_ > "$OUT/front.txt"
if grep -q " $PKG/" "$OUT/front.txt"; then pass "Patchbay is the app in front"
else fail "Patchbay is not in front: $(sed 's/^ *//' "$OUT/front.txt")"; fi

# 5. Nothing crashed or stopped responding, and the log has no errors.
"$ADB" logcat -d -b crash > "$OUT/logcat-crash.txt" 2>/dev/null
"$ADB" logcat -d -b main -b system > "$OUT/logcat.txt" 2>/dev/null
# Only reports that name Patchbay's process count: other apps on the emulator may crash on their own.
if grep -q "Process: $PKG, PID" "$OUT/logcat-crash.txt" || grep -qE "ANR in $PKG( |$)|Process: $PKG, PID" "$OUT/logcat.txt"; then
  fail "a crash or a not-responding report for $PKG is in logcat (logcat-crash.txt, logcat.txt)"
else
  pass "no crash or not-responding report in logcat"
fi
read_log
if grep -E "^[0-9TZ:.+-]+ +ERROR " "$OUT/session.log" > "$OUT/errors.txt" 2>/dev/null && [ -s "$OUT/errors.txt" ]; then
  fail "the log has errors:"; sed 's/^/    /' "$OUT/errors.txt" | head -20
else
  pass "no errors in the log"
fi
grep -E "^[0-9TZ:.+-]+ +WARN " "$OUT/session.log" 2>/dev/null | head -10 | sed 's/^/NOTE (warning): /'

# 6. Remove it again.
"$ADB" uninstall "$PKG" > /dev/null 2>&1

if [ "$failures" -gt 0 ]; then echo "android smoke test: $failures check(s) failed"; exit 1; fi
echo "android smoke test: OK"

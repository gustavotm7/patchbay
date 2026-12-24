#!/usr/bin/env bash
# The way from one test build to the next, on a running emulator: save a backup to a file, uninstall, install again, restore it from the first
# screen and let Patchbay start itself again. Uses Android's own file window, so it checks what no other test can.
#
#   tools/android-backup-smoke.sh <debug APK> [output folder]
#
# Refuses to run if Patchbay is already installed, like tools/android-smoke.sh, and uninstalls it at the end.
set -u
APK="${1:?usage: android-backup-smoke.sh <APK> [output folder]}"
OUT="${2:-android-backup-smoke-out}"
ADB="${ADB:-adb}"
PKG=dev.patchbay
WORDS=smoke-test-passphrase
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
sh_() { "$ADB" shell "$@" 2>/dev/null | tr -d '\r'; }
pass() { echo "PASS: $*"; }
die() {
  echo "FAIL: $*"; echo "NOTE on screen: $(tr '>' '\n' < "$OUT/screen.xml" 2>/dev/null | grep -oE '(text|content-desc)="[^"]+"' | cut -d'"' -f2 | sort -u | head -40 | paste -sd'|')"
  "$ADB" exec-out screencap -p > "$OUT/failed.png" 2>/dev/null; "$ADB" logcat -d > "$OUT/logcat.txt" 2>/dev/null
  "$ADB" uninstall "$PKG" > /dev/null 2>&1; echo "android backup smoke test: failed"; exit 1
}

# The middle of the first element whose text or description is $1 (upper or lower case), or begins with it when it ends in "*"; or nothing.
# "field:" in front looks at descriptions only: a field's label says the same words, and tapping that does nothing.
where() {
  local w="${1#field:}" end='"' t also; t="${w%\*}"; [ "$t" != "$w" ] && end=""
  also=(-e " text=\"$t$end"); [ "$w" != "$1" ] && also=()
  sh_ uiautomator dump /sdcard/pb-smoke.xml > /dev/null; sh_ cat /sdcard/pb-smoke.xml > "$OUT/screen.xml"
  tr '>' '\n' < "$OUT/screen.xml" | sed "s/&apos;/'/g; s/&#39;/'/g" | grep -iF "${also[@]}" -e " content-desc=\"$t$end" | head -1 \
    | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' | awk '{print int(($1+$3)/2), int(($2+$4)/2)}'
}
see() { for _ in $(seq 1 "${2:-20}"); do at="$(where "$1")"; [ -n "$at" ] && return 0; sleep 1; done; return 1; }
press() { # shellcheck disable=SC2086
  "$ADB" shell input tap $at; sleep 2; }
tap() { see "$1" "${2:-20}" || die "never saw \"$1\""; press; }
# For Patchbay's own pages: what is scrolled out of sight isn't in the dump.
scroll_tap() {
  for _ in $(seq 1 10); do
    see "$1" 1 && { press; return; }
    "$ADB" shell input swipe $((W / 2)) $((H * 65 / 100)) $((W / 2)) $((H * 35 / 100)) 400; sleep 1
  done
  die "never saw \"$1\", scrolling down"
}
type_into() { # the field described as $1
  scroll_tap "field:$1"; "$ADB" shell input text "$2"; sleep 1
  if sh_ dumpsys input_method | grep -q "mInputShown=true"; then "$ADB" shell input keyevent KEYCODE_BACK; sleep 1; fi
}
start() { sh_ am start -W -n "$PKG/.android.MainActivity" > "$OUT/start.txt"; see "Find my devices" 60 || die "the first screen never came"; }

"$ADB" wait-for-device
if sh_ pm list packages "$PKG" | grep -qx "package:$PKG"; then echo "android-backup-smoke: $PKG is already installed; refusing to touch someone's data"; exit 2; fi

read -r W H < <(sh_ wm size | tail -1 | sed -nE 's/.*: ([0-9]+)x([0-9]+).*/\1 \2/p')
[ -n "${H:-}" ] || { W=320; H=640; }

"$ADB" install "$APK" > "$OUT/install.txt" 2>&1 || die "install: $(tail -1 "$OUT/install.txt")"
start
tap "Settings"; scroll_tap "Backup"
type_into "Passphrase*" "$WORDS"
scroll_tap "Save to a file"
tap "Save" 30 # Android's file window, with the name already filled in
see "Saved.*" 30 || die "the backup was not saved"
pass "a backup is saved to a file"

"$ADB" uninstall "$PKG" > /dev/null 2>&1; "$ADB" install "$APK" > "$OUT/install.txt" 2>&1 || die "second install: $(tail -1 "$OUT/install.txt")"
start
scroll_tap "Restore a backup"
type_into "The backup's passphrase" "$WORDS"
scroll_tap "Choose the file"
# The window may open on another folder than the one the file was saved to.
see "patchbay_backup_*" 10 || { tap "Show roots"; tap "Downloads"; }
tap "patchbay_backup_*" 30
see "Restored 0 devices*" 60 || die "the backup was not restored"
pass "it is restored from the first screen of a new installation"
before="$(sh_ pidof "$PKG")"
scroll_tap "Start Patchbay again"
after=""; for _ in $(seq 1 30); do sleep 1; after="$(sh_ pidof "$PKG")"; [ -n "$after" ] && [ "$after" != "$before" ] && break; done
if [ -z "$after" ] || [ "$after" = "$before" ]; then die "Patchbay did not start again (before: '$before', after: '$after')"; fi
see "Find my devices" 60 || die "after starting again the first screen never came"
sh_ dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1 | grep -q " $PKG/" || die "Patchbay is not in front after starting again"
pass "Patchbay started itself again"
"$ADB" logcat -d -b crash > "$OUT/logcat-crash.txt" 2>/dev/null
grep -q "Process: $PKG, PID" "$OUT/logcat-crash.txt" && die "a crash is in logcat"
pass "no crash"

"$ADB" uninstall "$PKG" > /dev/null 2>&1
echo "android backup smoke test: OK"

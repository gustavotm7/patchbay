#!/usr/bin/env bash
# Starts the packaged desktop app the way the owner does, in portable mode, and checks that it comes up: Bootstrap finishes and logs "ready",
# nothing logs an error, and it is still running after a while. Then it stops the app and removes the data it made.
#
#   tools/launch-smoke.sh <the app's launcher> [output folder]
#
# Windows (CI): app-windows/build/compose/binaries/main/app/Patchbay/Patchbay.exe, from Git Bash. Linux: .../Patchbay/bin/Patchbay under a
# display (xvfb-run). Unlike tools/desktop-smoke.sh, which runs the app from Gradle, this runs the packaged app: its own runtime image
# (the jlink module list), the native libraries it bundles and, on Windows, the DPAPI key wrapper.
set -u
LAUNCHER="${1:?usage: launch-smoke.sh <launcher> [output folder]}"
OUT="${2:-launch-smoke-out}"
mkdir -p "$OUT"; OUT="$(cd "$OUT" && pwd)"
DIR="$(cd "$(dirname "$LAUNCHER")" && pwd)"
DATA="$DIR/PatchbayData"
failures=0
fail() { echo "FAIL: $*"; failures=$((failures + 1)); }
pass() { echo "PASS: $*"; }

if [ -e "$DATA" ]; then echo "launch-smoke: $DATA already exists; refusing to touch someone's data"; exit 2; fi
made_marker=0
if [ ! -f "$DIR/portable.txt" ]; then echo "portable (launch smoke test)" > "$DIR/portable.txt"; made_marker=1; fi

"$LAUNCHER" > "$OUT/stdout.log" 2>&1 &
APP=$!

log_file() { find "$DATA" -name 'patchbay_*.log' 2>/dev/null | head -1; }

# 1. Bootstrap finishes.
ready=0
for _ in $(seq 1 120); do
  f="$(log_file)"
  if [ -n "$f" ] && grep -q " boot *: ready:" "$f" 2>/dev/null; then ready=1; break; fi
  kill -0 "$APP" 2>/dev/null || break
  sleep 1
done
f="$(log_file)"
if [ "$ready" = 1 ]; then pass "bootstrap finished: $(grep -h ' boot *: ready:' "$f" | head -1 | sed 's/^[^ ]* *//')"; else fail "bootstrap did not finish (the app's output is in stdout.log)"; fi
[ -n "$f" ] && grep -h " boot *: patchbay " "$f" | head -1 | sed 's/^[^ ]* */INFO: /'

# 2. It keeps running.
sleep 15
if kill -0 "$APP" 2>/dev/null; then pass "still running after 15 seconds"; else fail "the app exited by itself"; fi

# 3. The log has no errors.
f="$(log_file)"
[ -n "$f" ] && cp "$f" "$OUT/session.log"
if [ -n "$f" ] && grep -E "^[0-9TZ:.+-]+ +ERROR " "$f" > "$OUT/errors.txt" 2>/dev/null && [ -s "$OUT/errors.txt" ]; then
  fail "the log has errors:"; sed 's/^/    /' "$OUT/errors.txt" | head -20
else
  pass "no errors in the log"
fi
grep -E "^[0-9TZ:.+-]+ +WARN " "$f" 2>/dev/null | head -10 | sed 's/^/NOTE (warning): /'

# 4. Stop it and clean up.
kill "$APP" 2>/dev/null
for _ in $(seq 1 15); do kill -0 "$APP" 2>/dev/null || break; sleep 1; done
if kill -0 "$APP" 2>/dev/null; then
  kill -9 "$APP" 2>/dev/null
  command -v taskkill > /dev/null && taskkill //F //T //PID "$APP" > /dev/null 2>&1
fi
command -v taskkill > /dev/null && taskkill //F //IM "$(basename "$LAUNCHER")" > /dev/null 2>&1
sleep 2
rm -rf "$DATA"
[ "$made_marker" = 1 ] && rm -f "$DIR/portable.txt"

if [ "$failures" -gt 0 ]; then echo "launch smoke test: $failures check(s) failed"; exit 1; fi
echo "launch smoke test: OK"

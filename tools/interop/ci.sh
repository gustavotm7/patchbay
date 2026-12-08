#!/usr/bin/env bash
# Runs every interop check in tools/interop/README.md unattended, and fails if any check fails or is skipped. Used by CI's interop job.
# Everything talks to loopback only.
#
#   tools/interop/ci.sh <python with tools/interop/requirements.txt installed> [work folder]
#
# Needs ffmpeg and ffprobe with libx264 and libx265 on PATH (the camera check). GRADLE overrides the Gradle command (default ./gradlew).
set -uo pipefail
PY="${1:?usage: ci.sh <python> [work folder]}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
W="${2:-$(mktemp -d)}"
mkdir -p "$W"; W="$(cd "$W" && pwd)"
cd "$ROOT"
GRADLE="${GRADLE:-./gradlew}"
RESULTS="simulators/build/test-results/jvmTest"
failures=0
pids=()
fail() { echo "FAIL: $*"; failures=$((failures + 1)); }
pass() { echo "PASS: $*"; }
cleanup() { for p in "${pids[@]}"; do kill "$p" 2>/dev/null; done; touch "$W/host/stop" 2>/dev/null; }
trap cleanup EXIT

wait_for() { # $1 seconds, $2 description, then a command that succeeds when ready
  local secs="$1" what="$2"; shift 2
  for _ in $(seq 1 "$secs"); do "$@" && return 0; sleep 1; done
  fail "timed out waiting for $what"; return 1
}

# A JUnit class must have run at least one test, none skipped, none failed.
ran_clean() { # $1 test class simple name, $2 label
  local xml="$RESULTS/TEST-dev.patchbay.simulators.$1.xml"
  if [ ! -f "$xml" ]; then fail "$2: no test report"; return; fi
  local counts; counts="$(grep -o 'tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' "$xml" | head -1)"
  if [[ "$counts" =~ tests=\"([0-9]+)\"\ skipped=\"0\"\ failures=\"0\"\ errors=\"0\" ]] && [ "${BASH_REMATCH[1]}" -gt 0 ]; then pass "$2 ($counts)"; else fail "$2 ($counts)"; fi
}

gradle_test() { # $1 test filter; the rest are VAR=value pairs for the test JVM
  local filter="$1"; shift
  env "$@" $GRADLE --console=plain -Ppatchbay.jvmOnly=true :simulators:jvmTest --tests "$filter" --rerun >> "$W/gradle.log" 2>&1
}

# ---- 1. Our HomeKit client against HAP-python (a real accessory) ----
"$PY" -I tools/interop/hap_thermostat.py 51826 "$W/hap.state" > "$W/hap.log" 2>&1 &
pids+=($!)
mac() { "$PY" -I -c 'import json,sys; print(json.load(open(sys.argv[1]))["mac"])' "$W/hap.state" 2>/dev/null; }
have_mac() { [ -n "$(mac)" ]; }
if wait_for 60 "the HAP-python accessory" have_mac; then
  gradle_test '*HapPythonInteropTest' PATCHBAY_HAP_PYTHON_PORT=51826 PATCHBAY_HAP_PYTHON_ID="$(mac)"
  ran_clean HapPythonInteropTest "HomeKit: our client paired with and controlled HAP-python"
  grep -q "SET target" "$W/hap.log" && pass "HAP-python logged our setpoint write" || fail "HAP-python never saw a setpoint write"
fi

# ---- 2. Reference clients against our simulators ----
mkdir -p "$W/host"
PATCHBAY_SIM_HOST_DIR="$W/host" $GRADLE --console=plain -Ppatchbay.jvmOnly=true :simulators:jvmTest --tests '*SimulatorHostForInterop' --rerun > "$W/host.log" 2>&1 &
host_pid=$!
pids+=($host_pid)
if wait_for 600 "the simulators to start" test -s "$W/host/ports"; then
  if "$PY" -I tools/interop/run_clients.py "$W/host" > "$W/clients.log" 2>&1; then pass "reference clients: every check passed"; else fail "reference clients (see below)"; fi
  sed 's/^/    /' "$W/clients.log"
  touch "$W/host/stop"
  wait "$host_pid"
  [ -f "$W/host/final" ] && sed 's/^/    final: /' "$W/host/final"
fi

# ---- 3. Camera video: our RTSP client and decoder path against ffmpeg's own packetizer ----
for codec in h264 h265; do
  port=$([ "$codec" = h264 ] && echo 18554 || echo 18555)
  python3 -I tools/interop/rtsp_ffmpeg_server.py "$W/$codec" "$codec" copy "$port" --control streamid=0 > "$W/rtsp-$codec.log" 2>&1 &
  server=$!
  pids+=($server)
  if wait_for 120 "the $codec RTSP server" grep -q READY "$W/rtsp-$codec.log"; then
    gradle_test '*RtspFfmpegInteropTest' PATCHBAY_RTSP_PORT="$port" PATCHBAY_RTSP_OUT="$W/out.$codec" PATCHBAY_FFMPEG="$(command -v ffmpeg)"
    ran_clean RtspFfmpegInteropTest "camera $codec: our client and the real ffmpeg decoder"
    if python3 -I tools/interop/rtsp_compare.py "$codec" "$W/out.$codec" "$W/$codec/ref.$codec" 60 > "$W/compare-$codec.log" 2>&1; then
      pass "camera $codec: what our client delivered matches the encoder's own stream"
    else
      fail "camera $codec: stream comparison"
    fi
    sed 's/^/    /' "$W/compare-$codec.log"; cat "$W/out.$codec.frames" 2>/dev/null | sed 's/^/    /'
  fi
  kill "$server" 2>/dev/null
done

echo
if [ "$failures" -gt 0 ]; then echo "interop: $failures check(s) failed. Logs are in $W"; exit 1; fi
echo "interop: all checks passed"

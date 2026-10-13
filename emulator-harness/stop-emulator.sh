#!/usr/bin/env bash
# Stop the Pillo test emulator. Pass "save" to keep a snapshot of current state.
set -euo pipefail
PIDFILE=/home/hef/pillo-android/emulator-harness/emulator.pid
if [ "${1:-}" = "save" ]; then
  adb emu kill >/dev/null 2>&1 || true   # graceful exit triggers -snapshot save? no:
  # graceful save needs the emulator console 'save' command instead:
  adb emu avd snapshot save pillo-run >/dev/null 2>&1 || true
  sleep 5
fi
adb emu kill >/dev/null 2>&1 || true
if [ -f "$PIDFILE" ]; then kill "$(cat $PIDFILE)" 2>/dev/null || true; rm -f "$PIDFILE"; fi
sleep 2
adb devices
echo "emulator stopped"

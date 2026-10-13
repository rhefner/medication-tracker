#!/usr/bin/env bash
# Start the headless Pillo test AVD (snapshottable, KVM).
export PATH=/home/hef/.local/android-toolchain/sdk/platform-tools:$PATH
# Usage: start-emulator.sh [snapshot-name]  (snapshot empty = cold boot, save-on-exit)
set -euo pipefail
export ANDROID_HOME=/home/hef/.local/android-toolchain/sdk
export ANDROID_SDK_ROOT=$ANDROID_HOME
EMU=$ANDROID_HOME/emulator/emulator
AVD=pillo-test
PORT=5570

if /home/hef/.local/android-toolchain/sdk/platform-tools/adb devices 2>/dev/null | grep -q "emulator-${PORT}"; then
  echo "emulator-${PORT} already running"; exit 0
fi

SNAP_ARGS=(-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect
           -memory 2048 -cores 4 -no-snapshot-save)
if [[ $# -ge 1 && -n "${1:-}" ]]; then
  SNAP_ARGS+=(-snapshot "$1")
else
  SNAP_ARGS+=(-no-snapshot)
fi

PID=$(sg kvm -c "nohup '$EMU' -avd $AVD -port $PORT ${SNAP_ARGS[*]} \
  > /home/hef/pillo-android/emulator-harness/emulator.log 2>&1 & echo \$!")
echo "$PID" > /home/hef/pillo-android/emulator-harness/emulator.pid
echo "emulator pid $(cat /home/hef/pillo-android/emulator-harness/emulator.pid); waiting for boot..."

BOOTED=0
for i in $(seq 1 90); do
  SYSBOOT=$(/home/hef/.local/android-toolchain/sdk/platform-tools/adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [ "$SYSBOOT" = "1" ]; then BOOTED=1; break; fi
  sleep 2
done
[ "$BOOTED" = 1 ] || { echo "ERROR: emulator failed to reach sys.boot_completed=1"; exit 1; }
# Wait for launcher package to be resolvable so monkey/intent launches stick
for i in $(seq 1 30); do
  if /home/hef/.local/android-toolchain/sdk/platform-tools/adb shell pm resolve_activity -a android.intent.action.MAIN -c android.intent.category.LAUNCHER 2>/dev/null | grep -q name; then break; fi
  sleep 2
done
/home/hef/.local/android-toolchain/sdk/platform-tools/adb devices
echo "emulator-${PORT} booted"

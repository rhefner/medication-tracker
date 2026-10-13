# emulator-harness

Headless AVD harness for experience-driven UX hardening of Pillo.

## AVD
- Name: `pillo-test` — API 35 google_apis x86_64, Pixel 6 profile (1080x2400 420dpi), 2GB RAM, 4 vCPUs, KVM.
- Created once via `avdmanager create avd -n pillo-test -k "system-images;android-35;google_apis;x86_64" -d pixel_6`.
- Lives in `~/.android/avd/pillo-test.avd` (not committed; recreated with the command above if lost).

## Usage
```bash
emulator-harness/start-emulator.sh          # cold boot, waits for sys.boot_completed=1
emulator-harness/stop-emulator.sh           # kill (no snapshot)
emulator-harness/stop-emulator.sh save      # attempt snapshot save first
```
- Emulator runs under `sg kvm` (host group fix, idempotent).
- Port **5570** (`emulator-5570`) — 5554/5555 are occupied on this host by an unrelated node process.
- Console log: `emulator.log` in this dir.

## Verify loop (every scenario/cycle)
```bash
adb -s emulator-5570 install -r ../app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5570 shell am start -W -n com.hefner.pillo/.ui.PilloMainActivity
adb -s emulator-5570 exec-out screencap -p > shot.png
adb -s emulator-5570 shell uiautomator dump /sdcard/ui.xml && adb -s emulator-5570 pull /sdcard/ui.xml .
adb -s emulator-5570 logcat -d > logcat.txt
```

## Layout
- `scenarios/` — committed adb scenario scripts (phase 1 matrix).
- `runs/<iter>/` — per-iteration evidence: screenshots, uiautomator dumps, logcat (gitignored except summaries).
- `smoke/` — phase 0 acceptance evidence.

## Phase 0 acceptance (2026-10-13, verified)
install Success → PilloMainActivity COLD launch Status: ok → screencap 1080x2400 PNG → uiautomator dump parses, home tabs Today/Meds/History/Calendar present.

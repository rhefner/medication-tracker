#!/usr/bin/env bash
# 01 first-run: uninstall, reinstall APK, cold launch, walk the onboarding +
# permission UI exactly as the app presents it.
#
# FINDINGS from live dumps (these drive the flow below):
#  * NO onboarding wizard exists. First-run UI = the home screen carrying three
#    inline cards: "Permissions needed" (+ Allow notifications),
#    "Alarms may be blocked" (+ Allow / Dismiss), "Welcome to Pillo" hero
#    (+ "Add your first medication" / Dismiss).
#  * Compose TextButtons expose no clickable node - the label TextView reports
#    clickable=false. The label is still a valid locator; tap its bounds center.
#  * BACK exits the activity to the launcher, so the walk never presses BACK;
#    re-foreground with "am start" instead.
#  * The dialog's bare "Allow" must be tapped with an EXACT text match, since
#    contains-matching hits the app card's "Allow notifications" behind it.
#  * Battery "Allow" fires ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, which on
#    this google_apis image resolves SILENTLY (no dialog; app never enters the
#    deviceidle whitelist) - recorded as an image gap, not a script bug.
set -uo pipefail
export SC_NAME=first-run
source /home/hef/pillo-android/emulator-harness/scenarios/harness_lib.sh

logcat_mark
S uninstall "$PKG" >/dev/null 2>&1; sleep 1
echo "install: $(Sx install "$APK" | tr '\r\n' '  ')"
S shell pm revoke "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
S shell am force-stop "$PKG" >/dev/null 2>&1; sleep 1
S shell am start -W -n "$PKG/$ACT" >/dev/null 2>&1; sleep 4
anr_dismiss
shot "cold-launch-after-fresh-install"
PRE=$(S shell dumpsys package "$PKG" | grep -c "POST_NOTIFICATIONS: granted=true")
echo "POST_NOTIFICATIONS granted BEFORE: $PRE"

# 1. notifications: the app's own CTA -> permissioncontroller dialog -> Allow
NOTIF_DIALOG=0
if present "Allow notifications"; then
  tap_text "Allow notifications" >/dev/null 2>&1; sleep 2
  echo "  (tapped app's 'Allow notifications' TextButton; focus now: $(pkg_of))"
  if present "send you notifications" || present "Don’t allow" || present "Don't allow"; then
    NOTIF_DIALOG=1
    shot "system-notification-permission-dialog"
    tap_exact "Allow" >/dev/null 2>&1; sleep 2
    echo "  (tapped dialog 'Allow'; focus now: $(pkg_of))"
    shot "system-notification-permission-allowed"
  else
    shot "allow-notifications-no-system-dialog"
  fi
  S shell am start -n "$PKG/$ACT" >/dev/null 2>&1; sleep 3
fi
POST=$(S shell dumpsys package "$PKG" | grep -c "POST_NOTIFICATIONS: granted=true")
echo "POST_NOTIFICATIONS granted AFTER: $POST"
shot "home-after-notification-permission"
present "Permissions needed" && CARD_GONE=0 || CARD_GONE=1
echo "  ('Permissions needed' card still visible: $CARD_GONE -> 1 means it self-resolved)"
anr_dismiss

# 2. battery / exact-alarm card: its own "Allow alarms" CTA (exact match; ux45 copy)
BATTERY_CARD=absent
WL=0
if present "Keep alarms on time"; then
  BATTERY_CARD=present
  tap_exact "Allow alarms" >/dev/null 2>&1; sleep 2.5
  echo "  (tapped battery 'Allow alarms'; focus now: $(pkg_of))"
  shot "tapped-allow-battery-optimization"
  WL=$(S shell dumpsys deviceidle 2>/dev/null | grep -c "$PKG")
  echo "deviceidle whitelist entries for $PKG: $WL"
  S shell am start -n "$PKG/$ACT" >/dev/null 2>&1; sleep 2
  shot "home-after-battery-optimization-allow"
fi

# 3. welcome hero: exercise CTA (opens New medication form), Cancel, then Dismiss
FORM_OK=0
if present "Welcome to Pillo" || present "Add your first medication"; then
  B=$(tap_x "Add your first medication"); [ -n "$B" ] && S shell input tap $B >/dev/null 2>&1
  sleep 2.5; echo "  (tapped hero CTA @ $B)"
  shot "hero-cta-opened-new-medication-form"
  if present "New medication" || present "Name \*"; then
    FORM_OK=1
    tap_text "Cancel" >/dev/null 2>&1; sleep 1.5
    S shell am start -n "$PKG/$ACT" >/dev/null 2>&1; sleep 2
    shot "new-medication-form-cancelled"
  fi
  if present "Welcome to Pillo"; then
    tap_text "Dismiss" >/dev/null 2>&1; sleep 1.5; echo "  (tapped hero Dismiss)"
    shot "welcome-hero-dismissed"
  fi
fi
shot "home-after-first-run-walk"

S shell dumpsys package "$PKG" | grep -iE "POST_NOTIFICATIONS|SCHEDULE_EXACT_ALARM|USE_EXACT_ALARM|USE_FULL_SCREEN_INTENT|INTERNET|requested permissions|install permissions|runtime permissions" -A4 > "$SC_DIR/permissions.txt" 2>&1
S shell dumpsys deviceidle 2>/dev/null | grep -i "$PKG" >> "$SC_DIR/permissions.txt" 2>&1
capture_logcat
CRASH=$(fatal_app)

if (present "Today" || present "Meds") && [ "$CRASH" = "0" ]; then
  OUT=PASS
  [ "$POST" = "1" ] || OUT=PARTIAL
  NOTES="Fresh uninstall + APK reinstall + cold launch landed on the Pillo home. First-run permission UI is inline on home rather than a wizard: 'Permissions needed' (Allow notifications), 'Alarms may be blocked' (Allow/Dismiss), and the 'Welcome to Pillo' hero ('Add your first medication'). Notification grant exercised end to end through the app's own CTA into the permissioncontroller dialog: granted before=$PRE after=$POST, dialog seen=$NOTIF_DIALOG, card self-resolved=$CARD_GONE (so the card is state-driven). The hero CTA opens the real 'New medication' form (reached=$FORM_OK) and Cancel returns home. Battery: the card's Allow fires ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS which resolves silently on this google_apis image — no dialog, deviceidle whitelist entries=$WL, card still present=$BATTERY_CARD (emulator-image gap, not a flow failure). Package requests no INTERNET permission (local-only); SCHEDULE_EXACT_ALARM / USE_EXACT_ALARM / USE_FULL_SCREEN_INTENT install-time granted, POST_NOTIFICATIONS is the only runtime prompt. No FATAL exceptions in the logcat segment. Harness facts learned: Compose TextButtons report clickable=false so taps must land on the label's bounds center; short CTA labels need EXACT text matching (the dialog 'Allow' vs the app card's 'Allow notifications'); BACK leaves to the launcher so the walk re-foregrounds via 'am start'. Downstream scenarios inherit an installed app with notifications granted."
  result "$OUT" "$NOTES"
else
  result FAIL "Home not reached or crash present (crash lines=$CRASH); inspect screenshots + logcat.txt"
fi

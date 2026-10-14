# Pillo Android — Compose automation quirks (learned live on emulator-5570)

Hard-won facts about driving `com.hefner.pillo` (Jetpack Compose, 1080x2400,
API 35 google_apis image) with bare `adb`. Every item below was observed in a
uiautomator dump, not inferred.

## 1. Compose TextButtons report clickable=false
`TextButton(onClick = …) { Text("Allow") }` exposes only its inner label
TextView with `clickable="false"`. There is no clickable ancestor node.
**Consequence:** `uiautomator`-style "find clickable" heuristics find nothing.
The label is still a valid *locator*: tap the CENTER OF THE LABEL BOUNDS and the
button's own hit region takes it. So: locate by text, tap bounds center.

## 2. Short CTA labels need EXACT text matching
On the notifications prompt there are two nodes containing "Allow": the app
card behind the dialog (`text="Allow notifications"`) and the dialog's own CTA
(`text="Allow"`). A substring matcher picks the app card and taps into the app,
leaving the dialog open. Use exact-text matching for 1-word CTAs (`Allow`,
`Done`, `Take`, `Skip`, `Save`).

## 3. IME blocks scroll gestures
When a text field has focus the soft keyboard covers the lower half of the
screen and the form does not scroll from gestures landing on the keyboard
region — the swipe appears to do nothing. **Dismiss the IME first:**
`input keyevent 111` (ESCAPE) then the swipe works.

## 4. `input text` appends after focus
The `Name *` field is an `OutlinedTextField`: focus it, then
`input text Foo`; the text lands in the field node whose bounds overlay the
whole field. Spaces must be encoded as `%s`.

## 5. BACK leaves the app
Pillo is a single-activity Compose app with a `Scaffold` + bottom bar. Pressing
BACK from a top-level destination exits to the launcher rather than
reordering the stack. To "return" after a system dialog, re-foreground with
`am start -n com.hefner.pillo/.ui.PilloMainActivity` instead of pressing BACK.

## 6. Locators: use a script file, not `python3 - <args>`
Under this harness's bash, `python3 - "$file" "$needle" <<'PY'` mis-binds
`sys.argv` (the code arrives as argv[1]) and silently returns nothing, which
looks identical to "element not found". Keep locator logic in a real `.py` file
(`lib/find_node.py`, `lib/find_exact.py`) and call it with normal argv.

## 7. The ANR dialog
On a fresh boot the "System UI isn't responding" dialog can steal focus. Its
Wait button is around bounds `[70,1300][1010,1426]`; tap it via an
exact-text locator on `Wait`, then continue.

#!/bin/bash
# look.sh <folder of the built app> <KGTaxi|KGDriver> <folder for pictures>: opens the app on a virtual iPhone that speaks
# Russian and stands in Bishkek; saves pictures.
NAME="$2"; APP="$1/$NAME.app"; OUT="$3"
ID=$(/usr/libexec/PlistBuddy -c "Print :CFBundleIdentifier" "$APP/Info.plist")
PHONE=$(xcrun simctl list devices available | grep -E "^ +iPhone 17 \(" | tail -1 | grep -oE "[0-9A-F-]{36}")
[ -n "$PHONE" ] || PHONE=$(xcrun simctl list devices available | grep -E "^ +iPhone" | tail -1 | grep -oE "[0-9A-F-]{36}")
echo "phone $PHONE"; echo "$PHONE" > "$OUT/phone.txt"; [ -d "$APP" ] || { echo "no app at $APP"; exit 1; }
xcrun simctl boot "$PHONE"; xcrun simctl bootstatus "$PHONE" -b >/dev/null
xcrun simctl spawn "$PHONE" defaults write "Apple Global Domain" AppleLanguages -array ru
xcrun simctl spawn "$PHONE" defaults write "Apple Global Domain" AppleLocale -string ru_KG
xcrun simctl shutdown "$PHONE"; xcrun simctl boot "$PHONE"; xcrun simctl bootstatus "$PHONE" -b >/dev/null
xcrun simctl install "$PHONE" "$APP" || exit 1
xcrun simctl privacy "$PHONE" grant location "$ID"; xcrun simctl location "$PHONE" set 42.8746,74.5698
xcrun simctl launch --console-pty "$PHONE" "$ID" > "$OUT/app.log" 2>&1 &
# A busy Mac can take a minute to open it: the seconds count from the moment the app runs.
for _ in $(seq 40); do xcrun simctl spawn "$PHONE" launchctl list | grep "$ID" >/dev/null && break; sleep 3; done
for s in 6 14 30; do sleep $((s - ${last:-0})); last=$s; xcrun simctl io "$PHONE" screenshot "$OUT/screen_$s.png"; done
if xcrun simctl spawn "$PHONE" launchctl list | grep "$ID" >/dev/null; then echo "the app is still open after 30 seconds"; code=0; else echo "THE APP CLOSED BY ITSELF"; code=1; fi | tee "$OUT/result.txt"
xcrun simctl spawn "$PHONE" log show --last 2m --style compact --predicate "process == \"$NAME\"" 2>/dev/null | tail -c 200000 > "$OUT/system.log"
grep -q "still open" "$OUT/result.txt"

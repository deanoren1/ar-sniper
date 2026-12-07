#!/usr/bin/env bash
# SnapBoo robot play-test: installs the game on the emulator and plays it with random input.
# Usage: play_test.sh <path-to-apk>
set -u
PKG="com.arsniper"
OUT="play-test-results"
ROUNDS=10
EVENTS_PER_ROUND=300
APK="${1:-}"

mkdir -p "$OUT/screens"
: > "$OUT/summary.txt"

if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "No APK found at '$APK'" | tee -a "$OUT/summary.txt"
  exit 1
fi
echo "APK: $APK" | tee -a "$OUT/summary.txt"

if ! adb install -r -g "$APK" 2>&1 | tee -a "$OUT/summary.txt" | grep -q "^Success"; then
  echo "INSTALL FAILED - game was not tested" | tee -a "$OUT/summary.txt"
  exit 1
fi

adb logcat -c
adb logcat -v time > "$OUT/logcat_full.txt" 2>&1 &
LOGCAT_PID=$!

shot() {
  adb exec-out screencap -p > "$OUT/screens/$1.png" 2>/dev/null || true
}

launch() {
  adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1
  sleep 8
}

CRASHES=0
launch
shot "00_launch"

for i in $(seq 1 $ROUNDS); do
  echo "=== Round $i ===" >> "$OUT/monkey.txt"
  adb shell monkey -p "$PKG" \
    --throttle 150 \
    --pct-touch 55 --pct-motion 35 --pct-nav 0 --pct-majornav 0 \
    --pct-syskeys 0 --pct-appswitch 0 --pct-anyevent 0 \
    --ignore-timeouts \
    -s $((1000 + i)) -v $EVENTS_PER_ROUND >> "$OUT/monkey.txt" 2>&1

  NAME=$(printf '%02d_round_%d' "$i" "$i")
  shot "$NAME"

  if ! adb shell pidof "$PKG" > /dev/null 2>&1; then
    CRASHES=$((CRASHES + 1))
    echo "Round $i: CRASH / app not running (screenshot $NAME)" | tee -a "$OUT/summary.txt"
    launch
    shot "${NAME}_relaunch"
  else
    echo "Round $i: OK" | tee -a "$OUT/summary.txt"
  fi
done

# Debug preview of the monster projectiles (only in debug builds): a few screenshots mid-flight
adb shell am force-stop "$PKG"
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
adb shell am start -n "$PKG/com.arsniper.ui.game.ShotPreviewActivity" > /dev/null 2>&1
sleep 8
for k in 1 2 3 4; do
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
  shot "shots_preview_$k"; sleep 0.5
done
adb shell am force-stop "$PKG"

# Debug preview of the per-world screen
for st in Classic Tundra Underwater; do
  adb shell am start -n "$PKG/com.arsniper.ui.arena.ArenaModePreviewActivity" --es style $st > /dev/null 2>&1
  sleep 6
  adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
  shot "shots_preview_world_$st"
  adb shell am force-stop "$PKG"
done
adb shell am start -n "$PKG/com.arsniper.ui.arena.ArenaModePreviewActivity" --es gallery 1 > /dev/null 2>&1
sleep 6
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null 2>&1
shot "shots_preview_gallery"
adb shell am force-stop "$PKG"

sleep 2
kill $LOGCAT_PID 2>/dev/null || true

# Real crashes = Java/Kotlin exception or native crash in the game process
grep -n -E "FATAL EXCEPTION|Fatal signal" -A 40 "$OUT/logcat_full.txt" > "$OUT/crashes.txt" || true
# ANR = slow / frozen screen. The software-GPU emulator is slow, so these are warnings only
grep -n -E "ANR in .*com\.arsniper" "$OUT/logcat_full.txt" > "$OUT/anr.txt" || true
ANRS=$(wc -l < "$OUT/anr.txt" | tr -d ' ')
echo "Slow/frozen-screen warnings (ANR): $ANRS" | tee -a "$OUT/summary.txt"
if [ "$ANRS" -gt 0 ]; then
  echo "::warning::Game was not responding $ANRS time(s) on the emulator - check anr.txt"
  head -n 5 "$OUT/anr.txt"
fi

echo "Total crashes: $CRASHES" | tee -a "$OUT/summary.txt"
if [ -s "$OUT/crashes.txt" ]; then
  echo "----- first crash details -----"
  head -n 80 "$OUT/crashes.txt"
fi

if [ "$CRASHES" -gt 0 ] || [ -s "$OUT/crashes.txt" ]; then
  echo "Play test found problems - see crashes.txt" | tee -a "$OUT/summary.txt"
  exit 1
fi
echo "Play test passed" | tee -a "$OUT/summary.txt"

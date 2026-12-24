#!/usr/bin/env bash
# Opens every official stage on the emulator, lets it run and takes screenshots. usage: stage_check.sh <apk> <shard> <shards>
set -u
APK="$1"; SH="$2"; N="$3"; PKG=com.arsniper; OUT=stage-check; mkdir -p "$OUT"
adb install -r -g "$APK" > /dev/null || { echo "INSTALL FAILED"; exit 1; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
adb logcat -c; adb logcat -v time > "$OUT/logcat.txt" 2>&1 & LOG=$!
WORLDS=(Classic Tundra Jungle Cyber Military Volcano Industrial Ruins Underwater Space Market Forest Candy Desert Haunted Crystal Pirate Cloud)
snap() { adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; }
for i in "${!WORLDS[@]}"; do
  [ $((i % N)) -eq "$SH" ] || continue
  W=${WORLDS[$i]}
  for st in 0 1 2 3 4 5; do
    adb shell am force-stop $PKG
    adb shell am start -n $PKG/.MainActivity --es stagetest $W:$st > /dev/null 2>&1
    if [ $st -eq 0 ]; then sleep 9; snap "${W}_map"; continue; fi
    sleep 24; for k in 1 2 3; do snap "${W}_${st}_$k"; sleep 4; done
    adb shell pidof $PKG > /dev/null || echo "${W} $st CRASH" | tee -a "$OUT/crashes.txt"
  done
done
kill $LOG 2>/dev/null || true
grep -E "FATAL EXCEPTION|Fatal signal" -A 25 "$OUT/logcat.txt" > "$OUT/crash_details.txt" || true
python3 -c "import PIL" 2>/dev/null || pip install -q pillow
python3 - <<'P'
import glob
from PIL import Image
for f in glob.glob('stage-check/*.png'):
    try: Image.open(f).convert('RGB').resize((1200,540)).save(f[:-4]+'.jpg',quality=82)
    except Exception as e: print('bad',f,e)
P
rm -f "$OUT"/*.png; rm -f "$OUT/logcat.txt"; ls "$OUT" | wc -l; cat "$OUT/crashes.txt" 2>/dev/null; true

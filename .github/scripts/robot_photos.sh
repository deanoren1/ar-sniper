#!/usr/bin/env bash
# robot_photos.sh <apk> <shard> <shards>: plays the next stages in line (5 for each robot) and uploads a close-up of every hiding place to /review
set -u
# an emulator that stops answering must not hold the robot for an hour
adb() { timeout 90 adb "$@"; }
SH=$2; N=$3; PKG=com.arsniper; EACH=5; DIR=/sdcard/Android/data/$PKG/files/botshots
adb install -r -g "$1" > /dev/null || { echo "INSTALL FAILED"; exit 1; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1
[ -f .github/scripts/photo_list.txt ] && mapfile -t T < .github/scripts/photo_list.txt || mapfile -t T < <(python3 - <<'P'
import glob,os,re
W='Ruins Classic Tundra Jungle Cyber Military Volcano Industrial Underwater Space Market Forest Candy Desert Haunted Crystal Pirate Cloud'.split()
O=[f'{w}:{s}' for w in W for s in range(1,6)]
L=[f'Lab:{n}' for n in sorted({int(re.search(r'/s(\d+)_photo',p)[1]) for p in glob.glob('app/src/main/assets/journey/lab/s*_photo.jpg')}) if n<600]
# official and lab photos in turns, the line moves on every round
A=[x for p in zip(O+O,L) for x in p]+O[len(L):] if len(L)>len(O) else [x for p in zip(O,L+L) for x in p]
A=list(dict.fromkeys(A)); r=int(os.environ.get('ROUND') or 0)*30
print('\n'.join(A[r:r+30]))
P
)
echo "all: ${T[*]}"
for i in $(seq 0 $((EACH - 1))); do
  t=${T[$((i * N + SH))]:-}; [ -n "$t" ] || continue
  echo "=== $t"; adb shell am force-stop $PKG; adb shell rm -rf $DIR; adb logcat -c
  adb shell am start -n $PKG/.MainActivity --es stagetest "$t:smg:play:ab=none:photo=1" > /dev/null 2>&1
  for k in $(seq 1 30); do sleep 10; adb logcat -d -s SNAPBOT | grep -q " END " && break; adb shell pidof $PKG > /dev/null || { echo "$t CRASH"; adb logcat -d | grep -A 20 "FATAL EXCEPTION" | head -30; break; }; done
  sleep 2; rm -rf shots; adb pull $DIR shots > /dev/null 2>&1; ls shots 2>/dev/null | wc -l
  for f in shots/*.jpg; do
    [ -f "$f" ] || continue
    curl -sS --retry 3 -o /dev/null -w "$(basename "$f" .jpg) %{http_code}\n" -H "x-admin: $ADMIN_KEY" --data-binary @"$f" "https://snapboo-front.pages.dev/review/put?key=$(basename "$f" .jpg)"
  done
done

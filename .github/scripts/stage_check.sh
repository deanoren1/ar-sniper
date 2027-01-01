#!/usr/bin/env bash
# Opens every official stage on the emulator, lets it run and takes screenshots. usage: stage_check.sh <apk> <shard> <shards>
set -u
APK="$1"; SH="$2"; N="$3"; PKG=com.arsniper; OUT=stage-check; mkdir -p "$OUT"
adb install -r -g "$APK" > /dev/null || { echo "INSTALL FAILED"; exit 1; }
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
adb shell settings put secure immersive_mode_confirmations confirmed; adb shell settings put global hide_error_dialogs 1; adb shell pm disable-user --user 0 com.google.android.apps.nexuslauncher > /dev/null 2>&1
adb logcat -c; adb logcat -v time > "$OUT/logcat.txt" 2>&1 & LOG=$!
WORLDS=(Classic Tundra Jungle Cyber Military Volcano Industrial Ruins Underwater Space Market Forest Candy Desert Haunted Crystal Pirate Cloud)
snap() { adb exec-out screencap -p > "$OUT/$1.png" 2>/dev/null; }
# MODE=play (branch check/play*): the auto player plays every target in stage_list.txt ("all" = all 90 stages); its log is play.txt
if [ "${MODE:-}" = play ]; then
  mapfile -t T < <(grep -v "^#" .github/scripts/stage_list.txt)
  if [ "${T[0]}" = all ]; then T=(); for st in 1 2 3 4 5; do for W in "${WORLDS[@]}"; do T+=("$W:$st"); done; done; fi
  for i in "${!T[@]}"; do
    [ $((i % N)) -eq "$SH" ] || continue
    t=${T[$i]}; n=${t//:/_}; adb shell am force-stop $PKG; echo "=== $t" >> "$OUT/play.txt"
    # a phone that already played this stage: its saved painting is replaced by another picture, and the game must restore the app's own
    w=$(echo "${t%%:*}" | tr A-Z a-z); s=$(echo "$t" | cut -d: -f2); art=app/src/main/assets/journey/$w/s${s}_world.jpg
    if [ -f "$art" ] && [[ $t != *=* ]]; then
      adb shell run-as $PKG rm -rf files/ai_world   # an earlier stage on this phone leaves its own painting there
      adb shell am start -n $PKG/.MainActivity --es stagetest $t > /dev/null 2>&1; sleep 15; adb shell am force-stop $PKG
      stale=$(adb shell run-as $PKG ls -t files/ai_world | tr -d '\r' | grep -E '^[^.]+\.jpg$' | head -1)
      adb shell "run-as $PKG cp files/journey/${w}_s$s.jpg files/ai_world/$stale"
      before=$(adb shell run-as $PKG md5sum files/ai_world/$stale | cut -c1-32)
    fi
    from=$(wc -l < "$OUT/logcat.txt")
    adb shell am start -n $PKG/.MainActivity --es stagetest $(case $t in *:play:*) echo $t;; *) echo $t:play;; esac) > /dev/null 2>&1
    if [ -f "$art" ] && [[ $t != *=* ]]; then
      sleep 15; after=$(adb shell run-as $PKG md5sum files/ai_world/$stale | cut -c1-32); want=$(md5sum "$art" | cut -c1-32)
      [ "$after" = "$want" ] && [ "$before" != "$want" ] && echo "$t REFRESH ok" >> "$OUT/play.txt" || echo "$t REFRESH FAILED $stale before=$before after=$after want=$want" >> "$OUT/play.txt"
    fi
    state=TIMEOUT
    for k in $(seq 1 $(case $t in *:own*|*=*) echo 90;; *) echo 40;; esac)); do
      sleep 10
      if [[ $t == *home=1* ]] && [ $((k % 5)) -eq 4 ]; then
        adb shell input keyevent KEYCODE_HOME; sleep 6; adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 > /dev/null 2>&1; echo "$t HOME and back k=$k" >> "$OUT/play.txt"
      fi
      case $t in *=*) ;; *:*:*) snap "${n}_w$(printf %02d $k)";; esac
      [ $((k % 3)) -eq 0 ] && snap "${n}_$(printf %02d $k)"
      if tail -n +$from "$OUT/logcat.txt" | grep -q "SNAPBOT.* END "; then state=OK; sleep 4; snap "${n}_end"; break; fi
      if [ $k -gt 1 ] && ! adb shell pidof $PKG > /dev/null; then state=CRASH; echo "$t CRASH" | tee -a "$OUT/crashes.txt"; break; fi
    done
    tail -n +$from "$OUT/logcat.txt" | grep "SNAPBOT" | sed 's/^.*SNAPBOT[^:]*: //' >> "$OUT/play.txt"; echo "$t $state" >> "$OUT/play.txt"
  done
elif [ "${MODE:-}" = extra ]; then
# MODE=extra: bosses, panoramas, new lab photos and the profile screen (branch check/extra*)
  T=(Profile:0 Industrial:1 Industrial:2 Ruins:1 Ruins:2 Underwater:1 Underwater:2 Industrial:0 Forest:0)
  for W in "${WORLDS[@]}"; do T+=("$W:5:boss"); done
  for n in 601 602 603 604 605 606 607 608 609 610 651 652 653 654 655 501 509 513 518 526; do T+=("Lab:$n"); done
  # WORLD=<name> (branch check/extra-<World>-...): only that world, all stages twice and its boss
  if [ -n "${WORLD:-}" ]; then T=(); for r in 1 2; do for st in 1 2 3 4 5; do T+=("$WORLD:$st"); done; done; T+=("$WORLD:5:boss" "$WORLD:0"); fi
  # branch check/extra-list*: only the targets in stage_list.txt
  if [ "${LIST:-}" = 1 ]; then mapfile -t T < <(grep -v "^#" .github/scripts/stage_list.txt); fi
  for i in "${!T[@]}"; do
    [ $((i % N)) -eq "$SH" ] || continue
    t=${T[$i]}; adb shell am force-stop $PKG
    if [[ $t == Remove:* ]]; then
      adb shell cat /proc/meminfo | head -1 >> "$OUT/remove.txt"; adb shell am start -n $PKG/.MainActivity --es stagetest $t > /dev/null 2>&1
      for k in $(seq 1 60); do sleep 20; [ -f /tmp/tapped ] && grep -q "finish: found" "$OUT/logcat.txt" && break; [ $((k % 3)) -eq 0 ] && snap "${t//:/_}_$(printf %02d $k)"; if grep -q "points to go on" "$OUT/logcat.txt" && [ ! -f /tmp/tapped ]; then touch /tmp/tapped; for q in 1 2 3; do snap "choice_$q"; sleep 1; done; adb shell input tap $(adb shell wm size | sed 's/.* //' | awk -Fx '{w=($1>$2)?$1:$2; h=($1>$2)?$2:$1; print int(w*0.31), int(h*0.82)}'); for q in 4 5 6 7 8 9; do sleep 4; snap "choice_$q"; done; fi; done
      grep -E "REMOVETEST|PhotoPrep|ReviewScreen|SceneSegmenter|ModelStore|PersonSeg" "$OUT/logcat.txt" | cut -c1-400 | awk '/point /{k=$NF; c[k]++; next} {print} END{for(x in c) print "points", x, c[x]}' | grep -v '	at ' | head -250 >> "$OUT/remove.txt"; continue
    fi
    if [[ $t == Gallery:* ]]; then
      G="$OUT/gallery.txt"; echo "=== $t" >> $G
      python3 -m pip install -q pillow pillow-heif 2>&1 | tail -1
      python3 - <<'PY'
from PIL import Image
im=Image.open('app/src/main/assets/journey/classic/s2_photo.jpg').convert('RGB'); big=im.resize((4080,4080*im.height//im.width))
ex=Image.Exif(); ex[0x0112]=6
big.save('/tmp/a_jpg.jpg',quality=92,exif=ex); im.save('/tmp/b_png.png')
try:
    import pillow_heif; pillow_heif.register_heif_opener(); big.save('/tmp/c_heic.heic',quality=80)
except Exception as e: print('no heic',e)
PY
      adb shell mkdir -p /sdcard/Pictures
      [ ${t#Gallery:} = 2 ] && adb shell settings put global always_finish_activities 1
      for f in a_jpg.jpg b_png.png c_heic.heic; do
        [ -f /tmp/$f ] || continue
        adb shell rm -f "/sdcard/Pictures/*"; adb push /tmp/$f /sdcard/Pictures/$f > /dev/null; adb shell content call --method scan_volume --uri content://media --arg external_primary >> $G 2>&1; sleep 4
        adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --es stagetest NewPhoto:0 > /dev/null 2>&1; sleep 14; n=${t#Gallery:}_${f%%.*}; snap ${n}_1
        adb shell input tap $(adb shell wm size | sed 's/.* //' | awk -Fx '{w=($1>$2)?$1:$2; h=($1>$2)?$2:$1; print int(w*0.68), int(h*0.45)}'); sleep 7; snap ${n}_2
        adb shell dumpsys activity activities | grep -m3 -E 'ResumedActivity|topResumed' >> $G
        python3 .github/scripts/uitap.py 'Photo taken' "${f%%.*}" 'icon_thumb$' 'item_root' >> $G 2>&1; sleep 3; snap ${n}_3; python3 .github/scripts/uitap.py '^(add|done|select|open)' >> $G 2>&1; sleep 8; snap ${n}_4; sleep 25; snap ${n}_5
      done
      adb shell settings put global always_finish_activities 0
      grep -E "PhotoImport|PickImport|ReviewScreen|PhotoPrep|AndroidRuntime" "$OUT/logcat.txt" | cut -c1-300 | head -80 >> $G; continue
    fi
    if [[ $t == Multi:* ]]; then
      pip install -q websockets 2>&1 | tail -1
      read W H < <(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1 | awk -Fx '{print ($1>$2?$1:$2),($1>$2?$2:$1)}')
      tap() { adb shell input tap $((W*$1/1000)) $((H*$2/1000)); sleep ${3:-3}; }
      M=${t#Multi:}; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS > /dev/null 2>&1
      adb shell am start -n $PKG/.MainActivity > /dev/null 2>&1; sleep 14; snap ${M}_00update; tap 360 600 1; tap 360 640 1; tap 360 680 1; sleep 2; snap ${M}_00home; sleep 1; snap ${M}_00home2; adb shell settings get global animator_duration_scale >> "$OUT/tour.txt"; adb shell ls -la /data/data/$PKG/files/ >> "$OUT/tour.txt" 2>&1; adb shell run-as $PKG ls -la files >> "$OUT/tour.txt" 2>&1; tap 880 680; snap ${M}_01multi
      code() { grep -oE "SNAPROOM.*: [A-Z0-9]{5} host" "$OUT/logcat.txt" | tail -1 | grep -oE "[A-Z0-9]{5} host" | cut -c1-5; }
      F=.github/scripts/fake_player.py
      case $M in
        time) tap 590 754; tap 434 880 8; C=$(code); python3 $F guest $C Noa 100 > "$OUT/fake1.txt" 2>&1 & sleep 1 ;;
        team) tap 750 880 8; C=$(code); for x in Noa Itai Maya; do python3 $F guest $C $x 60 > "$OUT/fake_$x.txt" 2>&1 & sleep 2; done ;;
        coop) tap 115 880 8; C=$(code); for x in Noa Itai; do python3 $F guest $C $x 60 > "$OUT/fake_$x.txt" 2>&1 & sleep 2; done ;;
        join*) K=$(sha1sum app/src/main/assets/journey/jungle/s1_photo.jpg | cut -c1-40); python3 $F host $([ $M = joinco ] && echo Coop || echo Endless) 50 v1-$K 2 > "$OUT/fakehost.txt" 2>&1 & sleep 8; C=$(cat /tmp/fakecode)
          tap 575 880 5; for q in $(python3 -c "
R=[('23456789',187,486),('ABCDEFGHJKM',151,655),('NPQRSTUVWXYZ',114,826)]
for c in '$C':
  for r,x,y in R:
    if c in r: print(f'{int(x+74.2*r.index(c))},{y}')"); do tap ${q%,*} ${q#*,} 1; done; snap join_02code; tap 683 285 5 ;;
      esac
      echo "code $C" >> "$OUT/tour.txt"; sleep 6; snap ${M}_03room
      [[ $M != join* ]] && { tap 860 880 4; snap ${M}_04start; }
      for k in $(seq 1 $([ $M = coop ] && echo 14 || echo 30)); do for q in 1 2 3 4 5 6; do adb shell input tap $((W*868/1000)) $((H*805/1000)); done; sleep 5; snap ${M}_05game_$(printf %02d $k); done
      if [ $M = coop ]; then adb shell input keyevent BACK; sleep 2; snap coop_06pause; else for y in 680 730 780 830; do tap 630 $y 1; done; sleep 7; snap ${M}_06room; fi
      adb shell pidof $PKG > /dev/null || echo "$t CRASH" | tee -a "$OUT/crashes.txt"; continue
    fi
    adb shell am start -n $PKG/.MainActivity --es stagetest $t > /dev/null 2>&1
    case $t in *:0) sleep 10;; *) sleep 26;; esac
    for k in 1 2 3 4; do snap "${t//:/_}_r${i}_$k"; sleep 5; done
    adb shell pidof $PKG > /dev/null || echo "$t CRASH" | tee -a "$OUT/crashes.txt"
  done
else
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
fi
kill $LOG 2>/dev/null || true
# close-ups of every hideout with its monster out (BotCamera), joined into one sheet per robot below
adb pull /sdcard/Android/data/$PKG/files/botshots "$OUT/botshots" > /dev/null 2>&1 || true
adb pull /sdcard/Android/data/$PKG/files/botwide "$OUT/botwide" > /dev/null 2>&1 && mv "$OUT"/botwide/*.jpg "$OUT/" 2>/dev/null; rm -rf "$OUT/botwide"
grep -E "FATAL EXCEPTION|Fatal signal" -A 25 "$OUT/logcat.txt" > "$OUT/crash_details.txt" || true
python3 -c "import PIL" 2>/dev/null || pip install -q pillow
python3 - <<'P'
import glob
from PIL import Image
for f in glob.glob('stage-check/*.png'):
    try: Image.open(f).convert('RGB').resize((1200,540)).save(f[:-4]+'.jpg',quality=82)
    except Exception as e: print('bad',f,e)
import os,shutil
from PIL import ImageDraw
fs=sorted(glob.glob('stage-check/botshots/*.jpg'))
if fs:
    S=240; C=8; rows=(len(fs)+C-1)//C; sheet=Image.new('RGB',(S*C,(S+16)*rows)); d=ImageDraw.Draw(sheet)
    for i,f in enumerate(fs):
        x=i%C*S; y=i//C*(S+16)
        try: sheet.paste(Image.open(f).convert('RGB').resize((S,S)),(x,y+16)); d.text((x+3,y+2),os.path.basename(f)[:-4],fill=(255,255,0))
        except Exception as e: print('bad',f,e)
    sheet.save('stage-check/closeups.jpg',quality=85)
shutil.rmtree('stage-check/botshots',ignore_errors=True)
P
rm -f "$OUT"/*.png; rm -f "$OUT/logcat.txt"; ls "$OUT" | wc -l; cat "$OUT/crashes.txt" 2>/dev/null; true

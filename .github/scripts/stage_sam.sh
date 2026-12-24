#!/usr/bin/env bash
# מריץ את StageSamActivity באמולטור ומושך את קבצי ה-SAM של השלבים הרשמיים
set -u
APK="$1"; PKG=com.arsniper; OUT=stage-sam-out
mkdir -p "$OUT"
adb install -r -g "$APK" > /dev/null
adb logcat -c
adb logcat -s StageSam:* > "$OUT/logcat.txt" 2>&1 &
LOGPID=$!
adb shell am start -n "$PKG/com.arsniper.ui.scene.StageSamActivity" ${SAM_ONLY:+--es only "$SAM_ONLY"} ${SAM_SHARD:+--es shard "$SAM_SHARD"} ${SAM_FROM:+--es from "$SAM_FROM"} > /dev/null
DIR=/sdcard/Android/data/$PKG/files/stage_sam
for i in $(seq 1 240); do
  sleep 10
  if adb shell "test -f $DIR/done.txt && echo yes" | grep -q yes; then break; fi
  [ $((i % 6)) -eq 0 ] && tail -n 1 "$OUT/logcat.txt"
done
adb pull "$DIR/." "$OUT/" > /dev/null
kill $LOGPID 2>/dev/null || true
cat "$OUT/log.txt" 2>/dev/null
ls -l "$OUT"

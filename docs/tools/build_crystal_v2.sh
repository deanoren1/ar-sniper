#!/bin/bash
# Crystal Cave roster v2 (Dean's design sheet, 2026-12-12): four ChatGPT 6x2 sheets per monster -> rig2 sheets.
# usage: build_crystal_v2.sh <folder with crys_<name>_sheet1..4.png>
set -e
SRC=$1
OUT=app/src/main/res/drawable-nodpi
RAW=docs/sprites_src/chatgpt/crystal/redesign
mkdir -p /tmp/crys_prev
# name -> game slot (type_variant; rig2f = flyer)
declare -A SLOT=( [golem]=rig2_crystal_0_0 [mimic]=rig2_crystal_0_1 [octopus]=rig2_crystal_1_0 [slime]=rig2_crystal_2_0
                  [crawler]=rig2_crystal_2_1 [spirit]=rig2_crystal_3_0 [wizard]=rig2_crystal_4_0 [bat]=rig2f_crystal_4_1 )
for n in "${!SLOT[@]}"; do
  mkdir -p "$RAW/$n"
  for i in 1 2 3 4; do python3 -c "from PIL import Image;Image.open('$SRC/crys_${n}_sheet$i.png').convert('RGB').save('$RAW/$n/sheet$i.webp',quality=92)"; done
  python3 docs/tools/rig2build.py green "$RAW/$n/sheet1.webp" "$RAW/$n/sheet2.webp" "$RAW/$n/sheet3.webp" "$RAW/$n/sheet4.webp" \
    "$OUT/${SLOT[$n]}.webp" "/tmp/crys_prev/$n.jpg"
done
# the floating spirit replaces the prism balloon: no balloon states for slot 3_0
rm -f $OUT/rig2_crystal_3_0_b0.webp $OUT/rig2_crystal_3_0_b1.webp $OUT/rig2_crystal_3_0_b2.webp
ls -la $OUT/rig2*crystal*

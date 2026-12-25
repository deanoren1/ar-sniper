cd /home/claude/ar-sniper; H=/home/claude/work/h
for f in ${@:-docs/stage-lab/marks_*.json}; do n=$(basename $f .json); n=${n#marks_}; w=${n%_s*}; s=${n##*_s}; J=app/src/main/assets/journey/$w; D=$H/l_${w}_$s; mkdir -p $D/analysis_cache; gunzip -c $J/s${s}_photo.bin.gz > $D/analysis_cache/k.bin; cp $J/s${s}_photo.sam2.bin $D/sam2_k.bin; cp $J/s${s}_objects.bin $D/objects_k.bin
java -cp $H/learn/learn.jar:$H/sim_agents.jar LearnKt $D $J/s${s}_photo.jpg "$w:$s" "$(python3 -c "import json,sys;print('|'.join(json.load(open('$f'))))")"; done

# m_<world>_<stage> : data folder of a stage with its current hand marks
cd /home/claude/ar-sniper; H=/home/claude/work/h
for q in "$@"; do w=${q%:*}; s=${q#*:}; D=$H/m_${w}_$s; J=app/src/main/assets/journey/$w; mkdir -p $D/analysis_cache; gunzip -c $J/s${s}_photo.bin.gz > $D/analysis_cache/k.bin; cp $J/s${s}_photo.sam2.bin $D/sam2_k.bin; [ -f $J/s${s}_objects.bin ] && cp $J/s${s}_objects.bin $D/objects_k.bin; done

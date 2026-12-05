# Builds all ChatGPT bosses (docs/sprites_src/chatgpt/bosses) with bossbuild.py. Each in-dir needs <boss>_boss_{clip}.png + <boss>_boss_bg.png (the arena / portal background).
# Key and gem colours below were checked by eye on every idle frame (Dec 2026).
declare -A G=([asterox_prime]=magenta [bazaar_jinn]=teal [classic_behemoth]=orange [forest_titan]=magenta [glacier_titan]=orange [ironhaul_titan]=teal [magma_king]=teal [neon_overlord]=orange [reef_titan]=teal [ruin_colossus]=magenta [war_titan]=teal)
declare -A K=([classic_behemoth]=blue [forest_titan]=blue [ruin_colossus]=blue [war_titan]=blue)
for n in "${!G[@]}"; do
  k=${K[$n]:-green}
  echo "== $n $k ${G[$n]}"
  python3 /home/claude/ar-sniper/docs/tools/bossbuild.py $n $k ${G[$n]} /home/claude/bossprep/$n /home/claude/bossprep/out/$n /home/claude/ar-sniper/app/src/main/res/raw 2>&1 | tail -3
done
echo ALLDONE

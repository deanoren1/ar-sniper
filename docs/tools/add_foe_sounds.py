"""Chosen monster-shot effects and the menu song -> res/raw.
   python3 -I add_foe_sounds.py <repo> file.mp3 ...
   snapboo_launch_<n>_<name>_v<k>.mp3 / snapboo_charge_<n>_<name>_v<k>.mp3 / *mission*ready*.mp3 (one version of each)"""
import re, subprocess, sys, os
LAUNCH = {1: 'orb', 2: 'bomb', 3: 'gas', 4: 'rock', 5: 'spike', 6: 'fire', 7: 'burst', 8: 'rocket', 9: 'boulder'}
CHARGE = {1: 'energy', 2: 'fuse', 3: 'gas', 4: 'rock', 5: 'spikes', 6: 'lock_on', 7: 'boss_fire'}
raw = os.path.join(sys.argv[1], 'app/src/main/res/raw'); seen = {}
for f in sys.argv[2:]:
    b = os.path.basename(f).lower(); m = re.search(r'(launch|charge)_(\d)', b)
    if m: out = f"foe_{m[1]}_{(LAUNCH if m[1] == 'launch' else CHARGE)[int(m[2])]}.ogg"
    elif re.search(r'mission.?ready', b): out = 'music_menu.ogg'
    else: sys.exit(f'unknown file: {b}')
    if out in seen: sys.exit(f'two versions for {out}: {seen[out]} , {b}')
    seen[out] = b
    if out == 'music_menu.ogg': af, ar, q = 'loudnorm=I=-16:TP=-1.5', ['-ar', '44100', '-ac', '2'], '4'
    else: af, ar, q = 'silenceremove=start_periods=1:start_threshold=-45dB,loudnorm=I=-15:TP=-1.5:LRA=11,alimiter=limit=0.89', ['-ar', '44100', '-ac', '1'], '4'
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-vn', '-map_metadata', '-1', '-af', af, *ar, '-c:a', 'libvorbis', '-q:a', q, os.path.join(raw, out)], check=True)
    print(b, '->', out)

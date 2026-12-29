"""Chosen monster-shot effects and the menu song -> res/raw.
   python3 -I add_foe_sounds.py <repo> file.mp3 ...
   snapboo_launch_<n>_<name>_v<k>.mp3 / snapboo_charge_<n>_<name>_v<k>.mp3 / *mission*ready*.mp3 (one version of each)"""
import re, subprocess, sys, os
import numpy as np
MUSIC_GAIN = '-2.8dB'  # Mission Ready is -12.3 LUFS, the world tracks about -15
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
    dst = os.path.join(raw, out)
    if out == 'music_menu.ogg':
        # same loudness as the world tracks
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-i', f, '-vn', '-map_metadata', '-1', '-af', f'volume={MUSIC_GAIN}', '-ar', '44100', '-ac', '2', '-c:a', 'libvorbis', '-q:a', '4', dst], check=True)
    else:
        x = np.frombuffer(subprocess.run(['ffmpeg', '-v', 'error', '-i', f, '-ac', '1', '-ar', '44100', '-f', 'f32le', '-'], capture_output=True, check=True).stdout, np.float32).astype(float)
        env = np.sqrt(np.convolve(x * x, np.ones(441) / 441, 'same'))
        # the sound must start with the action: cut the quiet lead-in, keep 5 ms, fade the tail
        on = max(0, np.flatnonzero(env > env.max() * .06)[0] - 220); off = np.flatnonzero(env > env.max() * .004)[-1]
        x = x[on:off + 1].copy(); env = env[on:off + 1]
        x[:44] *= np.linspace(0, 1, 44); k = min(1800, len(x) // 4); x[-k:] *= np.linspace(1, 0, k)
        # equal loudness: rms of the loudest 150 ms at -13 dB, soft limit
        w = 6615; loud = np.sqrt(np.convolve(x * x, np.ones(w) / w, 'valid').max()) if len(x) > w else np.sqrt((x * x).mean())
        x *= 10 ** (-13 / 20) / loud; big = np.abs(x) > .7; x[big] = np.sign(x[big]) * (.7 + .25 * np.tanh((np.abs(x[big]) - .7) / .25))
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', '44100', '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '5', dst], input=x.astype(np.float32).tobytes(), check=True)
        print(f'{len(x) / 44100:.2f}s cut {on / 44100:.2f}s limited {big.mean() * 100:.1f}%', end='  ')
    print(b, '->', out)

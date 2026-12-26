"""Turns the ElevenLabs picks (snapboo_sounds.zip, one mp3 per code) into the game's sounds.
usage: python3 build_sounds.py <folder with the mp3 files> <app/src/main/res/raw>
Effects: silence before the hit removed, tail cut and faded, same perceived loudness (the balance lives in Sfx.volume).
Ambience: same background loudness in every world, and a 1.5 s crossfade so the loop has no seam."""
import glob, os, subprocess, sys
import numpy as np
from scipy.signal import butter, sosfilt

SR = 44100
# name: (code, start in the source (None = first sound), length, fade out[, fade in])
FX = {
    'shot_assault': ('S01P', None, .55, .30), 'shot_smg': ('S02P', None, .30, .14), 'shot_shotgun': ('S03P', None, 1.05, .45),
    'shot_sniper': ('S04P', None, 1.1, .6), 'shot_minigun': ('S05P', None, .36, .16), 'shot_rocket': ('S06P', None, 1.2, .6),
    'shot_frost': ('S07P', None, .9, .5), 'shot_tesla': ('S08P', None, .9, .5), 'shot_flame': ('S09P', .12, .50, .28, .03),
    'shot_portal': ('S10P', None, .95, .5), 'shot_pulse': ('S11P', None, .48, .22), 'shot_bio': ('S12P', None, .55, .3),
    'shot_mortar': ('S13P', None, .9, .4), 'shot_grenade': ('S14P', None, .55, .25), 'shot_rocketpod': ('S15P', None, 1.0, .5),
    'shot_freezer': ('S16P', None, .45, .25), 'shot_shield': ('S17P', None, .8, .45), 'shot_drone': ('S18P', .08, .42, .25, .01),
    'hit_heavy': ('H01P', None, .65, .35), 'hit_energy': ('H02P', None, .50, .30), 'hit_juicy': ('H03P', None, .50, .28),
    'sfx_coin': ('G02P', None, .9, .5), 'sfx_diamond': ('G03P', None, 1.1, .5), 'sfx_monster_die': ('G04P', None, 1.05, .3),
    'sfx_monster_shoot': ('G05P', None, .9, .5), 'sfx_player_hit': ('G06P', None, .9, .4), 'sfx_explosion': ('G07P', None, 1.4, .6),
    'sfx_combo': ('G08P', None, .95, .5), 'sfx_freeze': ('G09P', None, 1.6, .6), 'ui_button': ('G10P', None, .09, .04),
    'sfx_empty': ('G11P', None, .29, .08), 'sfx_shockwave': ('G12P', .10, 1.5, .6), 'sfx_shield_up': ('G13P', None, 1.6, .6),
    'sfx_shield_block': ('G14P', None, .9, .5), 'sfx_turret_land': ('G15P', None, 1.0, .3), 'sfx_turret_shot': ('G16P', None, .4, .25),
    'sfx_heal': ('G17P', None, 1.7, .4), 'sfx_time_slow': ('G18P', None, 1.95, .5), 'sfx_balloon_pop': ('G19P', None, .5, .3),
    'sfx_weak_point': ('G20P', None, .75, .4), 'sfx_monster_warning': ('G21P', .20, .95, .3, .01), 'sfx_monster_popup': ('G22P', None, .6, .2),
    'sfx_shot_destroyed': ('G23P', None, .8, .5), 'sfx_shot_cracked': ('G23P', None, .2, .14), 'sfx_pickup': ('G24P', None, 1.0, .4),
    'ui_weapon_select': ('G25P', None, .95, .3), 'ui_upgrade': ('G26P', None, 1.0, .4), 'sfx_boss_hit': ('G28P', None, .75, .4),
    'ui_locked': ('G29P', None, .6, .3),
    # boss entrance: starts 0.44 s in, so the big hit lands when the boss bursts out (BossEntrance.OPEN + 1 s)
    'boss_appears': ('B01P', .44, 3.2, 1.0, .05), 'boss_roar': ('B02P', None, 3.0, .6), 'wave_start': ('B03P', .10, 2.8, .8, .03),
    'wave_clear': ('B04P', None, 3.6, .8), 'stage_win': ('B05P', None, 4.2, 1.0), 'stage_lost': ('B06P', None, 3.8, .7),
    'boss_defeated': ('B07P', None, 3.9, .7), 'chest_open': ('B08P', None, 3.0, 1.0), 'boss_charge': ('B09P', 3.0, 1.9, .5, .15),
    'mega_bomb': ('B10P', None, 3.8, 1.0), 'boss_portal_sfx': ('B11P', None, 4.2, 1.0), 'new_world': ('B12P', None, 4.0, 1.0),
}
WORLDS = ['tundra', 'jungle', 'haunted', 'cyber', 'underwater', 'volcano', 'desert', 'space', 'forest', 'pirate', 'crystal', 'toxic',
          'candy', 'cloud', 'ruins', 'market', 'military', 'industrial', 'classic']


def load(path, ch):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-ac', str(ch), '-ar', str(SR), '-f', 'f32le', '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, ch).astype(np.float64)


def save(path, x, q, tags=()):
    cmd = ['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', str(x.shape[1]), '-i', '-', '-c:a', 'libvorbis', '-q:a', str(q)]
    for t in tags:
        cmd += ['-metadata:s:a:0', t]
    subprocess.run(cmd + [path], input=x.astype(np.float32).tobytes(), check=True)


def loudness(x, window):
    """dB of the loudest window (or the median one for window < 0), without the bass a phone speaker cannot play"""
    y = sosfilt(butter(2, 200, 'hp', fs=SR, output='sos'), x.mean(1))
    n = int(abs(window) * SR)
    p = np.convolve(y * y, np.ones(n) / n, 'valid')[::max(1, n // 20)] if len(y) > n else np.array([(y * y).sum() / n])
    return 10 * np.log10((np.median(p) if window < 0 else p.max()) + 1e-12)


def limit(x, ceiling):
    """gain follows the peaks (5 ms look-ahead, 60 ms release): no clipping and no crackle"""
    peak = np.abs(x).max(1)
    n = int(.005 * SR)
    ahead = np.lib.stride_tricks.sliding_window_view(np.pad(peak, (n, n)), 2 * n + 1).max(1)
    want = np.minimum(1, ceiling / np.maximum(ahead, 1e-9))
    rel, g, out = np.exp(-1 / (.06 * SR)), 1.0, np.empty_like(want)
    for i, w in enumerate(want):
        g = min(w, 1 - (1 - g) * rel)
        out[i] = g
    out = np.convolve(np.pad(out, (n // 2, n - 1 - n // 2), mode='edge'), np.ones(n) / n, 'valid')
    return np.clip(x * out[:, None], -ceiling, ceiling)


def reload_sound(x):
    """the pick has 0.55 s of silence between 'magazine out' and 'magazine in': keep 0.2 s, so the last click is at 1.2 s"""
    return np.vstack([x[int(.02 * SR):int(.36 * SR)], x[int(.70 * SR):int(1.72 * SR)]])


src, dst = sys.argv[1:3]
only = set(sys.argv[3:])  # optional: rebuild just these names
find = lambda code: glob.glob(f'{src}/{code}_*.mp3')[0]
FX['sfx_reload'] = ('G01P', 0, 1.36, .05)
for name, (code, start, length, fade, *fin) in FX.items():
    if only and name not in only:
        continue
    x = load(find(code), 1)
    if name == 'sfx_reload':
        x = reload_sound(x)
    if start is None:
        a = np.abs(x[:, 0])
        start = max(0, np.argmax(a > a.max() * .08) / SR - .003)
    x = x[int(start * SR):int((start + length) * SR)].copy()
    f = min(int(fade * SR), len(x))
    x[-f:, 0] *= np.cos(np.linspace(0, np.pi / 2, f)) ** 2
    i = int((fin[0] if fin else .001) * SR)
    x[:i, 0] *= np.linspace(0, 1, i)
    gain = min(-13 - loudness(x, .12), 24)
    y = limit(x * 10 ** (gain / 20), .89)
    save(f'{dst}/{name}.ogg', y, 5)
    print(f'{name:22}{code} {len(y) / SR:.2f}s gain {gain:+.1f} loud {loudness(y, .12):.1f} peak {20 * np.log10(np.abs(y).max()):.1f}')

for i, world in enumerate(WORLDS):
    if only and f'amb_{world}' not in only:
        continue
    x = load(find(f'A{i + 1:02d}P'), 2)
    n = int(1.5 * SR)
    t = np.linspace(0, np.pi / 2, n)[:, None]
    x = np.vstack([x[-n:] * np.cos(t) + x[:n] * np.sin(t), x[n:-n]])
    gain = min(-30 - loudness(x, -.4), 30)
    y = limit(x * 10 ** (gain / 20), .35)
    save(f'{dst}/amb_{world}.ogg', y, 3, ['ANDROID_LOOP=true'])
    print(f'amb_{world:18}{len(y) / SR:.1f}s gain {gain:+.1f} median {loudness(y, -.4):.1f} loudest {loudness(y, .4):.1f} seam {np.abs(y[0] - y[-1]).max():.3f}')

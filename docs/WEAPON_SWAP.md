# נשק חדש בלי Blender: שתילה על הזוויות של הרובה הכתום

1. גיליונות 3x2 של `assets/weapon_v10` על ירוק (כל תא מוגדל ומוצמד לתחתית). הנתונים של כל תא: `docs/sprites_src/weapon/swap_meta.json`.
   עמודות 0,2,...,20 בשורות 1, 4, 7, ועוד c10_r3 (התנוחה הישרה).
2. ל-ChatGPT שתי תמונות: הגיליון, וגיליון מאושר של הנשק החדש (הראשון נעשה מתמונת החנות). הבקשה: להחליף רק את הנשק, אותה זווית, אותו אורך, הידיים לא זזות,
   והחלקים הכתומים בכפפות בצבע של הנשק. לכתוב "fantasy energy blaster of my cartoon monster game": המילים rifle/weapon נחסמות לפעמים, וניסיון חוזר עם ההסבר הזה עבר.
3. `docs/tools/weapon_swap_place.py <painted> <original> swap_meta.json <out>`: מוחק ירוק, מודד לפי הכפפות כמה ChatGPT הזיז (בפועל 1-3 פיקסלים) ומחזיר כל תא למקומו.
4. לעבור בעין על כל הזוויות. תא שיצא שונה (קצה או מחסנית אחרים) פשוט מוחקים: `WeaponMatrixArt` עובד עם סט חלקי, והסיבוב הרציף ממלא.
5. טעינה: בלי ציורים, הנשק יורד, נוטה וחוזר.

בדיקה: `Classic:4:Spread` ב-stage_list.txt משחק עם הנשק הזה ומצלם כל 10 שניות.

## The 15 remaining weapons (27 Dec 2026)
- `guns.py` = exact shapes, `cols.py` = glove colours, `base.py` = clean hands (from the finished SMG), `sheets3.py <weapon>` = 32 guide sheets (g0..g31, six views each) + `meta.json`, packed for upload to `pk/<weapon>.bin`.
- ChatGPT paints g0 with the approved design as reference; g1..g31 use the painted g0 as reference. Painted sheets are saved here as `docs/sprites_src/weapon/<weapon>/p<k>.webp`; a sheet that is not there is still to be painted.
- `cap.py` (captured picture -> p<k>.png), `place3.py <weapon> <out>` (189 sprites), then check jumps with `sim_step.py` + `jumps.py`, copy to `assets/weapon_<shop id>`, robot game on a `check/play*` branch, then main.
- State (28 Dec, 23:55): in the game with their own art: RIFLE, SMG, SHOTGUN, FROST CANNON, PULSE RIFLE, BIO RIFLE, FLAMETHROWER, ROCKET POD, MORTAR. MINIGUN: all painted, but sheet 15 (views c5 r3 and c8 r3) was painted at the wrong angle and must be painted again. ROCKET LAUNCHER: 23 of 31. Painting stopped because the ChatGPT file storage is full. Finished sheets are kept in the browser (IndexedDB snapboo_sheets on chatgpt.com).
- Shots (all 18 in the game): `ShotFx.kt` + `assets/shot/<id>_{flash,fly,hit}.webp`. Dean's rule: first person, so the shot is seen from BEHIND, flies away to the crosshair and shrinks. Boards in `docs/sprites_src/weapon/shots/`, cut with `docs/tools/weapon3d/shotcut.py`, looked at with `shotsim.py`.

## What comes out of each weapon (asked by Dean, 27 Dec 2026)
Today: every weapon fires the same light blue line (`drawTracer`), with one of three muzzle flashes (orange, purple, blue). The hit itself is instant and stays so; only the picture changes.
Per weapon, painted in ChatGPT: muzzle flash, the thing that flies (seen from behind, shrinking towards the target), and the burst on the target. Glowing ones on pure black (drawn with Screen/Plus), solid ones on green.

| weapon | flies | hits |
|---|---|---|
| assault_rifle | orange energy bolt | orange spark burst |
| smg | short purple bolts | small purple sparks |
| shotgun | fan of orange pellets | several small bursts |
| frost_cannon | ice shard with cold mist | ice crystals bursting |
| pulse_rifle | red and amber energy pulses | amber ring |
| bio_rifle | glowing green goo ball | goo splash |
| flamethrower | rolling flame stream | small fire |
| minigun | dense yellow streaks | yellow sparks |
| rocket_pod | several small red rockets with smoke | small explosions |
| grenade_launcher | copper ball in an arc | orange explosion |
| mortar | big heavy ball in an arc | big yellow explosion |
| rocket_launcher | red angry-face rocket with smoke | big explosion |
| portal_gun | swirling magenta ring | purple vortex |
| tesla_blaster | branching blue lightning | electric sparks |
| time_freezer | turquoise beam with clock marks | frozen clock ring |
| gravity_gun | dark violet ball bending the light | pull-in, then burst |
| shield_projector | blue honeycomb disc | honeycomb shatter |
| drone_launcher | small yellow drone | small yellow burst |

Order: one board with all 18 for Dean's approval, then the full art, then the code (`WeaponMatrix.kt`, `drawTracer`), robot game, main.

# Robots
Branch `check/play-*`: 20 emulators, targets in `.github/scripts/stage_list.txt`, table: `python3 docs/tools/robots_report.py`.
Target: `World:stage:weapon:play[:lvl=N][:ab=none|all|bomb..][:abl=N][:skill=child|human|robot][:rules=old][:hp=S][:shift=K][:pr=P][:home=1]`
- `skill=human` with `lvl=` plays like Dean (old rules, Ruins 1, SMG 20, no abilities: 0.8 hits, never dies). Tune difficulty only with it.
- `home=1` leaves to the home screen every 50 s and comes back.
## 30.12 results (hits / deaths, skill=human, new difficulty 32 / shift 2 / 0.5)
Ruins 1 none 6.0/1.7 (first death in the last wave) · Ruins 3 none 13.5/5, all ~1.3/0 · Ruins 5 all 7.3/2.3, none 41/19 · Cloud 4 all 4/0, none 27/12
## Abilities, average hits saved over three sets
shock 50% (free) · turret 36% · freeze 32% · bomb 31% · shield 29% · time slow 14% (4,000) · heal about 0 (3,500)
Trial balance (time slow and heal are in the game since 30.12, the other two are not): time slow 8 s / 30 s: 10.0 -> 5.7 hits; heal every 40 s: 5.7 -> 2.3 deaths; freeze 5 s / 32 s: 4.7 -> 3.3; shield 7 s / 28 s: no change

# Weapon skins (filter)
One 256x256 material per skin works on every weapon. Nothing is repainted per weapon.

- `app/.../ui/game/SkinFilter.kt`: the filter (plain Kotlin): pattern + shade of the painted sprite + rounded panels + relief + trim + gloss + glow + tinted metal. Styles per skin are at the top.
- `app/.../ui/game/WeaponSkin.kt`: loads the material and the masks, called for every sprite by `WeaponMatrixArt`.
- `assets/weapon_skin/skin_<name>.webp`: the material. `assets/weapon_skin/<weapon>/`: one mask per sprite (13 MB in all) + `anchors.txt`.

**New skin:** a flat 256x256 material picture into `tiles/<name>.png` and as `assets/weapon_skin/skin_<name>.webp`, one line in `SkinFilter.STYLES`, an item in `Armory.kt`.
**New weapon:** after its `assets/weapon_<id>` folder is ready: `python3 make_masks.py` (all, about 5 minutes; every weapon votes on where the hands are). Lights/brass/glass that must keep their colour: `KEEP`.
**Preview on a computer:** `kotlinc SkinFilter.kt SkinPreview.kt -include-runtime -d skin.jar`, then `preview.run([("smg","c10_r3","gold")])`.
**Robots:** `Classic:1:smg:play:skin=gold` plays with a skin and logs the time per picture.

Lessons: finger tips look like orange paint, so masks are made offline and the cold-coloured weapons show where fingers are. Orange light on a finger is turned back to skin colour in the filter.

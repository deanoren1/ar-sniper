# מקורות ChatGPT (גיליונות גולמיים, עוד לא מוטמעים במשחק)

כל הקבצים כאן הם הגיליונות המקוריים מ-ChatGPT, שמורים כ-WebP (איכות 92) על הרקע הירוק (#00FF00) או הכחול (#0000FF) שלהם.
שום דבר כאן לא מחובר למשחק. בניית rig2 / boss_anim נעשית בהמשך עם `docs/tools/rig2build.py` ו-`docs/tools/bossbuild.py`.

## מפלצות (פורמט rig2, 4 גיליונות 6x2)
`<עולם>/<מפלצת>/sheet1..4.webp`
- sheet1: סיבוב (turnaround) למעלה + מחזור תנועה מהצד למטה
- sheet2: תנועה אל המצלמה / ממנה
- sheet3: הכנה + פגיעה מלפנים, מוות מהצד
- sheet4: הכנה + פגיעה מהצד, ירייה מלפנים
- `sheet1_old`: גרסה ראשונה שהוחלפה (Spice Octopus, Pinecone Roller). `_b`: גרסה חלופית שנוצרה פעמיים.

| עולם | מפלצות |
|---|---|
| underwater | deep_diver_octopus, tidal_spiker, treasure_creeper, coral_brute, ink_ooze, anchor_gremlin, depth_torpedo, wreck_crawler |
| industrial | warehouse_octopus (1_0), crate_balloon (3_0 + b0-b2: balloon_split.py ואז balloon_clean_industrial.py), crate_creeper (2_0), oil_ooze (2_1), forklift_brute (0_0), conveyor_crawler (0_1), spark_gremlin (4_0), steam_drone (4_1, עפה) (כולם על ירוק) |
| ruins | relic_balloon, urn_creeper, vine_creeper, cursed_idol, rune_spirit, relic_crawler |
| space | astro_octopus, planet_balloon, crater_lurker, satellite_mimic, crystal_creep, mech_alien_brute, ray_gunner, ufo_eye |
| bazaar | spice_octopus, lantern_balloon, carpet_mimic, pot_lurker, stall_bandit, merchant_giant, dart_thrower, magic_carpet_imp |
| candy | gumball_gobbler (במקום gummy_octopus), gumball_balloon, cupcake_lurker, candy_box_mimic, taffy_crawler (במקום licorice_creeper), jawbreaker_brute, sprinkle_gunner, cotton_candy_imp (כולם על ירוק) |
| desert | sand_octopus, sunstone_balloon, dune_lurker, pharaoh_chest_mimic, cactus_creep (כחול), sandstone_golem_brute, mirage_slinger, dust_devil_imp (השאר על ירוק) |
| haunted | phantom_octopus, ghost_lantern_balloon, grave_lurker (כחול), coffin_mimic, shadow_creep, stitched_brute (כחול), hex_slinger (כחול), wisp_wraith |
| volcano | magma_octopus, ember_balloon, lava_lurker, rock_mimic, ash_wraith, obsidian_brute, flame_slinger, cinder_wing (כולם על ירוק) |
| cyber | circuit_brute (0_0), spider_drone (0_1), spike_roller (2_0), cyber_cat (2_1), neon_balloon (3_0 + b0-b2 מ-balloon_split.py, תאים 0/2,0/3,0/5,4/2 תוקנו ידנית), goggle_snail (4_0), hacker_wraith (4_1, עפה) (כולם על ירוק) |
| forest (Rocky Forest) | moss_octopus, spore_balloon, boulder_lurker, stump_mimic, granite_brute, thorn_slinger, pinecone_roller, leafwing_sprite |

## בוסים (פורמט bossbuild, 6 גיליונות 3x2)
`bosses/<בוס>/<בוס>_{idle,prepare,attack1,attack2,hit,death}.webp` + `_design.webp` (העיצוב המאושר).

| בוס | רקע | אבני חן |
|---|---|---|
| classic_behemoth | כחול | כתום |
| glacier_titan | ירוק | כתום |
| neon_overlord | ירוק | כתום (`idle_b` = הגרסה שלא נבחרה) |
| war_titan | כחול | טורקיז |
| magma_king | ירוק | ציאן |
| ironhaul_titan | ירוק | ציאן |
| ruin_colossus | כחול | מגנטה |
| reef_titan | ירוק | ציאן (`attack2_b` חלופה) |
| asterox_prime | ירוק | מגנטה |
| bazaar_jinn | ירוק | ציאן |
| forest_titan | כחול | מגנטה-ורוד (`death_b` = הגרסה השנייה מבחירת A/B) |
| storm_titan | ירוק | צהוב (6/6 גיליונות) |

## רוסטרים
`rosters/`: space, bazaar (+ bazaar_b, הגרסה שלא נבחרה), forest.
אושרו (2026-12-04): candy, desert (desert_roster_v1 = הגרסה הראשונה בגוון חול אחיד), haunted, crystal_cave, pirate, cloud.

## עיצובי בוסים שאושרו (2026-12-04)
`boss_designs/` (Grave King ו-Kraken Captain: נבחרו גרסאות v2): candy_colossus, sand_pharaoh, grave_king, crystal_tyrant, kraken_captain, storm_titan.

## bossbuild
מצבי אבני חן: green, orange, teal (גם לציאן), red, magenta, yellow. הבחירה של 5 הנקודות היא לפי מיקום על הגוף (ראש, כתפיים, אגרופים).
בדיקה על idle של כל 11 הבוסים: Ruin Colossus, Asterox Prime ו-Forest Titan במצב magenta; Bazaar Jinn, Reef Titan, War Titan, Magma King ו-Ironhaul Titan במצב teal; Classic Behemoth, Glacier Titan ו-Neon Overlord במצב orange.

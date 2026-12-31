# SnapBoo design system (v1, 31 Dec 2026)
Made with ChatGPT (chat "הערכת שפה עיצובית") at Dean's request; code: `ui/components/SystemKit.kt`. PROFILE is the reference screen.

- One font: Lilita One. Back button and coin/gem counters are NOT part of the redesign: every screen keeps the ones it had before (Dean, 31 Dec 2026). Only the title pill is new.
- System screens (PROFILE, GOALS, SETTINGS, MULTIPLAYER...): navy, gold title. Shop screens: purple. Same shapes on both. Main menu, maps and worlds keep their own rich art.
- Colours: background #102D67 to #071A42, panel #142B5B, card #1D3C7C to #10234C, border #398DEB, gold #FFC52E (progress, selected), green #35D65C (positive action), purple #8739F5 (premium), muted text #AFC4E9.
- One border per component. Glow only on the selected tab and on a green action.
- Sizes in units of a 941-high screen (`ShopMetrics.u`): panel corner 46, card corner 30, tab 92, bar 74, margins = `m.gutter`.
- White = main text, muted blue = descriptions (sentence case), gold = important numbers.
- Locked things stay readable (art at 80%, lock on a blue-grey button).

Order of work: PROFILE, then GOALS, SETTINGS, MULTIPLAYER, then SHOP / ARMORY (less neon), then the rest.

## v2 (31 Dec 2026, Dean's mockups: main menu, TROPHY ROAD, PROFILE with four tabs, REWARDS, MESSAGES, DAILY QUESTS)
- Art made with ChatGPT (chat "Jungle Background Creation"), cut by `docs/tools/shop_art/cut_hub.py`: `hub_*` backgrounds, monsters and road title, `hi_*` icon set (thick navy outline, 256 px). New icons must match this set.
- Titles are big white letters; screens with a picture behind (`SystemScreen(icon, art)`) put them on a navy plate after an icon. This replaces the gold title pill of v1.
- Gold = chosen / next step (tabs, PLAY, VIEW ROAD, CLAIM on the road). Green = claim or play. Blue = go / open. Purple = rewards and Trophy Road. Red "!" (`AlertDot`) = something waits, never decoration. Green check = done.
- Bars: gold for trophies, green for XP and quests, the label always inside and fitted.
- Lists scroll without arrows; the cut last row shows that there is more (MY WORLDS list, REWARDS, story).
- Every number shown is real (`PlayerHub`). A locked item says how to open it.
- Check every screen with `GalleryShots` on A54, 16:10, 16:9, 21:9, tablet and 4:3.
- AI cards are never a reward: a new player has 2, all others are bought (Dean, 31 Dec 2026).

## v3 (31 Dec 2026, Dean: "compare all screens again, also stage end, victory, defeat")
- Over a battle: `PopupKit.CrestPopup` (navy panel, blue rim, winged crest). Victory = gold/blue crest, defeat = cracked skull on red, pause = blue gear, versus = blasters on purple. Green = go on, blue = second choice, red = leave / delete. The two revives are equal in size.
- Every question or notice: `GameDialog`. No Material AlertDialog anywhere.
- SHOP and ARMORY are blue now (this replaces "shop screens: purple"). Purple stays for premium: AI tickets, epic rarity, TROPHY ROAD.
- Loading shows one line on a plate; step timings only in tests.
- Sounds: `UiSound`. Every button in the menus clicks by itself (listener at the root); in a battle and in dialogs PopButton clicks. EQUIP and UPGRADE have their own sound.
- Main menu monsters: soft painted look WITHOUT a black sticker outline (Dean, 31 Dec 2026). Icons keep their outline.

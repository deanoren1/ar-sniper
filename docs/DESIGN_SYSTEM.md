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

package com.arsniper.ui.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.foundation.clickable
import com.arsniper.ads.ReviveAd
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** the screens over a battle (victory, defeat, pause, banners) and the ones before it (photo, styles, loading). Written by a script: keep one line per shot */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class EndShots {
    @get:Rule val rule = createComposeRule()

    private fun shot(what: String, size: String) {
        val app = RuntimeEnvironment.getApplication()
        PlayerProfile::class.java.getDeclaredField("prefs").apply { isAccessible = true; set(PlayerProfile, null) }
        app.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        PlayerProfile.init(app)
        PlayerProfile.addCoins(13573); PlayerProfile.addDiamonds(243)
        for (st in listOf(ArenaStyle.Classic, ArenaStyle.Tundra)) { for (i in 1..5) PlayerProfile.recordStageStars(st, i, 1 + (i % 3)); PlayerProfile.recordStars(st, 2) }
        val photo = app.assets.open("journey/jungle/s1_photo.jpg").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap()
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Screen(what, photo)
            }
        }
        rule.mainClock.advanceTimeBy(if (what in listOf("clear", "boss", "wave", "enraged")) 100 else 2500)
        rule.waitForIdle()
        if (what == "pause_set") rule.onAllNodesWithText("SETTINGS")[0].performClick()
        if (what == "pause_sure") rule.onAllNodesWithText("RESTART")[0].performClick()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/x_${what}_$size.png")
    }

    @Composable
    private fun Screen(what: String, photo: androidx.compose.ui.graphics.ImageBitmap) {
        val center = Modifier.fillMaxSize()
        when (what) {
            "win" -> End(true)
            "win_next" -> End(true, next = true, trophies = 4, xp = 30)
            "win_boss" -> End(true, next = true, gems = 1, trophies = 36, xp = 180, bonus = "NEW ARENA  +60 COINS   ·   NEW WORLD OPEN: CYBERPUNK")
            "win_own" -> End(true, own = 5, bonus = "FIRST WIN ON THIS PHOTO  +200")
            "over" -> End(false, trophies = -1)
            "over_full" -> End(false, own = 3, trophies = -2, bonus = "NEW ARENA  +60 COINS   ·   FIRST WIN ON THIS PHOTO", poor = true)
            "over_own" -> End(false, own = 3)
            "over_ad" -> End(false, cost = 0)
            "pause", "pause_set", "pause_sure" -> PauseMenu({}, {}, {}, onRecenter = {})
            "clear" -> Box(center, Alignment.Center) { ArenaBanner("WAVE CLEAR!", "+1", 0.7f) }
            "boss" -> Box(center, Alignment.Center) { ArenaBanner("BOSS!", null, 1.2f) }
            "wave" -> Box(center, Alignment.Center) { ArenaBanner("WAVE 2", null, 0.5f) }
            "enraged" -> Box(center, Alignment.Center) { ArenaBanner("ENRAGED!", null, 0.6f) }
            "play" -> com.arsniper.ui.menu.PlayScreen({}, {}, {})
            "choice" -> com.arsniper.ui.arena.PhotoChoiceScreen(onBack = {}, onShop = {}, onPlay = {})
            "styles" -> com.arsniper.ui.arena.PhotoChoiceScreen(startWithStyles = true, onBack = {}, onShop = {}, onPlay = {})
            "select" -> com.arsniper.ui.arena.ArenaSelectScreen(onPick = {}, onBack = {}, onShop = {}, onArmory = {}, onMultiplayer = {})
            "hunt" -> com.arsniper.ui.hunt.HuntShots()
            "hunt_end" -> com.arsniper.ui.hunt.HuntResult("VICTORY!", 48, 31, "MONSTERS", 100) {}
            "draw" -> com.arsniper.ui.hunt.HuntResult("DEFEAT", 12, 31, "RIVAL", 30) {}
            "dialog" -> com.arsniper.ui.components.GameDialogCard("DELETE THIS WORLD?", "The AI world will be deleted from this device and cannot be recovered. It will also be removed from the community. Your original photo stays in your library.", "DELETE", {}, com.arsniper.R.drawable.hi_trash, true, "CANCEL", {})
            "dialog2" -> com.arsniper.ui.components.GameDialogCard("REPORT THIS WORLD?", "Report inappropriate or unsafe content. You can also block its creator so you never see their worlds again.", "REPORT AND BLOCK", {}, com.arsniper.R.drawable.hi_shield, true, "REPORT ONLY", {}, onClose = {})
            "ai" -> AiWorldProgress("Jungle", photo, {})
            "scan" -> com.arsniper.ui.scene.AutoScanOverlay(0.55f, "Looking for hiding places", false)
        }
    }

    @Composable
    private fun End(won: Boolean, next: Boolean = false, own: Int = -1, gems: Int = 0, cost: Int = 3, trophies: Int = 0, xp: Int = 0, bonus: String? = null, poor: Boolean = false) = EndOverlay(
        won = won, stars = 2, score = 1240, wave = 4, diamondsGained = gems, totalCoins = 13573, reviveCost = cost, diamonds = if (poor) 0 else 243,
        onRevive = {}, onRetry = {}, onNext = if (next) ({}) else null, nextLabel = if (gems > 0) "WORLD MAP" else "NEXT STAGE", trophies = trophies, xp = xp, bonusText = bonus, ownBest = own, newRecord = own >= 0 && won,
        onKeepGoing = if (own >= 0) ({}) else null, adRevive = ReviveAd.State.Ready
    )

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun over_full_a54() = shot("over_full", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun win_a54() = shot("win", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun win_boss_a54() = shot("win_boss", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun win_next_a54() = shot("win_next", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun win_own_a54() = shot("win_own", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun over_a54() = shot("over", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun over_own_a54() = shot("over_own", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun over_ad_a54() = shot("over_ad", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun pause_a54() = shot("pause", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun pause_set_a54() = shot("pause_set", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun pause_sure_a54() = shot("pause_sure", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun clear_a54() = shot("clear", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun boss_a54() = shot("boss", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun wave_a54() = shot("wave", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun enraged_a54() = shot("enraged", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun play_a54() = shot("play", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun choice_a54() = shot("choice", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun styles_a54() = shot("styles", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun select_a54() = shot("select", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun hunt_a54() = shot("hunt", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun hunt_end_a54() = shot("hunt_end", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun draw_a54() = shot("draw", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun dialog_a54() = shot("dialog", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun dialog2_a54() = shot("dialog2", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun ai_a54() = shot("ai", "a54")
    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi") fun scan_a54() = shot("scan", "a54")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun over_full_16x10() = shot("over_full", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun over_full_4x3() = shot("over_full", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun win_boss_16x10() = shot("win_boss", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun win_boss_4x3() = shot("win_boss", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun dialog_16x10() = shot("dialog", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun dialog_4x3() = shot("dialog", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun ai_16x10() = shot("ai", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun ai_4x3() = shot("ai", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun styles_16x10() = shot("styles", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun styles_4x3() = shot("styles", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun win_next_16x10() = shot("win_next", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun win_next_4x3() = shot("win_next", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun win_own_16x10() = shot("win_own", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun win_own_4x3() = shot("win_own", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun over_own_16x10() = shot("over_own", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun over_own_4x3() = shot("over_own", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun pause_16x10() = shot("pause", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun pause_4x3() = shot("pause", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun pause_set_16x10() = shot("pause_set", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun pause_set_4x3() = shot("pause_set", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun hunt_16x10() = shot("hunt", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun hunt_4x3() = shot("hunt", "4x3")
    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi") fun choice_16x10() = shot("choice", "16x10")
    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi") fun choice_4x3() = shot("choice", "4x3")

    /** the menu click: once for a press on a button, never for a press on nothing, a blocked empty place or a battle */
    @Test fun menu_clicks() {
        val u = com.arsniper.audio.UiSound
        rule.setContent {
            Box(with(u) { Modifier.fillMaxSize().menuClicks() }) {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.Text("ON", modifier = Modifier.clickable { })
                    androidx.compose.material3.Text("OFF", modifier = with(u) { Modifier.blockTaps() })
                    androidx.compose.material3.Text("PLAIN")
                }
            }
        }
        fun tap(t: String): Int { val b = u.clicks; rule.onAllNodesWithText(t)[0].performTouchInput { down(center); up() }; rule.waitForIdle(); return u.clicks - b }
        u.menus = true
        org.junit.Assert.assertEquals(listOf(1, 0, 0), listOf(tap("ON"), tap("OFF"), tap("PLAIN")))
        u.menus = false
        org.junit.Assert.assertEquals(0, tap("ON"))
        u.menus = true
    }
}

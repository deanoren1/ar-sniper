package com.arsniper.ui.arena

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.arsniper.game.progress.ArenaStyle
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** גלריית MY WORLDS בגלילה: 10 עולמות (תמונות השלבים הרשמיים), למעלה ואחרי גלילה */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GalleryShots {
    @get:Rule val rule = createComposeRule()

    private fun worlds(): List<SavedWorld> {
        val app = RuntimeEnvironment.getApplication()
        val out = ArrayList<SavedWorld>()
        val styles = listOf(ArenaStyle.Jungle, ArenaStyle.Tundra, ArenaStyle.Cyber)
        for (i in 0 until 10) {
            val st = styles[i % styles.size]
            val dir = st.name.lowercase()
            val f = File(app.cacheDir, "w$i.jpg")
            app.assets.open("journey/$dir/s${i % 5 + 1}_photo.jpg").use { inp -> f.outputStream().use { inp.copyTo(it) } }
            out.add(SavedWorld(f, f, st, "k$i"))
        }
        return out
    }

    private fun shot(name: String, scroll: Boolean) {
        val list = worlds()
        rule.setContent {
            MyWorldsGallery(
                worlds = list, photos = emptyList(), favorites = setOf("k1"), initialFilter = "all",
                shareState = { ShareState.Share }, onBack = {}, onPlay = {}, onShare = {}, onDelete = {}, onToggleFavorite = {}
            )
        }
        rule.mainClock.advanceTimeBy(2000)
        rule.waitForIdle()
        if (scroll) {
            rule.onRoot().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.25f) }
            rule.mainClock.advanceTimeBy(2000)
            rule.waitForIdle()
        }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    /** מסך העולם מתוך כפתור ה-AI במסע: רק CREATE ו-QUICK PLAY, במרכז */
    private fun worldShot(name: String, journey: Boolean) {
        val app = RuntimeEnvironment.getApplication()
        com.arsniper.data.PlayerProfile::class.java.getDeclaredField("prefs").apply { isAccessible = true; set(com.arsniper.data.PlayerProfile, null) }
        com.arsniper.data.PlayerProfile.init(app)
        rule.setContent {
            ArenaModeScreen(
                style = ArenaStyle.Jungle, onBack = {}, onShop = {}, onUseLast = {}, onPlayWorld = { _, _, _ -> },
                onCamera = {}, onGalleryImported = {}, journey = journey
            )
        }
        rule.mainClock.advanceTimeBy(2000)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun menuShot(name: String, profile: Boolean, tab: Int = 0, claimed: Boolean = false) {
        val app = RuntimeEnvironment.getApplication()
        com.arsniper.data.PlayerProfile::class.java.getDeclaredField("prefs").apply { isAccessible = true; set(com.arsniper.data.PlayerProfile, null) }
        app.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        com.arsniper.data.PlayerProfile.init(app)
        com.arsniper.data.PlayerProfile.setPlayerName("Dean")
        com.arsniper.data.PlayerProfile.setAvatar(4)
        com.arsniper.data.PlayerProfile.addXp(700)
        com.arsniper.data.PlayerProfile.recordStageStars(ArenaStyle.Classic, 1, 3)
        com.arsniper.data.PlayerProfile.recordStageStars(ArenaStyle.Classic, 2, 2)
        com.arsniper.data.PlayerProfile.recordStageStars(ArenaStyle.Classic, 3, 1)
        com.arsniper.data.PlayerProfile.addTrophies(if (claimed) 330 else 130)
        if (claimed) for (i in 0..2) com.arsniper.data.PlayerProfile.claimRoad(i)
        rule.setContent {
            if (name.startsWith("choose")) com.arsniper.ui.menu.ChooseGameScreen(onBack = {}, onJourney = {}, onClassic = {}, onRandom = {}, onMyWorlds = {}, onShop = {})
            else if (profile) com.arsniper.ui.menu.ProfileScreen(onBack = {}, initialTab = tab, initialPicker = name.contains("avatars"))
            else com.arsniper.ui.menu.MainMenuScreen(onStart = {}, onShop = {}, onMultiplayer = {}, onArmory = {}, onSettings = {}, onStats = {})
        }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_a54() = menuShot("profile_a54", true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_avatars_a54() = menuShot("profile_avatars_a54", true)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun profile_avatars_16x10() = menuShot("profile_avatars_16x10", true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_journey_a54() = menuShot("profile_journey_a54", true, 1, false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_stats_a54() = menuShot("profile_stats_a54", true, 2, false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_claimed_a54() = menuShot("profile_claimed_a54", true, 0, true)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun profile_16x10() = menuShot("profile_16x10", true, 0, false)

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun profile_21x9() = menuShot("profile_21x9", true, 0, true)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun profile_tablet() = menuShot("profile_tablet", true, 0, false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun mainmenu_frame_a54() = menuShot("mainmenu_frame_a54", false, 0, true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi", sdk = [34])
    fun choose_a54() = menuShot("choose_a54", false)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi", sdk = [34])
    fun choose_16x10() = menuShot("choose_16x10", false)

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi", sdk = [34])
    fun choose_21x9() = menuShot("choose_21x9", false)

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi", sdk = [34])
    fun choose_16x9() = menuShot("choose_16x9", false)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
    fun choose_tablet() = menuShot("choose_tablet", false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun mainmenu_a54() = menuShot("mainmenu_a54", false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun world_journey_a54() = worldShot("world_journey_a54", journey = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun world_full_a54() = worldShot("world_full_a54", journey = false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun gallery_a54() = shot("gallery_a54", scroll = false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun gallery_a54_scrolled() = shot("gallery_a54_scrolled", scroll = true)
}

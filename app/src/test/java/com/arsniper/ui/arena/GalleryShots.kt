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

    /** a player in the middle of the game; claimed = the first rewards are taken; empty = a new player */
    private fun menuShot(name: String, what: String, tab: Int = 0, sub: Int = 0, claimed: Boolean = false, empty: Boolean = false) {
        val app = RuntimeEnvironment.getApplication()
        val P = com.arsniper.data.PlayerProfile
        P::class.java.getDeclaredField("prefs").apply { isAccessible = true; set(P, null) }
        app.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        P.init(app)
        com.arsniper.data.PlayerHub.start(0)
        if (!empty) {
            P.setPlayerName("Dean"); P.setAvatar(4); P.addXp(5200); P.addCoins(13573); P.addDiamonds(243)
            for (st in listOf(ArenaStyle.Classic, ArenaStyle.Tundra)) { for (i in 1..5) P.recordStageStars(st, i, 1 + (i % 3)); P.recordStars(st, 2) }
            P.recordStageStars(ArenaStyle.Jungle, 1, 3); P.recordStageStars(ArenaStyle.Jungle, 2, 2)
            P.addTrophies(361)
            repeat(37) { P.addKill() }
            repeat(3) { P.recordRun(true, 5, 900); com.arsniper.data.PlayerHub.stageResult(true) }
            com.arsniper.data.PlayerHub.addPlaySeconds(28 * 3600 + 37 * 60); com.arsniper.data.PlayerHub.addGameCoins(420); com.arsniper.data.PlayerHub.addBoss(); com.arsniper.data.PlayerHub.addAiWorld()
        }
        if (claimed) { for (i in 0..2) P.claimRoad(i); com.arsniper.data.PlayerHub.claimLogin() }
        // a room as the server would describe it
        if (what in listOf("room", "guest", "result")) com.arsniper.coop.CoopClient.testRoom(if (what == "guest") "guest" else "host", if (tab == 3) 1 else if (tab == 2 || what == "result") 4 else 2, if (tab == 2) com.arsniper.coop.RoomSync.Mode.Team else if (tab == 0) com.arsniper.coop.RoomSync.Mode.Time else com.arsniper.coop.RoomSync.Mode.Coop)
        else com.arsniper.coop.CoopClient.testRoom("", 0, com.arsniper.coop.RoomSync.Mode.Coop)
        rule.setContent {
            when (what) {
                "choose" -> com.arsniper.ui.menu.ChooseGameScreen(onBack = {}, onJourney = {}, onClassic = {}, onRandom = {}, onMyWorlds = {}, onShop = {})
                "profile" -> com.arsniper.ui.menu.ProfileScreen(onBack = {}, initialTab = tab, initialSub = sub, onShop = {})
                "road" -> com.arsniper.ui.menu.TrophyRoadScreen(onBack = {}, onShop = {})
                "rewards" -> com.arsniper.ui.menu.RewardsScreen(onBack = {}, onShop = {}, initialTab = tab)
                "messages" -> com.arsniper.ui.menu.MessagesScreen(onBack = {}, onRewards = {}, onShop = {})
                "quests" -> com.arsniper.ui.menu.QuestsScreen(onBack = {}, onPlay = {}, onShop = {})
                "settings" -> com.arsniper.ui.menu.SettingsScreen(onBack = {}, onArtLab = {}, onScanLab = {}, onSceneDebug = {})
                "multi" -> com.arsniper.ui.menu.MultiplayerScreen(onBack = {}, onRoom = { _, _ -> }, onShop = {})
                "join" -> com.arsniper.ui.menu.CoopScreen(onBack = {}, join = true, onStart = { _, _ -> })
                "room", "guest" -> com.arsniper.ui.menu.CoopScreen(onBack = {}, join = true, onStart = { _, _ -> })
                "result" -> com.arsniper.ui.game.VersusShots()
                else -> com.arsniper.ui.menu.MainMenuScreen(onStart = {}, onShop = {}, onMultiplayer = {}, onArmory = {}, onSettings = {}, onStats = {})
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun multi_16x9() = menuShot("multi_16x9", "multi")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun multi_21x9() = menuShot("multi_21x9", "multi")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun multi_tablet() = menuShot("multi_tablet", "multi")

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun multi_4x3() = menuShot("multi_4x3", "multi")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun join_a54() = menuShot("join_a54", "join")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun join_16x10() = menuShot("join_16x10", "join")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun room_16x9() = menuShot("room_16x9", "room", 0)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun room_16x10() = menuShot("room_16x10", "room", 0)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun room_a54() = menuShot("room_a54", "room", 0)

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun room_21x9() = menuShot("room_21x9", "room", 0)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun room_tablet() = menuShot("room_tablet", "room", 0)

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun room_4x3() = menuShot("room_4x3", "room", 0)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun guest_a54() = menuShot("guest_a54", "guest", 1)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun guest_16x10() = menuShot("guest_16x10", "guest", 1)

    @Test @Config(qualifiers = "w832dp-h384dp-land-450dpi")
    fun coop_a54() = menuShot("coop_a54", "room", 1)

    @Test @Config(qualifiers = "w800dp-h500dp-land-320dpi")
    fun coop_16x10() = menuShot("coop_16x10", "room", 1)

    @Test @Config(qualifiers = "w800dp-h600dp-land-320dpi")
    fun coop_4x3() = menuShot("coop_4x3", "room", 1)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun team_a54() = menuShot("team_a54", "room", 2)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun team_16x10() = menuShot("team_16x10", "room", 2)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun alone_a54() = menuShot("alone_a54", "room", 3)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun alone_16x10() = menuShot("alone_16x10", "room", 3)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun result_a54() = menuShot("result_a54", "result")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun result_16x10() = menuShot("result_16x10", "result")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun home_a54() = menuShot("home_a54", "home")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_a54() = menuShot("profile_a54", "profile")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun road_a54() = menuShot("road_a54", "road", claimed = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun quests_a54() = menuShot("quests_a54", "quests")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun home_16x10() = menuShot("home_16x10", "home")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun profile_16x10() = menuShot("profile_16x10", "profile")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun road_16x10() = menuShot("road_16x10", "road", claimed = true)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun quests_16x10() = menuShot("quests_16x10", "quests")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun home_16x9() = menuShot("home_16x9", "home")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun profile_16x9() = menuShot("profile_16x9", "profile")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun road_16x9() = menuShot("road_16x9", "road", claimed = true)

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun quests_16x9() = menuShot("quests_16x9", "quests")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun home_21x9() = menuShot("home_21x9", "home")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun profile_21x9() = menuShot("profile_21x9", "profile")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun road_21x9() = menuShot("road_21x9", "road", claimed = true)

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun quests_21x9() = menuShot("quests_21x9", "quests")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun home_tablet() = menuShot("home_tablet", "home")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun profile_tablet() = menuShot("profile_tablet", "profile")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun road_tablet() = menuShot("road_tablet", "road", claimed = true)

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun quests_tablet() = menuShot("quests_tablet", "quests")

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun home_4x3() = menuShot("home_4x3", "home")

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun profile_4x3() = menuShot("profile_4x3", "profile")

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun road_4x3() = menuShot("road_4x3", "road", claimed = true)

    @Test @Config(qualifiers = "w1024dp-h768dp-land-mdpi")
    fun quests_4x3() = menuShot("quests_4x3", "quests")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_stats_a54() = menuShot("profile_stats_a54", "profile", 1)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_story_a54() = menuShot("profile_story_a54", "profile", 2)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun custom_avatar_a54() = menuShot("custom_avatar_a54", "profile", 3)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun rewards_a54() = menuShot("rewards_a54", "rewards")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun messages_a54() = menuShot("messages_a54", "messages")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun settings_a54() = menuShot("settings_a54", "settings")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun multi_a54() = menuShot("multi_a54", "multi")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun profile_stats_16x10() = menuShot("profile_stats_16x10", "profile", 1)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun profile_story_16x10() = menuShot("profile_story_16x10", "profile", 2)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun custom_avatar_16x10() = menuShot("custom_avatar_16x10", "profile", 3)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun rewards_16x10() = menuShot("rewards_16x10", "rewards")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun messages_16x10() = menuShot("messages_16x10", "messages")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun settings_16x10() = menuShot("settings_16x10", "settings")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun multi_16x10() = menuShot("multi_16x10", "multi")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_worlds_a54() = menuShot("profile_worlds_a54", "profile", 2, 1)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun custom_frame_a54() = menuShot("custom_frame_a54", "profile", 3, 1)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun custom_title_a54() = menuShot("custom_title_a54", "profile", 3, 2)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun custom_badge_a54() = menuShot("custom_badge_a54", "profile", 3, 3)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun custom_color_a54() = menuShot("custom_color_a54", "profile", 3, 4)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun rewards_goals_a54() = menuShot("rewards_goals_a54", "rewards", 1)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun rewards_history_a54() = menuShot("rewards_history_a54", "rewards", 2, claimed = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun home_new_a54() = menuShot("home_new_a54", "home", empty = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun profile_new_a54() = menuShot("profile_new_a54", "profile", empty = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun road_new_a54() = menuShot("road_new_a54", "road", empty = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi", sdk = [34])
    fun choose_a54() = menuShot("choose_a54", "choose")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi", sdk = [34])
    fun choose_16x10() = menuShot("choose_16x10", "choose")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi", sdk = [34])
    fun choose_21x9() = menuShot("choose_21x9", "choose")

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi", sdk = [34])
    fun choose_16x9() = menuShot("choose_16x9", "choose")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi", sdk = [34])
    fun choose_tablet() = menuShot("choose_tablet", "choose")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun world_journey_a54() = worldShot("world_journey_a54", journey = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun world_full_a54() = worldShot("world_full_a54", journey = false)

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun gallery_16x10() = shot("gallery_16x10", scroll = false)

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun gallery_21x9() = shot("gallery_21x9", scroll = false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun gallery_a54() = shot("gallery_a54", scroll = false)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun gallery_a54_scrolled() = shot("gallery_a54_scrolled", scroll = true)
}

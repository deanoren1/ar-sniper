package com.arsniper.ui.journey

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

/**
 * The Frozen Tundra stage map at real phone sizes, in the mockup's state:
 * stage 1 three stars, stages 2 and 3 two stars, stage 4 next to play, the boss locked.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class JourneyShots {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, fresh: Boolean = false, plainOnly: Boolean = false, style: ArenaStyle = ArenaStyle.Tundra) {
        val app = RuntimeEnvironment.getApplication()
        // a new Robolectric app per test, but PlayerProfile keeps the previous test's prefs object: start clean
        PlayerProfile::class.java.getDeclaredField("prefs").apply { isAccessible = true; set(PlayerProfile, null) }
        app.getSharedPreferences("profile", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        PlayerProfile.init(app)
        if (!fresh) {
            PlayerProfile.recordStageStars(ArenaStyle.Tundra, 1, 3)
            PlayerProfile.recordStageStars(ArenaStyle.Tundra, 2, 2)
            PlayerProfile.recordStageStars(ArenaStyle.Tundra, 3, 2)
            for (s in 1..3) PlayerProfile.markStageRevealed(ArenaStyle.Tundra, s)
        }
        rule.setContent {
            WorldJourneyScreen(style = style, onBack = {}, onShop = {}, onPlayStage = {}, onMyPhotos = {}, plainOnly = plainOnly)
        }
        rule.mainClock.advanceTimeBy(3000)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_a54() = shot("journey_a54")

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_a54_new() = shot("journey_a54_new", fresh = true)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_jungle_a54() = shot("journey_jungle_a54", fresh = true, style = ArenaStyle.Jungle)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_toxic_a54() = shot("journey_toxic_a54", fresh = true, style = ArenaStyle.Toxic)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_classic_a54() = shot("journey_classic_a54", fresh = true, style = ArenaStyle.Classic)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_cyber_a54() = shot("journey_cyber_a54", fresh = true, style = ArenaStyle.Cyber)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_military_a54() = shot("journey_military_a54", fresh = true, style = ArenaStyle.Military)

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun journey_a54_plain() = shot("journey_a54_plain", plainOnly = true)

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun journey_16x9() = shot("journey_16x9")

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun journey_21x9() = shot("journey_21x9")

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun journey_16x10() = shot("journey_16x10")

    /** בדיקה: שלב רשמי נטען עם הניתוח המוכן (בלי ניתוח במכשיר). התוצאה נכתבת לקובץ שמתפרסם עם התמונות */
    @Test
    fun stage_cache_check() {
        val app = RuntimeEnvironment.getApplication()
        val out = StringBuilder()
        for (style in listOf(ArenaStyle.Tundra, ArenaStyle.Jungle)) for (stage in 1..5) {
            try {
                val file = com.arsniper.data.StageAssets.install(app, style, stage)
                if (file == null) { out.append("$style s$stage: install null\n"); continue }
                com.arsniper.data.PhotoLibrary.select(app, file)
                val cur = com.arsniper.data.PhotoRepository.currentFile(app)
                val key = com.arsniper.ml.AnalysisCache.keyFor(cur!!)
                val bin = com.arsniper.ml.AnalysisCache.fileFor(app.filesDir, key)
                val exists = bin.exists(); val len = bin.length()
                val a = com.arsniper.ml.AnalysisCache.load(app.filesDir, key)
                out.append("$style s$stage key=$key bin=$exists/$len load=${a?.let { "${it.width}x${it.height}" }}\n")
            } catch (e: Throwable) { out.append("$style s$stage ERROR $e\n") }
        }
        out.append("assets: " + (app.assets.list("journey/tundra")?.joinToString() ?: "null") + "\n")
        try { app.assets.open("journey/tundra/s3_photo.bin.gz").use { out.append("open gz ok ${it.available()}\n") } } catch (e: Throwable) { out.append("open gz: $e\n") }
        try { app.assets.open("journey/tundra/s3_photo.bin").use { out.append("open bin ok ${it.available()}\n") } } catch (e: Throwable) { out.append("open bin: $e\n") }
        java.io.File("build/shots").mkdirs()
        java.io.File("build/shots/stage_check.txt").writeText(out.toString())
    }

    /** מחבואים אוטומטיים לכל שלב רשמי (בלי ליטוש): נכתבים לקובץ לבדיקה ולבחירה ידנית */
    @Test
    fun stage_spots_dump() {
        val app = RuntimeEnvironment.getApplication()
        val out = StringBuilder()
        for (style in listOf(ArenaStyle.Tundra, ArenaStyle.Jungle, ArenaStyle.Toxic, ArenaStyle.Cyber, ArenaStyle.Military)) for (stage in 1..5) {
            try {
                val file = com.arsniper.data.StageAssets.install(app, style, stage) ?: continue
                val key = com.arsniper.ml.AnalysisCache.keyFor(file)
                val a = com.arsniper.ml.AnalysisCache.load(app.filesDir, key) ?: run { out.append("${style.stageKey} s$stage NOANALYSIS\n"); null } ?: continue
                com.arsniper.ml.SceneSession.set(a, null)
                for (sp in com.arsniper.ml.SceneSession.spots) {
                    val name = com.arsniper.ml.Ade20kClasses.NAMES.getOrNull(sp.classIndex) ?: "?"
                    out.append("${style.stageKey} s$stage ${sp.id} ${sp.kind} $name ${sp.minX} ${sp.minY} ${sp.maxX} ${sp.maxY} ${sp.depth} ${com.arsniper.game.spots.HidingSpotFinder.standsOnFloor(a, sp)}\n")
                }
            } catch (e: Throwable) { out.append("${style.stageKey} s$stage ERROR $e\n") }
        }
        java.io.File("build/shots").mkdirs()
        java.io.File("build/shots/stage_spots.txt").writeText(out.toString())
    }
}

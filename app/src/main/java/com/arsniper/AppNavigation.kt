package com.arsniper

import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.arsniper.data.PhotoLibrary
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.ui.menu.PlayScreen
import com.arsniper.ui.arena.ArenaSelectScreen
import com.arsniper.ui.capture.CaptureScreen
import com.arsniper.ui.game.GameScreen
import com.arsniper.ui.review.ReviewScreen
import com.arsniper.ui.scene.SceneScreen
import com.arsniper.ui.shop.ShopScreen
import com.arsniper.ui.menu.ArtLabScreen
import com.arsniper.ui.menu.MainMenuScreen
import com.arsniper.ui.menu.ScanLabScreen
import com.arsniper.ui.menu.SettingsScreen

enum class Screen { Start, ChooseGame, WorldJourney, WorldPlay, ArenaMode, Play, PanoView, Capture, Review, Scene, Arena, Game, Shop, Armory, Multiplayer, Settings, Stats, ArtLab, ScanLab, SceneDebug, Coop, CrystalHunt, Profile, StageLab, PhotoChoice, Road, Rewards, Messages, Quests }

@Composable
fun AppNavigation() {
    val context = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.Start) }
    // מסך הבחירה נפתח מכפתור ה-AI על תמונה ב-MY WORLDS: ישר לבחירת סגנון, והחזרה לגלריה
    var convert by rememberSaveable { mutableStateOf(false) }
    // כפתור/מחוות חזרה מחזיר למסך הפתיחה
    var arenaIndex by rememberSaveable { mutableStateOf(0) }
    // משחק משותף: "host" / "guest" בזמן משחק, אחרת ריק
    var coopRole by rememberSaveable { mutableStateOf("") }
    // בחירת ארנה לפני הניתוח: יצירת עולם ה-AI מתחילה מיד ורצה במקביל לניתוח
    var arenaFirst by rememberSaveable { mutableStateOf(false) }
    // אחרי שהמערכת סגרה את האפליקציה ברקע ופתחה אותה במסך המשחק, הניתוח בזיכרון נעלם: חוזרים פעם אחת למסך הניתוח (מהמטמון)
    var restoreTried by rememberSaveable { mutableStateOf(false) }
    // הארנה כבר נבחרה (מסך אופן המשחק): אחרי צילום/בחירת תמונה והסקירה ממשיכים ישר לניתוח, בלי לבחור ארנה שוב
    var modeArena by rememberSaveable { mutableStateOf(false) }
    // המפה נפתחה ממסך הפתיחה (ולא אחרי בחירת תמונה): בחירת ארנה מובילה למסך אופן המשחק
    var mapFromStart by rememberSaveable { mutableStateOf(false) }
    // מאיזה כפתור במסך הראשי נפתח מסך ("shop" / "multi" / "armory"), כדי שהחזרה תחזור למסך הראשי. ריק = נפתח ממסך אחר
    var fromMain by rememberSaveable { mutableStateOf("") }
    // לשונית פתיחה בחנות המטבעות: 0 מטבעות, 1 יהלומים
    var shopTab by rememberSaveable { mutableStateOf(0) }
    // the screens around the profile: which tab opens, and where BACK leads
    var profileTab by rememberSaveable { mutableStateOf(0) }
    var rewardsTab by rememberSaveable { mutableStateOf(0) }
    var hubBack by rememberSaveable { mutableStateOf(Screen.Start) }
    // the shop opened from one of them: BACK returns there
    var shopBack by rememberSaveable { mutableStateOf(Screen.Start) }
    // ה-CO-OP נפתח מדף המולטיפלייר (ולא מההגדרות): החזרה אליו
    var coopFromMulti by rememberSaveable { mutableStateOf(false) }
    // צילום/גלריה מתוך לובי ה-CO-OP: אותו מסלול סריקה רגיל (סקירה וניתוח), ובסיומו חוזרים ללובי עם התמונה החדשה נבחרת
    // the room: which game it opens with, and whether a code is typed instead of opening a room
    var roomMode by rememberSaveable { mutableStateOf(com.arsniper.coop.RoomSync.Mode.Coop) }
    var roomJoin by rememberSaveable { mutableStateOf(false) }
    var coopPick by rememberSaveable { mutableStateOf(false) }
    var coopPreselect by rememberSaveable { mutableStateOf(false) }
    // מצב שנבחר במסך CHOOSE YOUR GAME: "journey" / "classic" / "random" / "worlds". ריק = לא נפתח משם
    var chosenMode by rememberSaveable { mutableStateOf("") }
    // שלב במסע העולם שמשחקים עכשיו (1..5), 0 = לא במסע. בסוף המשחק חוזרים למפת העולם
    var journeyStage by rememberSaveable { mutableStateOf(0) }
    /** שלב מעבדה (כלי יוצר) שמשוחק עכשיו, 0 = לא */
    var labStage by rememberSaveable { mutableStateOf(0) }
    // a new photo on its way to the game: fixed by hand (EDIT PHOTO), and whether the scan screen came from it
    var editPhoto by rememberSaveable { mutableStateOf(false) }
    var fromReview by rememberSaveable { mutableStateOf(false) }
    // עורך הסצנה נפתח מכפתור EDIT במעבדת השלבים: בסיום חוזרים למעבדה
    var editFromLab by rememberSaveable { mutableStateOf(false) }
    fun currentStyle() = ArenaStyle.values()[arenaIndex.coerceIn(0, ArenaStyle.values().size - 1)]
    fun journeyWorld() = mapFromStart && com.arsniper.game.progress.JourneyStages.hasStages(currentStyle())
    fun goScene() {
        restoreTried = false
        if (coopPick) { screen = Screen.Scene; return }
        if (coopRole.isNotEmpty()) { screen = Screen.Scene; return }
        if (modeArena) {
            modeArena = false
            val style = ArenaStyle.values()[arenaIndex.coerceIn(0, ArenaStyle.values().size - 1)]
            // שלב רשמי: העולם שלו מוכן, אף פעם לא יוצרים עולם AI
            if (journeyStage == 0 && labStage == 0) com.arsniper.ml.AiWorldWorker.startFor(context, style)
            arenaFirst = true
            screen = Screen.Scene
            return
        }
        // קודם הניתוח (כדי להזהיר על תמונה בלי מחבואים לפני שיורד כרטיס), ואז הבחירה: התמונה בחינם או עולם AI בכרטיס
        arenaFirst = false
        screen = Screen.Scene
    }

    /**
     * אחרי צילום או בחירה מהגלריה: תמיד עוברים במסך סריקת הדמויות שמסיר אנשים, גם בעולם AI
     * (ה-AI לא מסיר אנשים באופן אמין, ודין ביקש את הסריקה כמו שהייתה).
     */
    fun afterPhotoPicked() {
        editPhoto = false
        screen = Screen.Review
    }



    // בדיקת שלבים באמולטור: פותח ישר את השלב (או את מפת העולם)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        val name = StageTest.world ?: return@LaunchedEffect
        if (name == "Remove") {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val bmp = context.assets.open("journey/classic/s2_photo.jpg").use { android.graphics.BitmapFactory.decodeStream(it) }.let { android.graphics.Bitmap.createBitmap(it, 0, 0, it.height * 5 / 4, it.height) }.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                com.arsniper.data.PhotoRepository.save(context, bmp)
                val mask = com.arsniper.ml.PersonMask(bmp.width, bmp.height, BooleanArray(bmp.width * bmp.height))
                mask.paintCircle((bmp.width * 0.06f).toInt(), (bmp.height * 0.94f).toInt(), bmp.height / 20, true)
                fun say(t: String) { android.util.Log.e("REMOVETEST", t) }
                try {
                    val t0 = System.currentTimeMillis()
                    com.arsniper.ml.ModelStore.ensureTipsModel(context) { _, _ -> }; com.arsniper.ml.ModelStore.ensureSamModels(context) { _, _, _ -> }
                    say("models ready ${System.currentTimeMillis() - t0} ms, small=${com.arsniper.ml.ModelStore.smallReady(context)}")
                    com.arsniper.ml.PhotoPrep.warm(context); kotlinx.coroutines.delay(12_000)
                    kotlinx.coroutines.GlobalScope.launch { repeat(200) { kotlinx.coroutines.delay(10_000); say("times " + com.arsniper.ml.MlSpeed.report(context) + " at " + (System.currentTimeMillis() - t0)) } }
                    fun vm() = java.io.File("/proc/self/status").readLines().filter { it.startsWith("VmSize") || it.startsWith("VmRSS") }.joinToString(" ") { it.replace(Regex("\\s+"), " ") }
                    for (leak in listOf(false, true)) { com.arsniper.ml.SceneSegmenter.LEAK = leak; for (k in 1..8) {
                        val m = com.arsniper.ml.SceneSegmenter(com.arsniper.ml.ModelStore.readyTips(context)); m.close(); System.gc(); say("cycle leak=$leak $k ${vm()}") } }
                    com.arsniper.ml.SceneSegmenter.LEAK = false
                    if (StageTest.stage == 2) {
                        com.arsniper.ml.PhotoPrep.start(context); kotlinx.coroutines.delay(200_000)
                        val sam = com.arsniper.ml.PhotoPrep.yieldTo(); say("sam handed over ${sam != null}"); sam?.segment(0.27f, 0.78f); sam?.close()
                        val out = bmp; for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (mask.data[y * bmp.width + x]) bmp.setPixel(x, y, 0xFF808080.toInt())
                        val before = com.arsniper.ml.AnalysisCache.keyFor(com.arsniper.data.PhotoRepository.currentFile(context)!!)
                        com.arsniper.data.PhotoRepository.keepOriginal(context); com.arsniper.data.PhotoRepository.save(context, out); com.arsniper.data.PhotoRepository.bindOriginal(context)
                        com.arsniper.ml.PhotoPrep.cleaned(context, mask, before)
                        val dir = java.io.File(context.getExternalFilesDir(null), "botwide").apply { mkdirs() }
                        java.io.File(dir, "Removed.jpg").outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
                        say("cleaned"); fromReview = true; goScene(); return@withContext
                    }
                } catch (e: Throwable) { say("FAILED " + android.util.Log.getStackTraceString(e)) }
                screen = Screen.Review
            }
            return@LaunchedEffect
        }
        if (name == "Profile") { profileTab = StageTest.stage; screen = Screen.Profile; return@LaunchedEffect }
        Screen.values().firstOrNull { it.name == name && it in listOf(Screen.Road, Screen.Rewards, Screen.Messages, Screen.Quests, Screen.Settings, Screen.Multiplayer) }?.let { screen = it; return@LaunchedEffect }
        // צילומי מסך: Choice:0 = PLAY MY PHOTO / CREATE AI WORLD (Styles:0 = בחירת הסגנון), Worlds:0 = MY WORLDS
        if (name == "NewPhoto") { chosenMode = "classic"; screen = Screen.Play; return@LaunchedEffect }
        if (name == "ChooseGame") { screen = Screen.ChooseGame; return@LaunchedEffect }
        if (name == "Worlds") {
            // עולם לדוגמה עם שיא, כדי לראות כרטיס עם גביע
            com.arsniper.data.StageAssets.install(context, ArenaStyle.Jungle, 3)?.let { f ->
                val key = com.arsniper.ml.AnalysisCache.keyFor(f)
                val src = com.arsniper.ml.AiWorldWorker.sourceFile(context, key)
                if (!src.exists()) f.copyTo(src)
                PlayerProfile.recordOwnBest("${key}_${ArenaStyle.Jungle.name}", 12)
            }
            com.arsniper.data.StageAssets.install(context, ArenaStyle.Classic, 1)?.let { f ->
                PhotoLibrary.select(context, f)
                PhotoLibrary.addCurrent(context, finalizing = true)
            }
            chosenMode = "worlds"; screen = Screen.ArenaMode; return@LaunchedEffect
        }
        if (name == "Choice" || name == "Styles") {
            val file = com.arsniper.data.StageAssets.install(context, ArenaStyle.Classic, 1) ?: return@LaunchedEffect
            chosenMode = "classic"
            PhotoLibrary.select(context, file)
            PhotoLibrary.clearPending(context)
            com.arsniper.pano.PanoramaStore.clearPendingGame(context)
            goScene()
            return@LaunchedEffect
        }
        if (name == "Lab") {
            val n = StageTest.stage
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.arsniper.data.StageAssets.prefetchLab(context, n) }
            val file = com.arsniper.data.StageAssets.installLab(context, n) ?: return@LaunchedEffect
            journeyStage = 0
            labStage = n
            arenaIndex = ArenaStyle.Classic.ordinal
            PhotoLibrary.select(context, file)
            PhotoLibrary.clearPending(context)
            com.arsniper.pano.PanoramaStore.clearPendingGame(context)
            modeArena = true
            goScene()
            return@LaunchedEffect
        }
        val style = ArenaStyle.values().firstOrNull { it.name == name } ?: return@LaunchedEffect
        arenaIndex = style.ordinal
        if (StageTest.stage == 0) {
            chosenMode = "journey"
            mapFromStart = true
            screen = Screen.WorldJourney
        } else {
            val file = com.arsniper.data.StageAssets.install(context, style, StageTest.stage) ?: return@LaunchedEffect
            journeyStage = StageTest.stage
            PhotoLibrary.select(context, file)
            PhotoLibrary.clearPending(context)
            com.arsniper.pano.PanoramaStore.clearPendingGame(context)
            modeArena = true
            goScene()
        }
    }

    // המסכים שבהם בוחרים עולם או שלב: arenaFirst שייך רק לטעינת משחק. יציאה באמצע טעינה השאירה אותו דלוק, ואז בחירת
    // העולם הבא לקחה את התמונה של השלב הקודם ויצרה ממנה עולם AI (קרה לדין: הבוס של INDUSTRIAL בתוך RUINS)
    androidx.compose.runtime.LaunchedEffect(screen) {
        if (screen != Screen.Review && screen != Screen.Scene) { editPhoto = false; fromReview = false }
        if (screen != Screen.Review && screen != Screen.Scene && screen != Screen.Capture && screen != Screen.PanoView) com.arsniper.ml.PhotoPrep.cancel()
        if (screen == Screen.Arena || screen == Screen.WorldJourney || screen == Screen.StageLab || screen == Screen.Start) arenaFirst = false
    }

    val shopFrom = { from: Screen -> fromMain = "hub"; shopBack = from; shopTab = 0; screen = Screen.Shop }
    BackHandler(enabled = screen != Screen.Start) {
        screen = when (screen) {
            Screen.Game -> if (coopRole.isNotEmpty()) Screen.Coop else if (labStage > 0) Screen.StageLab else if (journeyStage > 0) Screen.WorldJourney else Screen.Arena
            Screen.ArenaMode -> { modeArena = false; if (chosenMode == "worlds") Screen.ChooseGame else if (journeyWorld()) Screen.WorldJourney else Screen.Arena }
            Screen.WorldJourney -> { journeyStage = 0; Screen.Arena }
            Screen.Capture, Screen.Review, Screen.Scene, Screen.PanoView -> if (coopPick) { coopPick = false; Screen.Coop } else if (labStage > 0) Screen.StageLab else if (journeyStage > 0) { modeArena = false; Screen.WorldJourney } else if (modeArena && chosenMode == "random") { modeArena = false; Screen.WorldPlay } else if (modeArena) Screen.ArenaMode else if (convert) Screen.ArenaMode else Screen.Play
            Screen.Play -> if (chosenMode == "classic") Screen.ChooseGame else if (chosenMode == "worlds") Screen.ArenaMode else Screen.Start
            Screen.PhotoChoice -> if (convert) Screen.ArenaMode else Screen.Play
            Screen.ChooseGame -> { chosenMode = ""; Screen.Start }
            Screen.WorldPlay -> Screen.ChooseGame
            Screen.SceneDebug -> if (editFromLab) { editFromLab = false; Screen.StageLab } else Screen.Settings
            Screen.Arena -> if (mapFromStart) (if (chosenMode == "journey") Screen.ChooseGame else Screen.Start) else Screen.Play
            Screen.Coop -> if (coopFromMulti) Screen.Multiplayer else Screen.Settings
            Screen.Multiplayer -> if (fromMain == "multi") Screen.Start else Screen.Arena
            Screen.CrystalHunt -> Screen.Multiplayer
            Screen.Armory -> if (fromMain == "armory") Screen.Start else if (fromMain == "profile") Screen.Profile else Screen.Shop
            Screen.Road, Screen.Rewards -> hubBack
            Screen.Shop -> if (fromMain == "hub") shopBack else if (fromMain == "choice") Screen.PhotoChoice else if (fromMain == "journey") Screen.WorldJourney else if (fromMain == "choose") Screen.ChooseGame else if (fromMain == "shop") Screen.Start else if (mapFromStart) (if (modeArena) Screen.ArenaMode else Screen.Arena) else Screen.Start
            else -> Screen.Start
        }
    }

    // סקין: כשבוחרים נשק או סקין, כל הזוויות שלו מוכנות ברקע עוד לפני הקרב
    val skinNow = com.arsniper.data.PlayerProfile.armorySkin
    val weaponNow = com.arsniper.data.PlayerProfile.armoryWeapon
    androidx.compose.runtime.LaunchedEffect(skinNow, weaponNow) {
        kotlinx.coroutines.delay(1500)
        com.arsniper.ui.game.WeaponSkin.prepare(context, com.arsniper.ui.game.WeaponMatrixArt.dirOf(context, weaponNow), skinNow)
    }

    // בתפריטים: Mission Ready (Dean בחר); בקרב היהלומים אין מוזיקת תפריט; במשחק GameScreen בוחר את קטע העולם
    androidx.compose.runtime.LaunchedEffect(screen) {
        com.arsniper.audio.UiSound.menus = screen != Screen.Game && screen != Screen.CrystalHunt
        when (screen) {
            Screen.Game -> Unit
            Screen.CrystalHunt -> com.arsniper.audio.Music.stopTrack()
            else -> com.arsniper.audio.Music.playMenu(context)
        }
    }
    when (screen) {
        Screen.Start -> MainMenuScreen(
            onStart = { screen = Screen.ChooseGame },
            onShop = { tab -> fromMain = "shop"; shopTab = tab; screen = Screen.Shop },
            onMultiplayer = { fromMain = "multi"; screen = Screen.Multiplayer },
            onArmory = { fromMain = "armory"; screen = Screen.Armory },
            onSettings = { screen = Screen.Settings },
            onStats = { profileTab = 1; screen = Screen.Profile },
            onProfile = { profileTab = 0; screen = Screen.Profile },
            onRoad = { hubBack = Screen.Start; screen = Screen.Road },
            onMessages = { screen = Screen.Messages },
            onQuests = { screen = Screen.Quests },
            onContinue = {
                // the next stage of the journey, as if it was chosen on the world's map
                val next = com.arsniper.data.PlayerHub.next()
                val file = com.arsniper.data.StageAssets.install(context, next.style, next.stage)
                labStage = 0; chosenMode = "journey"; mapFromStart = true; coopPick = false; convert = false
                arenaIndex = next.style.ordinal
                if (file != null) {
                    journeyStage = next.stage
                    PhotoLibrary.select(context, file)
                    PhotoLibrary.clearPending(context)
                    com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                    modeArena = true
                    goScene()
                } else { journeyStage = 0; screen = Screen.WorldJourney }
            }
        )
        Screen.Profile -> com.arsniper.ui.menu.ProfileScreen(
            onBack = { profileTab = 0; screen = Screen.Start },
            initialTab = profileTab,
            onRoad = { profileTab = 0; hubBack = Screen.Profile; screen = Screen.Road },
            onArmory = { profileTab = 0; fromMain = "profile"; screen = Screen.Armory },
            onGoals = { profileTab = 0; hubBack = Screen.Profile; rewardsTab = 1; screen = Screen.Rewards },
            onShop = { shopFrom(Screen.Profile) }
        )
        Screen.Road -> com.arsniper.ui.menu.TrophyRoadScreen(onBack = { screen = hubBack }, onShop = { shopFrom(Screen.Road) })
        Screen.Rewards -> com.arsniper.ui.menu.RewardsScreen(onBack = { screen = hubBack }, onShop = { shopFrom(Screen.Rewards) }, initialTab = rewardsTab)
        Screen.Messages -> com.arsniper.ui.menu.MessagesScreen(onBack = { screen = Screen.Start }, onRewards = { hubBack = Screen.Messages; rewardsTab = 0; screen = Screen.Rewards }, onShop = { shopFrom(Screen.Messages) })
        Screen.Quests -> com.arsniper.ui.menu.QuestsScreen(onBack = { screen = Screen.Start }, onPlay = { screen = Screen.ChooseGame }, onRewards = { hubBack = Screen.Quests; rewardsTab = 0; screen = Screen.Rewards }, onShop = { shopFrom(Screen.Quests) })
        Screen.ChooseGame -> com.arsniper.ui.menu.ChooseGameScreen(
            onBack = { chosenMode = ""; screen = Screen.Start },
            onJourney = { journeyStage = 0; labStage = 0; chosenMode = "journey"; arenaFirst = false; mapFromStart = true; screen = Screen.Arena },
            onClassic = { convert = false; journeyStage = 0; labStage = 0; chosenMode = "classic"; arenaFirst = false; mapFromStart = false; screen = Screen.Play },
            onRandom = { journeyStage = 0; labStage = 0; chosenMode = "random"; screen = Screen.WorldPlay },
            // MY WORLDS: הגלריה המלאה (קטגוריות, מועדפים, שיתוף, מחיקה), כמו מתוך מסך הארנה
            onMyWorlds = { journeyStage = 0; labStage = 0; chosenMode = "worlds"; mapFromStart = false; modeArena = false; screen = Screen.ArenaMode },
            onShop = { fromMain = "choose"; shopTab = 0; screen = Screen.Shop }
        )
        Screen.WorldPlay -> com.arsniper.ui.menu.WorldPlayScreen(
            random = chosenMode == "random",
            onBack = { screen = Screen.ChooseGame },
            onPlay = { file, worldStyle ->
                // כמו "שחק עולם" במסך הארנה: העולם כבר במטמון, הניתוח רץ על התמונה המקורית
                arenaIndex = worldStyle.ordinal
                PhotoLibrary.select(context, file)
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                modeArena = true
                // עולם שמור כבר עבר סקירה כשנוצר (גם כשנשאר רק קובץ המקור שלו); סקירה הייתה שומרת את התמונה מחדש ומאבדת את הניתוח
                if (PhotoLibrary.isReviewed(file) || file.name.startsWith("src_")) { goScene() } else { screen = Screen.Review }
            }
        )
        Screen.Play -> PlayScreen(
            onBack = { if (chosenMode == "classic") screen = Screen.ChooseGame else if (chosenMode == "worlds") screen = Screen.ArenaMode else if (mapFromStart) { arenaFirst = false; screen = Screen.Arena } else screen = Screen.Start },
            onTakePhoto = { PhotoLibrary.clearPending(context); com.arsniper.pano.PanoramaStore.clearPendingGame(context); screen = Screen.Capture },
            onGalleryPicked = { com.arsniper.pano.PanoramaStore.clearPendingGame(context); screen = Screen.Review }
        )
        Screen.Capture -> CaptureScreen(
            onPhotoCaptured = { com.arsniper.pano.PanoramaStore.clearPendingGame(context); afterPhotoPicked() },
            onBack = { screen = if (coopPick) { coopPick = false; Screen.Coop } else if (modeArena) Screen.ArenaMode else Screen.Play },
            onGalleryPicked = { afterPhotoPicked() },
            onPanorama = { screen = Screen.PanoView }
        )
        Screen.PanoView -> com.arsniper.ui.capture.PanoViewScreen(
            onBack = { screen = if (coopPick) { coopPick = false; Screen.Coop } else if (modeArena) Screen.ArenaMode else Screen.Play },
            onPlay = { screen = Screen.Review }
        )
        Screen.Review -> ReviewScreen(
            onContinue = {
                // a panorama is changed after this screen, so it can not come back here
                fromReview = com.arsniper.pano.PanoramaStore.pendingGame(context) == null
                try { com.arsniper.pano.PanoGame.finalizeReview(context) } catch (e: Throwable) { android.util.Log.w("SnapBoo", "finalizeReview failed", e) }
                goScene()
            },
            onRetake = { screen = Screen.Capture },
            manual = editPhoto
        )
        Screen.Scene -> SceneScreen(
            onContinue = {
                if (coopPick) {
                    // הסריקה הסתיימה: חוזרים ללובי עם התמונה החדשה
                    coopPick = false
                    coopPreselect = true
                    screen = Screen.Coop
                } else if (coopRole.isNotEmpty() || arenaFirst) {
                    arenaFirst = false
                    screen = Screen.Game
                } else {
                    screen = Screen.PhotoChoice
                }
            },
            auto = true,
            onEdit = if (fromReview) ({ editPhoto = true; screen = Screen.Review }) else null,
            // שלב רשמי במסע: הניתוח מוכן מראש, ומדלגים על חיפוש העצמים (נפתח מיד)
            stage = journeyStage > 0 || labStage > 0,
            early = !coopPick && coopRole.isEmpty() && !arenaFirst
        )
        Screen.PhotoChoice -> com.arsniper.ui.arena.PhotoChoiceScreen(
            startWithStyles = convert,
            onBack = { screen = if (convert) Screen.ArenaMode else Screen.Play },
            onShop = { fromMain = "choice"; shopTab = 0; screen = Screen.Shop },
            onPlay = { pick ->
                // עולם AI חדש: המשחק עצמו מתחיל את היצירה ומוריד את הכרטיס (ומחזיר אותו אם היא נכשלת)
                arenaIndex = pick.ordinal
                restoreTried = false
                screen = Screen.Game
            }
        )
        Screen.SceneDebug -> SceneScreen(onContinue = { screen = if (editFromLab) { editFromLab = false; Screen.StageLab } else Screen.Settings })
        Screen.Arena -> ArenaSelectScreen(
            onPick = {
                arenaIndex = it.ordinal
                if (mapFromStart && com.arsniper.game.progress.JourneyStages.hasStages(it)) {
                    screen = Screen.WorldJourney
                } else if (mapFromStart) {
                    screen = Screen.ArenaMode
                } else {
                    screen = Screen.Game
                }
            },
            onMyPhotos = { arenaFirst = false; screen = Screen.Play },
            onShop = { fromMain = ""; shopTab = 0; screen = Screen.Shop },
            onArmory = { fromMain = ""; screen = Screen.Armory },
            onMultiplayer = { fromMain = ""; screen = Screen.Multiplayer },
            onBack = { if (mapFromStart) { screen = if (chosenMode == "journey") Screen.ChooseGame else Screen.Start } else { arenaFirst = false; screen = Screen.Play } }
        )
        Screen.WorldJourney -> com.arsniper.ui.journey.WorldJourneyScreen(
            style = currentStyle(),
            onBack = { journeyStage = 0; screen = Screen.Arena },
            onShop = { fromMain = "journey"; shopTab = 0; screen = Screen.Shop },
            onPlayStage = { stage ->
                val file = com.arsniper.data.StageAssets.install(context, currentStyle(), stage)
                if (file != null) {
                    journeyStage = stage
                    PhotoLibrary.select(context, file)
                    PhotoLibrary.clearPending(context)
                    com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                    modeArena = true
                    goScene()
                }
            }
        )
        Screen.ArenaMode -> com.arsniper.ui.arena.ArenaModeScreen(
            style = ArenaStyle.values()[arenaIndex.coerceIn(0, ArenaStyle.values().size - 1)],
            openGallery = chosenMode == "worlds",
            journey = chosenMode != "worlds" && journeyWorld(),
            onConvert = { file ->
                // תמונה רגילה הופכת לעולם AI: המקור נשאר בספרייה, והעולם החדש נוסף לידו
                journeyStage = 0; labStage = 0; modeArena = false
                convert = true
                PhotoLibrary.select(context, file)
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                goScene()
            },
            onCreate = { convert = false; journeyStage = 0; labStage = 0; modeArena = false; arenaFirst = false; screen = Screen.Play },
            onBack = { modeArena = false; screen = if (chosenMode == "worlds") Screen.ChooseGame else if (journeyWorld()) Screen.WorldJourney else Screen.Arena },
            onShop = { fromMain = ""; shopTab = 0; screen = Screen.Shop },
            onUseLast = { file ->
                journeyStage = 0
                // תמונה רגילה מתוך MY WORLDS: בלי זה נשאר העולם של המשחק הקודם, ויצירת AI הייתה מתחילה בלי לשאול
                if (chosenMode == "worlds") arenaIndex = ArenaStyle.Classic.ordinal
                PhotoLibrary.select(context, file)
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                modeArena = true
                // תמונה שלא עברה סריקת דמויות עוברת קודם במסך הסקירה
                if (PhotoLibrary.isReviewed(file) || file.name.startsWith("src_")) { goScene() } else { screen = Screen.Review }
            },
            onPlayWorld = { file, worldStyle, worldKey ->
                journeyStage = 0
                arenaIndex = worldStyle.ordinal
                PhotoLibrary.select(context, file, worldKey)
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                modeArena = true
                // עולם שמור כבר עבר סקירה כשנוצר (גם כשנשאר רק קובץ המקור שלו); סקירה הייתה שומרת את התמונה מחדש ומאבדת את הניתוח
                if (PhotoLibrary.isReviewed(file) || file.name.startsWith("src_")) { goScene() } else { screen = Screen.Review }
            },
            onCamera = {
                journeyStage = 0
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                modeArena = true
                screen = Screen.Capture
            },
            onGalleryImported = {
                journeyStage = 0
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                modeArena = true
                afterPhotoPicked()
            }
        )
        Screen.Game -> if (coopRole.isEmpty() && com.arsniper.ml.SceneSession.analysis == null && !restoreTried) {
            androidx.compose.runtime.LaunchedEffect(Unit) {
                restoreTried = true
                arenaFirst = true
                screen = Screen.Scene
            }
        } else GameScreen(
            style = ArenaStyle.values()[arenaIndex.coerceIn(0, ArenaStyle.values().size - 1)],
            coop = coopRole.takeIf { it == "host" || it == "guest" },
            versus = coopRole == "versus",
            stage = if (coopRole.isEmpty()) journeyStage else 0,
            onExit = {
                if (coopRole.isEmpty() && labStage > 0) {
                    // משחק מתוך מעבדת השלבים: חזרה לרשימת המקומות
                    screen = Screen.StageLab
                } else if (coopRole.isEmpty() && journeyStage > 0) {
                    screen = Screen.WorldJourney
                } else if (coopRole.isNotEmpty()) {
                    if (coopRole == "host") com.arsniper.coop.CoopSync.sendEnd()
                    coopRole = ""
                    screen = Screen.Coop
                } else if (chosenMode == "worlds") {
                    // משחק מתוך MY WORLDS: חזרה לגלריה
                    screen = Screen.ArenaMode
                } else {
                    screen = Screen.Play
                }
            },
            onNextArena = { arenaFirst = false; screen = if (labStage > 0) Screen.StageLab else if (journeyStage > 0) Screen.WorldJourney else Screen.Arena }
        )
        Screen.Shop -> com.arsniper.ui.shop.CurrencyShopScreen(
            initialTab = shopTab,
            onBack = { screen = if (fromMain == "hub") shopBack else if (fromMain == "choice") Screen.PhotoChoice else if (fromMain == "journey") Screen.WorldJourney else if (fromMain == "choose") Screen.ChooseGame else if (fromMain == "shop") Screen.Start else if (mapFromStart) (if (modeArena) Screen.ArenaMode else Screen.Arena) else Screen.Start },
            onArmory = { fromMain = ""; screen = Screen.Armory }
        )
        Screen.Multiplayer -> com.arsniper.ui.menu.MultiplayerScreen(
            onBack = { screen = if (fromMain == "multi") Screen.Start else Screen.Arena },
            onRoom = { mode, join -> roomMode = mode; roomJoin = join; coopFromMulti = true; coopPreselect = false; screen = Screen.Coop },
            onShop = { shopFrom(Screen.Multiplayer) }
        )
        Screen.CrystalHunt -> com.arsniper.ui.hunt.CrystalHuntScreen(onBack = { screen = Screen.Multiplayer })
        Screen.Armory -> com.arsniper.ui.shop.ArmoryScreen(
            onBack = { screen = if (fromMain == "armory") Screen.Start else if (fromMain == "profile") Screen.Profile else Screen.Shop },
            onGetCurrency = { shopTab = 0; fromMain = ""; screen = Screen.Shop }
        )
        Screen.Settings -> SettingsScreen(onBack = { screen = Screen.Start }, onArtLab = { screen = Screen.ArtLab }, onScanLab = { screen = Screen.ScanLab }, onSceneDebug = { screen = Screen.SceneDebug }, onCoop = { coopFromMulti = false; screen = Screen.Coop }, onStageLab = { screen = Screen.StageLab })
        Screen.StageLab -> com.arsniper.ui.menu.StageLabScreen(
            onBack = { labStage = 0; screen = Screen.Settings },
            onPlayStage = { style, st ->
                val file = com.arsniper.data.StageAssets.install(context, style, st)
                if (file != null) {
                    // שלב רשמי מתוך המעבדה: משחק בעולם שלו, ובסוף חוזרים למעבדה
                    journeyStage = st
                    labStage = 1000 + st
                    arenaIndex = style.ordinal
                    PhotoLibrary.select(context, file)
                    PhotoLibrary.clearPending(context)
                    com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                    modeArena = true
                    goScene()
                }
            },
            onEditStage = { style, st ->
                val file = com.arsniper.data.StageAssets.install(context, style, st)
                if (file != null) {
                    PhotoLibrary.select(context, file)
                    PhotoLibrary.clearPending(context)
                    editFromLab = true
                    screen = Screen.SceneDebug
                }
            },
            onPlay = { n ->
                val file = com.arsniper.data.StageAssets.installLab(context, n)
                if (file != null) {
                    journeyStage = 0
                    labStage = n
                    arenaIndex = ArenaStyle.Classic.ordinal
                    PhotoLibrary.select(context, file)
                    PhotoLibrary.clearPending(context)
                    com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                    modeArena = true
                    goScene()
                }
            }
        )
        Screen.ScanLab -> ScanLabScreen(onBack = { screen = Screen.Settings })
        Screen.ArtLab -> ArtLabScreen(onBack = { screen = Screen.Settings }, onUsePhoto = { screen = Screen.Review })
        Screen.Stats -> androidx.compose.runtime.LaunchedEffect(Unit) { profileTab = 1; screen = Screen.Profile } // the old GOALS screen; now STATS and REWARDS
        Screen.Coop -> com.arsniper.ui.menu.CoopScreen(
            onBack = { coopPreselect = false; screen = if (coopFromMulti) Screen.Multiplayer else Screen.Settings },
            mode = roomMode, join = roomJoin,
            onCrystalHunt = { screen = Screen.CrystalHunt },
            preselectCurrent = coopPreselect,
            onNewPhoto = { camera ->
                // החדר נשאר מחובר בזמן הצילום והסריקה
                com.arsniper.coop.CoopSync.keepConnection = true
                PhotoLibrary.clearPending(context)
                com.arsniper.pano.PanoramaStore.clearPendingGame(context)
                coopPick = true
                coopPreselect = false
                screen = if (camera) Screen.Capture else Screen.Review
            },
            onStart = { style, role ->
                journeyStage = 0
                coopPreselect = false
                // החיבור נשאר פתוח, והמשחק לוקח את ההודעות מהלובי
                com.arsniper.coop.CoopSync.keepConnection = true
                com.arsniper.coop.CoopSync.resetGame()
                com.arsniper.coop.CoopSync.attachGame()
                arenaIndex = style
                coopRole = role
                screen = Screen.Scene
            }
        )
    }
}

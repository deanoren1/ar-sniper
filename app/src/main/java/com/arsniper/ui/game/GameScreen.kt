package com.arsniper.ui.game

import androidx.compose.foundation.background
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.platform.LocalDensity
import com.arsniper.pano.HeadingTracker
import com.arsniper.pano.PanoramaStore
import com.arsniper.pano.wrapAngle
import com.arsniper.game.engine.IceRealm
import com.arsniper.game.engine.Shot
import com.arsniper.game.engine.ShotKind
import com.arsniper.game.engine.TelegraphView
import com.arsniper.coop.CoopClient
import com.arsniper.coop.CoopStatus
import com.arsniper.coop.CoopSync
import com.arsniper.ui.components.OutlinedText
import com.arsniper.audio.Sfx
import com.arsniper.data.PlayerProfile
import com.arsniper.audio.SoundPlayer
import com.arsniper.data.PhotoRepository
import com.arsniper.game.engine.Accessories
import com.arsniper.game.engine.AccessoryKind
import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.ArenaPhase
import com.arsniper.game.engine.ComboTracker
import com.arsniper.game.engine.EnemyFire
import com.arsniper.game.engine.FireResult
import com.arsniper.game.engine.GameEngine
import com.arsniper.game.engine.Loot
import com.arsniper.game.engine.LootDrop
import com.arsniper.game.engine.LootKind
import com.arsniper.game.engine.Hover
import com.arsniper.game.engine.ShotResult
import com.arsniper.game.progress.Catalog
import com.arsniper.game.engine.Shockwave
import com.arsniper.game.engine.WeakZones
import com.arsniper.game.engine.Weapon
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.engine.ScoreManager
import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.EnemyState
import com.arsniper.game.model.GameCamera
import com.arsniper.game.model.Vec2
import com.arsniper.game.model.WorldMapper
import com.arsniper.game.progress.ArenaStyle
import androidx.activity.compose.BackHandler
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ml.SceneSession
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlinx.coroutines.launch
import kotlinx.coroutines.async

/** ניקוד על עצירת קליע בלחיצה / בירי, ועל קטיעת הכנה לירייה (הריגת המפלצת באמצע ההכנה) */
/** הניקוד הפנימי מחולק בעשר: כך מטבעות הם מספרים קטנים ונוחים */
private const val COINS_DIVISOR = 35
/** מסגרת הקישוטים מעל ארנה מעוצבת (טונדרה): כבויה בזמן הבדיקה; להחזרה: true */
private const val SHOW_FRAME_ON_THEMED = true

private const val NEW_ARENA_COINS = 60
private const val NEW_ARENA_MILESTONE_GEMS = 3
private val NEW_ARENA_MILESTONES = setOf(5, 10, 25, 50)
private const val BLOCK_POINTS = 50

/** שם הבוס בקו החיים, לפי העולם */
private fun bossNameOf(world: String): String = when (world) {
    "classic" -> "CLASSIC BEHEMOTH"
    "tundra" -> "GLACIER TITAN"
    "jungle" -> "TEMPLE COLOSSUS"
    "cyber" -> "NEON OVERLORD"
    "military" -> "WAR TITAN"
    "volcano" -> "MAGMA KING"
    "industrial" -> "IRONHAUL TITAN"
    "ruins" -> "RUIN COLOSSUS"
    "underwater" -> "REEF TITAN"
    "space" -> "ASTEROX PRIME"
    "market" -> "BAZAAR JINN"
    "forest" -> "FOREST TITAN"
    "candy" -> "CANDY COLOSSUS"
    "desert" -> "SAND PHARAOH"
    "haunted" -> "GRAVE KING"
    "crystal" -> "CRYSTAL TYRANT"
    "pirate" -> "KRAKEN CAPTAIN"
    "cloud" -> "STORM TITAN"
    else -> "BOSS"
}
/** פצצת פתיל שפוצצה ליד המפלצות: רדיוס (גובה מסך), נזק לכל מפלצת קרובה, וניקוד */
private const val BACKFIRE_RADIUS = 0.14f
private const val BACKFIRE_DAMAGE = 2
private const val BACKFIRE_POINTS = 60
/** עצירת קליע אחרי שעבר יותר מזה מהדרך = "ברגע האחרון" */
private const val CLOSE_CALL_PROGRESS = 0.86f
private const val CLOSE_CALL_POINTS = 40
private const val CRACK_POINTS = 10
private const val STOP_POINTS = 100

/** מרווח נוסף סביב האצבע בלחיצה על קליע (ביחידות גובה מסך), ובירי עם הכוונת */
private const val TAP_SLACK = 0.06f

/** מחיר החייאה ביהלומים */
private const val REVIVE_COST = 3

/** מרחק הכדורים הצדדיים בנשק הפיזור (בקואורדינטות עולם) */
private const val SPREAD_OFFSET = 0.05f

/** ניקוד על כל מפלצת שההלם מחסל (חצי מהריגה רגילה, בלי קומבו) */
private const val SHOCK_KILL_POINTS = 100
private const val FIRE_SLACK = 0.02f

/** צלילים שהמארח שולח גם לשותף (פגיעות והשמדה). צלילי הירייה והגלים של האורח נוצרים אצלו */
private val COOP_SHARED_SFX = setOf(
    Sfx.Telegraph, Sfx.Launch, Sfx.BossRoar, Sfx.Deflect, Sfx.Crack,
    Sfx.Zone, Sfx.EnemyHurt, Sfx.EnemyDie, Sfx.BalloonPop, Sfx.Boom
) + Sfx.foeSounds

/** כמה זמן נמשך הבהוב האדום כשהשחקן נפגע */
private const val FLASH_START = 0.55f
private const val FLASH_DECAY_PER_SECOND = 1.4f
private const val ZOOM_STEP = 0.5f

/**
 * זום הבסיס הפנימי: כבר בו המצלמה מוגדלת מעט, כדי שאפשר יהיה להזיז אותה ימינה ושמאלה
 * ולגלות מטרות שהכפתורים מסתירים. לשחקן הוא מוצג כ-x1.0 והוא גם הרמה הנמוכה ביותר.
 */
private const val BASE_ZOOM = 1.2f

/** חיים לכל מפלצת, לפי סדר השורות בגיליון המפלצות: ורוד, סגול, ירוק, כתום, כחול */
private val MONSTER_HP = intArrayOf(2, 3, 1, 4, 3)

/** ניקוד על פגיעה שלא הורגת (הריגה נותנת את הניקוד המלא) */
private const val HURT_POINTS = 25

/** כמה זמן מפלצת שנפגעה ולא מתה רצה (מתעצבנת), בשניות */
private const val ENRAGE_SECONDS = 2f

private fun hpFor(id: Int): Int = com.arsniper.game.progress.Progression.scaledHp(
    MONSTER_HP[((id % MONSTER_HP.size) + MONSTER_HP.size) % MONSTER_HP.size] * ArenaDirector.HP_SCALE
)

/** קובע חיים למפלצות חדשות. מחזיר את אותה רשימה אם לכולן כבר יש חיים. */
private fun withHp(list: List<Enemy>): List<Enemy> =
    if (list.none { it.maxHp == 0 }) {
        list
    } else {
        list.map {
            if (it.maxHp == 0) {
                val max = hpFor(it.id)
                it.copy(maxHp = max, hp = max)
            } else {
                it
            }
        }
    }

private fun nowSeconds(): Double = System.nanoTime() / 1e9

/** מורידה חיים (תמיד נשאר לפחות 1: ההריגה נעשית בנפרד), מבהבהת, ורצה אם הולכת בחוץ */
private fun hurt(enemy: Enemy, damage: Int, now: Double): Enemy {
    val max = if (enemy.maxHp > 0) enemy.maxHp else hpFor(enemy.id)
    val current = if (enemy.maxHp > 0) enemy.hp else max
    val enraged = enemy.kind == EnemyKind.Open && enemy.spot == null
    return enemy.copy(
        maxHp = max,
        hp = (current - damage).coerceAtLeast(1),
        hurtAt = now,
        state = if (enraged) EnemyState.Running else enemy.state,
        timer = if (enraged) ENRAGE_SECONDS else enemy.timer
    )
}

@Composable
fun GameScreen(
    style: ArenaStyle = ArenaStyle.Classic,
    onExit: () -> Unit = {},
    onNextArena: (() -> Unit)? = null,
    /** משחק משותף: null = רגיל, "host" = מארח (מריץ הכל), "guest" = אורח (מציג ויורה) */
    coop: String? = null,
    /** שלב במסע העולם (1..5), 0 = משחק רגיל בארנה */
    stage: Int = 0,
    /** VERSUS / TEAM VERSUS (RoomSync): this phone plays its own game, only the scores are shared. No pause, no revive, no records */
    versus: Boolean = false,
    modifier: Modifier = Modifier
) {
    // מפתח השמירה של הריצה: כל שלב שומר נקודת המשך משלו (הגלים שונים בכל שלב)
    // עולם אישי (לא שלב במסע): לפי הנשק, ועולה מגל לגל
    val ownWorld = coop == null && (com.arsniper.StageTest.own || (stage == 0 && (versus || !com.arsniper.StageTest.play)))
    val ownContext = LocalContext.current
    // לכל עולם אישי שיא משלו: התמונה + העולם שלה
    val ownId = remember(style) {
        if (!ownWorld) "" else (PhotoRepository.currentFile(ownContext)?.let { runCatching { com.arsniper.ml.AnalysisCache.keyFor(it) }.getOrNull() } ?: "none") + "_" + style.name
    }
    // [0] = השיא כשהמשחק התחיל (קובע אילו גלים נותנים מטבעות מלאים), [1] = נשבר שיא במשחק הזה
    val ownStart = remember { intArrayOf(if (ownWorld && !versus) PlayerProfile.ownBest(ownId) else 0, 0) }
    val runKey = if (ownWorld) "own_$ownId" else if (stage > 0) "${style.name}_s$stage" else style.name
    // התקדמות: יותר חיים למפלצות בעולמות ובשלבים מתקדמים (במשחק משותף בלי, כדי ששני הצדדים יהיו זהים)
    val gunPower = remember { PlayerProfile.gunPower() }
    // CO-OP: the rules that the host sent with START (waves, level, the weapons of the players)
    val team = remember { if (coop != null) com.arsniper.coop.RoomSync.match else null }
    val teamBoost = remember { team?.boost(CoopClient.myId) ?: 1f }
    remember(style, stage) {
        com.arsniper.game.progress.Progression.current = when {
            team != null -> team.life(0)
            ownWorld -> com.arsniper.game.progress.Progression.ownWorld(gunPower, 0)
            else -> com.arsniper.game.progress.Progression.hpMultiplier(style, stage)
        }
        0
    }
    val context = LocalContext.current
    // צבע כדור האנרגיה של העולם (לפיצוץ כשמיירטים אותו); null = הכדור הירוק הקלאסי
    val orbTint = remember(style) {
        val altShots = style == ArenaStyle.Tundra || style == ArenaStyle.Cyber || style == ArenaStyle.Industrial || style == ArenaStyle.Ruins
        ShotSprites.load(context, altShots, style.worldKey).get(com.arsniper.game.engine.ShotKind.Orb)?.glow ?: androidx.compose.ui.graphics.Color(0xFF7CFF4F)
    }
    val isGuest = coop == "guest"
    val isHost = coop == "host"
    val photo = remember { PhotoRepository.load(context)?.asImageBitmap() }
    val frameVariant = 0 // מסגרת טונדרה מעוצבת: הפוטוריאליסטית (arena_frame_tundra_v0)
    var themed by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    // עולם AI שנוצר עכשיו (לא מהמטמון): נחשף במעבר דרמטי. מהמטמון או מהעיצוב המקומי: דהייה רגילה
    var themedFresh by remember { mutableStateOf(false) }
    // עולם AI מורחב לרוחב המסך (לתצוגה בלבד; הניתוח והמחבואים לפי המרכז)
    var themedWide by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    /** עולם ה-AI הרחב מוצג וממלא את המסך: הארנה (מפלצות, בוס, פורטל) משתמשת בכל הרוחב ולא רק בתמונה הצרה */
    var wideArena by remember { mutableStateOf(false) }
    // העולם נוצר עכשיו (השחקן כבר חיכה): ההפיכה מתחילה מיד, בלי ההמתנה של המטמון
    var justCreatedWorld by remember { mutableStateOf(false) }
    // מסך יצירת עולם AI (המשחק מושהה עד שהעולם מוכן, או עד ש"PLAY NOW")
    var aiOverlay by remember { mutableStateOf(false) }
    // גוון הרקע המוצג (עולם AI אם יש) למפלצות: משתנה כשהעולם נטען
    LaunchedEffect(themed) {
        val bmp = (themed ?: photo)?.asAndroidBitmap()
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { SceneTint.set(bmp) }
    }
    val engine = remember { GameEngine() }
    val scoreManager = remember { ScoreManager() }
    val soundPlayer = remember { SoundPlayer(context) }
    // זיכרון קטן לזיהוי אירועי צליל בלולאת המשחק (לא מצב שמצויר, ולכן לא גורם לציור מחדש)
    val sfxMemo = remember { SfxMemo() }
    // הרובה: מחסנית וטעינה. ammoShown/reloadingShown מעדכנים את מד הכדורים רק כשהם משתנים
    // הרובוט: שם של נשק מהחנות (smg) או של צורת ירי (Spread)
    val testItem = remember { com.arsniper.StageTest.weapon?.let { com.arsniper.game.progress.Armory.item(it) } }
    val equippedId = remember { testItem?.base ?: com.arsniper.StageTest.weapon?.let { com.arsniper.game.progress.WeaponId.valueOf(it) } ?: PlayerProfile.equipped }
    val stats = remember { com.arsniper.StageTest.level?.let { l -> testItem?.let { PlayerProfile.statsOf(it, l) } } ?: PlayerProfile.equippedStats() }
    val weapon = remember { Weapon(stats.magazine, stats.reloadSeconds) }
    // הפניה לפונקציית הירי, כדי שלולאת המשחק תוכל לירות ברצף כשמחזיקים את הכפתור (Auto Gun)
    val fireRef = remember { arrayOfNulls<() -> Unit>(1) }
    // משחק משותף (מארח): ירייה והקשה של השותף מופעלות דרך אותן פונקציות כמו של השחקן
    val coopShootRef = remember { arrayOfNulls<(Vec2, Int) -> Unit>(1) }
    // (נקודה, מרווח רחב: האורח לחץ ירי כשהכוונת על פרס)
    val coopTapRef = remember { arrayOfNulls<(Vec2, Boolean) -> Unit>(1) }
    // פקודות האורח: shock / revive / retry
    val coopCmdRef = remember { arrayOfNulls<(String) -> Unit>(1) }
    // משחק משותף: הכוונת של השותף (אצל האורח: של המארח, מתוך תמונת המצב)
    var hostCross by remember { mutableStateOf<Vec2?>(null) }
    // משחק משותף: ניקוד לכל שחקן (0 = מארח, 1 = אורח), ומי יורה כרגע (לשיוך הניקוד)
    val scoreBy = remember { intArrayOf(0, 0) }
    val shooter = remember { intArrayOf(0) }
    // משחק משותף (מארח): אפקטים שכבר נשלחו לשותף
    val seenFx = remember { HashSet<Any>() }
    val loot = remember { Loot() }
    val shock = remember { Shockwave() }
    var shockStart by remember { mutableStateOf(0L) }
    // היכולות של השחקן: השוק תמיד, ובמשחק יחיד גם כל מה שנקנה ב-ARMORY. מתחילים מזו שנבחרה שם, והחצים מחליפים בקרב
    val abilities = remember {
        com.arsniper.game.engine.WorldClock.reset()
        com.arsniper.game.engine.AbilityRun.Kind.entries.filter {
            it == com.arsniper.game.engine.AbilityRun.Kind.Shock || (coop == null && (com.arsniper.StageTest.play || PlayerProfile.ownsItem(it.id)))
        }.filter { k -> com.arsniper.StageTest.ability.let { a -> a == null || a == "all" || k.id == "ab_$a" || (a == "none" && k == com.arsniper.game.engine.AbilityRun.Kind.Shock) } }
        .map { com.arsniper.game.engine.AbilityRun(it, if (com.arsniper.StageTest.play) com.arsniper.StageTest.abilityLevel else PlayerProfile.armoryLevel(it.id)) }
    }
    var abilityIndex by remember { mutableStateOf(if (com.arsniper.StageTest.play) (stage + style.ordinal) % abilities.size else abilities.indexOfFirst { it.kind.id == PlayerProfile.armoryAbility }.coerceAtLeast(0)) }
    var abilitySwitchedAt by remember { mutableStateOf(0L) }
    var shieldBlockedAt by remember { mutableStateOf(0L) }
    var abilityBooms by remember { mutableStateOf(emptyList<AbilityBoom>()) }
    val abilityContext = LocalContext.current
    LaunchedEffect(Unit) {
        shock.chargeSeconds = com.arsniper.game.engine.AbilityRun.cooldownAt(com.arsniper.game.engine.AbilityRun.Kind.Shock, PlayerProfile.armoryLevel("ab_shock"))
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AbilityArt.load(abilityContext, abilities.map { it.kind }) }
    }
    DisposableEffect(Unit) { onDispose { AbilityArt.clear() } }
    val turretTracer = remember { TurretTracer() }
    // [0] = ירייה אחת של הצריח, [1] = הפעלת היכולת, [2] = הצריח מכוון (מתעדכנים בכל הרכבה, הלולאה קוראת דרכם)
    val abilityRefs = remember { arrayOfNulls<() -> Unit>(3) }
    // זמן תחילת הכרזה הנוכחית (גל/בוס/סוף גל) וכרזת הזעם, לאנימציה
    var bannerStart by remember { mutableStateOf(0L) }
    var enragedStart by remember { mutableStateOf(0L) }
    val weaponArt = rememberWeaponArt(equippedId, remember { if (com.arsniper.StageTest.weapon != null) testItem?.let { it.look ?: com.arsniper.game.progress.HandLook.Orange } else PlayerProfile.handLook },
        remember { if (com.arsniper.StageTest.weapon != null) testItem?.id else PlayerProfile.handItem })
    var ammoShown by remember { mutableStateOf(weapon.ammo) }
    var reloadingShown by remember { mutableStateOf(false) }
    var tracerTarget by remember { mutableStateOf<Offset?>(null) }
    // המסע תמיד NORMAL. השחקן האוטומטי נכנס ישר לשלב, וקודם שיחק ב-EASY (ברירת המחדל): פחות מפלצות ממה שהשחקן פוגש
    val difficulty = remember { if (com.arsniper.StageTest.play) com.arsniper.game.progress.Difficulty.NORMAL
        else if (team != null) team.difficulty
        // the same for everybody in the match, by the strongest weapon in it
        else if (versus) (if ((com.arsniper.coop.RoomSync.match.guns.values.maxOrNull() ?: 1f) >= com.arsniper.game.progress.Progression.OWN_HARD_FROM) com.arsniper.game.progress.Difficulty.HARD else com.arsniper.game.progress.Difficulty.NORMAL)
        else if (ownWorld) (if (gunPower >= com.arsniper.game.progress.Progression.OWN_HARD_FROM) com.arsniper.game.progress.Difficulty.HARD else com.arsniper.game.progress.Difficulty.NORMAL)
        else PlayerProfile.difficulty }
    val director = remember {
        if (team != null) ArenaDirector(team.first(style.windowSniper)).also { d ->
            d.goal = team.waves
            d.spread = true
            d.endless = { team.next(it, style.windowSniper) }
            d.onWave = { com.arsniper.game.progress.Progression.current = team.life(it) }
        } else ArenaDirector(difficulty.apply(when {
            style.windowSniper -> ArenaDirector.SNIPER_WAVES
            ownWorld -> com.arsniper.game.progress.OwnWorld.WAVES
            stage in 1..ArenaDirector.STAGE_WAVES.size -> if (coop == null) com.arsniper.game.progress.Progression.stageWaves(style, stage) else ArenaDirector.STAGE_WAVES[stage - 1]
            else -> ArenaDirector.DEFAULT_WAVES
        })).also {
            if (coop == null && !ownWorld && stage > 0 && com.arsniper.game.progress.Journey.indexOf(style) >= com.arsniper.game.progress.Progression.HEAL_SLOW_FROM && !com.arsniper.game.progress.Progression.oldRules) it.healEvery = 2
        }
    }
    val windowStage0 = remember { mutableStateOf(false) }
    // a guest does not run the waves: his monsters' numbers follow the wave that the host tells
    if (isGuest && team != null) {
        LaunchedEffect(director.waveIndex) { com.arsniper.game.progress.Progression.current = team.life(director.waveIndex) }
        LaunchedEffect(Unit) {
            while (!CoopSync.windowsOnly) delay(500)
            windowStage0.value = true
            director.useWaves(team.first(true))
            director.endless = { team.next(it, true) }
        }
    }
    if (ownWorld && director.endless == null && !(com.arsniper.StageTest.own && director.waveIndex >= 9)) director.endless = { difficulty.apply(listOf(com.arsniper.game.progress.OwnWorld.endless(it, style.windowSniper))).first() }
    if (ownWorld) director.onWave = { com.arsniper.game.progress.Progression.current = com.arsniper.game.progress.Progression.ownWorld(gunPower, if (it % 5 == 4) it - 4 else it) } // הבוס כבר ארוך: הוא מקבל את החיים של תחילת הבלוק שלו
    // תמונה עם 4 חלונות שמישים ומעלה: כל השלב הוא צליפה בחלונות (גם בלי רצפה), במקום גל חלונות נוסף באמצע
    var windowStage by windowStage0
    // עולם העננים (ניסוי): מפלצות רק בחלונות. בעולמות הרגילים: גל החלונות (אם יש בתמונה מספיק חלונות)
    director.windowsAvailable = { engine.usableWindowCountOrNull()?.let { it >= 2 } }
    remember(style) { BalloonShot.color = BalloonShot.forWorld(style.stageKey); BalloonShot.load(context, style.stageKey); 0 }
    LaunchedEffect(style, director.waveIndex, windowStage) { engine.windowSniper = style.windowSniper || windowStage || director.isWindowWave }
    // מוזיקה: הקטע של העולם, ובגל הבוס קטע הבוס
    // אווירה שקטה של העולם (רוח בטונדרה, ציפורים בג'ונגל) מתחת לאפקטים
    LaunchedEffect(style) { com.arsniper.audio.Music.ambience(context, com.arsniper.audio.Music.ambienceFor(style)) }
    LaunchedEffect(style, director.isBossWave) {
        com.arsniper.audio.Music.play(context, if (director.isBossWave) com.arsniper.audio.Music.BOSS else com.arsniper.audio.Music.forWorld(style))
    }
    // ארנת הקרח: גל הבוס מתנהל בעולם הקרח (בוס ענק ויהלומים), לא בדרקון
    val realm = remember { IceRealm() }
    // שיידר שאיבת הארנה לפני הבוס (Android 13+; בישנים רק שכבת האנרגיה)
    val suctionShader = remember { createBossSuctionShader() }
    // שלב הבוס הגדול (סרטונים): בטונדרה תמיד, ובעולם אחר אם יש לו סרטוני בוס (boss_<עולם>_breath) וקובץ מעקב
    val bossWorldKey = style.worldKey
    val bossTracksText = remember(bossWorldKey) {
        if (com.arsniper.game.engine.BossEntrance.portalWorld(bossWorldKey)) {
            // עולם עם כניסת פורטל: הבוס הוא ספרייטים בתוך הארנה, לא הסרטונים
            null
        } else {
            val id = context.resources.getIdentifier("boss_${bossWorldKey}_tracks", "raw", context.packageName)
            if (id == 0 || context.resources.getIdentifier("boss_${bossWorldKey}_breath", "raw", context.packageName) == 0) null
            else runCatching { context.resources.openRawResource(id).bufferedReader().use { it.readText() } }.getOrNull()
        }
    }
    // שלב בוס הסרטונים של הטונדרה הוסר (Dean): כל העולמות עם בוס נכנסים דרך פורטל
    val bigBoss = bossTracksText != null
    // סוג הירי לכל מפלצת בעולם הזה (רובה/טיל בעולמות עם נשק חם)
    remember(bossWorldKey) { com.arsniper.game.engine.ShotStyle.overrides = com.arsniper.game.engine.ShotStyle.forArena(bossWorldKey); 0 }
    // הבוס של העולם הזה נכנס דרך פורטל בתוך הארנה (הג'ונגל): ערפל, מערבולת, צללית ופריצה
    remember(bossWorldKey) {
        com.arsniper.game.engine.ShotStyle.tierCap = com.arsniper.game.engine.ShotStyle.capFor(bossWorldKey)
        com.arsniper.game.engine.BossEntrance.portal = com.arsniper.game.engine.BossEntrance.portalWorld(bossWorldKey)
        com.arsniper.game.engine.BossEntrance.world = bossWorldKey
        com.arsniper.game.engine.BossEntrance.reset()
        0
    }
    val portalSound = remember(bossWorldKey) {
        if (com.arsniper.game.engine.BossEntrance.portal && PlayerProfile.soundOn) {
            runCatching { android.media.MediaPlayer.create(context, com.arsniper.R.raw.boss_portal_sfx) }.getOrNull()
        } else {
            null
        }
    }
    DisposableEffect(portalSound) { onDispose { runCatching { portalSound?.release() } } }
    // יציאה מהמשחק באמצע ריצה: שומרים נקודת המשך (גל, לבבות, ניקוד) למקרה שהמערכת תסגור את האפליקציה ברקע
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val checkpointRef = remember { arrayOfNulls<() -> Unit>(1) }
    // האפליקציה ברקע עכשיו (אז השמדת המסך היא של המערכת, לא יציאה של השחקן)
    val inBackground = remember { booleanArrayOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                inBackground[0] = true
                checkpointRef[0]?.invoke()
            } else if (event == androidx.lifecycle.Lifecycle.Event.ON_START) {
                inBackground[0] = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // שלב הכניסה שכבר השמענו לו צליל ורעידה (0 = כלום, 1 = מערבולת, 2 = צללית, 3 = פריצה)
    val entranceCue = remember { intArrayOf(0) }
    val chipSeen = remember { intArrayOf(0) }
    // התגמול בהתאם לקושי; כל מקום שמצטבר בו ניקוד עובר דרך זה, כדי שהמספרים יהיו עקביים
    fun scaled(points: Int): Int = (points * difficulty.rewardScale).roundToInt()
    val context0 = LocalContext.current
    var photoBonus by remember { mutableStateOf<String?>(null) }
    // what this battle changed, for the end screen: trophies, XP and a world that opened
    var endTrophies by remember { mutableStateOf(0) }
    var endXp by remember { mutableStateOf(0) }
    var endOpened by remember { mutableStateOf<String?>(null) }

    // בונוס "זירה חדשה": פעם אחת לכל תמונה, בסיום הקרב הראשון עליה
    fun photoBonusOnEnd() {
        if (photoBonus != null) return
        val file = PhotoRepository.currentFile(context0) ?: return
        val key = try { com.arsniper.ml.AnalysisCache.keyFor(file) } catch (_: Exception) { return }
        if (!PlayerProfile.registerPhoto(key)) return
        PlayerProfile.addCoins(NEW_ARENA_COINS)
        val count = PlayerProfile.photoCount
        if (count in NEW_ARENA_MILESTONES) {
            PlayerProfile.addDiamonds(NEW_ARENA_MILESTONE_GEMS)
            photoBonus = "NEW ARENA  +$NEW_ARENA_COINS COINS  +$NEW_ARENA_MILESTONE_GEMS GEMS ($count arenas)"
        } else {
            photoBonus = "NEW ARENA  +$NEW_ARENA_COINS COINS"
        }
    }
    val fire = remember { EnemyFire() }
    // הירי יוצא מקצה הנשק שבציור (רובאים, מסוק), וסוג הירייה מתאים לציור
    LaunchedEffect(style) {
        val known = MonsterSprites.missingRowsOf(context, style.worldKey)
        director.missingRows = { row -> row in known }
        val ms = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { MonsterSprites.load(context, style.worldKey) }.getOrNull() }
        fire.kindOverride = { id -> ms?.forEnemy(id)?.shotKind }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { runCatching { OwnShots.preload(context, ms) } }
        director.groundOnly = { id -> ms?.forEnemy(id)?.groundOnly == true }
        director.missingRows = { row -> row in known || ms?.missingRows?.contains(row) == true }
        // הבוס צועד רק אם יש לו ציורי הליכה, ועוצר כשהוא מתכונן, יורה או נפגע
        director.bossCanWalk = { ms?.forEnemy(ArenaDirector.BOSS_ID)?.bossAnim?.walk?.isNotEmpty() == true }
        director.bossBusy = {
            AttackPose.progress.containsKey(ArenaDirector.BOSS_ID) || AttackPose.bossStunned ||
                fire.secondsSinceLaunch(ArenaDirector.BOSS_ID) < 1.1f
        }
        fire.muzzleOf = muzzle@{ id, i ->
            val m = ms?.forEnemy(id)?.muzzles ?: return@muzzle null
            if (m.isEmpty()) return@muzzle null
            val r = BodyRegistry.rectOf(id) ?: return@muzzle null
            val p = m[i % m.size]
            val fx = if (r[4] > 0.5f) 1f - p.x else p.x
            com.arsniper.game.model.Vec2(r[0] + r[2] * fx, r[1] + r[3] * p.y)
        }
    }
    val combo = remember { ComboTracker() }
    val haptic = LocalHapticFeedback.current

    DisposableEffect(Unit) {
        onDispose { soundPlayer.release() }
    }
    // משחק משותף (מארח): צלילי פגיעה והשמדה נשלחים גם לשותף
    DisposableEffect(isHost) {
        if (isHost) soundPlayer.onPlay = { s, r -> if (s in COOP_SHARED_SFX) CoopSync.queueSound(s.ordinal, r) }
        onDispose { soundPlayer.onPlay = null }
    }

    // הכוונת נשמרת בקואורדינטות עולם (0..1 ביחס לתמונה)
    var crosshair by remember { mutableStateOf(Vec2(0.5f, 0.5f)) }
    var joystick by remember { mutableStateOf(Vec2.ZERO) }
    // פנורמה: העולם רחב מהמסך. aspect = יחס העולם (כל התמונה), viewAspect = יחס המסך
    val photoRatio = photo?.let { it.width.toFloat() / it.height } ?: 0f
    val panoMode = photoRatio >= 2.6f
    // פנורמה 360: ring = כמה מהעולם הוא המעגל המלא, ext = ההרחבה בכל קצה. הכוונת עוטפת בין הקצוות
    val panoInfo = remember { if (panoMode) com.arsniper.data.PhotoLibrary.panoInfo(context) else null }
    val ring = panoInfo?.ring ?: 1f
    val ext = panoInfo?.ext ?: 0f
    val wraps = panoMode && ring < 0.999f && ext > 0f
    var aspect by remember { mutableStateOf(2f) }
    var viewAspect by remember { mutableStateOf(2f) }
    var screenHeightPx by remember { mutableStateOf(1) }
    var sizeKnown by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(BASE_ZOOM) }

    // אויבים, וניקוד
    var enemies by remember { mutableStateOf(emptyList<Enemy>()) }
    var scene by remember { mutableStateOf<SceneContext?>(null) }
    var score by remember { mutableStateOf(0) }
    // מטבעות של הריצה לפי Economy V1 (הריגות, גלים, בונוסים), נפרד מהניקוד
    var runCoins by remember { mutableStateOf(0) }
    var hitCount by remember { mutableStateOf(0) }
    var showHit by remember { mutableStateOf(false) }
    // יהלומים שנאספו בריצה הזאת (לתצוגה בסוף)
    var diamondsGained by remember { mutableStateOf(0) }
    // מספר ההחייאות בריצה (מותר אחת)
    var revives by remember { mutableStateOf(0) }
    // החייאה בצפייה בפרסומת: בכל הפסד, בלי הגבלה (לא במשחק משותף). תמיד יש פרסומת מוכנה או בטעינה
    val adLifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(director.phase == ArenaPhase.Lost) {
        if (coop != null || versus || com.arsniper.StageTest.play) return@LaunchedEffect
        // לא מתחרים על המעבד בטעינת הזירה; אם הפסידו לפני כן, טוענים מיד
        if (director.phase != ArenaPhase.Lost) kotlinx.coroutines.delay(12_000)
        var fails = 0
        while (true) {
            if (adLifecycle.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                com.arsniper.ads.ReviveAd.prepare(context)
                while (com.arsniper.ads.ReviveAd.state == com.arsniper.ads.ReviveAd.State.Loading) kotlinx.coroutines.delay(500)
                if (com.arsniper.ads.ReviveAd.state == com.arsniper.ads.ReviveAd.State.Ready) fails = 0
                else {
                    // נכשל (אין רשת או אין פרסומת): מנסים שוב אחרי 10, 20, 40 ואז כל 60 שניות
                    kotlinx.coroutines.delay(minOf(60_000L, 10_000L shl minOf(fails, 3)))
                    fails++
                    continue
                }
            }
            kotlinx.coroutines.delay(1_000)
        }
    }
    var started by remember { mutableStateOf(false) }
    checkpointRef[0] = {
        if (started && coop == null && !versus && director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost) {
            PlayerProfile.saveCheckpoint(runKey, director.waveIndex, director.hearts, score)
        }
    }
    // יציאה רגילה מהמסך (חזרה לתפריט): אין מה להמשיך
    DisposableEffect(Unit) { onDispose { if (!inBackground[0]) PlayerProfile.clearCheckpoint() } }
    var paused by remember { mutableStateOf(false) }
    // VERSUS: [0] = when the match started (nanos, 0 = not yet), and whether this phone has finished
    val versusRef = remember { longArrayOf(0L) }
    var versusDone by remember { mutableStateOf(false) }
    var versusLeft by remember { mutableStateOf(-1) }
    var flash by remember { mutableStateOf(0f) }
    // שניות שנותרו לאפקט הפגיעה של כדור האנרגיה במסך (0 = אין)
    var orbImpact by remember { mutableStateOf(0f) }
    // מריחות הסליים של החילזון על המסך (נעלמות לבד)
    var slimeSplats by remember { mutableStateOf(listOf<SlimeSplat>()) }
    // פגיעות "בעדשה": זכוכית סדוקה (סלע בקשת, טיל) והבזק אש (פצצה, טיל)
    var lensImpacts by remember { mutableStateOf(listOf<LensImpact>()) }
    // המצלמה האחרונה שחושבה (לחישוב מיקום המריחה בזמן הפגיעה, לפני שהמצלמה של הפריים הנוכחי חושבה)
    val camHolder = remember { arrayOfNulls<com.arsniper.game.model.GameCamera>(1) }
    var lostAge by remember { mutableStateOf(0f) } // זמן מאז ההפסד: מעכב את מסך הסיום עד שאפקט הפגיעה נגמר
    // נקודות תורפה בלי נזק שכבר נוצלו (מפלצת:נקודה), לנעילת ניצול חוזר
    val usedFreeZones = remember { HashSet<String>() }
    // רעידת מסך (0..1): פגיעה בשחקן, שאגת בוס, מוות הבוס. דועכת מהר
    var shake by remember { mutableStateOf(0f) }

    // פיצוצים של נקודות תורפה, וזמן הפריים הנוכחי (מפעיל את האנימציה שלהם)
    var blasts by remember { mutableStateOf(emptyList<Blast>()) }
    var frameNanos by remember { mutableStateOf(0L) }
    var floaters by remember { mutableStateOf(emptyList<Floater>()) }
    // הודעת בונוס אחת במקום קבוע בראש המסך (החדשה מחליפה את הקודמת)
    var toasts by remember { mutableStateOf(emptyList<BonusToastData>()) }
    fun showToast(text: String) {
        if (text.isNotEmpty()) {
            toasts = (toasts + BonusToastData(text, frameNanos)).takeLast(TOAST_MAX)
            if (isHost) CoopSync.queueToast(text)
        }
    }
    var poofs by remember { mutableStateOf(emptyList<Poof>()) }

    // כרזות: מתחילות מחדש בכל שינוי שלב/גל; בכניסת בוס המסך רועד. כרזת הזעם: בעלייה של דגל הזעם
    LaunchedEffect(director.phase, director.waveIndex) {
        bannerStart = frameNanos
        if (director.phase == ArenaPhase.Intro && director.isBossWave) shake = maxOf(shake, 0.7f)
    }
    val wasEnraged = remember { booleanArrayOf(false) }
    androidx.compose.runtime.SideEffect {
        val now = AttackPose.bossEnraged
        if (now && !wasEnraged[0]) {
            enragedStart = frameNanos
            flash = maxOf(flash, 0.3f)
        } else if (!now && wasEnraged[0]) {
            enragedStart = 0L
        }
        wasEnraged[0] = now
    }

    // ניקוד עם מכפיל הקומבו, וניקוד צף במקום ההצלחה. register=false: לא מאריך את הרצף
    fun award(points: Int, x: Float, y: Float, register: Boolean = true, showText: Boolean = true) {
        val multiplierBefore = combo.multiplier
        if (register) combo.register()
        if (combo.multiplier > multiplierBefore) {
            soundPlayer.play(Sfx.Combo, 0.9f + 0.1f * combo.multiplier)
            showToast("COMBO x${combo.multiplier}")
        }
        val gained = scaled(points * combo.multiplier)
        score += gained
        scoreBy[shooter[0]] += gained
        val shown = maxOf(1, gained / COINS_DIVISOR)
        val text = if (combo.multiplier > 1) "+$shown  x${combo.multiplier}" else "+$shown"
        if (showText) floaters = floaters + Floater(x, y - 0.04f, text, frameNanos, big = points >= BLOCK_POINTS)
    }

    // יהלומים: נשמרים בפרופיל מיד, ומוצגים בסוף הריצה
    fun gainDiamonds(n: Int, label: String) {
        if (n <= 0) return
        PlayerProfile.addDiamonds(n)
        diamondsGained += n
        soundPlayer.play(Sfx.Gem)
        showToast(label)
    }

    // מטבעות לפי הכלכלה (HARD +50%, EASY פחות)
    fun gainCoins(n: Int) {
        // עולם אישי: גל שכבר הושלם בו פעם נותן רק חלק מהמטבעות
        val repeat = if (ownWorld && director.waveIndex < ownStart[0]) com.arsniper.game.progress.OwnWorld.REPEAT_COINS
            else if ((ownWorld && director.keepGoing) || (team != null && director.waveIndex >= com.arsniper.game.progress.OwnWorld.BLOCK)) com.arsniper.game.progress.OwnWorld.ENDLESS_COINS else 1f
        if (n > 0) runCoins += (n * difficulty.rewardScale * repeat).roundToInt().coerceAtLeast(1)
    }

    // הריגות: כל מפלצת שמתה (בכל דרך) מתגמלת פעם אחת לפי הסוג שלה, ולפעמים גם יהלום
    val seenAlive = remember { HashSet<Int>() }
    val rewarded = remember { HashSet<Int>() }
    androidx.compose.runtime.SideEffect {
        for (e in enemies) {
            if (e.isAlive) {
                seenAlive.add(e.id)
            } else if (e.id in seenAlive && rewarded.add(e.id)) {
                val r = com.arsniper.game.progress.Economy.kill(e.id == ArenaDirector.BOSS_ID, com.arsniper.game.progress.Progression.baseHp(e.maxHp) / ArenaDirector.HP_SCALE)
                // פרופיל: XP לפי סוג המפלצת (כמו המטבעות הבסיסיים), ומונה הריגות
                if (coop == null) PlayerProfile.addXp(
                    if (e.id == ArenaDirector.BOSS_ID) 100
                    else if (com.arsniper.game.progress.Progression.baseHp(e.maxHp) >= 5) 10 else 5
                )
                PlayerProfile.addKill()
                if (e.id == ArenaDirector.BOSS_ID) com.arsniper.data.PlayerHub.addBoss()
                gainCoins(com.arsniper.game.progress.Progression.scaledCoins(r.coins))
                if (r.gemChance > 0f && kotlin.random.Random.nextFloat() < r.gemChance) {
                    PlayerProfile.addDiamonds(1)
                    diamondsGained += 1
                    showToast("+1 DIAMOND")
                }
            }
        }
    }

    // מעביר את המטבעות שנצברו לפרופיל השמור. בטוח לקריאה חוזרת: מעביר רק את ההפרש
    fun bankRun() {
        val total = runCoins
        val delta = total - sfxMemo.banked
        if (delta > 0) {
            PlayerProfile.addCoins(delta)
            com.arsniper.data.PlayerHub.addGameCoins(delta)
            sfxMemo.banked = total
        }
    }
    DisposableEffect(Unit) {
        onDispose { bankRun() }
    }
    // play time for the profile: counted while the battle runs, kept every 10 seconds
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(10_000)
            if (started && !paused && !inBackground[0]) com.arsniper.data.PlayerHub.addPlaySeconds(10)
        }
    }

    // עולם אישי: גל הושלם. שומרים שיא מיד (גם אם יוצאים באמצע הגל הבא), וגביע חדש נותן מטבעות פעם אחת
    fun ownWaveDone() {
        val done = director.waveIndex + 1
        val old = PlayerProfile.recordOwnBest(ownId, done) ?: return
        ownStart[1] = 1
        val medal = com.arsniper.game.progress.OwnWorld.medal(done)
        if (medal != null && medal != com.arsniper.game.progress.OwnWorld.medal(old)) {
            val coins = if (com.arsniper.ml.AiWorld.serverStyle(style) != null) medal.coins else 0
            runCoins += coins
            showToast("${medal.title} TROPHY" + (if (coins > 0) "  +$coins" else ""))
        } else if (old > 0) showToast("NEW RECORD  WAVE $done")
    }

    var noRoom by remember { mutableStateOf(false) }
    // "שחק בכל זאת": מתחילים בלי חוקי הקרקע (מפלצות במקומות אקראיים), לתמונות שהמערכת לא מצליחה להציב בהן לפי הרצפה
    var playAnyway by remember { mutableStateOf(false) }
    var noRoomInfo by remember { mutableStateOf("") }
    if (noRoom) {
        com.arsniper.ui.components.GameDialog(
            title = if (style.windowSniper) "NOT ENOUGH WINDOWS" else "NO ROOM FOR MONSTERS",
            text = (if (style.windowSniper) "Window sniping needs a photo with at least 2 windows the monsters can peek from. Take a photo facing a building with several windows."
                else "Monsters found no floor or hiding places here. Take a photo with a visible floor and a few objects: a table, a door, plants.") +
                "\nOr play anyway: monsters will appear in random places." + (if (noRoomInfo.isNotEmpty()) "\n\n$noRoomInfo" else ""),
            art = com.arsniper.R.drawable.hi_sad, cancelable = false,
            dismiss = "PLAY ANYWAY", onDismiss = { playAnyway = true; noRoom = false }, confirm = "NEW PHOTO", onConfirm = onExit
        )
    }

    // בונה את הסצנה לפי הניתוח והמחבואים הנוכחיים (נקראת גם כשנוספים מחבואי צמחים מעולם ה-AI)
    fun buildSceneContext(analysis: com.arsniper.ml.SceneAnalysis): SceneContext = SceneContext(
        analysis = analysis,
        // 360: ההרחבות בקצוות הן רק המשך ציור. מפלצות ומחבואים נשארים באמצע (המעגל האמיתי)
        // מחבואים שהיוצר כיבה ביד (למשל חלון עם מעקה) לא משמשים מפלצות
        spots = SceneSession.playSpots()
            .let { all -> if (wraps) all.filter { (it.minX + it.maxX) / 2f in (ext + 0.01f)..(1f - ext - 0.01f) } else all },
        mapper = WorldMapper(analysis.width.toFloat() / analysis.height, aspect, extended = wideArena),
        luma = SceneSession.luma,
        // בתמונה צרה מהמסך: הולכים רק על התמונה עצמה, לא על הצדדים המטושטשים
        walkMinX = if (wraps) ext + 0.02f else maxOf(0.04f, WorldMapper(analysis.width.toFloat() / analysis.height, aspect, wideArena).photoLeft + 0.02f),
        walkMaxX = if (wraps) 1f - ext - 0.02f else minOf(0.96f, WorldMapper(analysis.width.toFloat() / analysis.height, aspect, wideArena).photoRight - 0.02f),
        // רצפה שסומנה ביד, רק אם היא שייכת לניתוח הזה (עולם AI מקבל ניתוח משלו)
        paint = SceneSession.floorPaint?.takeIf { analysis === SceneSession.analysis }
    )

    // מוסיף מחבואי צמחים מתמונת העולם (ג'ונגל), ומעדכן את המשחק בלי להפסיק אותו
    // מפתח ניתוח העולם כולל את זמן יצירת קובץ העולם: עולם שנמחק ונוצר מחדש לא מקבל את הניתוח של הקודם
    fun worldAnalysisKey(key: String, aiStyle: String): String {
        val stamp = com.arsniper.ml.AiWorld.cachedWorldFile(context, key, aiStyle)?.lastModified() ?: 0L
        return "w-$key-$aiStyle-${stamp / 1000}"
    }

    suspend fun addWorldPlantSpots(world: android.graphics.Bitmap, cacheKey: String? = null) {
        // ארנה בלי עולם AI (קלאסי): אין מה לנתח
        if (com.arsniper.ml.AiWorld.serverStyle(style) == null) return
        val hideNames = if (style == ArenaStyle.Jungle || style == ArenaStyle.Forest) listOf("plant", "flower", "palm", "tree")
            else if (style == ArenaStyle.Tundra) com.arsniper.ml.AiWorldSpots.PROP_NAMES + listOf("rock", "sculpture", "tower", "hill", "mountain", "pole")
            else com.arsniper.ml.AiWorldSpots.PROP_NAMES
        val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            try { com.arsniper.ml.AiWorldSpots.addPlantSpots(context, world, hideNames, cacheKey) } catch (_: Throwable) { 0 }
        }
        if (style == ArenaStyle.Tundra) {
            // בדיקה חד-פעמית: כמה מחבואים נוספו מעולם ה-AI (מוצגת פעם אחת בלבד בכל התקנה)
            val prefs = context.getSharedPreferences("snapboo_dbg", android.content.Context.MODE_PRIVATE)
            if (!prefs.getBoolean("cover_reported", false)) {
                prefs.edit().putBoolean("cover_reported", true).apply()
                showToast("cover=$added " + com.arsniper.ml.AiWorldSpots.lastDebug)
            }
        }
        val current = SceneSession.analysis
        if (added > 0 && current != null) {
            val updated = buildSceneContext(current)
            scene = updated
            engine.swapScene(updated)
        }
    }

    // תמונה צרה מהמסך (אורכית) שה-AI הרחיב לכל הרוחב: אחרי שהעולם נחשף, כל המסך הופך לארנה.
    // בלי זה המפלצות נחתכו בקצות התמונה המקורית באמצע המסך, הפורטל נקטע והבוס הוגבל לרצועה הצרה
    LaunchedEffect(themedWide, scene != null) {
        val w = themedWide ?: return@LaunchedEffect
        val analysis = SceneSession.analysis ?: return@LaunchedEffect
        if (scene == null || wideArena || wraps) return@LaunchedEffect
        val photoAspect = analysis.width.toFloat() / analysis.height
        val wideAspect = w.width.toFloat() / w.height
        if (photoAspect >= aspect - 0.05f || wideAspect < aspect - 0.05f) return@LaunchedEffect
        if (themedFresh && !justCreatedWorld) kotlinx.coroutines.delay(WORLD_REVEAL_DELAY_MS + 1200L)
        wideArena = true
        val updated = buildSceneContext(analysis)
        scene = updated
        engine.swapScene(updated)
    }

    // אחרי שגודל המסך ידוע: בונים את הסצנה (מחבואים לפי ניתוח התמונה) ויוצרים אויבים
    LaunchedEffect(sizeKnown, playAnyway) {
        if (sizeKnown) {
            val analysis = SceneSession.analysis
            val sceneContext = if (analysis != null && !playAnyway) buildSceneContext(analysis) else null
            scene = sceneContext
            engine.configure(sceneContext)
            // עולם AI: המשחק מתחיל מיד על התמונה המקורית (הניתוח כבר מוכן), ותמונת ה-AI נכנסת בהדרגה כשהיא מוכנה
            // (מטמון בדיסק: בפעם הבאה היא מיידית). הניתוח הוא של המקור, לכן התמונה חייבת להישאר ביחס המקורי.
            val aiStyle = com.arsniper.ml.AiWorld.serverStyle(style)
            var aiHandled = false
            // פנורמה 180 מקבלת עולם AI (נוצר בחלקים); 360 עדיין לא: החיבור במעגל ידרוש התאמה בתפר
            if (analysis != null && photo != null && aiStyle != null && !wraps) {
                val file = PhotoRepository.currentFile(context)
                if (file != null) {
                    val key = com.arsniper.ml.AnalysisCache.keyFor(file)
                    val source = photo.asAndroidBitmap()
                    val cached = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        com.arsniper.ml.AiWorld.cachedWorld(context, key, aiStyle)
                    }
                    if (cached != null) {
                        // תמיד: הארנה עולה קודם כמו שהיא (התמונה המקורית), ואחרי כמה שניות הופכת לעולם, כמו בפעם הראשונה
                        themedFresh = true
                        themedWide = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.arsniper.ml.AiWorld.cachedWideWorld(context, key, aiStyle)?.asImageBitmap()
                        }
                        themed = cached.asImageBitmap()
                        aiHandled = true
                        // ניתוח העולם שמור בדיסק: מהיר, ואפשר לחכות לו לפני הגל הראשון (המחבואים החדשים מוכנים כשהמפלצות נוצרות).
                        // עולם שעדיין לא נותח (נוצר לפני העדכון): מנתחים ברקע, כדי שהמשחק לא יחכה בלי שום הודעה
                        val worldKey = worldAnalysisKey(key, aiStyle)
                        if (com.arsniper.ml.AiWorldSpots.isCached(context, worldKey)) addWorldPlantSpots(cached, worldKey)
                        else launch { addWorldPlantSpots(cached, worldKey) }
                    } else if (isGuest || versus || stage > 0) {
                        // האורח לא יוצר עולמות: משתמש רק במה שהמארח שלח. גם שלב רשמי במסע אף פעם לא יוצר עולם
                        aiHandled = true
                    } else {
                        aiHandled = true
                        aiOverlay = true
                        paused = true
                        launch {
                            // היצירה רצה ב-WorkManager (ממשיכה גם ביציאה מהאפליקציה); כאן רק ממתינים לקובץ
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.arsniper.ml.AiWorldWorker.enqueue(context, key, aiStyle, source)
                            }
                            var made: android.graphics.Bitmap? = null
                            while (made == null) {
                                kotlinx.coroutines.delay(2000)
                                made = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    com.arsniper.ml.AiWorld.cachedWorld(context, key, aiStyle)
                                }
                                if (made == null && kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                        com.arsniper.ml.AiWorldWorker.isDead(context, key, aiStyle)
                                    }
                                ) {
                                    val why = try { com.arsniper.ml.AiWorld.statusFile(context).readText().takeLast(160) } catch (_: Throwable) { "" }
                                    showToast("AI world failed" + if (why.isNotEmpty()) ": $why" else "")
                                    break
                                }
                            }
                            // הניתוח של העולם החדש רץ בזמן שהמסך עדיין עוצר, אבל לא יותר מ-8 שניות:
                            // על המעבד הוא יכול לקחת הרבה יותר, והמסך היה נתקע על 94% אף שהעולם כבר מוכן. השאר ממשיך ברקע
                            if (made != null) {
                                val analyzing = async { addWorldPlantSpots(made, worldAnalysisKey(key, aiStyle)) }
                                kotlinx.coroutines.withTimeoutOrNull(8_000L) { analyzing.await() }
                            }
                            if (aiOverlay) { aiOverlay = false; paused = false }
                            if (made != null) {
                                themedFresh = true
                                justCreatedWorld = true
                                themedWide = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    com.arsniper.ml.AiWorld.cachedWideWorld(context, key, aiStyle)?.asImageBitmap()
                                }
                                themed = made.asImageBitmap()
                            } else if (style == ArenaStyle.Tundra) {
                                // אין AI (בלי רשת, מכסה או תקלה): העיצוב המקומי של הטונדרה
                                themed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                    try {
                                        com.arsniper.ml.ThemeBake.bake(context, style, source, analysis, key, com.arsniper.ml.ThemeBake.extrasOn(context))?.asImageBitmap()
                                    } catch (_: Throwable) {
                                        null
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // עיצוב הארנה לפי גיאומטריית התמונה (טונדרה: שלג, כפור, קרחונים); מטמון בדיסק
            if (!aiHandled && analysis != null && photo != null && style == ArenaStyle.Tundra) {
                val file = PhotoRepository.currentFile(context)
                if (file != null) {
                    themedFresh = true
                    themed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        try {
                            val key = com.arsniper.ml.AnalysisCache.keyFor(file)
                            com.arsniper.ml.ThemeBake.bake(context, style, photo.asAndroidBitmap(), analysis, key, com.arsniper.ml.ThemeBake.extrasOn(context))?.asImageBitmap()
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }
            }
            // הגל הראשון מחכה לציורי המפלצות: קודם הוא התחיל בזמן שהם עוד נטענו, והמפלצות היו פעילות (ואפילו ירו) בלי שרואים אותן.
            // הטעינה משותפת עם EnemyLayer (מטמון אחד), ולכן זו המתנה ולא טעינה כפולה. כישלון בטעינה לא עוצר את המשחק
            val artFrom = System.nanoTime()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                try {
                    MonsterSprites.load(context, style.worldKey)
                } catch (_: Throwable) {
                    null
                }
            }
            if (com.arsniper.StageTest.play) {
                android.util.Log.i("SNAPBOT", "${com.arsniper.StageTest.world}:${com.arsniper.StageTest.stage} ART waited=${(System.nanoTime() - artFrom) / 1_000_000}ms")
            }
            if (isGuest) {
                // האורח לא יוצר מפלצות: הוא מציג את מה שהמארח שולח
                CoopSync.sendGuestReady()
                return@LaunchedEffect
            }
            // הרבה חלונות (4+ שמישים): השלב כולו צליפה בחלונות, גם אם אין בתמונה רצפה
            if (sceneContext != null && !style.windowSniper && !windowStage) {
                engine.windowSniper = true
                val wins = engine.usableWindowCountOrNull() ?: 0
                // תמונה אישית עם מספיק מחבואים אחרים: שלב רגיל (עם מציצים בחלונות וגל חלונות), אחרת המחבואים שהשחקן סידר לא היו בשימוש
                val covers = sceneContext.spots.count { it.kind != com.arsniper.game.spots.SpotKind.WINDOW }
                if (wins >= WINDOW_STAGE_MIN && (stage > 0 || covers < WINDOW_STAGE_MAX_COVERS)) {
                    windowStage = true
                    if (team != null) { director.useWaves(team.first(true)); director.endless = { team.next(it, true) } }
                    else director.useWaves(difficulty.apply(ArenaDirector.SNIPER_WAVES.let { if (stage > 0 && coop == null) com.arsniper.game.progress.Progression.pressure(it, style) else it }))
                    if (ownWorld) director.endless = { difficulty.apply(listOf(com.arsniper.game.progress.OwnWorld.endless(it, windowsOnly = true))).first() }
                } else {
                    engine.windowSniper = director.isWindowWave
                }
            }
            // תמונה בלי רצפה או מחבואים (למשל אמבטיה מלאה במשטחים): אין איפה לשים מפלצות. לא מתחילים משחק ריק.
            if (sceneContext != null) {
                engine.strictSpots = true
                // כמה ניסיונות: ניסיון אחד שנכשל במקרה כיבה את בדיקות האיכות לכל השלב, ומפלצות יצאו ממקומות גרועים
                if ((0 until 6).none { engine.replenish(emptyList(), 4, aspect).size >= 2 }) engine.strictSpots = false
                engine.anyEdge = false
                if (!engine.strictSpots && (0 until 6).none { engine.replenish(emptyList(), 4, aspect).size >= 2 }) engine.anyEdge = true
            }
            if (sceneContext != null && engine.replenish(emptyList(), 4, aspect).size < 2) {
                noRoomInfo = try { engine.debugInfo(emptyList()) } catch (_: Throwable) { "" }
                noRoom = true
                return@LaunchedEffect
            }
            // המפלצות נוצרות על ידי מנהל הארנה, גל אחרי גל
            enemies = emptyList()
            fire.reset()
            if (isHost) {
                // מחכים (עד 30 שניות) שהמסך של האורח יהיה מוכן (כולל ניתוח עולם ה-AI)
                var waited = 0
                while (!CoopSync.guestReady && waited < 300) {
                    delay(100)
                    waited += 1
                }
            }
            realm.reset()
            director.restart()
            // יצאו באמצע ריצה בארנה הזו (והמערכת סגרה את המשחק): חוזרים לאותו גל
            if (versus) {
                // everybody starts together: the host waits for all the phones (up to 25 seconds), the guests for the host
                val from = System.nanoTime()
                while (!com.arsniper.coop.RoomSync.go) {
                    val waited = (System.nanoTime() - from) / 1e9f
                    if (CoopClient.role == "host") { if (com.arsniper.coop.RoomSync.allReady() || waited > 25f) com.arsniper.coop.RoomSync.sendGo() }
                    else { com.arsniper.coop.RoomSync.sendReady(); if (waited > 45f || CoopClient.status != CoopStatus.Connected) break }
                    delay(300)
                }
                versusRef[0] = System.nanoTime()
            }
            if (coop == null && !versus) {
                PlayerProfile.takeCheckpoint(runKey)?.let { cp ->
                    director.resumeAt(cp.wave, cp.hearts)
                    score = cp.score
                    showToast("RESUMED  WAVE ${cp.wave + 1}")
                }
            }
            if (com.arsniper.StageTest.play) { StageBot.reset(); BotCamera.reset(); BotGfx.reset(); director.onTestHurt = { StageBot.hurt() }
                StageBot.healEvery = director.healEvery; StageBot.autoGap = if (com.arsniper.StageTest.level != null && stats.autoRate > 0f) 1f / stats.autoRate else 0f }
            started = true
        }
    }

    // משחק משותף (אורח): מחבואים לפי מזהה, כדי לחבר את המפלצות שהגיעו מהמארח לאותם מחבואים
    val spotMap by rememberUpdatedState(remember(scene) { scene?.spots?.associateBy { it.id } ?: emptyMap() })

    // לולאת משחק: מעדכנת את הכוונת בכל פריים
    LaunchedEffect(Unit) {
        var lastFrameNanos = 0L
        var lastAimNanos = 0L
        var lastSnapNanos = 0L
        var snapSeq = 0
        while (true) {
            withFrameNanos { now ->
                if (lastFrameNanos != 0L) {
                    val dt = if ((paused && !versus) || versusDone) 0f else (now - lastFrameNanos) / 1_000_000_000f
                    crosshair = engine.moveCrosshair(crosshair, joystick, dt, aspect, zoom / BASE_ZOOM, viewAspect)
                    if (wraps) {
                        var wx = crosshair.x
                        if (wx > 1f - ext) wx -= ring else if (wx < ext) wx += ring
                        if (wx != crosshair.x) crosshair = Vec2(wx, crosshair.y)
                    }
                    if (com.arsniper.StageTest.play && started && dt > 0f) {
                        crosshair = StageBot.step(dt, nowSeconds(), crosshair, aspect, viewAspect, engine.currentScene, enemies, fire, director, realm)
                        if (com.arsniper.StageTest.own && director.waveIndex >= 9) director.endless = null // הבדיקה נגמרת בבוס של גל 10
                        if (director.phase == ArenaPhase.Won && StageBot.goesOn(director)) { StageBot.wonFor += dt; if (StageBot.wonFor > 12f) director.continueEndless() } else StageBot.wonFor = 0f
                        val cam = camHolder[0]
                        val wait = cam != null && !realm.active && director.phase == ArenaPhase.Fighting &&
                            BotCamera.step(context, enemies, engine.currentScene, { cam.worldToScreen(it) }, cam.zoom)
                        if (cam != null && !realm.active && director.phase == ArenaPhase.Fighting) {
                            BotGfx.step(context, dt, enemies, engine.currentScene, aspect, fire.telegraphViews.map { it.enemyId }.toSet(), director.waveIndex) { cam.worldToScreen(it) }
                        }
                        if (StageBot.wantFire && !wait) fireRef[0]?.invoke()
                    }
                    if (!isGuest && coop == null && bigBoss && started && director.isBossWave &&
                        director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost && !realm.active && !realm.finished
                    ) {
                        // הפורטל והבוס מגיעים עם הצלילים שלהם (מתוך הסרטונים)
                        com.arsniper.game.engine.BossWorld.key = bossWorldKey
                        com.arsniper.game.engine.BossWorld.loadTracks(bossTracksText)
                        realm.begin()
                        // הסדקים על הרצפה מתחילים להיפתח
                        soundPlayer.play(Sfx.Crack)
                        director.enterRealm()
                        enemies = emptyList()
                        fire.reset()
                    }
                    // אחרי הפסד הבוס קופא (לא ממשיך לתקוף מאחורי מסך הסיום)
                    if (realm.active && director.phase != ArenaPhase.Lost) {
                        director.realmTick(dt)
                        // הרצפה נסדקת: רעידה קלה שמתחזקת
                        if (realm.stage == IceRealm.Stage.Cracks) shake = max(shake, 0.12f + 0.25f * (realm.stageTime / IceRealm.CRACKS_SECONDS))
                        realm.update(
                            dt,
                            // כל המטרות נפגעו בזמן: המכה נחסמה
                            onBlock = { soundPlayer.play(Sfx.Crack) },
                            onImpact = { attack ->
                                // רגע הפגיעה בסרטון המתקפה: לב יורד דרך המערכת הקיימת (כולל זמן החסינות)
                                if (director.hitPlayer()) {
                                    soundPlayer.play(Sfx.PlayerHit)
                                    sfxMemo.damagedThisWave = true
                                    shake = max(shake, attack.shake * realm.impactPower)
                                    // רטט חזק כשהבוס פוגע
                                    if (PlayerProfile.vibrationOn) bossHitVibrate(context0)
                                    combo.reset()
                                    flash = FLASH_START
                                }
                            },
                            onWin = { director.realmWon() }
                        )
                    }
                    if (!isGuest && started && !realm.active && director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost) {
                        // הקפאה והאטה: המפלצות והקליעים שלהן איטיים, השחקן במהירות מלאה
                        val worldDt = dt * abilities.minOf { it.worldSpeed }
                        com.arsniper.game.engine.WorldClock.lag += (dt - worldDt).toDouble()
                        run {
                            val clock = com.arsniper.game.engine.WorldClock
                            val ice = abilities.firstOrNull { it.freezing }
                            clock.frozen = ice != null
                            clock.frozenFor = ice?.sinceUse ?: 0f
                            clock.frozenLeft = ice?.left ?: 0f
                            clock.slow = abilities.any { it.active && it.kind == com.arsniper.game.engine.AbilityRun.Kind.TimeSlow }
                        }
                        enemies = withHp(engine.update(enemies, worldDt))
                        // מפלצת שמתה (חוץ מהבוס ומהמפלצות שמתפוצצות איתו): אולי נופל פרס
                        for (e in enemies) {
                            if (!e.isAlive && e.id != ArenaDirector.BOSS_ID && !director.bossDying &&
                                director.foeOf(e.id) != null && sfxMemo.lootSeen.add(e.id)
                            ) {
                                loot.onKill(e.position.x, e.position.y, director.hearts, ArenaDirector.MAX_HEARTS, weapon.ammo, weapon.magSize)
                            }
                        }
                        loot.update(dt)
                        enemies = director.step(dt, enemies, engine, aspect)
                        // כניסת הבוס דרך הפורטל: צלילים ורעידה ברגעים של ציר הזמן
                        run {
                            val be = com.arsniper.game.engine.BossEntrance
                            if (!be.portal || be.age < 0f) {
                                if (be.age < 0f) entranceCue[0] = 0
                            } else {
                                if (entranceCue[0] < 1) {
                                    entranceCue[0] = 1
                                    runCatching { portalSound?.seekTo(0); portalSound?.start() }
                                    shake = max(shake, 0.15f)
                                }
                                if (entranceCue[0] < 2 && be.age >= com.arsniper.game.engine.BossEntrance.OPEN) {
                                    entranceCue[0] = 2
                                    soundPlayer.play(Sfx.BossEntrance)
                                }
                                if (entranceCue[0] < 3 && be.age >= com.arsniper.game.engine.BossEntrance.REVEAL) {
                                    entranceCue[0] = 3
                                    soundPlayer.play(Sfx.BossRoar)
                                    soundPlayer.play(Sfx.Boom)
                                    shake = max(shake, 0.9f)
                                    if (PlayerProfile.vibrationOn) bossHitVibrate(context0)
                                }
                                // רעידה קלה ומתמשכת בזמן שהמערבולת פתוחה
                                if (be.age < com.arsniper.game.engine.BossEntrance.REVEAL) shake = max(shake, 0.08f + 0.12f * (be.age / com.arsniper.game.engine.BossEntrance.REVEAL))
                            }
                        }
                        score += scaled(director.takeBonus())
                        for (jump in director.takeTeleports()) {
                            poofs = poofs + Poof(jump.from.x, jump.from.y, now) + Poof(jump.to.x, jump.to.y, now)
                        }

                        val out = fire.update(worldDt, Hover.lifted(enemies, nowSeconds()), director)
                        val telegraphing = fire.telegraphViews.map { it.enemyId }.toSet()
                        val newlyTelegraphing = telegraphing - AttackPose.ids
                        if (newlyTelegraphing.isNotEmpty()) {
                            // צליל טעינה לפי מה שעומד לצאת (שתי מפלצות עם אותו סוג באותו רגע: פעם אחת)
                            fire.telegraphViews.filter { it.enemyId in newlyTelegraphing }.map { Sfx.chargeOf(it.kind) }.distinct()
                                .forEach { soundPlayer.play(it, 0.95f + 0.1f * kotlin.random.Random.nextFloat()) }
                            if (ArenaDirector.BOSS_ID in newlyTelegraphing) shake = max(shake, 0.3f)
                        }
                        if (fire.launchCount != sfxMemo.launches) {
                            if (fire.launchCount > sfxMemo.launches) fire.launchedKinds.distinct()
                                .forEach { soundPlayer.play(Sfx.launchOf(it), 0.94f + 0.12f * kotlin.random.Random.nextFloat()) }
                            sfxMemo.launches = fire.launchCount
                        }
                        AttackPose.ids = telegraphing
                        AttackPose.progress = fire.telegraphViews.associate { it.enemyId to it.progress }
                        AttackPose.bossSinceFire = fire.secondsSinceLaunch(ArenaDirector.BOSS_ID)
                        AttackPose.sinceLaunch = enemies.mapNotNull { e ->
                            val t = fire.secondsSinceLaunch(e.id)
                            if (t < AttackPose.RELEASE_SECONDS) e.id to t else null
                        }.toMap()
                        AttackPose.bossStunned = fire.isDisabled(ArenaDirector.BOSS_ID)
                        director.bossAttacks = fire.bossLaunches
                        AttackPose.bossEnraged = director.bossEnraged
                        for (spot in out.stopped) {
                            award(STOP_POINTS, spot.x, spot.y)
                            showToast("STOPPED!")
                            blasts = blasts + Blast(
                                x = spot.x,
                                y = spot.y,
                                kind = AccessoryKind.Bomb,
                                label = "STOPPED!",
                                radius = 0.12f,
                                bornNanos = now
                            )
                        }
                        // כדור נותב שפגע בלי להוריד לב שלם: הבזק ורעידה קלים
                        if (fire.chipHits > chipSeen[0]) {
                            chipSeen[0] = fire.chipHits
                            shake = max(shake, 0.25f)
                            flash = max(flash, FLASH_START * 0.25f)
                        } else if (fire.chipHits < chipSeen[0]) chipSeen[0] = fire.chipHits
                        for (i in 0 until out.playerHits) {
                            if (director.hitPlayer()) {
                                soundPlayer.play(Sfx.PlayerHit)
                                sfxMemo.damagedThisWave = true
                                shake = max(shake, 0.7f)
                                combo.reset()
                                // מפלצת עם קליע משלה: מה שקורה על המסך (מריחה, אש, פיצוץ, סדק) לפי הקליע שלה
                                val own = out.hitShooters.getOrNull(i)?.let { OwnShots.of(it) }
                                val seenKind = OwnShots.impactKind(own, out.hitKinds.getOrNull(i))
                                val orbHit = seenKind == com.arsniper.game.engine.ShotKind.Orb
                                // כדור אנרגיה: אפקט סגול במסך, וההבהוב האדום חלש יותר כדי שלא ייווצר ערבוב עכור
                                flash = if (orbHit) FLASH_START * 0.4f else FLASH_START
                                if (orbHit) orbImpact = OrbFx.IMPACT_SECONDS
                                // סליים: מריחה אחת (לפעמים שתיים) חצי שקופה על המסך, והבהוב אדום חלש
                                val hitKind = seenKind
                                val spikeHit = hitKind == com.arsniper.game.engine.ShotKind.Spike
                                val boomHit = hitKind == com.arsniper.game.engine.ShotKind.Bomb || hitKind == com.arsniper.game.engine.ShotKind.Rocket
                                // עולם הקרח: פצצת הבלון היא כדור שלג, אז על המסך מתפוצץ כדור שלג (לא בלון אדום)
                                // בלון המים מתפוצץ על המסך בצבע העולם (בקרח: כדור שלג)
                                val snowHit = hitKind == com.arsniper.game.engine.ShotKind.Bomb
                                val fireHit = hitKind == com.arsniper.game.engine.ShotKind.Fire
                                if (hitKind == com.arsniper.game.engine.ShotKind.Gas || spikeHit || boomHit || fireHit) {
                                    flash = FLASH_START * 0.5f
                                    val rnd = kotlin.random.Random.Default
                                    // המריחה נוחתת איפה שהקליע נגמר, ומכוונת לפי כיוון התעופה שלו (מהמפלצת אל היעד)
                                    val cam = camHolder[0] ?: com.arsniper.game.model.GameCamera()
                                    val spot = out.hitSpots.getOrNull(i)
                                    val from = out.hitFrom.getOrNull(i)
                                    val spotScreen = spot?.let { cam.worldToScreen(it) } ?: Vec2(0.5f, 0.5f)
                                    val fromScreen = from?.let { cam.worldToScreen(it) } ?: spotScreen
                                    val lineDeg = Math.toDegrees(
                                        kotlin.math.atan2(
                                            (spotScreen.y - fromScreen.y).toDouble(),
                                            ((spotScreen.x - fromScreen.x) * viewAspect).toDouble()
                                        )
                                    ).toFloat()
                                    val fresh = ArrayList<SlimeSplat>()
                                    fresh.add(
                                        if (fireHit) SlimeFx.newFireSplat(rnd, spotScreen.x, spotScreen.y, big = true)
                                        else if (snowHit) SlimeFx.newSnowSplat(rnd, spotScreen.x, spotScreen.y, big = true)
                                        else if (boomHit) SlimeFx.newBoomSplat(rnd, spotScreen.x, spotScreen.y, big = true)
                                        else if (spikeHit) SlimeFx.newSpikeSplat(rnd, spotScreen.x, spotScreen.y, big = true)
                                        else SlimeFx.newSplat(rnd, spotScreen.x, spotScreen.y, lineDeg, big = true)
                                    )
                                    if (rnd.nextFloat() < 0.5f) {
                                        val sx = spotScreen.x + (rnd.nextFloat() - 0.5f) * 0.5f
                                        val sy = spotScreen.y + (rnd.nextFloat() - 0.5f) * 0.3f
                                        fresh.add(
                                            if (fireHit) SlimeFx.newFireSplat(rnd, sx, sy, big = false)
                                            else if (snowHit) SlimeFx.newSnowSplat(rnd, sx, sy, big = false)
                                            else if (boomHit) SlimeFx.newBoomSplat(rnd, sx, sy, big = false)
                                            else if (spikeHit) SlimeFx.newSpikeSplat(rnd, sx, sy, big = false)
                                            else SlimeFx.newSplat(rnd, sx, sy, lineDeg, big = false)
                                        )
                                    }
                                    val tint = if (own != null && (own.hit == "splat" || own.hit == "spike")) own.color else null
                                    slimeSplats = (slimeSplats + (if (tint != null) fresh.map { it.copy(tint = tint) } else fresh)).takeLast(4)
                                }
                                // סלע שנזרק בקשת או טיל: הזכוכית נסדקת. פצצה או טיל: הבזק אש על העדשה
                                val hitPattern = out.hitPatterns.getOrNull(i)
                                val rocketHit = hitKind == com.arsniper.game.engine.ShotKind.Rocket
                                val glass = hitPattern == com.arsniper.game.engine.ShotPattern.Lob || rocketHit ||
                                    hitKind == com.arsniper.game.engine.ShotKind.Boulder
                                val scorch = hitPattern == com.arsniper.game.engine.ShotPattern.Fuse || rocketHit ||
                                    hitKind == com.arsniper.game.engine.ShotKind.Bomb
                                if (glass || scorch) {
                                    val cam = camHolder[0] ?: com.arsniper.game.model.GameCamera()
                                    val at = out.hitSpots.getOrNull(i)?.let { cam.worldToScreen(it) } ?: Vec2(0.5f, 0.6f)
                                    val rnd = kotlin.random.Random.Default
                                    val fresh = ArrayList<LensImpact>()
                                    if (scorch) fresh.add(LensImpact(false, at.x, at.y, frameNanos, rnd.nextFloat() * 360f, 0.75f))
                                    if (glass) fresh.add(LensImpact(true, at.x.coerceIn(0.2f, 0.8f), at.y.coerceIn(0.25f, 0.75f), frameNanos, rnd.nextFloat() * 360f, 0.85f))
                                    lensImpacts = (lensImpacts.filter { (frameNanos - it.bornNanos) / 1e9f < it.seconds } + fresh).takeLast(4)
                                    if (glass) shake = max(shake, 0.9f)
                                }
                                if (PlayerProfile.vibrationOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        // מעברי שלב: גל חדש, גל נגמר, ניצחון, הפסד
                        if (director.phase != sfxMemo.phase) {
                            when (director.phase) {
                                ArenaPhase.Intro -> {
                                    sfxMemo.damagedThisWave = false
                                    // באינסופי הבוס חוזר כל 5 גלים עם אותו מספר: גם הבא אחריו נותן פרס
                                    seenAlive.remove(ArenaDirector.BOSS_ID)
                                    rewarded.remove(ArenaDirector.BOSS_ID)
                                    weapon.refill()
                                    soundPlayer.play(Sfx.WaveStart)
                                }
                                ArenaPhase.Clear -> {
                                    soundPlayer.play(Sfx.WaveClear)
                                    gainCoins(com.arsniper.game.progress.Economy.WAVE_CLEAR_COINS)
                                    if (sfxMemo.damagedThisWave) sfxMemo.damagedRun = true
                                    if (ownWorld && !versus) ownWaveDone()
                                }
                                ArenaPhase.Won -> {
                                    PlayerProfile.clearCheckpoint()
                                    soundPlayer.play(Sfx.Win)
                                    // השלמת עולם בפעם הראשונה: 100 מטבעות ויהלום אחד (פעם אחת לכל עולם); בלי לאבד חיים: +50
                                    if (stage > 0 && !ownWorld && PlayerProfile.claimWinGems(style, director.isBossWave, false) > 0) {
                                        gainCoins(com.arsniper.game.progress.Economy.WORLD_FIRST_COINS)
                                        gainDiamonds(com.arsniper.game.progress.Economy.WORLD_FIRST_DIAMONDS, "WORLD CLEARED  +1 DIAMOND")
                                    }
                                    if (!sfxMemo.damagedRun && !sfxMemo.damagedThisWave) {
                                        gainCoins(com.arsniper.game.progress.Economy.NO_DAMAGE_COINS)
                                        showToast("NO DAMAGE  +${com.arsniper.game.progress.Economy.NO_DAMAGE_COINS}")
                                    }
                                    // מסע העולם: כוכבים לשלב; העולם עצמו נחשב מנוצח (ופותח את הבא במפה) רק אחרי הבוס
                                    // רק השלבים הרשמיים נותנים כוכבים. קודם גם ניצחון על תמונה אישית נתן, ופתח את העולם הבא בלי לעבור את השלבים
                                    if (versus) {
                                        // the match goes on: five more waves
                                    } else if (ownWorld) {
                                        ownWaveDone()
                                    } else if (stage > 0) {
                                        // התקדמות (מסמך Dean): גביעים על כוכבים (רק ההפרש), XP על השלמה (מלא בפעם הראשונה),
                                        // בונוס בוס ובונוס עולם פעם אחת
                                        val firstClear = PlayerProfile.stageStars(style, stage) == 0
                                        var tr = PlayerProfile.stageTrophyGain(style, stage, director.stars)
                                        var xpGain = if (firstClear) 30 else 10
                                        if (stage == com.arsniper.game.progress.JourneyStages.BOSS) {
                                            if (PlayerProfile.claimOnce("boss_${style.name}")) tr += 10
                                            if (PlayerProfile.claimOnce("world_${style.name}")) { tr += 20; xpGain += 150 }
                                        }
                                        PlayerProfile.addTrophies(tr)
                                        PlayerProfile.addXp(xpGain)
                                        endTrophies = tr; endXp = xpGain
                                        val openNow = { com.arsniper.game.progress.Journey.worlds.indices.filter { com.arsniper.game.progress.Journey.isUnlocked(it, { st -> PlayerProfile.starsOf(st) }, PlayerProfile.totalStars) } }
                                        val openBefore = openNow()
                                        PlayerProfile.recordStageStars(style, stage, director.stars)
                                        com.arsniper.data.PlayerHub.stageResult(true)
                                        if (stage == com.arsniper.game.progress.JourneyStages.BOSS) {
                                            // עולם שנפתח במסע פותח גם את הסגנון שלו ליצירה מתמונות
                                            val styles = com.arsniper.game.progress.ArenaStyle.values().filter { com.arsniper.ml.AiWorld.serverStyle(it) != null }
                                            val before = styles.filter { PlayerProfile.canCreateStyle(it) }
                                            PlayerProfile.recordStars(style, director.stars)
                                            endOpened = (openNow() - openBefore.toSet()).mapNotNull { com.arsniper.game.progress.Journey.worlds[it].style }.firstOrNull { it != style && !it.testMode }?.title?.let { "NEW WORLD OPEN: ${it.uppercase()}" }
                                            styles.firstOrNull { it !in before && PlayerProfile.canCreateStyle(it) }?.let { showToast("NEW AI STYLE: ${it.title}") }
                                        }
                                    }
                                    if (versus) director.continueEndless() else {
                                    PlayerProfile.recordRun(true, director.waveIndex + 1, runCoins)
                                    bankRun()
                                    photoBonusOnEnd()
                                    }
                                }
                                ArenaPhase.Lost -> {
                                    // כישלון בשלב במסע: -1 גביע (בוס: -2), פעם אחת לכל ניסיון
                                    if (stage > 0 && coop == null && !sfxMemo.trophyLoss) {
                                        sfxMemo.trophyLoss = true
                                        endTrophies = if (stage == com.arsniper.game.progress.JourneyStages.BOSS) -2 else -1
                                        PlayerProfile.addTrophies(endTrophies)
                                        com.arsniper.data.PlayerHub.stageResult(false)
                                    }
                                    PlayerProfile.clearCheckpoint()
                                    soundPlayer.play(Sfx.Lose)
                                    if (!versus) {
                                    PlayerProfile.recordRun(false, director.waveIndex + 1, runCoins, newGame = !director.keepGoing)
                                    bankRun()
                                    photoBonusOnEnd()
                                    }
                                }
                                else -> Unit
                            }
                            sfxMemo.phase = director.phase
                        }
                    }
                    if (isGuest) {
                        // אורח: מציג את תמונת המצב של המארח, ושולח לו את הכוונת
                        val view = CoopSync.view(System.nanoTime())
                        if (view != null) {
                            val snap = view.latest
                            val nowSec = nowSeconds()
                            val kinds = EnemyKind.values()
                            val states = EnemyState.values()
                            enemies = view.enemies.map { se ->
                                Enemy(
                                    id = se.id,
                                    position = Vec2(se.x, se.y),
                                    radius = se.r,
                                    isAlive = se.alive,
                                    kind = kinds[se.kind.coerceIn(0, kinds.size - 1)],
                                    state = states[se.state.coerceIn(0, states.size - 1)],
                                    spot = if (se.spotId >= 0) spotMap[se.spotId] else null,
                                    hidePos = Vec2(se.hx, se.hy),
                                    peekPos = Vec2(se.px, se.py),
                                    exposure = se.exposure,
                                    timer = se.timer,
                                    direction = se.dir,
                                    phase = se.phase,
                                    dirY = se.dirY,
                                    maxHp = se.maxHp,
                                    hp = se.hp,
                                    hurtAt = nowSec - se.hurtAge
                                )
                            }
                            val shotKinds = ShotKind.values()
                            val shotPatterns = com.arsniper.game.engine.ShotPattern.values()
                            fire.applyRemote(
                                view.fireTime,
                                snap.shots.map {
                                    Shot(
                                        it.id, it.x, it.y, shotKinds[it.kind.coerceIn(0, shotKinds.size - 1)], it.born, it.flight, it.baseRadius, it.maxHp, it.hp, it.harmless,
                                        dx = it.dx,
                                        pattern = shotPatterns[it.pattern.coerceIn(0, shotPatterns.size - 1)],
                                        growFrom = it.growFrom,
                                        shooter = it.shooter
                                    )
                                },
                                snap.views.map { TelegraphView(it.x, it.y, it.radius, it.progress, it.enemyId) }
                            )
                            val phases = ArenaPhase.values()
                            director.applyRemote(
                                phases[snap.phase.coerceIn(0, phases.size - 1)], snap.wave, snap.hearts, snap.left,
                                snap.bossHp, snap.bossMax, snap.bossAlive, snap.bossDying, snap.healed
                            )
                            AttackPose.ids = snap.apIds
                            AttackPose.progress = snap.apProgress
                            AttackPose.bossSinceFire = snap.bossSince
                            AttackPose.bossStunned = snap.bossStunned
                            AttackPose.bossEnraged = snap.bossEnraged
                            // הניקוד ירד = המארח התחיל מחדש: שומרים לפרופיל את מה שנצבר לפני האיפוס
                            if (snap.score < score) {
                                bankRun()
                                sfxMemo.banked = 0
                                runCoins = 0
                            }
                            score = snap.score
                            // המד והפרסים הם של המארח; מעדכנים רק כשהגיעה תמונת מצב חדשה
                            if (snap.seq != sfxMemo.guestSeq) {
                                sfxMemo.guestSeq = snap.seq
                                shock.applyRemote(snap.shock)
                                loot.applyRemote(
                                    snap.loot.map {
                                        LootDrop(it.id, it.x, it.y, LootKind.values()[it.kind.coerceIn(0, LootKind.values().size - 1)], it.born)
                                    },
                                    snap.lootTime
                                )
                            }
                            scoreBy[0] = snap.scoreHost
                            scoreBy[1] = snap.scoreGuest
                            hostCross = Vec2(snap.hostX, snap.hostY)
                            // אירועים: איבדנו לב, או שהשלב התחלף
                            if (snap.hearts < sfxMemo.guestHearts) {
                                soundPlayer.play(Sfx.PlayerHit)
                                shake = max(shake, 0.7f)
                                flash = FLASH_START
                                if (PlayerProfile.vibrationOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            sfxMemo.guestHearts = snap.hearts
                            if (director.phase != sfxMemo.phase) {
                                when (director.phase) {
                                    ArenaPhase.Intro -> {
                                        weapon.refill()
                                        soundPlayer.play(Sfx.WaveStart)
                                    }
                                    ArenaPhase.Clear -> soundPlayer.play(Sfx.WaveClear)
                                    ArenaPhase.Won -> {
                                        soundPlayer.play(Sfx.Win)
                                        bankRun()
                                    }
                                    ArenaPhase.Lost -> {
                                        soundPlayer.play(Sfx.Lose)
                                        bankRun()
                                    }
                                    else -> Unit
                                }
                                sfxMemo.phase = director.phase
                            }
                        }
                        loot.advanceClock(dt)
                        // אפקטים שהמארח שלח: צלילים, פיצוצים, ניקוד צף
                        while (true) {
                            val ev = CoopSync.events.poll() ?: break
                            when (ev.type) {
                                's' -> {
                                    val all = Sfx.values()
                                    if (ev.i in all.indices) soundPlayer.play(all[ev.i], ev.f)
                                }
                                'b' -> {
                                    val kinds = AccessoryKind.values()
                                    blasts = blasts + Blast(ev.x, ev.y, kinds[ev.i.coerceIn(0, kinds.size - 1)], ev.text, ev.f, now)
                                }
                                'f' -> floaters = floaters + Floater(ev.x, ev.y, ev.text, now, ev.big)
                                't' -> showToast(ev.text)
                                'k' -> {
                                    shockStart = now
                                    shake = max(shake, 1.3f)
                                }
                                'p' -> poofs = poofs + Poof(ev.x, ev.y, now)
                                // פרס שהאורח אסף: כדורים למחסנית שלו, או יהלום לפרופיל שלו
                                'g' -> if (ev.i == 1) {
                                    soundPlayer.play(Sfx.Pickup)
                                    gainDiamonds(1, "+1 DIAMOND")
                                } else {
                                    soundPlayer.play(Sfx.Pickup)
                                    weapon.topUp()
                                    showToast("AMMO FULL")
                                }
                                // המארח החיה: ההחייאה נוצלה, ומנקים את האפקטים
                                'v' -> {
                                    revives = 1
                                    blasts = emptyList()
        usedFreeZones.clear()
                                    poofs = emptyList()
                                    floaters = emptyList()
                                    flash = 0f
                                    orbImpact = 0f
                                    slimeSplats = emptyList()
                                    weapon.refill()
                                }
                                // המארח התחיל מחדש
                                'x' -> {
                                    revives = 0
                                    blasts = emptyList()
        usedFreeZones.clear()
                                    poofs = emptyList()
                                    floaters = emptyList()
                                    flash = 0f
                                    orbImpact = 0f
                                    slimeSplats = emptyList()
                                    diamondsGained = 0
                                    sfxMemo.banked = 0
                                    runCoins = 0
                                    sfxMemo.damagedRun = false
                                    sfxMemo.guestHearts = ArenaDirector.MAX_HEARTS
                                    combo.reset()
                                    weapon.reset()
                                }
                                // ההחייאה נדחתה אצל המארח: מחזירים את היהלומים
                                'n' -> {
                                    PlayerProfile.addDiamonds(REVIVE_COST)
                                    revives = 0
                                }
                            }
                        }
                        if (now - lastAimNanos > 100_000_000L) {
                            lastAimNanos = now
                            CoopSync.sendAim(crosshair.x, crosshair.y)
                        }
                    }
                    if (isHost) {
                        // מארח: הירי וההקשות של השותף, ותמונת מצב אליו
                        while (true) {
                            val input = CoopSync.inbox.poll() ?: break
                            if (input.cmd.isNotEmpty()) {
                                coopCmdRef[0]?.invoke(input.cmd)
                                continue
                            }
                            if (director.phase != ArenaPhase.Fighting) continue
                            if (input.tap) {
                                coopTapRef[0]?.invoke(Vec2(input.x, input.y), input.wide)
                            } else {
                                coopShootRef[0]?.invoke(Vec2(input.x, input.y), input.damage.coerceIn(1, 5000))
                            }
                        }
                        // אפקטים חדשים (פיצוצים, ניקוד צף, פוף) נשלחים לשותף פעם אחת
                        for (b in blasts) if (seenFx.add(b)) CoopSync.queueBlast(b.x, b.y, b.kind.ordinal, b.label, b.radius)
                        for (f in floaters) if (seenFx.add(f)) CoopSync.queueFloater(f.x, f.y, f.text, f.big)
                        for (p in poofs) if (seenFx.add(p)) CoopSync.queuePoof(p.x, p.y)
                        if (seenFx.size > 300) {
                            seenFx.clear()
                            seenFx.addAll(blasts)
                            seenFx.addAll(floaters)
                            seenFx.addAll(poofs)
                        }
                        if (now - lastSnapNanos >= 80_000_000L) {
                            lastSnapNanos = now
                            CoopSync.sendSnapshot(
                                snapSeq++, enemies, fire, director, crosshair, score, nowSeconds(),
                                AttackPose.ids, AttackPose.progress, AttackPose.bossSinceFire,
                                AttackPose.bossStunned, AttackPose.bossEnraged, scoreBy[0], scoreBy[1],
                                shock.fraction, loot, windowStage
                            )
                        }
                    }
                    combo.update(dt)
                    weapon.update(dt)
                    if (director.phase == ArenaPhase.Fighting) for (run in abilities) run.update(dt)
                    director.shielded = abilities.any { it.shielding }
                    if (director.shieldBlocks > 0) {
                        director.shieldBlocks = 0
                        soundPlayer.play(Sfx.Deflect)
                        shake = max(shake, 0.2f)
                        shieldBlockedAt = now
                    }
                    if (director.phase == ArenaPhase.Fighting && !realm.active && abilities.any { it.turretShot(dt) }) abilityRefs[0]?.invoke()
                    // בין הירי הראש כבר מסתובב אל המפלצת הבאה
                    if (abilities.any { it.kind == com.arsniper.game.engine.AbilityRun.Kind.Turret && it.active } &&
                        System.nanoTime() - turretTracer.lookedAt > 120_000_000L) abilityRefs[2]?.invoke()
                    if (abilityBooms.isNotEmpty() && now - abilityBooms.last().bornNanos > 1_000_000_000L) abilityBooms = emptyList()
                    // הבדיקה האוטומטית מפעילה את כולן בזו אחר זו, רק מהגל החמישי: לפני כן מודדים את המשחק הרגיל (גל 4 נראה קל מדי רק בגלל היכולות)
                    if (com.arsniper.StageTest.play && !com.arsniper.StageTest.own && com.arsniper.StageTest.ability != "none" && (director.waveIndex >= 4 || com.arsniper.StageTest.ability != null) && director.phase == ArenaPhase.Fighting && !realm.active &&
                        enemies.count { it.isAlive } >= 2 && abilities.none { it.active || it.sinceUse < 2f } && now - shockStart > 2_000_000_000L
                    ) abilityRefs[1]?.invoke()
                    // ירי רצוף בהחזקת הכפתור (נשק עם autoRate)
                    if (sfxMemo.holding && stats.autoRate > 0f && director.phase == ArenaPhase.Fighting) {
                        sfxMemo.autoTimer += dt
                        val interval = 1f / stats.autoRate
                        var guard = 0
                        while (sfxMemo.autoTimer >= interval && guard++ < 3) {
                            sfxMemo.autoTimer -= interval
                            fireRef[0]?.invoke()
                        }
                    }
                    // אורח: מד ההלם מגיע מהמארח
                    if (!isGuest && director.phase == ArenaPhase.Fighting && !director.bossDying) shock.update(dt)
                    if (weapon.ammo != ammoShown) ammoShown = weapon.ammo
                    if (weapon.reloading != reloadingShown) {
                        if (weapon.reloading) soundPlayer.play(Sfx.Reload)
                        reloadingShown = weapon.reloading
                    }
                    if (poofs.isNotEmpty()) {
                        val live = poofs.filter { (now - it.bornNanos) / 1e9f <= POOF_SECONDS }
                        if (live.size != poofs.size) poofs = live
                    }
                    if (floaters.isNotEmpty()) {
                        val live = floaters.filter { (now - it.bornNanos) / 1e9f <= FLOATER_SECONDS }
                        if (live.size != floaters.size) floaters = live
                    }
                    if (flash > 0f) flash = (flash - FLASH_DECAY_PER_SECOND * dt).coerceAtLeast(0f)
                    if (orbImpact > 0f) orbImpact = (orbImpact - dt).coerceAtLeast(0f)
                    if (slimeSplats.isNotEmpty()) {
                        slimeSplats = slimeSplats.map { it.copy(age = it.age + dt) }.filter { it.age < SlimeFx.LIFE_SECONDS }
                    }
                    if (director.phase == ArenaPhase.Lost) lostAge += dt else lostAge = 0f
                    if (director.bossDying) shake = max(shake, 0.55f)
                    if (director.phase == ArenaPhase.Won || director.phase == ArenaPhase.Lost) {
                        shake = 0f
                    } else if (shake > 0f) {
                        shake = (shake - 2.0f * dt).coerceAtLeast(0f)
                    }
                }
                lastFrameNanos = now
                frameNanos = now
                if (blasts.isNotEmpty()) {
                    val alive = blasts.filter { (now - it.bornNanos) / 1e9f <= BLAST_SECONDS }
                    if (alive.size != blasts.size) blasts = alive
                }
            }
        }
    }

    // הבוס מת: שאגה אחרונה ופיצוץ
    LaunchedEffect(director.bossDying) {
        if (director.bossDying) {
            soundPlayer.play(Sfx.BossRoar)
            soundPlayer.play(Sfx.EnemyDie, 0.7f)
            if (PlayerProfile.vibrationOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    // הבוס נכנס לשליש האחרון: שאגה ורעידה (בלי כרזה). הדרקון נוחת (ראו AttackPose.bossLandedAt)
    LaunchedEffect(director.bossEnraged) {
        if (director.bossEnraged) {
            AttackPose.bossLandedAt = System.nanoTime() / 1e9
            soundPlayer.play(Sfx.BossRoar)
            shake = max(shake, 0.9f)
        }
    }

    // אחרי פגיעה: HIT נשאר שנייה, ואז מושלמים אויבים חדשים
    LaunchedEffect(hitCount) {
        if (hitCount > 0) {
            showHit = true
            delay(1000)
            showHit = false
        }
    }

    // המצלמה עוקבת אחרי הכוונת, ובלי לצאת מגבולות התמונה
    val viewFraction = if (panoMode) (viewAspect / aspect).coerceAtMost(1f) else 1f
    // בוס הקרח: הבוס ממלא את העולם, ובזום הרגיל (x1.0) רואים אותו כולו; זום מגדיל אותו סביב הכוונת
    val camera = if (realm.covering) GameCamera.following(crosshair, zoom / BASE_ZOOM, 1f)
    else GameCamera.following(crosshair, zoom, viewFraction)
    val crosshairOnScreen = camera.worldToScreen(crosshair)
    camHolder[0] = camera
    Shot.across = if (realm.covering) 1f else viewFraction
    // הקליעים טסים אל אמצע תחתית מה שרואים, ומפלצות יורות רק קרוב לתצוגה
    if (panoMode) {
        val halfView = 0.5f * viewFraction / camera.zoom
        Shot.targetX = camera.center.x
        Shot.targetY = camera.center.y + 0.5f / camera.zoom
        Shot.attackMinX = camera.center.x - halfView * 1.5f
        Shot.attackMaxX = camera.center.x + halfView * 1.5f
    } else {
        Shot.targetX = 0.5f
        Shot.targetY = 1f
        Shot.attackMinX = 0f
        Shot.attackMaxX = 1f
    }

    // ג'ירו: סיבוב הטלפון מזיז את הכוונת (והמצלמה אחריה). בפנורמה תמיד, בזירה הרגילה רק אם הופעל בהגדרות
    val context2 = LocalContext.current
    val tracker = remember { HeadingTracker(context2) }
    val spanH = panoInfo?.spanH ?: PanoramaStore.spanH(context2)
    val spanV = panoInfo?.spanV ?: PanoramaStore.spanV(context2)
    PlayerProfile.revision.hashCode()
    val gyroActive = panoMode || PlayerProfile.gyroAim
    // בזירה הרגילה התמונה כולה היא בערך שדה הראייה של המצלמה: סיבוב הטלפון בזווית הזאת מעביר את הכוונת מקצה לקצה.
    // רגישות גבוהה = פחות סיבוב לאותה תזוזה
    val cameraFov = remember { com.arsniper.pano.horizontalFov(context2) }
    val latestZoomForGyro by rememberUpdatedState(zoom)
    val latestAspectForGyro by rememberUpdatedState(aspect)
    DisposableEffect(gyroActive) {
        if (gyroActive) tracker.start()
        onDispose { tracker.stop() }
    }
    LaunchedEffect(gyroActive) {
        if (!gyroActive) return@LaunchedEffect
        var lastYaw = Float.NaN
        var lastPitch = 0f
        while (true) {
            withFrameNanos { }
            if (!tracker.ready || paused) {
                lastYaw = Float.NaN
                continue
            }
            if (lastYaw.isNaN()) {
                lastYaw = tracker.yaw
                lastPitch = tracker.pitch
            }
            // כשהטלפון מכוון כמעט למעלה/למטה הכיוון האופקי לא יציב (קפיצות): מתעלמים
            if (kotlin.math.abs(tracker.pitch) > 1.1f) {
                lastYaw = Float.NaN
                continue
            }
            var dYaw = wrapAngle(tracker.yaw - lastYaw)
            var dPitch = tracker.pitch - lastPitch
            lastYaw = tracker.yaw
            lastPitch = tracker.pitch
            // רעידות קטנות לא מזיזות, וקפיצה פתאומית גדולה נחתכת
            if (kotlin.math.abs(dYaw) < 0.0012f) dYaw = 0f
            if (kotlin.math.abs(dPitch) < 0.0012f) dPitch = 0f
            dYaw = dYaw.coerceIn(-0.12f, 0.12f)
            dPitch = dPitch.coerceIn(-0.12f, 0.12f)
            if (panoMode) {
                crosshair = Vec2(
                    (crosshair.x + dYaw / spanH).coerceIn(0f, 1f),
                    (crosshair.y - dPitch / spanV).coerceIn(0f, 1f)
                )
            } else {
                // זום: תזוזה איטית יותר, כמו בכוונת צלף
                val sens = floatArrayOf(0.7f, 1f, 1.5f)[PlayerProfile.gyroSensitivity.coerceIn(0, 2)]
                val zoomFactor = (latestZoomForGyro / BASE_ZOOM).coerceAtLeast(1f)
                val h = cameraFov / sens * zoomFactor
                val v = h / latestAspectForGyro.coerceAtLeast(0.5f)
                crosshair = Vec2(
                    (crosshair.x + dYaw / h).coerceIn(0f, 1f),
                    (crosshair.y - dPitch / v).coerceIn(0f, 1f)
                )
            }
        }
    }
    val worldModifier = if (panoMode && screenHeightPx > 1) {
        with(LocalDensity.current) {
            Modifier.requiredSize((screenHeightPx * aspect).toDp(), screenHeightPx.toDp())
        }
    } else {
        Modifier.fillMaxSize()
    }
    val latestCamera by rememberUpdatedState(camera)
    val latestAspect by rememberUpdatedState(aspect)

    // הלם: כל מפלצת מאבדת שליש מהחיים ומסוחררת, וכל הקליעים נמחקים. הבוס לא מת: מאבד 15% מהחיים ומסוחרר
    fun triggerShock() {
        if (director.phase != ArenaPhase.Fighting || director.bossDying) return
        if (isGuest) {
            // אורח: המארח מפעיל את ההלם (המד משותף)
            if (shock.ready) CoopSync.sendCommand("shock")
            return
        }
        if (!shock.trigger()) return
        soundPlayer.play(Sfx.Boom)
        if (PlayerProfile.vibrationOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        shake = max(shake, 1.3f)
        shockStart = frameNanos
        if (isHost) CoopSync.queueShock()
        fire.clearAll()
        val now = nowSeconds()
        var kills = 0
        enemies = enemies.map { e ->
            if (!e.isAlive) {
                e
            } else if (e.id == ArenaDirector.BOSS_ID) {
                val cut = kotlin.math.ceil(e.maxHp * Shockwave.BOSS_DAMAGE_FRACTION).toInt()
                e.copy(hp = (e.hp - cut).coerceAtLeast(1), hurtAt = now)
            } else if (Hover.isBalloonMonster(e)) {
                // מפלצת הבלונים: "חיים" שלמים הם רבע מהחיים, ופגיעת חיים בודדת לא משנה את מספר הבלונים שרואים.
                // לכן ההלם מפוצץ בלון שלם (הבלון האחרון הורג אותה)
                val max = if (e.maxHp > 0) e.maxHp else hpFor(e.id)
                val hp = if (e.maxHp > 0) e.hp else max
                val pop = max(1, kotlin.math.ceil(max / Hover.LIVES.toFloat()).toInt())
                if (hp > pop) {
                    e.copy(maxHp = max, hp = hp - pop, hurtAt = now)
                } else {
                    kills++
                    sfxMemo.lootSeen.add(e.id)
                    e.copy(isAlive = false)
                }
            } else {
                val full = if (e.maxHp > 0) e.maxHp else hpFor(e.id)
                val hp = if (e.maxHp > 0) e.hp else full
                val cut = max(1, kotlin.math.ceil(full * Shockwave.DAMAGE_FRACTION).toInt())
                if (hp > cut) {
                    fire.stun(e.id, Shockwave.STUN_SECONDS)
                    return@map e.copy(maxHp = full, hp = hp - cut, hurtAt = now)
                }
                kills++
                sfxMemo.lootSeen.add(e.id)
                e.copy(isAlive = false)
            }
        }
        fire.stun(ArenaDirector.BOSS_ID, Shockwave.BOSS_STUN_SECONDS)
        if (kills > 0) {
            score += scaled(kills * SHOCK_KILL_POINTS)
            scoreBy[shooter[0]] += scaled(kills * SHOCK_KILL_POINTS)
            showToast("SHOCKWAVE  +${kills * SHOCK_KILL_POINTS / COINS_DIVISOR}")
        }
    }

    // איסוף פרס: לב מחזיר חיים (אם כבר מלא: נקודות), כדורים ממלאים את המחסנית מיד
    // byGuest (מארח): האורח אסף. הלב מרפא את הצוות; כדורים ויהלום נשלחים לאורח, לנשק ולפרופיל שלו
    fun collectLoot(drop: com.arsniper.game.engine.LootDrop, byGuest: Boolean = false) {
        soundPlayer.play(Sfx.Pickup)
        val label: String
        when (drop.kind) {
            LootKind.Heart -> {
                if (director.heal()) {
                    label = "+1 HEART"
                    flash = 0f
                    orbImpact = 0f
                    slimeSplats = emptyList()
                } else {
                    score += scaled(150)
                    scoreBy[shooter[0]] += scaled(150)
                    label = "+15"
                }
            }
            LootKind.Ammo -> {
                if (byGuest) {
                    CoopSync.queueGive(0)
                    return
                }
                weapon.topUp()
                label = "AMMO FULL"
            }
            LootKind.Diamond -> {
                if (byGuest) {
                    CoopSync.queueGive(1)
                    return
                }
                gainDiamonds(1, "+1 DIAMOND")
                return
            }
        }
        showToast(label)
    }

    // ניקוד ואפקט על קליע שנפגע (בלחיצה או בירי)
    fun onIntercept(result: com.arsniper.game.engine.Intercept) {
        val shot = result.shot
        val shotPos = shot.posAt(fire.time)
        soundPlayer.play(if (result.destroyed) Sfx.Deflect else Sfx.Crack)
        if (result.destroyed) shock.reward()
        val backfire = result.backfire
        if (backfire != null) {
            // פצצת פתיל שפוצצה מוקדם: מתפוצצת ליד המפלצות ופוגעת בכל מי שקרוב (גם בבלון שהפיל אותה)
            soundPlayer.play(Sfx.ExplosionArcade)
            shake = max(shake, 0.45f)
            val now = nowSeconds()
            var hurt = 0
            enemies = enemies.map { e ->
                val dx = (e.position.x - backfire.x) * aspect
                val dy = e.position.y - backfire.y
                if (!e.isAlive || e.id == ArenaDirector.BOSS_ID || kotlin.math.sqrt(dx * dx + dy * dy) > BACKFIRE_RADIUS + e.radius) {
                    e
                } else {
                    hurt++
                    val max = if (e.maxHp > 0) e.maxHp else hpFor(e.id)
                    val hp = if (e.maxHp > 0) e.hp else max
                    if (hp > com.arsniper.game.progress.Progression.scaledHit(BACKFIRE_DAMAGE)) e.copy(maxHp = max, hp = hp - com.arsniper.game.progress.Progression.scaledHit(BACKFIRE_DAMAGE), hurtAt = now) else e.copy(isAlive = false)
                }
            }
            blasts = blasts + Blast(
                x = backfire.x, y = backfire.y, kind = AccessoryKind.Bomb, label = "",
                radius = BACKFIRE_RADIUS, bornNanos = frameNanos
            )
            award(BACKFIRE_POINTS + hurt * BACKFIRE_POINTS, backfire.x, backfire.y, register = false, showText = false)
            showToast(if (hurt > 0) "BACKFIRE! x$hurt" else "BACKFIRE!")
        } else if (result.destroyed && result.progress > CLOSE_CALL_PROGRESS) {
            // עצרת אותו ברגע האחרון
            award(CLOSE_CALL_POINTS, shotPos.x, shotPos.y, register = false, showText = false)
            showToast("CLOSE CALL!")
        }
        if (result.destroyed) {
            award(BLOCK_POINTS, shotPos.x, shotPos.y, register = false, showText = false)
            blasts = blasts + Blast(
                x = shotPos.x,
                y = shotPos.y,
                kind = AccessoryKind.Gem,
                label = "",
                radius = fire.currentRadius(shot) * 1.5f,
                bornNanos = frameNanos,
                orb = shot.kind == com.arsniper.game.engine.ShotKind.Orb,
                tint = if (shot.kind == com.arsniper.game.engine.ShotKind.Orb) orbTint else null
            )
        } else {
            award(CRACK_POINTS, shotPos.x, shotPos.y, register = false, showText = false)
            blasts = blasts + Blast(
                x = shotPos.x,
                y = shotPos.y,
                kind = AccessoryKind.Bomb,
                label = "",
                radius = fire.currentRadius(shot),
                bornNanos = frameNanos
            )
        }
    }

    // ירייה אחת בנקודה p (קואורדינטות עולם) עם נזק dmg: קליע של מפלצת, נקודת תורפה, או מפלצת
    fun shootAt(p: Vec2, dmg: Int) {
        val blocked = fire.intercept(p, aspect, FIRE_SLACK)
        if (blocked != null) {
            onIntercept(blocked)
            return
        }
        // נקודת תורפה בלי נזק (למשל מיכל הגז של התמנון) נותנת ניקוד והשפעה רק פעם אחת לכל מפלצת:
        // אחרת אפשר היה לירות עליה בלי סוף ולצבור ניקוד ומטבעות (המפלצת לא מתה ואין הגבלת כדורים)
        val zoneHit = WeakZones.hit(
            p,
            ZoneRegistry.snapshot().filter { it.zone.damage > 0 || !usedFreeZones.contains("${it.enemy.id}:${it.zone.id}") },
            enemies,
            aspect
        )
        if (zoneHit != null) {
            // פגיעה בנקודת תורפה: ההשפעה של הנקודה (השבתה, בלבול, נזק מוגבר...) וניקוד
            val zone = zoneHit.zone
            if (zone.damage <= 0) usedFreeZones.add("${zoneHit.enemy.id}:${zone.id}")
            val target = enemies.firstOrNull { it.id == zoneHit.enemy.id }
            if (target != null && target.id == ArenaDirector.BOSS_ID && com.arsniper.game.engine.BossEntrance.entering) return
            // בוס מוגן: הבטן והראש חסינים כל עוד יש מפלצת רגילה חיה. רק הפה (ההכנה לירי) פגיע תמיד
            if (target != null && target.id == ArenaDirector.BOSS_ID && director.bossShielded && !zone.onlyTelegraph) {
                soundPlayer.play(Sfx.Deflect)
                showToast(if (director.bossArmored) "ARMORED! DODGE ITS ATTACK" else "SHIELDED!")
                combo.reset()
                return
            }
            if (target != null) {
                val now = nowSeconds()
                val remaining = if (target.maxHp > 0) target.hp else hpFor(target.id)
                val zoneDamage = if (zone.damage > 0) zone.damage + (dmg - 1) else 0
                val killed = zoneDamage > 0 && zoneDamage >= remaining
                enemies = enemies.map {
                    if (it.id != target.id) {
                        it
                    } else if (killed) {
                        it.copy(isAlive = false)
                    } else if (zoneDamage > 0) {
                        hurt(it, zoneDamage, now)
                    } else {
                        it
                    }
                }
                fire.applyZone(target.id, zone)
                // בוס: כל אזור פגיעה מגיב אחרת (ראש נזרק אחורה, יד נהדפת הצידה, חזה מתכווץ)
                if (target.id == ArenaDirector.BOSS_ID) {
                    AttackPose.bossReactZone = zone.id
                    AttackPose.bossReactAt = System.nanoTime()
                }
                val balloons = zone.id == WeakZones.BALLOONS.id
                soundPlayer.play(
                    if (balloons) Sfx.BalloonPop else if (killed) Sfx.EnemyDie else Sfx.Zone,
                    if (balloons) 0.9f + 0.1f * (remaining % 3) else 1f
                )
                if (!killed && !balloons && zone.damage > 0) soundPlayer.play(Sfx.EnemyHurt)
                // בוס: יורים בו הרבה ברצף. בלי טקסטים ופסי הודעות על כל פגיעה (היה בלגן על המסך), רק הבזק קטן
                val bossZone = target.id == ArenaDirector.BOSS_ID
                award(if (balloons && killed) 300 else zone.points, zoneHit.anchor.x, zoneHit.anchor.y, showText = !bossZone)
                if (!bossZone) showToast(zone.label)
                if (killed) showToast("Monster Eliminated")
                blasts = blasts + Blast(
                    x = zoneHit.anchor.x,
                    y = zoneHit.anchor.y,
                    kind = if (balloons) AccessoryKind.Balloon else if (zone.damage >= 2) AccessoryKind.Bomb else AccessoryKind.Gem,
                    label = if (bossZone) "" else zone.label,
                    radius = zoneHit.hitRadius * (if (bossZone) 1.1f else 1.6f),
                    bornNanos = frameNanos
                )
                if (killed) {
                    hitCount += 1
                    shock.reward()
                }
            }
        } else {
            // פגיעה בגוף: רק מי שהנקודה על הציור שלו (או קרוב אליו); בלי ציור רשום ממשיכים לפי העיגול
            val result = engine.fire(
                p,
                Hover.lifted(enemies, nowSeconds()).filter {
                    // בוס שעוד יוצא מהפורטל לא פגיע
                    !(it.id == ArenaDirector.BOSS_ID && com.arsniper.game.engine.BossEntrance.entering) &&
                        BodyRegistry.contains(it.id, p, aspect) != false
                },
                aspect
            )
            when (result) {
                is FireResult.Hit -> if (result.enemy.id == ArenaDirector.BOSS_ID && director.bossShielded) {
                    soundPlayer.play(Sfx.Deflect)
                    showToast(if (director.bossArmored) "ARMORED! DODGE ITS ATTACK" else "SHIELDED!")
                    combo.reset()
                } else if (Hover.isBalloonMonster(result.enemy) && Hover.lift(result.enemy, nowSeconds()) > 0f) {
                    // מפלצת בלונים: הגוף חסין, רק פיצוץ בלונים פוגע בה (אזור הבלונים מטופל למעלה)
                    combo.reset()
                } else {
                    val target = enemies.firstOrNull { it.id == result.enemy.id }
                    val remaining = if (target == null) {
                        1
                    } else if (target.maxHp > 0) {
                        target.hp
                    } else {
                        hpFor(target.id)
                    }
                    if (remaining > dmg) {
                        // נפגעה ולא מתה: מאבדת חיים, מבהבהת ורצה
                        soundPlayer.play(Sfx.EnemyHurt)
                        award(
                            HURT_POINTS, target?.position?.x ?: result.enemy.position.x, target?.position?.y ?: result.enemy.position.y,
                            register = false, showText = result.enemy.id != ArenaDirector.BOSS_ID
                        )
                        val now = nowSeconds()
                        enemies = enemies.map {
                            if (it.id == result.enemy.id) hurt(it, dmg, now) else it
                        }
                    } else {
                        soundPlayer.play(Sfx.EnemyDie)
                        val base = scoreManager.apply(score, result) - score
                        award(base, result.enemy.position.x, result.enemy.position.y)
                        enemies = enemies.map {
                            if (it.id == result.enemy.id) it.copy(isAlive = false) else it
                        }
                        hitCount += 1
                        shock.reward()
                    }
                }
                is FireResult.Miss -> {
                    // פספוס: שובר את הקומבו
                    combo.reset()
                }
            }
        }
    }

    // לחיצה על ירי: פרס בכוונת, מחסנית/טעינה, ואז כל הכדורים של הנשק (פיזור = כמה כדורים)
    fun fireNow() {
        if (realm.active) {
            if (!realm.fighting) return
            when (weapon.tryFire()) {
                ShotResult.Fired -> {
                    soundPlayer.playShot(equippedId)
                    tracerTarget = Offset(crosshairOnScreen.x, crosshairOnScreen.y)
                }
                else -> {
                    soundPlayer.play(Sfx.Empty)
                    return
                }
            }
            // בזמן הבוס הכוונת בעולם = הנקודה על הבוס (הבוס ממלא את העולם; זום מגדיל אותו)
            when (realm.shoot(crosshair.x, crosshair.y, viewAspect)) {
                IceRealm.Hit.Target -> { soundPlayer.play(Sfx.Crack); shake = max(shake, 0.15f) }
                IceRealm.Hit.Block -> { soundPlayer.play(Sfx.Crack); shake = max(shake, 0.35f) }
                IceRealm.Hit.Deflect, IceRealm.Hit.Guard -> soundPlayer.play(Sfx.Deflect)
                IceRealm.Hit.Hit, IceRealm.Hit.Bonus -> { soundPlayer.play(Sfx.Crack); shake = max(shake, 0.2f) }
                IceRealm.Hit.Broke -> { soundPlayer.play(Sfx.Crack); shake = max(shake, 0.45f) }
                // סרטון המוות מגיע עם הקול שלו
                IceRealm.Hit.Killed -> { soundPlayer.play(Sfx.Crack); shake = max(shake, 0.8f) }
                IceRealm.Hit.None -> Unit
            }
            return
        }
        if (director.phase != ArenaPhase.Fighting) {
            soundPlayer.playShot(equippedId)
            return
        }
        // כוונת על פרס: אוספים אותו (בלי לצרוך כדור)
        val picked = loot.collect(crosshair, aspect, FIRE_SLACK + 0.03f)
        if (picked != null) {
            if (isGuest) {
                // אורח: המארח מאשר את האיסוף (הפרס יוסר גם אצלו בתמונת המצב הבאה)
                soundPlayer.play(Sfx.Pickup)
                CoopSync.sendTap(crosshair.x, crosshair.y, wide = true)
            } else {
                collectLoot(picked)
            }
            return
        }
        when (weapon.tryFire()) {
            ShotResult.Fired -> {
                soundPlayer.playShot(equippedId)
                tracerTarget = Offset(crosshairOnScreen.x, crosshairOnScreen.y)
            }
            else -> {
                // מחסנית ריקה או בטעינה: רק נקישה
                soundPlayer.play(Sfx.Empty)
                return
            }
        }
        val offsets = if (stats.pellets > 1) floatArrayOf(-SPREAD_OFFSET, 0f, SPREAD_OFFSET) else floatArrayOf(0f)
        for (offset in offsets) {
            val rolled = Catalog.rollDamage(stats.damage * teamBoost, kotlin.random.Random.nextFloat())
            // השחקן האוטומטי משחק עם נשק התחלתי: בעולם מתקדם נותנים לו נזק של שחקן שכבר שדרג, אחרת הגלים לא נגמרים
            val dmg = if (com.arsniper.StageTest.play && com.arsniper.StageTest.level == null) com.arsniper.game.progress.Progression.scaledHit(rolled) else rolled
            // הפיזור נמדד במסך: בפנורמה (רחבה מהמסך) הוא חלק קטן יותר מהרוחב
            val spreadX = offset * Shot.across
            if (isGuest) {
                CoopSync.sendFire(crosshair.x + spreadX, crosshair.y, dmg)
            } else {
                shootAt(Vec2(crosshair.x + spreadX, crosshair.y), dmg)
            }
        }
    }
    fireRef[0] = { fireNow() }

    // הצריח עצמאי: יורה על המפלצת הגלויה הקרובה אליו (לא לכוונת), גם כשהשחקן מסתכל לצד אחר, דרך אותה פגיעה כמו של הנשק
    fun turretTarget(): Vec2? {
        val scene = engine.currentScene
        val at = turretTracer.place
        return Hover.lifted(enemies, nowSeconds()).filter { it.isAlive }
            .sortedBy { kotlin.math.hypot((it.position.x - at.x) * aspect, it.position.y - at.y) }
            .firstNotNullOfOrNull { StageBot.openPoint(it, aspect, scene) }
    }
    fun turretAim(target: Vec2?) {
        turretTracer.aimX = (target ?: return).x
        turretTracer.aimY = target.y
        turretTracer.aimed = true
        turretTracer.aimedAt = System.nanoTime()
    }
    fun turretShoot() {
        val run = abilities.firstOrNull { it.kind == com.arsniper.game.engine.AbilityRun.Kind.Turret } ?: return
        val target = turretTarget() ?: return
        turretAim(target)
        turretTracer.shots++
        turretTracer.x = target.x
        turretTracer.y = target.y
        turretTracer.at = System.nanoTime()
        if (com.arsniper.StageTest.play && turretTracer.shots % 3 == 0) BotCamera.wide(context, "TurretShot", quick = true)
        soundPlayer.play(Sfx.TurretShot)
        val rolled = max(1, Catalog.rollDamage(stats.damage * run.turretPower, kotlin.random.Random.nextFloat()))
        val hit = if (com.arsniper.StageTest.play && com.arsniper.StageTest.level == null) com.arsniper.game.progress.Progression.scaledHit(rolled) else rolled
        if (isGuest) CoopSync.sendFire(target.x, target.y, hit) else shootAt(target, hit)
    }

    // הפצצה: פיצוץ על כל מפלצת גלויה, וכל הקליעים באוויר נמחקים
    fun bombBlast(share: Float) {
        val now = nowSeconds()
        var kills = 0
        val booms = ArrayList<Blast>()
        fire.clearAll()
        enemies = enemies.map { e ->
            if (!e.isAlive) return@map e
            val boss = e.id == ArenaDirector.BOSS_ID
            if (boss && (director.bossDying || director.bossShielded || com.arsniper.game.engine.BossEntrance.entering)) return@map e
            booms.add(Blast(x = e.position.x, y = e.position.y, kind = AccessoryKind.Bomb, label = "", radius = e.radius * 1.8f, bornNanos = frameNanos))
            val full = if (e.maxHp > 0) e.maxHp else hpFor(e.id)
            val hp = if (e.maxHp > 0) e.hp else full
            val damage = when {
                boss -> kotlin.math.ceil(full * 0.1f).toInt()
                com.arsniper.game.progress.Progression.baseHp(full) <= com.arsniper.game.engine.AbilityRun.BOMB_SMALL_HP -> full
                else -> max(1, kotlin.math.ceil(full * share).toInt())
            }
            if (hp > damage || boss) {
                e.copy(maxHp = full, hp = (hp - damage).coerceAtLeast(1), hurtAt = now)
            } else {
                kills++
                sfxMemo.lootSeen.add(e.id)
                e.copy(isAlive = false)
            }
        }
        blasts = blasts + booms
        // פיצוץ ענק באמצע הזירה, ופיצוץ קטן על כל מפלצת
        abilityBooms = listOf(AbilityBoom(0.5f, 0.8f, 0.66f, frameNanos)) + enemies.filter { it.id != ArenaDirector.BOSS_ID && booms.any { b -> b.x == it.position.x && b.y == it.position.y } }
            .map { AbilityBoom(it.position.x, it.position.y + it.radius, it.radius * 2.3f, frameNanos) }
        soundPlayer.play(Sfx.MegaBomb)
        shake = max(shake, 1.1f)
        if (kills > 0) score += scaled(kills * SHOCK_KILL_POINTS)
        showToast(if (kills > 0) "MEGA BOMB  x$kills" else "MEGA BOMB")
    }

    fun useAbility() {
        val run = abilities[abilityIndex]
        if (run.kind == com.arsniper.game.engine.AbilityRun.Kind.Shock) {
            if (com.arsniper.StageTest.play && shock.ready) BotCamera.wide(context, run.kind.name)
            triggerShock()
            return
        }
        if (director.phase != ArenaPhase.Fighting || director.bossDying || !run.ready) return
        // מול הבוס בעולם שלו עובדים רק המגן והלב
        if (realm.active && run.kind != com.arsniper.game.engine.AbilityRun.Kind.Shield && run.kind != com.arsniper.game.engine.AbilityRun.Kind.Heal) return
        if (run.kind == com.arsniper.game.engine.AbilityRun.Kind.Heal && (if (com.arsniper.StageTest.play) com.arsniper.StageTest.ability != null && StageBot.hearts >= ArenaDirector.MAX_HEARTS else director.hearts >= ArenaDirector.MAX_HEARTS)) {
            // לא מבזבזים את הלב כשהחיים מלאים
            showToast("HEARTS ARE FULL")
            return
        }
        if (!run.trigger()) return
        if (com.arsniper.StageTest.play) BotCamera.wide(context, run.kind.name)
        if (PlayerProfile.vibrationOn) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (run.kind) {
            com.arsniper.game.engine.AbilityRun.Kind.Shock -> {}
            com.arsniper.game.engine.AbilityRun.Kind.Shield -> { soundPlayer.play(Sfx.ShieldUp); showToast("SHIELD") }
            com.arsniper.game.engine.AbilityRun.Kind.Bomb -> bombBlast(run.bombShare)
            com.arsniper.game.engine.AbilityRun.Kind.Turret -> {
                turretTracer.place = engine.turretSpot(latestCamera, aspect)
                turretTracer.tall = engine.turretHeight(turretTracer.place.y)
                turretTracer.aimed = false
                turretTracer.at = 0L
                soundPlayer.play(Sfx.TurretLand); showToast("AUTO TURRET")
            }
            com.arsniper.game.engine.AbilityRun.Kind.Freeze -> { soundPlayer.play(Sfx.Freeze); showToast("FREEZE") }
            com.arsniper.game.engine.AbilityRun.Kind.Heal -> { director.heal(); if (com.arsniper.StageTest.play) StageBot.heal(); soundPlayer.play(Sfx.Heal); showToast("+1 HEART") }
            com.arsniper.game.engine.AbilityRun.Kind.TimeSlow -> { soundPlayer.play(Sfx.TimeSlow); showToast("TIME SLOW") }
        }
    }
    abilityRefs[0] = { turretShoot() }
    abilityRefs[2] = { turretTracer.lookedAt = System.nanoTime(); turretAim(turretTarget()) }
    fun switchAbility(step: Int) {
        if (abilities.size < 2) {
            showToast("MORE ABILITIES IN THE ARMORY")
            return
        }
        abilityIndex = (abilityIndex + step + abilities.size) % abilities.size
        abilitySwitchedAt = System.nanoTime()
        soundPlayer.play(Sfx.Empty)
    }
    abilityRefs[1] = {
        val run = abilities[abilityIndex]
        if (if (run.kind == com.arsniper.game.engine.AbilityRun.Kind.Shock) shock.ready else run.ready) useAbility()
        switchAbility(1)
    }
    coopShootRef[0] = { p, d ->
        shooter[0] = 1
        try { shootAt(p, d) } finally { shooter[0] = 0 }
    }
    coopTapRef[0] = { w, wide ->
        shooter[0] = 1
        try {
            val pickedLoot = loot.collect(w, latestAspect, if (wide) FIRE_SLACK + 0.03f else TAP_SLACK)
            if (pickedLoot != null) {
                collectLoot(pickedLoot, byGuest = true)
            } else {
                val hit = fire.intercept(w, latestAspect, TAP_SLACK)
                if (hit != null) onIntercept(hit)
            }
        } finally {
            shooter[0] = 0
        }
    }

    // מחיר ההחייאה הבאה (0 = אין החייאה). בגלים רגילים: פעם אחת. מול הבוס: בלי הגבלה, והמחיר מוכפל בכל פעם (3, 6, 12...)
    fun reviveCostNow(): Int = when {
        realm.active -> REVIVE_COST * (1 shl revives.coerceAtMost(5))
        revives < 1 -> REVIVE_COST
        else -> 0
    }

    // החייאה ביהלומים: חוזרים לאותו גל עם 2 לבבות, מחסנית והלם מלאים
    // byGuest (מארח): האורח כבר שילם מהיהלומים שלו. אם ההחייאה לא אפשרית, הוא מקבל החזר
    // byAd: שולם בצפייה בפרסומת, ולא נחשב להחייאת היהלומים
    fun reviveRun(byGuest: Boolean = false, byAd: Boolean = false) {
        if (director.phase != ArenaPhase.Lost || (!byAd && reviveCostNow() <= 0)) {
            if (byGuest) CoopSync.queueRefund()
            return
        }
        if (!byAd) {
            if (!byGuest && !PlayerProfile.spendDiamonds(reviveCostNow())) return
            revives += 1
        }
        if (isHost) CoopSync.queueRevived()
        enemies = emptyList()
        blasts = emptyList()
        usedFreeZones.clear()
        poofs = emptyList()
        loot.reset()
        fire.reset()
        weapon.refill()
        shock.chargeNow()
        AttackPose.ids = emptySet()
        AttackPose.progress = emptyMap()
        AttackPose.bossSinceFire = 999f
        AttackPose.sinceLaunch = emptyMap()
        AttackPose.bossStunned = false
        AttackPose.bossEnraged = false
        flash = 0f
        orbImpact = 0f
        slimeSplats = emptyList()
        sfxMemo.phase = null
        sfxMemo.damagedThisWave = true
        if (realm.active) {
            // בוס הקרח: חוזרים ישר לבוס, לא לחדר
            director.revive()
            director.enterRealm()
            realm.resumeAfterRevive()
        } else {
            realm.reset()
            director.revive()
        }
    }

    fun retry() {
        // ניסיון חדש: נטישה באמצע (לא אחרי כישלון) מורידה גביע, ואז מתחילים ספירה מחדש
        if (stage > 0 && coop == null && started && !sfxMemo.trophyLoss &&
            director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost) PlayerProfile.addTrophies(-1)
        sfxMemo.trophyLoss = false
        bankRun()
        if (isHost) CoopSync.queueRestart()
        revives = 0
        enemies = emptyList()
        blasts = emptyList()
        usedFreeZones.clear()
        score = 0
        scoreBy[0] = 0
        scoreBy[1] = 0
        sfxMemo.banked = 0
        runCoins = 0
        sfxMemo.damagedRun = false
        diamondsGained = 0
        flash = 0f
        orbImpact = 0f
        slimeSplats = emptyList()
        floaters = emptyList()
        poofs = emptyList()
        combo.reset()
        fire.reset()
        weapon.reset()
        shock.reset()
        abilities.forEach { it.reset() }
        abilityBooms = emptyList()
        com.arsniper.game.engine.WorldClock.reset()
        shockStart = 0L
        loot.reset()
        sfxMemo.lootSeen.clear()
        AttackPose.ids = emptySet()
        AttackPose.progress = emptyMap()
        AttackPose.bossSinceFire = 999f
        AttackPose.sinceLaunch = emptyMap()
        AttackPose.bossStunned = false
        AttackPose.bossEnraged = false
        realm.reset()
        if (ownWorld) { ownStart[0] = PlayerProfile.ownBest(ownId); ownStart[1] = 0 }
        director.restart()
    }

    // משחק משותף (מארח): פקודות האורח. הלם נזקף לאורח, החייאה שולמה כבר על ידו
    coopCmdRef[0] = { cmd ->
        when (cmd) {
            "shock" -> {
                shooter[0] = 1
                try { triggerShock() } finally { shooter[0] = 0 }
            }
            "revive" -> reviveRun(byGuest = true)
            "retry" -> retry()
            else -> Unit
        }
    }

    // אורח: החייאה ביהלומים שלו, ובקשת ניסיון חוזר מהמארח
    fun guestRevive() {
        if (director.phase != ArenaPhase.Lost || revives >= 1) return
        if (!PlayerProfile.spendDiamonds(REVIVE_COST)) return
        revives = 1
        CoopSync.sendCommand("revive")
    }

    // משחק משותף: אם המארח יצא או שהחיבור נפל, חוזרים ללובי
    if (coop != null) {
        LaunchedEffect(CoopSync.hostEnded, CoopClient.status) {
            if ((isGuest && CoopSync.hostEnded) || CoopClient.status != CoopStatus.Connected) onExit()
        }
    }

    // VERSUS: the clock, the shared scores, and the end. TIME: a loss costs three seconds and the wave starts again; ENDLESS: one life
    if (versus) {
        val R = com.arsniper.coop.RoomSync
        LaunchedEffect(Unit) {
            if (CoopClient.status != CoopStatus.Connected && R.others.isEmpty()) { onExit(); return@LaunchedEffect }
            var lostFor = 0f
            var tick = 0
            while (true) {
                delay(250)
                if (versusRef[0] == 0L) continue
                val gone = (System.nanoTime() - versusRef[0]) / 1e9f
                if (R.mode.seconds > 0) versusLeft = (R.mode.seconds - gone).toInt().coerceAtLeast(0)
                if (!versusDone) {
                    if (director.phase == ArenaPhase.Lost) {
                        lostFor += 0.25f
                        if (R.mode.seconds == 0) { if (lostFor >= 1f) versusDone = true }
                        else if (lostFor >= 3f) { lostFor = 0f; reviveRun(byAd = true) }
                    }
                    if (R.mode.seconds > 0 && gone >= R.mode.seconds) versusDone = true
                    // everybody else has left: nobody to play against
                    if (R.others.isNotEmpty() && R.others.values.all { it.left }) versusDone = true
                    if (CoopClient.status != CoopStatus.Connected && gone > 3f) { R.others.values.toList().forEach { p -> R.others[p.id] = p.copy(left = true) }; versusDone = true }
                    if (versusDone) { sfxMemo.holding = false; paused = false; bankRun() }
                }
                if (tick++ % 2 == 0) R.sendScore(score / COINS_DIVISOR, director.hearts, director.waveIndex + 1, versusDone)
            }
        }
    }

    // כפתור "אחורה": פותח את תפריט ההשהיה, ובתפריט פתוח חוזר למשחק
    BackHandler(enabled = true) {
        if (versusDone || (!versus && (director.phase == ArenaPhase.Won || director.phase == ArenaPhase.Lost))) {
            onExit()
        } else {
            sfxMemo.holding = false
            paused = !paused
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.height > 0) {
                    viewAspect = size.width.toFloat() / size.height.toFloat()
                    aspect = if (panoMode) photoRatio else viewAspect
                    screenHeightPx = size.height
                    sizeKnown = true
                }
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    zoom = (zoom * zoomChange)
                        .coerceIn(BASE_ZOOM, GameCamera.MAX_ZOOM)
                    // פנורמה: גרירה מזיזה את הכוונת (והמצלמה אחריה)
                    if (panoMode && size.width > 0 && size.height > 0) {
                        val vf = (viewAspect / aspect).coerceAtMost(1f)
                        crosshair = Vec2(
                            (crosshair.x - pan.x / size.width * vf / zoom).coerceIn(0f, 1f),
                            (crosshair.y - pan.y / size.height / zoom).coerceIn(0f, 1f)
                        )
                    }
                }
            }
            .pointerInput(Unit) {
                // נגיעה ישירה במה שהמפלצת יורה: עוצרת את הקליע. כל אצבע חדשה נבדקת מיד כשהיא יורדת, גם כשאצבע אחרת
                // מחזיקה את הג'ויסטיק או את כפתור הירי. detectTapGestures חיכה להרמת האצבע והתעלם מנגיעה כשיש עוד אצבע על המסך
                awaitPointerEventScope { while (true) for (change in awaitPointerEvent().changes) {
                    if (!change.changedToDown()) continue
                    val offset = change.position
                    if (director.phase == ArenaPhase.Fighting && size.width > 0 && size.height > 0) {
                        val cam = latestCamera
                        val world = Vec2(
                            (offset.x / size.width - 0.5f) / cam.zoom * cam.viewFraction + cam.center.x,
                            (offset.y / size.height - 0.5f) / cam.zoom + cam.center.y
                        )
                        if (isGuest) {
                            CoopSync.sendTap(world.x, world.y)
                        } else {
                            val picked = loot.collect(Vec2(world.x, world.y), latestAspect, TAP_SLACK)
                            if (picked != null) {
                                collectLoot(picked)
                            } else {
                                val result = fire.intercept(world, latestAspect, TAP_SLACK)
                                if (result != null) onIntercept(result)
                            }
                        }
                    }
                } }
            }
    ) {
        // העולם: רקע ואויבים, מוגדלים ומוזזים יחד לפי המצלמה
        Box(
            modifier = worldModifier
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = camera.zoom
                    scaleY = camera.zoom
                    val t = frameNanos / 1e9f
                    val shakeX = sin(t * 83f) * shake * size.width * 0.012f
                    val shakeY = cos(t * 97f) * shake * size.height * 0.016f
                    translationX = (0.5f - camera.center.x * camera.zoom) * size.width + shakeX
                    translationY = (0.5f - camera.center.y * camera.zoom) * size.height + shakeY
                    // שאיבת הארנה לפני הבוס (Android 13+): כל שכבת הארנה (רקע, מפלצות, אפקטים) מתעוותת יחד
                    val suck = bossSuctionEffect(suctionShader, realm.suctionProgress, size.width, size.height)
                    if (suck != null) {
                        renderEffect = suck
                    } else if (orbImpact > 0f) {
                        // פגיעת כדור אנרגיה: העולם מטשטש לרגע ומתחדד בחזרה (הממשק נשאר חד כדי שאפשר להמשיך לשחק).
                        // ב-Android 12 ומעלה בלבד; בישנים יותר אין טשטוש
                        val blur = OrbFx.blur(OrbFx.IMPACT_SECONDS - orbImpact) * 6f * density
                        if (blur > 0.5f) renderEffect = androidx.compose.ui.graphics.BlurEffect(blur, blur, androidx.compose.ui.graphics.TileMode.Clamp)
                    }
                }
        ) {
          // כשהווידאו של הבוס מכסה את המסך, לא מציירים את הארנה מתחתיו
          if (!realm.covering) {
            BackgroundLayer(photo = photo, colorFilter = null)
            // התמונה המעוצבת נכנסת בהדרגה מעל המקורית (בלי קפיצה כשהחישוב מסתיים)
            themed?.let { t ->
                var fadeIn by remember { mutableStateOf(false) }
                val fresh = themedFresh
                // עולם שנטען מהמטמון: מחכים כמה שניות על התמונה המקורית ורק אז ההפיכה (עולם שנוצר עכשיו: מיד)
                LaunchedEffect(Unit) {
                    if (fresh && !justCreatedWorld) kotlinx.coroutines.delay(WORLD_REVEAL_DELAY_MS)
                    fadeIn = true
                }
                val themedAlpha by androidx.compose.animation.core.animateFloatAsState(
                    if (fadeIn) 1f else 0f,
                    if (fresh) androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing) else androidx.compose.animation.core.tween(900),
                    label = "themedFade"
                )
                if (fresh) {
                    // מעבר ראשון: גל שמתפשט מהמרכז וממיר את המקור לעולם החדש, עם טבעת זוהרת בקצה
                    androidx.compose.foundation.layout.Box(
                        Modifier.drawWithContent {
                            val maxR = kotlin.math.hypot(size.width, size.height) / 2f
                            val r = maxR * themedAlpha
                            val path = androidx.compose.ui.graphics.Path().apply {
                                addOval(androidx.compose.ui.geometry.Rect(center, r))
                            }
                            clipPath(path) { this@drawWithContent.drawContent() }
                            if (themedAlpha < 0.995f) {
                                drawCircle(
                                    color = androidx.compose.ui.graphics.Color(0xFFBFEFFF).copy(alpha = 0.85f * (1f - themedAlpha)),
                                    radius = r,
                                    center = center,
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = size.height * 0.035f)
                                )
                            }
                        }
                    ) {
                        BackgroundLayer(photo = themedWide ?: t, colorFilter = null)
                    }
                } else {
                    androidx.compose.foundation.layout.Box(Modifier.graphicsLayer { alpha = themedAlpha }) {
                        BackgroundLayer(photo = themedWide ?: t, colorFilter = null)
                    }
                }
            }
            // בלי קישוטים ואפקטים בכל הארנות: רק השלג בטונדרה
            // ערפל הטונדרה, המעבר האחורי: מאחורי המפלצות
            if (style == ArenaStyle.Tundra) TundraSnow(nowNanos = frameNanos)
            // עולם המים: דגים קטנים ובועות ברקע (קישוט בלבד, אי אפשר לירות בהם), מתחת למפלצות
            if (style == ArenaStyle.Underwater) UnderwaterFish(
                nowNanos = frameNanos,
                floorAt = remember(scene) { scene?.let { sc -> { x: Float, y: Float -> sc.isWalkable(x, y) } } }
            )
            AbilityFloorLayer(abilities.firstOrNull { it.active && it.kind == com.arsniper.game.engine.AbilityRun.Kind.TimeSlow }, frameNanos)
            // המפלצות רק על התמונה: בתמונה צרה מהמסך הן נכנסות מקצה התמונה ולא מופיעות על הצדדים המטושטשים
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().drawWithContent {
                    val m = scene?.mapper
                    if (m == null) {
                        drawContent()
                    } else {
                        clipRect(
                            left = m.photoLeft * size.width,
                            right = m.photoRight * size.width
                        ) { this@drawWithContent.drawContent() }
                    }
                }
            ) {
                EnemyLayer(enemies = enemies, scene = scene, monsterSet = style.worldKey)
            }
            // ערפל צף מעל המפלצות: בטונדרה שני סוגי ערפל שמתחלפים (המעבר הקדמי), בשאר הארנות המעוצבות הכתמים הישנים
            CombatLayer(
                shots = fire.shots.toList(),
                telegraphs = fire.telegraphViews.toList(),
                time = fire.time,
                shotRadius = { fire.currentRadius(it) },
                altShots = style == ArenaStyle.Tundra || style == ArenaStyle.Cyber || style == ArenaStyle.Industrial || style == ArenaStyle.Ruins,
                arena = style.worldKey
            )
            LootLayer(loot = loot, nowNanos = frameNanos)
            EffectsLayer(blasts = blasts, nowNanos = frameNanos)
            AbilityBoomLayer(abilityBooms, frameNanos)
            PoofLayer(poofs = poofs, nowNanos = frameNanos)
            FloatingTextLayer(floaters = floaters, nowNanos = frameNanos)
          }
        }

        // פנורמה: חלקיקים, ערפל וחשכת קצוות צמודים למסך. המסגרת וכתמי הרצפה בעולם עצמו

        // עולם הקרח (בוס ארנת הקרח): שכבה קבועה למסך מעל הארנה ומתחת לכוונת, לנשק ולממשק
        // שכבת אנרגיה של השאיבה: מעל הארנה, מתחת לפורטל ולסרטון של הבוס
        if (realm.suctionProgress > 0f) BossSuctionOverlay(progress = realm.suctionProgress, warped = suctionShader != null)
        IceRealmLayer(
            realm = realm,
            nowNanos = frameNanos,
            paused = (paused && !versus) || versusDone || director.phase == ArenaPhase.Lost,
            shake = shake,
            // הרצפה של הארנה מניתוח התמונה (בלי ניתוח: החלק התחתון)
            floorAt = remember(scene) { scene?.let { sc -> { x: Float, y: Float -> sc.isWalkable(x, y) } } },
            worldAspect = aspect,
            camMap = cameraMap(camera.zoom, camera.viewFraction, camera.center.x, camera.center.y),
            bossZoom = camera.zoom,
            bossCenterX = camera.center.x,
            bossCenterY = camera.center.y
        )

        val tundraHud = TUNDRA_HUD_FRAME && style == ArenaStyle.Tundra && themed != null
        val hud = !com.arsniper.StageTest.photo
        if (hud) {
        // מריחות הסליים של החילזון: מעל העולם ומתחת לכוונת
        SlimeSplatOverlay(splats = slimeSplats, crosshairX = crosshairOnScreen.x, crosshairY = crosshairOnScreen.y, world = style.worldKey)
        LensImpactOverlay(impacts = lensImpacts, nowNanos = frameNanos)

        // הכוונת מצוירת במיקום המסך שלה
        // בזמן השאיבה גם הכוונת נשאבת (אותו עיוות כמו הארנה)
        Box(Modifier.fillMaxSize().graphicsLayer { renderEffect = bossSuctionEffect(suctionShader, realm.suctionProgress, size.width, size.height) }) {
            CrosshairOverlay(position = Offset(crosshairOnScreen.x, crosshairOnScreen.y))
        }

        // משחק משותף: הכוונת השקופה של השותף, וחץ כשהוא מכוון אל מחוץ למסך
        if (coop != null) {
            // frameNanos: read again on every frame
            val partners = frameNanos.let { CoopSync.freshAims() } + listOfNotNull(if (isHost) null else hostCross?.let { 1 to it })
            for ((pid, partner) in partners) {
                val ps = camera.worldToScreen(partner)
                if (ps.x in 0f..1f && ps.y in 0f..1f) {
                    CrosshairOverlay(position = Offset(ps.x, ps.y), alpha = 0.45f)
                } else {
                    OutlinedText(
                        if (ps.x < 0f) "◀ P$pid" else if (ps.x > 1f) "P$pid ▶" else "P$pid",
                        fontSize = 20.sp,
                        modifier = Modifier
                            .align(if (ps.x < 0f) Alignment.CenterStart else if (ps.x > 1f) Alignment.CenterEnd else Alignment.TopCenter)
                            .padding(horizontal = 12.dp, vertical = 120.dp)
                    )
                }
            }
        }

        // פנורמה: חיצים שמראים כמה מפלצות יש מחוץ למסך, מכל צד
        if (panoMode) {
            var leftCount = 0
            var rightCount = 0
            for (e in enemies) {
                if (!e.isAlive) continue
                var ex = e.position.x
                if (wraps) {
                    // בעטיפה: מודדים את הדרך הקצרה ביותר סביב המעגל
                    var d = ex - crosshair.x
                    if (d > ring / 2f) d -= ring else if (d < -ring / 2f) d += ring
                    ex = crosshair.x + d
                }
                val sx = camera.worldToScreen(Vec2(ex, e.position.y)).x
                if (sx < 0f) leftCount++ else if (sx > 1f) rightCount++
            }
            if (leftCount > 0) {
                OutlinedText("◀ $leftCount", fontSize = 24.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            }
            if (rightCount > 0) {
                OutlinedText("$rightCount ▶", fontSize = 24.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
            }
        }

        if (tundraHud) {
            TundraHudFrame(
                currency = { CurrencyBar(coins = runCoins, diamonds = PlayerProfile.diamonds, scale = HUD_SCALE) },
                hearts = { HeartsRow(hearts = director.hearts, max = ArenaDirector.MAX_HEARTS, scale = HUD_SCALE) },
                zoom = {
                    ZoomControls(
                        zoom = zoom / BASE_ZOOM,
                        onZoomIn = { zoom = (zoom + ZOOM_STEP * BASE_ZOOM).coerceAtMost(GameCamera.MAX_ZOOM) },
                        onZoomOut = { zoom = (zoom - ZOOM_STEP * BASE_ZOOM).coerceAtLeast(BASE_ZOOM) }
                    )
                },
                joystick = { Joystick(onMove = { joystick = it }) },
                fire = {
                    FireButton(
                        onPress = {
                            sfxMemo.holding = true
                            sfxMemo.autoTimer = 0f
                            fireNow()
                        },
                        onRelease = { sfxMemo.holding = false }
                    )
                },
                ammo = {
                    AmmoBar(
                        ammo = ammoShown,
                        magSize = weapon.magSize,
                        reloading = reloadingShown,
                        onReload = { weapon.reload() }
                    )
                }
            )
        } else CurrencyBar(
            coins = runCoins,
            diamonds = PlayerProfile.diamonds,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 14.dp, end = 18.dp)
        )

        if (PlayerProfile.fpsMeter) {
            // מד ביצועים: ממוצע FPS, והפריים הארוך ביותר ב-2 השניות האחרונות, ומספר אויבים/פיצוצים
            val stats = remember { floatArrayOf(0f, 0f, 0f, 0f, 0f) } // lastNanos, sumMs, frames, maxMs, windowStart
            var text by remember { mutableStateOf("") }
            val last = stats[0].toLong()
            if (frameNanos != 0L && frameNanos != last) {
                if (last != 0L) {
                    val ms = (frameNanos - last) / 1e6f
                    stats[1] += ms; stats[2] += 1f; if (ms > stats[3]) stats[3] = ms
                }
                stats[0] = frameNanos.toFloat()
                if (stats[2] >= 60f) {
                    text = "FPS ${(1000f * stats[2] / stats[1]).toInt()}  max ${stats[3].toInt()}ms  E${enemies.size} B${blasts.size} P${poofs.size}"
                    stats[1] = 0f; stats[2] = 0f; stats[3] = 0f
                }
            }
            if (text.isNotEmpty()) {
                androidx.compose.material3.Text(
                    text = text,
                    color = androidx.compose.ui.graphics.Color(0xFF7CFC00),
                    fontSize = 13.sp,
                    modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 84.dp)
                        .background(androidx.compose.ui.graphics.Color(0xCC000000)).padding(horizontal = 6.dp)
                )
            }
        }
        BonusFeed(
            items = toasts,
            nowNanos = frameNanos,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 140.dp)
        )

        ComboBadge(
            count = combo.count,
            multiplier = combo.multiplier,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 84.dp)
        )

        }
        val coopLine = if (coop != null) {
            val mine = if (isHost) scoreBy[0] else scoreBy[1]
            val other = if (isHost) scoreBy[1] else scoreBy[0]
            if (CoopClient.peers > 2) "TEAM ${score / COINS_DIVISOR}" else "YOU ${mine / COINS_DIVISOR}   PARTNER ${other / COINS_DIVISOR}"
        } else {
            null
        }
        if (hud) {
        if (coopLine != null) {
            OutlinedText(
                coopLine,
                fontSize = 14.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 138.dp)
            )
        }

        // בזמן בוס הקרח: הלבבות שקופים למחצה כדי לא להסתיר את הבוס, ובלי מצב הגל
        val bossView = realm.visible
        // קרב בוס בארנה: בלי שורת הגל, הלבבות קטנים, וקו חיים גדול של הבוס במקומם
        val bossFight = director.isBossWave && director.bossMax > 0 &&
            (director.phase == ArenaPhase.Fighting || director.phase == ArenaPhase.Won)
        if (!tundraHud) HeartsRow(
            hearts = director.hearts,
            max = ArenaDirector.MAX_HEARTS,
            scale = HUD_SCALE,
            modifier = Modifier
                .align(Alignment.TopCenter)
                // קרב בוס: קו החיים של הבוס למעלה, הלבבות מתחתיו ושקופים למחצה כדי לא להסתיר את הבוס
                .padding(top = if (bossFight) 54.dp else 8.dp)
                .graphicsLayer {
                    alpha = if (bossView || bossFight) 0.5f else 1f
                    val k = if (bossFight) 0.62f else 1f
                    scaleX = k
                    scaleY = k
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
        )

        if (!bossView && !bossFight) WaveStatus(
            wave = director.shownWave,
            waves = if (team != null) team.waves else if (director.keepGoing) 0 else director.shownCount,
            left = director.leftInWave,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (tundraHud) 74.dp else 56.dp)
        )

        // זום: עמודה אנכית בשמאל, ליד הג'ויסטיק (כמו מד התחמושת בצד ימין)
        if (!tundraHud) ZoomControlsVertical(
            // לשחקן מוצג הזום ביחס לבסיס: הרמה ההתחלתית היא x1.0
            zoom = zoom / BASE_ZOOM,
            onZoomIn = {
                zoom = (zoom + ZOOM_STEP * BASE_ZOOM).coerceAtMost(GameCamera.MAX_ZOOM)
            },
            onZoomOut = {
                zoom = (zoom - ZOOM_STEP * BASE_ZOOM).coerceAtLeast(BASE_ZOOM)
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp, bottom = 34.dp)
        )

        // האפקטים של היכולות: מעל הזירה, מאחורי הרובה והכפתורים
        AbilityEffect(abilities, turretTracer, shieldBlockedAt, shockStart, frameNanos, latestCamera)

        // הרובה בתחתית המסך (בלי מגע), ומד הכדורים מעל כפתור הירי
        if (weaponArt != null) {
            // מפלצת (או הכוונת) מאחורי הרובה: הרובה נעשה שקוף למחצה. הרובה מסתובב לכיוון הכוונת, אז בודקים מול
            // הקו שלו בפועל: מהבסיס בתחתית המרכז לכיוון הכוונת, באורך ורוחב של הרובה על המסך
            val weaponCovers = run {
                val va = viewAspect
                val bx = 0.5f * va; val by = 1.02f
                var dx = crosshairOnScreen.x * va - bx
                var dy = crosshairOnScreen.y - by
                val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(1e-3f)
                dx /= len; dy /= len
                val tx = bx + dx * WEAPON_LENGTH; val ty = by + dy * WEAPON_LENGTH
                fun near(px: Float, py: Float, reach: Float): Boolean {
                    val x = px * va
                    val ex = tx - bx; val ey = ty - by
                    val t = (((x - bx) * ex + (py - by) * ey) / (ex * ex + ey * ey)).coerceIn(0f, 1f)
                    val cx = bx + ex * t; val cy = by + ey * t
                    return (x - cx) * (x - cx) + (py - cy) * (py - cy) < reach * reach
                }
                near(crosshairOnScreen.x, crosshairOnScreen.y, WEAPON_HALF_WIDTH) || enemies.any { e ->
                    if (!e.isAlive) return@any false
                    val center = camera.worldToScreen(e.position)
                    val head = camera.worldToScreen(e.position.copy(y = e.position.y - 0.7f * e.radius))
                    near(center.x, center.y, WEAPON_HALF_WIDTH) || near(head.x, head.y, WEAPON_HALF_WIDTH)
                }
            }
            val weaponAlpha by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (weaponCovers) WEAPON_SEE_THROUGH_ALPHA else 1f,
                animationSpec = androidx.compose.animation.core.tween(180),
                label = "weaponAlpha"
            )
            ShotLayer(weaponArt, weapon, frameNanos, tracerTarget)
            // בזמן השאיבה הרובה נשאב יחד עם העולם (אותו עיוות)
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = weaponAlpha; renderEffect = bossSuctionEffect(suctionShader, realm.suctionProgress, size.width, size.height) }) {
                WeaponLayer(art = weaponArt, weapon = weapon, nowNanos = frameNanos, tracerTarget = tracerTarget, aimX = crosshairOnScreen.x, aimY = crosshairOnScreen.y)
            }
        }
        if (versus) VersusBoard(score / COINS_DIVISOR, versusDone, versusLeft, Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = 8.dp))
        if (coop != null || versus) {
            com.arsniper.ui.components.MicToggle(
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 124.dp, end = 16.dp)
            )
        }
        // כפתור היכולות: טבעת טעינה, ציור היכולת וחצים להחלפה. בין כפתור העצירה לכפתור הירי, ומתכווץ במסך נמוך
        run {
            val run = abilities[abilityIndex]
            val isShock = run.kind == com.arsniper.game.engine.AbilityRun.Kind.Shock
            val free = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp - 102 - 168
            AbilityButton(
                kind = run.kind,
                fraction = if (isShock) shock.fraction else if (run.active) run.activeFraction else run.fraction,
                ready = if (isShock) shock.ready else run.ready,
                active = run.active,
                enabled = director.phase == ArenaPhase.Fighting,
                width = (free * 1.1f).coerceIn(84f, 122f).dp,
                nowNanos = frameNanos,
                switchedAt = abilitySwitchedAt,
                onClick = { useAbility() },
                onSwitch = { switchAbility(it) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 168.dp)
            )
        }

        if (!tundraHud) AmmoBar(
            ammo = ammoShown,
            magSize = weapon.magSize,
            reloading = reloadingShown,
            onReload = { weapon.reload() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 22.dp, bottom = 34.dp)
        )

        if (!tundraHud) Joystick(
            onMove = { joystick = it },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 74.dp, bottom = 32.dp)
        )

        if (!tundraHud) FireButton(
            onPress = {
                sfxMemo.holding = true
                sfxMemo.autoTimer = 0f
                fireNow()
            },
            onRelease = { sfxMemo.holding = false },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 64.dp, bottom = 32.dp)
        )

        // קו החיים של הבוס, מתחת לסטטוס הגל
        if (director.isBossWave && director.bossMax > 0 &&
            (director.phase == ArenaPhase.Fighting || director.phase == ArenaPhase.Won)
        ) {
            BossBar(
                fraction = director.bossFraction,
                enraged = director.bossEnraged,
                name = bossNameOf(bossWorldKey),
                big = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
            )
        }

        // כרזות בין הגלים (דינמיות: כניסה, עצירה, יציאה)
        val bannerAge = (frameNanos - bannerStart) / 1e9f
        if (director.phase == ArenaPhase.Intro) {
            ArenaBanner(
                title = if (director.isBossWave) "BOSS!" else if (director.isWindowWave && !style.windowSniper) "WINDOW SNIPERS!" else if (windowStage && director.waveIndex == 0) "WINDOW STAGE" else "WAVE ${director.waveIndex + 1}",
                subtitle = if (director.isWindowWave && !style.windowSniper) "Zoom in on the windows" else if (windowStage && director.waveIndex == 0) "Zoom in on the windows" else null,
                age = bannerAge,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (director.phase == ArenaPhase.Clear) {
            ArenaBanner(
                title = "WAVE CLEAR!",
                subtitle = if (director.healedOnClear) "+1 \u2665" else null,
                age = bannerAge,
                modifier = Modifier.align(Alignment.Center)
            )
        }
        if (enragedStart != 0L) {
            ArenaBanner(
                title = "ENRAGED!",
                subtitle = null,
                age = (frameNanos - enragedStart) / 1e9f,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 70.dp)
            )
        }


        // כפתור השהיה (רק בזמן קרב)
        if (director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost && !paused) {
            HudImage(
                com.arsniper.R.drawable.hud_pause,
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 56.dp, end = 16.dp)
                    .size(width = 52.dp, height = 46.dp)
                    .clickable {
                        sfxMemo.holding = false
                        paused = true
                    }
            )
        }

        }

        // הבהוב אדום כשנפגעים
        if (hud) DamageFlash(alpha = flash)
        if (orbImpact > 0f) OrbImpactOverlay(age = OrbFx.IMPACT_SECONDS - orbImpact)

        if (aiOverlay) {
            AiWorldProgress(
                styleTitle = style.title,
                photo = photo,
                onPlayNow = { aiOverlay = false; paused = false }
            )
        }
        if (versusDone) VersusResult(score / COINS_DIVISOR, director.waveIndex + 1, runCoins, onExit)
        if (versus && versusRef[0] == 0L && scene != null) VersusWaiting()
        if (paused && !aiOverlay && !versusDone) {
            PauseMenu(
                onResume = { paused = false },
                onRestart = if (versus) null else ({
                    paused = false
                    if (isGuest) CoopSync.sendCommand("retry") else retry()
                }),
                onMainMenu = {
                    paused = false
                    // נטישת שלב במסע באמצע: -1 גביע (רק אם השלב כבר התחיל ועוד לא נגמר)
                    if (stage > 0 && coop == null && started && !sfxMemo.trophyLoss &&
                        director.phase != ArenaPhase.Won && director.phase != ArenaPhase.Lost) {
                        sfxMemo.trophyLoss = true
                        PlayerProfile.addTrophies(-1)
                    }
                    onExit()
                },
                onRecenter = if (panoMode) null else ({ crosshair = Vec2(0.5f, 0.5f); paused = false })
            )
        }

        if (!versus && (director.phase == ArenaPhase.Won || (director.phase == ArenaPhase.Lost && lostAge >= 1.0f))) {
            EndOverlay(
                won = director.phase == ArenaPhase.Won,
                stars = director.stars,
                score = runCoins,
                wave = director.waveIndex + 1,
                diamondsGained = diamondsGained,
                totalCoins = PlayerProfile.coins,
                reviveCost = reviveCostNow(),
                diamonds = PlayerProfile.diamonds,
                onRevive = { if (isGuest) guestRevive() else reviveRun() },
                adRevive = if (coop != null) null else com.arsniper.ads.ReviveAd.state,
                onAdRevive = { com.arsniper.ads.ReviveAd.show(context) { reviveRun(byAd = true) } },
                onRetry = { if (isGuest) CoopSync.sendCommand("retry") else retry() },
                onMenu = { onExit() },
                onNext = if (ownWorld) null else onNextArena,
                ownBest = if (ownWorld) PlayerProfile.ownBest(ownId) else -1,
                newRecord = ownStart[1] == 1,
                onKeepGoing = if (ownWorld) ({ director.continueEndless() }) else null,
                nextLabel = if (stage in 1 until com.arsniper.game.progress.JourneyStages.BOSS) "NEXT STAGE" else "WORLD MAP",
                trophies = endTrophies, xp = endXp,
                bonusText = listOfNotNull(coopLine?.let { if (CoopClient.peers > 2) null else it }, photoBonus, endOpened)
                    .joinToString("   ·   ").ifEmpty { null }
            )
        }
    }
}
/** מה כבר ננגן ממנו צליל: כמה קליעים יצאו, ובאיזה שלב היה הארנה בפריים הקודם */
private class SfxMemo {
    /** כבר ירד גביע בניסיון הזה (כישלון/נטישה: לכל היותר אחד לניסיון) */
    var trophyLoss: Boolean = false

    /** כמה מהמטבעות כבר נכנסו לפרופיל */
    var banked: Int = 0

    /** נפגע באחד הגלים הקודמים (לבונוס "בלי לאבד חיים") */
    var damagedRun: Boolean = false

    /** האם נפגעתי בגל הנוכחי (לבונוס "גל בלי נזק") */
    var damagedThisWave: Boolean = false
    val lootSeen = HashSet<Int>()
    var launches: Int = 0

    /** כפתור הירי לחוץ, וכמה זמן עבר מהירייה הרצופה האחרונה */
    var holding: Boolean = false
    var autoTimer: Float = 0f
    var phase: ArenaPhase? = null

    /** אורח במשחק משותף: כמה לבבות היו בתמונת המצב הקודמת (לזיהוי פגיעה בשחקן) */
    var guestHearts: Int = ArenaDirector.MAX_HEARTS

    /** אורח: מספר תמונת המצב האחרונה שעובדה (מד הלם ופרסים) */
    var guestSeq: Int = -1
}

/** מסגרת ה-HUD החדשה של הטונדרה (TundraHud). כבויה כרגע; החזרה = true */
private const val TUNDRA_HUD_FRAME = false

/** כמה זמן הארנה נשארת כמו שהיא (התמונה המקורית) לפני שהיא הופכת לעולם */
private const val WORLD_REVEAL_DELAY_MS = 2500L

/** רטט של מכת בוס (כרבע שנייה, חזק). בלי רטט במכשיר / בלי הרשאה: לא קורה כלום */
private fun bossHitVibrate(context: android.content.Context) {
    runCatching {
        val vib: android.os.Vibrator? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
        }
        vib?.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 180, 60, 120), intArrayOf(0, 255, 0, 200), -1))
    }
}

/** הרובה על המסך, ביחידות של גובה המסך: אורך מהבסיס לכיוון הכוונת, וחצי רוחב (כולל מרווח קטן) */
private const val WEAPON_LENGTH = 0.42f
private const val WEAPON_HALF_WIDTH = 0.09f

/** שקיפות הרובה כשמפלצת מאחוריו */
private const val WEAPON_SEE_THROUGH_ALPHA = 0.55f

/** גודל הלבבות, המטבעות והיהלומים במשחק (70% מהגודל המקורי) */
private const val HUD_SCALE = 0.7f

/** מכמה חלונות שמישים תמונה הופכת לשלב חלונות שלם (חלונות מתחת לממשק לא נספרים, לכן 4) */
private const val WINDOW_STAGE_MIN = 4

/** מכמה מחבואים שאינם חלון תמונה אישית היא כבר לא "שלב חלונות" */
private const val WINDOW_STAGE_MAX_COVERS = 3

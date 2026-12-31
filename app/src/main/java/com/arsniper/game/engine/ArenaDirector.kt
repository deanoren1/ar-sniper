package com.arsniper.game.engine

import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.EnemyState
import com.arsniper.game.model.Vec2
import kotlin.math.max

/** סוג הקליע שמפלצת יורה על השחקן */
enum class ShotKind {
    Orb, Bomb, Gas, Rock, Spike, Fire,

    /** רובה: צרור של כמה כדורי נותב מהירים. כל כדור רבע לב, ואי אפשר ליירט אותם: עוצרים את היורה בזמן קו הלייזר */
    Burst,

    /** טיל כתף: איטי, מסתחרר בספירלה עם שובל עשן, סופג 2 פגיעות. פוגע = לב שלם */
    Rocket,

    /** סלע מקדש זוהר של הקולוסוס: נזרק בקשת גבוהה ומסתובב, שובל אנרגיה ירוק, סופג 3 פגיעות. פוגע = סדק בזכוכית */
    Boulder
}

/**
 * דפוס הירייה: איך הקליע טס, ומה צריך לעשות כדי לעצור אותו. נפתחים בהדרגה (ShotStyle.patternOf):
 * גל ראשון = ירייה ישרה לכולם, ומשם כל סוג מקבל את הדפוס שלו.
 */
enum class ShotPattern {
    /** ישר אל השחקן (הירייה הקלאסית) */
    Single,

    /** מניפה: 3 קוצים במקביל, כל אחד שליש לב. צריך שלוש יריות מהירות, או לספוג קצת */
    Fan,

    /** זריקה בקשת: הסלע עולה גבוה ונוחת על המסך (סדק בזכוכית). איטי, 2 פגיעות */
    Lob,

    /** פצצה עם פתיל: נופלת מהבלון ואז טסה. מפוצצים אותה מוקדם = היא מתפוצצת ליד המפלצות (BACKFIRE) */
    Fuse,

    /** כדור מתנודד מצד לצד: קשה יותר לתפוס בכוונת */
    Wobble,

    /** ענן גז שמתפצל לשניים באמצע הדרך: כל חצי חצי לב */
    Split
}

/**
 * איזו ירייה יורה כל סוג מפלצת בעולם הנוכחי. ברירת המחדל היא Foe.shot;
 * עולמות עם נשק חם (בסיס צבאי, סייברפאנק, תעשייה) מחליפים חלק מהמפלצות לרובה או לטיל.
 */
object ShotStyle {
    @Volatile
    var overrides: Map<Foe, ShotKind> = emptyMap()

    fun kindOf(foe: Foe): ShotKind = overrides[foe] ?: foe.shot

    /** הרמה הגבוהה ביותר של דפוסי ירי בעולם הנוכחי (העולם הקלאסי, הראשון: רק עד 1) */
    @Volatile
    var tierCap: Int = 2

    fun capFor(key: String): Int = if (key == "classic") 1 else 2

    /**
     * דפוס הירייה לפי סוג המפלצת ורמת הגל (tier): 0 = גל ראשון, הכול ישר.
     * 1 = הקיפוד מניפה, הענק זורק בקשת, הבלון פצצת פתיל. 2 = גם התמנון מתנודד והחייזר מתפצל.
     * רובה וטיל (עולמות נשק חם) שומרים על ההתנהגות שלהם.
     */
    fun patternOf(foe: Foe, tier: Int): ShotPattern {
        val kind = kindOf(foe)
        // הסלע של הקולוסוס תמיד נזרק בקשת
        if (kind == ShotKind.Boulder) return ShotPattern.Lob
        if (kind == ShotKind.Burst || kind == ShotKind.Rocket || foe == Foe.Dragon) return ShotPattern.Single
        val t = minOf(tier, tierCap)
        return when (foe) {
            Foe.Hedgehog -> if (t >= 1) ShotPattern.Fan else ShotPattern.Single
            Foe.Giant -> if (t >= 1) ShotPattern.Lob else ShotPattern.Single
            Foe.Balloon -> if (t >= 1) ShotPattern.Fuse else ShotPattern.Single
            Foe.Octopus -> if (t >= 2) ShotPattern.Wobble else ShotPattern.Single
            Foe.Alien -> if (t >= 2) ShotPattern.Split else ShotPattern.Single
            Foe.Dragon -> ShotPattern.Single
        }
    }

    /** הירי לפי עולם (key = שם הארנה באותיות קטנות) */
    fun forArena(key: String): Map<Foe, ShotKind> = when (key) {
        "jungle" -> mapOf(Foe.Dragon to ShotKind.Boulder)
        "military" -> mapOf(Foe.Giant to ShotKind.Rocket, Foe.Hedgehog to ShotKind.Burst)
        // תעשייה, בזאר, חלל: כל מפלצת יורה את הקליע שמצויר בגיליון שלה (ארגז, חבית, אגרוף...). מי שיש לו נשק: MonsterSprites.SHOT_KINDS
        else -> emptyMap()
    }
}

/**
 * סוג מפלצת בארנה. row = שורת הספרייט בגיליון המפלצות (ורוד 0, סגול 1, ירוק 2, כתום 3, כחול 4).
 * כשיגיעו ספרייטים ייעודיים לכל סוג, רק row ישתנה.
 * hp = כמה פגיעות היא סופגת, threat = כמה "איום" היא מוסיפה למסך (מגביל כמה כבדות בו זמנית),
 * flightSeconds = כמה זמן הקליע שלה בדרך לשחקן, shotHp = כמה פגיעות הקליע סופג לפני שמתפוצץ.
 */
enum class Foe(
    val row: Int,
    val hp: Int,
    val threat: Int,
    val shot: ShotKind,
    val flightSeconds: Float,
    val shotHp: Int = 1
) {
    Balloon(row = 3, hp = 4, threat = 1, shot = ShotKind.Bomb, flightSeconds = 1.8f),
    Octopus(row = 1, hp = 3, threat = 2, shot = ShotKind.Orb, flightSeconds = 1.6f),
    Alien(row = 4, hp = 3, threat = 2, shot = ShotKind.Gas, flightSeconds = 1.9f),
    Giant(row = 0, hp = 4, threat = 3, shot = ShotKind.Rock, flightSeconds = 2.1f, shotHp = 2),
    Hedgehog(row = 2, hp = 2, threat = 3, shot = ShotKind.Spike, flightSeconds = 1.5f),

    /** הבוס: דרקון. אין לו שורה בגיליון הרגיל (row = 5), הוא מצויר מגיליון נפרד לפי BOSS_ID */
    Dragon(row = 5, hp = 70, threat = 5, shot = ShotKind.Fire, flightSeconds = 1.7f, shotHp = 2)
}

/**
 * גל אחד: הרשימה לפי סדר הכניסה (הסוג החדש בסוף), תקרת איום בו זמנית, כמה התקפות בו זמנית,
 * הזמן בין התקפות של אותה מפלצת, ומכפיל מהירות הקליעים (קטן = קליעים מהירים יותר).
 */
class WaveSpec(
    val foes: List<Foe>,
    val maxThreat: Int,
    val maxAttacks: Int,
    val cooldownMin: Float,
    val cooldownMax: Float,
    val flightScale: Float,
    /** גל צליפה בחלונות: כל המפלצות מציצות מחלונות. מדלגים עליו אם אין בתמונה מספיק חלונות */
    val windows: Boolean = false,
    /** רמת דפוסי הירי (ShotStyle.patternOf). -1 = לפי מספר הגל (0, 1, ומגל 3 ואילך 2) */
    val tier: Int = -1,
    /** גל חלונות שבתמונה בלי חלונות לא מדלגים עליו אלא משחקים אותו כגל רגיל (כך שמספר הגלים בשלב קבוע) */
    val windowsFallback: Boolean = false
)

/** מפלצת שנעלמה ממקום אחד (תקועה, או יצאה מהמסך) והופיעה במקום אחר: להצגת אפקט בשני המקומות */
class TeleportEvent(val from: Vec2, val to: Vec2)

enum class ArenaPhase {
    /** כרזה "WAVE n" לפני שהגל מתחיל */
    Intro,

    /** הגל רץ */
    Fighting,

    /** הגל נגמר, הפסקה קצרה לפני הבא */
    Clear,

    /** כל הגלים נגמרו */
    Won,

    /** נגמרו הלבבות */
    Lost
}

/**
 * מנהל הארנה: גלים, לבבות ויצירת המפלצות של כל גל. Kotlin טהור.
 *
 * המנוע (GameEngine) בוחר איפה ואיך מפלצת נכנסת. המנהל רק קובע כמה, ומאיזה סוג: מפלצת חדשה
 * שהמנוע יצר מקבלת סוג מהתור, ומספר האויב שלה משתנה כך ש-id % 5 הוא שורת הספרייט שלה
 * (כך הספרייט והחיים נקבעים לפי הסוג בלי לשנות את שכבת הציור).
 */
class ArenaDirector(initialWaves: List<WaveSpec> = DEFAULT_WAVES) {

    private var waves: List<WaveSpec> = initialWaves
    private var firstWaves: List<WaveSpec> = initialWaves

    /** עולם אישי: יוצר את הגלים שאחרי הניצחון (לפי מספר הגל). null = המשחק נגמר בגל האחרון */
    var endless: ((Int) -> WaveSpec)? = null

    /** CO-OP: the waves go on by themselves (from [endless]) up to this many; 0 = without an end, -1 = not in use */
    var goal: Int = -1

    /** CO-OP: monsters come where there are fewer of them, left or right, and closer after each other */
    var spread: Boolean = false

    /** השחקן ניצח ובחר להמשיך: מעכשיו הגלים לא נגמרים */
    var keepGoing: Boolean = false
        private set

    /** מחליפים את רשימת הגלים לפני תחילת הריצה (למשל תמונה עם הרבה חלונות שהופכת לשלב צליפה שלם) */
    fun useWaves(list: List<WaveSpec>) {
        if (list.isNotEmpty()) { waves = list; firstWaves = list; windowsCached = null }
    }

    var phase: ArenaPhase = ArenaPhase.Intro
        private set

    var waveIndex: Int = 0
        private set

    /** רמת דפוסי הירי של הגל (ShotStyle.patternOf): גל 1 = 0, גל 2 = 1, מגל 3 ובגל הבוס = 2 */
    val shotTier: Int get() = if (isBossWave) 2 else if (currentWave.tier >= 0) currentWave.tier else waveIndex.coerceAtMost(2)

    var hearts: Int = MAX_HEARTS
        private set

    /** כמה מפלצות מהגל הנוכחי כבר נהרגו, וכמה יש בו בסך הכול */
    var killedInWave: Int = 0
        private set
    var totalInWave: Int = 0
        private set

    /** כמה זמן נשאר לכרזה או להפסקה הנוכחית */
    var phaseTimer: Float = 0f
        private set

    /** לב חוזר אחרי כל כמה גלים (1 = אחרי כל גל) */
    var healEvery: Int = 1

    /** האם בהפסקה האחרונה חזר לב (להצגה בכרזה) */
    var healedOnClear: Boolean = false
        private set

    val waveCount: Int get() = waves.size

    /** מספר הגל להצגה (גל חלונות שדילגו עליו לא נספר), ומספר הגלים להצגה */
    val shownWave: Int get() = (0..waveIndex.coerceIn(0, waves.size - 1)).count { counts(it) }
    val shownCount: Int get() = waves.indices.count { counts(it) }
    private fun counts(i: Int): Boolean = !waves[i].windows || waves[i].windowsFallback || windowsOk() != false
    val currentWave: WaveSpec get() = waves[waveIndex.coerceIn(0, waves.size - 1)]
    /** בגל הבוס: כמה "נשאר" להצגה: הבוס עצמו (המפלצות הרגילות ממשיכות להגיע עד שהוא נופל) */
    val leftInWave: Int get() = if (isBossWave) (if (bossAlive) 1 else 0) else totalInWave - killedInWave

    /** מצב הבוס, מתעדכן בכל פריים: חיים, חיים מקסימליים, האם חי */
    var bossHp: Int = 0
        private set
    var bossMax: Int = 0
        private set
    var bossAlive: Boolean = false
        private set

    /** בשליש האחרון של החיים הבוס "כועס": יורה מהר יותר ותדיר יותר */
    val bossEnraged: Boolean get() = bossAlive && bossMax > 0 && bossHp * 3 <= bossMax

    /** שבר החיים שנשארו לבוס (0..1) */
    val bossFraction: Float get() = if (bossMax > 0) bossHp.toFloat() / bossMax else 0f

    private var minionCycle = 0

    /** כמה מפלצות רגילות חיות בגל הבוס, והזמן שנשאר בחלון שבו הבוס פגיע (אין מפלצות) */
    private var minionsAlive = 0
    private var bossWindow = BOSS_WINDOW_SECONDS

    /** הבוס מוגן כל עוד יש מפלצת רגילה חיה: אי אפשר לפגוע בבטן ובראש, רק בפה כשהוא נוצץ */
    // בוס שנכנס מפורטל: בלי מגן (היה לא ברור איפה פוגעים). במקום זה יש לו יותר חיים ונקודות תורפה בולטות
    val bossShielded: Boolean get() = (isBossWave && bossAlive && minionsAlive > 0 && !shieldBroken && !BossEntrance.portal) || bossArmored

    /** סוגים (שורות) שאין להם מפלצת בעולם הזה (הגיליון היה נופל לקלאסי) */
    var missingRows: ((Int) -> Boolean)? = null

    /** מצב בדיקה בלבד: השחקן האוטומטי נפגע */
    var onTestHurt: (() -> Unit)? = null

    /** מפלצת שעולה מהקרקע (לפי הציור) ולכן לא מוצבת להציץ מאחורי עצם או מחלון */
    var groundOnly: ((Int) -> Boolean)? = null

    /** לבוס יש ציורי הליכה (אחרת הוא עומד במקום: הזזה בלי צעדים נראית כמו תמונה שמחליקה) */
    var bossCanWalk: (() -> Boolean)? = null

    /** הבוס עסוק (מתכונן לירות, יורה או נפגע עכשיו): עוצר במקום */
    var bossBusy: (() -> Boolean)? = null
    private var bossX = 0.5f
    private var bossTarget = 0.5f
    private var bossPause = 2f
    private var bossSpan: Pair<Float, Float>? = null
    private var bossFeet: Float? = null

    /** נקודת הכניסה הרחוקה של בוס הפורטל: (רגליים, רדיוס) */
    private var bossFar: Pair<Float, Float>? = null
    private var bossFarSide = 1f

    /** כמה התקפות הבוס כבר שיגר (מתעדכן מ-EnemyFire) */
    var bossAttacks: Int = 0

    /**
     * בוס פורטל: שריון זמני. רבע מהחיים יורד, ואז הבוס חסין עד שהוא תוקף; כך הוא תמיד מספיק לתקוף (לפחות 3 פעמים)
     * ולא מת מירי רצוף בלי לעשות כלום
     */
    val bossArmored: Boolean get() = isBossWave && bossAlive && BossEntrance.portal && bossMax > 0 &&
        bossAttacks < 3 && bossHp * 4 <= bossMax * (3 - bossAttacks)

    /** גיבוי נגד תקיעה: אם המגן נשאר זמן רב (מפלצת שאי אפשר להגיע אליה או לראות), הוא נשבר עד שהמפלצות נהרגות */
    private var shieldTime = 0f
    private var shieldBroken = false

    /** הבוס נפל: אנימציית מוות רצה, ואז הארנה נוצחת */
    var bossDying: Boolean = false
        private set
    private var winTimer = 0f

    /** האם יש בתמונה מספיק חלונות לגל צליפה (אחרת מדלגים על גל החלונות). null = עוד אין תמונה */
    var windowsAvailable: (() -> Boolean?)? = null
    private var windowsCached: Boolean? = null

    /** התשובה נשמרת אחרי הפעם הראשונה (התמונה לא משתנה באמצע ריצה) */
    private fun windowsOk(): Boolean? = windowsCached ?: windowsAvailable?.invoke()?.also { windowsCached = it }

    /** האם הגל הנוכחי הוא גל צליפה בחלונות */
    val isWindowWave: Boolean get() = currentWave.windows && (!currentWave.windowsFallback || windowsOk() == true)

    /** גל החלונות בלי חלונות בתמונה: עוברים לגל שאחריו */
    private fun playable(index: Int): Int {
        var i = index
        while (i < waves.size - 1 && waves[i].windows && !waves[i].windowsFallback && windowsOk() != true) i++
        return i
    }

    /** האם הגל הנוכחי הוא גל הבוס */
    val isBossWave: Boolean get() = currentWave.foes.contains(Foe.Dragon)

    private val queue = ArrayDeque<Foe>()

    /** כמה פעמים ברצף מקום במחבוא/חלון סורב כי רק מעופפים נשארו (אחרי MAX מוותרים, כדי שהגל לא ייתקע) */
    private var hidingRefusals = 0
    private val foeById = HashMap<Int, Foe>()
    private val counted = HashSet<Int>()

    /** המצב האחרון של כל מפלצת חיה, כדי שאם היא נעלמת מהעולם אפשר להעביר אותה (אותם חיים) למקום אחר */
    private val lastSeen = HashMap<Int, Enemy>()
    private val teleportQueue = ArrayDeque<Enemy>()
    private val teleportEvents = ArrayList<TeleportEvent>()
    private var nextSeq = 0
    private var spawnCooldown = 0f
    private var invulnerableLeft = 0f
    private var pendingBonus = 0

    /** נקרא בתחילת כל גל, לפני שמפלצות נוצרות (הקושי העולה של עולם אישי) */
    var onWave: ((Int) -> Unit)? = null

    init {
        restart()
    }

    /** מתחיל ארנה מחדש: לבבות מלאים וגל 1 */
    fun restart() {
        hearts = MAX_HEARTS
        keepGoing = false
        waves = firstWaves
        foeById.clear()
        counted.clear()
        lastSeen.clear()
        teleportQueue.clear()
        teleportEvents.clear()
        pendingBonus = 0
        invulnerableLeft = 0f
        healedOnClear = false
        loadWave(0)
    }

    /** ממשיך ריצה שנקטעה: מתחילים בגל wave (מההתחלה שלו) עם הלבבות שנשארו */
    fun resumeAt(wave: Int, heartsLeft: Int) {
        restart()
        while (endless != null && wave > waves.size - 1) { keepGoing = true; addWaves() }
        hearts = heartsLeft.coerceIn(1, MAX_HEARTS)
        loadWave(playable(wave.coerceIn(0, waves.size - 1)))
    }

    private fun addWaves() {
        val make = endless ?: return
        val from = waves.size
        waves = waves + (0 until com.arsniper.game.progress.OwnWorld.BLOCK).map { make(from + it) }
    }

    /** אחרי ניצחון בעולם אישי: ממשיכים לגלים הבאים עם אותם לבבות (ולב נוסף) */
    fun continueEndless() {
        if (phase != ArenaPhase.Won || endless == null) return
        keepGoing = true
        nextBlock()
    }

    private fun nextBlock() {
        addWaves()
        // הבוס והעוזרות שהתפוצצו איתו לא "נעלמו": בלי הניקוי הן היו חוזרות בגל הבא
        foeById.clear()
        counted.clear()
        lastSeen.clear()
        teleportQueue.clear()
        bossDying = false
        phase = ArenaPhase.Clear
        phaseTimer = CLEAR_SECONDS
        healedOnClear = hearts < MAX_HEARTS
        if (healedOnClear) hearts += 1
    }

    /** הגל האחרון נגמר: ניצחון, או באינסופי עוד 5 גלים */
    private fun lastWaveDone() {
        val more = if (goal >= 0) goal == 0 || waves.size < goal else keepGoing
        if (more && endless != null) nextBlock() else phase = ArenaPhase.Won
    }

    private fun loadWave(wanted: Int) {
        val index = if (com.arsniper.StageTest.boss) waves.size - 1 else wanted
        waveIndex = index
        onWave?.invoke(index)
        queue.clear()
        // בוס פורטל: מתחילים רק עם הבוס (בלי בלגן של מפלצות סביבו). מפלצת עזר אחת מגיעה מדי פעם (bossWindow)
        if (BossEntrance.portal && waves[index].foes.contains(Foe.Dragon)) queue.add(Foe.Dragon) else queue.addAll(waves[index].foes)
        killedInWave = 0
        totalInWave = waves[index].foes.size
        bossHp = 0
        bossAttacks = 0
        bossMax = 0
        bossAlive = false
        minionCycle = 0
        shieldTime = 0f
        shieldBroken = false
        bossDying = false
        bossAge = 0f
        bossX = 0.5f
        bossTarget = 0.5f
        bossPause = 2f
        bossSpan = null
        bossFeet = null
        bossFar = null
        bossFarSide = if (kotlin.random.Random.nextBoolean()) 1f else -1f
        BossEntrance.reset()
        phase = ArenaPhase.Intro
        phaseTimer = if (isBossWave) BOSS_INTRO_SECONDS else INTRO_SECONDS
        spawnCooldown = 0f
        openWait = 0f
        emptyFor = 0f
        hidingRefusals = 0
    }

    /**
     * משחק משותף, אצל האורח: מעתיק את מצב הארנה שהמארח שלח (האורח לא מריץ את הגלים בעצמו, רק מציג).
     * "left" = כמה מפלצות נשארו בגל (בבוס: 1 כשהוא חי).
     */
    fun applyRemote(
        newPhase: ArenaPhase,
        wave: Int,
        newHearts: Int,
        left: Int,
        newBossHp: Int,
        newBossMax: Int,
        newBossAlive: Boolean,
        newBossDying: Boolean,
        healed: Boolean
    ) {
        phase = newPhase
        while (endless != null && wave > waves.size - 1) addWaves()
        waveIndex = wave.coerceIn(0, waves.size - 1)
        hearts = newHearts
        totalInWave = left.coerceAtLeast(0)
        killedInWave = 0
        bossHp = newBossHp
        bossMax = newBossMax
        bossAlive = newBossAlive
        bossDying = newBossDying
        healedOnClear = healed
    }

    /** סוג המפלצת של אויב (null אם זה לא אויב של הארנה) */
    fun foeOf(enemyId: Int): Foe? = foeById[enemyId]

    /** העברות מקום שקרו מאז הקריאה האחרונה (לאפקט "פוף") */
    fun takeTeleports(): List<TeleportEvent> {
        if (teleportEvents.isEmpty()) return emptyList()
        val out = ArrayList(teleportEvents)
        teleportEvents.clear()
        return out
    }

    /** ניקוד בונוס שנצבר מאז הקריאה האחרונה (סיום גל) */
    fun takeBonus(): Int {
        val value = pendingBonus
        pendingBonus = 0
        return value
    }

    /** החייאה אחרי הפסד: חוזרים לאותו גל עם 2 לבבות ומפלצות חדשות */
    fun revive() {
        if (phase != ArenaPhase.Lost) return
        hearts = REVIVE_HEARTS
        foeById.clear()
        counted.clear()
        lastSeen.clear()
        teleportQueue.clear()
        teleportEvents.clear()
        invulnerableLeft = 0f
        loadWave(waveIndex)
    }

    /** עולם הקרח: הבוס מתנהל מחוץ למנהל. המנהל רק עובר לקרב כדי שלבבות ופגיעות ימשיכו לעבוד כרגיל */
    fun enterRealm() {
        if (phase == ArenaPhase.Intro) {
            phase = ArenaPhase.Fighting
            bossAlive = false
        }
    }

    /** עולם הקרח: המנהל לא רץ בזמן הבוס, אז זמן החסינות אחרי פגיעה מתקדם כאן */
    fun realmTick(dt: Float) { invulnerableLeft = max(0f, invulnerableLeft - dt) }

    /** עולם הקרח: הבוס נוצח, הארנה נוצחת */
    fun realmWon() {
        if (phase == ArenaPhase.Fighting) {
            pendingBonus += BOSS_BONUS
            phase = ArenaPhase.Won
        }
    }

    /** פרס לב: מחזיר לב אחד. true אם הוסיף (כלומר חסר לב) */
    fun heal(): Boolean {
        if (phase != ArenaPhase.Fighting || hearts >= MAX_HEARTS) return false
        hearts += 1
        return true
    }

    /** המגן פועל: פגיעות לא מורידות לב. shieldBlocks = כמה נבלמו (לצליל) */
    var shielded = false
    var shieldBlocks = 0

    /** כוכבים בסוף ארנה מנצחת: לפי הלבבות שנשארו */
    val stars: Int get() = hearts.coerceIn(1, 3)

    /**
     * הקליע פגע בשחקן. מחזיר true אם ירד לב (אחרי פגיעה יש זמן חסינות קצר, ובמהלכו לא יורד לב).
     */
    fun hitPlayer(): Boolean {
        if (phase != ArenaPhase.Fighting) return false
        if (com.arsniper.StageTest.on && !com.arsniper.StageTest.play) return false
        if (invulnerableLeft > 0f) return false
        // היכולת SHIELD: הפגיעה נבלעת במגן
        if (shielded) {
            invulnerableLeft = INVULNERABLE_SECONDS
            shieldBlocks++
            return false
        }
        if (com.arsniper.StageTest.play) {
            // בדיקה: הפגיעה נספרת, אבל ממשיכים כדי לראות את כל הגלים
            invulnerableLeft = INVULNERABLE_SECONDS
            onTestHurt?.invoke()
            return false
        }
        hearts -= 1
        invulnerableLeft = INVULNERABLE_SECONDS
        if (hearts <= 0) {
            hearts = 0
            phase = ArenaPhase.Lost
        }
        return true
    }

    /**
     * מקדם את הארנה בפריים אחד ומחזיר את רשימת האויבים המעודכנת (עם מפלצות חדשות אם נוצרו).
     * engine = המנוע, שיוצר את המפלצות במקום המתאים בסצנה.
     */
    private var bossAge = 0f

    /** הבוס מופיע קטן ורחוק, צועד לכיוון השחקן וגדל עד לגודל הסופי */
    private fun approachBoss(dt: Float, list: List<Enemy>, engine: GameEngine? = null): List<Enemy> {
        if (list.none { it.id == BOSS_ID && it.isAlive }) return list
        bossAge += dt
        if (BossEntrance.portal) {
            // נכנס דרך פורטל: עומד מההתחלה במקומו ובגודלו הסופי (החשיפה עצמה בציור)
            BossEntrance.age = bossAge
            // קרוב לשחקן: הרגליים כמעט בתחתית המסך, הראש ברבע העליון
            // אחרי הפריצה הבוס זז לאט מצד לצד (לא עומד קפוא), כך שצריך לעקוב אחריו
            // אחרי היציאה מהפורטל: צועד על הרצפה בין נקודות, עוצר, יורה וממשיך (רק אם יש לו ציורי הליכה)
            // הרגליים על הרצפה שבתמונה (נמדד פעם אחת לכל בוס): בלי זה, ברצפה נמוכה הוא נראה מרחף
            val feet = bossFeet ?: (engine?.floorFeetY() ?: (PORTAL_BOSS_Y + PORTAL_BOSS_RADIUS)).also { bossFeet = it }
            // הבוס יוצא מהפורטל בקצה הרחוק של הרצפה (קטן), ואחרי שהפורטל נסגר צועד קדימה עד המקום הסופי
            if (bossFar == null) bossFar = engine?.farBossStart(feet, PORTAL_BOSS_RADIUS) ?: (feet to PORTAL_BOSS_RADIUS)
            val (farFeet, farRadius) = bossFar!!
            val t = ((bossAge - PORTAL_APPROACH_START) / PORTAL_APPROACH_SECONDS).coerceIn(0f, 1f)
            val k = t * t * (3f - 2f * t)
            val curFeet = farFeet + (feet - farFeet) * k
            val radius = farRadius + (PORTAL_BOSS_RADIUS - farRadius) * k
            // צועד באלכסון מהצד אל האמצע: ציורי ההליכה שלו מהצד, ככה הם מתאימים לתנועה
            if (farFeet < feet && bossCanWalk?.invoke() == true && t < 1f) {
                bossX = 0.5f + bossFarSide * PORTAL_APPROACH_SIDE * (1f - k)
                bossTarget = bossX
            }
            if (t >= 1f && bossCanWalk?.invoke() == true) walkBoss(dt, engine)
            val end = Vec2(bossX, curFeet - radius)
            return list.map {
                if (it.id == BOSS_ID && it.isAlive) it.copy(position = end, radius = radius, hidePos = end, peekPos = end) else it
            }
        }
        val t = (bossAge / BOSS_APPROACH_SECONDS).coerceIn(0f, 1f)
        val k = t * t * (3f - 2f * t)
        val radius = BOSS_START_RADIUS + (BOSS_RADIUS - BOSS_START_RADIUS) * k
        val pos = Vec2(0.5f, BOSS_START_Y + (BOSS_END_Y - BOSS_START_Y) * k)
        return list.map {
            if (it.id == BOSS_ID && it.isAlive) it.copy(position = pos, radius = radius, hidePos = pos, peekPos = pos) else it
        }
    }

    /** צעד אחד של הבוס: הולך לנקודה על הרצפה, עוצר לזמן קצר, ובוחר נקודה חדשה. עוצר כשהוא עסוק */
    private fun walkBoss(dt: Float, engine: GameEngine?) {
        val span = bossSpan ?: run {
            val feet = bossFeet ?: (PORTAL_BOSS_Y + PORTAL_BOSS_RADIUS)
            val (lo, hi) = engine?.floorSpan(feet) ?: (0.38f to 0.62f)
            // הבוס רחב: נשאר בתוך הרצפה, ולא יותר מ-0.22 מהאמצע (כך שתמיד רואים אותו כולו)
            val margin = 0.1f
            val min = (lo + margin).coerceIn(0.28f, 0.5f)
            val max = (hi - margin).coerceIn(0.5f, 0.72f)
            (min to max).also { bossSpan = it }
        }
        if (bossBusy?.invoke() == true) {
            bossTarget = bossX
            bossPause = max(bossPause, 0.6f)
            return
        }
        val d = bossTarget - bossX
        if (kotlin.math.abs(d) < 0.004f) {
            bossPause -= dt
            if (bossPause <= 0f && span.second - span.first > 0.06f) {
                var target = bossX
                for (i in 0 until 6) {
                    target = span.first + kotlin.random.Random.nextFloat() * (span.second - span.first)
                    if (kotlin.math.abs(target - bossX) > 0.08f) break
                }
                bossTarget = target
                bossPause = 1.2f + kotlin.random.Random.nextFloat() * 1.6f
            }
            return
        }
        val step = BOSS_WALK_SPEED * dt
        bossX += if (kotlin.math.abs(d) <= step) d else kotlin.math.sign(d) * step
    }

    fun step(dt: Float, enemiesIn: List<Enemy>, engine: GameEngine, aspect: Float): List<Enemy> {
        if (phase == ArenaPhase.Won || phase == ArenaPhase.Lost) return enemiesIn
        val enemies = approachBoss(dt, enemiesIn, engine)
        invulnerableLeft = max(0f, invulnerableLeft - dt)

        when (phase) {
            ArenaPhase.Intro -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) {
                    phase = ArenaPhase.Fighting
                    spawnCooldown = 0.3f
                }
                return enemies
            }

            ArenaPhase.Clear -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) loadWave(playable(waveIndex + 1))
                return enemies
            }

            else -> Unit
        }

        if (bossDying) {
            winTimer -= dt
            if (winTimer <= 0f) lastWaveDone()
            return enemies
        }

        // הריגות: אויב של הארנה שמסומן מת. אויב שנעלם מהרשימה בלי למות (יצא מהעולם) חוזר לתור
        for (e in enemies) {
            if (!e.isAlive && foeById.containsKey(e.id) && counted.add(e.id)) killedInWave++
        }
        // הבוס: מעדכנים חיים. כשהוא נופל הארנה נוצחת מיד (גם אם נשארו מפלצות רגילות)
        val boss = enemies.firstOrNull { it.id == BOSS_ID }
        if (boss != null) {
            bossMax = boss.maxHp
            bossHp = if (boss.isAlive) boss.hp.coerceAtLeast(1) else 0
            bossAlive = boss.isAlive
            if (!boss.isAlive && isBossWave) {
                // הבוס נפל: כל המפלצות הרגילות מתפוצצות איתו, ואחרי אנימציית המוות הארנה נוצחת
                bossDying = true
                winTimer = BOSS_DEATH_SECONDS
                pendingBonus += BOSS_BONUS
                return enemies.map { if (it.id != BOSS_ID && it.isAlive) it.copy(isAlive = false) else it }
            }
        }
        // כמה מפלצות רגילות חיות עכשיו: כל עוד יש כאלה, הבוס מוגן (הבטן והראש חסינים), רק הפה פגיע
        var minions = 0
        for (e in enemies) if (e.isAlive && e.id != BOSS_ID && foeById.containsKey(e.id)) minions++
        minionsAlive = minions
        if (isBossWave && bossAlive && minions > 0) {
            shieldTime += dt
            if (shieldTime >= SHIELD_FAILSAFE_SECONDS) shieldBroken = true
        } else {
            shieldTime = 0f
            shieldBroken = false
        }
        // בגל הבוס המפלצות הרגילות ממשיכות להגיע עד שהבוס נופל. אחרי שהאחרונה נהרגת יש לשחקן חלון
        // קצר לירות בבוס לפני שמגיעה הבאה
        if (isBossWave && bossAlive && queue.isEmpty() && teleportQueue.isEmpty()) {
            if (minions > 0) {
                bossWindow = BOSS_WINDOW_SECONDS
            } else {
                bossWindow -= dt
                if (bossWindow <= 0f) {
                    queue.addLast(MINIONS[minionCycle % MINIONS.size])
                    minionCycle++
                    bossWindow = if (BossEntrance.portal) PORTAL_MINION_GAP else BOSS_WINDOW_SECONDS
                }
            }
        }
        val present = HashSet<Int>()
        for (e in enemies) present.add(e.id)
        val iterator = foeById.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.key !in present) {
                if (entry.key !in counted) {
                    // נעלמה בלי למות (תקועה או יצאה מהמסך): תופיע במקום אחר, אותה מפלצת עם אותם חיים
                    val previous = lastSeen[entry.key]
                    if (previous != null && previous.isAlive) teleportQueue.addLast(previous) else queue.addFirst(entry.value)
                }
                counted.remove(entry.key)
                lastSeen.remove(entry.key)
                iterator.remove()
            }
        }

        var alive = 0
        var aliveArena = 0
        var threat = 0
        for (e in enemies) {
            if (!e.isAlive) continue
            alive++
            val foe = foeById[e.id] ?: continue
            aliveArena++
            threat += foe.threat
        }

        // הגל נגמר: התור ריק ואף מפלצת לא חיה
        if (queue.isEmpty() && teleportQueue.isEmpty() && aliveArena == 0) {
            if (waveIndex >= waves.size - 1) {
                lastWaveDone()
            } else {
                phase = ArenaPhase.Clear
                phaseTimer = CLEAR_SECONDS
                pendingBonus += CLEAR_BONUS * (waveIndex + 1)
                healedOnClear = hearts < MAX_HEARTS && (waveIndex + 1) % healEvery == 0
                if (healedOnClear) hearts += 1
            }
            return enemies
        }

        emptyFor = if (aliveArena == 0) emptyFor + dt else 0f
        // יצירת מפלצת הבאה, בכפוף לתקרת האיום
        spawnCooldown -= dt
        if ((queue.isNotEmpty() || teleportQueue.isNotEmpty()) && spawnCooldown <= 0f) {
            val moving = teleportQueue.firstOrNull()
            val next = if (moving != null) foeOfRow(moving) else queue.first()
            if (aliveArena == 0 || threat + next.threat <= currentWave.maxThreat) {
                // אין אף מפלצת על המסך: קודם מנסים דמות שנכנסת בגלוי, ולא מציצה שמתחילה מוסתרת.
                // וכשהבאה בתור מעופפת סורבה פעמיים ממחבוא, מכניסים אותה בחוץ (קודם ניסו 40 פעם: עד 12 שניות של מסך ריק)
                val open = nextNeedsOpen() || hidingRefusals >= 2 || (aliveArena == 0 && emptyFor < 0.7f && !engine.windowSniper && !isBossWave)
                engine.wantedSide = if (!spread) 0 else {
                    val here = enemies.filter { it.isAlive && it.id != BOSS_ID }
                    val left = here.count { it.position.x < 0.5f }
                    if (left * 2 == here.size) (if (kotlin.random.Random.nextBoolean()) 1 else -1) else if (left * 2 > here.size) 1 else -1
                }
                val grown = engine.replenish(enemies, alive + 1, aspect, openOnly = open)
                val adopted = adopt(grown)
                // רק כשהמנוע לא מצא לה מקום (ולא כשהיא מחכה שמפלצת הבלונים הקודמת תיפול). ניסיון אחד בכל RETRY_SECONDS
                if (open && grown.count { it.isAlive } <= alive) {
                    openWait += if (engine.windowSniper) OPEN_WAIT_SECONDS else RETRY_SECONDS
                    // בתמונה הזו אין לה איך להיכנס (חזית בניין בלי רצפה): מפלצת אחרת באה במקומה, והגל ממשיך
                    if (openWait >= (if (aliveArena == 0) EMPTY_WAIT_SECONDS else OPEN_WAIT_SECONDS)) {
                        openWait = 0f
                        hidingRefusals = 0
                        if (teleportQueue.isNotEmpty()) teleportQueue.removeFirst() else queue.removeFirst()
                        queue.addFirst(groundFoe())
                    }
                } else openWait = 0f
                rememberAlive(adopted)
                return adopted
            }
        }
        rememberAlive(enemies)
        return enemies
    }

    /** כמה זמן הבאה בתור, שחייבת להיכנס בגלוי, לא מצאה מקום */
    private var openWait = 0f

    /** כמה זמן אין אף מפלצת חיה בזמן קרב */
    private var emptyFor = 0f

    /** הבאה בתור לא יכולה להיות במחבוא (מעופפת או מפלצת בלונים), ואין בתור אחרת שיכולה */
    private fun nextNeedsOpen(): Boolean {
        val moving = teleportQueue.firstOrNull()
        if (moving != null) return Hover.isFlyer(moving) || Hover.isBalloonMonster(moving)
        return queue.isNotEmpty() && queue.all { it != Foe.Dragon && (it == Foe.Balloon || Hover.allFly(it.row)) }
    }

    /** סוג שיכול לעמוד במחבוא או בחלון ויש לו ציור בעולם הזה */
    private fun groundFoe(): Foe {
        val walkers = Foe.values().filter { it != Foe.Dragon && it != Foe.Balloon }
        return walkers.firstOrNull { !Hover.allFly(it.row) && missingRows?.invoke(it.row) != true } ?: walkers.first()
    }

    /** סוג המפלצת לפי המספר שלה (id % 5 = שורת הספרייט) */
    private fun foeOfRow(enemy: Enemy): Foe = foeById[enemy.id] ?: Foe.values().first { it.row == ((enemy.id % 5) + 5) % 5 }

    private fun rememberAlive(list: List<Enemy>) {
        for (e in list) {
            if (e.isAlive && foeById.containsKey(e.id)) lastSeen[e.id] = e
        }
    }

    /** מפלצת חדשה שהמנוע יצר מקבלת סוג מהתור: מספר חדש (id % 5 = שורת הספרייט) וחיים לפי הסוג */
    private fun adopt(list: List<Enemy>): List<Enemy> {
        var assigned = false
        val out = ArrayList<Enemy>(list.size)
        for (e in list) {
            if (e.isAlive && e.id < ID_BASE) {
                val hidingSpawn = e.kind == EnemyKind.Peek || e.kind == EnemyKind.Window
                // מפלצת שעוברת מקום: מעופפת או מפלצת בלונים לא נכנסת לחלון או מאחורי עצם
                val moving = teleportQueue.firstOrNull()?.takeIf { m ->
                    !(hidingSpawn && (Hover.isFlyer(m) || Hover.isBalloonMonster(m)))
                }?.also { teleportQueue.removeFirst() }
                if (moving != null) {
                    // אותה מפלצת (אותו מספר וחיים) במקום החדש
                    val foe = foeOfRow(moving)
                    foeById[moving.id] = foe
                    out.add(e.copy(id = moving.id, maxHp = moving.maxHp, hp = moving.hp))
                    teleportEvents.add(TeleportEvent(from = moving.position, to = e.position))
                    assigned = true
                    continue
                }
                // מפלצת בלונים אחת לכל היותר באוויר: אם כבר אחת מרחפת, מקדימים מפלצת אחרת מהתור
                val balloonAlive = list.any { it.isAlive && it.id >= ID_BASE && foeOfRow(it) == Foe.Balloon } ||
                    out.any { it.isAlive && foeById[it.id] == Foe.Balloon }
                // מפלצת הבלונים לעולם לא מציצה מאחורי עצם או מחלון: היא תמיד מרחפת בחוץ
                val hiding = e.kind == EnemyKind.Peek || e.kind == EnemyKind.Window
                // למחבוא/חלון: גם לא סוג שכל המראות שלו מעופפים (אלא אם המשחק כבר נתקע הרבה פעמים בלי מקום אחר)
                val pick = if (balloonAlive || hiding) queue.indexOfFirst {
                    it != Foe.Balloon && !(hiding && hidingRefusals < MAX_HIDING_REFUSALS && Hover.allFly(it.row))
                } else 0
                val queued = if (pick >= 0 && pick < queue.size) queue.removeAt(pick) else null
                if (queued == null) continue
                // לעולם אין מפלצת משלו לסוג הזה (למשל אין מפלצת בלונים מתחת למים): מחליפים בסוג שיש לו, ולא מפלצת קלאסית
                val foe = if (queued != Foe.Dragon && missingRows?.invoke(queued.row) == true)
                    Foe.values().firstOrNull { it != Foe.Dragon && it != Foe.Balloon && missingRows?.invoke(it.row) != true } ?: queued
                else queued // המנוע יצר יותר מהנדרש (או רק בלונים בתור והאחת עוד חיה): מוותרים
                if (foe == Foe.Dragon) {
                    // הבוס: גדול, עומד במרכז, מספר קבוע (BOSS_ID) כדי שיצויר מהגיליון שלו
                    foeById[BOSS_ID] = foe
                    val center = Vec2(0.5f, BOSS_START_Y)
                    out.add(
                        e.copy(
                            id = BOSS_ID, position = center, radius = BOSS_START_RADIUS, kind = EnemyKind.Static,
                            state = EnemyState.Exposed, spot = null, hidePos = center, peekPos = center,
                            exposure = 1f,
                            maxHp = com.arsniper.game.progress.Progression.scaledHp(if (BossEntrance.portal) (foe.hp * PORTAL_BOSS_HP_SCALE).toInt() else foe.hp),
                            hp = com.arsniper.game.progress.Progression.scaledHp(if (BossEntrance.portal) (foe.hp * PORTAL_BOSS_HP_SCALE).toInt() else foe.hp)
                        )
                    )
                    assigned = true
                    continue
                }
                // מציץ מאחורי עצם / חלון: רק מראה שלא עף (מעופף שצץ ונעלם מאחורי חפץ נראה סטטי ומוזר). מעופפים רק בחוץ
                var id = ID_BASE + nextSeq * 5 + foe.row
                nextSeq++
                if (e.kind == EnemyKind.Peek || e.kind == EnemyKind.Window) {
                    var tries = 0
                    while (tries < 8 && (Hover.isFlyer(e.copy(id = id)) || groundOnly?.invoke(id) == true)) {
                        id = ID_BASE + nextSeq * 5 + foe.row
                        nextSeq++
                        tries++
                    }
                    // לסוג הזה יש רק מראה מעופף (למשל תמנון עם מיכלי סילון): לא בחלון ולא מאחורי עצם.
                    // מחזירים אותו לתור; המקום הזה יקבל מפלצת אחרת, והוא ייכנס אחר כך בחוץ
                    if ((Hover.isFlyer(e.copy(id = id)) || Hover.isBalloonMonster(e.copy(id = id))) && hidingRefusals < MAX_HIDING_REFUSALS) {
                        queue.add(0, queued)
                        hidingRefusals++
                        continue
                    }
                }
                hidingRefusals = 0
                foeById[id] = foe
                // הראשונה על המסך לא מחכה מוסתרת עד 2.5 שניות לפני שהיא מציצה
                out.add(e.copy(id = id, timer = if (hiding && emptyFor > 0f) minOf(e.timer, 0.3f) else e.timer, maxHp = com.arsniper.game.progress.Progression.scaledHp(foe.hp * HP_SCALE), hp = com.arsniper.game.progress.Progression.scaledHp(foe.hp * HP_SCALE)))
                assigned = true
            } else {
                out.add(e)
            }
        }
        spawnCooldown = if (assigned) (if (spread) SPAWN_GAP_SECONDS * 0.6f else SPAWN_GAP_SECONDS) else RETRY_SECONDS
        return out
    }

    companion object {
        const val MAX_HEARTS = 3

        /** כמה זמן הבוס פגיע אחרי שהמפלצות הרגילות נהרגו, לפני שמגיעה הבאה */
        const val BOSS_WINDOW_SECONDS = 4f
        const val SHIELD_FAILSAFE_SECONDS = 22f
        const val REVIVE_HEARTS = 2
        const val INTRO_SECONDS = 1.0f
        const val BOSS_INTRO_SECONDS = 2.6f
        private const val OPEN_WAIT_SECONDS = 3f
        private const val EMPTY_WAIT_SECONDS = 1.2f
        const val CLEAR_SECONDS = 1.2f

        /** מרווח מינימלי בין יצירת מפלצות, כדי שלא ייכנסו כולן בבת אחת */
        const val SPAWN_GAP_SECONDS = 0.8f
        private const val MAX_HIDING_REFUSALS = 40
        private const val RETRY_SECONDS = 0.3f
        const val INVULNERABLE_SECONDS = 1.5f

        /** בונוס סיום גל, כפול מספר הגל */
        private const val CLEAR_BONUS = 200
        private const val BOSS_BONUS = 2000
        private const val BOSS_DEATH_SECONDS = 2.4f

        /** המפלצות הרגילות שמצטרפות לבוס, בסבב */
        private val MINIONS = listOf(Foe.Balloon, Foe.Octopus, Foe.Balloon, Foe.Alien)

        /** מספרי אויב מתחת לערך הזה יוצרים המנוע, מעליו המנהל */
        private const val ID_BASE = 100_000

        /** כל נקודת חיים של מפלצת רגילה שווה פעמיים: נשק פשוט צריך פי 2 יותר יריות (הבוס לא מושפע) */
        const val HP_SCALE = 2

        /** מספר קבוע לבוס (id % 5 אינו 3, כדי שלא ייחשב מפלצת בלונים) */
        const val BOSS_ID = 300_002

        /** רדיוס הבוס ביחידות גובה מסך */
        const val BOSS_RADIUS = 0.17f
        const val BOSS_START_RADIUS = 0.05f
        const val BOSS_START_Y = 0.36f
        const val BOSS_END_Y = 0.56f
        const val BOSS_APPROACH_SECONDS = 6f

        /** בוס שנכנס מפורטל: עומד קרוב וגדול */
        const val PORTAL_BOSS_Y = 0.56f
        const val PORTAL_BOSS_RADIUS = 0.17f

        /** הבוס מתחיל לצעוד קדימה כשהפורטל כבר נסגר ונעלם, וההתקרבות נמשכת כמה שניות */
        const val PORTAL_APPROACH_START = BossEntrance.CLOSE + 0.6f
        const val PORTAL_APPROACH_SECONDS = 5f
        /** כמה מהצד (חלק מרוחב המסך) הבוס יוצא מהפורטל הרחוק */
        const val PORTAL_APPROACH_SIDE = 0.14f

        /** כמה הבוס זז לצדדים (ביחידות רוחב מסך) */
        const val PORTAL_BOSS_SWAY = 0f

        /** מהירות הצעידה של בוס הפורטל (חלק מרוחב המסך בשנייה): צעדים כבדים ואיטיים */
        const val BOSS_WALK_SPEED = 0.055f

        /** בוס הפורטל: יותר חיים (אין לו מגן, ויש לו נקודות תורפה של נזק כפול ומשולש) */
        // 30.12: 2.48 יחד עם HP_SPAN 21 = בדיוק 10% יותר חיים לבוס ב-Ruins (Dean אהב אותו וביקש +10%)
        const val PORTAL_BOSS_HP_SCALE = 2.48f

        /** בוס פורטל: כמה שניות בלי מפלצות עזר לפני שמגיעה הבאה (אחת בכל פעם) */
        const val PORTAL_MINION_GAP = 9f
        /**
         * צליפה בחלונות (עולם העננים): 5 גלים בלי בוס, רק מפלצות שעומדות בחלון (בלי הבלון שמרחף).
         * יותר מפלצות בכל גל, הן מציצות לרגע ויורות, והקצב עולה מגל לגל
         */
        val SNIPER_WAVES: List<WaveSpec> = listOf(
            WaveSpec(
                foes = listOf(Foe.Octopus, Foe.Octopus, Foe.Octopus, Foe.Octopus, Foe.Alien),
                maxThreat = 4, maxAttacks = 1, cooldownMin = 3.6f, cooldownMax = 5.6f, flightScale = 1.25f
            ),
            WaveSpec(
                foes = listOf(Foe.Octopus, Foe.Alien, Foe.Octopus, Foe.Alien, Foe.Octopus, Foe.Hedgehog),
                maxThreat = 5, maxAttacks = 1, cooldownMin = 3.2f, cooldownMax = 5.0f, flightScale = 1.15f
            ),
            WaveSpec(
                foes = listOf(Foe.Alien, Foe.Octopus, Foe.Hedgehog, Foe.Alien, Foe.Octopus, Foe.Hedgehog, Foe.Giant),
                maxThreat = 6, maxAttacks = 2, cooldownMin = 2.8f, cooldownMax = 4.6f, flightScale = 1.1f
            ),
            WaveSpec(
                foes = listOf(Foe.Hedgehog, Foe.Alien, Foe.Giant, Foe.Octopus, Foe.Hedgehog, Foe.Alien, Foe.Giant, Foe.Octopus),
                maxThreat = 7, maxAttacks = 2, cooldownMin = 2.4f, cooldownMax = 4.0f, flightScale = 1.05f
            ),
            WaveSpec(
                foes = listOf(
                    Foe.Giant, Foe.Hedgehog, Foe.Alien, Foe.Octopus, Foe.Giant,
                    Foe.Hedgehog, Foe.Alien, Foe.Octopus, Foe.Giant, Foe.Hedgehog
                ),
                maxThreat = 8, maxAttacks = 3, cooldownMin = 2.0f, cooldownMax = 3.6f, flightScale = 1.0f
            )
        )

        private fun w(vararg foes: Foe, threat: Int, attacks: Int, cd: Float, flight: Float, tier: Int, windows: Boolean = false) =
            WaveSpec(foes.toList(), threat, attacks, cd, cd * 1.6f, flight, windows, tier, windowsFallback = windows)

        /**
         * מסע העולם: 5 שלבים, כל אחד על תמונה אחרת, ובכל שלב 5 גלים. בשלב 5 (שלב הבוס) גל 6 הוא הבוס.
         * כמו ב-Stage Lab: כל סוגי המפלצות נכנסים מההתחלה (כל שלב מתחיל בתמנון ובלון), בלי הדרגתיות של סוגים.
         * גל 4 הוא גל חלונות אם יש בתמונה חלונות מתאימים, ואחרת גל רגיל. הקושי עולה מגל לגל ומשלב לשלב
         */
        val STAGE_WAVES: List<List<WaveSpec>> = listOf(
            listOf(
                w(Foe.Octopus, Foe.Balloon, Foe.Alien, Foe.Hedgehog, threat = 4, attacks = 1, cd = 3.85f, flight = 1.27f, tier = 0),
                w(Foe.Alien, Foe.Octopus, Foe.Balloon, Foe.Hedgehog, Foe.Giant, threat = 4, attacks = 1, cd = 3.77f, flight = 1.26f, tier = 0),
                w(Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Octopus, Foe.Alien, Foe.Giant, threat = 4, attacks = 1, cd = 3.7f, flight = 1.25f, tier = 0),
                w(Foe.Octopus, Foe.Alien, Foe.Hedgehog, Foe.Octopus, Foe.Giant, threat = 4, attacks = 2, cd = 3.62f, flight = 1.24f, tier = 0, windows = true),
                w(Foe.Balloon, Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog, Foe.Octopus, Foe.Giant, Foe.Hedgehog, threat = 4, attacks = 2, cd = 3.55f, flight = 1.23f, tier = 1)
            ),
            listOf(
                w(Foe.Octopus, Foe.Balloon, Foe.Hedgehog, Foe.Alien, threat = 4, attacks = 2, cd = 3.48f, flight = 1.22f, tier = 1),
                w(Foe.Balloon, Foe.Alien, Foe.Octopus, Foe.Giant, Foe.Hedgehog, threat = 5, attacks = 2, cd = 3.4f, flight = 1.2f, tier = 1),
                w(Foe.Alien, Foe.Octopus, Foe.Balloon, Foe.Hedgehog, Foe.Octopus, Foe.Giant, threat = 5, attacks = 2, cd = 3.33f, flight = 1.19f, tier = 1),
                w(Foe.Alien, Foe.Octopus, Foe.Hedgehog, Foe.Alien, Foe.Giant, threat = 5, attacks = 2, cd = 3.25f, flight = 1.18f, tier = 1, windows = true),
                w(Foe.Octopus, Foe.Balloon, Foe.Alien, Foe.Hedgehog, Foe.Balloon, Foe.Giant, Foe.Octopus, Foe.Alien, threat = 5, attacks = 2, cd = 3.18f, flight = 1.17f, tier = 1)
            ),
            listOf(
                w(Foe.Octopus, Foe.Balloon, Foe.Alien, Foe.Giant, threat = 5, attacks = 2, cd = 3.1f, flight = 1.16f, tier = 1),
                w(Foe.Hedgehog, Foe.Octopus, Foe.Balloon, Foe.Alien, Foe.Giant, Foe.Alien, threat = 5, attacks = 2, cd = 3.03f, flight = 1.15f, tier = 1),
                w(Foe.Balloon, Foe.Alien, Foe.Octopus, Foe.Hedgehog, Foe.Giant, Foe.Octopus, threat = 6, attacks = 2, cd = 2.95f, flight = 1.14f, tier = 2),
                w(Foe.Octopus, Foe.Hedgehog, Foe.Alien, Foe.Giant, Foe.Octopus, Foe.Alien, threat = 6, attacks = 2, cd = 2.88f, flight = 1.13f, tier = 2, windows = true),
                w(Foe.Alien, Foe.Balloon, Foe.Octopus, Foe.Hedgehog, Foe.Giant, Foe.Balloon, Foe.Octopus, Foe.Hedgehog, threat = 6, attacks = 3, cd = 2.8f, flight = 1.12f, tier = 2)
            ),
            listOf(
                w(Foe.Octopus, Foe.Balloon, Foe.Hedgehog, Foe.Alien, Foe.Giant, threat = 6, attacks = 3, cd = 2.73f, flight = 1.1f, tier = 2),
                w(Foe.Alien, Foe.Balloon, Foe.Octopus, Foe.Giant, Foe.Hedgehog, Foe.Octopus, threat = 6, attacks = 3, cd = 2.65f, flight = 1.09f, tier = 2),
                w(Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog, Foe.Alien, Foe.Giant, Foe.Octopus, threat = 6, attacks = 3, cd = 2.58f, flight = 1.08f, tier = 2),
                w(Foe.Hedgehog, Foe.Octopus, Foe.Alien, Foe.Giant, Foe.Alien, Foe.Octopus, threat = 7, attacks = 3, cd = 2.5f, flight = 1.07f, tier = 2, windows = true),
                w(Foe.Balloon, Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog, Foe.Octopus, Foe.Giant, Foe.Alien, Foe.Hedgehog, threat = 7, attacks = 3, cd = 2.42f, flight = 1.06f, tier = 2)
            ),
            listOf(
                w(Foe.Octopus, Foe.Balloon, Foe.Alien, Foe.Hedgehog, Foe.Giant, threat = 7, attacks = 3, cd = 2.35f, flight = 1.05f, tier = 2),
                w(Foe.Balloon, Foe.Octopus, Foe.Giant, Foe.Alien, Foe.Hedgehog, Foe.Octopus, threat = 7, attacks = 3, cd = 2.28f, flight = 1.04f, tier = 2),
                w(Foe.Alien, Foe.Hedgehog, Foe.Balloon, Foe.Octopus, Foe.Giant, Foe.Alien, Foe.Balloon, threat = 7, attacks = 3, cd = 2.2f, flight = 1.03f, tier = 2),
                w(Foe.Octopus, Foe.Alien, Foe.Hedgehog, Foe.Giant, Foe.Octopus, Foe.Alien, threat = 7, attacks = 3, cd = 2.12f, flight = 1.02f, tier = 2, windows = true),
                w(Foe.Balloon, Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog, Foe.Octopus, Foe.Giant, Foe.Alien, Foe.Hedgehog, threat = 7, attacks = 3, cd = 2.05f, flight = 1.01f, tier = 2),
                WaveSpec(listOf(Foe.Dragon, Foe.Balloon, Foe.Octopus), 9, 3, 2.4f, 3.6f, 1.0f)
            )
        )

        val DEFAULT_WAVES: List<WaveSpec> = listOf(
            // גל 1: מגוון מההתחלה (תמנון, חייזר, בלון, קיפוד), כל אחד פעם אחת
            WaveSpec(
                foes = listOf(Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog),
                maxThreat = 4, maxAttacks = 1, cooldownMin = 3.85f, cooldownMax = 6.05f, flightScale = 1.27f
            ),
            // גל 2: מופיע הענק
            WaveSpec(
                foes = listOf(Foe.Alien, Foe.Octopus, Foe.Balloon, Foe.Hedgehog, Foe.Giant),
                maxThreat = 4, maxAttacks = 2, cooldownMin = 3.3f, cooldownMax = 5.5f, flightScale = 1.16f
            ),
            // גל 3: מופיע הענק
            WaveSpec(
                foes = listOf(Foe.Octopus, Foe.Alien, Foe.Octopus, Foe.Alien, Foe.Giant),
                maxThreat = 5, maxAttacks = 2, cooldownMin = 2.86f, cooldownMax = 4.84f, flightScale = 1.1f
            ),
            // גל 4: מופיע הקיפוד
            WaveSpec(
                foes = listOf(Foe.Balloon, Foe.Alien, Foe.Balloon, Foe.Alien, Foe.Giant, Foe.Hedgehog),
                maxThreat = 6, maxAttacks = 2, cooldownMin = 2.42f, cooldownMax = 4.4f, flightScale = 1.05f
            ),
            // גל 5: כולם יחד
            WaveSpec(
                foes = listOf(
                    Foe.Balloon, Foe.Octopus, Foe.Alien, Foe.Balloon, Foe.Hedgehog,
                    Foe.Octopus, Foe.Giant, Foe.Alien, Foe.Hedgehog
                ),
                maxThreat = 7, maxAttacks = 3, cooldownMin = 1.98f, cooldownMax = 3.74f, flightScale = 1.0f
            ),
            // גל 6: צליפה בחלונות, רק אם יש בתמונה חלונות (אחרת מדלגים). בלי בלון, כי הוא לא מציץ מחלון
            WaveSpec(
                foes = listOf(Foe.Octopus, Foe.Alien, Foe.Octopus, Foe.Hedgehog, Foe.Alien, Foe.Octopus, Foe.Giant),
                maxThreat = 6, maxAttacks = 2, cooldownMin = 2.6f, cooldownMax = 4.4f, flightScale = 1.05f,
                windows = true
            ),
            // גל 7: הבוס, הדרקון
            WaveSpec(
                foes = listOf(Foe.Dragon, Foe.Balloon, Foe.Octopus),
                maxThreat = 9, maxAttacks = 3, cooldownMin = 2.4f, cooldownMax = 3.6f, flightScale = 1.0f
            )
        )
    }
}

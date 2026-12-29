package com.arsniper.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import com.arsniper.game.engine.ArenaDirector
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * פריים אחד של מפלצת: התמונה כוללת מסגרת לבנה (סטיקר) סביב הדמות, ולכן גדולה מהדמות עצמה ב-pad פיקסלים
 * מכל צד. width ו-height הם הגודל של הדמות עצמה, בלי המסגרת.
 */
class MonsterSprite(
    val image: ImageBitmap,
    val width: Int,
    val height: Int,
    val pad: Int
)

/** אילו אויבים מתכוננים עכשיו לירות (GameScreen מעדכן בכל פריים): הם מציגים את תנוחת ההתקפה */
object AttackPose {
    /** הפגיעה האחרונה בנקודת תורפה של הבוס (מזהה האזור והזמן), לתגובה שונה לכל אזור */
    @Volatile
    var bossReactZone: String? = null
    @Volatile
    var bossReactAt: Long = 0L

    @Volatile
    var ids: Set<Int> = emptySet()

    /** התקדמות ההכנה של כל מפלצת מתכוננת (0..1), לאנימציית הבוס */
    @Volatile
    var progress: Map<Int, Float> = emptyMap()

    /** כמה שניות עברו מאז שכל מפלצת ירתה (רק מי שירתה לאחרונה, פחות מ-RELEASE_SECONDS), לתנוחת השחרור */
    @Volatile
    var sinceLaunch: Map<Int, Float> = emptyMap()

    const val RELEASE_SECONDS = 0.5f

    /** הבוס: כמה שניות מאז הירייה האחרונה, והאם הוא מסוחרר */
    @Volatile
    var bossSinceFire: Float = 999f

    @Volatile
    var bossStunned: Boolean = false

    /** הבוס כועס (שליש חיים אחרון): אדום, נע מהר ורועד */
    @Volatile
    var bossEnraged: Boolean = false

    /** הבוס נחת (נכנס לשלב הכועס): הזמן (שניות, שעון nanoTime) שבו התחילה הנחיתה, ואורך אנימציית הנחיתה */
    @Volatile
    var bossLandedAt: Double = -1e9
    const val LAND_SECONDS = 0.9f
}

/** אנימציות הבוס: נשימה/כנפיים בעמידה, הכנה (פה נפתח ונדלק), ירייה, ופגיעה (האחרון: מסוחרר עם כוכבים) */
class BossAnim(
    val idle: List<MonsterSprite>,
    val prep: List<MonsterSprite>,
    val fire: List<MonsterSprite>,
    val hit: List<MonsterSprite>,
    /** מוות: 6 פריימים (נופל, שוכב, מתפוצץ) */
    val death: List<MonsterSprite>,
    /** הדרקון אחרי הנחיתה (השלב הכועס): אותן אנימציות על הקרקע, ואנימציית הנחיתה עצמה. null בבוסים אחרים */
    val land: BossAnim? = null,
    val landing: List<MonsterSprite> = emptyList(),
    /** הליכה לימין: 6 פריימים (שורה שישית בגיליון, אם יש). ריק = הבוס לא הולך */
    val walk: List<MonsterSprite> = emptyList()
)

/** כל הפריימים של מפלצת אחת */
class MonsterSheet(
    val idle: MonsterSprite,
    val walk: List<MonsterSprite>,
    val peek: MonsterSprite,
    val hit: MonsterSprite,
    /** גודל יחסי של המפלצת (גובה העמידה שלה ביחס לגודל "אדם" באותו מקום) */
    val sizeScale: Float,
    /** פריימי הליכה אמיתיים (אם הועלה גיליון הליכה למפלצת הזאת), אחרת null וההליכה מדומה */
    val moves: WalkSet? = null,
    /** מפלצת הבלונים עם פחות בלונים: המפתח הוא מספר הבלונים שנשארו (2 או 1). ריק אם אין ציורים */
    val fewer: Map<Int, WalkSet> = emptyMap(),
    /** רק לבוס: אנימציות מלאות */
    val bossAnim: BossAnim? = null,
    /** מפלצת rig עם גיליון חזית: כשהיא מציצה מאחורי עצם מציירים אותה מלפנים ולא מהצד */
    val frontPeek: Boolean = false,
    /** מפלצת בפורמט rig2 (רב-זוויתי): הכנה, פגיעה, מוות וירייה בזווית קדמית ובצד */
    val rig: RigAnim? = null,
    /** מפלצת הבלונים: הגיליון של כל מצב לפי מספר הבלונים שנשארו (0 = נפלה ומוממת, 1, 2). שלושה בלונים הוא הגיליון הזה עצמו */
    val balloonStates: Map<Int, MonsterSheet> = emptyMap(),
    /** מפלצת מעופפת (עטלף, דרקון מכונף, מסוק...): מרחפת באוויר ולא הולכת על הקרקע. נקבע לפי שם הקובץ rig2f_ */
    val flies: Boolean = false,
    /** קצה הנשק בציור (שבר מרוחב/גובה התא, בפריים הירי מול המצלמה). כמה קנים = הכדורים מתחלפים ביניהם */
    val muzzles: List<androidx.compose.ui.geometry.Offset> = emptyList(),
    /** סוג ירייה שמתאים לציור, כשהוא שונה מהסוג של השורה בעולם */
    val shotKind: com.arsniper.game.engine.ShotKind? = null,
    /** שם הגיליון (rig2_industrial_2_1), לקליע המצויר של המפלצת הזאת (OwnShots) */
    val sheetName: String? = null,
    /** יוצאת מהקרקע (אורבים, שלוליות): לא מציצה מאחורי עצמים ולא מחלונות, אחרת היא נראית מרחפת */
    val groundOnly: Boolean = false
)

/** פריימים של מפלצת rig2, לפי הזווית: front = אל המצלמה, side = מהצד (פונה ימינה) */
class RigAnim(
    val idleFront: MonsterSprite,
    val idleSide: MonsterSprite,
    val chargeFront: List<MonsterSprite>,
    val chargeSide: List<MonsterSprite>,
    val hitFront: List<MonsterSprite>,
    val hitSide: List<MonsterSprite>,
    val deathFront: List<MonsterSprite>,
    val deathSide: List<MonsterSprite>,
    val fireFront: List<MonsterSprite>,
    /** פריים שחרור הקליע (הרתיעה) אחרי הכנת הגז; null אם אין */
    val releaseFront: MonsterSprite? = null,
    /**
     * שחרור הקליע לצדדים (הקיפוד): [שמאלה רחוק, שמאלה קרוב, ימינה קרוב, ימינה רחוק], תאים רחבים יותר מהרגילים באותו קנה מידה.
     * המפלצת משמאל למסך יורה ימינה (אל מרכז המסך) ולהפך. null אם אין
     */
    val releaseSides: List<MonsterSprite>? = null,
    /** מפלצת הבלונים המומה על הקרקע: לולאת עמידה מסוחררת, ונפילה (6 פריימים) כשהבלון האחרון נפל */
    val idleLoop: List<MonsterSprite>? = null,
    val fall: List<MonsterSprite>? = null
)

/** לולאות הליכה: 6 פריימים בכל כיוון. צד = פונה ימינה (מתהפך לשמאל), קדימה = אל המצלמה, אחורה = מתרחקת */
class WalkSet(
    val side: List<MonsterSprite>,
    val front: List<MonsterSprite>,
    val back: List<MonsterSprite>,
    val run: List<MonsterSprite>
)

/**
 * טוען את ספרייטי המפלצות מגיליון אחד: הקובץ monsters_atlas.png בתיקייה res/drawable.
 * הגיליון בנוי משורה לכל מפלצת (ורוד, סגול, ירוק, כתום, כחול) ו-7 עמודות:
 * עמידה, 4 פריימי הליכה, הצצה, פגיעה.
 *
 * החיתוך לא תלוי בגודל הקובץ: הגיליון מחולק ל-7 על 5 תאים שווים, ובכל תא מחפשים את הפיקסלים
 * הלא-שקופים של הדמות. אם הקובץ נשמר עם רקע אחיד במקום שקיפות, הרקע מוסר אוטומטית.
 * אם הקובץ לא קיים, load מחזיר null והמשחק חוזר לדמות הפשוטה.
 */
class MonsterSprites private constructor(
    /** לכל סוג התנהגות (id % 5 = שורת Foe) מאגר של מראות אפשריים */
    private val pools: List<List<MonsterSheet>>,
    private val boss: MonsterSheet? = null,
    /** שורות שהעולם לא סיפק להן מפלצת (מולאו מהקלאסי) */
    val missingRows: Set<Int> = emptySet()
) {

    init {
        // המנוע (ריחוף, פגיעה, ירי) צריך לדעת אילו מראות עפים: אותה בחירה כמו forEnemy
        com.arsniper.game.engine.Hover.flyers = pools.map { pool -> BooleanArray(pool.size) { pool[it].flies } }
    }

    /** המפלצת של אויב מסוים: הסוג לפי id % 5 (כדי שהמראה יתאים להתנהגות), והמראה בתוך הסוג קבוע לפי המספר */
    /** שמות כל הגיליונות של העולם הזה */
    fun sheetNames(): Set<String> = pools.flatten().mapNotNull { it.sheetName }.toSet()

    fun forEnemy(id: Int): MonsterSheet {
        if (id == ArenaDirector.BOSS_ID && boss != null) return boss
        val pool = pools[((id % 5) + 5) % 5]
        return pool[(((id / 5) % pool.size) + pool.size) % pool.size]
    }

    companion object {
        private const val ATLAS_NAME = "monsters_atlas"
        private const val COLUMNS = 7
        private const val ROWS = 5

        /** פיקסל נחשב חלק מהדמות רק אם השקיפות שלו מעל הסף הזה */
        private const val ALPHA_MIN = 24

        /** מרחק צבע מרקע אחיד שעדיין נחשב רקע */
        private const val BACKGROUND_TOLERANCE = 40

        /** גודל יחסי לכל מפלצת, לפי סדר השורות בגיליון */
        private val SIZE_SCALES = floatArrayOf(1.05f, 1.0f, 0.8f, 0.88f, 1.15f)

        private fun atlasId(context: Context, variant: String? = null): Int =
            context.resources.getIdentifier(
                if (variant == null) ATLAS_NAME else "${ATLAS_NAME}_$variant", "drawable", context.packageName
            )

        /** גיליון ארנה (monsters_atlas_<סגנון>): 7 עמודות, כל תא 320 על 256, מספר שורות חופשי */
        private const val VARIANT_CELL_HEIGHT = 256

        /** גודל יחסי לגיליון טונדרה: בלון, תמנון, חייזר, ענק, קיפוד, רוח, שלג-אדם, יטי */
        private val VARIANT_SCALES = mapOf(
            "tundra" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 0.95f, 1.0f, 1.15f),
            "jungle" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 0.9f, 1.1f, 1.05f),
            "military" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 1.05f, 1.0f, 0.95f, 0.95f),
            "market" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 1.0f, 0.95f, 0.95f),
            "ruins" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 1.0f, 0.95f, 1.1f),
            "forest" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 1.1f, 0.9f, 0.95f),
            "industrial" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 0.95f, 1.0f, 1.0f),
            "cyber" to floatArrayOf(0.95f, 1.0f, 0.8f, 1.1f, 0.85f, 0.95f, 0.8f, 0.95f)
        )

        /** בדיקה זולה: האם גיליון המפלצות הועלה לפרויקט */
        fun isAvailable(context: Context): Boolean = atlasId(context) != 0

        private val cacheLock = Any()
        private var cachedKey: String? = null
        private var cachedSet: MonsterSprites? = null

        /**
         * המפלצות של ארנה, עם מטמון של הסט האחרון: טעינה מחדש (RESTART, NEXT, חזרה לאותו עולם) מיידית,
         * ומסך העולם מתחיל לטעון אותן ברקע עוד לפני שלוחצים PLAY.
         */
        fun load(context: Context, variant: String? = null): MonsterSprites? = synchronized(cacheLock) {
            val key = variant ?: ""
            if (cachedSet != null && cachedKey == key) return cachedSet
            // משחררים את הסט הקודם לפני שטוענים חדש (זיכרון)
            cachedSet = null
            cachedKey = null
            val set = loadUncached(context.applicationContext, variant)
            if (set != null) { cachedSet = set; cachedKey = key }
            set
        }

        private fun loadUncached(context: Context, variant: String? = null): MonsterSprites? {
            if (variant != null) loadRoster(context, variant)?.let { return it }
            val variantId = if (variant != null) atlasId(context, variant) else 0
            if (variantId != 0) loadVariant(context, variant!!, variantId)?.let { return it }
            val id = atlasId(context)
            if (id == 0) return null
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            val atlas = withoutBackground(decoded)
            // בלי צפיפות: אחרת Canvas מגדיל את הפריימים לפי יחס הצפיפות כשמציירים אותם, ורק פינה שלהם נכנסת
            decoded.density = Bitmap.DENSITY_NONE
            atlas.density = Bitmap.DENSITY_NONE
            if (atlas.width < COLUMNS || atlas.height < ROWS) return null
            val sheets = ArrayList<MonsterSheet>()
            for (row in SIZE_SCALES.indices) {
                // מפלצת הבלונים (שורה 3): אם יש ציורים עם 2 או 1 בלונים (walk_3_2, walk_3_1), טוענים גם אותם
                val fewer = HashMap<Int, WalkSet>()
                for (balloons in 1..2) {
                    loadWalk(context, row, "walk_${row}_$balloons")?.let { fewer[balloons] = it }
                }
                val sheet = loadSheet(atlas, row, loadWalk(context, row, "walk_$row"), fewer) ?: continue
                sheets.add(sheet)
            }
            if (sheets.isEmpty()) return null
            val pools = List(5) { mutableListOf(sheets[minOf(it, sheets.size - 1)]) }
            addRigs(context, "classic", pools)
            loadBalloon(context)?.let { pools[3].clear(); pools[3].add(it) }
            return MonsterSprites(pools, loadBoss(context))
        }

        /** גיליון מפלצות של ארנה: אין הליכה אמיתית (מדומה), הבוס נשאר הרגיל */
        private fun loadVariant(context: Context, variant: String, id: Int): MonsterSprites? {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            decoded.density = Bitmap.DENSITY_NONE
            val rows = decoded.height / VARIANT_CELL_HEIGHT
            if (rows < 1) return null
            val scales = VARIANT_SCALES[variant]
            val sheets = ArrayList<MonsterSheet>()
            for (row in 0 until rows) {
                val scale = scales?.getOrNull(row) ?: 1.0f
                loadSheet(decoded, row, null, emptyMap(), rows, scale)?.let { sheets.add(it) }
            }
            if (sheets.size < 5) return null
            // שורות Foe (ענק 0, תמנון 1, קיפוד 2, בלון 3, חייזר 4) מול סדר הגיליון (בלון, תמנון, חייזר, ענק, קיפוד)
            val themedIndexForRow = intArrayOf(3, 1, 4, 0, 2)
            val pools = List(5) { row -> mutableListOf(sheets[themedIndexForRow[row]]) }
            // מפלצות נוספות בגיליון (רוח, שלג-אדם...): מצטרפות לסוגי ההתנהגות בסבב
            val extraRows = intArrayOf(1, 0, 2, 4) // בלי שורה 3: שורה 3 מרחפת, ורק מפלצות בלונים אמיתיות מתאימות לה
            for (i in 5 until sheets.size) pools[extraRows[(i - 5) % extraRows.size]].add(sheets[i])
            // בכל ארנה מתערבבות גם המפלצות המקוריות, לא רק המחופשות
            loadUncached(context, null)?.let { original ->
                for (row in 0 until 5) pools[row].addAll(original.pools[row])
                // מפלצת הבלונים (שורה 3) רק מהציורים המקוריים: רק להם יש ציור של 2 ושל בלון אחד, והבלונים מתפוצצים בזה אחר זה.
                // בציור מעוצב (למשל טונדרה) הייתה תמיד עם שלושה בלונים גם אחרי פגיעות.
                pools[3].clear()
                pools[3].addAll(original.pools[3])
            }
            addRigs(context, variant, pools)
            // כשיש גיליון rig2 קלאסי לסוג (חילזון = חייזר 4, קיפוד 2, ענק 0), הוא מחליף את המפלצת המחופשת גם בארנות המעוצבות, ולא רק בקלאסית
            if (REPLACE_ORIGINAL_WITH_RIG2) {
                for (foe in intArrayOf(4, 2, 0)) {
                    if (context.resources.getIdentifier("rig2_classic_${foe}_0", "drawable", context.packageName) == 0) continue
                    val themed = sheets[themedIndexForRow[foe]]
                    if (pools[foe].any { it.rig != null }) pools[foe].removeAll { it === themed }
                }
            }
            return MonsterSprites(pools, loadBoss(context, variant) ?: loadBoss(context))
        }

        /** כמה מפלצות rig2 לפחות צריך לארנה כדי שתהיה לה "צוות מלא" משלה (בלי המפלצות הקלאסיות) */
        private const val ROSTER_MIN = 4

        /**
         * השורות שאין לעולם מפלצת משלו עבורן, לפי שמות הקבצים בלבד (מיידי, עוד לפני שהציורים נטענו).
         * בלי זה, מפלצות שיצאו לפני סוף הטעינה היו מפלצות של Classic (למשל מפלצת בלונים מתחת למים)
         */
        fun missingRowsOf(context: Context, arena: String?): Set<Int> {
            if (arena == null) return emptySet()
            val res = context.resources
            fun has(name: String) = res.getIdentifier(name, "drawable", context.packageName) != 0
            val counts = IntArray(5) { foe -> (0 until 12).count { n -> has("rig2_${arena}_${foe}_$n") || has("rig2f_${arena}_${foe}_$n") } }
            return if (counts.sum() < ROSTER_MIN) emptySet() else (0 until 5).filter { counts[it] == 0 }.toSet()
        }

        /**
         * ארנה עם צוות מפלצות מלא משלה: rig2_<ארנה>_<סוג>_<n> (הולכות) ו-rig2f_<ארנה>_<סוג>_<n> (עפות).
         * הסוג הוא שורת ההתנהגות (0 ענק, 1 תמנון, 2 קיפוד, 3 בלון, 4 חייזר). המאגרים נבנים רק מהן, כדי שכל
         * המפלצות בארנה יהיו מחופשות לעולם שלה (וגם כדי לא לטעון לזיכרון גיליונות שלא בשימוש).
         * שורה בלי אף מפלצת של הארנה מקבלת את המפלצת הקלאסית של אותה שורה. null אם אין מספיק מפלצות לארנה.
         */
        private fun loadRoster(context: Context, arena: String): MonsterSprites? {
            val res = context.resources
            fun has(name: String) = res.getIdentifier(name, "drawable", context.packageName) != 0
            var count = 0
            for (foe in 0 until 5) for (n in 0 until 12) {
                if (has("rig2_${arena}_${foe}_$n") || has("rig2f_${arena}_${foe}_$n")) count++
            }
            if (count < ROSTER_MIN) return null
            val pools = List(5) { mutableListOf<MonsterSheet>() }
            for (foe in 0 until 5) {
                for (n in 0 until 12) {
                    for (fly in listOf(false, true)) {
                        val name = (if (fly) "rig2f_" else "rig2_") + "${arena}_${foe}_$n"
                        val id = res.getIdentifier(name, "drawable", context.packageName)
                        if (id != 0) loadRig2(context, id, fly)?.let { pools[foe].add(if (foe == 3) withBalloonStates(context, name, it) else it) }
                    }
                }
            }
            val missing = (0 until 5).filter { pools[it].isEmpty() }.toSet()
            if (pools.any { it.isEmpty() }) {
                val classic = loadUncached(context, null)
                if (classic != null) for (row in 0 until 5) if (pools[row].isEmpty()) pools[row].addAll(classic.pools[row])
            }
            if (pools.any { it.isEmpty() }) return null
            return MonsterSprites(pools, loadBoss(context, arena) ?: loadBoss(context), missing)
        }

        private const val RIG_COLUMNS = 6
        private const val RIG_ROWS = 4

        /**
         * מפלצות מונפשות על שלד (rig): קובץ rig_<ארנה>_<סוג>_<n> ב-res/drawable, למשל rig_tundra_1_0.
         * ארנה: classic, tundra, jungle... סוג = שורת ההתנהגות (0 ענק, 1 תמנון, 2 קיפוד, 4 חייזר; לא 3: מפלצת הבלונים מיוחדת).
         * n = 0, 1, 2... כמה שרוצים. המפלצת מצטרפת למאגר של הסוג ומתערבבת עם האחרות. המפרט המלא: docs/MONSTER_SPRITES.md
         */
        private fun addRigs(context: Context, arena: String, pools: List<MutableList<MonsterSheet>>) {
            for (foe in intArrayOf(0, 1, 2, 4)) {
                var n = 0
                while (true) {
                    val name = "rig_${arena}_${foe}_$n"
                    val id = context.resources.getIdentifier(name, "drawable", context.packageName)
                    if (id == 0) break
                    // זוויות נוספות (אופציונלי): rig_..._<n>_front ו-rig_..._<n>_back, לשורת ההליכה אל המצלמה ומהמצלמה
                    val front = context.resources.getIdentifier("${name}_front", "drawable", context.packageName).takeIf { it != 0 }
                    val back = context.resources.getIdentifier("${name}_back", "drawable", context.packageName).takeIf { it != 0 }
                    loadRig(context, id, front, back)?.let { pools[foe].add(it) }
                    n++
                }
                // פורמט רב-זוויתי: rig2_<ארנה>_<סוג>_<n> (גיליון אחד, 6 עמודות על 8 שורות, ראו docs/tools/build_rig2.py)
                var m = 0
                while (true) {
                    val id2 = context.resources.getIdentifier("rig2_${arena}_${foe}_$m", "drawable", context.packageName)
                    if (id2 == 0) break
                    loadRig2(context, id2)?.let {
                        // מפלצת rig2 מחליפה את הציור המקורי של אותו סוג (שאר המפלצות לא משתנות)
                        // בארנה מעוצבת (למשל טונדרה) המפלצת של הארנה מחליפה גם את גיליון ה-rig2 הקלאסי של אותו סוג
                        if (m == 0 && REPLACE_ORIGINAL_WITH_RIG2) pools[foe].removeAll { sheet -> sheet.rig == null || arena != "classic" }
                        pools[foe].add(it)
                    }
                    m++
                }
            }
        }

        private const val RIG2_ROWS = 9

        /** קנים לפי הגיליון (מפריים הירי): מכונת הירייה הצבאית, המסוק, תותחן החלל, החייל הקיפוד */
        private val MUZZLES = mapOf(
            "rig2_military_2_1" to listOf(androidx.compose.ui.geometry.Offset(0.13f, 0.58f), androidx.compose.ui.geometry.Offset(0.80f, 0.58f)),
            "rig2f_military_1_1" to listOf(androidx.compose.ui.geometry.Offset(0.16f, 0.6f), androidx.compose.ui.geometry.Offset(0.80f, 0.6f)),
            "rig2_space_4_0" to listOf(androidx.compose.ui.geometry.Offset(0.5f, 0.56f)),
            "rig2_military_2_0" to listOf(androidx.compose.ui.geometry.Offset(0.5f, 0.8f))
        )

        /** אורבים שעולים מהקרקע */
        private val GROUND_ONLY = setOf(
            "rig2_market_2_0", "rig2_forest_2_1", "rig2_cloud_2_0", "rig2_crystal_2_0", "rig2_pirate_2_0",
            "rig2_underwater_2_1", "rig2_space_2_0", "rig2_candy_2_0", "rig2_desert_2_0", "rig2_haunted_2_0", "rig2_volcano_2_0",
            "rig2_industrial_2_1"
        )

        /** המסוק יורה צרור מתת-המקלע; החייל הקיפוד (בלי רובה) יורה קוצים */
        private val SHOT_KINDS = mapOf(
            "rig2f_military_1_1" to com.arsniper.game.engine.ShotKind.Burst,
            "rig2_military_2_0" to com.arsniper.game.engine.ShotKind.Spike,
            // הרחפן עם המנועים יורה את הטיל שלו; תותח הזנב של חתול הסייבר והתותחן של החלל יורים צרור
            "rig2f_industrial_4_1" to com.arsniper.game.engine.ShotKind.Rocket,
            "rig2_cyber_2_1" to com.arsniper.game.engine.ShotKind.Burst,
            "rig2_space_4_0" to com.arsniper.game.engine.ShotKind.Burst
        )

        /** חלק הגובה של הגוף בתא העמידה, בגיליון התמנון (נקודת הייחוס לגודל) */
        private const val RIG2_REF_BODY = 0.926f

        /** חלק מגובה התא שהגוף תופס בתא העמידה (פריים 0 בשורה 0) */
        /** כמה שורות ריקות יש מתחת לרגליים בכל הפריימים של שורות 0-3 (המינימום), כדי להוריד את הדמות לרצפה */
        private fun footGap(bitmap: Bitmap, cw: Int, ch: Int): Int {
            val line = IntArray(cw)
            var gap = ch
            for (row in 0 until 4) {
                for (col in 0 until RIG_COLUMNS) {
                    var empty = 0
                    var y = ch - 1
                    while (y >= 0 && empty < gap) {
                        bitmap.getPixels(line, 0, cw, col * cw, row * ch + y, cw, 1)
                        if (line.any { Color.alpha(it) > ALPHA_MIN }) break
                        empty++
                        y--
                    }
                    if (empty < gap) gap = empty
                    if (gap == 0) return 0
                }
            }
            // משאירים שוליים קטנים (צל, קצוות רכים), ולא יותר משליש התא
            return (gap - 2).coerceIn(0, ch / 3)
        }

        private fun idleBodyFraction(bitmap: Bitmap, cw: Int, ch: Int): Float {
            val px = IntArray(cw * ch)
            bitmap.getPixels(px, 0, cw, 0, 0, cw, ch)
            var top = ch
            var bottom = -1
            for (y in 0 until ch) {
                for (x in 0 until cw) {
                    if (Color.alpha(px[y * cw + x]) > ALPHA_MIN) {
                        if (y < top) top = y
                        if (y > bottom) bottom = y
                    }
                }
            }
            if (bottom < top) return RIG2_REF_BODY
            return ((bottom - top + 1).toFloat() / ch).coerceIn(0.5f, 1f)
        }

        /** true: כשיש גיליון rig2 לסוג מפלצת, הוא מחליף את הציור הישן שלה (אפשר להחזיר ל-false כדי לערבב) */
        private const val REPLACE_ORIGINAL_WITH_RIG2 = true

        /**
         * גיליון rig2: 6 עמודות על 9 שורות, כל התאים באותו גודל והרגליים על אותו קו.
         * שורות: 0 מבטים (חזית, 3/4 קדמי, צד, 3/4 אחורי, גב, צד שמאל), 1 הליכה צד, 2 הליכה אל המצלמה, 3 הליכה מהמצלמה,
         * 4 הכנה (3) ופגיעה (3) מהצד, 5 מוות מהצד (6), 6 הכנה (3) ומוות (3) מלפנים, 7 פגיעה (3) וירייה (3) מלפנים, 8 הכנה בגז (5: מיכלים נדלקים, צינורות, כדור בבטן) ושחרור (1).
         */
        /**
         * מפלצת הבלונים בארבעה מצבים (balloon_k3, k2, k1: 5 שורות של 6 פריימים, balloon_k0: 3 שורות). הכול באותו גודל תא ובאותו חיתוך,
         * ולכן באותו קנה מידה; גובה הריחוף של כל מצב מצויר בגיליון עצמו. null אם הקבצים חסרים (חוזרים לגיליון המקורי).
         * שורות k1..k3: מבטים, הליכה לצד, הליכה קדימה, הליכה אחורה, פגיעה וירייה. שורות k0: נפילה, מוממת (לולאה), פגיעה ומוות
         */
        private fun loadBalloon(context: Context): MonsterSheet? {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            fun rowsOf(n: Int, rows: Int): List<List<MonsterSprite>>? {
                val id = context.resources.getIdentifier("balloon_k$n", "drawable", context.packageName)
                if (id == 0) return null
                val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
                val cw = bitmap.width / RIG_COLUMNS
                val ch = bitmap.height / rows
                if (cw < 8 || ch < 8) return null
                val out = (0 until rows).map { r ->
                    (0 until RIG_COLUMNS).map { c ->
                        val f = Bitmap.createBitmap(bitmap, c * cw, r * ch, cw, ch)
                        f.density = Bitmap.DENSITY_NONE
                        MonsterSprite(f.asImageBitmap(), f.width, f.height, 0)
                    }
                }
                bitmap.recycle()
                return out
            }
            val grounded = rowsOf(0, 3) ?: return null
            val fall = grounded[0]
            val stun = grounded[1]
            val death = grounded[2]
            val states = HashMap<Int, MonsterSheet>()
            states[0] = MonsterSheet(
                idle = stun[0], walk = stun.take(4), peek = stun[0], hit = death[0],
                sizeScale = BALLOON_SIZE_SCALE,
                rig = RigAnim(
                    idleFront = stun[0], idleSide = stun[0],
                    chargeFront = List(5) { stun[0] }, chargeSide = List(3) { stun[0] },
                    hitFront = listOf(death[0], death[1], death[1]), hitSide = listOf(death[0], death[1], death[1]),
                    deathFront = death.subList(2, 6), deathSide = death.subList(2, 6),
                    fireFront = List(3) { stun[0] },
                    idleLoop = stun, fall = fall
                )
            )
            for (n in 1..3) {
                val rows = rowsOf(n, 5) ?: return null
                val views = rows[0]
                val hf = rows[4]
                states[n] = MonsterSheet(
                    idle = views[0], walk = rows[1], peek = views[0], hit = hf[0],
                    sizeScale = BALLOON_SIZE_SCALE,
                    moves = WalkSet(rows[1], rows[2], rows[3], rows[1]),
                    rig = RigAnim(
                        idleFront = views[0], idleSide = views[2],
                        // הכנה: עומדת, אחר כך מחזיקה את בלון הטיל; שחרור: הבלון נשלף עם להבה
                        chargeFront = listOf(views[0], views[0], hf[3], hf[3], hf[3]),
                        chargeSide = rows[1].take(3),
                        hitFront = listOf(hf[0], hf[1], hf[1]), hitSide = listOf(hf[0], hf[1], hf[1]),
                        deathFront = hf.takeLast(3), deathSide = hf,
                        fireFront = hf.takeLast(3),
                        releaseFront = hf[4]
                    )
                )
            }
            val full = states.getValue(3)
            return MonsterSheet(
                idle = full.idle, walk = full.walk, peek = full.peek, hit = full.hit, sizeScale = full.sizeScale,
                moves = full.moves, rig = full.rig, frontPeek = true,
                balloonStates = mapOf(0 to states.getValue(0), 1 to states.getValue(1), 2 to states.getValue(2), 3 to full)
            )
        }

        private const val BALLOON_SIZE_SCALE = 1.0f

        /**
         * מפלצת בלונים בפורמט rig2: אם יש גיליונות <שם>_b2, _b1, _b0 (אותו גיליון עם 2, 1 ו-0 בלונים, נוצרו ב-docs/tools/balloon_states.py),
         * הבלונים נעלמים אחד אחד בפגיעות, כמו במפלצת הבלונים הקלאסית. באותו קנה מידה כמו הגיליון המלא. אחרת הגיליון כמו שהוא
         */
        private fun withBalloonStates(context: Context, name: String, full: MonsterSheet): MonsterSheet {
            val res = context.resources
            val states = HashMap<Int, MonsterSheet>()
            for (n in 0..2) {
                val id = res.getIdentifier("${name}_b$n", "drawable", context.packageName)
                if (id == 0) return full
                states[n] = loadRig2(context, id, full.flies, full.sizeScale) ?: return full
            }
            states[3] = full
            return MonsterSheet(
                idle = full.idle, walk = full.walk, peek = full.peek, hit = full.hit, sizeScale = full.sizeScale,
                moves = full.moves, rig = full.rig, frontPeek = full.frontPeek, flies = full.flies,
                balloonStates = states
            )
        }

        private fun loadRig2(context: Context, id: Int, flies: Boolean = false, sizeOverride: Float? = null): MonsterSheet? {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            // כיווני שחרור (אופציונלי): <שם>_dir, 4 תאים ברוחב שווה ובאותו גובה כמו תא רגיל
            val dirBitmap = context.resources.getIdentifier(context.resources.getResourceEntryName(id) + "_dir", "drawable", context.packageName)
                .takeIf { it != 0 }?.let { BitmapFactory.decodeResource(context.resources, it, options) }
            val cw = bitmap.width / RIG_COLUMNS
            val fullCh = bitmap.height / RIG2_ROWS
            if (cw < 8 || fullCh < 8) return null
            // רווח ריק מתחת לרגליים בגיליון (בחלק מהגיליונות ~9% מגובה התא): בלי לחתוך אותו המפלצת נראית מרחפת מעל הרצפה.
            // חותכים מכל התאים את הרווח הקטן ביותר שנמצא בשורות העמידה וההליכה (0-3), כך שאף רגל לא נחתכת
            val ch = fullCh - footGap(bitmap, cw, fullCh)
            fun cell(row: Int, col: Int): MonsterSprite {
                val f = Bitmap.createBitmap(bitmap, col * cw, row * fullCh, cw, ch)
                f.density = Bitmap.DENSITY_NONE
                return MonsterSprite(f.asImageBitmap(), f.width, f.height, 0)
            }
            fun row(r: Int, from: Int = 0, count: Int = RIG_COLUMNS) = (from until from + count).map { cell(r, it) }
            val views = row(0)
            val walkSide = row(1)
            val walkFront = row(2)
            val walkBack = row(3)
            val sheet = MonsterSheet(
                idle = views[0],
                walk = walkSide,
                peek = cell(6, 2),
                hit = cell(7, 1),
                // התא כולל מקום לאפקטים מעל הראש (כוכבים, ברק): מגדילים מעט כדי שהגוף יהיה בגובה של שאר המפלצות.
                // התמנון (גובה הגוף 92.6% מהתא) הוא נקודת הייחוס; גיליון עם תא צפוף יותר (חילזון) מוקטן בהתאם
                sizeScale = sizeOverride ?: (1.08f * RIG2_REF_BODY / idleBodyFraction(bitmap, cw, ch)),
                moves = WalkSet(walkSide, walkFront, walkBack, walkSide),
                flies = flies,
                muzzles = MUZZLES[context.resources.getResourceEntryName(id)] ?: emptyList(),
                shotKind = SHOT_KINDS[context.resources.getResourceEntryName(id)],
                sheetName = context.resources.getResourceEntryName(id),
                groundOnly = context.resources.getResourceEntryName(id) in GROUND_ONLY,
                rig = RigAnim(
                    idleFront = views[0],
                    idleSide = views[2],
                    chargeFront = row(8, 0, 5),
                    chargeSide = row(4, 0, 3),
                    hitFront = row(7, 0, 3),
                    hitSide = row(4, 3, 3),
                    deathFront = row(6, 3, 3),
                    deathSide = row(5),
                    fireFront = row(7, 3, 3),
                    releaseFront = cell(8, 5),
                    releaseSides = dirBitmap?.takeIf { it.height == fullCh }?.let { db ->
                        val dw = db.width / 4
                        (0 until 4).map { i ->
                            val f = Bitmap.createBitmap(db, i * dw, 0, dw, ch)
                            f.density = Bitmap.DENSITY_NONE
                            MonsterSprite(f.asImageBitmap(), f.width, f.height, 0)
                        }
                    }
                )
            )
            bitmap.recycle()
            return sheet
        }

        /**
         * גיליון rig: 6 עמודות על 4 שורות. שורה 0: עמידה. שורה 1: הליכה (פונה ימינה). שורה 2: הכנה לירי (3) וירייה (3).
         * שורה 3: פגיעה (2) ומוות (4). כל הפריימים נחתכים באותו מלבן, כך שהרגליים נשארות על אותו קו והגודל קבוע.
         */
        private fun loadRig(context: Context, id: Int, frontId: Int? = null, backId: Int? = null): MonsterSheet? {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            bitmap.density = Bitmap.DENSITY_NONE
            val cw = bitmap.width / RIG_COLUMNS
            val ch = bitmap.height / RIG_ROWS
            if (cw < 8 || ch < 8) return null
            var minX = cw
            var minY = ch
            var maxX = -1
            var maxY = -1
            val pixels = IntArray(cw * ch)
            for (row in 0 until RIG_ROWS) {
                for (col in 0 until RIG_COLUMNS) {
                    bitmap.getPixels(pixels, 0, cw, col * cw, row * ch, cw, ch)
                    for (y in 0 until ch) {
                        for (x in 0 until cw) {
                            if (Color.alpha(pixels[y * cw + x]) > ALPHA_MIN) {
                                if (x < minX) minX = x
                                if (x > maxX) maxX = x
                                if (y < minY) minY = y
                                if (y > maxY) maxY = y
                            }
                        }
                    }
                }
            }
            if (maxX < 0) return null
            fun frame(row: Int, col: Int): MonsterSprite {
                val f = Bitmap.createBitmap(bitmap, col * cw + minX, row * ch + minY, maxX - minX + 1, maxY - minY + 1)
                f.density = Bitmap.DENSITY_NONE
                return MonsterSprite(f.asImageBitmap(), f.width, f.height, 0)
            }
            val side = (0 until RIG_COLUMNS).map { frame(1, it) }
            // זוויות אל המצלמה ומהמצלמה: רק שורת ההליכה של הגיליון הנוסף, בגודל אחיד לפי הגיליון הראשי
            fun walkOf(extraId: Int?): List<MonsterSprite> {
                if (extraId == null) return side
                val extra = BitmapFactory.decodeResource(context.resources, extraId, options) ?: return side
                extra.density = Bitmap.DENSITY_NONE
                val ew = extra.width / RIG_COLUMNS
                val eh = extra.height / RIG_ROWS
                if (ew < 8 || eh < 8) return side
                var x0 = ew; var y0 = eh; var x1 = -1; var y1 = -1
                val px = IntArray(ew * eh)
                for (col in 0 until RIG_COLUMNS) {
                    extra.getPixels(px, 0, ew, col * ew, eh, ew, eh)
                    for (y in 0 until eh) for (x in 0 until ew) {
                        if (Color.alpha(px[y * ew + x]) > ALPHA_MIN) {
                            if (x < x0) x0 = x; if (x > x1) x1 = x
                            if (y < y0) y0 = y; if (y > y1) y1 = y
                        }
                    }
                }
                if (x1 < 0) return side
                return (0 until RIG_COLUMNS).map { col ->
                    val f = Bitmap.createBitmap(extra, col * ew + x0, eh + y0, x1 - x0 + 1, y1 - y0 + 1)
                    f.density = Bitmap.DENSITY_NONE
                    MonsterSprite(f.asImageBitmap(), f.width, f.height, 0)
                }
            }
            val moves = if (frontId != null || backId != null) WalkSet(side, walkOf(frontId), walkOf(backId), side) else null
            return MonsterSheet(
                idle = frame(0, 0),
                walk = side,
                peek = frame(2, 2),
                hit = frame(3, 0),
                sizeScale = 1.0f,
                moves = moves,
                frontPeek = frontId != null
            )
        }

        /**
         * אם הפינה השמאלית העליונה אטומה, הגיליון נשמר בלי שקיפות (רקע אחיד).
         * במקרה כזה הופכים לשקוף כל פיקסל שדומה לצבע הפינה.
         */
        private fun withoutBackground(source: Bitmap): Bitmap {
            val corner = source.getPixel(0, 0)
            if (Color.alpha(corner) < 200) return source
            val copy = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
            val pixels = IntArray(copy.width * copy.height)
            copy.getPixels(pixels, 0, copy.width, 0, 0, copy.width, copy.height)
            val r = Color.red(corner)
            val g = Color.green(corner)
            val b = Color.blue(corner)
            for (i in pixels.indices) {
                val p = pixels[i]
                val distance = abs(Color.red(p) - r) + abs(Color.green(p) - g) + abs(Color.blue(p) - b)
                if (distance <= BACKGROUND_TOLERANCE) pixels[i] = 0
            }
            copy.setPixels(pixels, 0, copy.width, 0, 0, copy.width, copy.height)
            return copy
        }

        /**
         * חותך פריים: תא שווה בגיליון, ובתוכו המלבן הצר ביותר שמקיף את כל הפיקסלים הלא-שקופים.
         */
        private fun cut(atlas: Bitmap, row: Int, column: Int, rows: Int = ROWS, cols: Int = COLUMNS): Bitmap? {
            val cellWidth = atlas.width / cols
            val cellHeight = atlas.height / rows
            val x0 = column * cellWidth
            val y0 = row * cellHeight
            val pixels = IntArray(cellWidth * cellHeight)
            atlas.getPixels(pixels, 0, cellWidth, x0, y0, cellWidth, cellHeight)

            var minX = cellWidth
            var minY = cellHeight
            var maxX = -1
            var maxY = -1
            for (y in 0 until cellHeight) {
                val offset = y * cellWidth
                for (x in 0 until cellWidth) {
                    if (Color.alpha(pixels[offset + x]) > ALPHA_MIN) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }
            if (maxX < 0 || maxY < 0) return null
            return Bitmap.createBitmap(atlas, x0 + minX, y0 + minY, maxX - minX + 1, maxY - minY + 1)
        }

        private const val WALK_COLUMNS = 6
        private const val WALK_ROWS = 4

        /**
         * גיליון הליכה של מפלצת: הקובץ walk_N.png (N = שורת המפלצת בגיליון הראשי), 6 עמודות על 4 שורות:
         * צד, קדימה, אחורה, ריצה. בכל שורה כל הפריימים נחתכים באותו מלבן, כדי שהתנועה בתוך הפריים תישמר.
         * אין קובץ: מחזיר null.
         */
        private fun loadWalk(context: Context, row: Int, name: String): WalkSet? {
            val id = context.resources.getIdentifier(name, "drawable", context.packageName)
            if (id == 0) return null
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            bitmap.density = Bitmap.DENSITY_NONE
            val cellWidth = bitmap.width / WALK_COLUMNS
            val cellHeight = bitmap.height / WALK_ROWS
            if (cellWidth < 2 || cellHeight < 2) return null
            val lines = ArrayList<List<MonsterSprite>>()
            for (line in 0 until WALK_ROWS) {
                var minX = cellWidth
                var minY = cellHeight
                var maxX = -1
                var maxY = -1
                val pixels = IntArray(cellWidth * cellHeight)
                for (column in 0 until WALK_COLUMNS) {
                    bitmap.getPixels(pixels, 0, cellWidth, column * cellWidth, line * cellHeight, cellWidth, cellHeight)
                    for (y in 0 until cellHeight) {
                        for (x in 0 until cellWidth) {
                            if (Color.alpha(pixels[y * cellWidth + x]) > ALPHA_MIN) {
                                if (x < minX) minX = x
                                if (x > maxX) maxX = x
                                if (y < minY) minY = y
                                if (y > maxY) maxY = y
                            }
                        }
                    }
                }
                if (maxX < 0) return null
                val frames = ArrayList<MonsterSprite>()
                for (column in 0 until WALK_COLUMNS) {
                    val frame = Bitmap.createBitmap(
                        bitmap,
                        column * cellWidth + minX,
                        line * cellHeight + minY,
                        maxX - minX + 1,
                        maxY - minY + 1
                    )
                    frame.density = Bitmap.DENSITY_NONE
                    frames.add(MonsterSprite(frame.asImageBitmap(), frame.width, frame.height, 0))
                }
                lines.add(frames)
            }
            return WalkSet(side = lines[0], front = lines[1], back = lines[2], run = lines[3])
        }

        private const val BOSS_COLUMNS = 6
        private const val BOSS_ROWS = 5

        /**
         * גיליון הבוס (boss_anim.png): 6 עמודות על 5 שורות: עמידה (6 פריימים), הכנה (5), ירייה (2), פגיעה (4), מוות (6).
         * אין קובץ: null והבוס יצויר כמפלצת רגילה.
         */
        /**
         * הדרקון של הארנה הקלאסית: boss_dragon (באוויר: עמידה, הכנה, ירייה, פגיעה, מוות) ו-boss_dragon_land (נחיתה, עמידה, הכנה, ירייה, פגיעה).
         * 5 שורות כל אחד, 6 עמודות. הכול באותו חיתוך וקנה מידה. null אם הקבצים חסרים
         */
        private fun loadDragon(context: Context): MonsterSheet? {
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            fun open(name: String): Bitmap? {
                val id = context.resources.getIdentifier(name, "drawable", context.packageName)
                if (id == 0) return null
                return BitmapFactory.decodeResource(context.resources, id, options)?.also { it.density = Bitmap.DENSITY_NONE }
            }
            val airBm = open("boss_dragon") ?: return null
            val landBm = open("boss_dragon_land") ?: return null
            fun line(bm: Bitmap, row: Int, count: Int): List<MonsterSprite> = (0 until count).mapNotNull { column ->
                cut(bm, row, column, BOSS_ROWS, BOSS_COLUMNS)?.let {
                    it.density = Bitmap.DENSITY_NONE
                    MonsterSprite(it.asImageBitmap(), it.width, it.height, 0)
                }
            }
            val idle = line(airBm, 0, 6)
            val prep = line(airBm, 1, 5)
            val fire = line(airBm, 2, 2)
            val hit = line(airBm, 3, 4)
            val death = line(airBm, 4, 6)
            val landing = line(landBm, 0, 6)
            val landed = BossAnim(line(landBm, 1, 6), line(landBm, 2, 5), line(landBm, 3, 2), line(landBm, 4, 4), death)
            if (idle.size < 6 || prep.size < 5 || fire.size < 2 || hit.size < 4 || death.size < 6 || landing.size < 6 ||
                landed.idle.size < 6 || landed.prep.size < 5 || landed.fire.size < 2 || landed.hit.size < 4
            ) return null
            return MonsterSheet(
                idle = idle[3],
                walk = listOf(idle[1], idle[2], idle[4], idle[5]),
                peek = prep[3],
                hit = hit[1],
                sizeScale = DRAGON_SIZE_SCALE,
                bossAnim = BossAnim(idle, prep, fire, hit, death, land = landed, landing = landing)
            )
        }

        private const val DRAGON_SIZE_SCALE = 1.3f
        private const val JUNGLE_BOSS_SCALE = 1.3f

        private fun loadBoss(context: Context, variant: String? = null): MonsterSheet? {
            if (variant == null) loadDragon(context)?.let { return it }
            val bossName = if (variant == null) "boss_anim" else "boss_anim_$variant"
            val id = context.resources.getIdentifier(bossName, "drawable", context.packageName)
            if (id == 0) return null
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            bitmap.density = Bitmap.DENSITY_NONE
            if (bitmap.width < BOSS_COLUMNS) return null
            // גיליון עם שורת הליכה הוא ריבועי (6x6 תאים), בלי: 6x5
            val rows = if (bitmap.height >= bitmap.width) BOSS_ROWS + 1 else BOSS_ROWS

            fun line(row: Int, count: Int): List<MonsterSprite> {
                val frames = ArrayList<MonsterSprite>()
                for (column in 0 until count) {
                    val src = cut(bitmap, row, column, rows, BOSS_COLUMNS) ?: continue
                    src.density = Bitmap.DENSITY_NONE
                    frames.add(MonsterSprite(src.asImageBitmap(), src.width, src.height, 0))
                }
                return frames
            }

            val idle = line(0, 6)
            val prep = line(1, 5)
            val fire = line(2, 2)
            val hit = line(3, 4)
            val death = line(4, 6)
            val walk = if (rows > BOSS_ROWS) line(5, 6).takeIf { it.size == 6 } ?: emptyList() else emptyList()
            if (idle.size < 6 || prep.size < 5 || fire.size < 2 || hit.size < 4 || death.size < 6) return null
            return MonsterSheet(
                idle = idle[3],
                walk = listOf(idle[1], idle[2], idle[4], idle[5]),
                peek = prep[3],
                hit = hit[1],
                // הקולוסוס של הג'ונגל (נכנס מפורטל) ענק: חצי מגובה המסך
                sizeScale = if (variant == "jungle") JUNGLE_BOSS_SCALE else 1.0f,
                bossAnim = BossAnim(idle, prep, fire, hit, death, walk = walk)
            )
        }

        private fun loadSheet(
            atlas: Bitmap,
            row: Int,
            moves: WalkSet?,
            fewer: Map<Int, WalkSet>,
            rows: Int = ROWS,
            sizeScale: Float = SIZE_SCALES[row]
        ): MonsterSheet? {
            val frames = ArrayList<Bitmap>()
            for (column in 0 until COLUMNS) {
                frames.add(cut(atlas, row, column, rows) ?: return null)
            }
            // עובי המסגרת יחסי לגובה הדמות, כך שבכל הגדלים היא נראית אותו דבר
            // בלי מסגרת לבנה: הציורים החדשים כבר נראים טוב על הרקע (pad = 0)
            fun sprite(column: Int): MonsterSprite {
                val src = frames[column]
                return MonsterSprite(src.asImageBitmap(), src.width, src.height, 0)
            }
            return MonsterSheet(
                idle = sprite(0),
                walk = listOf(sprite(1), sprite(2), sprite(3), sprite(4)),
                peek = sprite(5),
                hit = sprite(6),
                sizeScale = sizeScale,
                moves = moves,
                fewer = fewer
            )
        }

        /** מוסיף מסגרת לבנה עבה סביב הצורה (כמו מדבקה): הדמות משורטטת לבנה בכמה היסטים ואז הדמות עצמה מעליה */
        private fun outlined(src: Bitmap, pad: Int): Bitmap {
            val out = Bitmap.createBitmap(src.width + 2 * pad, src.height + 2 * pad, Bitmap.Config.ARGB_8888)
            out.density = Bitmap.DENSITY_NONE
            val canvas = Canvas(out)
            val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            white.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            for (ring in 1..2) {
                val radius = pad * ring / 2f
                for (i in 0 until 16) {
                    val angle = (2.0 * PI * i / 16.0).toFloat()
                    canvas.drawBitmap(
                        src,
                        pad + cos(angle) * radius,
                        pad + sin(angle) * radius,
                        white
                    )
                }
            }
            canvas.drawBitmap(src, pad.toFloat(), pad.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
            return out
        }
    }
}
package com.arsniper.game.engine

import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import kotlin.math.sin

/**
 * ריחוף של מפלצת הבלונים: היא עפה באוויר כמו בלון הליום ונעה מעט למעלה ולמטה.
 * ההרמה היא רק בציור ובפגיעות (לא במנוע): EnemyLayer מצייר מורם, ולוגיקת הפגיעה והירי מקבלת
 * את הרשימה דרך lifted, כך שמה שרואים הוא מה שפוגעים בו. Kotlin טהור.
 */
object Hover {

    /**
     * כמה גבוה היא מרחפת מעבר לגובה שכבר מצויר בגיליון, ברדיוסים של המפלצת, לפי מספר הבלונים שנשארו (0..3), ועוצמת התנודה.
     * שלושה בלונים: גבוה. בלון אחד: הרגליים כמעט נוגעות בקרקע. בלי בלונים: על הקרקע
     */
    private val HEIGHT_RADII = floatArrayOf(0f, 0.35f, 1.0f, 1.7f)
    private const val BOB_RADII = 0.14f

    /** "חיים" של מפלצת הבלונים: ארבעה. שלושה בלונים, שניים, אחד, ובלי בלונים (נפלה, מוממת וחשופה) */
    const val LIVES = 4

    /**
     * מפלצות מעופפות אחרות (עטלף, דרקון מכונף, מסוק, רוח...): לכל שורת Foe, אילו מראות במאגר עפים.
     * נקבע כשנטענים גיליונות המפלצות של הארנה (MonsterSprites), באותו סדר כמו בחירת המראה לפי המספר
     */
    @Volatile
    var flyers: List<BooleanArray> = emptyList()

    /** גובה הטיסה של מעופף, ברדיוסים, ועוצמת התנודה שלו */
    private const val FLY_RADII = 1.15f
    private const val FLY_BOB_RADII = 0.22f

    /** מפלצת מעופפת (לא מפלצת הבלונים): המראה שנבחר לה במאגר מסומן כעף */
    fun isFlyer(enemy: Enemy): Boolean {
        if (isBalloonMonster(enemy) || enemy.id == ArenaDirector.BOSS_ID) return false
        val row = ((enemy.id % 5) + 5) % 5
        val pool = flyers.getOrNull(row) ?: return false
        if (pool.isEmpty()) return false
        return pool[(((enemy.id / 5) % pool.size) + pool.size) % pool.size]
    }

    /** לשורה הזו יש רק מראות מעופפים (אין מראה שיכול לעמוד בחלון או מאחורי עצם) */
    fun allFly(row: Int): Boolean {
        val pool = flyers.getOrNull(row) ?: return false
        return pool.isNotEmpty() && pool.all { it }
    }

    /** מפלצת הבלונים היא שורה 3 בגיליון: מספר האויב מודולו 5 */
    fun isBalloonMonster(enemy: Enemy): Boolean = ((enemy.id % 5) + 5) % 5 == 3

    /** כמה בלונים נשארו (3..0). בלי חיים רשומים: שלושה */
    fun balloons(enemy: Enemy): Int {
        if (!isBalloonMonster(enemy) || enemy.maxHp <= 0) return 3
        val lives = kotlin.math.ceil(enemy.hp * LIVES.toFloat() / enemy.maxHp).toInt().coerceIn(1, LIVES)
        return lives - 1
    }

    /** בלי בלונים: מוממת על הקרקע. לא זזה, לא יורה, והגוף שלה חשוף לפגיעה */
    fun isGrounded(enemy: Enemy): Boolean = isBalloonMonster(enemy) && enemy.maxHp > 0 && balloons(enemy) == 0

    /** גובה ההרמה, ביחידות גובה מסך. מציץ שמאחורי עצם לא מרחף */
    fun lift(enemy: Enemy, nowSeconds: Double): Float = floatLift(enemy, nowSeconds) + leapLift(enemy)

    /** גובה הקפיצה בשיא, ברדיוסים */
    private const val LEAP_RADII = 1.7f

    /** קשת הקפיצה של מפלצת שקופצת פנימה מצד המסך (מעל רהיטים שבקצה התמונה) */
    private fun leapLift(enemy: Enemy): Float =
        if (enemy.leap <= 0f) 0f else enemy.radius * LEAP_RADII * 4f * enemy.leap * (1f - enemy.leap)

    /** גובה הדמות עם הבלונים, ברדיוסים, והגובה במסך שמעליו הלבבות (בצדדים) ולוח הגל (באמצע) מסתירים אותה */
    private const val DRAWN_RADII = 2.6f
    private const val TOP_SIDES = 0.12f
    private const val TOP_MIDDLE = 0.2f

    /** לא מרימים את הדמות אל מתחת לפסים העליונים: הבלונים, שבהם צריך לפגוע, היו מוסתרים */
    private fun underTopBar(enemy: Enemy, lift: Float): Float {
        if (enemy.kind == EnemyKind.Static) return lift
        val middle = (1f - (kotlin.math.abs(enemy.position.x - 0.5f) - 0.15f) / 0.1f).coerceIn(0f, 1f)
        val top = TOP_SIDES + (TOP_MIDDLE - TOP_SIDES) * middle
        val room = enemy.position.y + enemy.radius - DRAWN_RADII * enemy.radius - top
        return minOf(lift, maxOf(room, MIN_LIFT_RADII * enemy.radius))
    }

    /** גם כשאין מקום מעליה היא מרחפת קצת */
    private const val MIN_LIFT_RADII = 0.2f

    private fun floatLift(enemy: Enemy, nowSeconds: Double): Float = underTopBar(enemy, freeLift(enemy, nowSeconds))

    private fun freeLift(enemy: Enemy, nowSeconds: Double): Float {
        val flyer = isFlyer(enemy)
        if (!isBalloonMonster(enemy) && !flyer) return 0f
        val free = (enemy.kind == EnemyKind.Open && enemy.spot == null) || enemy.kind == EnemyKind.Static
        if (!free) return 0f
        if (flyer) {
            // טיסה: גבוה באוויר, עולה ויורדת בקצב כנפיים (מהיר יותר מהבלון)
            val bob = 0.5f + 0.5f * sin(nowSeconds * 3.1 + enemy.id * 1.7).toFloat()
            return enemy.radius * (FLY_RADII + FLY_BOB_RADII * bob)
        }
        val count = balloons(enemy)
        if (count <= 0) return 0f
        val bob = 0.5f + 0.5f * sin(nowSeconds * 2.2 + enemy.id).toFloat()
        return enemy.radius * (HEIGHT_RADII[count] + BOB_RADII * bob * count / 3f)
    }

    /** הרשימה עם המיקום המורם של מפלצות מרחפות (אותה רשימה אם אין כאלה) */
    fun lifted(enemies: List<Enemy>, nowSeconds: Double): List<Enemy> {
        if (enemies.none { lift(it, nowSeconds) > 0f }) return enemies
        return enemies.map {
            val lift = lift(it, nowSeconds)
            if (lift > 0f) it.copy(position = it.position.copy(y = it.position.y - lift)) else it
        }
    }
}

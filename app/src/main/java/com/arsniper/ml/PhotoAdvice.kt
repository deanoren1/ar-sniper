package com.arsniper.ml

import com.arsniper.game.engine.SceneContext
import com.arsniper.game.model.WorldMapper
import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.SpotKind

/**
 * כמה טוב השלב שיוצא מתמונה של שחקן (1..3 כוכבים), וטיפ קצר אחד כשהוא חלש.
 * עובד רק על תוצאות הניתוח שכבר קיימות, ולכן עולה פחות מכמה אלפיות שנייה.
 * הספים כוילו על 90 שלבי המסע כאילו הם תמונות של שחקן (בלי סימון ידני).
 */
object PhotoAdvice {

    enum class Issue { NO_FLOOR, FEW_OBJECTS, BLOCKED_SIDES, FLAT_WALL, OK }

    /** stars: 1..3. tip: משפט קצר באנגלית לתצוגה (גם כשהכול טוב) */
    class Result(val stars: Int, val issue: Issue, val tip: String)

    /** המדידות עצמן, לכיול ולבדיקה. כולן על החלק של התמונה שנראה במסך */
    class Measures(
        /** חלק הרצפה ב-60% התחתונים */
        val floor: Float,
        /** הגובה (0 = למעלה) של הרצפה הרחוקה ביותר שרוחבה לפחות FAR_ROW_SHARE */
        val farthest: Float,
        /** חלק הרצפה ברצועות שבקצה שמאל וימין (60% התחתונים) */
        val left: Float,
        val right: Float,
        /** חלק הקיר בכל התמונה */
        val wall: Float,
        /** חלונות (אפשר להציץ מהם גם בלי רצפה) */
        val windows: Int
    )

    /** for the photo that is open now ([SceneSession]), with the hiding places that the game will use */
    fun now(a: SceneAnalysis): Result? {
        val spots = SceneSession.spots.filterNot { SceneSession.isOff(it) }
        val engine = com.arsniper.game.engine.GameEngine()
        engine.configure(SceneContext(a, spots, WorldMapper(a.width.toFloat() / a.height, DEFAULT_SCREEN_ASPECT), SceneSession.luma, paint = SceneSession.floorPaint))
        return of(a, spots, engine.usableHideoutCount())
    }

    fun of(
        analysis: SceneAnalysis,
        spots: List<HidingSpot>,
        usableHideouts: Int,
        screenAspect: Float = DEFAULT_SCREEN_ASPECT
    ): Result = judge(measure(analysis, spots, screenAspect), usableHideouts)

    fun measure(a: SceneAnalysis, spots: List<HidingSpot>, screenAspect: Float = DEFAULT_SCREEN_ASPECT): Measures {
        // תמונה רחבה מהמסך (פנורמה) נחתכת בצדדים: מודדים רק את מה שהשחקן יראה. בתמונה צרה: את כולה
        val mapper = WorldMapper(a.width.toFloat() / a.height, screenAspect)
        val x0 = mapper.photoX(0f).coerceAtLeast(0f)
        val x1 = mapper.photoX(1f).coerceAtMost(1f)
        var floor = 0
        var left = 0
        var right = 0
        var wall = 0
        var lower = 0
        var farthest = 1f
        for (j in 0 until ROWS) {
            val y = (j + 0.5f) / ROWS
            var rowFloor = 0
            for (i in 0 until COLS) {
                val label = a.labelAt(x0 + (x1 - x0) * (i + 0.5f) / COLS, y)
                if (isWall[label]) wall++
                if (!isFloor[label]) continue
                rowFloor++
                if (y < LOWER_FROM) continue
                floor++
                if (i < SIDE_COLS) left++
                if (i >= COLS - SIDE_COLS) right++
            }
            if (y >= LOWER_FROM) lower++
            if (farthest == 1f && rowFloor >= COLS * FAR_ROW_SHARE) farthest = y
        }
        val side = (lower * SIDE_COLS).toFloat()
        return Measures(
            floor = floor.toFloat() / (lower * COLS),
            farthest = farthest,
            left = left / side,
            right = right / side,
            wall = wall.toFloat() / (ROWS * COLS),
            windows = spots.count { it.kind == SpotKind.WINDOW }
        )
    }

    fun judge(m: Measures, usableHideouts: Int): Result {
        // בלי רצפה אין לאן ללכת, גם אם יש הרבה חלונות
        val noFloor = m.floor < FLOOR_MIN || m.farthest > FARTHEST_MAX
        // רחבה גדולה עם שני עצמים נראית ריקה: צריך יותר מבחדר קטן
        val needed = if (m.floor > OPEN_FLOOR) HIDEOUTS_OPEN else HIDEOUTS_SMALL
        // הרבה מחבואים מפצים על קיר גדול ועל צדדים חסומים
        val rich = usableHideouts >= HIDEOUTS_RICH
        val walled = m.wall > WALL_MAX

        // הבעיה הראשונה ברשימה היא זו שהכי משתלם לתקן
        val issue = when {
            noFloor && walled -> Issue.FLAT_WALL
            noFloor -> Issue.NO_FLOOR
            usableHideouts < needed -> Issue.FEW_OBJECTS
            rich -> Issue.OK
            walled && m.floor < FLOOR_GOOD -> Issue.FLAT_WALL
            m.left < SIDE_MIN && m.right < SIDE_MIN -> Issue.BLOCKED_SIDES
            else -> Issue.OK
        }
        val stars = when {
            issue == Issue.OK -> 3
            // בלי מחבואים אבל עם רצפה: לפעמים העצמים שם והזיהוי פספס אותם, ולכן לא נותנים כוכב אחד
            noFloor -> 1
            else -> 2
        }
        return Result(stars, issue, tipFor(issue, usableHideouts))
    }

    private fun tipFor(issue: Issue, hideouts: Int): String = when (issue) {
        Issue.NO_FLOOR -> "Step back so more floor is visible"
        Issue.FEW_OBJECTS ->
            if (hideouts <= 0) "Few hiding spots found: try another angle or add boxes" else "Add 1-2 more boxes or chairs in the open"
        Issue.BLOCKED_SIDES -> "Clear some floor on the left or right side"
        Issue.FLAT_WALL -> "Turn away from the wall, aim along the room"
        Issue.OK -> "Great spot! Monsters will love it"
    }

    const val DEFAULT_SCREEN_ASPECT = 2.17f

    private const val COLS = 80
    private const val ROWS = 40
    private const val SIDE_COLS = 8
    private const val LOWER_FROM = 0.4f
    private const val FAR_ROW_SHARE = 0.15f

    private const val FLOOR_MIN = 0.18f
    private const val FLOOR_GOOD = 0.4f
    private const val OPEN_FLOOR = 0.55f
    private const val FARTHEST_MAX = 0.75f
    private const val SIDE_MIN = 0.05f
    private const val WALL_MAX = 0.4f
    private const val HIDEOUTS_SMALL = 2
    private const val HIDEOUTS_OPEN = 3
    private const val HIDEOUTS_RICH = 4

    private fun table(names: List<String>) = BooleanArray(256).also { t ->
        for (name in names) {
            val i = Ade20kClasses.NAMES.indexOf(name)
            if (i in 0..255) t[i] = true
        }
    }

    private val isFloor: BooleanArray by lazy { table(SceneContext.WALKABLE_NAMES) }
    private val isWall: BooleanArray by lazy { table(listOf("wall", "building", "house", "skyscraper", "fence")) }
}

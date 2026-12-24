package com.arsniper.game.progress

/**
 * עולם במסע (World Journey): שם, הארנה שהוא מפעיל (null = עוד לא קיים במשחק, "בקרוב"),
 * ומיקום הרחבה שלו במפה כשבר מרוחב וגובה המפה המלאה (0..1).
 */
data class JourneyWorld(
    val title: String,
    val style: ArenaStyle?,
    val x: Float,
    val y: Float
)

/** שער פרק על הגשר: נפתח כשסך הכוכבים מגיע ל-stars. נמצא לפני העולם firstIndex */
data class JourneyGate(
    val firstIndex: Int,
    val stars: Int,
    val x: Float,
    val y: Float
)

/**
 * מפת המסע: 18 עולמות בזיגזג לאורך 5 תמונות מחוברות (journey_map_1..5), מיום דרך שקיעה ולילה ועד קשת,, ושני איים נעולים בערפל בסוף.
 * עולם נפתח כשהעולם הפתוח הקודם במסע קיבל לפחות כוכב אחד, ועולם בפרק 2 ומעלה צריך גם את סך הכוכבים של השער.
 * עולמות בלי ארנה (style = null) מדולגים בפתיחה ומוצגים כ"בקרוב". Kotlin טהור: הכוכבים מגיעים מבחוץ.
 */
object Journey {

    /** גודל המפה המלאה בפיקסלים (5 תמונות מחוברות) */
    const val MAP_W = 8375f
    const val MAP_H = 846f
    const val TILES = 5

    /** כמה עולמות בכל פרק */
    const val CHAPTER_SIZE = 6

    val worlds: List<JourneyWorld> = listOf(
        JourneyWorld("CLASSIC", ArenaStyle.Classic, 327f, 627f),
        JourneyWorld("FROZEN TUNDRA", ArenaStyle.Tundra, 680f, 327f),
        JourneyWorld("JUNGLE", ArenaStyle.Jungle, 1167f, 627f),
        JourneyWorld("CYBERPUNK", ArenaStyle.Cyber, 1533f, 327f),
        JourneyWorld("MILITARY BASE", ArenaStyle.Military, 2053f, 607f),
        JourneyWorld("VOLCANO", ArenaStyle.Volcano, 2353f, 311f),
        JourneyWorld("INDUSTRIAL", ArenaStyle.Industrial, 2780f, 600f),
        JourneyWorld("RUINS", ArenaStyle.Ruins, 3180f, 317f),
        JourneyWorld("UNDERWATER", ArenaStyle.Underwater, 3673f, 600f),
        JourneyWorld("SPACE", ArenaStyle.Space, 4000f, 331f),
        JourneyWorld("BAZAAR", ArenaStyle.Market, 4507f, 600f),
        JourneyWorld("ROCKY FOREST", ArenaStyle.Forest, 4827f, 327f),
        JourneyWorld("CANDY WORLD", ArenaStyle.Candy, 5253f, 533f),
        JourneyWorld("DESERT", ArenaStyle.Desert, 5680f, 320f),
        JourneyWorld("HAUNTED WORLD", ArenaStyle.Haunted, 6027f, 587f),
        JourneyWorld("CRYSTAL CAVE", ArenaStyle.Crystal, 6487f, 324f),
        JourneyWorld("PIRATE", ArenaStyle.Pirate, 7073f, 573f),
        JourneyWorld("CLOUD WORLD", ArenaStyle.Cloud, 7673f, 387f)
    ).map { it.copy(x = it.x / MAP_W, y = it.y / MAP_H) }

    /** האיים בערפל בסוף המפה: מקום לעולמות עתידיים */
    val fogIslands: List<Pair<Float, Float>> = listOf(
        8080f to 213f,
        8207f to 287f
    ).map { (x, y) -> x / MAP_W to y / MAP_H }

    /** שערי הפרקים, בים שבין השלטים אחרי עולם 6 ואחרי עולם 12. סך כוכבים מצטבר */
    val gates: List<JourneyGate> = listOf(
        JourneyGate(6, 10, 2500f, 470f),
        JourneyGate(12, 20, 4990f, 420f)
    ).map { it.copy(x = it.x / MAP_W, y = it.y / MAP_H) }

    /** סך הכוכבים שהשער שלפני העולם הזה דורש (0 = אין שער) */
    fun gateStarsFor(index: Int): Int = gates.filter { index >= it.firstIndex }.maxOfOrNull { it.stars } ?: 0

    /** מתג בדיקה בהגדרות: כל העולמות והשלבים פתוחים (הכוכבים וההתקדמות לא משתנים). נקבע ב-PlayerProfile */
    @Volatile
    var openAll: Boolean = false

    /**
     * האם העולם פתוח. stars = הכוכבים לכל ארנה, total = סך הכוכבים.
     * עולם שכבר יש בו כוכבים נשאר פתוח תמיד (שחקנים קיימים לא מאבדים ארנות).
     */
    fun isUnlocked(index: Int, stars: (ArenaStyle) -> Int, total: Int): Boolean {
        val world = worlds.getOrNull(index) ?: return false
        val style = world.style ?: return false
        if (openAll) return true
        if (index == 0) return true
        // מצב ניסוי (צליפה בחלונות בעולם העננים): פתוח תמיד
        if (style.testMode) return true
        if (stars(style) >= 1) return true
        val prev = (index - 1 downTo 0).firstOrNull { worlds[it].style.let { st -> st != null && !st.testMode } } ?: return true
        val prevStyle = worlds[prev].style ?: return true
        return stars(prevStyle) >= 1 && total >= gateStarsFor(index)
    }

    /** מיקום הארנה במסע, או -1 */
    fun indexOf(style: ArenaStyle): Int = worlds.indexOfFirst { it.style == style }

    /** העולם הנוכחי: הפתוח הראשון שעוד אין בו כוכב, ואם כולם נוצחו, הפתוח האחרון */
    fun currentIndex(stars: (ArenaStyle) -> Int, total: Int): Int {
        val open = worlds.indices.filter { isUnlocked(it, stars, total) }
        // עולם ניסוי לא נחשב "העולם הנוכחי" של המסע
        val real = open.filter { worlds[it].style?.testMode != true }
        return real.firstOrNull { worlds[it].style?.let(stars) == 0 } ?: real.lastOrNull() ?: 0
    }

    /** סך הכוכבים האפשרי בעולמות שקיימים במשחק */
    val maxStars: Int get() = worlds.count { it.style != null } * 3
}

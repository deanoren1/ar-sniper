package com.arsniper.game.progress

/**
 * שלבי עולם במסע: 5 שלבים, כל אחד על תמונה רשמית אחרת (רגילה, ועולם ה-AI שלה מוכן מראש), השלב ה-5 הוא הבוס.
 * כוכבים לכל שלב (עד 3, משותפים לכל רמות הקושי), 15 לעולם. שלב נפתח כשבקודם יש לפחות כוכב.
 * Kotlin טהור: הכוכבים מגיעים מבחוץ.
 */
object JourneyStages {
    const val COUNT = 5
    const val BOSS = COUNT

    /** עולמות שכבר יש להם שלבים מוכנים (תמונות ומסך מפה) */
    fun hasStages(style: ArenaStyle): Boolean = style in WITH_STAGES

    private val WITH_STAGES = setOf(
        ArenaStyle.Classic, ArenaStyle.Tundra, ArenaStyle.Jungle, ArenaStyle.Cyber, ArenaStyle.Military,
        ArenaStyle.Volcano, ArenaStyle.Industrial, ArenaStyle.Ruins, ArenaStyle.Underwater, ArenaStyle.Space,
        ArenaStyle.Market, ArenaStyle.Forest, ArenaStyle.Candy, ArenaStyle.Desert, ArenaStyle.Haunted, ArenaStyle.Crystal, ArenaStyle.Pirate, ArenaStyle.Cloud
    )

    fun isUnlocked(stage: Int, stars: (Int) -> Int): Boolean =
        stage == 1 || (stage in 2..COUNT && (Journey.openAll || stars(stage - 1) > 0))

    /** השלב ש-PLAY מפעיל: הפתוח הראשון שעוד לא עבר, ואם כולם עברו, זה עם הכי מעט כוכבים */
    fun next(stars: (Int) -> Int): Int =
        (1..COUNT).firstOrNull { isUnlocked(it, stars) && stars(it) == 0 }
            ?: (1..COUNT).minByOrNull { stars(it) } ?: 1

    fun total(stars: (Int) -> Int): Int = (1..COUNT).sumOf { stars(it).coerceIn(0, 3) }
}

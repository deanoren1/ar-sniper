package com.arsniper.game.progress

import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.Foe
import com.arsniper.game.engine.WaveSpec
import kotlin.math.pow

/**
 * עולם אישי (NEW PHOTO, MY WORLDS, RANDOM), נפרד לגמרי מהמסע: 5 גלים ובוס בגל 5, ואז בוחרים לסיים או להמשיך
 * לאינסופי, עם בוס כל 5 גלים. לכל עולם שיא (כמה גלים הושלמו) וגביע לפיו. לא נותן כוכבים ולא פותח עולמות. Kotlin טהור.
 */
object OwnWorld {
    const val BLOCK = 5

    /** 5 הגלים הראשונים. גל 4 הוא גל חלונות אם יש בתמונה חלונות מתאימים */
    val WAVES: List<WaveSpec> = with(ArenaDirector) {
        listOf(DEFAULT_WAVES[0], DEFAULT_WAVES[1], DEFAULT_WAVES[3], STAGE_WAVES[2][3], DEFAULT_WAVES.last())
    }

    /**
     * גל מספר index (0 = הראשון) באינסופי: כל בלוק של 5 בנוי כמו שלב במסע ומסתיים בבוס. מגל לגל יותר מפלצות,
     * ירי תכוף ומהיר יותר (החיים עולים בנפרד, Progression.ownWorld)
     */
    fun endless(index: Int, windowsOnly: Boolean = false): WaveSpec {
        val block = index / BLOCK
        val pos = index % BLOCK
        val deep = (index - BLOCK + 1).coerceAtLeast(0)
        val pace = 0.96f.pow(deep).coerceAtLeast(0.5f)
        val speed = 0.985f.pow(deep).coerceAtLeast(0.75f)
        val base = when {
            windowsOnly -> ArenaDirector.SNIPER_WAVES[pos.coerceAtLeast(2)]
            pos == BLOCK - 1 -> ArenaDirector.DEFAULT_WAVES.last()
            else -> ArenaDirector.STAGE_WAVES[(block + 2).coerceAtMost(4)][pos]
        }
        val boss = base.foes.contains(Foe.Dragon)
        val extra = if (boss) 0 else block.coerceIn(0, 5)
        return WaveSpec(
            foes = base.foes + List(extra) { base.foes[it % base.foes.size] },
            maxThreat = if (boss) base.maxThreat else (base.maxThreat + block - 1).coerceAtMost(10),
            maxAttacks = (base.maxAttacks + (if (block >= 3) 1 else 0)).coerceAtMost(4),
            cooldownMin = base.cooldownMin * pace,
            cooldownMax = base.cooldownMax * pace,
            flightScale = base.flightScale * speed,
            windows = base.windows,
            tier = 2,
            windowsFallback = base.windowsFallback
        )
    }

    /** הגביע של עולם: 5 גלים ארד, 10 כסף, 15 זהב, 20 יהלום. coins = פעם אחת, רק בעולם AI (תמונה רגילה היא חינם) */
    enum class Medal(val title: String, val waves: Int, val coins: Int) {
        Bronze("BRONZE", 5, 100), Silver("SILVER", 10, 200), Gold("GOLD", 15, 350), Diamond("DIAMOND", 20, 600)
    }

    fun medal(best: Int): Medal? = Medal.entries.lastOrNull { best >= it.waves }
    fun next(best: Int): Medal? = Medal.entries.firstOrNull { best < it.waves }

    /** גל שכבר הושלם בעולם הזה נותן רק חלק מהמטבעות, כדי שלא ישתלם לחזור שוב ושוב על הגלים הקלים */
    const val REPEAT_COINS = 0.4f

    /** באינסופי יש הרבה יותר הריגות בדקה מאשר במסע: בלי זה הוא נתן פי 2 מטבעות לדקה */
    const val ENDLESS_COINS = 0.55f

    /** סגנונות AI שפתוחים מההתחלה; השאר נפתחים כשהעולם שלהם נפתח במסע */
    private val STARTERS = setOf(ArenaStyle.Tundra, ArenaStyle.Jungle)
    fun canCreate(style: ArenaStyle, worldOpen: Boolean): Boolean = worldOpen || style in STARTERS
}

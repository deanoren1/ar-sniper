package com.arsniper.game.progress

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * התקדמות הקושי (Dean): ככל שמתקדמים בעולמות ובשלבים, למפלצות יותר חיים, וצריך לשדרג נשקים
 * (רמות Armory) כדי להוריד אותן בזמן. Kotlin טהור.
 *
 * מיקום במסע: p = מספר העולם * 5 + (שלב - 1). העולם הראשון שלב 1 = 0, העולם ה-18 שלב 5 = 89.
 * כוון ב-30.12 ברובוט שכויל לפי Dean (skill=human: בקושי הישן, Ruins 1 עם SMG רמה 20 בלי יכולות, הוא גומר בקלות כמוהו).
 * ב-HP_SPAN 21 ולחץ מלא הוא נפסל שם 11 פעמים; ב-32 וחצי לחץ בערך פעם אחת.
 * חיים: (1 + p / HP_SPAN)^2 (שלב 90 בערך פי 14), והנזק של נשק: פי 1.11 לכל רמה (רמה 30 בערך פי 21).
 * הרמה שמחזיקה את הקצב של ההתחלה: טונדרה 5, ג'ונגל 8, צבאי 13, Ruins 19, סוף המסע 30 (נשק חדש, פי 1.1-1.7, חוסך כמה רמות).
 * קודם זה היה 1.035^p: ב-Ruins מספיקה הייתה רמה 13, ושחקן הגיע לשם עם שלושה נשקים ברמה 20 (Dean, 30.12: "קל מדי").
 */
object Progression {
    const val HP_SPAN = 32f

    /** בדיקה בלבד (rules=old): הקושי שהיה עד 30.12, זה ש-Dean שיחק בו ותיאר. כך מכיילים את הרובוט שיהיה חזק כמוהו */
    @Volatile var oldRules = false

    /** הערכים שאפשר לכוון מהרובוטים (hp=, shift=, pr=): קצב החיים, כמה שלבים קדימה, וחוזק הלחץ */
    @Volatile var span = HP_SPAN
    @Volatile var shiftMax = 2
    @Volatile var press = 0.5f

    /** מהעולם הזה (הפרק השני) לב חוזר רק אחרי כל גל שני */
    const val HEAL_SLOW_FROM = 6

    /**
     * שלב 1 בעולם מתקדם לא מתחיל שוב מהגלים של שלב 1 בעולם הראשון (יורה אחד בכל פעם, ירי ישר): Dean גמר כך את Ruins 1
     * עם 3 לבבות ובלי יכולות. כל 3 עולמות מתחילים שלב אחד קדימה. שלב 5 נשאר הבוס, ורק בו יש בוס
     */
    fun stageWaves(style: ArenaStyle, stage: Int): List<com.arsniper.game.engine.WaveSpec> {
        val all = com.arsniper.game.engine.ArenaDirector.STAGE_WAVES
        if (oldRules) return all[(stage - 1).coerceIn(0, all.size - 1)]
        val world = Journey.indexOf(style).coerceAtLeast(0)
        val shifted = (stage - 1 + (world / 3).coerceAtMost(shiftMax)).coerceAtMost(all.size - 1)
        val waves = if (stage == all.size) all.last() else all[shifted].take(5)
        return pressure(waves, style)
    }

    /**
     * הלחץ גדל מעולם לעולם, ולא רק משלב לשלב: קודם שלב 3 ב-Ruins ירה בדיוק כמו שלב 3 בעולם הראשון.
     * ירי תכוף ומהיר יותר, עוד מפלצת כל 4 עולמות, ויותר מפלצות ויורים ביחד. בגל הבוס רק הקצב והמהירות.
     * אחרי Ruins (עולם 8) העלייה מתמתנת: בעלייה ישרה הרובוט נפגע בעולם האחרון פי 3 יותר, ואי אפשר היה לעמוד בזה
     */
    fun pressure(waves: List<com.arsniper.game.engine.WaveSpec>, style: ArenaStyle): List<com.arsniper.game.engine.WaveSpec> {
        val index = Journey.indexOf(style).coerceAtLeast(0)
        if (index == 0) return waves
        val world = if (index <= 7) index else 7 + (index - 7) * 2 / 5
        val pace = 1f - 0.028f * world * press
        val speed = 1f - 0.018f * world * press
        return waves.map { w ->
            val boss = w.foes.contains(com.arsniper.game.engine.Foe.Dragon)
            com.arsniper.game.engine.WaveSpec(
                foes = if (boss) w.foes else w.foes + List((world * press).toInt() / 4) { w.foes[it % w.foes.size] },
                maxThreat = if (boss) w.maxThreat else (w.maxThreat + (world * press).toInt() / 5).coerceAtMost(10),
                maxAttacks = if (boss) w.maxAttacks else (w.maxAttacks + (world * press).toInt() / 6).coerceAtMost(4),
                cooldownMin = w.cooldownMin * pace,
                cooldownMax = w.cooldownMax * pace,
                flightScale = w.flightScale * speed,
                windows = w.windows,
                tier = w.tier,
                windowsFallback = w.windowsFallback
            )
        }
    }

    /** המכפיל של המשחק הנוכחי (נקבע כשהמשחק מתחיל; 1 = בלי התקדמות, למשל במשחק משותף) */
    @Volatile var current: Float = 1f

    fun position(style: ArenaStyle, stage: Int): Int {
        val world = Journey.indexOf(style).coerceAtLeast(0)
        // משחק על תמונה שלך בעולם (בלי שלב): כמו אמצע העולם
        val s = if (stage in 1..JourneyStages.COUNT) stage - 1 else 2
        return world * JourneyStages.COUNT + s
    }

    fun hpMultiplier(style: ArenaStyle, stage: Int): Float =
        if (oldRules) 1.035f.pow(position(style, stage)) else (1f + position(style, stage) / span).pow(2)

    /**
     * עולם שהשחקן יצר (לא שלב במסע): המפלצות נמדדות מול הנשק שלו ולא מול מקום העולם במפה. קודם ג'ונגל אישי היה
     * פי 1.5 חיים גם מול נשק ברמה 18 (פי 6 נזק), והכול מת מירייה אחת. פחות מ-1 בחזקה: שדרוג עדיין מורגש
     */
    fun ownWorld(gun: Float, wave: Int): Float = gun.coerceAtLeast(1f).pow(OWN_GUN_POWER) * OWN_WAVE_GROWTH.pow(wave)

    const val OWN_GUN_POWER = 0.9f
    const val OWN_WAVE_GROWTH = 1.08f

    /** מנשק בעוצמה הזאת (בערך רמה 8) עולם אישי משחק עם יותר מפלצות וירי מהיר יותר */
    const val OWN_HARD_FROM = 2f

    /** חיים בפועל מחיים בסיסיים */
    fun scaledHp(baseHp: Int, mult: Float = current): Int = (baseHp * mult).roundToInt().coerceAtLeast(1)

    /** החיים הבסיסיים (לתגמול: מפלצת "רגילה" נשארת רגילה גם כשיש לה יותר חיים) */
    fun baseHp(maxHp: Int, mult: Float = current): Int = (maxHp / mult).roundToInt().coerceAtLeast(1)

    /** פגיעה קבועה (גל הלם, החזרת ירייה) גדלה עם החיים, כדי שתשאר משמעותית */
    fun scaledHit(base: Int, mult: Float = current): Int = (base * mult).roundToInt().coerceAtLeast(1)

    /** מטבעות על הריגה גדלים לאט יותר מהחיים (שורש), כדי שהשדרוגים יישארו אתגר */
    fun scaledCoins(coins: Int, mult: Float = current): Int = (coins * sqrt(mult)).roundToInt()
}

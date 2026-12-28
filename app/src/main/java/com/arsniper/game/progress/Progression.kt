package com.arsniper.game.progress

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * התקדמות הקושי (Dean): ככל שמתקדמים בעולמות ובשלבים, למפלצות יותר חיים, וצריך לשדרג נשקים
 * (רמות Armory) כדי להוריד אותן בזמן. Kotlin טהור.
 *
 * מיקום במסע: p = מספר העולם * 5 + (שלב - 1). העולם הראשון שלב 1 = 0, העולם ה-18 שלב 5 = 89.
 * חיים: פי HP_GROWTH^p (שלב 90 בערך פי 21). נזק נשק: פי DAMAGE_GROWTH לכל רמה (רמה 30 בערך פי 21),
 * כך שבערך כל 3 שלבים צריך עוד רמה אחת, ונשק חדש (פי 1.1-1.7) קופץ כמה רמות קדימה.
 */
object Progression {
    const val HP_GROWTH = 1.035f

    /** המכפיל של המשחק הנוכחי (נקבע כשהמשחק מתחיל; 1 = בלי התקדמות, למשל במשחק משותף) */
    @Volatile var current: Float = 1f

    fun position(style: ArenaStyle, stage: Int): Int {
        val world = Journey.indexOf(style).coerceAtLeast(0)
        // משחק על תמונה שלך בעולם (בלי שלב): כמו אמצע העולם
        val s = if (stage in 1..JourneyStages.COUNT) stage - 1 else 2
        return world * JourneyStages.COUNT + s
    }

    fun hpMultiplier(style: ArenaStyle, stage: Int): Float = HP_GROWTH.pow(position(style, stage))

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

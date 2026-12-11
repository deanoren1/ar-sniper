package com.arsniper.game.progress

/**
 * הכלכלה במשחק עצמו, לפי Economy V1 שסוכם עם דין. Kotlin טהור.
 * מטבעות על הריגה לפי סוג המפלצת, סיכוי ליהלום, תגמולי גל/עולם/ללא פגיעה. HARD נותן +50% מטבעות (EASY פחות).
 */
object Economy {
    /** תגמול על הריגה: מטבעות וסיכוי (0..1) ליהלום, לפי כמה פגיעות המפלצת סופגת */
    class KillReward(val coins: Int, val gemChance: Float)

    fun kill(isBoss: Boolean, maxHp: Int): KillReward = when {
        isBoss -> KillReward(120, 0.10f)       // Boss
        maxHp >= 6 -> KillReward(50, 0.15f)    // Mini Boss
        maxHp == 5 -> KillReward(20, 0.05f)    // Elite
        maxHp == 4 -> KillReward(12, 0.005f)   // משוריינת
        maxHp == 3 -> KillReward(12, 0.01f)    // יורה מרחוק
        maxHp in 1..2 -> KillReward(9, 0f)     // מהירה
        else -> KillReward(7, 0f)              // רגילה
    }

    const val WAVE_CLEAR_COINS = 20
    const val NO_DAMAGE_COINS = 50
    const val WORLD_FIRST_COINS = 100
    const val WORLD_FIRST_DIAMONDS = 1
}

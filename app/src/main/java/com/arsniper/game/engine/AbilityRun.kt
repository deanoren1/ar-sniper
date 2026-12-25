package com.arsniper.game.engine

/**
 * היכולת שנבחרה ב-ARMORY, בזמן משחק: זמן טעינה, כמה זמן היא פועלת, ומה היא עושה למהירות העולם. Kotlin טהור.
 * כל רמה מקצרת את הטעינה ב-1.5% (עד 40%) ומאריכה או מחזקת את הפעולה.
 */
class AbilityRun(val kind: Kind, private val level: Int) {

    enum class Kind(val id: String, val seconds: Float, val cooldown: Float) {
        Shield("ab_shield", 5f, 32f),
        Bomb("ab_bomb", 0f, 40f),
        Turret("ab_turret", 8f, 42f),
        Freeze("ab_freeze", 3f, 36f),
        Heal("ab_heal", 0f, 60f),
        TimeSlow("ab_timeslow", 5f, 36f);

        companion object {
            fun of(id: String): Kind? = entries.firstOrNull { it.id == id }
        }
    }

    val duration: Float = kind.seconds * (1f + 0.02f * (level - 1))
    val cooldown: Float = cooldownAt(kind, level)

    /** עוצמת הפצצה ("פגיעות" שגדלות עם חיי המפלצות) */
    val bombHits: Float = 2f + 0.1f * (level - 1)

    /** נזק כל ירייה של הצריח, יחסית לירייה של הנשק */
    val turretPower: Float = 0.6f + 0.02f * (level - 1)

    private var charge = cooldown

    /** כמה זמן נשאר לפעולה (0 = לא פועלת) */
    var left = 0f
        private set
    private var turretTimer = 0f

    val active: Boolean get() = left > 0f
    val ready: Boolean get() = !active && charge >= cooldown

    /** 0..1: כמה היכולת טעונה */
    val fraction: Float get() = if (active) 0f else (charge / cooldown).coerceIn(0f, 1f)

    /** 1..0: כמה נשאר מהפעולה */
    val activeFraction: Float get() = if (duration > 0f) (left / duration).coerceIn(0f, 1f) else 0f

    val shielding: Boolean get() = active && kind == Kind.Shield
    val freezing: Boolean get() = active && kind == Kind.Freeze

    /** מהירות המפלצות והקליעים. הנשק והכוונת של השחקן נשארים במהירות מלאה */
    val worldSpeed: Float
        get() = when {
            !active -> 1f
            kind == Kind.Freeze -> 0.0001f
            kind == Kind.TimeSlow -> SLOW_SPEED
            else -> 1f
        }

    fun trigger(): Boolean {
        if (!ready) return false
        charge = 0f
        left = duration
        turretTimer = 0.35f
        return true
    }

    fun update(dt: Float) {
        if (left > 0f) left = (left - dt).coerceAtLeast(0f) else charge = (charge + dt).coerceAtMost(cooldown)
    }

    /** הצריח יורה עכשיו? (נקרא בכל פריים) */
    fun turretShot(dt: Float): Boolean {
        if (!active || kind != Kind.Turret) return false
        turretTimer -= dt
        if (turretTimer > 0f) return false
        turretTimer = TURRET_GAP
        return true
    }

    fun reset() { charge = cooldown; left = 0f }

    companion object {
        const val SLOW_SPEED = 0.35f
        private const val TURRET_GAP = 0.45f
        fun cooldownAt(kind: Kind, level: Int): Float = kind.cooldown * (1f - 0.015f * (level - 1)).coerceAtLeast(0.6f)
    }
}

/** השעון של המפלצות: בהקפאה הן עומדות במקום ובהאטה הן זזות לאט, גם בציור ולא רק במיקום */
object WorldClock {
    /** כמה שניות העולם "מפגר" אחרי השעון האמיתי */
    @Volatile var lag = 0.0
    @Volatile var frozen = false
    fun reset() { lag = 0.0; frozen = false }
}

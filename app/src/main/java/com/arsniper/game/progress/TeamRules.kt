package com.arsniper.game.progress

import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.Foe
import com.arsniper.game.engine.WaveSpec
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * CO-OP rules (Dean, 31 Dec: "very easy, over quickly... a level by the players' level, choose how many waves, more monsters on both sides").
 * Before this every co-op game had basic monster life, EASY waves and the same number of monsters as one player gets.
 * Pure Kotlin; the host sends the [Setup] with START, so all phones count the same.
 */
object TeamRules {
    /** relative to the players' own weapons: NORMAL is a fair fight for this team, whatever its level */
    enum class Level(val title: String, val life: Float) { Easy("EASY", 0.65f), Normal("NORMAL", 1f), Hard("HARD", 1.35f) }

    /** how many waves; 0 = until the hearts are gone. A boss closes three waves and every five */
    val WAVES = listOf(3, 5, 10, 15, 0)
    fun wavesTitle(n: Int) = if (n == 0) "ENDLESS" else "$n"

    /** a weaker player's shots count as at least this part of the strongest one's, so a new player matters next to an old one */
    const val WEAK_SHARE = 0.6f

    /** [guns]: the weapon strength of every player, by id */
    class Setup(val waves: Int = 5, val level: Level = Level.Normal, val guns: Map<Int, Float> = emptyMap()) {
        val players: Int get() = guns.size.coerceIn(2, 4)
        private val best: Float get() = (guns.values.maxOrNull() ?: 1f).coerceAtLeast(1f)
        private fun effective(gun: Float) = gun.coerceAtLeast(best * WEAK_SHARE)

        /** what a player's damage is multiplied by */
        fun boost(id: Int): Float = guns[id]?.let { effective(it) / it.coerceAtLeast(0.1f) } ?: 1f

        /** the life of the monsters: two players shoot twice as much, so it grows with the sum of the weapons. A boss gets the start of its block */
        fun life(wave: Int): Float {
            val sum = if (guns.size < 2) 2f * best else guns.values.sumOf { effective(it).toDouble() }.toFloat()
            val from = if (wave % OwnWorld.BLOCK == OwnWorld.BLOCK - 1) wave - (OwnWorld.BLOCK - 1) else wave
            return Progression.ownWorld(sum * 0.9f, from) * level.life
        }

        /** more monsters and faster fire for strong weapons, as in an own world */
        val difficulty: Difficulty get() = when (level) {
            Level.Easy -> Difficulty.EASY
            Level.Hard -> Difficulty.HARD
            Level.Normal -> if (best >= Progression.OWN_HARD_FROM) Difficulty.HARD else Difficulty.NORMAL
        }

        /** the first waves of the game; the rest come from [next] */
        fun first(windowsOnly: Boolean): List<WaveSpec> {
            val five = if (windowsOnly) (0 until OwnWorld.BLOCK).map { ArenaDirector.SNIPER_WAVES[it] } else OwnWorld.WAVES
            return (if (waves == 3) listOf(five[0], five[2], five[4]) else five).map { crowd(it) }
        }
        fun next(index: Int, windowsOnly: Boolean): WaveSpec = crowd(OwnWorld.endless(index, windowsOnly))

        /** more monsters for more players, and more of them at the same time, so there is one for everybody on every side */
        private fun crowd(w: WaveSpec): WaveSpec {
            val d = difficulty.apply(listOf(w)).first()
            val more = players - 1
            val boss = d.foes.contains(Foe.Dragon)
            val extra = if (boss) 0 else (d.foes.size * 0.45f * more).roundToInt()
            return WaveSpec(
                foes = d.foes + List(extra) { d.foes[it % d.foes.size] },
                maxThreat = if (boss) d.maxThreat else (d.maxThreat + 3 * more).coerceAtMost(14),
                maxAttacks = (d.maxAttacks + more).coerceAtMost(5),
                cooldownMin = d.cooldownMin, cooldownMax = d.cooldownMax, flightScale = d.flightScale,
                windows = d.windows, tier = d.tier, windowsFallback = d.windowsFallback
            )
        }
    }
}

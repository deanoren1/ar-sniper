package com.arsniper.game.hunt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * The two monster opponents of Crystal Hunt "VS MONSTERS" (Dean's Meshy characters, rigged in Blender).
 * They play like the other team: each one picks a crystal (or the big crystal in the middle), turns to it,
 * shoots it until it breaks and scores for the monsters, and now and then shoots at you to slow you down.
 * Hitting a monster interrupts its aim; knocking it out takes it out of the race for a few seconds.
 * Everything here is screen space 0..1. They stay behind the floor circle in the middle of the arena.
 */
enum class BotAct(val row: Int, val seconds: Float) {
    Idle(0, 1.2f), Walk(1, 0.6f), Jump(2, 0.7f), Dodge(3, 0.42f), Fire(4, 0.4f), Hit(5, 0.36f), Dead(6, 0.9f)
}

object BotRules {
    const val HP = 60
    const val RESPAWN_SECONDS = 4f
    const val SHOT_DAMAGE = 8

    /** chance that a monster's shot at a crystal hits */
    const val CRYSTAL_ACCURACY = 0.72f

    /** seconds between a monster's shots at its crystal */
    const val FIRE_GAP = 0.55f

    /** a hit on a monster costs it this much aiming time */
    const val HIT_DELAY = 0.7f

    /** goal ids */
    const val GOAL_NONE = -1
    const val GOAL_CORE = -2
}

class Bot(val id: Int, val sheet: String, val feetY: Float, val height: Float, val name: String, val minX: Float, val maxX: Float) {
    var x = (minX + maxX) / 2f
    var targetX = x
    var act = BotAct.Idle
    var actAt = 0f
    var hp = BotRules.HP
    var respawnAt = -1f
    var facingLeft = false
    private var dodgeFrom = x
    private var dodgeTo = x

    /** what the monster is aiming at on screen (-1 = nothing / at the player) */
    var aimX = -1f
    var aimY = 0f

    // brain
    var goal = BotRules.GOAL_NONE
    var nextThink = 1f
    var nextFire = 0f
    var nextMove = 0f
    var nextShot = 4f + id * 1.5f
    var nextThreatCheck = 0f
    var lastEvade = -10f

    fun alive(t: Float) = respawnAt < 0f || t >= respawnAt

    fun start(a: BotAct, t: Float) {
        act = a
        actAt = t
    }

    fun age(t: Float) = t - actAt

    /** height of the jump (screen units) */
    fun lift(t: Float): Float {
        if (act != BotAct.Jump) return 0f
        val k = (age(t) / act.seconds).coerceIn(0f, 1f)
        val air = ((k - 0.28f) / 0.72f).coerceIn(0f, 1f)
        return sin(air * PI.toFloat()) * 0.1f
    }

    fun dodge(t: Float, dir: Float) {
        dodgeFrom = x
        dodgeTo = (x + dir * 0.12f).coerceIn(minX, maxX)
        targetX = dodgeTo
        start(BotAct.Dodge, t)
    }

    fun update(t: Float, dt: Float) {
        if (!alive(t)) return
        if (respawnAt >= 0f && t >= respawnAt) {
            respawnAt = -1f
            hp = BotRules.HP
            goal = BotRules.GOAL_NONE
            aimX = -1f
            start(BotAct.Jump, t) // comes back with a jump
        }
        when (act) {
            BotAct.Dodge -> {
                val k = (age(t) / act.seconds).coerceIn(0f, 1f)
                x = dodgeFrom + (dodgeTo - dodgeFrom) * (1f - (1f - k) * (1f - k))
            }
            BotAct.Walk, BotAct.Idle, BotAct.Jump -> {
                val dx = targetX - x
                val step = 0.2f * dt * (if (act == BotAct.Jump) 1.3f else 1f)
                if (abs(dx) > 0.004f) {
                    x += dx.coerceIn(-step, step)
                    facingLeft = dx < 0f
                    if (act == BotAct.Idle) start(BotAct.Walk, t)
                } else if (act == BotAct.Walk) start(BotAct.Idle, t)
            }
            else -> {}
        }
        x = x.coerceIn(minX, maxX)
        // one-shot animations return to idle
        if ((act == BotAct.Jump || act == BotAct.Dodge || act == BotAct.Fire || act == BotAct.Hit) && age(t) > act.seconds) {
            start(if (abs(targetX - x) > 0.004f) BotAct.Walk else BotAct.Idle, t)
        }
    }

    /** the gun, a little toward what it aims at */
    fun muzzleX() = x + if (aimX >= 0f) (if (aimX > x) 0.03f else -0.03f) else (if (facingLeft) -0.02f else 0.02f)
    fun muzzleY(t: Float) = feetY - height * 0.5f - lift(t)

    fun contains(px: Float, py: Float, aspect: Float, t: Float): Boolean {
        if (!alive(t)) return false
        val halfW = height * 0.3f / aspect
        val feet = feetY - lift(t)
        return px in (x - halfW)..(x + halfW) && py in (feet - height * 0.95f)..feet
    }
}

sealed class BotEvent {
    /** a bot shot at a player (target 0 = host/solo player, 1 = the guest) */
    class Shot(val bot: Int, val target: Int, val hit: Boolean) : BotEvent()
    /** a bot broke a crystal and takes it for the monsters */
    class Grab(val bot: Int, val crystal: Int) : BotEvent()
    /** a bot's shot hit the big crystal in the middle */
    class CoreShot(val bot: Int) : BotEvent()
}

/** Runs the bots. Only the host (or the solo player) runs it; the guest gets snapshots. */
class BotBrain(seed: Long) {
    private val rng = Random(seed xor 0x6A09E667L)

    // both stand behind the floor circle (its back edge is ~0.57 of the screen height), one on each side of it
    val bots = listOf(
        Bot(0, "hunt_titan", 0.60f, 0.28f, "FROSTFANG", 0.08f, 0.40f),
        Bot(1, "hunt_behemoth", 0.585f, 0.27f, "BEHEMOTH", 0.60f, 0.92f)
    )

    /** the monsters' hits on each crystal (theirs, separate from the players'): whoever finishes first takes it */
    private val teamHits = HashMap<Int, Int>()

    /**
     * @param aims crosshairs of the living players (x, y), used for dodging
     * @param targets indices of the living players that can be shot (0 = host, 1 = guest)
     * @param coreAlive whether the big crystal is up
     */
    fun update(
        t: Float, dt: Float, aims: List<Pair<Float, Float>>, targets: List<Int>,
        crystals: List<Crystal>, aspect: Float, coreAlive: Boolean
    ): List<BotEvent> {
        val events = ArrayList<BotEvent>()
        if (t < 0f) return events
        val players = targets.size.coerceAtLeast(1)
        for (b in bots) {
            b.update(t, dt)
            if (!b.alive(t) || b.act == BotAct.Dead) { b.aimX = -1f; continue }
            if (b.act == BotAct.Hit) continue
            val busy = b.act == BotAct.Jump || b.act == BotAct.Dodge || b.act == BotAct.Fire

            // is the goal still there?
            val goalCrystal = if (b.goal >= 0) crystals.firstOrNull { it.id == b.goal } else null
            if ((b.goal >= 0 && goalCrystal == null) || (b.goal == BotRules.GOAL_CORE && !coreAlive)) {
                b.goal = BotRules.GOAL_NONE
                b.nextThink = t + 0.2f + rng.nextFloat() * 0.3f
            }

            // evade: a crosshair on me
            if (t >= b.nextThreatCheck) {
                b.nextThreatCheck = t + 0.35f
                val threatened = aims.any { (ax, ay) -> b.contains(ax, ay, aspect, t) }
                if (threatened && !busy && t - b.lastEvade > 1.4f && rng.nextFloat() < 0.3f) {
                    b.lastEvade = t
                    if (rng.nextFloat() < 0.6f) b.dodge(t, if (b.x - b.minX < 0.06f) 1f else if (b.maxX - b.x < 0.06f) -1f else if (rng.nextBoolean()) 1f else -1f)
                    else b.start(BotAct.Jump, t)
                    continue
                }
            }

            // pick something to shoot, like a player would: worth more and closer is better
            if (b.goal == BotRules.GOAL_NONE && t >= b.nextThink) {
                b.nextThink = t + 0.3f
                b.goal = choose(b, t, crystals, coreAlive)
                if (b.goal != BotRules.GOAL_NONE) b.nextFire = t + 0.35f + rng.nextFloat() * 0.45f // reaction time
            }

            // where the goal is now
            val gx: Float
            val gy: Float
            when {
                b.goal == BotRules.GOAL_CORE -> { gx = CoreRules.X; gy = CoreRules.Y }
                b.goal >= 0 -> {
                    val c = crystals.firstOrNull { it.id == b.goal }
                    if (c != null) { gx = c.x(t); gy = c.y(t) } else { gx = -1f; gy = 0f }
                }
                else -> { gx = -1f; gy = 0f }
            }
            b.aimX = gx
            b.aimY = gy

            // reposition toward the goal (inside its own side), or wander a bit when there is nothing to shoot
            if (t >= b.nextMove && !busy) {
                b.nextMove = t + 0.7f + rng.nextFloat() * 0.8f
                b.targetX = if (gx >= 0f) {
                    (b.x + (gx - b.x) * 0.45f + (rng.nextFloat() - 0.5f) * 0.06f).coerceIn(b.minX, b.maxX)
                } else {
                    b.minX + rng.nextFloat() * (b.maxX - b.minX)
                }
            }

            // now and then: shoot the player to slow them down
            if (t >= b.nextShot && !busy && targets.isNotEmpty()) {
                b.nextShot = t + (4.5f + rng.nextFloat() * 3f) * (if (players > 1) 0.75f else 1f)
                b.aimX = -1f
                b.start(BotAct.Fire, t)
                b.nextFire = t + BotRules.FIRE_GAP
                val target = targets[rng.nextInt(targets.size)]
                events.add(BotEvent.Shot(b.id, target, rng.nextFloat() < 0.55f))
                continue
            }

            // shoot the goal
            if (gx >= 0f && t >= b.nextFire && !busy) {
                b.nextFire = t + BotRules.FIRE_GAP * (0.85f + rng.nextFloat() * 0.35f)
                b.start(BotAct.Fire, t)
                if (rng.nextFloat() < BotRules.CRYSTAL_ACCURACY) {
                    if (b.goal == BotRules.GOAL_CORE) {
                        events.add(BotEvent.CoreShot(b.id))
                    } else {
                        val c = crystals.firstOrNull { it.id == b.goal }
                        if (c != null) {
                            val n = (teamHits[c.id] ?: 0) + 1
                            teamHits[c.id] = n
                            if (n >= c.kind.hits) {
                                events.add(BotEvent.Grab(b.id, c.id))
                                b.goal = BotRules.GOAL_NONE
                                b.nextThink = t + 0.25f
                            }
                        }
                    }
                }
            }
        }
        return events
    }

    private fun choose(b: Bot, t: Float, crystals: List<Crystal>, coreAlive: Boolean): Int {
        val other = bots.firstOrNull { it !== b }
        var best = BotRules.GOAL_NONE
        var bestScore = 0f
        for (c in crystals) {
            if (t - c.at < 0.4f) continue // still appearing
            if (c.at + c.lifetime - t < 1f) continue // about to vanish
            if (other != null && other.goal == c.id) continue
            val dist = abs(c.x(t) - b.x)
            val left = c.kind.hits - (teamHits[c.id] ?: 0)
            val s = c.kind.points / left.coerceAtLeast(1).toFloat() / (0.3f + dist) * (0.7f + rng.nextFloat() * 0.6f)
            if (s > bestScore) { bestScore = s; best = c.id }
        }
        // the big crystal: a long fight, so the monsters go for it now and then, or when there is nothing else
        if (coreAlive && (best == BotRules.GOAL_NONE || rng.nextFloat() < 0.28f)) return BotRules.GOAL_CORE
        return best
    }

    /** a player hit a bot: true if it was knocked out. A hit also costs it aiming time */
    fun hit(id: Int, t: Float, damage: Int): Boolean {
        val b = bots.getOrNull(id) ?: return false
        if (!b.alive(t)) return false
        b.hp -= damage
        if (b.hp <= 0) {
            b.hp = 0
            b.respawnAt = t + BotRules.RESPAWN_SECONDS
            b.goal = BotRules.GOAL_NONE
            b.aimX = -1f
            b.start(BotAct.Dead, t)
            return true
        }
        b.nextFire = maxOf(b.nextFire, t + BotRules.HIT_DELAY)
        if (b.act != BotAct.Jump && b.act != BotAct.Dodge) b.start(BotAct.Hit, t)
        return false
    }

    /** the bot under the crosshair, if any (the nearer one first) */
    fun botAt(px: Float, py: Float, aspect: Float, t: Float): Bot? =
        bots.sortedByDescending { it.feetY }.firstOrNull { it.contains(px, py, aspect, t) }
}

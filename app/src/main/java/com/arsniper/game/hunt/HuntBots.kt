package com.arsniper.game.hunt

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * The two monster opponents of Crystal Hunt "VS MONSTERS" (Dean's Meshy characters, rigged in Blender):
 * they walk around the arena, jump, dodge when your crosshair is on them, shoot at you, and shoot crystals for their team.
 * Everything here is screen space 0..1. The sheet rows follow docs/blender/hunt_rig.py.
 */
enum class BotAct(val row: Int, val seconds: Float) {
    Idle(0, 1.2f), Walk(1, 0.6f), Jump(2, 0.7f), Dodge(3, 0.42f), Fire(4, 0.4f), Hit(5, 0.36f), Dead(6, 0.9f)
}

object BotRules {
    const val HP = 60
    const val RESPAWN_SECONDS = 4f
    const val SHOT_DAMAGE = 8
}

class Bot(val id: Int, val sheet: String, val feetY: Float, val height: Float, val name: String) {
    var x = if (id == 0) 0.32f else 0.68f
    var targetX = x
    var act = BotAct.Idle
    var actAt = 0f
    var hp = BotRules.HP
    var respawnAt = -1f
    var facingLeft = false
    private var dodgeFrom = x
    private var dodgeTo = x

    // brain timers
    var nextMove = 1f
    var nextShot = 2f + id * 0.9f
    var nextGrab = 3f + id * 1.7f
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
        // crouch (first 2 frames) then up and down
        val air = ((k - 0.28f) / 0.72f).coerceIn(0f, 1f)
        return sin(air * PI.toFloat()) * 0.13f
    }

    fun dodge(t: Float, dir: Float) {
        dodgeFrom = x
        dodgeTo = (x + dir * 0.16f).coerceIn(0.12f, 0.88f)
        targetX = dodgeTo
        start(BotAct.Dodge, t)
    }

    fun update(t: Float, dt: Float) {
        if (!alive(t)) return
        if (respawnAt >= 0f && t >= respawnAt) {
            respawnAt = -1f
            hp = BotRules.HP
            start(BotAct.Jump, t) // comes back with a jump
        }
        when (act) {
            BotAct.Dodge -> {
                val k = (age(t) / act.seconds).coerceIn(0f, 1f)
                x = dodgeFrom + (dodgeTo - dodgeFrom) * (1f - (1f - k) * (1f - k))
            }
            BotAct.Walk, BotAct.Idle, BotAct.Jump -> {
                val dx = targetX - x
                val step = 0.16f * dt * (if (act == BotAct.Jump) 1.3f else 1f)
                if (abs(dx) > 0.004f) {
                    x += dx.coerceIn(-step, step)
                    facingLeft = dx < 0f
                    if (act == BotAct.Idle) start(BotAct.Walk, t)
                } else if (act == BotAct.Walk) start(BotAct.Idle, t)
            }
            else -> {}
        }
        // one-shot animations return to idle
        if ((act == BotAct.Jump || act == BotAct.Dodge || act == BotAct.Fire || act == BotAct.Hit) && age(t) > act.seconds) {
            start(if (abs(targetX - x) > 0.004f) BotAct.Walk else BotAct.Idle, t)
        }
    }

    fun muzzleX() = x + (if (facingLeft) -0.02f else 0.02f)
    fun muzzleY(t: Float) = feetY - height * 0.52f - lift(t)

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
    /** a bot shot a crystal and takes it for the monsters */
    class Grab(val bot: Int, val crystal: Int) : BotEvent()
}

/** Runs the bots. Only the host (or the solo player) runs it; the guest gets snapshots. */
class BotBrain(seed: Long) {
    private val rng = Random(seed xor 0x6A09E667L)
    val bots = listOf(
        Bot(0, "hunt_titan", 0.76f, 0.37f, "FROSTFANG"),
        Bot(1, "hunt_behemoth", 0.66f, 0.30f, "BEHEMOTH")
    )

    /**
     * @param aims crosshairs of the living players (x, y), used for dodging
     * @param targets indices of the living players that can be shot (0 = host, 1 = guest)
     */
    fun update(t: Float, dt: Float, aims: List<Pair<Float, Float>>, targets: List<Int>, crystals: List<Crystal>, aspect: Float): List<BotEvent> {
        val events = ArrayList<BotEvent>()
        if (t < 0f) return events
        val players = targets.size.coerceAtLeast(1)
        for (b in bots) {
            b.update(t, dt)
            if (!b.alive(t) || b.act == BotAct.Hit || b.act == BotAct.Dead) continue
            val busy = b.act == BotAct.Jump || b.act == BotAct.Dodge || b.act == BotAct.Fire

            // evade: a crosshair on me
            if (t >= b.nextThreatCheck) {
                b.nextThreatCheck = t + 0.3f
                val threatened = aims.any { (ax, ay) -> b.contains(ax, ay, aspect, t) || abs(ax - b.x) < 0.07f }
                if (threatened && !busy && t - b.lastEvade > 1.1f && rng.nextFloat() < 0.42f) {
                    b.lastEvade = t
                    if (rng.nextFloat() < 0.55f) b.dodge(t, if (b.x < 0.5f) 1f else if (b.x > 0.75f) -1f else if (rng.nextBoolean()) 1f else -1f)
                    else b.start(BotAct.Jump, t)
                    continue
                }
            }
            // wander, sometimes jump
            if (t >= b.nextMove && !busy) {
                b.nextMove = t + 0.9f + rng.nextFloat() * 1.4f
                val r = rng.nextFloat()
                when {
                    r < 0.6f -> {
                        // keep the two monsters apart: each prefers its half of the arena
                        val lo = if (b.id == 0) 0.12f else 0.45f
                        b.targetX = lo + rng.nextFloat() * 0.43f
                    }
                    r < 0.8f -> b.start(BotAct.Jump, t)
                    else -> b.targetX = b.x
                }
            }
            // shoot a player
            if (t >= b.nextShot && !busy && targets.isNotEmpty()) {
                b.nextShot = t + (1.8f + rng.nextFloat() * 1.6f) * (if (players > 1) 0.8f else 1f)
                b.start(BotAct.Fire, t)
                val target = targets[rng.nextInt(targets.size)]
                events.add(BotEvent.Shot(b.id, target, rng.nextFloat() < 0.5f))
                continue
            }
            // shoot a crystal for the monsters
            if (t >= b.nextGrab && !busy && crystals.isNotEmpty()) {
                b.nextGrab = t + 3.8f + rng.nextFloat() * 3.2f
                val c = crystals[rng.nextInt(crystals.size)]
                b.start(BotAct.Fire, t)
                events.add(BotEvent.Grab(b.id, c.id))
            }
        }
        return events
    }

    /** a player hit a bot: true if it was knocked out */
    fun hit(id: Int, t: Float, damage: Int): Boolean {
        val b = bots.getOrNull(id) ?: return false
        if (!b.alive(t)) return false
        b.hp -= damage
        if (b.hp <= 0) {
            b.hp = 0
            b.respawnAt = t + BotRules.RESPAWN_SECONDS
            b.start(BotAct.Dead, t)
            return true
        }
        if (b.act != BotAct.Jump && b.act != BotAct.Dodge) b.start(BotAct.Hit, t)
        return false
    }

    /** the bot under the crosshair, if any (the nearer one first) */
    fun botAt(px: Float, py: Float, aspect: Float, t: Float): Bot? =
        bots.sortedByDescending { it.feetY }.firstOrNull { it.contains(px, py, aspect, t) }
}

package com.arsniper.game.hunt

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * CRYSTAL HUNT (דו-קרב 1 נגד 1): המודל, בלי ממשק ובלי רשת. Kotlin טהור.
 *
 * שני השחקנים רואים את אותם קריסטלים: לוח הזמנים נגזר מאותו seed (המארח שולח אותו בתחילת הקרב),
 * כך שכל צד מחשב לבד איפה כל קריסטל נמצא בכל רגע. מי שפוגע ראשון לוקח: המארח מכריע.
 * כל שחקן רואה את היריב כמפלצת בזירה, ויורה גם בה.
 */
enum class CrystalKind(val points: Int, val hits: Int, val key: String) {
    Blue(1, 1, "blue"),
    Purple(2, 1, "purple"),
    Orange(5, 2, "orange"),
    Rainbow(10, 3, "rainbow")
}

/** קריסטל בלוח הזמנים: מופיע ב-at, מרחף lifetime שניות ונעלם אם אף אחד לא לקח אותו */
class Crystal(
    val id: Int,
    val kind: CrystalKind,
    val at: Float,
    val lifetime: Float,
    private val x0: Float,
    private val y0: Float,
    private val ampX: Float,
    private val ampY: Float,
    private val speed: Float,
    private val phase: Float
) {
    /** מיקום במסך (0..1) בזמן t מתחילת הקרב: ריחוף בצורת שמונה איטית סביב נקודת ההופעה */
    fun x(t: Float): Float {
        val a = (t - at) * speed + phase
        return (x0 + ampX * sin(a)).coerceIn(0.08f, 0.92f)
    }

    fun y(t: Float): Float {
        val a = (t - at) * speed + phase
        return (y0 + ampY * sin(2f * a)).coerceIn(0.2f, 0.72f)
    }

    fun alive(t: Float): Boolean = t >= at && t < at + lifetime
}

object HuntRules {
    const val MATCH_SECONDS = 180f
    const val COUNTDOWN_SECONDS = 3f
    const val MAX_HP = 100
    const val RESPAWN_SECONDS = 3f

    /** פגיעה במפלצת של היריב */
    const val HIT_DAMAGE = 10

    /** ניקוד על הבסת היריב */
    const val DEFEAT_POINTS = 3

    /** תגמולים בסיום (מטבעות), לפי הכלכלה שסוכמה: ניצחון מתוגמל יותר, ותמיד יש משהו */
    const val WIN_COINS = 100
    const val LOSE_COINS = 30
    const val DRAW_COINS = 60

    /** רדיוס הפגיעה בקריסטל (חלק מגובה המסך) */
    const val CRYSTAL_RADIUS = 0.06f

    /** לוח הזמנים של הקרב כולו: קריסטל חדש כל ~1.1 שניות, עד 7 בבת אחת */
    fun schedule(seed: Long): List<Crystal> {
        val r = Random(seed)
        val list = ArrayList<Crystal>()
        var t = 1.0f
        var id = 0
        while (t < MATCH_SECONDS - 2f) {
            val roll = r.nextFloat()
            val kind = when {
                roll < 0.5f -> CrystalKind.Blue
                roll < 0.78f -> CrystalKind.Purple
                roll < 0.94f -> CrystalKind.Orange
                else -> CrystalKind.Rainbow
            }
            // נדירים מרחפים מהר יותר וקצר יותר: קשה יותר לתפוס
            val life = when (kind) {
                CrystalKind.Blue -> 7f
                CrystalKind.Purple -> 6.5f
                CrystalKind.Orange -> 5.5f
                CrystalKind.Rainbow -> 4.5f
            }
            val speed = when (kind) {
                CrystalKind.Blue -> 0.6f
                CrystalKind.Purple -> 0.75f
                CrystalKind.Orange -> 0.95f
                CrystalKind.Rainbow -> 1.2f
            } * (0.85f + 0.3f * r.nextFloat())
            list.add(
                Crystal(
                    id = id++, kind = kind, at = t, lifetime = life,
                    x0 = 0.15f + 0.7f * r.nextFloat(),
                    y0 = 0.3f + 0.35f * r.nextFloat(),
                    ampX = 0.05f + 0.1f * r.nextFloat(),
                    ampY = 0.02f + 0.05f * r.nextFloat(),
                    speed = speed,
                    phase = (r.nextFloat() * 2f * PI).toFloat()
                )
            )
            // קצב גבוה יותר בדקה האחרונה
            val gap = if (t > MATCH_SECONDS - 60f) 0.8f else 1.1f
            t += gap * (0.7f + 0.6f * r.nextFloat())
        }
        return list
    }
}

/**
 * The big crystal in the middle of the arena (VS MONSTERS): it spins above the floor circle, takes many hits,
 * and whoever lands the last hit scores it. A few seconds after it breaks a new one appears.
 * The host decides the hits; the guest gets its state in the monsters snapshot.
 */
object CoreRules {
    const val HITS = 12
    const val POINTS = 15
    const val RESPAWN_SECONDS = 8f
    const val FIRST_AT = 2f
    const val X = 0.5f
    const val Y = 0.36f
    /** hit radius, in screen heights */
    const val RADIUS = 0.085f
}

/** מצב הקרב אצל שחקן אחד. "me" = השחקן במכשיר הזה, "op" = היריב */
class HuntState(val seed: Long, val iAmHost: Boolean) {
    val crystals = HuntRules.schedule(seed)

    var myScore = 0
    var opScore = 0
    var myHp = HuntRules.MAX_HP
    var opHp = HuntRules.MAX_HP

    /** זמן (שניות קרב) שבו כל צד חוזר לחיים אחרי הבסה, או -1 */
    var myRespawnAt = -1f
    var opRespawnAt = -1f

    /** קריסטלים שנלקחו: id -> מי לקח (true = אני) */
    val taken = HashMap<Int, Boolean>()

    /** פגיעות שנספרו בקריסטלים שצריכים כמה פגיעות */
    val crystalHits = HashMap<Int, Int>()

    fun visibleCrystals(t: Float): List<Crystal> = crystals.filter { it.alive(t) && it.id !in taken }

    fun crystalAt(t: Float, x: Float, y: Float, aspect: Float): Crystal? {
        var best: Crystal? = null
        var bestD = Float.MAX_VALUE
        for (c in visibleCrystals(t)) {
            val dx = (c.x(t) - x) * aspect
            val dy = c.y(t) - y
            val d = dx * dx + dy * dy
            val r = HuntRules.CRYSTAL_RADIUS * (if (c.kind == CrystalKind.Rainbow) 1.1f else 1f)
            if (d < r * r && d < bestD) { best = c; bestD = d }
        }
        return best
    }

    /** פגיעה שלי בקריסטל: true כשהקריסטל נשבר (מספיק פגיעות) ואפשר לבקש אותו */
    fun hitCrystal(c: Crystal): Boolean {
        val n = (crystalHits[c.id] ?: 0) + 1
        crystalHits[c.id] = n
        return n >= c.kind.hits
    }

    /** קריסטל נלקח (אצל המארח: החלטה, אצל האורח: אישור מהמארח). מחזיר false אם כבר נלקח */
    fun take(id: Int, byMe: Boolean): Boolean {
        if (id in taken) return false
        val c = crystals.getOrNull(id) ?: return false
        taken[id] = byMe
        if (byMe) myScore += c.kind.points else opScore += c.kind.points
        return true
    }

    fun myAlive(t: Float) = myRespawnAt < 0f || t >= myRespawnAt
    fun opAlive(t: Float) = opRespawnAt < 0f || t >= opRespawnAt

    /** פגעתי ביריב. מחזיר true אם זו הבסה */
    fun hitOpponent(t: Float, damage: Int): Boolean {
        if (!opAlive(t)) return false
        if (opRespawnAt >= 0f) { opRespawnAt = -1f; opHp = HuntRules.MAX_HP }
        opHp -= damage
        if (opHp <= 0) {
            opHp = 0
            opRespawnAt = t + HuntRules.RESPAWN_SECONDS
            myScore += HuntRules.DEFEAT_POINTS
            return true
        }
        return false
    }

    /** היריב פגע בי. מחזיר true אם הובסתי */
    fun hitMe(t: Float, damage: Int): Boolean {
        if (!myAlive(t)) return false
        if (myRespawnAt >= 0f) { myRespawnAt = -1f; myHp = HuntRules.MAX_HP }
        myHp -= damage
        if (myHp <= 0) {
            myHp = 0
            myRespawnAt = t + HuntRules.RESPAWN_SECONDS
            opScore += HuntRules.DEFEAT_POINTS
            return true
        }
        return false
    }

    // ---- VS MONSTERS: "my" side is the team of players, "op" is the monsters
    /** the second player of the team (only tracked by the host) */
    var partnerHp = HuntRules.MAX_HP
    var partnerRespawnAt = -1f
    fun partnerAlive(t: Float) = partnerRespawnAt < 0f || t >= partnerRespawnAt

    /** a monster hit the guest (host side). true if knocked out */
    fun hitPartner(t: Float, damage: Int): Boolean {
        if (!partnerAlive(t)) return false
        if (partnerRespawnAt >= 0f) { partnerRespawnAt = -1f; partnerHp = HuntRules.MAX_HP }
        partnerHp -= damage
        if (partnerHp <= 0) {
            partnerHp = 0
            partnerRespawnAt = t + HuntRules.RESPAWN_SECONDS
            opScore += HuntRules.DEFEAT_POINTS
            return true
        }
        return false
    }

    /** a crystal taken by the guest counts for the team */
    fun takeForTeam(id: Int): Boolean {
        if (id in taken) return false
        val c = crystals.getOrNull(id) ?: return false
        taken[id] = true
        myScore += c.kind.points
        return true
    }

    /** a monster was knocked out by the team */
    fun monsterDown() { myScore += HuntRules.DEFEAT_POINTS }

    // ---- the big crystal (VS MONSTERS)
    var coreHp = CoreRules.HITS
    /** the big crystal is up from this time (it appears at the start and comes back after it breaks) */
    var coreBackAt = CoreRules.FIRST_AT
    var coreBrokenAt = -10f
    fun coreAlive(t: Float) = t >= coreBackAt

    fun coreAt(t: Float, x: Float, y: Float, aspect: Float): Boolean {
        if (!coreAlive(t)) return false
        val dx = (x - CoreRules.X) * aspect
        val dy = y - CoreRules.Y
        return dx * dx + dy * dy < CoreRules.RADIUS * CoreRules.RADIUS
    }

    /** host: one hit on the big crystal. true if it broke; the side that broke it scores */
    fun hitCore(t: Float, byTeam: Boolean): Boolean {
        if (!coreAlive(t)) return false
        coreHp -= 1
        if (coreHp > 0) return false
        coreHp = CoreRules.HITS
        coreBrokenAt = t
        coreBackAt = t + CoreRules.RESPAWN_SECONDS
        if (byTeam) myScore += CoreRules.POINTS else opScore += CoreRules.POINTS
        return true
    }

    /** אחרי זמן ההמתנה: חוזרים עם חיים מלאים */
    fun tick(t: Float) {
        if (partnerRespawnAt >= 0f && t >= partnerRespawnAt) { partnerRespawnAt = -1f; partnerHp = HuntRules.MAX_HP }
        if (myRespawnAt >= 0f && t >= myRespawnAt) { myRespawnAt = -1f; myHp = HuntRules.MAX_HP }
        if (opRespawnAt >= 0f && t >= opRespawnAt) { opRespawnAt = -1f; opHp = HuntRules.MAX_HP }
    }
}

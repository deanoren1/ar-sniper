package com.arsniper.ui.game

import com.arsniper.StageTest
import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.ArenaPhase
import com.arsniper.game.engine.EnemyFire
import com.arsniper.game.engine.HitDetector
import com.arsniper.game.engine.Hover
import com.arsniper.game.engine.IceRealm
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.engine.ShotKind
import com.arsniper.game.engine.WeakZones
import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.Vec2
import kotlin.math.hypot
import kotlin.random.Random

/**
 * שחקן אוטומטי לבדיקת שלבים באמולטור (--es stagetest Tundra:3:play). כבוי תמיד במשחק רגיל.
 * מכוון ביד "אנושית": זמן תגובה, מהירות תנועה מוגבלת וסטייה קטנה, ויורה דרך כפתור הירי הרגיל (מחסנית וטעינה).
 * פגיעה בשחקן נספרת אבל לא מסיימת את המשחק, כדי לראות את כל הגלים. הכול נכתב ליומן בשורות SNAPBOT.
 */
object StageBot {
    private const val TAG = "SNAPBOT"
    // robot = כמעט מושלם, human = שחקן רגיל בטלפון, child = ילד
    private val REACTION get() = when (StageTest.skill) { "child" -> 0.65f; "human" -> 0.42f; else -> 0.28f }
    private val SPEED get() = when (StageTest.skill) { "child" -> 0.75f; "human" -> 1.05f; else -> 1.5f }
    private val ERROR get() = when (StageTest.skill) { "child" -> 0.035f; "human" -> 0.022f; else -> 0.012f }
    private val SHOT_GAP get() = if (autoGap > 0f) autoGap else when (StageTest.skill) { "child" -> 0.45f; "human" -> 0.32f; else -> 0.24f }

    /** נשק אוטומטי: מחזיקים את הכפתור, וזה הקצב שלו */
    var autoGap = 0f

    /** לבבות כאילו: הרובוט לא נפסל באמת, אבל רושמים מתי שחקן היה נפסל (DEATH) וממשיכים כאילו חזר לחיים */
    var hearts = ArenaDirector.MAX_HEARTS
        private set
    private var deaths = 0
    private var firstDeath = 0
    var healEvery = 1

    /** לב שחזר מיכולת הריפוי */
    fun heal() { hearts = (hearts + 1).coerceAtMost(ArenaDirector.MAX_HEARTS) }

    /** מפלצת שעל המסך כל כך הרבה זמן ואי אפשר לפגוע בה באף נקודה = תקועה */
    private const val STUCK_SECONDS = 25f

    private var clock = 0f
    private var frames = 0
    private var phase: ArenaPhase? = null
    private var wave = -1
    private var waveStart = 0f
    private var waveShots = 0
    private var waveHurt = 0
    private var totalHurt = 0
    private var targetKey = ""
    private var targetSince = 0f
    private var lastShot = 0f
    private var error = Vec2(0f, 0f)
    private val unhittable = HashMap<Int, Float>()
    private val reported = HashSet<Int>()
    private var idle = 0f
    private var realmStage: IceRealm.Stage? = null
    private var ended = false

    /** בצעד האחרון הוא החליט לירות (אחרי שהכוונת זזה) */
    var wantFire = false
        private set

    private fun log(text: String) { android.util.Log.i(TAG, "${StageTest.world}:${StageTest.stage} t=${"%.0f".format(clock)} $text") }

    fun reset() {
        clock = 0f; frames = 0; phase = null; wave = -1; waveShots = 0; waveHurt = 0; totalHurt = 0; ended = false
        unhittable.clear(); reported.clear(); realmStage = null; idle = 0f; lastShot = 0f
        hearts = ArenaDirector.MAX_HEARTS; deaths = 0; firstDeath = 0
    }

    private var firstSeen = -1f
    private var emptyNow = 0f
    private var emptyMax = 0f

    /** כמה זמן מסך הניצחון מוצג (כדי שיצולם) לפני שממשיכים */
    var wonFor = 0f

    /** בדיקת עולם אישי: אחרי הניצחון בגל 5 ממשיכים לאינסופי עד גל 10 */
    fun goesOn(director: ArenaDirector): Boolean = com.arsniper.StageTest.own && director.waveIndex < 9

    /** קליע פגע בשחקן (נקרא במקום הורדת לב) */
    fun hurt() { waveHurt++; totalHurt++; log("HURT wave=${wave + 1} total=$totalHurt")
        if (--hearts <= 0) { deaths++; if (firstDeath == 0) firstDeath = wave + 1; log("DEATH wave=${wave + 1} deaths=$deaths"); hearts = 2 }
    }

    /** הנקודה הכי קרובה למרכז הגוף שירייה בה באמת פוגעת, או null */
    fun openPoint(e: Enemy, aspect: Float, scene: SceneContext?): Vec2? {
        if (Hover.isBalloonMonster(e)) {
            ZoneRegistry.snapshot().firstOrNull { it.enemy.id == e.id && it.zone.id == WeakZones.BALLOONS.id }?.let { return it.anchor }
        }
        var best: Vec2? = null
        var bestD = Float.MAX_VALUE
        for (i in -3..3) for (j in -3..3) {
            val p = Vec2(e.position.x + i * 0.27f * e.radius / aspect, e.position.y + j * 0.27f * e.radius)
            if (p.x !in 0f..1f || p.y !in 0f..1f) continue
            val d = hypot(i.toFloat(), j.toFloat())
            if (d >= bestD) continue
            if (BodyRegistry.contains(e.id, p, aspect) == false || !HitDetector.isHit(p, e, aspect, scene)) continue
            best = p; bestD = d
        }
        return best
    }

    /** צעד אחד. מחזיר את הכוונת החדשה; wantFire = לוחץ עכשיו על הירי */
    fun step(
        dt: Float, now: Double, crosshair: Vec2, aspect: Float, viewAspect: Float, scene: SceneContext?,
        enemies: List<Enemy>, fire: EnemyFire, director: ArenaDirector, realm: IceRealm
    ): Vec2 {
        clock += dt; frames++; wantFire = false
        if (director.phase != phase) {
            if (director.phase == ArenaPhase.Fighting) {
                wave = director.waveIndex; waveStart = clock; waveShots = 0; waveHurt = 0; unhittable.clear(); firstSeen = -1f; emptyNow = 0f; emptyMax = 0f
                log("WAVE ${wave + 1}/${director.waveCount} start monsters=${director.totalInWave}" + (if (director.isBossWave) " BOSS" else "") + (if (director.isWindowWave) " WINDOWS" else ""))
            } else if (phase == ArenaPhase.Fighting) {
                log("WAVE ${wave + 1} done seconds=${"%.0f".format(clock - waveStart)} shots=$waveShots hurt=$waveHurt firstSeen=${"%.1f".format(firstSeen)} emptyMax=${"%.1f".format(emptyMax)} fps=${"%.0f".format(frames / clock)} hearts=$hearts mem=${android.os.Debug.getNativeHeapAllocatedSize() / 1048576 + (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1048576}MB")
                if ((wave + 1) % healEvery == 0) heal()
            }
            phase = director.phase
            if (phase == ArenaPhase.Won && goesOn(director)) log("KEEP GOING after wave ${director.waveIndex + 1}")
            else if (!ended && (phase == ArenaPhase.Won || phase == ArenaPhase.Lost)) {
                ended = true
                log("END $phase hurtTotal=$totalHurt deaths=$deaths firstDeath=$firstDeath seconds=${"%.0f".format(clock)} opts=${StageTest.weapon}:${StageTest.opts}")
            }
        }
        if (phase != ArenaPhase.Fighting && !realm.active) return crosshair
        // כמה זמן אין על המסך אף מפלצת שאפשר לפגוע בה
        if (enemies.any { it.isAlive && openPoint(it, aspect, scene) != null }) { if (firstSeen < 0f) firstSeen = clock - waveStart; emptyNow = 0f }
        else { emptyNow += dt; emptyMax = maxOf(emptyMax, emptyNow) }

        var key = ""
        var aim: Vec2? = null
        var ratio = aspect
        if (realm.active) {
            if (realm.stage != realmStage) { realmStage = realm.stage; log("BOSS ${realm.stage} hp=${realm.totalHp}") }
            ratio = viewAspect
            if (realm.targetsActive) {
                key = "block${realm.attacksSeen}:${realm.targetIndex}"
                aim = Vec2(realm.targets[realm.targetIndex * 2], realm.targets[realm.targetIndex * 2 + 1])
            } else if (realm.vulnerable) {
                val z = realm.zonesOnScreen(viewAspect, FloatArray(IceRealm.Zone.entries.size * 3))
                val d = realm.diamonds.filter { it.alive }.maxByOrNull { it.hp }
                if (z != null && d != null) { key = "gem${d.zone.index}"; aim = Vec2(z[d.zone.index * 3], z[d.zone.index * 3 + 1]) }
            }
        } else {
            val shown = Hover.lifted(enemies, now)
            // קליע שכבר באמצע הדרך: קודם עוצרים אותו
            val shot = fire.shots.filter { it.launched(fire.time) && it.kind != ShotKind.Burst && !it.harmless && it.progressAt(fire.time) in 0.4f..0.92f }
                .maxByOrNull { it.progressAt(fire.time) }
            if (shot != null) { key = "shot${shot.id}"; aim = shot.posAt(fire.time) }
            val telegraphing = fire.telegraphViews.map { it.enemyId }.toSet()
            val open = HashMap<Enemy, Vec2>()
            for (e in shown) {
                if (!e.isAlive) continue
                val p = openPoint(e, aspect, scene)
                if (p != null) { open[e] = p; unhittable.remove(e.id) } else {
                    val t = (unhittable[e.id] ?: 0f) + dt
                    unhittable[e.id] = t
                    if (t > STUCK_SECONDS && reported.add(e.id)) {
                        log("STUCK ${e.kind}/${e.state} id=${e.id} x=%.2f y=%.2f r=%.2f exp=%.1f spot=${e.spot?.id}".format(e.position.x, e.position.y, e.radius, e.exposure))
                    }
                }
            }
            if (aim == null) {
                val pick = open.entries.minByOrNull { (e, p) ->
                    hypot((p.x - crosshair.x) * aspect, p.y - crosshair.y) - (if (e.id in telegraphing) 0.6f else 0f) - (if ("m${e.id}" == targetKey) 0.25f else 0f)
                }
                if (pick != null) { key = "m${pick.key.id}"; aim = pick.value }
            }
            idle = if (open.isEmpty() && shot == null) idle + dt else 0f
            if (idle > STUCK_SECONDS) {
                log("EMPTY nobody to shoot for ${idle.toInt()}s left=${director.leftInWave} alive=${enemies.count { it.isAlive }} " +
                    enemies.filter { it.isAlive }.joinToString(" ") { "${it.kind}/${it.state}@%.2f,%.2f".format(it.position.x, it.position.y) })
                idle = 0f
            }
        }
        val goal = aim ?: return crosshair
        if (key != targetKey) {
            targetKey = key; targetSince = clock
            error = Vec2((Random.nextFloat() - 0.5f) * 2f * ERROR / ratio, (Random.nextFloat() - 0.5f) * 2f * ERROR)
        }
        if (clock - targetSince < REACTION) return crosshair
        val gx = goal.x + error.x
        val gy = goal.y + error.y
        val dx = (gx - crosshair.x) * ratio
        val dy = gy - crosshair.y
        val dist = hypot(dx, dy)
        val reach = SPEED * dt
        val next = if (dist <= reach) Vec2(gx.coerceIn(0f, 1f), gy.coerceIn(0f, 1f))
        else Vec2(crosshair.x + (gx - crosshair.x) * reach / dist, crosshair.y + dy * reach / dist)
        if (dist <= reach + 0.015f && clock - lastShot >= SHOT_GAP) {
            lastShot = clock; waveShots++
            // כל ירייה עם סטייה משלה: אחרת מול מפלצת קטנה הוא פספס לנצח באותו מקום
            error = Vec2((Random.nextFloat() - 0.5f) * 2f * ERROR / ratio, (Random.nextFloat() - 0.5f) * 2f * ERROR)
            wantFire = true
        }
        return next
    }
}

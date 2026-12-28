package com.arsniper.ui.game

import android.content.Context
import com.arsniper.StageTest
import com.arsniper.game.engine.ArenaDirector
import com.arsniper.game.engine.Hover
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.EnemyState
import com.arsniper.game.model.Vec2
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/**
 * העיניים של השחקן האוטומטי: בכל פריים משווה בין מה שהמשחק חושב שיש על המסך לבין מה שצויר באמת (BodyRegistry).
 * כל בעיה נכתבת ליומן פעם אחת לכל מפלצת (שורת GFX) ומצולמת. עובד רק ב-stagetest play.
 * INVISIBLE = מפלצת פעילה בחוץ שלא מצוירת. SIZE = זעירה או ענקית. POP = הגודל קפץ בין שני פריימים.
 * JUMP = הציור קפץ בלי שהמפלצת זזה. AMBUSH = עומדת לירות, אבל אין אף נקודה שרואים ואפשר לפגוע בה.
 */
object BotGfx {
    private const val INVISIBLE_SECONDS = 0.7f
    private const val AMBUSH_SECONDS = 1.2f
    private const val MIN_HEIGHT = 0.05f
    private const val MAX_HEIGHT = 0.85f
    private const val POP = 1.6f
    private const val JUMP_RADII = 0.9f

    private class Seen(val pos: Vec2, val radius: Float, val cx: Float, val cy: Float, val h: Float)

    private val last = HashMap<Int, Seen>()
    private val missing = HashMap<Int, Float>()
    private val ambush = HashMap<Int, Float>()
    private val reported = HashSet<String>()

    fun reset() { last.clear(); missing.clear(); ambush.clear(); reported.clear() }

    private fun report(context: Context, kind: String, e: Enemy, wave: Int, more: String) {
        if (!reported.add("$kind${e.id}")) return
        android.util.Log.i("SNAPBOT", "${StageTest.world}:${StageTest.stage} GFX $kind wave=${wave + 1} ${e.kind}/${e.state} row=${e.id % 5} x=%.2f y=%.2f r=%.3f spot=${e.spot?.id} $more".format(e.position.x, e.position.y, e.radius))
        BotCamera.wide(context, "Gfx$kind", quick = true)
    }

    fun step(context: Context, dt: Float, enemies: List<Enemy>, scene: SceneContext?, aspect: Float, telegraphing: Set<Int>, wave: Int, toScreen: (Vec2) -> Vec2) {
        val alive = HashSet<Int>()
        for (e in enemies) {
            if (!e.isAlive || e.id == ArenaDirector.BOSS_ID) continue
            alive.add(e.id)
            val out = if (e.kind == EnemyKind.Open) !(e.spot != null && e.state == EnemyState.Idle) else e.exposure >= 0.9f
            val at = toScreen(e.position)
            val onScreen = at.x in 0.05f..0.95f && at.y in 0.05f..0.95f
            val rect = BodyRegistry.rectOf(e.id)
            if (!out || !onScreen) { missing.remove(e.id); ambush.remove(e.id); last.remove(e.id); continue }
            if (rect == null) {
                val t = (missing[e.id] ?: 0f) + dt
                missing[e.id] = t
                if (t > INVISIBLE_SECONDS) report(context, "INVISIBLE", e, wave, "seconds=%.1f".format(t))
                last.remove(e.id)
                continue
            }
            missing.remove(e.id)
            val h = rect[3]
            if (h < MIN_HEIGHT || h > MAX_HEIGHT) report(context, "SIZE", e, wave, "height=%.2f".format(h))
            val now = Seen(e.position, e.radius, rect[0] + rect[2] / 2f, rect[1] + h / 2f, h)
            val before = last[e.id]
            last[e.id] = now
            // קפיצה מהצד, ריחוף ומפלצת שנפלה: תנועה שמתוכננת בציור עצמו
            if (before != null && e.leap <= 0f && !Hover.isBalloonMonster(e) && !Hover.isFlyer(e)) {
                val moved = hypot((now.pos.x - before.pos.x) * aspect, now.pos.y - before.pos.y)
                val drawn = hypot((now.cx - before.cx) * aspect, now.cy - before.cy)
                if (moved < e.radius) {
                    val grow = max(now.h / before.h, before.h / now.h) / max(now.radius / before.radius, before.radius / now.radius)
                    if (grow > POP) report(context, "POP", e, wave, "from=%.2f to=%.2f".format(before.h, now.h))
                    if (abs(drawn - moved) > JUMP_RADII * e.radius) report(context, "JUMP", e, wave, "drawn=%.2f moved=%.2f".format(drawn, moved))
                }
            }
            if (e.id in telegraphing && StageBot.openPoint(e, aspect, scene) == null) {
                val t = (ambush[e.id] ?: 0f) + dt
                ambush[e.id] = t
                if (t > AMBUSH_SECONDS) report(context, "AMBUSH", e, wave, "seconds=%.1f".format(t))
            } else ambush.remove(e.id)
        }
        last.keys.retainAll(alive); missing.keys.retainAll(alive); ambush.keys.retainAll(alive)
    }
}

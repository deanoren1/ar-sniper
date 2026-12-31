package com.arsniper.ui.game

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.arsniper.R
import com.arsniper.game.engine.AbilityRun
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun art(kind: AbilityRun.Kind): Int = when (kind) {
    AbilityRun.Kind.Shock -> R.drawable.arm_w_ab_shock
    AbilityRun.Kind.Shield -> R.drawable.arm_w_ab_shield
    AbilityRun.Kind.Bomb -> R.drawable.arm_w_ab_bomb
    AbilityRun.Kind.Turret -> R.drawable.arm_w_ab_turret
    AbilityRun.Kind.Freeze -> R.drawable.arm_w_ab_freeze
    AbilityRun.Kind.Heal -> R.drawable.arm_w_ab_heal
    AbilityRun.Kind.TimeSlow -> R.drawable.arm_w_ab_timeslow
}

private fun glow(kind: AbilityRun.Kind): Color = when (kind) {
    AbilityRun.Kind.Shock -> Color(0xFF35B8FF)
    AbilityRun.Kind.Shield -> Color(0xFF2FD8FF)
    AbilityRun.Kind.Bomb -> Color(0xFFFF9A2E)
    AbilityRun.Kind.Turret -> Color(0xFFFFC23A)
    AbilityRun.Kind.Freeze -> Color(0xFF8FE9FF)
    AbilityRun.Kind.Heal -> Color(0xFF58F06A)
    AbilityRun.Kind.TimeSlow -> Color(0xFF9A6BFF)
}

/** ציורי האפקטים (צוירו ב-ChatGPT לפי ההדמיה של דין). נטענים ברקע בתחילת הקרב, כדי שהפעלה ראשונה לא תתקע את המשחק */
object AbilityArt {
    @Volatile var shield: ImageBitmap? = null; private set
    @Volatile var boom: ImageBitmap? = null; private set
    @Volatile var turret: ImageBitmap? = null; private set
    @Volatile var ice: ImageBitmap? = null; private set
    @Volatile var healRing: ImageBitmap? = null; private set
    @Volatile var plus: ImageBitmap? = null; private set
    @Volatile var dial: ImageBitmap? = null; private set
    @Volatile var shockRing: ImageBitmap? = null; private set

    fun load(context: Context, kinds: List<AbilityRun.Kind>) {
        fun get(id: Int): ImageBitmap? = try {
            BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false })?.asImageBitmap()
        } catch (_: Throwable) { null }
        for (k in kinds) when (k) {
            AbilityRun.Kind.Shock -> if (shockRing == null) shockRing = get(R.drawable.abil_shock_ring)
            AbilityRun.Kind.Shield -> if (shield == null) shield = get(R.drawable.abil_shield)
            AbilityRun.Kind.Bomb -> if (boom == null) boom = get(R.drawable.abil_boom)
            AbilityRun.Kind.Turret -> if (turret == null) turret = get(R.drawable.abil_turret)
            AbilityRun.Kind.Freeze -> if (ice == null) ice = get(R.drawable.abil_ice)
            AbilityRun.Kind.Heal -> { if (healRing == null) healRing = get(R.drawable.abil_heal_ring); if (plus == null) plus = get(R.drawable.abil_plus) }
            AbilityRun.Kind.TimeSlow -> if (dial == null) dial = get(R.drawable.abil_time_dial)
        }
    }

    /** בסוף הקרב: הזיכרון חוזר */
    fun clear() { shield = null; boom = null; turret = null; ice = null; healRing = null; plus = null; dial = null; shockRing = null }
}

private val gray = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.1f) })

/** יחס הכפתור המצויר (רוחב כולל החצים חלקי גובה) */
private const val RING_ASPECT = 460f / 417f
private const val SEGMENTS = 24

/**
 * כפתור היכולות: טבעת של 24 מקטעים שנדלקים בזמן הטעינה, הציור של היכולת באמצע, וחצים להחלפה.
 * fraction = כמה טעון (או כמה נשאר, כשהיכולת פועלת).
 */
@Composable
fun AbilityButton(
    kind: AbilityRun.Kind, fraction: Float, ready: Boolean, active: Boolean, enabled: Boolean,
    width: Dp, nowNanos: Long, switchedAt: Long, onClick: () -> Unit, onSwitch: (Int) -> Unit, modifier: Modifier = Modifier
) {
    val lit = ImageBitmap.imageResource(R.drawable.abil_ring)
    val off = ImageBitmap.imageResource(R.drawable.abil_ring_off)
    val color = glow(kind)
    val quiet = remember { MutableInteractionSource() }
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(width, width / RING_ASPECT)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val pulse = if (ready) 0.5f + 0.5f * sin(nowNanos / 1e9f * 6f) else 0f
            if (ready || active) {
                val r = size.height * (0.62f + 0.05f * pulse)
                drawCircle(Brush.radialGradient(0.55f to color.copy(alpha = 0.55f + 0.3f * pulse), 1f to Color.Transparent, center = c, radius = r), r, c)
            }
            val dst = IntSize(size.width.toInt(), size.height.toInt())
            drawImage(off, dstSize = dst, alpha = 0.96f)
            // מקטעים שלמים בלבד, כמו מד תחמושת. המקטע הבא מתחיל להידלק בהדרגה
            val on = if (ready) SEGMENTS.toFloat() else fraction.coerceIn(0f, 1f) * SEGMENTS
            val whole = on.toInt()
            fun wedge(from: Int, count: Int): Path = Path().apply {
                val box = Rect(c.x - size.width, c.y - size.width, c.x + size.width, c.y + size.width)
                moveTo(c.x, c.y)
                arcTo(box, -90f + from * 360f / SEGMENTS, (count * 360f / SEGMENTS).coerceAtMost(359.9f), false)
                close()
            }
            if (whole >= SEGMENTS) drawImage(lit, dstSize = dst) else {
                if (whole > 0) clipPath(wedge(0, whole)) { drawImage(lit, dstSize = dst) }
                val next = on - whole
                if (next > 0.02f) clipPath(wedge(whole, 1)) { drawImage(lit, dstSize = dst, alpha = next * 0.8f) }
            }
        }
        // האייקון: קופץ קצת בהחלפה, אפור בזמן הטעינה
        val since = (nowNanos - switchedAt) / 1e9f
        val pop = if (since in 0f..0.25f) 1f + 0.22f * sin(since / 0.25f * Math.PI.toFloat()) else if (ready) 1f + 0.03f * sin(nowNanos / 1e9f * 6f) else 1f
        Image(
            painterResource(art(kind)), null,
            Modifier.size(width * 0.4f).graphicsLayer { scaleX = pop; scaleY = pop },
            contentScale = ContentScale.Fit, alpha = if (ready || active) 1f else 0.62f, colorFilter = if (ready || active) null else gray
        )
        // שלושה אזורי לחיצה: האמצע מפעיל, והצדדים מחליפים (רחבים יותר מהחץ המצויר, כדי שקל לפגוע)
        Box(Modifier.fillMaxHeight().size(width * 0.6f, width).align(Alignment.Center).clickable(quiet, null, enabled = enabled && ready, onClick = onClick))
        for (side in listOf(-1, 1)) Box(
            Modifier.align(if (side < 0) Alignment.CenterStart else Alignment.CenterEnd)
                .size(width * 0.3f, width * 0.62f)
                .graphicsLayer { translationX = side * width.toPx() * 0.1f }
                .clickable(remember { MutableInteractionSource() }, null) { onSwitch(side) }
        )
    }
}

/** לאן הצריח מכוון ומתי ירה, בעולם (0..1). הזווית מתקדמת בציור: 0 שמאלה, 90 אל תוך השלב, 180 ימינה */
class TurretTracer {
    var x = 0f; var y = 0f; var at = 0L
    /** where it stands in the world, and how tall it is there (part of the world height): it lands once and does not follow the camera */
    var place = com.arsniper.game.model.Vec2(0.36f, 0.86f); var tall = 0.25f
    var aimX = 0f; var aimY = 0f; var aimed = false; var aimedAt = 0L; var lookedAt = 0L
    var shots = 0
    internal var angle = 120f
    internal var drawnAt = 0L
}

/**
 * הגיליון abil_turret (docs/tools/build_abilities.py): שלושה טורים ושתי שורות. ארבעה מצבי ראש (0, 30, 60, 90 מעלות שמאלה, במבט מאחור),
 * רגליים והבזק. כל המידות בפיקסלים של הציור המקורי, ביחס לציר הסיבוב
 */
private object TurretSprite {
    const val CELL_W = 600f; const val CELL_H = 480f
    const val PIVOT_X = 300f; const val HEAD_Y = 350f; const val LEGS_Y = 120f; const val FLASH_Y = 240f
    const val FEET = 262f
    const val TALL = 530f
    /** כמה הקנים עולים על המסך בכל מצב ראש */
    val rise = floatArrayOf(90f, 51f, 24f, 0f)
    val left = arrayOf(Offset(-68f, -265f), Offset(-175f, -235f), Offset(-241f, -215f), Offset(-265f, -140f))
    val right = arrayOf(Offset(68f, -265f), Offset(-32f, -260f), Offset(-111f, -250f), Offset(-265f, -140f))
    /** מרכז הגוף: סביבו הראש נוטה */
    val body = Offset(0f, -120f)
}

private fun easeOut(t: Float) = 1f - (1f - t) * (1f - t) * (1f - t)

/** גודל שקופץ מעט מעבר ליעד וחוזר (כניסה של אפקט) */
private fun pop(t: Float): Float {
    val x = t.coerceIn(0f, 1f) - 1f
    // אף פעם לא אפס: צבע עגול ברדיוס 0 מפיל את המשחק
    return max(0.02f, 1f + 2.4f * x * x * x + 1.4f * x * x)
}

/** טבעת שצוירה מלמעלה, מונחת על הרצפה: מסתובבת ואז נמעכת לגובה */
private fun DrawScope.floorDisc(image: ImageBitmap, center: Offset, width: Float, squash: Float, turn: Float, alpha: Float) {
    if (alpha <= 0.01f || width < 2f) return
    val w = width.toInt()
    withTransform({
        translate(center.x, center.y)
        scale(1f, squash, Offset.Zero)
        rotate(turn, Offset.Zero)
    }) { drawImage(image, dstOffset = IntOffset(-w / 2, -w / 2), dstSize = IntSize(w, w), alpha = alpha.coerceIn(0f, 1f)) }
}

/** שעון ההאטה על הרצפה: בתוך העולם, מתחת למפלצות */
@Composable
fun AbilityFloorLayer(slow: AbilityRun?, nowNanos: Long, modifier: Modifier = Modifier) {
    val dial = AbilityArt.dial
    if (slow == null || !slow.active || dial == null) return
    Canvas(modifier.fillMaxSize()) {
        val fade = (slow.left / 0.5f).coerceAtMost(1f)
        val grow = pop(slow.sinceUse / 0.45f)
        val at = Offset(size.width * 0.5f, size.height * 0.72f)
        floorDisc(dial, at, size.width * 0.58f * grow, 0.3f, nowNanos / 1e9f * 14f, 0.7f * fade)
        floorDisc(dial, at, size.width * 0.3f * grow, 0.3f, -nowNanos / 1e9f * 26f, 0.25f * fade)
        // קשתות זמן שעולות מהשעון
        for (k in 0..2) {
            val t = ((nowNanos / 1e9f * 0.35f + k / 3f) % 1f)
            floorDisc(dial, at.copy(y = at.y - size.height * 0.4f * t), size.width * (0.58f - 0.06f * t) * grow, 0.3f, nowNanos / 1e9f * 14f, 0.34f * (1f - t) * fade)
        }
    }
}

/** פיצוץ של הפצצה: ציור של 9 שלבים, הנקודה שעל הרצפה קבועה */
class AbilityBoom(val x: Float, val feetY: Float, val height: Float, val bornNanos: Long)

private const val BOOM_SECONDS = 1.15f

/** מתי מתחיל כל אחד מ-9 הציורים (שניות). הפיצוץ המלא עם הקרניים והסלעים (4 ו-5) נשאר הכי הרבה זמן: הוא התמונה של דין */
private val BOOM_AT = floatArrayOf(0f, 0.04f, 0.08f, 0.13f, 0.36f, 0.6f, 0.72f, 0.86f, 1f)

@Composable
fun AbilityBoomLayer(booms: List<AbilityBoom>, nowNanos: Long, modifier: Modifier = Modifier) {
    val sheet = AbilityArt.boom
    if (sheet == null || booms.none { nowNanos - it.bornNanos in 0L..1_200_000_000L }) return
    Canvas(modifier.fillMaxSize()) {
        val cell = sheet.width / 3
        for (b in booms) {
            val t = (nowNanos - b.bornNanos) / 1e9f / BOOM_SECONDS
            if (t !in 0f..1f) continue
            val s = t * BOOM_SECONDS
            val i = BOOM_AT.indexOfLast { s >= it }.coerceIn(0, 8)
            // בזמן שהפיצוץ המלא עומד הוא ממשיך לגדול לאט, כדי שלא ייראה קפוא
            val side = b.height * size.height * 1.55f * (1f + 0.1f * ((s - 0.13f) / 0.47f).coerceIn(0f, 1f))
            // הנקודה על הרצפה בכל שורה של הגיליון (נמדד מהציור)
            val ground = GROUND[i / 3]
            fun frame(n: Int, a: Float) {
                drawImage(
                    sheet, srcOffset = IntOffset(n % 3 * cell, n / 3 * cell), srcSize = IntSize(cell, cell),
                    dstOffset = IntOffset((b.x * size.width - side * CENTER[n % 3]).toInt(), (b.feetY * size.height - side * GROUND[n / 3]).toInt()),
                    dstSize = IntSize(side.toInt(), side.toInt()), alpha = a.coerceIn(0f, 1f)
                )
            }
            frame(i, if (i == 8) 1f - (s - BOOM_AT[8]) / (BOOM_SECONDS - BOOM_AT[8]) else 1f)
            if (t < 0.25f) {
                val r = side * 0.9f * (0.4f + t * 2.4f)
                val c = Offset(b.x * size.width, b.feetY * size.height - side * 0.12f * ground)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE9A8).copy(alpha = 0.75f * (1f - t * 4f)), Color.Transparent), c, r), r, c)
            }
        }
    }
}

private val GROUND = floatArrayOf(0.615f, 0.625f, 0.65f)
private val CENTER = floatArrayOf(0.51f, 0.505f, 0.5f)

/** מה שרואים על המסך מעל הזירה ומאחורי הרובה: כיפת המגן, הצריח, טבעת הריפוי, גל השוק ומסגרת האור */
@Composable
fun AbilityEffect(
    runs: List<AbilityRun>, tracer: TurretTracer, blockedAt: Long, shockStart: Long, nowNanos: Long, camera: com.arsniper.game.model.GameCamera, modifier: Modifier = Modifier
) {
    val shock = (nowNanos - shockStart) / 1e9f
    val shocking = shockStart != 0L && shock in 0f..1.1f
    if (!shocking && runs.none { it.active || it.sinceUse < HEAL_SECONDS }) return
    Canvas(modifier.fillMaxSize()) {
        val time = nowNanos / 1e9f
        for (run in runs) {
            val fade = (run.left / 0.5f).coerceIn(0f, 1f) * (run.sinceUse / 0.15f).coerceIn(0f, 1f)
            when (run.kind) {
                AbilityRun.Kind.Shield -> if (run.active) AbilityArt.shield?.let { drawShield(it, run, fade, time, (nowNanos - blockedAt) / 1e9f) }
                AbilityRun.Kind.Freeze -> if (run.active) edgeLight(glow(run.kind), 0.5f * fade)
                AbilityRun.Kind.TimeSlow -> if (run.active) edgeLight(glow(run.kind), 0.42f * fade)
                AbilityRun.Kind.Turret -> if (run.active) AbilityArt.turret?.let { drawTurret(it, run, tracer, nowNanos, camera) }
                AbilityRun.Kind.Heal -> if (run.sinceUse < HEAL_SECONDS) drawHeal(run.sinceUse, time)
                else -> {}
            }
        }
        if (shocking) drawShock(shock)
    }
}

private const val HEAL_SECONDS = 1.8f

private fun DrawScope.edgeLight(color: Color, strength: Float) = drawRect(
    Brush.radialGradient(
        0f to Color.Transparent, 0.6f to Color.Transparent, 1f to color.copy(alpha = strength.coerceIn(0f, 1f)),
        center = Offset(size.width / 2f, size.height / 2f), radius = size.width * 0.62f
    )
)

private fun DrawScope.drawShield(image: ImageBitmap, run: AbilityRun, fade: Float, time: Float, sinceBlock: Float) {
    val grow = pop(run.sinceUse / 0.4f)
    val hit = if (sinceBlock in 0f..0.45f) 1f - sinceBlock / 0.45f else 0f
    val h = size.height * 0.86f * grow * (1f + 0.015f * sin(time * 3f) + 0.03f * hit)
    val w = h * image.width / image.height
    val left = size.width * 0.5f - w / 2f
    val top = size.height * 1.0f - h
    // לפני הסוף הכיפה מהבהבת, כדי לדעת שהיא נגמרת
    val warn = if (run.left < 1.2f) 0.65f + 0.35f * cos(run.left * 22f) else 1f
    val alpha = ((0.62f + 0.06f * sin(time * 5f)) * warn + 0.38f * hit) * fade
    val at = IntOffset(left.toInt(), top.toInt())
    val dst = IntSize(w.toInt(), h.toInt())
    drawImage(image, dstOffset = at, dstSize = dst, alpha = alpha.coerceIn(0f, 1f))
    if (hit > 0f) drawImage(image, dstOffset = at, dstSize = dst, alpha = hit * 0.8f, blendMode = androidx.compose.ui.graphics.BlendMode.Plus)
}

private fun DrawScope.drawTurret(sheet: ImageBitmap, run: AbilityRun, tracer: TurretTracer, nowNanos: Long, camera: com.arsniper.game.model.GameCamera) {
    // it stands on the floor of the arena: the camera passes by it, like by everything else in the photo
    fun onScreen(x: Float, y: Float) = camera.worldToScreen(com.arsniper.game.model.Vec2(x, y)).let { Offset(it.x * size.width, it.y * size.height) }
    val k = size.height * camera.zoom * tracer.tall / TurretSprite.TALL
    val stand = onScreen(tracer.place.x, tracer.place.y)
    val cx = stand.x
    val feet = stand.y
    // נוחת מלמעלה עם קפיצה קטנה, ובסוף מתקפל לרצפה
    val enter = (run.sinceUse / 0.45f).coerceIn(0f, 1f)
    val drop = if (enter < 0.62f) (1f - (enter / 0.62f) * (enter / 0.62f)) * feet.coerceAtLeast(size.height * 0.4f) else abs(sin((enter - 0.62f) / 0.38f * Math.PI.toFloat())) * size.height * 0.03f
    val leave = (run.left / 0.35f).coerceIn(0f, 1f)
    val base = Offset(cx, feet - drop)
    val pivot = Offset(cx, base.y - TurretSprite.FEET * k * leave)
    val dt = ((nowNanos - tracer.drawnAt) / 1e9f).coerceIn(0f, 0.1f)
    tracer.drawnAt = nowNanos
    // הראש מסתובב אל המטרה; כשאין מטרה הוא סורק לאט מצד לצד
    val center = pivot + TurretSprite.body * k
    val seen = tracer.aimed && nowNanos - tracer.aimedAt < 900_000_000L
    val want = if (seen) {
        val d = onScreen(tracer.aimX, tracer.aimY) - center
        Math.toDegrees(kotlin.math.atan2(-d.y.toDouble(), -d.x.toDouble())).toFloat().let { if (it < -90f) it + 360f else it }.coerceIn(-8f, 188f)
    } else 105f + 35f * sin(run.sinceUse * 1.7f)
    tracer.angle += (want - tracer.angle) * (1f - kotlin.math.exp(-dt * if (seen) 16f else 5f))
    val flip = tracer.angle > 90f
    val rise = if (flip) 180f - tracer.angle else tracer.angle
    val pose = when { rise > 70f -> 0; rise > 37f -> 1; rise > 12f -> 2; else -> 3 }
    val tilt = (rise - TurretSprite.rise[pose]).coerceIn(-14f, 14f)

    val since = if (tracer.at == 0L) 99f else (nowNanos - tracer.at) / 1e9f
    val live = enter >= 1f && since >= 0f
    val kick = if (live && since < 0.16f) (1f - since / 0.16f).let { it * it } else 0f
    val side = if (flip) -1f else 1f
    val rad = Math.toRadians(rise.toDouble())
    val recoil = Offset(cos(rad).toFloat() * side, sin(rad).toFloat()) * (26f * k * kick)

    // צל
    val w = 210f * k
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.5f * leave * enter), Color.Transparent), Offset(cx, feet - 14f * k), w),
        topLeft = Offset(cx - w, feet - 60f * k), size = androidx.compose.ui.geometry.Size(w * 2f, 92f * k)
    )
    fun sprite(col: Int, row: Int, at: Offset, pivotY: Float, scale: Float, alpha: Float = 1f) {
        val sw = sheet.width / 3; val sh = sheet.height / 2
        drawImage(
            sheet, srcOffset = IntOffset(col * sw, row * sh), srcSize = IntSize(sw, sh),
            dstOffset = IntOffset((at.x - TurretSprite.PIVOT_X * scale).toInt(), (at.y - pivotY * scale).toInt()),
            dstSize = IntSize((TurretSprite.CELL_W * scale).toInt(), (TurretSprite.CELL_H * scale).toInt()), alpha = alpha
        )
    }
    withTransform({ scale(1f, leave.coerceAtLeast(0.01f), base) }) { sprite(1, 1, Offset(cx, base.y - TurretSprite.FEET * k), TurretSprite.LEGS_Y, k) }
    val col = if (pose == 3) 0 else pose
    val row = if (pose == 3) 1 else 0
    // הטבעת התחתונה נשארת ישרה על החצובה, ורק הגוף נוטה אל המטרה
    val line = pivot.y - 8f * k
    withTransform({ scale(side, 1f, pivot); clipRect(-size.width, line, size.width * 2f, size.height * 2f) }) { sprite(col, row, pivot, TurretSprite.HEAD_Y, k) }
    withTransform({
        translate(recoil.x, recoil.y)
        scale(side, 1f, pivot)
        rotate(tilt, center)
        clipRect(-size.width, -size.height, size.width * 2f, line + 3f * k)
    }) { sprite(col, row, pivot, TurretSprite.HEAD_Y, k * (1f + 0.02f * kick)) }

    if (!live || since > 0.5f) return
    // הירייה: יוצאת מהקנים לסירוגין, נעשית דקה ככל שהיא מתרחקת אל תוך השלב
    val local = ((if (tracer.shots % 2 == 0) TurretSprite.left else TurretSprite.right)[pose] - TurretSprite.body) * k
    val t = Math.toRadians(tilt.toDouble())
    val turned = Offset((local.x * cos(t) - local.y * sin(t)).toFloat(), (local.x * sin(t) + local.y * cos(t)).toFloat())
    val muzzle = center + Offset(turned.x * side, turned.y)
    val target = onScreen(tracer.x, tracer.y)
    val path = target - muzzle
    val far = path.getDistance().coerceAtLeast(1f)
    val across = Offset(-path.y / far, path.x / far)
    if (since < 0.13f) {
        val head = (since / 0.09f).coerceAtMost(1f)
        val tail = ((since - 0.035f) / 0.09f).coerceIn(0f, 1f)
        fun beam(color: Color, thick: Float) {
            val a = muzzle + path * tail; val b = muzzle + path * head
            val wa = across * (thick * (1f - 0.75f * tail)); val wb = across * (thick * (1f - 0.75f * head))
            drawPath(Path().apply { moveTo(a.x + wa.x, a.y + wa.y); lineTo(b.x + wb.x, b.y + wb.y); lineTo(b.x - wb.x, b.y - wb.y); lineTo(a.x - wa.x, a.y - wa.y); close() }, color)
            drawCircle(color, thick * (1f - 0.75f * head), b)
        }
        beam(Color(0xFFFF8A12).copy(alpha = 0.55f), 24f * k)
        beam(Color(0xFFFFD34A), 14f * k)
        beam(Color.White, 6f * k)
    }
    if (since < 0.08f) withTransform({ rotate(tracer.shots * 47f, muzzle) }) {
        sprite(2, 1, muzzle, TurretSprite.FLASH_Y, k * (0.55f + 3f * since), 1f - since / 0.1f)
    }
    val hit = since - 0.08f
    if (hit in 0f..0.16f) withTransform({ rotate(tracer.shots * 71f, target) }) {
        sprite(2, 1, target, TurretSprite.FLASH_Y, k * (0.22f + 1.5f * hit), 1f - hit / 0.17f)
    }
    if (since > 0.05f) for (n in 0..2) {
        val p = ((since - 0.05f - n * 0.04f) / 0.38f)
        if (p in 0f..1f) drawCircle(Color(0xFFE8ECF4).copy(alpha = 0.32f * (1f - p)), k * (10f + 26f * p), muzzle + Offset(k * 14f * (n - 1), -k * 70f * p))
    }
}

private fun DrawScope.drawHeal(t: Float, time: Float) {
    val p = t / HEAL_SECONDS
    val fade = (1f - (p - 0.6f).coerceAtLeast(0f) / 0.4f).coerceIn(0f, 1f)
    val at = Offset(size.width * 0.5f, size.height * 0.84f)
    val w = size.width * 0.46f * pop(t / 0.4f)
    AbilityArt.healRing?.let { ring ->
        drawOval(
            Brush.radialGradient(listOf(Color(0xFF6BFF3A).copy(alpha = 0.35f * fade), Color.Transparent), at, w * 0.5f),
            topLeft = Offset(at.x - w * 0.5f, at.y - w * 0.15f), size = androidx.compose.ui.geometry.Size(w, w * 0.3f)
        )
        floorDisc(ring, at, w, 0.27f, time * 40f, fade)
        // טבעת שנייה עולה סביב השחקן
        val up = easeOut(p)
        floorDisc(ring, at.copy(y = at.y - size.height * 0.5f * up), w * (1f - 0.15f * up), 0.27f, -time * 40f, 0.8f * (1f - up))
    }
    val plus = AbilityArt.plus ?: return
    for (k in PLUS.indices) {
        val (x, delay, scale) = PLUS[k]
        val q = ((t - delay) / 1.15f)
        if (q !in 0f..1f) continue
        val s = size.height * 0.13f * scale * pop(q / 0.25f)
        val px = size.width * (0.5f + x) + sin(q * 5f + k) * size.width * 0.008f
        val py = size.height * (0.8f - 0.5f * easeOut(q))
        withTransform({ rotate(8f * sin(q * 6f + k), Offset(px, py)) }) {
            drawImage(plus, dstOffset = IntOffset((px - s / 2f).toInt(), (py - s / 2f).toInt()), dstSize = IntSize(s.toInt().coerceAtLeast(1), (s * plus.height / plus.width).toInt().coerceAtLeast(1)), alpha = min(1f, (1f - q) * 2.5f))
        }
    }
}

/** סימני הפלוס: היסט לרוחב, עיכוב, גודל */
private val PLUS = listOf(
    Triple(-0.15f, 0f, 1f), Triple(0.13f, 0.12f, 0.85f), Triple(-0.05f, 0.3f, 0.6f),
    Triple(0.19f, 0.38f, 0.65f), Triple(-0.21f, 0.45f, 0.7f), Triple(0.05f, 0.55f, 0.9f)
)

/** גל השוק: טבעות חשמל מתפשטות על הרצפה, הבזק וברקים */
private fun DrawScope.drawShock(t: Float) {
    if (t < 0.4f) drawRect(Color(0xFFE6F8FF).copy(alpha = 0.8f * (1f - t / 0.4f)))
    val at = Offset(size.width * 0.5f, size.height * 0.88f)
    AbilityArt.shockRing?.let { ring ->
        for (k in 0..2) {
            val q = (t - k * 0.13f) / 0.8f
            if (q !in 0f..1f) continue
            floorDisc(ring, at.copy(y = at.y - size.height * 0.22f * q), size.width * (0.15f + 1.75f * easeOut(q)), 0.36f, k * 40f + t * 60f, (1f - q) * 1.2f)
        }
    }
    // ברקים מהרצפה החוצה: צורה חדשה כל 60 אלפיות שנייה
    if (t < 0.6f) {
        val seed = (t / 0.06f).toInt()
        val rnd = java.util.Random(seed * 31L + 7)
        val a = 1f - t / 0.6f
        for (k in 0 until 7) {
            val ang = Math.PI.toFloat() * (0.06f + 0.88f * (k + rnd.nextFloat() * 0.6f) / 7f)
            val len = size.width * (0.22f + 0.3f * rnd.nextFloat()) * (0.5f + easeOut((t / 0.4f).coerceAtMost(1f)))
            val path = Path().apply {
                moveTo(at.x, at.y)
                for (s in 1..6) {
                    val d = len * s / 6f
                    val side = (rnd.nextFloat() - 0.5f) * len * 0.16f
                    lineTo(at.x + cos(ang) * d - sin(ang) * side, at.y - sin(ang) * d * 0.8f - cos(ang) * side)
                }
            }
            val u = size.height
            drawPath(path, Color(0xFF1E9BFF).copy(alpha = 0.4f * a), style = androidx.compose.ui.graphics.drawscope.Stroke(u * 0.022f, cap = StrokeCap.Round))
            drawPath(path, Color(0xFFBFF0FF).copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(max(2f, u * 0.006f), cap = StrokeCap.Round))
        }
    }
    edgeLight(Color(0xFF35B8FF), 0.6f * (1f - t / 1.1f))
}

/** הגבישים סביב מפלצת קפואה: המפלצת נראית דרך הפתח שבאמצע. grown = כמה הקרח כבר צמח (0..1) */
fun DrawScope.drawIceAround(cx: Float, headY: Float, feetY: Float, halfWidth: Float, grown: Float, alpha: Float) {
    val ice = AbilityArt.ice ?: return
    val h = max(feetY - headY, halfWidth * 1.5f) * 1.32f * pop(grown)
    val w = max(h * ice.width / ice.height, halfWidth * 2.7f * pop(grown))
    drawImage(
        ice, dstOffset = IntOffset((cx - w / 2f).toInt(), (feetY + h * 0.09f - h).toInt()),
        dstSize = IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)), alpha = alpha
    )
}

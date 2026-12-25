package com.arsniper.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.arsniper.game.engine.Shot
import com.arsniper.game.engine.ShotKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * היריות של המפלצות (דין, 25.12: "כדור האנרגיה והאש מוצלחים, את כל השאר תחליף").
 * הבעיה הייתה תמונה שרק גדלה ומתקרבת לאט. כאן לכל ירייה יש שובל לאורך המסלול האמיתי, חלקיקים, תנועה משלה ואפקט פגיעה משלה.
 * סוג הירייה (ShotKind) קובע איך היא מתנהגת במשחק; המראה (ShotLook) נבחר לפי הסוג והעולם.
 */
enum class ShotLook(val color: Color) {
    /** ריר ירוק מתנדנד שמשאיר טיפות */
    Slime(Color(0xFF7CFF2E)),
    /** כדור רעל עם גולגולת ובועות */
    Poison(Color(0xFFC03CFF)),
    /** גביש קרח חד */
    Ice(Color(0xFF5CC8FF)),
    /** שוריקן עצמות מסתובב */
    Bone(Color(0xFFFFE2B0)),
    /** כדור חשמל עם ברקים */
    Electric(Color(0xFF3FA9FF)),
    /** מערבולת ריק ששואבת סלעים */
    Void(Color(0xFFB43CFF)),
    /** טיל כריש עם אש ועשן */
    Rocket(Color(0xFFFF8A2B)),
    /** ראש צל שמסתער */
    Shadow(Color(0xFFD02CFF));

    companion object {
        /** עולמות קרים ורטובים: קרח וחשמל */
        private val COLD = setOf("tundra", "crystal", "cloud", "underwater")
        private val TECH = setOf("cyber", "space", "industrial")
        /** עולמות אפלים ועתיקים: רעל וצללים */
        private val DARK = setOf("haunted", "pirate", "ruins", "desert", "volcano", "toxic")

        /** המראה של ירייה מהסוג הזה בעולם הזה. null = נשאר הציור הקיים (כדור האנרגיה, האש, הרובים והבוסים) */
        fun of(kind: ShotKind, arena: String?): ShotLook? = when (kind) {
            ShotKind.Bomb -> if (arena in COLD || arena in TECH || arena == "haunted") Electric else Rocket
            ShotKind.Rocket -> Rocket
            ShotKind.Gas -> if (arena in DARK || arena == "crystal") Poison else Slime
            ShotKind.Rock -> if (arena in DARK || arena == "forest") Shadow else Void
            ShotKind.Spike -> if (arena in COLD || arena == "space") Ice else Bone
            else -> null
        }
    }
}

/** הציורים (ms_*.webp, נבנים ב-docs/tools/build_shots.py) */
class ShotLookArt private constructor(private val map: Map<String, ImageBitmap>) {
    operator fun get(name: String): ImageBitmap? = map[name]

    companion object {
        private val NAMES = mapOf(
            ShotLook.Slime to listOf("slime_1", "slime_2", "slime_spit", "slime_drop"),
            ShotLook.Poison to listOf("poison"), ShotLook.Ice to listOf("ice"), ShotLook.Bone to listOf("bone"),
            ShotLook.Electric to listOf("electric"), ShotLook.Void to listOf("void"),
            ShotLook.Rocket to listOf("rocket", "smoke"), ShotLook.Shadow to listOf("shadow")
        )

        fun decode(context: Context, name: String): ImageBitmap? {
            val id = context.resources.getIdentifier("ms_$name", "drawable", context.packageName)
            if (id == 0) return null
            val options = BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 }
            return BitmapFactory.decodeResource(context.resources, id, options)?.apply { density = Bitmap.DENSITY_NONE }?.asImageBitmap()
        }

        /** רק היריות שיש בעולם הזה */
        fun load(context: Context, arena: String?): ShotLookArt {
            val looks = ShotKind.values().mapNotNull { ShotLook.of(it, arena) }.toSet()
            val map = HashMap<String, ImageBitmap>()
            for (l in looks) for (n in NAMES.getValue(l)) decode(context, n)?.let { map[n] = it }
            return ShotLookArt(map)
        }
    }
}

private fun rand(a: Int, b: Int): Float {
    var h = a * 374761393 + b * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

private const val TAU = (2.0 * PI).toFloat()

private fun DrawScope.stamp(image: ImageBitmap, c: Offset, width: Float, alpha: Float = 1f, pivotY: Float = 0.5f) {
    val w = width.toInt().coerceAtLeast(1)
    val h = (width * image.height / image.width).toInt().coerceAtLeast(1)
    drawImage(image, dstOffset = IntOffset((c.x - w / 2f).toInt(), (c.y - h * pivotY).toInt()), dstSize = IntSize(w, h), alpha = alpha.coerceIn(0f, 1f))
}

private fun DrawScope.halo(c: Offset, r: Float, color: Color, alpha: Float) = drawCircle(
    Brush.radialGradient(0f to color.copy(alpha = alpha), 0.45f to color.copy(alpha = alpha * 0.4f), 1f to Color.Transparent, center = c, radius = r),
    r, c, blendMode = BlendMode.Plus
)

private fun DrawScope.at(s: Shot, t: Float): Offset { val q = s.posAt(t); return Offset(q.x * size.width, q.y * size.height) }

/** ציור הפונה ימינה, מסובב לכיוון התנועה. כשהוא טס שמאלה הופכים אותו, כדי שפנים לא יהיו הפוכות */
private fun DrawScope.facing(image: ImageBitmap, c: Offset, width: Float, deg: Float, alpha: Float = 1f) {
    val flip = if (abs(deg) > 90f) -1f else 1f
    withTransform({ rotate(deg, c); scale(1f, flip, c) }) { stamp(image, c, width, alpha) }
}

/** ירייה אחת. r = הרדיוס של אזור הפגיעה, p = כמה מהדרך עבר (0..1) */
internal fun DrawScope.drawMonsterShot(s: Shot, look: ShotLook, art: ShotLookArt, time: Float, r: Float, p: Float, c: Offset) {
    val now = at(s, time)
    val before = at(s, maxOf(s.born, time - 0.05f))
    var vx = now.x - before.x
    var vy = now.y - before.y
    if (abs(vx) + abs(vy) < 0.5f) { vx = (Shot.targetX - s.x) * size.width; vy = (Shot.targetY - s.y) * size.height }
    val deg = Math.toDegrees(atan2(vy, vx).toDouble()).toFloat()
    val t = time + s.id * 0.37f
    // מתקרב: השובל והזוהר מתחזקים
    val near = 0.55f + 0.45f * p
    when (look) {
        ShotLook.Slime -> slime(s, art, time, t, r, p, c, deg)
        ShotLook.Poison -> {
            drawOrbTrail(s, time, r * 0.95f, look.color)
            bubbles(s, time, r, look.color)
            halo(c, r * 2.3f, look.color, 0.6f * near)
            val beat = 1f + 0.06f * sin(t * 9f)
            art["poison"]?.let { rotate(sin(t * 3.2f) * 14f, c) { stamp(it, c, r * 2.5f * beat) } }
        }
        ShotLook.Ice -> {
            drawOrbTrail(s, time, r * 0.7f, look.color)
            shards(s, time, r)
            halo(c, r * 2f, look.color, 0.55f * near)
            art["ice"]?.let { img ->
                // הגביש מסתחרר סביב הציר שלו: הרוחב שלו משתנה והנצנוץ רץ עליו
                val turn = 0.72f + 0.28f * abs(cos(t * 8f))
                withTransform({ rotate(deg, c); scale(1f, turn, c) }) { stamp(img, c, r * 3.1f) }
            }
            val glint = (t * 1.7f) % 1f
            if (glint < 0.3f) sparkle(c + Offset(cos(deg * PI.toFloat() / 180f), sin(deg * PI.toFloat() / 180f)) * (r * 0.9f), r * 0.7f * sin(glint / 0.3f * PI.toFloat()))
        }
        ShotLook.Bone -> {
            drawOrbTrail(s, time, r * 0.55f, look.color)
            val spin = t * 760f
            art["bone"]?.let { img ->
                for (k in 3 downTo 1) rotate(spin - k * 26f, c) { stamp(img, c, r * 2.6f, 0.2f / k + 0.05f, 0.56f) }
                rotate(spin, c) { stamp(img, c, r * 2.6f, 1f, 0.56f) }
            }
            // קווי הסיבוב
            for (k in 0 until 3) drawArc(
                Color.White.copy(alpha = 0.5f * near), spin + k * 120f - 58f, 46f, false,
                Offset(c.x - r * 1.35f, c.y - r * 1.35f), androidx.compose.ui.geometry.Size(r * 2.7f, r * 2.7f),
                style = Stroke(r * 0.09f + 1f, cap = StrokeCap.Round)
            )
        }
        ShotLook.Electric -> {
            drawOrbTrail(s, time, r, look.color)
            drawOrbSparks(s, time, r * 0.9f, look.color)
            halo(c, r * (2.5f + 0.25f * sin(t * 31f)), look.color, 0.75f * near)
            art["electric"]?.let { rotate(t * 95f, c) { stamp(it, c, r * 2.15f) } }
            bolts(s, time, c, r)
        }
        ShotLook.Void -> {
            drawOrbTrail(s, time, r * 1.05f, look.color)
            halo(c, r * 2.7f, look.color, 0.55f * near)
            orbit(s, t, c, r, behind = true)
            art["void"]?.let { rotate(-t * 240f, c) { stamp(it, c, r * 2.35f * (1f + 0.04f * sin(t * 12f))) } }
            // קווי אור שנשאבים פנימה
            for (k in 0 until 7) {
                val q = (t * 1.4f + rand(s.id, k)) % 1f
                val a = rand(k, s.id) * TAU + q * 2.4f
                val d0 = r * (2.6f - 1.5f * q)
                drawLine(
                    look.color.copy(alpha = 0.75f * q), c + Offset(cos(a), sin(a)) * d0, c + Offset(cos(a + 0.22f), sin(a + 0.22f)) * (d0 - r * 0.4f),
                    r * 0.06f + 1f, StrokeCap.Round, blendMode = BlendMode.Plus
                )
            }
            orbit(s, t, c, r, behind = false)
        }
        ShotLook.Rocket -> rocket(s, art, time, t, r, c, deg, near)
        ShotLook.Shadow -> {
            // עשן כהה, ובבואות של הראש לאורך הדרך
            for (k in 12 downTo 1) {
                val tb = time - k * 0.05f
                if (tb < s.born) continue
                val f = k / 12f
                val o = at(s, tb) + Offset(sin(k * 2.1f + t * 3f), cos(k * 1.7f + t * 2f)) * (r * 0.25f * f)
                drawCircle(Color(0xFF16031F).copy(alpha = 0.5f * (1f - f)), r * (0.95f - 0.45f * f), o)
            }
            drawOrbTrail(s, time, r * 0.75f, look.color)
            art["shadow"]?.let { img ->
                for (k in 3 downTo 1) if (time - k * 0.09f > s.born) facing(img, at(s, time - k * 0.09f), r * (3f - 0.35f * k), deg, 0.32f - 0.08f * k)
                halo(c, r * 2.1f, look.color, 0.45f * near)
                facing(img, c, r * 3.2f * (1f + 0.05f * sin(t * 17f)), deg)
            }
        }
    }
    if (s.hp < s.maxHp && look != ShotLook.Shadow) drawCrack(c, r)
    if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, c)
}

private fun DrawScope.slime(s: Shot, art: ShotLookArt, time: Float, t: Float, r: Float, p: Float, c: Offset, deg: Float) {
    val drop = art["slime_drop"]
    // טיפות שנופלות מהריר לאורך הדרך
    val step = 0.055f
    val newest = floor(time / step).toInt()
    if (drop != null) for (j in 0 until 17) {
        val n = newest - j
        val tb = n * step
        if (tb < s.born) break
        val age = time - tb
        val life = 1f - age / 0.95f
        if (life <= 0f) continue
        val a = rand(s.id, n) * TAU
        val o = at(s, tb) + Offset(cos(a) * r * 1.1f * age * 2f, sin(a) * r * 0.6f * age + r * 3.2f * age * age)
        rotate(90f + 40f * (rand(n, 5) - 0.5f), o) { stamp(drop, o, r * (0.5f + 0.6f * rand(n, s.id)) * (0.5f + 0.5f * life), life * 2.6f) }
    }
    halo(c, r * 1.9f, ShotLook.Slime.color, 0.35f)
    // מרחוק: יריקה מתוחה בכיוון הטיסה. מקרוב: גוש מתנדנד שפורש זרועות
    val spread = ((p - 0.3f) / 0.18f).coerceIn(0f, 1f)
    if (spread < 1f) art["slime_spit"]?.let { facing(it, c, r * 3.1f, deg, 1f - spread) }
    if (spread > 0f) {
        val img = art[if ((t * 6.5f).toInt() % 2 == 0) "slime_1" else "slime_2"] ?: return
        val w = 1f + 0.11f * sin(t * 15f)
        withTransform({ rotate(sin(t * 5f) * 12f, c); scale(w, 2f - w, c) }) { stamp(img, c, r * 2.9f, spread) }
    }
}

private fun DrawScope.rocket(s: Shot, art: ShotLookArt, time: Float, t: Float, r: Float, c: Offset, deg: Float, near: Float) {
    val puff = art["smoke"]
    val step = 0.05f
    val newest = floor(time / step).toInt()
    if (puff != null) for (j in 21 downTo 0) {
        val n = newest - j
        val tb = n * step
        if (tb < s.born) continue
        val f = (time - tb) / 1.1f
        if (f >= 1f) continue
        val o = at(s, tb) + Offset(rand(n, s.id) - 0.5f, rand(s.id, n) - 0.8f) * (r * 1.6f * f)
        rotate(rand(n, 9) * 360f + f * 60f, o) { stamp(puff, o, r * (0.9f + 1.7f * f), 0.95f * (1f - f * f)) }
    }
    val rad = deg * PI.toFloat() / 180f
    val back = Offset(-cos(rad), -sin(rad))
    halo(c + back * (r * 1.5f), r * 2f, ShotLook.Rocket.color, 0.8f * near)
    // להבה מהבהבת בשלוש שכבות
    val flick = 0.85f + 0.15f * sin(t * 47f) + 0.08f * sin(t * 83f)
    val side = Offset(-back.y, back.x)
    for ((len, wide, col) in listOf(Triple(2.1f, 0.55f, Color(0xFFFF5A10)), Triple(1.5f, 0.38f, Color(0xFFFFB020)), Triple(0.95f, 0.2f, Color(0xFFFFF6C8)))) {
        val base = c + back * (r * 1.15f)
        val tip = base + back * (r * len * flick)
        drawPath(Path().apply {
            moveTo(base.x + side.x * r * wide, base.y + side.y * r * wide)
            quadraticBezierTo(base.x + back.x * r * len * 0.4f + side.x * r * wide * 1.3f, base.y + back.y * r * len * 0.4f + side.y * r * wide * 1.3f, tip.x, tip.y)
            quadraticBezierTo(base.x + back.x * r * len * 0.4f - side.x * r * wide * 1.3f, base.y + back.y * r * len * 0.4f - side.y * r * wide * 1.3f, base.x - side.x * r * wide, base.y - side.y * r * wide)
            close()
        }, col.copy(alpha = 0.95f))
    }
    art["rocket"]?.let { facing(it, c, r * 3.1f, deg + sin(t * 19f) * 3f) }
}

/** בועות רעל שעולות מהשובל ומתפוצצות */
private fun DrawScope.bubbles(s: Shot, time: Float, r: Float, color: Color) {
    val step = 0.07f
    val newest = floor(time / step).toInt()
    for (j in 0 until 12) {
        val n = newest - j
        val tb = n * step
        if (tb < s.born) break
        val f = (time - tb) / 0.85f
        if (f >= 1f) continue
        val o = at(s, tb) + Offset((rand(n, s.id) - 0.5f) * r * 2.4f, (rand(s.id, n) - 0.5f) * r - r * 1.5f * f)
        val d = r * (0.12f + 0.22f * rand(n, 3)) * (0.6f + 0.6f * f)
        drawCircle(color.copy(alpha = 0.4f * (1f - f)), d, o)
        drawCircle(Color(0xFFF3C8FF).copy(alpha = 0.9f * (1f - f)), d, o, style = Stroke(d * 0.2f + 1f))
        drawCircle(Color.White.copy(alpha = 0.9f * (1f - f)), d * 0.22f, o + Offset(-d * 0.35f, -d * 0.35f))
    }
}

/** רסיסי קרח קטנים שנושרים מהגביש */
private fun DrawScope.shards(s: Shot, time: Float, r: Float) {
    val step = 0.05f
    val newest = floor(time / step).toInt()
    for (j in 0 until 14) {
        val n = newest - j
        val tb = n * step
        if (tb < s.born) break
        val age = time - tb
        val life = 1f - age / 0.65f
        if (life <= 0f) continue
        val a = rand(s.id, n) * TAU
        val o = at(s, tb) + Offset(cos(a), sin(a)) * (r * 1.8f * age) + Offset(0f, r * 2f * age * age)
        val d = r * (0.12f + 0.2f * rand(n, s.id)) * life
        rotate(rand(n, 7) * 360f + age * 400f, o) {
            drawPath(Path().apply { moveTo(o.x + d * 1.7f, o.y); lineTo(o.x, o.y + d * 0.6f); lineTo(o.x - d * 1.2f, o.y); lineTo(o.x, o.y - d * 0.6f); close() },
                (if (n % 3 == 0) Color.White else Color(0xFF9FE4FF)).copy(alpha = life))
        }
    }
}

/** ברקים שיוצאים מכדור החשמל ומתחלפים כמה פעמים בשנייה */
private fun DrawScope.bolts(s: Shot, time: Float, c: Offset, r: Float) {
    val tick = floor(time * 15f).toInt()
    for (k in 0 until 5) {
        val seed = tick / (1 + k % 2) * 31 + k * 7 + s.id
        val a = rand(seed, 1) * TAU
        val len = r * (0.8f + 1.1f * rand(seed, 2))
        val path = Path()
        for (i in 0..5) {
            val f = i / 5f
            val o = c + Offset(cos(a), sin(a)) * (r * 0.9f + len * f) + Offset(-sin(a), cos(a)) * (if (i == 0) 0f else (rand(seed, 3 + i) - 0.5f) * r * 0.75f)
            if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(path, Color(0xFF3FA9FF).copy(alpha = 0.6f), style = Stroke(r * 0.2f + 2f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
        drawPath(path, Color.White, style = Stroke(r * 0.07f + 1f, cap = StrokeCap.Round))
    }
}

/** סלעים קטנים שמקיפים את המערבולת, חלקם מאחוריה וחלקם לפניה */
private fun DrawScope.orbit(s: Shot, t: Float, c: Offset, r: Float, behind: Boolean) {
    for (k in 0 until 6) {
        val a = t * 3.4f + k * TAU / 6f + rand(k, s.id) * 0.6f
        if ((sin(a) < 0f) != behind) continue
        val o = c + Offset(cos(a) * r * 1.75f, sin(a) * r * 0.62f + cos(a) * r * 0.35f)
        val d = r * (0.13f + 0.13f * rand(s.id, k)) * (1f + 0.25f * sin(a))
        rotate(t * 160f + k * 50f, o) {
            val rock = Path().apply { moveTo(o.x + d * 1.2f, o.y - d * 0.2f); lineTo(o.x + d * 0.4f, o.y + d); lineTo(o.x - d, o.y + d * 0.5f); lineTo(o.x - d * 0.8f, o.y - d * 0.7f); lineTo(o.x + d * 0.3f, o.y - d); close() }
            drawPath(rock, Color(0xFF2C1442))
            drawPath(Path().apply { moveTo(o.x + d * 1.2f, o.y - d * 0.2f); lineTo(o.x + d * 0.3f, o.y - d); lineTo(o.x - d * 0.8f, o.y - d * 0.7f); lineTo(o.x, o.y); close() }, Color(0xFF8A45C4))
            drawPath(rock, Color(0xFF0E0418), style = Stroke(d * 0.14f + 1f))
        }
    }
}

private fun DrawScope.sparkle(c: Offset, r: Float) {
    if (r < 1f) return
    drawLine(Color.White, c - Offset(r, 0f), c + Offset(r, 0f), r * 0.16f, StrokeCap.Round)
    drawLine(Color.White, c - Offset(0f, r), c + Offset(0f, r), r * 0.16f, StrokeCap.Round)
}

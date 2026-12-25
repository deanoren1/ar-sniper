package com.arsniper.ui.game

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.arsniper.game.engine.Shot
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * כדור האנרגיה של המפלצות, בנוי בזמן אמת מארבע שכבות (בלי גיליון פריימים לתנועה):
 *  1. שובל: רצועת אנרגיה מתחדדת לאורך מסלול הטיסה האמיתי (מחושב מ-posAt אחורה בזמן), עם שני סיבים מתפתלים.
 *  2. חלקיקים: ניצוצות וטיפות שניתזים מאחור. דטרמיניסטיים (מזמן הלידה ומספר הקליע), בלי מצב ובלי הקצאות.
 *  3. ליבה: שיידר AGSL (אנדרואיד 13+) עם מערבולת פנימית, עיוות, ריים והברקה כדורית. בגרסאות ישנות: גרדיאנטים וקשתות.
 *  4. ציור העולם (אם יש לעולם כדור משלו) מעל הליבה, מסתובב לאט.
 * המיקום והרדיוס זהים לאזור ההקשה (posAt ו-currentRadius), כך שהיירוט לא משתנה.
 */
internal fun DrawScope.drawEnergyOrb(
    s: Shot,
    time: Float,
    r: Float,
    p: Float,
    center: Offset,
    color: Color,
    worldArt: ImageBitmap?
) {
    drawOrbTrail(s, time, r, color)
    drawOrbSparks(s, time, r, color)

    // הילה מוספת: הכדור הוא מקור אור
    val pulse = 0.85f + 0.15f * sin(time * 11f + s.id)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color.copy(alpha = 0.75f * pulse),
            0.4f to color.copy(alpha = 0.3f * pulse),
            1f to Color.Transparent,
            center = center,
            radius = r * 2.7f
        ),
        radius = r * 2.7f,
        center = center,
        blendMode = BlendMode.Plus
    )

    val core = r * (if (worldArt != null) 1.02f else 1.12f)
    if (Build.VERSION.SDK_INT >= 33) {
        val c = center
        drawIntoCanvas { OrbShader.draw(it.nativeCanvas, c.x, c.y, core, time + s.id * 0.37f, color.toArgb()) }
    } else {
        drawFallbackCore(center, core, time + s.id * 0.37f, color)
    }

    if (worldArt != null) {
        // הכדור של העולם (סוכריה, פלנטה...) יושב בתוך האנרגיה ומסתובב לאט
        rotate(time * 40f + s.id * 23f, center) {
            val d = r * 1.9f
            val k = d / maxOf(worldArt.width, worldArt.height)
            val w = (worldArt.width * k).toInt().coerceAtLeast(1)
            val h = (worldArt.height * k).toInt().coerceAtLeast(1)
            drawImage(
                worldArt,
                dstOffset = androidx.compose.ui.unit.IntOffset((center.x - w / 2f).toInt(), (center.y - h / 2f).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(w, h)
            )
        }
    }

    // סדק אחרי פגיעה ראשונה בקליע עם שני חיים
    if (s.hp < s.maxHp) {
        drawCrack(center, r)
    }
    if (s.harmless) drawCircle(Color(0x667F8A93), r * 1.15f, center)
    // בלי טבעת אזהרה: הכדור עצמו (הילה, שובל וגודל שגדל) מספיק בולט
}

/** סדק על קליע שנפגע פעם אחת: קו שבור ומסועף, כהה עם שוליים בהירים (קו לבן ישר נראה כמו תקלה בציור) */
internal fun DrawScope.drawCrack(center: Offset, r: Float) {
    val path = Path()
    fun line(vararg p: Float) {
        path.moveTo(center.x + p[0] * r, center.y + p[1] * r)
        for (i in 2 until p.size step 2) path.lineTo(center.x + p[i] * r, center.y + p[i + 1] * r)
    }
    line(-0.42f, -0.55f, -0.2f, -0.28f, -0.3f, -0.06f, 0.02f, 0.1f, -0.04f, 0.36f, 0.2f, 0.58f)
    line(-0.2f, -0.28f, 0.1f, -0.36f, 0.26f, -0.5f)
    line(0.02f, 0.1f, 0.3f, 0.06f, 0.44f, 0.2f)
    val w = r * 0.05f + 1f
    drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(width = w * 2f, cap = StrokeCap.Round))
    drawPath(path, Color(0xE6201420), style = Stroke(width = w, cap = StrokeCap.Round))
}

private const val TRAIL_POINTS = 30
private const val TRAIL_SECONDS = 1.1f

/** מכמה נקודות לכל צד מחשבים את כיוון השובל */
private const val NORMAL_SPAN = 2

/** מפזר מחדש את הנקודות במרחקים שווים לאורך הקו, ומחזיר את אורכו */
private fun evenOut(xs: FloatArray, ys: FloatArray): Float {
    val n = xs.size
    val at = FloatArray(n)
    for (i in 1 until n) {
        val dx = xs[i] - xs[i - 1]
        val dy = ys[i] - ys[i - 1]
        at[i] = at[i - 1] + sqrt(dx * dx + dy * dy)
    }
    val total = at[n - 1]
    if (total < 0.5f) return total
    val ox = xs.copyOf()
    val oy = ys.copyOf()
    var seg = 0
    for (i in 1 until n - 1) {
        val want = total * i / (n - 1)
        while (seg < n - 2 && at[seg + 1] < want) seg++
        val gap = at[seg + 1] - at[seg]
        val f = if (gap > 0.0001f) (want - at[seg]) / gap else 0f
        xs[i] = ox[seg] + (ox[seg + 1] - ox[seg]) * f
        ys[i] = oy[seg] + (oy[seg + 1] - oy[seg]) * f
    }
    return total
}

/** השובל: נקודות לאורך מסלול הטיסה בעבר. רוחב יורד לאורך השובל, ושני סיבים מתפתלים סביב הציר */
internal fun DrawScope.drawOrbTrail(s: Shot, time: Float, r: Float, color: Color) {
    val since = time - s.born
    if (since <= 0.01f) return
    val span = minOf(TRAIL_SECONDS, since)
    val xs = FloatArray(TRAIL_POINTS)
    val ys = FloatArray(TRAIL_POINTS)
    for (i in 0 until TRAIL_POINTS) {
        val t = time - span * i / (TRAIL_POINTS - 1)
        val q = s.posAt(t)
        xs[i] = q.x * size.width
        ys[i] = q.y * size.height
    }
    // קליע שהסתובב באוויר: השובל נגמר בחוד לפני הפנייה. שובל מקופל נשאר בהיר בקיפול ונראה כמו מצולע
    var end = 0
    var farthest = 0f
    for (i in 1 until TRAIL_POINTS) {
        val dx = xs[i] - xs[0]
        val dy = ys[i] - ys[0]
        val d = sqrt(dx * dx + dy * dy)
        if (d > farthest) { farthest = d; end = i } else if (d < farthest - r * 0.15f) break
    }
    for (i in end + 1 until TRAIL_POINTS) { xs[i] = xs[end]; ys[i] = ys[end] }
    // נקודות במרחקים שווים לאורך המסלול: כשהקליע כמעט לא זז על המסך הנקודות נערמו, הכיוון שלהן התהפך והשובל הפך למצולע
    val length = evenOut(xs, ys)
    if (length < r * 0.25f) return
    val show = (length / (r * 2.5f)).coerceIn(0f, 1f)
    // הרצועה הראשית: צורה אחת מתחדדת (בלי מקטעים חופפים, שהיו נצברים ללבן), גרדיאנט מהכדור אל הזנב
    val nxs = FloatArray(TRAIL_POINTS)
    val nys = FloatArray(TRAIL_POINTS)
    for (i in 0 until TRAIL_POINTS) {
        val j = minOf(i + NORMAL_SPAN, TRAIL_POINTS - 1)
        val k = maxOf(i - NORMAL_SPAN, 0)
        var nx = -(ys[j] - ys[k])
        var ny = xs[j] - xs[k]
        val len = sqrt(nx * nx + ny * ny)
        if (len > 0.001f) { nx /= len; ny /= len } else if (i > 0) { nx = nxs[i - 1]; ny = nys[i - 1] } else { nx = 0f; ny = 0f }
        nxs[i] = nx; nys[i] = ny
    }
    // בפנייה חדה הרצועה לא רחבה מרדיוס הפנייה, אחרת הצדדים שלה נחתכים זה בזה
    val step = length / (TRAIL_POINTS - 1)
    val limits = FloatArray(TRAIL_POINTS) { i ->
        val j = minOf(i + 1, TRAIL_POINTS - 1)
        val k = maxOf(i - 1, 0)
        val dot = (nxs[j] * nxs[k] + nys[j] * nys[k]).coerceIn(-1f, 1f)
        val turn = kotlin.math.acos(dot)
        if (turn < 0.01f) Float.MAX_VALUE else (j - k) * step / turn
    }
    for (pass in 0..1) for (i in 1 until TRAIL_POINTS) {
        val n = if (pass == 0) i else TRAIL_POINTS - 1 - i
        val from = if (pass == 0) n - 1 else n + 1
        limits[n] = minOf(limits[n], limits[from] + step * 0.6f)
    }
    // ההתחלה מעוגלת ומתחת לכדור (קצה ישר בלט כפינה חדה מצידו)
    fun roundHead(f: Float): Float { val k = (1f - f / 0.12f).coerceIn(0f, 1f); return sqrt(1f - k * k) }
    fun ribbon(widthK: Float): Path {
        val path = Path()
        for (i in 0 until TRAIL_POINTS) {
            val f = i / (TRAIL_POINTS - 1f)
            val w = minOf(limits[i], r * widthK * roundHead(f) * (1f - f).pow(0.8f) * (1f + 0.12f * sin(f * 14f - time * 20f + s.id)))
            val x = xs[i] + nxs[i] * w
            val y = ys[i] + nys[i] * w
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (i in TRAIL_POINTS - 1 downTo 0) {
            val f = i / (TRAIL_POINTS - 1f)
            val w = minOf(limits[i], r * widthK * roundHead(f) * (1f - f).pow(0.8f) * (1f + 0.12f * sin(f * 14f - time * 20f + s.id + 1.7f)))
            path.lineTo(xs[i] - nxs[i] * w, ys[i] - nys[i] * w)
        }
        path.close()
        return path
    }
    val head = Offset(xs[0], ys[0])
    val tail = Offset(xs[TRAIL_POINTS - 1], ys[TRAIL_POINTS - 1])
    // כמה רצועות זו בתוך זו, כל אחת חלשה: השוליים דועכים לרוחב ולא נגמרים בקו חד
    for (wide in floatArrayOf(1.12f, 0.95f, 0.78f, 0.6f)) drawPath(
        ribbon(wide),
        brush = Brush.linearGradient(0f to color.copy(alpha = 0.15f * show), 0.55f to color.copy(alpha = 0.06f * show), 1f to Color.Transparent, start = head, end = tail),
        blendMode = BlendMode.Plus
    )
    drawPath(
        ribbon(0.42f),
        brush = Brush.linearGradient(0f to Color.White.copy(alpha = 0.55f * show), 0.5f to color.copy(alpha = 0.35f * show), 1f to Color.Transparent, start = head, end = tail),
        blendMode = BlendMode.Plus
    )
    // שני סיבים מתפתלים (רצועת אנרגיה, לא קו פשוט)
    for (strand in 0..1) {
        val path = Path()
        val phase = strand * PI.toFloat()
        for (i in 0 until TRAIL_POINTS) {
            val f = i / (TRAIL_POINTS - 1f)
            val amp = minOf(limits[i], r * 0.7f * (1f - f) * minOf(1f, f * 4f + 0.2f))
            val o = sin(f * 9f - time * 16f + phase + s.id) * amp
            val px = xs[i] + nxs[i] * o
            val py = ys[i] + nys[i] * o
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(
            path,
            brush = Brush.linearGradient(0f to (if (strand == 0) Color.White else color).copy(alpha = 0.7f * show), 1f to Color.Transparent, start = head, end = tail),
            style = Stroke(width = r * 0.13f + 1.5f, cap = StrokeCap.Round),
            blendMode = BlendMode.Plus
        )
    }
}

private const val SPARK_STEP = 0.04f
private const val SPARK_COUNT = 26
private const val SPARK_LIFE = 0.65f

/** מספר פסאודו-אקראי יציב 0..1 */
private fun hash01(a: Int, b: Int): Float {
    var h = a * 374761393 + b * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

/** ניצוצות וטיפות: כל 40ms נולד אחד מאחורי הכדור וניתז לצד, דועך ומתכווץ */
internal fun DrawScope.drawOrbSparks(s: Shot, time: Float, r: Float, color: Color) {
    val newest = floor(time / SPARK_STEP).toInt()
    for (j in 0 until SPARK_COUNT) {
        val n = newest - j
        val tb = n * SPARK_STEP
        if (tb < s.born) break
        val age = time - tb
        if (age < 0f || age > SPARK_LIFE) continue
        val life = 1f - age / SPARK_LIFE
        val at = s.posAt(tb)
        val ang = hash01(s.id, n) * 2f * PI.toFloat()
        val speed = r * (2.2f + 4.5f * hash01(n, s.id + 7))
        val x = at.x * size.width + cos(ang) * speed * age
        val y = at.y * size.height + sin(ang) * speed * age + r * 1.2f * age * age
        val drop = hash01(n + 3, s.id) > 0.55f
        val sz = r * (if (drop) 0.2f else 0.13f) * (0.4f + 0.6f * life)
        val c = if (drop) color else Color.White
        drawCircle(c.copy(alpha = 0.35f * life), sz * 2.4f, Offset(x, y), blendMode = BlendMode.Plus)
        drawCircle(c.copy(alpha = 0.95f * life), sz, Offset(x, y), blendMode = BlendMode.Plus)
    }
}

/** ליבה בלי שיידר (אנדרואיד 8-12): גרדיאנט כדורי, קשתות מסתובבות והברקה */
private fun DrawScope.drawFallbackCore(center: Offset, rad: Float, t: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.White,
            0.35f to lerpColor(Color.White, color, 0.5f),
            0.8f to color,
            1f to color.copy(alpha = 0f),
            center = center,
            radius = rad
        ),
        radius = rad,
        center = center
    )
    for (i in 0 until 3) {
        val start = t * (140f + 40f * i) + i * 120f
        drawArc(
            color = Color.White.copy(alpha = 0.55f),
            startAngle = start,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(center.x - rad * (0.55f + 0.12f * i), center.y - rad * (0.55f + 0.12f * i)),
            size = androidx.compose.ui.geometry.Size(rad * (1.1f + 0.24f * i), rad * (1.1f + 0.24f * i)),
            style = Stroke(width = rad * 0.08f + 1f, cap = StrokeCap.Round),
            blendMode = BlendMode.Plus
        )
    }
    drawCircle(Color.White.copy(alpha = 0.7f), rad * 0.18f, Offset(center.x - rad * 0.35f, center.y - rad * 0.4f))
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, a.alpha + (b.alpha - a.alpha) * t
)

/** שיידר הליבה (AGSL): מערבולת פלזמה בתוך כדור, עיוות שמתגלגל, ריים זוהר והברקה */
@RequiresApi(33)
private object OrbShader {
    private const val SRC = """
uniform float2 center;
uniform float radius;
uniform float time;
uniform float4 tint;

float wave(float2 q, float t) {
    return sin(q.x * 3.1 + t * 1.7) + sin(q.y * 2.7 - t * 1.3) + sin((q.x + q.y) * 2.3 + t * 2.1);
}

half4 main(float2 xy) {
    float2 d = (xy - center) / radius;
    float r = length(d);
    if (r > 1.0) return half4(0.0);
    float z = sqrt(max(0.0, 1.0 - r * r));
    float2 sph = d / (0.6 + z);
    float a = atan(d.y, d.x);
    float swirlA = a + time * 2.4 + r * 4.0;
    float2 q = float2(cos(swirlA), sin(swirlA)) * r * 3.0 + sph * 1.5;
    float w1 = wave(q, time * 2.0);
    float w2 = wave(q * 1.9 + 3.7, -time * 2.6);
    float plasma = 0.5 + 0.25 * w1 * 0.33 + 0.25 * w2 * 0.33;
    float bands = smoothstep(0.55, 0.95, sin(swirlA * 3.0 - r * 9.0 + time * 5.0) * 0.5 + 0.5);
    float3 base = float3(tint.rgb);
    float3 c = base * (0.45 + 0.9 * plasma) + base * bands * 0.55;
    float hot = pow(max(0.0, 1.0 - r * 1.25), 2.2);
    c += float3(1.0) * hot * 0.95;
    float rim = smoothstep(0.62, 0.97, r);
    c += base * rim * 1.1 + float3(1.0) * rim * rim * 0.25;
    float spec = pow(max(0.0, 1.0 - length(d - float2(-0.38, -0.42)) * 2.2), 3.0);
    c += float3(1.0) * spec * 0.9;
    float alpha = smoothstep(1.0, 0.9, r);
    return half4(half3(min(c, float3(1.0)) * alpha), half(alpha));
}
"""
    private val shader = RuntimeShader(SRC)
    private val paint = android.graphics.Paint().apply { isAntiAlias = true; shader = this@OrbShader.shader }
    private val tint = FloatArray(4)

    fun draw(canvas: android.graphics.Canvas, cx: Float, cy: Float, rad: Float, t: Float, argb: Int) {
        if (rad < 1f) return
        shader.setFloatUniform("center", cx, cy)
        shader.setFloatUniform("radius", rad)
        shader.setFloatUniform("time", t)
        tint[0] = android.graphics.Color.red(argb) / 255f
        tint[1] = android.graphics.Color.green(argb) / 255f
        tint[2] = android.graphics.Color.blue(argb) / 255f
        tint[3] = 1f
        shader.setFloatUniform("tint", tint[0], tint[1], tint[2], tint[3])
        canvas.drawCircle(cx, cy, rad, paint)
    }
}

/**
 * פיצוץ של כדור אנרגיה שיורט (מתחת לפריימים המצוירים של הפגיעה): פלאש, גל הדף כפול וחלקיקים שמתפזרים.
 * age בשניות מרגע הפגיעה. דטרמיניסטי לפי המיקום, בלי מצב.
 */
internal fun DrawScope.drawEnergyBurst(cx: Float, cy: Float, radius: Float, age: Float, color: Color = Color(0xFF7CFFB0)) {
    if (age < 0f || age > 0.75f) return
    val c = Offset(cx, cy)
    // פלאש קצר
    val f = (1f - age / 0.16f).coerceIn(0f, 1f)
    if (f > 0f) drawCircle(
        brush = Brush.radialGradient(0f to Color.White.copy(alpha = f), 0.4f to color.copy(alpha = 0.7f * f), 1f to Color.Transparent, center = c, radius = radius * 1.4f),
        radius = radius * 1.4f, center = c, blendMode = BlendMode.Plus
    )
    // שני גלי הדף
    for (w in 0..1) {
        val t = ((age - w * 0.07f) / 0.5f).coerceIn(0f, 1f)
        if (t <= 0f || t >= 1f) continue
        val e = 1f - (1f - t) * (1f - t)
        drawCircle(
            color = (if (w == 0) Color.White else color).copy(alpha = (1f - t) * 0.85f),
            radius = radius * (0.4f + 1.9f * e),
            center = c,
            style = Stroke(width = radius * 0.16f * (1f - t) + 1.5f),
            blendMode = BlendMode.Plus
        )
    }
    // חלקיקים
    val seed = (cx * 7.31f + cy * 3.17f).toInt()
    val t = age / 0.75f
    for (i in 0 until 22) {
        val ang = hash01(seed, i) * 2f * PI.toFloat()
        val sp = radius * (1.2f + 2.8f * hash01(i, seed + 5))
        val e = 1f - (1f - t) * (1f - t)
        val p = Offset(cx + cos(ang) * sp * e, cy + sin(ang) * sp * e + radius * 0.6f * t * t)
        val sz = radius * 0.07f * (1f - t) + 1f
        val col = if (i % 3 == 0) Color.White else color
        drawCircle(col.copy(alpha = 0.35f * (1f - t)), sz * 2.5f, p, blendMode = BlendMode.Plus)
        drawCircle(col.copy(alpha = 1f - t), sz, p, blendMode = BlendMode.Plus)
    }
}

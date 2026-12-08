package com.arsniper.ui.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import android.os.Build
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import kotlin.math.floor
import kotlin.math.sin

/**
 * רקע חי לעולם המים: שלושה כוכבי ים על הרצפה (נשארים במקום בעולם), רשת אור זזה על הרצפה (קאוסטיקה, בשיידר), דגים קטנים וצבעוניים שוחים מצד לצד, ובועות שעולות.
 * קישוט בלבד: מצויר מתחת למפלצות, בלי אזור פגיעה ובלי השפעה על המשחק.
 * שלוש שכבות עומק: רחוקים (קטנים, שקופים, איטיים) עד קרובים (גדולים יותר ומהירים).
 */
@Composable
fun UnderwaterFish(
    nowNanos: Long,
    modifier: Modifier = Modifier,
    /** האם נקודה בעולם (0..1) היא רצפה, לפי ניתוח התמונה; null = החלק התחתון של התמונה */
    floorAt: ((Float, Float) -> Boolean)? = null
) {
    val stars = androidx.compose.runtime.remember(floorAt) { placeStarfish(floorAt) }
    // ציורי ה-AI (ChatGPT): דגי פנטזיה עם 3 פריימים של שחייה, כוכבי ים ובועות
    val fishSheet = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.arsniper.R.drawable.uw_fish)
    val starArt = listOf(com.arsniper.R.drawable.uw_starfish_0, com.arsniper.R.drawable.uw_starfish_1, com.arsniper.R.drawable.uw_starfish_2)
        .map { androidx.compose.ui.graphics.ImageBitmap.imageResource(it) }
    val bubbleArt = listOf(com.arsniper.R.drawable.uw_bubbles_0, com.arsniper.R.drawable.uw_bubbles_1, com.arsniper.R.drawable.uw_bubbles_2)
        .map { androidx.compose.ui.graphics.ImageBitmap.imageResource(it) }
    val floorMask = androidx.compose.runtime.remember(floorAt) { buildFloorMask(floorAt) }
    Canvas(modifier = modifier.fillMaxSize()) {
        val t = nowNanos / 1e9f
        val w = size.width
        val hh = size.height
        // הרצפה נצבעת בכחול של המים (גוון בלבד, הבהירות והפרטים נשארים), רק על הרצפה שזוהתה
        if (FLOOR_FX && Build.VERSION.SDK_INT >= 33) drawIntoCanvas { CausticShader.draw(it.nativeCanvas, w, hh, t, floorMask, tint = true) }
        for (st in stars) drawStarfish(st, starArt)
        // רשת האור הכחולה-לבנה מעל הרצפה וכוכבי הים
        if (FLOOR_FX && Build.VERSION.SDK_INT >= 33) drawIntoCanvas { CausticShader.draw(it.nativeCanvas, w, hh, t, floorMask, tint = false) }
        drawBubbles(t, bubbleArt)
        for (i in 0 until FISH_COUNT) drawFish(i, t, fishSheet)
    }
}

/** הרצפה הכחולה ורשת האור מגיעות עכשיו מהרקע של ה-AI (underwater_v11); השיידר נשאר כגיבוי */
private const val FLOOR_FX = false
private const val FISH_COUNT = 11
private const val BUBBLES = 10
private const val BUBBLE_GROUPS = 7

private fun h(i: Int, k: Int): Float {
    var x = i * 374761393 + k * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

private fun frac(v: Float) = v - floor(v)

private class Palette(val body: Color, val fin: Color, val stripe: Color?)

private val PALETTES = listOf(
    Palette(Color(0xFFFFD23C), Color(0xFFFFA81E), null),                       // צהוב
    Palette(Color(0xFFFF7A1E), Color(0xFFFF5A00), Color(0xFFFFFFFF)),          // כתום עם פסים לבנים
    Palette(Color(0xFF2E8BFF), Color(0xFFFFD23C), null),                       // כחול עם סנפיר צהוב
    Palette(Color(0xFFB45CFF), Color(0xFFFF8AD8), null),                       // סגול
    Palette(Color(0xFF3CE0C8), Color(0xFF1C9C9C), Color(0xFF0E5E6E))           // טורקיז
)

private fun DrawScope.drawFish(i: Int, t: Float, sheet: androidx.compose.ui.graphics.ImageBitmap) {
    val layer = i % 3 // 0 רחוק, 1 בינוני, 2 קרוב
    val depth = 0.55f + 0.25f * layer
    val dir = if (h(i, 1) > 0.5f) 1f else -1f
    val speed = (0.018f + 0.02f * h(i, 2)) * depth
    // כל דג חוצה את המסך ונעלם, ואז חוזר בגובה אחר
    val lap = t * speed + h(i, 3)
    val cycle = floor(lap)
    val p = frac(lap) * 1.3f - 0.15f
    val x = if (dir > 0) p else 1f - p
    val baseY = 0.18f + 0.52f * h(i, 4 + cycle.toInt())
    val y = baseY + 0.02f * sin(t * (0.9f + h(i, 5)) + i)
    val len = size.height * (0.028f + 0.018f * layer) * (0.85f + 0.3f * h(i, 6))
    val alpha = 0.6f + 0.18f * layer
    val c = Offset(x * size.width, y * size.height)
    val tilt = 6f * sin(t * 1.3f + i)
    // מין הדג (שורה בגיליון) מתחלף בכל מעבר, ופריים השחייה הלוך-חזור 0,1,2,1
    val species = (i + cycle.toInt()) % 4
    val step = ((t * (5f + 3f * h(i, 7)) + i).toInt() % 4)
    val frame = if (step == 3) 1 else step
    val cw = sheet.width / 3
    val ch = sheet.height / 4
    val dw = len * 2.6f
    val dh = dw * ch / cw
    rotate(tilt, c) {
        scale(dir, 1f, c) {
            drawImage(
                sheet,
                srcOffset = androidx.compose.ui.unit.IntOffset(frame * cw, species * ch),
                srcSize = androidx.compose.ui.unit.IntSize(cw, ch),
                dstOffset = androidx.compose.ui.unit.IntOffset((c.x - dw / 2f).toInt(), (c.y - dh / 2f).toInt()),
                dstSize = androidx.compose.ui.unit.IntSize(dw.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1)),
                alpha = alpha
            )
        }
    }
}

/** דג פונה ימינה, מרכזו ב-c, אורך הגוף len */
private fun DrawScope.fishShape(c: Offset, len: Float, wag: Float, pal: Palette, alpha: Float) {
    val bodyW = len
    val bodyH = len * 0.55f
    // זנב
    val tail = Path().apply {
        val bx = c.x - bodyW * 0.42f
        moveTo(bx, c.y)
        lineTo(bx - bodyW * 0.38f, c.y - bodyH * (0.55f + 0.12f * wag))
        lineTo(bx - bodyW * 0.30f, c.y)
        lineTo(bx - bodyW * 0.38f, c.y + bodyH * (0.55f - 0.12f * wag))
        close()
    }
    drawPath(tail, pal.fin.copy(alpha = alpha))
    // סנפיר עליון
    val dorsal = Path().apply {
        moveTo(c.x - bodyW * 0.15f, c.y - bodyH * 0.42f)
        lineTo(c.x + bodyW * 0.05f, c.y - bodyH * 0.85f)
        lineTo(c.x + bodyW * 0.18f, c.y - bodyH * 0.40f)
        close()
    }
    drawPath(dorsal, pal.fin.copy(alpha = alpha))
    // גוף
    drawOval(pal.body.copy(alpha = alpha), Offset(c.x - bodyW / 2f, c.y - bodyH / 2f), Size(bodyW, bodyH))
    pal.stripe?.let { s ->
        for (k in 0..1) {
            val sx = c.x - bodyW * 0.12f + k * bodyW * 0.24f
            drawOval(s.copy(alpha = alpha * 0.9f), Offset(sx - bodyW * 0.05f, c.y - bodyH * 0.45f), Size(bodyW * 0.1f, bodyH * 0.9f))
        }
    }
    // ברק עליון
    drawOval(Color.White.copy(alpha = alpha * 0.35f), Offset(c.x - bodyW * 0.2f, c.y - bodyH * 0.38f), Size(bodyW * 0.45f, bodyH * 0.22f))
    // עין
    drawCircle(Color.White.copy(alpha = alpha), bodyH * 0.16f, Offset(c.x + bodyW * 0.28f, c.y - bodyH * 0.08f))
    drawCircle(Color(0xFF10202A).copy(alpha = alpha), bodyH * 0.09f, Offset(c.x + bodyW * 0.30f, c.y - bodyH * 0.08f))
}

/** קבוצות בועות (ציור) שעולות לאט ומתנודדות, בגדלים שונים */
private fun DrawScope.drawBubbles(t: Float, art: List<androidx.compose.ui.graphics.ImageBitmap>) {
    for (i in 0 until BUBBLE_GROUPS) {
        val y = 1.1f - 1.25f * frac(h(i, 21) + t * (0.03f + 0.035f * h(i, 22)))
        val x = 0.04f + 0.92f * h(i, 23) + 0.012f * sin(t * 1.6f + i)
        val img = art[i % art.size]
        val hgt = size.height * (0.035f + 0.045f * h(i, 24))
        val wdt = hgt * img.width / img.height
        drawImage(
            img,
            dstOffset = androidx.compose.ui.unit.IntOffset((x * size.width - wdt / 2f).toInt(), (y * size.height - hgt / 2f).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(wdt.toInt().coerceAtLeast(1), hgt.toInt().coerceAtLeast(1)),
            alpha = 0.8f
        )
    }
    // ועוד כמה בועות קטנטנות בודדות
    val unit = size.minDimension * 0.006f
    for (i in 0 until BUBBLES) {
        val y = 1f - frac(h(i, 11) + t * (0.04f + 0.05f * h(i, 12)))
        val x = h(i, 13) + 0.012f * sin(t * 2f + i)
        val r = unit * (0.6f + 1.4f * h(i, 14))
        val c = Offset(x * size.width, y * size.height)
        drawCircle(Color.White.copy(alpha = 0.18f), r, c)
        drawCircle(Color.White.copy(alpha = 0.55f), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.25f))
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.25f, Offset(c.x - r * 0.35f, c.y - r * 0.35f))
    }
}

/**
 * אור השמש שנשבר בגלים ורוקד על הרצפה: רשת תאים בהירה ומתפתלת (כמו בקרקעית בריכה) שזזה כל הזמן, בפרספקטיבה (צפופה יותר לכיוון האופק),
 * רק בחצי התחתון של המסך ונמוגה כלפי מעלה. מתווספת באור (PLUS), כך שהיא רק מאירה ולא מכהה.
 */
@androidx.annotation.RequiresApi(33)
private object CausticShader {
    private const val SRC = """
uniform float2 res;
uniform float time;
uniform float2 maskScale;
uniform float useMask;
uniform float tintMode;
uniform shader floorMask;
float2 h2(float2 c) {
    return fract(sin(float2(dot(c, float2(127.1, 311.7)), dot(c, float2(269.5, 183.3)))) * 43758.5453);
}
// מרחק בין שתי הנקודות הקרובות (F2-F1): קטן על קווי הגבול בין התאים = רשת האור
float edge(float2 p, float t) {
    float2 ip = floor(p);
    float2 fp = p - ip;
    float f1 = 9.0;
    float f2 = 9.0;
    for (int y = -1; y <= 1; y++) {
        for (int x = -1; x <= 1; x++) {
            float2 o = float2(float(x), float(y));
            float2 h = h2(ip + o);
            float2 q = o + 0.5 + 0.4 * sin(float2(t * 0.9, t * 0.7) + 6.2831 * h) - fp;
            float d = length(q);
            if (d < f1) { f2 = f1; f1 = d; } else if (d < f2) { f2 = d; }
        }
    }
    return f2 - f1;
}
half4 main(float2 fc) {
    float fy = fc.y / res.y;
    float floorA = useMask > 0.5 ? float(floorMask.eval(fc * maskScale).a) : smoothstep(0.55, 0.75, fy);
    float mask = smoothstep(0.36, 0.62, fy) * floorA;
    if (mask <= 0.001) return half4(0.0);
    if (tintMode > 0.5) {
        float a = mask * 0.70;
        return half4(half3(0.16, 0.55, 1.0) * a, a);
    }
    float d = max(fy - 0.30, 0.04);
    float2 uv = float2((fc.x / res.x - 0.5) * 14.0 / d, 3.5 / d);
    float t = time;
    uv += float2(0.22 * sin(uv.y * 2.3 + t * 0.8) + 0.12 * sin(uv.y * 5.1 - t * 1.1),
                 0.22 * sin(uv.x * 2.1 + t * 0.9) + 0.12 * sin(uv.x * 4.7 + t * 1.2));
    float l1 = 1.0 - clamp(edge(uv, t) / 0.16, 0.0, 1.0);
    float l2 = 1.0 - clamp(edge(uv * 1.7 + float2(3.1, 1.3), t * 1.3) / 0.19, 0.0, 1.0);
    float v = clamp(pow(l1, 2.2) * 0.85 + pow(l2, 2.5) * 0.45, 0.0, 1.0);
    float a = v * mask * 0.6;
    return half4(half3(0.55, 0.95, 1.0) * a, a);
}
"""
    private val shader = android.graphics.RuntimeShader(SRC)
    private val webPaint = android.graphics.Paint().apply {
        shader = this@CausticShader.shader
        blendMode = android.graphics.BlendMode.PLUS
    }
    private val tintPaint = android.graphics.Paint().apply {
        shader = this@CausticShader.shader
        blendMode = android.graphics.BlendMode.COLOR
    }
    private val empty = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888)
    private var boundMask: android.graphics.Bitmap? = null

    fun draw(canvas: android.graphics.Canvas, w: Float, h: Float, t: Float, mask: android.graphics.Bitmap?, tint: Boolean) {
        if (w < 1f || h < 1f) return
        if (boundMask !== mask || boundMask == null) {
            val bmp = mask ?: empty
            shader.setInputShader(
                "floorMask",
                android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply {
                    filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
                }
            )
            boundMask = bmp
        }
        shader.setFloatUniform("res", w, h)
        shader.setFloatUniform("time", t)
        shader.setFloatUniform("useMask", if (mask != null) 1f else 0f)
        shader.setFloatUniform("maskScale", (mask?.width ?: 1) / w, (mask?.height ?: 1) / h)
        shader.setFloatUniform("tintMode", if (tint) 1f else 0f)
        canvas.drawRect(0f, h * 0.34f, w, h, if (tint) tintPaint else webPaint)
    }
}

/**
 * מסכת הרצפה (אלפא 0..1 ברזולוציה נמוכה, מטושטשת) לפי ניתוח התמונה, כדי שהצביעה ורשת האור יהיו רק על הרצפה
 * ולא על האלמוגים, הספסלים והקירות. בלי ניתוח: null (השיידר משתמש בחלק התחתון של התמונה).
 */
private fun buildFloorMask(floorAt: ((Float, Float) -> Boolean)?): android.graphics.Bitmap? {
    val f = floorAt ?: return null
    val gw = 128
    val gh = 80
    var a = FloatArray(gw * gh)
    var n = 0
    for (j in 0 until gh) for (i in 0 until gw) {
        val ok = runCatching { f((i + 0.5f) / gw, (j + 0.5f) / gh) }.getOrDefault(false)
        if (ok) { a[j * gw + i] = 1f; n++ }
    }
    if (n < 40) return null
    repeat(2) {
        val b = FloatArray(a.size)
        for (j in 0 until gh) for (i in 0 until gw) {
            var sum = 0f
            var c = 0
            for (dj in -1..1) for (di in -1..1) {
                val x = i + di
                val y = j + dj
                if (x in 0 until gw && y in 0 until gh) { sum += a[y * gw + x]; c++ }
            }
            b[j * gw + i] = sum / c
        }
        a = b
    }
    val px = IntArray(gw * gh) { ((a[it] * 255f).toInt().coerceIn(0, 255)) shl 24 }
    return android.graphics.Bitmap.createBitmap(px, gw, gh, android.graphics.Bitmap.Config.ARGB_8888)
}

/** כוכב ים על הרצפה: מיקום בעולם (0..1), גודל יחסי לגובה, סיבוב וגוון */
private class Starfish(val x: Float, val y: Float, val size: Float, val angle: Float, val hue: Int)

/**
 * שלושה כוכבי ים מפוזרים על הרצפה: אחד קרוב (גדול) ושניים רחוקים יותר (קטנים), רחוקים זה מזה.
 * הרצפה מגיעה מניתוח התמונה, כך שהם לא נוחתים על קיר, ספסל או פח.
 */
private fun placeStarfish(floorAt: ((Float, Float) -> Boolean)?): List<Starfish> {
    val gx = 48
    val gy = 32
    val cells = ArrayList<Pair<Float, Float>>()
    for (j in 0 until gy) for (i in 0 until gx) {
        val x = (i + 0.5f) / gx
        val y = (j + 0.5f) / gy
        if (x < 0.08f || x > 0.92f || y < 0.45f || y > 0.93f) continue
        val ok = floorAt?.let { f -> runCatching { f(x, y) && f(x - 0.03f, y) && f(x + 0.03f, y) && f(x, y + 0.025f) }.getOrDefault(false) } ?: (y > 0.66f)
        if (ok) cells.add(x to y)
    }
    if (cells.isEmpty()) return emptyList()
    val top = cells.minOf { it.second }
    val span = (0.95f - top).coerceAtLeast(0.1f)
    val rnd = kotlin.random.Random(cells.size * 31 + 7)
    // יעדים: קרוב באמצע-צד, ושניים רחוקים יותר משני צדדים
    val wants = listOf(
        (0.32f + 0.36f * rnd.nextFloat()) to (top + 0.82f * span),
        (0.15f + 0.25f * rnd.nextFloat()) to (top + 0.45f * span),
        (0.60f + 0.25f * rnd.nextFloat()) to (top + 0.30f * span)
    )
    val out = ArrayList<Starfish>()
    val colors = intArrayOf(0, 1, 2)
    for ((k, w) in wants.withIndex()) {
        val c = cells.filter { cc -> out.none { o -> kotlin.math.hypot(o.x - cc.first, (o.y - cc.second) * 1.8f) < 0.16f } }
            .minByOrNull { cc -> kotlin.math.hypot(cc.first - w.first, (cc.second - w.second) * 1.5f) } ?: continue
        val persp = ((c.second - top) / span).coerceIn(0.2f, 1f)
        out.add(Starfish(c.first, c.second, 0.022f + 0.032f * persp, rnd.nextFloat() * 72f, colors[k]))
    }
    return out
}

private fun DrawScope.drawStarfish(st: Starfish, art: List<androidx.compose.ui.graphics.ImageBitmap>) {
    val cx = st.x * size.width
    val cy = st.y * size.height
    val r = st.size * size.height
    // על רצפה: משטוח אנכי לפי הפרספקטיבה
    val squash = 0.55f
    val base = if (st.hue == 0) Color(0xFFFF7A2E) else Color(0xFFFF5A5F)
    val dark = if (st.hue == 0) Color(0xFFB8420F) else Color(0xFFA82A3A)
    val light = if (st.hue == 0) Color(0xFFFFC27A) else Color(0xFFFFA8A0)
    fun star(rad: Float): Path = Path().apply {
        for (k in 0 until 10) {
            val a = Math.toRadians((st.angle + k * 36f - 90f).toDouble())
            val rr = if (k % 2 == 0) rad else rad * 0.42f
            val px = cx + (kotlin.math.cos(a) * rr).toFloat()
            val py = cy + (kotlin.math.sin(a) * rr).toFloat() * squash
            if (k == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
    // צל רך מתחת
    drawOval(Color.Black.copy(alpha = 0.22f), Offset(cx - r * 1.05f, cy - r * squash * 0.75f), Size(r * 2.1f, r * squash * 1.9f))
    // הציור (ChatGPT): מסובב על הרצפה ומשוטח לפי הפרספקטיבה
    val img = art.getOrNull(st.hue)
    if (img != null) {
        val c = Offset(cx, cy)
        val d = r * 2.2f
        val dh = d * img.height / img.width
        scale(1f, squash, c) {
            rotate(st.angle, c) {
                drawImage(
                    img,
                    dstOffset = androidx.compose.ui.unit.IntOffset((cx - d / 2f).toInt(), (cy - dh / 2f).toInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(d.toInt().coerceAtLeast(1), dh.toInt().coerceAtLeast(1))
                )
            }
        }
        return
    }
    drawPath(star(r * 1.04f), dark)
    drawPath(star(r * 0.94f), base)
    drawPath(star(r * 0.55f), light.copy(alpha = 0.55f))
    // נקודות לאורך הזרועות
    for (k in 0 until 5) {
        val a = Math.toRadians((st.angle + k * 72f - 90f).toDouble())
        for (m in 1..3) {
            val rr = r * (0.25f + 0.2f * m)
            drawCircle(light.copy(alpha = 0.85f), r * 0.055f, Offset(cx + (kotlin.math.cos(a) * rr).toFloat(), cy + (kotlin.math.sin(a) * rr).toFloat() * squash))
        }
    }
    drawCircle(light, r * 0.12f, Offset(cx, cy))
}

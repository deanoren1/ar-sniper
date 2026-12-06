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
import kotlin.math.floor
import kotlin.math.sin

/**
 * רקע חי לעולם המים: רשת אור זזה על הרצפה (קאוסטיקה, בשיידר), דגים קטנים וצבעוניים שוחים מצד לצד, ובועות שעולות.
 * קישוט בלבד: מצויר מתחת למפלצות, בלי אזור פגיעה ובלי השפעה על המשחק.
 * שלוש שכבות עומק: רחוקים (קטנים, שקופים, איטיים) עד קרובים (גדולים יותר ומהירים).
 */
@Composable
fun UnderwaterFish(nowNanos: Long, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val t = nowNanos / 1e9f
        if (Build.VERSION.SDK_INT >= 33) {
            val w = size.width
            val hh = size.height
            drawIntoCanvas { CausticShader.draw(it.nativeCanvas, w, hh, t) }
        }
        drawBubbles(t)
        for (i in 0 until FISH_COUNT) drawFish(i, t)
    }
}

private const val FISH_COUNT = 11
private const val BUBBLES = 28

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

private fun DrawScope.drawFish(i: Int, t: Float) {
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
    val alpha = 0.45f + 0.2f * layer
    val pal = PALETTES[(i + cycle.toInt()) % PALETTES.size]
    val c = Offset(x * size.width, y * size.height)
    val tilt = 6f * sin(t * 1.3f + i)
    val wag = sin(t * (7f + 3f * h(i, 7)) + i) // תנועת זנב
    rotate(tilt, c) {
        scale(dir, 1f, c) {
            fishShape(c, len, wag, pal, alpha)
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

private fun DrawScope.drawBubbles(t: Float) {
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
 * אור השמש שנשבר בגלים ורוקד על הרצפה: רשת בהירה שזזה כל הזמן, בפרספקטיבה (צפופה יותר לכיוון האופק),
 * רק בחצי התחתון של המסך ונמוגה כלפי מעלה. מתווספת באור (PLUS), כך שהיא רק מאירה ולא מכהה.
 */
@androidx.annotation.RequiresApi(33)
private object CausticShader {
    private const val SRC = """
uniform float2 res;
uniform float time;
half4 main(float2 fc) {
    float fy = fc.y / res.y;
    float mask = smoothstep(0.40, 0.78, fy);
    if (mask <= 0.0) return half4(0.0);
    float d = max(fy - 0.30, 0.05);
    float2 uv = float2((fc.x / res.x - 0.5) * 1.6 / d, 0.55 / d);
    float tau = 6.28318;
    float2 p = mod(uv * tau, tau) - 250.0;
    float2 i = p;
    float c = 1.0;
    float inten = 0.005;
    float t = time * 0.45 + 23.0;
    for (int n = 0; n < 4; n++) {
        float tt = t * (1.0 - (3.5 / float(n + 1)));
        i = p + float2(cos(tt - i.x) + sin(tt + i.y), sin(tt - i.y) + cos(tt + i.x));
        c += 1.0 / length(float2(p.x / (sin(i.x + tt) / inten), p.y / (cos(i.y + tt) / inten)));
    }
    c /= 4.0;
    c = 1.17 - pow(c, 1.4);
    float v = clamp(pow(abs(c), 8.0), 0.0, 1.0);
    float a = v * mask * 0.38;
    return half4(half3(0.70, 0.90, 1.0) * a, a);
}
"""
    private val shader = android.graphics.RuntimeShader(SRC)
    private val paint = android.graphics.Paint().apply {
        shader = this@CausticShader.shader
        blendMode = android.graphics.BlendMode.PLUS
    }

    fun draw(canvas: android.graphics.Canvas, w: Float, h: Float, t: Float) {
        if (w < 1f || h < 1f) return
        shader.setFloatUniform("res", w, h)
        shader.setFloatUniform("time", t)
        canvas.drawRect(0f, h * 0.38f, w, h, paint)
    }
}

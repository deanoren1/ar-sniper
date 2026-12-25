package com.arsniper.ui.game

import android.graphics.Bitmap
import com.arsniper.game.progress.HandLook

/**
 * צובע את הרובה הראשי בצבע של הנשק שנבחר: רק החלקים הכתומים (הרובה והכפפות) מחליפים גוון.
 * האצבעות, החלקים הלבנים והאפורים והעדשה התכולה נשארים. כך לכל נשק יש את כל הזוויות ואת הטעינה, בלי להגדיל את האפליקציה.
 * אותו חישוב ב-docs/tools/weapon_tint_preview.py (לכוון שם צבעים לפני ששמים כאן)
 */
object WeaponTint {
    private class Tone(val hue: Float, val sat: Float, val value: Float)

    private fun tone(look: HandLook): Tone? = when (look) {
        HandLook.Red -> Tone(354f, 1.05f, 0.95f)
        HandLook.Green -> Tone(92f, 0.95f, 0.92f)
        HandLook.Blue -> Tone(203f, 1f, 1f)
        HandLook.Yellow -> Tone(48f, 1f, 1.02f)
        HandLook.Orange, HandLook.Purple -> null
    }

    fun apply(source: Bitmap, look: HandLook): Bitmap {
        val t = tone(look) ?: return source
        val w = source.width
        val h = source.height
        val px = IntArray(w * h)
        source.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            if (c ushr 24 == 0) continue
            val r = (c shr 16) and 255
            val g = (c shr 8) and 255
            val b = c and 255
            // כתום: אדום הוא הגבוה ביותר
            if (r < g || r <= b) continue
            val mn = minOf(g, b)
            val d = r - mn
            val sat = d / r.toFloat()
            if (sat <= 0.30f) continue
            val hue = 60f * (g - b) / d
            if (hue <= -12f || hue >= 52f) continue
            val k = ((sat - 0.30f) / 0.25f).coerceAtMost(1f) * ((52f - hue) / 8f).coerceAtMost(1f)
            val s = (sat * t.sat).coerceAtMost(1f)
            val v = (r * t.value).coerceAtMost(255f)
            val hh = (t.hue + (hue.coerceIn(0f, 45f) - 22f) * 0.35f + 360f) % 360f / 60f
            px[i] = (c and 0xFF000000.toInt()) or
                (mix(r, 5f, hh, s, v, k) shl 16) or (mix(g, 3f, hh, s, v, k) shl 8) or mix(b, 1f, hh, s, v, k)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun mix(old: Int, n: Float, h: Float, s: Float, v: Float, k: Float): Int {
        val q = (n + h) % 6f
        val new = v - v * s * minOf(q, 4f - q).coerceIn(0f, 1f)
        return (old + (new - old) * k + 0.5f).toInt().coerceIn(0, 255)
    }
}

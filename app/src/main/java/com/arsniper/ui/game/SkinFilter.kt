package com.arsniper.ui.game

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Weapon skins as a filter (no Android classes, so it also runs on a computer: docs/tools/weapon_skin/README.md).
 * One 256x256 material picture per skin is laid on the coloured paint of ANY weapon sprite. A prepared mask says where the paint is
 * (fingers, lights, glass and metal stay). On top of the pattern: the light and shade of the painted sprite, rounded panels,
 * relief of the pattern itself, a trim line inside the edge, gloss, glow, and a matching tint of the metal.
 */
object SkinFilter {
    class Style(val trim: Int, val lite: Int, val dark: Int, val glow: Float, val relief: Float, val gloss: Float, val lava: Boolean = false)

    val STYLES: Map<String, Style> = mapOf(
        "skin_galaxy" to Style(0xB35CFF, 0xC9C4FF, 0x4A4482, 0.6f, 0.5f, 0.9f),
        "skin_arctic" to Style(0x2F8FE6, 0xD5F0FF, 0x4C7396, 0f, 0.8f, 0.7f),
        "skin_volcano" to Style(0xFF7A1A, 0x8A8088, 0x4A3A3C, 0.9f, 1.3f, 0.45f, lava = true),
        "skin_candy" to Style(0xFF4FA8, 0xFFE6F3, 0x8A4A78, 0f, 0.4f, 0.8f),
        "skin_jungle" to Style(0xE0A93A, 0xCFC9A0, 0x4B5A3A, 0f, 1.3f, 0.5f),
        "skin_gold" to Style(0xFFF0A0, 0xFFF6E0, 0x6A4A28, 0f, 1f, 1f)
    )

    const val TILE = 256
    private const val T2 = TILE * 2
    /** pattern pixels per sprite pixel */
    private const val SCALE = TILE / 170f

    /** the material, mirrored to 512x512 so it repeats without seams, with contrast and the slope of its relief ready */
    class Material(tile: IntArray, val style: Style) {
        val r = FloatArray(T2 * T2)
        val g = FloatArray(T2 * T2)
        val b = FloatArray(T2 * T2)
        val sx = FloatArray(T2 * T2)
        val sy = FloatArray(T2 * T2)

        init {
            fun curve(v: Int): Float { val c = v / 255f; return c + (c * c * (3 - 2 * c) - c) * 0.35f }
            val lum = FloatArray(T2 * T2)
            for (y in 0 until T2) for (x in 0 until T2) {
                val c = tile[(if (y < TILE) y else T2 - 1 - y) * TILE + (if (x < TILE) x else T2 - 1 - x)]
                val i = y * T2 + x
                r[i] = curve((c shr 16) and 255); g[i] = curve((c shr 8) and 255); b[i] = curve(c and 255)
                lum[i] = (((c shr 16) and 255) + ((c shr 8) and 255) + (c and 255)) / 765f
            }
            // slope over two pixels each way: soft enough not to sparkle
            for (y in 0 until T2) for (x in 0 until T2) {
                fun l(xx: Int, yy: Int) = lum[(yy and (T2 - 1)) * T2 + (xx and (T2 - 1))]
                val i = y * T2 + x
                sx[i] = (l(x + 1, y) + l(x + 2, y) - l(x - 1, y) - l(x - 2, y)) / 6f
                sy[i] = (l(x, y + 1) + l(x, y + 2) - l(x, y - 1) - l(x, y - 2)) / 6f
            }
        }
    }

    /** where the pattern hangs: the muzzle and direction (degrees) of the gun, and a point on each arm (x < 0: none) */
    class Pose(val gunX: Float, val gunY: Float, val degrees: Float, val leftX: Float = -1f, val leftY: Float = -1f, val rightX: Float = -1f, val rightY: Float = -1f)

    private fun step(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

    /** two passes of a box blur, in place */
    private fun blur(a: FloatArray, w: Int, h: Int, rad: Int, tmp: FloatArray) {
        val k = 1f / (2 * rad + 1)
        repeat(2) {
            for (y in 0 until h) {
                val o = y * w
                var s = a[o] * (rad + 1)
                for (x in 1..rad) s += a[o + min(x, w - 1)]
                for (x in 0 until w) { tmp[o + x] = s * k; s += a[o + min(x + rad + 1, w - 1)] - a[o + max(x - rad, 0)] }
            }
            for (x in 0 until w) {
                var s = tmp[x] * (rad + 1)
                for (y in 1..rad) s += tmp[min(y, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = s * k; s += tmp[min(y + rad + 1, h - 1) * w + x] - tmp[max(y - rad, 0) * w + x] }
            }
        }
    }

    private val SHADE = FloatArray(512) { (it / 511f * 1.35f).pow(1.7f) }
    /** the panel is darker at its very edge (by distance, in 1/8 pixel) */
    private val EDGE = FloatArray(321) { 1f - 0.5f * exp(-it / 28f) }
    private val SPEC = FloatArray(1025) { val s = it / 1024f; 0.34f * s.pow(45) + 0.07f * s.pow(9) }

    /**
     * Paints [px] (ARGB, not premultiplied, w x h) in place.
     * [mask] is (hw) x (2*hh) at half size: top = amount of paint, bottom = body (0 gun, 64 fingers, 128 left arm, 255 right arm).
     */
    fun apply(px: IntArray, w: Int, h: Int, mask: IntArray, hw: Int, hh: Int, mat: Material, pose: Pose) {
        val st = mat.style
        val n = hw * hh
        val m = FloatArray(n) { (mask[it] and 255) / 255f }
        val tmp = FloatArray(n)
        // distance (in full pixels) from the edge of the panel
        val sm = m.copyOf()
        blur(sm, hw, hh, 1, tmp)
        val d = FloatArray(n)
        for (i in 0 until n) d[i] = if (sm[i] > 0.5f) 40f else 0f
        for (y in 0 until hh) for (x in 0 until hw) { val i = y * hw + x; if (d[i] > 0f) {
            var v = d[i]
            if (x > 0) v = min(v, d[i - 1] + 2f)
            if (y > 0) { v = min(v, d[i - hw] + 2f); if (x > 0) v = min(v, d[i - hw - 1] + 2.83f); if (x < hw - 1) v = min(v, d[i - hw + 1] + 2.83f) }
            d[i] = v
        } }
        for (y in hh - 1 downTo 0) for (x in hw - 1 downTo 0) { val i = y * hw + x; if (d[i] > 0f) {
            var v = d[i]
            if (x < hw - 1) v = min(v, d[i + 1] + 2f)
            if (y < hh - 1) { v = min(v, d[i + hw] + 2f); if (x < hw - 1) v = min(v, d[i + hw + 1] + 2.83f); if (x > 0) v = min(v, d[i + hw - 1] + 2.83f) }
            d[i] = v
        } }
        // pillow: height of the panel over its edge
        val hg = FloatArray(n) { 1f - exp(-d[it] / 7f) }
        blur(hg, hw, hh, 1, tmp)
        val gxs = FloatArray(n)
        val gys = FloatArray(n)
        for (y in 0 until hh) for (x in 0 until hw) {
            val i = y * hw + x
            if (m[i] < 0.01f) continue
            gxs[i] = (hg[y * hw + min(x + 1, hw - 1)] - hg[y * hw + max(x - 1, 0)]) * 0.25f
            gys[i] = (hg[min(y + 1, hh - 1) * hw + x] - hg[max(y - 1, 0) * hw + x]) * 0.25f
        }
        // the trim line only on panels wide enough for it
        val big = FloatArray(n) { if (d[it] > 12.5f) 1f else 0f }
        blur(big, hw, hh, 5, tmp)
        for (i in 0 until n) big[i] = step(big[i], 0.02f, 0.12f)
        // light of the painted sprite: how bright this place is, compared with its surroundings and with the whole paint
        val v = FloatArray(n)
        val hist = IntArray(256)
        var cnt = 0
        for (y in 0 until hh) for (x in 0 until hw) {
            val i = y * hw + x
            if (m[i] > 0.5f) {
                val c = px[min(y * 2, h - 1) * w + min(x * 2, w - 1)]
                val q = max((c shr 16) and 255, max((c shr 8) and 255, c and 255))
                v[i] = q / 255f
                if (m[i] > 0.9f) { hist[q]++; cnt++ }
            }
        }
        var ref = 200
        if (cnt > 0) { var s = 0; for (q in 0..255) { s += hist[q]; if (s >= cnt * 0.7f) { ref = max(q, 40); break } } }
        val wt = FloatArray(n) { if (m[it] > 0.5f) 1f else 0f }
        blur(v, hw, hh, 6, tmp); blur(wt, hw, hh, 6, tmp)
        for (i in 0 until n) v[i] = if (wt[i] > 0.01f) v[i] / wt[i] else 1f

        val t = Math.toRadians(pose.degrees.toDouble())
        val cs = cos(t).toFloat()
        val sn = sin(t).toFloat()
        val trimR = ((st.trim shr 16) and 255) / 255f; val trimG = ((st.trim shr 8) and 255) / 255f; val trimB = (st.trim and 255) / 255f
        fun norm(c: Int): FloatArray { val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255; val k = max(r, max(g, b)).toFloat(); return floatArrayOf(r / k, g / k, b / k) }
        val lite = norm(st.lite); val dark = norm(st.dark)
        val liteV = if (st.lava) 0.65f else 1f
        // light from the upper left
        val ll = sqrt(0.45f * 0.45f + 0.65f * 0.65f + 0.62f * 0.62f)
        val lx = -0.45f / ll; val ly = -0.65f / ll; val lz = 0.62f / ll
        val hl = sqrt(lx * lx + ly * ly + (lz + 1) * (lz + 1))
        val hx = lx / hl; val hy = ly / hl; val hz = (lz + 1) / hl
        val rel = st.relief * 0.75f * 3f * 1.6f
        // glow, collected at quarter size
        val qw = (w + 3) / 4; val qh = (h + 3) / 4
        val gl = if (st.glow > 0f) Array(3) { FloatArray(qw * qh) } else null

        for (y in 0 until h) {
            val y0 = min(y shr 1, hh - 1)
            val y1 = if (y and 1 == 1) min(y0 + 1, hh - 1) else y0
            for (x in 0 until w) {
                val o = y * w + x
                val c = px[o]
                val a = c ushr 24
                if (a < 8) continue
                val x0 = min(x shr 1, hw - 1)
                val x1 = if (x and 1 == 1) min(x0 + 1, hw - 1) else x0
                val i0 = y0 * hw + x0; val i1 = y0 * hw + x1; val i2 = y1 * hw + x0; val i3 = y1 * hw + x1
                var paint = (m[i0] + m[i1] + m[i2] + m[i3]) * 0.25f
                val r = ((c shr 16) and 255) / 255f; val g = ((c shr 8) and 255) / 255f; val b = (c and 255) / 255f
                val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
                val sat = if (mx > 0f) (mx - mn) / mx else 0f
                val body = mask[n + i0] and 255
                val finger = body in 32..95
                // the half-size mask is soft: a grey pixel at the edge is metal, a coloured one is paint
                if (paint > 0.02f && paint < 0.98f) paint = (paint * (0.45f + 1.3f * step(sat, 0.12f, 0.5f)) * 1.15f).coerceIn(0f, 1f)
                var or = r; var og = g; var ob = b
                // a finger tip that was lit by the orange of the weapon goes back to the colour of skin
                if (finger && paint < 0.02f && sat > 0.6f && mx > 0.55f && r > g && g > b) {
                    val k = min(1f, (sat - 0.6f) / 0.12f) * min(1f, (mx - 0.55f) / 0.15f)
                    val mid = (g - mn) / max(mx - mn, 0.001f)
                    val lo = mx * 0.46f
                    og += (lo + (mx - lo) * (mid * 0.75f + 0.05f) - og) * k; ob += (lo - ob) * k
                }
                if (paint < 0.99f && !finger) {
                    // leftover of the old colour around a panel
                    val near = max(m[i0], max(m[i3], sm[i0]))
                    if (near > 0.03f && sat > 0.16f) {
                        val k = min(1f, (sat - 0.16f) / 0.12f) * min(1f, near * 6f)
                        val q = mn * 0.9f
                        or += (q - or) * k; og += (q - og) * k; ob += (q - ob) * k
                    }
                    // grey metal takes a hint of the skin's colour
                    val grey = ((0.34f - sat) / 0.12f).coerceIn(0f, 1f)
                    if (grey > 0f) {
                        val lt = step(mx, 0.55f, 0.8f)
                        val k = grey * (0.75f * lt + 0.42f * (1 - lt))
                        val q = max(or, max(og, ob)) * (1f - (1f - liteV) * lt)
                        or += (q * (lite[0] * lt + dark[0] * (1 - lt)) - or) * k
                        og += (q * (lite[1] * lt + dark[1] * (1 - lt)) - og) * k
                        ob += (q * (lite[2] * lt + dark[2] * (1 - lt)) - ob) * k
                    }
                }
                if (paint > 0.01f) {
                    val u: Float; val vv: Float
                    var along = 0f
                    if (body >= 191 && pose.rightX >= 0f) { u = x - pose.rightX + 60f; vv = y - pose.rightY + 90f }
                    else if (body in 96..190 && pose.leftX >= 0f) { u = x - pose.leftX + 100f; vv = y - pose.leftY + 40f }
                    else {
                        val dx = x - pose.gunX; val dy = y - pose.gunY
                        u = dx * cs + dy * sn + 51f; vv = -dx * sn + dy * cs; along = vv
                    }
                    val dd = (d[i0] + d[i1] + d[i2] + d[i3]) * 0.25f
                    val gx = (gxs[i0] + gxs[i1] + gxs[i2] + gxs[i3]) * 0.25f
                    val gy = (gys[i0] + gys[i1] + gys[i2] + gys[i3]) * 0.25f
                    // the pattern, smoothly sampled, bending over the edge of the panel
                    val pu = (u - gx * 14f) * SCALE + 8 * T2; val pv = (vv - gy * 14f) * SCALE + 8 * T2
                    val iu = pu.toInt(); val iv = pv.toInt(); val fu = pu - iu; val fv = pv - iv
                    val ta = (iv and (T2 - 1)) * T2; val tb = ((iv + 1) and (T2 - 1)) * T2; val ua = iu and (T2 - 1); val ub = (iu + 1) and (T2 - 1)
                    val w0 = (1 - fu) * (1 - fv); val w1 = fu * (1 - fv); val w2 = (1 - fu) * fv; val w3 = fu * fv
                    val tr = mat.r[ta + ua] * w0 + mat.r[ta + ub] * w1 + mat.r[tb + ua] * w2 + mat.r[tb + ub] * w3
                    val tg = mat.g[ta + ua] * w0 + mat.g[ta + ub] * w1 + mat.g[tb + ua] * w2 + mat.g[tb + ub] * w3
                    val tl = mat.b[ta + ua] * w0 + mat.b[ta + ub] * w1 + mat.b[tb + ua] * w2 + mat.b[tb + ub] * w3
                    val sx = mat.sx[ta + ua] * w0 + mat.sx[ta + ub] * w1 + mat.sx[tb + ua] * w2 + mat.sx[tb + ub] * w3
                    val sy = mat.sy[ta + ua] * w0 + mat.sy[ta + ub] * w1 + mat.sy[tb + ua] * w2 + mat.sy[tb + ub] * w3
                    // slope of the relief back on the screen
                    val onGun = body < 96
                    val rx = if (onGun) sx * cs - sy * sn else sx
                    val ry = if (onGun) sx * sn + sy * cs else sy
                    var nx = -(gx * 8f + rx * rel); var ny = -(gy * 8f + ry * rel)
                    val nl = 1f / sqrt(nx * nx + ny * ny + 1f)
                    nx *= nl; ny *= nl
                    val dif = max(0f, nx * lx + ny * ly + nl * lz)
                    val sp = (nx * hx + ny * hy + nl * hz).coerceIn(0f, 1f)
                    val shade = SHADE[min(511, (min(mx * 255f / ref, 1.35f) / 1.35f * 511f).toInt())] * (0.55f + 0.45f * mx / max(v[i0], 0.05f)).coerceIn(0.4f, 1.3f)
                    val lit = shade * EDGE[(dd * 8f).toInt().coerceAtMost(320)] * (0.45f + 0.72f * dif / lz) * (1.12f - 0.22f * (along / 330f).coerceIn(0f, 1f))
                    var pr = tr * lit; var pg = tg * lit; var pb = tl * lit
                    val bg = big[i0]
                    val line = step(dd, 2.6f, 3.6f) * (1 - step(dd, 4.8f, 5.8f)) * bg * 0.8f
                    if (line > 0f) {
                        val q = (lit * 1.15f).coerceIn(0.25f, 1.25f)
                        pr += (trimR * q - pr) * line; pg += (trimG * q - pg) * line; pb += (trimB * q - pb) * line
                    }
                    val groove = 1f - 0.35f * step(dd, 5.2f, 6.2f) * (1 - step(dd, 6.8f, 8.6f)) * bg
                    pr *= groove; pg *= groove; pb *= groove
                    val shine = st.gloss * SPEC[(sp * 1024f).toInt()] * min(shade, 1.1f)
                    pr += shine; pg += shine; pb += shine
                    // the white shine of the painted sprite
                    val white = ((0.72f - sat) / 0.3f).coerceIn(0f, 1f) * ((mx - 0.82f) / 0.18f).coerceIn(0f, 1f) * 0.55f * min(st.gloss, 1f)
                    pr += (1 - pr) * white; pg += (1 - pg) * white; pb += (1 - pb) * white
                    if (gl != null) {
                        var e = if (st.lava) ((tr - 0.62f) / 0.3f).coerceIn(0f, 1f) * ((tr - tl - 0.3f) / 0.3f).coerceIn(0f, 1f)
                        else (((tr + tg + tl) / 3f - 0.62f) / 0.25f).coerceIn(0f, 1f)
                        e *= (1 - line) * step(dd, 0f, 3f)
                        if (e > 0f) {
                            pr = max(pr, tr * e * 1.05f); pg = max(pg, tg * e * 1.05f); pb = max(pb, tl * e * 1.05f)
                            val qi = (y shr 2) * qw + (x shr 2)
                            gl[0][qi] += tr * e * paint / 16f; gl[1][qi] += tg * e * paint / 16f; gl[2][qi] += tl * e * paint / 16f
                        }
                    }
                    or += (pr - or) * paint; og += (pg - og) * paint; ob += (pb - ob) * paint
                }
                px[o] = (a shl 24) or ((or.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 16) or ((og.coerceIn(0f, 1f) * 255f + 0.5f).toInt() shl 8) or (ob.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
            }
        }
        if (gl != null) {
            val tq = FloatArray(qw * qh)
            for (k in 0..2) blur(gl[k], qw, qh, 1, tq)
            for (y in 0 until h) {
                val fy = max(0f, (y - 1.5f) / 4f); val y0 = min(fy.toInt(), qh - 1); val y1 = min(y0 + 1, qh - 1); val wy = fy - y0
                for (x in 0 until w) {
                    val c = px[y * w + x]
                    if (c ushr 24 < 8) continue
                    val fx = max(0f, (x - 1.5f) / 4f); val x0 = min(fx.toInt(), qw - 1); val x1 = min(x0 + 1, qw - 1); val wx = fx - x0
                    val a0 = y0 * qw + x0; val a1 = y0 * qw + x1; val a2 = y1 * qw + x0; val a3 = y1 * qw + x1
                    val k0 = (1 - wx) * (1 - wy); val k1 = wx * (1 - wy); val k2 = (1 - wx) * wy; val k3 = wx * wy
                    fun s(q: FloatArray) = (q[a0] * k0 + q[a1] * k1 + q[a2] * k2 + q[a3] * k3) * st.glow * 255f
                    val r = s(gl[0]); val g = s(gl[1]); val b = s(gl[2])
                    if (r + g + b < 2f) continue
                    px[y * w + x] = (c and 0xFF000000.toInt()) or (min(255, ((c shr 16) and 255) + r.toInt()) shl 16) or
                        (min(255, ((c shr 8) and 255) + g.toInt()) shl 8) or min(255, (c and 255) + b.toInt())
                }
            }
        }
    }
}

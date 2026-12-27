package com.arsniper.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.arsniper.game.engine.Weapon

/**
 * מה שיוצא מהנשק, בגוף ראשון: ההבזק על הלוע, מה שעף (מצויר מאחור, טס פנימה אל הכוונת וקטן) והפגיעה.
 * רק ציור: הנזק והדיוק לא תלויים בו. הציורים ב-assets/shot/<id>_{fly,flash,hit}.webp (docs/tools/weapon3d/shotcut.py).
 * ציור ה-fly: הראש באמצע הקצה העליון, השובל יורד ממנו אל השחקן.
 */
class ShotArt private constructor(private val style: Style, val flash: ImageBitmap, private val fly: ImageBitmap, private val hit: ImageBitmap) {
    /**
     * beam = קרן מהלוע עד המטרה במקום גוף שעף. seconds = זמן התעופה (או חיי הקרן). arc = גובה הקשת (שבר מגובה המסך).
     * near/far = גובה הציור ליד הלוע וליד המטרה. hit = גודל הפגיעה. spin = מעלות שהפגיעה מסתובבת
     */
    class Style(
        val seconds: Float, val near: Float, val far: Float, val hit: Float,
        val beam: Boolean = false, val arc: Float = 0f, val spin: Float = 0f, val hitSeconds: Float = 0.22f, val flash: Float = 0.30f
    )

    private class Shot(val from: Offset, val to: Offset, val born: Float)

    private val shots = ArrayList<Shot>()
    private var lastSince = Float.MAX_VALUE
    /** מיקום הלוע בפיקסלים, מתעדכן בכל ציור של הנשק */
    var muzzle: Offset? = null
    val flashScale get() = style.flash

    fun draw(scope: DrawScope, since: Float, target: Offset?, now: Float) {
        val m = muzzle
        if (since < lastSince && since < 0.1f && target != null && m != null) {
            if (shots.size >= MAX_SHOTS) shots.removeAt(0)
            shots.add(Shot(m, Offset(target.x * scope.size.width, target.y * scope.size.height), now - since))
        }
        lastSince = since
        shots.removeAll { now - it.born > style.seconds + style.hitSeconds || now < it.born - 1f }
        for (s in shots) scope.drawShot(s, (now - s.born).coerceAtLeast(0f))
    }

    private fun DrawScope.drawShot(s: Shot, age: Float) {
        val h = size.height
        val dx = s.to.x - s.from.x
        val dy = s.to.y - s.from.y
        val length = kotlin.math.sqrt(dx * dx + dy * dy)
        if (style.beam) {
            if (age < style.seconds && length > h * 0.03f) {
                val u = age / style.seconds
                // הקרן מגיעה למטרה כמעט מיד, ואז דועכת
                val reach = (age / 0.05f).coerceIn(0.35f, 1f)
                val head = Offset(s.from.x + dx * reach, s.from.y + dy * reach)
                val w = minOf(length * fly.width / fly.height, h * style.near)
                sprite(fly, head, Math.toDegrees(kotlin.math.atan2(dx, -dy).toDouble()).toFloat(), w, length * reach, 0f, 1f - u * u)
            }
            val t = (age - 0.05f) / style.hitSeconds
            if (t in 0f..1f) burst(s.to, t)
            return
        }
        if (age < style.seconds) {
            val u = age / style.seconds
            // פרספקטיבה: מה שמתרחק במהירות קבועה זז מהר ליד השחקן ולאט ככל שהוא רחוק, ובאותו יחס גם קטן
            val q = depth(u)
            val bend = kotlin.math.sin(Math.PI.toFloat() * q) * style.arc * h
            val head = Offset(s.from.x + dx * q, s.from.y + dy * q - bend)
            val angle = Math.toDegrees(kotlin.math.atan2(dx, -dy).toDouble()).toFloat()
            val full = h * (style.near + (style.far - style.near) * q)
            // השובל נפתח מהלוע: הוא לא ארוך יותר מהדרך שכבר נעשתה, אחרת הוא נשפך על הנשק ועל הידיים
            val high = minOf(full, length * q + bend + h * 0.02f)
            sprite(fly, head, angle, full * fly.width / fly.height * kotlin.math.sqrt(high / full), high, 0f, (u / 0.12f).coerceIn(0.3f, 1f))
        } else burst(s.to, (age - style.seconds) / style.hitSeconds)
    }

    private fun depth(u: Float) = u * (1f + DEPTH) / (1f + DEPTH * u)

    private fun DrawScope.burst(at: Offset, t: Float) {
        val grow = 0.55f + 0.45f * (1f - (1f - t) * (1f - t))
        val s = size.height * style.hit * grow
        sprite(hit, at, style.spin * t, s, s, 0.5f, if (t < 0.45f) 1f else (1f - t) / 0.55f)
    }

    /** pivotY: איפה הנקודה at בתוך הציור (0 = הקצה העליון, 0.5 = האמצע) */
    private fun DrawScope.sprite(img: ImageBitmap, at: Offset, angle: Float, w: Float, h: Float, pivotY: Float, alpha: Float) {
        if (w < 1f || h < 1f) return
        rotate(angle, at) {
            drawImage(
                image = img, srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
                dstOffset = IntOffset((at.x - w / 2f).toInt(), (at.y - h * pivotY).toInt()),
                dstSize = IntSize(w.toInt(), h.toInt()), alpha = alpha.coerceIn(0f, 1f)
            )
        }
    }

    companion object {
        const val DIR = "shot"
        private const val MAX_SHOTS = 6
        private const val DEPTH = 1.6f

        private val STYLES = mapOf(
            "assault_rifle" to Style(0.14f, 0.36f, 0.10f, 0.17f),
            "smg" to Style(0.11f, 0.26f, 0.07f, 0.12f, hitSeconds = 0.16f, flash = 0.24f),
            "shotgun" to Style(0.13f, 0.34f, 0.20f, 0.24f),
            "frost_cannon" to Style(0.18f, 0.42f, 0.14f, 0.26f, hitSeconds = 0.28f),
            "pulse_rifle" to Style(0.13f, 0.32f, 0.10f, 0.15f, hitSeconds = 0.18f, flash = 0.26f),
            "bio_rifle" to Style(0.18f, 0.40f, 0.14f, 0.24f, hitSeconds = 0.30f),
            "flamethrower" to Style(0.24f, 0.34f, 0f, 0.20f, beam = true, flash = 0.24f),
            "minigun" to Style(0.10f, 0.22f, 0f, 0.13f, beam = true, hitSeconds = 0.15f, flash = 0.24f),
            "rocket_pod" to Style(0.24f, 0.44f, 0.16f, 0.32f, hitSeconds = 0.32f),
            "grenade_launcher" to Style(0.26f, 0.34f, 0.11f, 0.32f, arc = 0.07f, hitSeconds = 0.32f),
            "mortar" to Style(0.30f, 0.42f, 0.14f, 0.38f, arc = 0.10f, hitSeconds = 0.34f),
            "rocket_launcher" to Style(0.28f, 0.52f, 0.17f, 0.42f, hitSeconds = 0.36f),
            "portal_gun" to Style(0.18f, 0.40f, 0.14f, 0.26f, spin = 160f, hitSeconds = 0.34f),
            "tesla_blaster" to Style(0.20f, 0.34f, 0f, 0.24f, beam = true),
            "time_freezer" to Style(0.18f, 0.17f, 0f, 0.18f, beam = true, flash = 0.26f),
            "gravity_gun" to Style(0.22f, 0.42f, 0.15f, 0.28f, spin = 120f, hitSeconds = 0.34f),
            "shield_projector" to Style(0.18f, 0.38f, 0.13f, 0.25f, hitSeconds = 0.28f),
            "drone_launcher" to Style(0.24f, 0.32f, 0.12f, 0.20f)
        )

        /** null = אין ציורים לנשק הזה, ואז נשאר קו הירי הישן */
        fun load(context: Context, item: String?): ShotArt? {
            val style = STYLES[item ?: return null] ?: return null
            fun read(kind: String) = try {
                context.assets.open("$DIR/${item}_$kind.webp").use { s ->
                    BitmapFactory.decodeStream(s, null, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })?.asImageBitmap()
                }
            } catch (e: Exception) { null }
            return ShotArt(style, read("flash") ?: return null, read("fly") ?: return null, read("hit") ?: return null)
        }
    }
}

/** היריות עצמן: מתחת לשכבת הנשק, כדי שייצאו מאחורי הקנה ולא ידהו יחד איתו כשהוא נעשה שקוף */
@Composable
fun ShotLayer(art: WeaponArt, weapon: Weapon, nowNanos: Long, target: Offset?, modifier: Modifier = Modifier) {
    val shot = art.shot ?: return
    Canvas(modifier.fillMaxSize()) { shot.draw(this, weapon.sinceShot, target, nowNanos / 1e9f) }
}

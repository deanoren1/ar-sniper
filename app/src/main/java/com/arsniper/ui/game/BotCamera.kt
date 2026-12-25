package com.arsniper.ui.game

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import com.arsniper.StageTest
import com.arsniper.game.engine.Occlusion
import com.arsniper.game.engine.SceneContext
import com.arsniper.game.model.Enemy
import com.arsniper.game.model.EnemyKind
import com.arsniper.game.model.Vec2
import java.io.File

/**
 * המצלמה של השחקן האוטומטי: תקריב של כל מחבוא ברגע שהמפלצת בחוץ, וגם של מפלצת שעוברת מאחורי עצם.
 * מהתקריבים נבנה לוח אחד, ורואים בו מיד מי חתוכה, מרחפת או נראית דרך עצם. עובד רק ב-stagetest play.
 */
object BotCamera {
    private const val PER_PLACE = 2
    private const val STEADY_FRAMES = 2
    private const val HOLD_FRAMES = 14
    private const val HALF_VIEW_RADII = 2.7f

    private val taken = HashMap<String, Int>()
    private val steady = HashMap<Int, Int>()
    private var held = 0
    private var busy = false

    fun reset() { taken.clear(); steady.clear(); held = 0; busy = false }

    private fun placeOf(e: Enemy, scene: SceneContext?): String? {
        val spot = e.spot
        if (e.kind == EnemyKind.Window || e.kind == EnemyKind.Peek) {
            if (spot == null || e.exposure < 0.9f) return null
            val way = if (e.kind == EnemyKind.Window) "window" else if (e.hidePos.y != e.peekPos.y) "rise" else "side"
            return "$way${spot.id}"
        }
        if (e.kind != EnemyKind.Open || scene == null) return null
        return Occlusion.nearerSpots(scene, e).firstOrNull()?.let { "behind${it.id}" }
    }

    /** נקרא בכל פריים. true = יש מפלצת שעוד לא צולמה, ולא יורים עד שהיא מצולמת */
    fun step(context: Context, enemies: List<Enemy>, scene: SceneContext?, toScreen: (Vec2) -> Vec2, zoom: Float): Boolean {
        val window = activity(context)?.window ?: return false
        val view = window.decorView
        val w = view.width
        val h = view.height
        if (w == 0 || h == 0) return false
        for (e in enemies) {
            if (!e.isAlive) continue
            val place = placeOf(e, scene)
            if (place == null || (taken[place] ?: 0) >= (if (place.startsWith("behind")) 1 else PER_PLACE)) { steady.remove(e.id); continue }
            val at = toScreen(e.position)
            if (at.x !in 0.04f..0.96f || at.y !in 0.04f..0.98f) continue
            val n = (steady[e.id] ?: 0) + 1
            steady[e.id] = n
            if (n < STEADY_FRAMES || busy) return hold()
            val half = (HALF_VIEW_RADII * e.radius * zoom * h).toInt().coerceIn(60, h / 2)
            val cx = (at.x * w).toInt().coerceIn(half, w - half)
            val cy = (at.y * h).toInt().coerceIn(half, h - half)
            shoot(context, window, Rect(cx - half, cy - half, cx + half, cy + half), place)
            return hold()
        }
        held = 0
        return false
    }

    /** ירייה של מפלצת בשלושה מרחקים: רחוק, באמצע וקרוב */
    fun shots(context: Context, shots: List<com.arsniper.game.engine.Shot>, time: Float, arena: String?, toScreen: (Vec2) -> Vec2) {
        val window = activity(context)?.window ?: return
        val w = window.decorView.width
        val h = window.decorView.height
        if (w == 0 || busy) return
        for (s in shots) {
            if (!s.launched(time) || s.harmless) continue
            val p = s.progressAt(time)
            val phase = if (p in 0.15f..0.35f) 1 else if (p in 0.5f..0.65f) 2 else if (p in 0.8f..0.93f) 3 else continue
            val place = "shot${ShotLook.of(s.kind, arena)?.name ?: s.kind.name}$phase"
            if ((taken[place] ?: 0) >= PER_PLACE) continue
            val at = toScreen(s.posAt(time))
            val half = (h * 0.3f).toInt()
            val cx = (at.x * w).toInt().coerceIn(half, w - half)
            val cy = (at.y * h).toInt().coerceIn(half, h - half)
            shoot(context, window, Rect(cx - half, cy - half, cx + half, cy + half), place)
            return
        }
    }

    /** לא מחכים לנצח: מפלצת שלא הצלחנו לצלם לא עוצרת את הבדיקה */
    private fun hold(): Boolean { held++; return held % (HOLD_FRAMES * 3) < HOLD_FRAMES }

    private fun shoot(context: Context, window: android.view.Window, area: Rect, place: String) {
        busy = true
        val count = (taken[place] ?: 0) + 1
        taken[place] = count
        val out = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(window, area, out, { result ->
                busy = false
                if (result == PixelCopy.SUCCESS) Thread {
                    try {
                        val dir = File(context.getExternalFilesDir(null), "botshots").apply { mkdirs() }
                        File(dir, "${StageTest.world}_${StageTest.stage}_${place}_$count.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    } catch (_: Exception) {
                    }
                }.start()
            }, Handler(Looper.getMainLooper()))
        } catch (_: Exception) {
            busy = false
        }
    }

    /** המסך כולו, רגע אחרי שיכולת הופעלה (פעמיים לכל יכולת) */
    fun wide(context: Context, name: String) {
        val n = (taken["wide$name"] ?: 0) + 1
        if (n > 2) return
        taken["wide$name"] = n
        val window = activity(context)?.window ?: return
        Handler(Looper.getMainLooper()).postDelayed({
            val view = window.decorView
            if (view.width == 0) return@postDelayed
            val out = Bitmap.createBitmap(960, 960 * view.height / view.width, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(window, null, out, { result ->
                    if (result == PixelCopy.SUCCESS) Thread {
                        val dir = File(context.getExternalFilesDir(null), "botwide").apply { mkdirs() }
                        runCatching { File(dir, "${StageTest.world}_${StageTest.stage}_${name}_$n.jpg").outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
                    }.start()
                }, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {
            }
        }, if (n == 1) 350L else 1500L)
    }

    private fun activity(context: Context): Activity? {
        var c: Context? = context
        while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
        return null
    }
}

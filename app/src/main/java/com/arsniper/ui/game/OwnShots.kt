package com.arsniper.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.arsniper.game.engine.ShotKind
import java.util.concurrent.ConcurrentHashMap

/** קליע של מפלצת מסוימת. cx, cy = מרכז הגוף של הקליע בתמונה, dia = קוטרו; trailDeg = לאן השובל פונה בציור */
class OwnShot(
    val image: ImageBitmap, val trailDeg: Float, val hit: String, val color: Color,
    val cx: Float, val cy: Float, val dia: Float
) {
    companion object {
        /** בלי שובל: מסתובב סביב עצמו */
        const val SPIN = 9000f
        /** בלי שובל: נשאר זקוף ומתנדנד */
        const val UP = 9001f
    }
}

/**
 * לכל מפלצת מצויר קליע משלה בגיליון (שורה 7, עמודה 4). הקליעים נחתכו ל-assets/ownshot ב-docs/tools/ownshots.py,
 * ו-index.txt מתאר כל אחד: שם, כיוון השובל, מה קורה כשהוא פוגע במסך, צבע, מרכז וקוטר.
 * מפלצת בלי קליע כזה: הקליע הרגיל של העולם.
 */
object OwnShots {
    @Volatile private var sprites: MonsterSprites? = null
    private val cache = ConcurrentHashMap<String, OwnShot>()

    fun of(enemyId: Int): OwnShot? {
        if (enemyId < 0) return null
        return cache[sprites?.forEnemy(enemyId)?.sheetName ?: return null]
    }

    /** טוען את הקליעים של מפלצות העולם (מחוץ לתהליכון הציור) */
    fun preload(context: Context, ms: MonsterSprites?) {
        sprites = null
        cache.clear()
        if (ms == null) return
        val names = ms.sheetNames()
        val lines = context.assets.open("ownshot/index.txt").bufferedReader().use { it.readLines() }
        for (line in lines) {
            val f = line.split(' ')
            if (f.size < 7 || f[0] !in names) continue
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val bmp = context.assets.open("ownshot/${f[0]}.webp").use { BitmapFactory.decodeStream(it, null, options) } ?: continue
            cache[f[0]] = OwnShot(
                bmp.asImageBitmap(),
                when (f[1]) { "spin" -> OwnShot.SPIN; "up" -> OwnShot.UP; else -> f[1].toFloat() },
                f[2], Color(0xFF000000 or f[3].toLong(16)), f[4].toFloat(), f[5].toFloat(), f[6].toFloat()
            )
        }
        sprites = ms
    }

    /** איזה אפקט פגיעה מראים על המסך: לפי הקליע של המפלצת, ואם אין לה: לפי הסוג */
    fun impactKind(own: OwnShot?, kind: ShotKind?): ShotKind? {
        if (own == null || kind == ShotKind.Burst || kind == ShotKind.Rocket || kind == ShotKind.Bomb) return kind
        return when (own.hit) {
            "splat" -> ShotKind.Gas
            "fire" -> ShotKind.Fire
            "boom" -> ShotKind.Rocket
            "orb" -> ShotKind.Orb
            "spike" -> ShotKind.Spike
            else -> ShotKind.Boulder // עצם קשה: הזכוכית נסדקת
        }
    }
}

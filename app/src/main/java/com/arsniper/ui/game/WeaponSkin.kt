package com.arsniper.ui.game

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * סקין על הנשק שביד: טוען את החומר של הסקין ואת המסכה של כל ציור (assets/weapon_skin), ומפעיל את SkinFilter.
 * סקין אחד מתאים לכל הנשקים. איך מכינים מסכות לנשק חדש: docs/tools/weapon_skin/README.md
 */
class WeaponSkin private constructor(private val assets: AssetManager, private val maskDir: String, private val material: SkinFilter.Material, private val anchors: List<FloatArray>) {

    /** null = אין מסכה לציור הזה (ואז הנשק נשאר בצבע שלו) */
    fun apply(source: Bitmap, name: String): Bitmap? = try {
        val mask = assets.open("$maskDir/$name").use { BitmapFactory.decodeStream(it) }
        if (mask == null) null else {
            val hw = mask.width
            val hh = mask.height / 2
            val mp = IntArray(hw * hh * 2)
            mask.getPixels(mp, 0, hw, 0, 0, hw, hh * 2)
            mask.recycle()
            val w = source.width
            val h = source.height
            val px = IntArray(w * h)
            source.getPixels(px, 0, w, 0, 0, w, h)
            val from = System.nanoTime()
            SkinFilter.apply(px, w, h, mp, hw, hh, material, pose(name, w, h))
            if (com.arsniper.StageTest.skin != null) {
                spent += (System.nanoTime() - from) / 1e6
                if (++count % 25 == 0) android.util.Log.i("SNAPBOT", "SKIN filter ${"%.1f".format(java.util.Locale.US, spent / count)} ms per picture ($count)")
            }
            Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        }
    } catch (e: Exception) {
        null
    }

    @Volatile private var spent = 0.0
    @Volatile private var count = 0

    private fun pose(name: String, w: Int, h: Int): SkinFilter.Pose {
        // ציורי הטעינה: אין להם זווית ידועה
        val m = CELL.matchEntire(name) ?: return SkinFilter.Pose(w * 0.5f, h * 0.3f, 0f)
        val i = WeaponMatrixArt.cellOf(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        val a = anchors.getOrNull(i)
        return SkinFilter.Pose(
            (MATRIX_MUZZLE_X[i] - CROP_L) / CROP_W * w, (MATRIX_MUZZLE_Y[i] - CROP_T) / CROP_H * h, MATRIX_DIR[i],
            a?.get(0) ?: -1f, a?.get(1) ?: -1f, a?.get(2) ?: -1f, a?.get(3) ?: -1f
        )
    }

    companion object {
        private val CELL = Regex("c(\\d\\d)_r(\\d)\\.webp")

        // החומר האחרון נשמר, כדי שהחלפת נשק לא תחשב אותו שוב
        private var lastMaterial: SkinFilter.Material? = null
        private var lastId = ""

        fun load(assets: AssetManager, weaponDir: String, skinId: String): WeaponSkin? {
            val style = SkinFilter.STYLES[skinId] ?: return null
            return try {
                val dir = "weapon_skin/" + weaponDir.removePrefix("weapon_")
                val anchors = assets.open("$dir/anchors.txt").bufferedReader().use { r -> r.readLines().map { l -> l.split(' ').map { it.toFloat() }.toFloatArray() } }
                val m = lastMaterial?.takeIf { lastId == skinId } ?: run {
                    val b = assets.open("weapon_skin/$skinId.webp").use { BitmapFactory.decodeStream(it) } ?: return null
                    val t = IntArray(SkinFilter.TILE * SkinFilter.TILE)
                    b.getPixels(t, 0, SkinFilter.TILE, 0, 0, SkinFilter.TILE, SkinFilter.TILE)
                    SkinFilter.Material(t, style).also { lastMaterial = it; lastId = skinId }
                }
                WeaponSkin(assets, dir, m, anchors)
            } catch (e: Exception) {
                null
            }
        }
    }
}

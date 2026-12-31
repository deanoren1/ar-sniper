package com.arsniper.ui.game

import android.content.Context
import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.util.concurrent.Executors

/**
 * סקין על הנשק שביד: טוען את החומר של הסקין ואת המסכה של כל ציור (assets/weapon_skin), ומפעיל את SkinFilter.
 * התוצאה נשמרת בזיכרון הזמני של הטלפון (prepare מכין את כולן ברקע כשבוחרים נשק או סקין), כי החישוב כבד מדי באמצע קרב.
 * סקין אחד מתאים לכל הנשקים. איך מכינים מסכות לנשק חדש: docs/tools/weapon_skin/README.md
 */
class WeaponSkin private constructor(private val store: File, private val assets: AssetManager, private val maskDir: String, private val material: SkinFilter.Material, private val anchors: List<FloatArray>) {

    /** תמונה שכבר הוכנה ונשמרה, או null */
    fun ready(name: String): Bitmap? {
        val f = File(store, name)
        if (!f.exists()) return null
        return try { BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }) } catch (_: Exception) { null }
    }

    private fun save(b: Bitmap, name: String) {
        try {
            store.mkdirs()
            val t = File(store, "$name.${Thread.currentThread().id}.tmp")
            @Suppress("DEPRECATION")
            t.outputStream().use { b.compress(if (android.os.Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 93, it) }
            t.renameTo(File(store, name))
        } catch (_: Exception) { }
    }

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

        // חוט אחד ברקע, בעדיפות נמוכה
        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "weapon-skin").apply { priority = Thread.MIN_PRIORITY; isDaemon = true } }
        @Volatile private var job = ""

        /** מכין ושומר מראש את כל התמונות של הנשק עם הסקין, מהאמצע החוצה. בחירה חדשה עוצרת הכנה ישנה */
        fun prepare(context: Context, weaponDir: String, skinId: String) {
            val key = "$weaponDir/$skinId"
            if (job == key) return
            job = key
            if (skinId !in SkinFilter.STYLES) return
            val app = context.applicationContext
            worker.execute {
                try {
                    if (job != key) return@execute
                    val skin = load(app, weaponDir, skinId) ?: return@execute
                    // נשמרות רק ארבע ההכנות האחרונות של הגרסה הזאת
                    skin.store.mkdirs()
                    skin.store.setLastModified(System.currentTimeMillis())
                    val home = skin.store.parentFile
                    home?.parentFile?.listFiles()?.filter { it != home }?.forEach { it.deleteRecursively() }
                    home?.listFiles()?.sortedByDescending { it.lastModified() }?.drop(4)?.forEach { it.deleteRecursively() }
                    val names = (app.assets.list(weaponDir) ?: emptyArray()).filter { it.endsWith(".webp") }.sortedBy { n ->
                        val m = CELL.matchEntire(n)
                        if (m == null) 50 else kotlin.math.abs(m.groupValues[1].toInt() - WeaponMatrixArt.CENTER_COL) + 2 * kotlin.math.abs(m.groupValues[2].toInt() - 4)
                    }
                    val from = System.currentTimeMillis()
                    for (n in names) {
                        if (job != key) return@execute
                        if (File(skin.store, n).exists()) continue
                        val src = app.assets.open("$weaponDir/$n").use { BitmapFactory.decodeStream(it) } ?: continue
                        skin.apply(src, n)?.let { skin.save(it, n) }
                    }
                    android.util.Log.i("SNAPBOT", "SKIN ready $key ${names.size} pictures in ${(System.currentTimeMillis() - from) / 1000}s")
                } catch (_: Throwable) { job = "" }
            }
        }

        fun load(context: Context, weaponDir: String, skinId: String): WeaponSkin? {
            val assets = context.applicationContext.assets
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
                @Suppress("DEPRECATION")
                val version = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
                WeaponSkin(File(context.cacheDir, "weapon_skin/$version/${weaponDir.removePrefix("weapon_")}_$skinId"), assets, dir, m, anchors)
            } catch (e: Exception) {
                null
            }
        }
    }
}

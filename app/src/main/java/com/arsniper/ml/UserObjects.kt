package com.arsniper.ml

import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.MaskTools
import com.arsniper.game.spots.SpotKind
import java.io.File
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * עצמים שהשחקן סימן בנגיעה (המודל SAM מצייר את המסכה): מהמסכה של SAM ל-HidingSpot, ושמירה בקובץ.
 * מסכה = 256x256 ערכי logit (מעל 0 = העצם), שמכסה את כל התמונה (כמו שהמודל רואה אותה).
 * Kotlin טהור, בלי תלות ב-Android.
 */
object UserObjects {

    const val MASK_SIZE = 256

    /** כמה עצמים אפשר לשמור לתמונה */
    const val MAX_OBJECTS = 20

    /** כמות הקידוד: logit * QUANT + 128 נכנס לבית אחד */
    private const val QUANT = 6f

    /** מסכה קטנה מזה (מחלק משטח הרשת) היא כנראה רעש */
    private const val MIN_AREA_FRACTION = 0.0002f

    /** מסכה גדולה מזה היא כנראה קיר או רצפה, לא עצם להסתתר מאחוריו */
    private const val MAX_AREA_FRACTION = 0.45f

    /** דוגם את מסכת ה-logit (256x256) לרשת הניתוח, באינטרפולציה, בתא אחד לכל תא רשת */
    fun gridLogits(logits: FloatArray, gridWidth: Int, gridHeight: Int): FloatArray {
        val out = FloatArray(gridWidth * gridHeight)
        val last = MASK_SIZE - 1
        for (y in 0 until gridHeight) {
            val sy = ((y + 0.5f) / gridHeight * MASK_SIZE - 0.5f).coerceIn(0f, last.toFloat())
            val y0 = floor(sy).toInt()
            val y1 = min(last, y0 + 1)
            val fy = sy - y0
            for (x in 0 until gridWidth) {
                val sx = ((x + 0.5f) / gridWidth * MASK_SIZE - 0.5f).coerceIn(0f, last.toFloat())
                val x0 = floor(sx).toInt()
                val x1 = min(last, x0 + 1)
                val fx = sx - x0
                val top = logits[y0 * MASK_SIZE + x0] * (1f - fx) + logits[y0 * MASK_SIZE + x1] * fx
                val bottom = logits[y1 * MASK_SIZE + x0] * (1f - fx) + logits[y1 * MASK_SIZE + x1] * fx
                out[y * gridWidth + x] = top * (1f - fy) + bottom * fy
            }
        }
        return out
    }

    /**
     * סימון מדויק מהכלי docs/tools/apply_sam_marks.py: ארבעת הערכים הראשונים (פינת התמונה) מתחלפים בין שני ערכי קצה סמוכים.
     * נשמר גם אחרי שמירה וטעינה בטלפון
     */
    fun isExact(logits: FloatArray): Boolean {
        fun b(i: Int) = (logits[i] * QUANT + 128f).roundToInt()
        return (b(0) == 1 && b(1) == 3 && b(2) == 1 && b(3) == 3) || (b(0) == 254 && b(1) == 252 && b(2) == 254 && b(3) == 252)
    }

    /** תמונת תצוגה מקדימה ברזולוציית הרשת: צבע בכל תא שבתוך העצם, שקוף בכל השאר */
    fun previewPixels(logits: FloatArray, gridWidth: Int, gridHeight: Int, argb: Int): IntArray {
        val grid = gridLogits(logits, gridWidth, gridHeight)
        return IntArray(grid.size) { if (grid[it] > 0f) argb else 0 }
    }

    /**
     * "חצאית" מתחת לעצם: כמה תאים מאריכים כל עמודה של המסכה כלפי מטה. מסכת SAM נגמרת לפעמים
     * כמה פיקסלים לפני הבסיס האמיתי של העצם (דלת, ארון), וגם הצל של הדמות יוצא מתחת לבסיס,
     * ואז הרגל של דמות שמסתתרת מאחוריו מציצה מתחתיו. החצאית רק מוחקת, ולא משנה איפה הרגליים
     * עומדות (columnBottom של HidingSpot מחזיר את הבסיס בלי החצאית).
     */
    private const val SKIRT_CELLS = 5

    /** מאריך כל עמודה שיש בה תא דלוק ב-extra תאים מתחת לתא הדלוק האחרון שלה */
    private fun growDown(mask: BooleanArray, width: Int, height: Int, extra: Int): Pair<BooleanArray, Int> {
        if (extra <= 0) return Pair(mask, height)
        val newHeight = height + extra
        val out = BooleanArray(width * newHeight)
        System.arraycopy(mask, 0, out, 0, mask.size)
        for (x in 0 until width) {
            var last = -1
            for (y in height - 1 downTo 0) {
                if (mask[y * width + x]) {
                    last = y
                    break
                }
            }
            if (last < 0) continue
            for (k in 1..extra) out[(last + k) * width + x] = true
        }
        return Pair(out, newHeight)
    }

    /** מוסיף "חצאית" גם למחבוא שנמצא לפי סוג העצם (דלת, ארון...), לפני הליטוש. למחבוא חלון לא נוגעים */
    fun addSkirt(spot: HidingSpot): HidingSpot {
        if (spot.kind != SpotKind.COVER || spot.alpha != null) return spot
        val extra = minOf(SKIRT_CELLS, spot.gridHeight - (spot.cellY + spot.maskHeight))
        if (extra <= 0) return spot
        val grown = growDown(spot.mask, spot.maskWidth, spot.maskHeight, extra)
        var count = 0
        for (v in grown.first) if (v) count++
        return spot.copy(
            maskHeight = grown.second,
            mask = grown.first,
            cellCount = count,
            skirtCells = spot.skirtCells + extra
        )
    }

    private val SOLID_NAMES = listOf("ashcan", "barrel", "box", "basket", "bag", "plaything", "ball", "pot", "flowerpot", "vase")

    /** ממלא בכל עמודה את הרווח בין התא העליון לתחתון של העצם */
    private fun fillColumns(mask: BooleanArray, w: Int, h: Int): BooleanArray {
        val out = mask.copyOf()
        for (x in 0 until w) {
            var top = -1
            var bottom = -1
            for (y in 0 until h) if (mask[y * w + x]) { if (top < 0) top = y; bottom = y }
            if (top >= 0) for (y in top..bottom) out[y * w + x] = true
        }
        return out
    }

    /** עצמים עגולים ופתוחים מלמעלה (דלי, חבית, סל): למסכה שלהם חסר פתח השפה, והוא נכלל ב-addRimCap */
    private val OPEN_NAMES = listOf("ashcan", "barrel", "basket")

    private class Capped(val mask: BooleanArray, val height: Int, val shiftUp: Int)

    /**
     * פתח של דלי: SAM משאיר מחוץ למסכה את השפה והפנים (האליפסה שמעל הדופן הקדמית), ולכן דמות שעומדת
     * מאחורי הדלי נראית דרכו (למשל עין שמציצה מעל הדופן). מוסיפים כיפה אליפטית מעל העמודות:
     * T0 = השורה הנמוכה ביותר של קצה המסכה באמצע העצם (שפת הדופן הקדמית), והשפה האחורית נמצאת 2A מעליה
     * באמצע ופוחתת לאפס בקצוות (חצי אליפסה). A = חצי הציר האנכי של האליפסה: לפחות 24% מרוחב העצם
     * (כמו בדלי שרואים קצת מלמעלה) ולכל היותר 32%; ואם החזית כבר מעוקלת במסכה, A הוא העקמומיות הזאת.
     * עדיף להסתיר קצת יותר מדי מעל הדלי מאשר להשאיר דמות נראית דרך הפתח.
     */
    private fun addRimCap(mask: BooleanArray, w: Int, h: Int): Capped {
        val top = IntArray(w) { -1 }
        for (x in 0 until w) for (y in 0 until h) if (mask[y * w + x]) { top[x] = y; break }
        val cols = (0 until w).filter { top[it] >= 0 }
        if (cols.size < 4) return Capped(mask, h, 0)
        val wd = cols.last() - cols.first() + 1
        if (wd < 4) return Capped(mask, h, 0)
        fun median(list: List<Int>): Float { val sorted = list.sorted(); return sorted[sorted.size / 2].toFloat() }
        val edge = maxOf(1, (cols.size * 0.2f).toInt())
        val sideTop = median(cols.take(edge).map { top[it] } + cols.takeLast(edge).map { top[it] })
        val mid = cols.subList(cols.size * 3 / 10, maxOf(cols.size * 3 / 10 + 1, cols.size * 7 / 10))
        val t0 = mid.maxOf { top[it] }.toFloat()
        val curve = maxOf(0f, t0 - sideTop)
        // גיגית רחבה ונמוכה: הכיפה לא יותר גבוהה מחצי מגובה העצם עצמו (כיפה ענקית מחקה דמויות שעמדו מאחורי הגיגית)
        val objectHeight = (0 until w).maxOf { x -> var b = -1; for (y in h - 1 downTo 0) if (mask[y * w + x]) { b = y; break }; if (top[x] >= 0 && b >= 0) b - top[x] + 1 else 0 }
        val half = maxOf(curve, 0.24f * wd).coerceAtMost(0.32f * wd).coerceAtMost(0.25f * objectHeight).coerceAtLeast(1f)
        val cx = (cols.first() + cols.last()) / 2f
        val newTop = FloatArray(w) { Float.NaN }
        var minTop = 0f
        for (x in cols) {
            val u = ((x - cx) / (wd / 2f)).coerceIn(-1f, 1f)
            val t = minOf(top[x].toFloat(), t0 - 2f * half * kotlin.math.sqrt(1f - u * u))
            newTop[x] = t
            if (t < minTop) minTop = t
        }
        val shift = kotlin.math.ceil(-minTop).toInt().coerceAtLeast(0)
        val nh = h + shift
        val out = BooleanArray(w * nh)
        for (y in 0 until h) System.arraycopy(mask, y * w, out, (y + shift) * w, w)
        for (x in cols) {
            val from = kotlin.math.ceil(newTop[x] + shift).toInt().coerceAtLeast(0)
            for (y in from until top[x] + shift) out[y * w + x] = true
        }
        return Capped(out, nh, shift)
    }

    /**
     * ממיר מסכת SAM למקום הסתתרות. מחזיר null אם המסכה קטנה מדי או גדולה מדי.
     * העומק הוא החציון של תאי העצם, והסוג הוא הסוג הנפוץ ביותר בתוכו (בשביל השם).
     */
    fun toSpot(analysis: SceneAnalysis, logits: FloatArray, id: Int): HidingSpot? {
        val width = analysis.width
        val height = analysis.height
        val grid = gridLogits(logits, width, height)
        val exact = isExact(logits)

        var minX = width
        var maxX = -1
        var minY = height
        var maxY = -1
        var count = 0
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (grid[y * width + x] > 0f) {
                    count++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        val total = width * height
        if (count < max(20, (total * MIN_AREA_FRACTION).toInt())) return null
        if (count > total * MAX_AREA_FRACTION) return null

        val rawWidth = maxX - minX + 1
        val rawHeight = maxY - minY + 1
        val raw = BooleanArray(rawWidth * rawHeight)
        for (y in 0 until rawHeight) {
            for (x in 0 until rawWidth) {
                raw[y * rawWidth + x] = grid[(minY + y) * width + (minX + x)] > 0f
            }
        }

        // סוגרים חורים בתוך העצם (למשל הפנים של דלי פתוח, שה-SAM משאיר מחוץ למסכה), כדי שדמות תיעלם מאחורי כל העצם
        if (!exact) {
            val closed = MaskTools.fillHoles(MaskTools.close(raw, rawWidth, rawHeight, 3), rawWidth, rawHeight, max(40, rawWidth * rawHeight / 5))
            for (i in raw.indices) raw[i] = closed[i]
        }

        // ניקוי עדין (עצמים דקים כמו קורקינט לא נחתכים)
        val cleaned = MaskTools.clean(raw, rawWidth, rawHeight, true)
        val cellX = if (cleaned != null) minX + cleaned.offsetX else minX
        val cellY = if (cleaned != null) minY + cleaned.offsetY else minY
        val useCleaned = cleaned != null &&
            cellX >= 0 && cellY >= 0 &&
            cellX + cleaned.width <= width && cellY + cleaned.height <= height
        var mask = if (useCleaned) cleaned!!.mask else raw
        var maskWidth = if (useCleaned) cleaned!!.width else rawWidth
        var maskHeight = if (useCleaned) cleaned!!.height else rawHeight
        var x0 = if (useCleaned) cellX else minX
        var y0 = if (useCleaned) cellY else minY

        // מעקה/גדר: הסגירה של החורים צירפה למסכה את הדשא והמים שבין הקורות ומאחוריהן. מוציאים אותם,
        // כדי שדמות שעומדת שם לא תיחתך בכתם גדול שאינו המעקה
        val trimmed = if (exact) null else SeeThrough.trim(analysis, mask, maskWidth, maskHeight, x0, y0)
        if (trimmed != null) {
            if (trimmed.count < max(20, (total * MIN_AREA_FRACTION).toInt())) return null
            mask = trimmed.mask
            maskWidth = trimmed.width
            maskHeight = trimmed.height
            x0 = trimmed.x
            y0 = trimmed.y
        }

        // סוג נפוץ ועומק חציוני לפי התאים בפועל
        val labelCounts = IntArray(Ade20kClasses.NAMES.size)
        val depths = ArrayList<Float>()
        var finalCount = 0
        for (ly in 0 until maskHeight) {
            for (lx in 0 until maskWidth) {
                if (!mask[ly * maskWidth + lx]) continue
                finalCount++
                val position = (y0 + ly) * width + (x0 + lx)
                val label = analysis.labelIndex(position)
                if (label < labelCounts.size) labelCounts[label]++
                if (finalCount % 5 == 0) {
                    val d = analysis.depth[position]
                    if (!d.isNaN() && !d.isInfinite()) depths.add(d)
                }
            }
        }
        if (finalCount == 0) return null
        var label = 0
        for (i in labelCounts.indices) if (labelCounts[i] > labelCounts[label]) label = i
        depths.sort()
        val depth = if (depths.isEmpty()) Float.NaN else depths[depths.size / 2]

        // עצמים אטומים עם פנים (דלי, חבית, ארגז, סל): ממלאים כל עמודה מהקצה העליון עד התחתון, כך שהפנים והשפה
        // נחשבים חלק מהעצם ודמות שעומדת מאחוריו לא נראית דרכם
        val solid = !exact && SOLID_NAMES.any { Ade20kClasses.NAMES.indexOf(it) == label }
        val filled = if (solid) fillColumns(mask, maskWidth, maskHeight) else mask
        val open = !exact && OPEN_NAMES.any { Ade20kClasses.NAMES.indexOf(it) == label }
        // כיפת הפתח נשענת רק על שורות שיש מקום להן מעל העצם בתמונה
        val capped = if (open) addRimCap(filled, maskWidth, maskHeight) else Capped(filled, maskHeight, 0)
        val shiftUp = minOf(capped.shiftUp, y0)
        val finalMask = if (shiftUp == capped.shiftUp) {
            // הכיפה נשארת רק איפה שהמודל רואה את העצם עצמו (השפה והפנים של הפח מסווגים כפח).
            // מעל סל או פח שרואים מהצד (בלי פתח גלוי) היא הייתה חצי כדור באוויר שהסתיר את המפלצת שמאחוריו
            val out = capped.mask.copyOf()
            val top = y0 - capped.shiftUp
            for (ly in 0 until capped.height) {
                for (lx in 0 until maskWidth) {
                    val i = ly * maskWidth + lx
                    if (!out[i]) continue
                    val fy = ly - capped.shiftUp
                    if (fy >= 0 && filled[fy * maskWidth + lx]) continue
                    val gx = (x0 + lx).coerceIn(0, width - 1)
                    val gy = (top + ly).coerceIn(0, height - 1)
                    if (analysis.labelIndex(gy * width + gx) != label) out[i] = false
                }
            }
            out
        } else {
            filled
        }
        val finalHeight = if (shiftUp == capped.shiftUp) capped.height else maskHeight
        val top0 = y0 - (if (shiftUp == capped.shiftUp) capped.shiftUp else 0)
        val extra = minOf(SKIRT_CELLS, height - (top0 + finalHeight))
        val grown = growDown(finalMask, maskWidth, finalHeight, extra)
        var grownCount = 0
        for (v in grown.first) if (v) grownCount++

        return HidingSpot(
            id = id,
            kind = SpotKind.COVER,
            classIndex = label,
            gridWidth = width,
            gridHeight = height,
            cellX = x0,
            cellY = top0,
            maskWidth = maskWidth,
            maskHeight = grown.second,
            mask = grown.first,
            cellCount = grownCount,
            depth = depth,
            skirtCells = extra,
            exact = exact
        )
    }

    // --- שמירה בקובץ (לפי תוכן התמונה) ---

    fun file(dir: File, key: String, prefix: String = "objects"): File = File(dir, "${prefix}_$key.bin")

    fun pack(logits: FloatArray): ByteArray = ByteArray(logits.size) {
        (logits[it] * QUANT + 128f).roundToInt().coerceIn(0, 255).toByte()
    }

    fun unpack(bytes: ByteArray, offset: Int): FloatArray = FloatArray(MASK_SIZE * MASK_SIZE) {
        ((bytes[offset + it].toInt() and 0xFF) - 128) / QUANT
    }

    fun save(dir: File, key: String, objects: List<FloatArray>, prefix: String = "objects", max: Int = MAX_OBJECTS) {
        val file = file(dir, key, prefix)
        if (objects.isEmpty()) {
            // ריק נשמר כקובץ עם 0 עצמים (לא נמחק), כדי שעצמים אפויים של השלב לא יחזרו אחרי CLEAR
            file.parentFile?.mkdirs()
            file.writeBytes(byteArrayOf(0))
            return
        }
        val list = objects.takeLast(max)
        val data = ByteArray(1 + list.size * MASK_SIZE * MASK_SIZE)
        data[0] = list.size.toByte()
        for ((index, logits) in list.withIndex()) {
            System.arraycopy(pack(logits), 0, data, 1 + index * MASK_SIZE * MASK_SIZE, MASK_SIZE * MASK_SIZE)
        }
        file.writeBytes(data)
    }

    fun load(dir: File, key: String, prefix: String = "objects"): List<FloatArray> {
        val file = file(dir, key, prefix)
        if (!file.exists()) return emptyList()
        val data = try {
            file.readBytes()
        } catch (e: java.io.IOException) {
            return emptyList()
        }
        if (data.isEmpty()) return emptyList()
        val count = data[0].toInt() and 0xFF
        val size = MASK_SIZE * MASK_SIZE
        if (count <= 0 || data.size < 1 + count * size) return emptyList()
        return List(count) { unpack(data, 1 + it * size) }
    }
}
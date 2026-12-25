import com.arsniper.ml.*
import com.arsniper.game.spots.*
import java.io.File
import javax.imageio.ImageIO
/** For every hand mark: what did the automatic have there, and why was it not a good hiding place */
fun main(a: Array<String>) {
    val dir = File(a[0]); val img = ImageIO.read(File(a[1])); val names = a[3].split("|"); val tag = a[2]; val key = "k"
    val an = AnalysisCache.load(dir, key)!!; val s = 3; val w = an.width * s; val h = an.height * s
    val g = java.awt.image.BufferedImage(w, h, 1); g.createGraphics().drawImage(img, 0, 0, w, h, null); val px = g.getRGB(0, 0, w, h, null, 0, w)
    val gray = ByteArray(w * h) { val p = px[it]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() }
    SceneSession.set(an, GuideImage(w, h, gray, s))
    val sam = UserObjects.load(dir, key, "sam2"); if (sam.isNotEmpty()) SceneSession.setSamMasks(sam)
    val gs = SceneSession.javaClass.getDeclaredMethod("groundShare", SceneAnalysis::class.java, HidingSpot::class.java).also { it.isAccessible = true }
    val gw = an.width; val gh = an.height; fun grid(l: FloatArray) = UserObjects.gridLogits(l, gw, gh).let { v -> BooleanArray(v.size) { v[it] > 0f } }
    fun iou(x: BooleanArray, y: BooleanArray): Float { var i = 0; var u = 0; for (k in x.indices) { if (x[k] || y[k]) u++; if (x[k] && y[k]) i++ }; return if (u == 0) 0f else i.toFloat() / u }
    fun share(x: BooleanArray, y: BooleanArray): Float { var i = 0; var n = 0; for (k in x.indices) if (x[k]) { n++; if (y[k]) i++ }; return if (n == 0) 0f else i.toFloat() / n }
    fun sg(q: HidingSpot): BooleanArray { val o = BooleanArray(gw * gh); for (y in 0 until q.maskHeight - q.skirtCells) for (x in 0 until q.maskWidth) if (q.mask[y * q.maskWidth + x]) { val gy = q.cellY + y; val gx = q.cellX + x; if (gy in 0 until gh && gx in 0 until gw) o[gy * gw + gx] = true }; return o }
    val sg = sam.map { grid(it) }; val spots = SceneSession.spots.filter { it.kind == SpotKind.COVER }; val pg = spots.map { sg(it) }
    UserObjects.load(dir, key).forEachIndexed { i, l -> val m = grid(l); val area = m.count { it } * 100f / m.size
        val b = sg.indices.maxByOrNull { iou(m, sg[it]) }; val bs = spots.indices.maxByOrNull { iou(m, pg[it]) }
        val hs = UserObjects.toSpot(an, l, 0); val lab = hs?.let { Ade20kClasses.name(it.classIndex) }
        var why = "NO_MASK"; var bi = 0f; var gsv = 0f
        if (b != null) { bi = iou(m, sg[b]); val q = UserObjects.toSpot(an, sam[b], 0); gsv = if (q == null) -1f else gs.invoke(SceneSession, an, q) as Float
            why = if (bi < 0.5f) { val parts = sg.count { share(it, m) > 0.7f && share(m, it) > 0.08f }; val big = sg.count { share(m, it) > 0.7f }; if (parts > 0) "SPLIT$parts" else if (big > 0) "MERGED" else "MISSED" } else if (q == null) "TOSPOT" else if (gsv >= .5f) "GROUNDSHARE" else if (!HidingSpotFinder.standsOnFloor(an, q)) "NOFLOOR" else "HAD" }
        println("%-14s %-24s area%5.2f%% lab=%-12s bestSam=%.2f %-12s gs=%.2f markStands=%s bestSpot=%.2f".format(tag, names.getOrElse(i) { "?" }.take(24), area, lab, bi, why, gsv, hs?.let { HidingSpotFinder.standsOnFloor(an, it) }, if (bs == null) 0f else iou(m, pg[bs]))) }
}

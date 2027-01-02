import com.arsniper.ml.*
import com.arsniper.game.model.*
import com.arsniper.game.engine.*
import com.arsniper.game.spots.*
import java.io.File
import javax.imageio.ImageIO
fun guideOf(path: String, w: Int, h: Int, s: Int): GuideImage {
    val g = java.awt.image.BufferedImage(w, h, 1); val gr = g.createGraphics(); gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR); gr.drawImage(ImageIO.read(File(path)), 0, 0, w, h, null)
    val px = g.getRGB(0, 0, w, h, null, 0, w)
    return GuideImage(w, h, ByteArray(w * h) { val p = px[it]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() }, s, px)
}
fun load(a: List<String>): Pair<SceneContext, GuideImage> {
    val dir = File(a[0]); val key = "k"
    val an = AnalysisCache.load(dir, key)!!
    val s = 3; val w = an.width * s; val h = an.height * s
    val g0 = guideOf(a[1], w, h, s); var gd = g0
    SceneSession.set(an, g0); SceneSession.spotsOff = SpotsOff.load(dir, key)
    val o = UserObjects.load(dir, key); if (o.isNotEmpty()) SceneSession.setUserObjects(o); val wn = UserObjects.load(dir, key, "windows"); if (wn.isNotEmpty()) SceneSession.setUserWindows(wn)
    val sam = UserObjects.load(dir, key, "sam2"); if (sam.isNotEmpty()) SceneSession.setSamMasks(sam)
    if (a.size > 3) AnalysisCache.load(dir, "w")?.let { ai ->
        SceneSession.pruneMissing(ai, WorldSpots.PRUNE); gd = guideOf(a[2], w, h, s); SceneSession.refineEdges(gd)
        val hide = a[3].split(","); WorldSpots.merge(an, ai, hide)?.let { SceneSession.addExtraSpots(it, WorldSpots.indices(hide), gd) }
    }
    run { val t0 = System.nanoTime(); repeat(5) { SceneSession.refineEdges(gd) }; System.err.println("refine ms " + (System.nanoTime() - t0) / 5_000_000) }
    return SceneContext(an, SceneSession.playSpots(), WorldMapper(an.width.toFloat() / an.height, 2.17f), SceneSession.luma, paint = FloorPaint.load(dir, key)) to gd
}
fun main(a: Array<String>) {
    val (sc, gd) = load(a.toList())
    val e = GameEngine(); e.configure(sc); e.strictSpots = true
    val m = e.javaClass.declaredMethods.first { it.name == "spawnAtSpot" }; m.isAccessible = true
    val asp = sc.mapper.screenAspect
    for (q in sc.spots) if (q.cellCount > 0 && !q.coverOnly) {
        val seen = HashSet<String>(); var n = 0; val why = e.javaClass.getDeclaredField("coverFail").also { it.isAccessible = true }.get(e) as IntArray; why.fill(0)
        repeat(150) {
            val x = m.invoke(e, q, q.kind == SpotKind.WINDOW) as Enemy? ?: return@repeat
            n++
            val way = if (q.kind == SpotKind.WINDOW) "window" else if (x.hidePos.y != x.peekPos.y) "rise" else "side"
            if (!seen.add("$way ${(x.peekPos.x * 100).toInt()}")) return@repeat
            val r = x.radius; val px = x.peekPos.x; val py = x.peekPos.y
            val ext = StringBuilder()
            for (dir in intArrayOf(-1, 1)) for (row in floatArrayOf(.08f, .2f, .35f, .5f, .7f, .9f)) {
                var last = 0f; for (st in 0..60) { val d = st * .05f; if (d - last > .2f) break; if (sc.spotContains(q, px + dir * d * r / asp, py + row * r)) last = d }
                ext.append("%.2f,".format(last))
            }
            val tops = (-6..6).joinToString(",") { k -> val t = q.columnTop(sc.mapper.photoX(px + k * .2f * r / asp).coerceIn(0f, 1f)); if (t == null) "9" else "%.2f".format((sc.mapper.worldY(t) - py) / r) }
            println("P ${q.id} $way %.4f %.4f %.4f ${if (q.userMarked) "M" else "a"} ${Ade20kClasses.name(q.classIndex).replace(' ', '_')} $ext $tops %.4f %.4f %.4f".format(px, py, r, sc.mapper.photoX(px), sc.mapper.photoY(py), r * (sc.mapper.photoY(1f) - sc.mapper.photoY(0f))))
        }
        if (n > 0) println("ALPHA ${q.id} ${q.drawX} ${q.drawY} ${q.drawWidth} ${q.drawHeight} ${q.drawScale} ${q.gridWidth} ${q.gridHeight} " + java.util.Base64.getEncoder().encodeToString(q.drawAlpha()))
        System.err.println("spot ${q.id} ${Ade20kClasses.name(q.classIndex)} ok=$n/150 why=${why.toList()} depth=${q.depth} at ${q.minX},${q.minY}-${q.maxX},${q.maxY} ${if (q.userMarked) "M" else "a"}")
    }
}

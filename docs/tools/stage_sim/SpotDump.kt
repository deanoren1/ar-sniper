import com.arsniper.ml.*
import com.arsniper.ml.WorldSpots
import com.arsniper.game.model.*
import com.arsniper.game.engine.*
import com.arsniper.game.spots.*
import java.io.File
import javax.imageio.ImageIO
/** every working hiding place of a stage: where the monster stands, its size, and the exact mask that cuts it.
 *  args: <data dir> <photo.jpg> [<world.jpg> <hide names, comma separated>]. The game reads the PHOTO analysis (key k) and then changes it by the painted
 *  world (key w): erased objects are dropped, edges follow the painting, plants and boxes are added. Without the last two args it is a stage with no painting */
fun guideOf(path: String, w: Int, h: Int, s: Int): GuideImage {
    val g = java.awt.image.BufferedImage(w, h, 1); g.createGraphics().drawImage(ImageIO.read(File(path)), 0, 0, w, h, null)
    val px = g.getRGB(0, 0, w, h, null, 0, w)
    return GuideImage(w, h, ByteArray(w * h) { val p = px[it]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() }, s, if (System.getenv("OLD") != null) null else px)
}

fun main(a: Array<String>) {
    val dir = File(a[0]); val key = "k"
    val an = AnalysisCache.load(dir, key)!!
    val s = 3; val w = an.width * s; val h = an.height * s
    SceneSession.set(an, guideOf(a[1], w, h, s)); SceneSession.spotsOff = SpotsOff.load(dir, key)
    val o = UserObjects.load(dir, key); if (o.isNotEmpty()) SceneSession.setUserObjects(o); val wn = UserObjects.load(dir, key, "windows"); if (wn.isNotEmpty()) SceneSession.setUserWindows(wn)
    val sam = UserObjects.load(dir, key, "sam2"); if (sam.isNotEmpty()) SceneSession.setSamMasks(sam)
    if (a.size > 3) AnalysisCache.load(dir, "w")?.let { ai ->
        SceneSession.pruneMissing(ai, WorldSpots.PRUNE); val gd = guideOf(a[2], w, h, s); SceneSession.refineEdges(gd)
        val hide = a[3].split(","); WorldSpots.merge(an, ai, hide)?.let { SceneSession.addExtraSpots(it, WorldSpots.indices(hide), gd) }
    }
    val sc = SceneContext(an, SceneSession.playSpots(), WorldMapper(an.width.toFloat() / an.height, 2.17f), SceneSession.luma, paint = FloorPaint.load(dir, key))
    val e = GameEngine(); e.configure(sc); e.strictSpots = true
    val m = e.javaClass.declaredMethods.first { it.name == "spawnAtSpot" }; m.isAccessible = true
    val sy = sc.mapper.photoY(1f) - sc.mapper.photoY(0f)
    System.err.println("spots " + sc.spots.map { "${it.id}:${Ade20kClasses.name(it.classIndex)}:${it.coverOnly}:${it.cellCount}" })
    for (q in sc.spots) if (q.cellCount > 0 && !q.coverOnly) {
        val seen = HashSet<String>()
        for (k in 0 until 60) {
            val x = m.invoke(e, q, q.kind == SpotKind.WINDOW) as Enemy? ?: continue
            val way = if (q.kind == SpotKind.WINDOW) "window" else if (x.hidePos.y != x.peekPos.y) "rise" else if (x.peekPos.x < x.hidePos.x) "left" else "right"
            if (!seen.add(way + (x.peekPos.x * 12).toInt())) continue
            if (seen.size > 4) break
            println("SPOT ${q.id} $way ${sc.mapper.photoX(x.peekPos.x)} ${sc.mapper.photoY(x.peekPos.y)} ${x.radius * sy} ${if (q.userMarked) "M" else "a"} ${Ade20kClasses.name(q.classIndex).replace(' ', '_')} ${q.cellX} ${q.cellY} ${q.maskWidth} ${q.maskHeight} ${q.gridWidth} ${q.gridHeight}")
            if (seen.size == 1) { println("ALPHA ${q.id} ${q.drawX} ${q.drawY} ${q.drawWidth} ${q.drawHeight} ${q.drawScale} " + java.util.Base64.getEncoder().encodeToString(q.drawAlpha())); val b = StringBuilder(); for (c in q.mask) b.append(if (c) '1' else '0'); println("MASK ${q.id} $b") }
        }
    }
    e.javaClass.declaredFields.filter { it.name == "coverFail" }.forEach { it.isAccessible = true; System.err.println("fail " + (it.get(e) as IntArray).toList()) }
}

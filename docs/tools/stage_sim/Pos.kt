import com.arsniper.ml.*
import com.arsniper.game.model.*
import com.arsniper.game.engine.*
import com.arsniper.game.spots.*
import java.io.File
import javax.imageio.ImageIO
fun main(a: Array<String>) {
    val dir = File(a[0]); val img = ImageIO.read(File(a[1])); val key = "k"
    val an = AnalysisCache.load(dir, key)!!
    val s = 3; val w = an.width * s; val h = an.height * s
    val g = java.awt.image.BufferedImage(w, h, 1); val gr = g.createGraphics(); gr.drawImage(img, 0, 0, w, h, null)
    val px = g.getRGB(0, 0, w, h, null, 0, w)
    val gray = ByteArray(w * h) { val p = px[it]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() }
    SceneSession.set(an, GuideImage(w, h, gray, s))
    SceneSession.spotsOff = SpotsOff.load(dir, key)
    val o = UserObjects.load(dir, key); if (o.isNotEmpty()) SceneSession.setUserObjects(o)
    val sam = UserObjects.load(dir, key, "sam2"); if (sam.isNotEmpty()) SceneSession.setSamMasks(sam)
    val sc = SceneContext(an, SceneSession.spots.filterNot { SceneSession.isOff(it) }, WorldMapper(an.width.toFloat() / an.height, 2.17f), SceneSession.luma, paint = FloorPaint.load(dir, key))
    val e = GameEngine(); e.configure(sc)
    val m = e.javaClass.declaredMethods.first { it.name == "spawnAtSpot" }; m.isAccessible = true
    for (q in sc.spots) if (q.kind != SpotKind.WINDOW && q.cellCount > 250) { var got = 0
        for (k in 0 until 60) { val x = m.invoke(e, q, false) as Enemy? ?: continue; if (got++ >= 2) break
            println("POS ${if (q.userMarked) "M" else "a"} ${if (x.hidePos.y != x.peekPos.y) "rise" else "side"} ${sc.mapper.photoX(x.peekPos.x)} ${sc.mapper.photoY(x.peekPos.y)} ${x.radius} ${sc.touchesFloor(q)} ${sc.mapper.photoY(1f)-sc.mapper.photoY(0f)}") } }
}

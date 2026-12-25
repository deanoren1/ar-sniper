import com.arsniper.ml.*
import com.arsniper.game.spots.*
import java.io.File
fun main(a: Array<String>) { val dir = File(a[0]); val an = AnalysisCache.load(dir, "k")!!; SceneSession.set(an, null)
    val gs = SceneSession.javaClass.getDeclaredMethod("groundShare", SceneAnalysis::class.java, HidingSpot::class.java).also { it.isAccessible = true }
    val marks = UserObjects.load(dir, "k").map { l -> UserObjects.gridLogits(l, an.width, an.height) }
    UserObjects.load(dir, "k", "sam2").forEachIndexed { i, l -> val q = UserObjects.toSpot(an, l, 0) ?: return@forEachIndexed; val g = UserObjects.gridLogits(l, an.width, an.height)
        val best = marks.maxOfOrNull { m -> var n = 0; var u = 0; for (k in m.indices) { val x = m[k] > 0; val y = g[k] > 0; if (x || y) u++; if (x && y) n++ }; n.toFloat() / u } ?: -1f
        val s = ObjectSense.measure(an, q); val v = gs.invoke(SceneSession, an, q) as Float; val f = HidingSpotFinder.standsOnFloor(an, q)
        println("${a[1]} $i ${if (v >= .5f) "GROUND" else if (!f) "NOFLOOR" else "KEEP"} floor=$f gs=%.2f sides=%.2f both=${s.bothSides} area=%.2f lab=%s mark=%.2f box=%.3f,%.3f,%.3f,%.3f".format(v, s.sides, q.cellCount * 100f / (an.width * an.height), Ade20kClasses.name(q.classIndex).replace(' ', '_'), best, q.minX, q.minY, q.maxX, q.maxY)) } }

import com.arsniper.ml.*
import com.arsniper.game.model.*
import com.arsniper.game.engine.*
import com.arsniper.game.spots.*
import java.io.File
import javax.imageio.ImageIO
fun main(a: Array<String>) {
    val dir = File(a[0]); val img = ImageIO.read(File(a[1])); val key = "k"; val secs = (System.getenv("SECS") ?: "1200").toInt()
    val an = AnalysisCache.load(dir, key)!!
    val s = 3; val w = an.width * s; val h = an.height * s
    val g = java.awt.image.BufferedImage(w, h, 1); val gr = g.createGraphics(); gr.drawImage(img, 0, 0, w, h, null)
    val px = g.getRGB(0, 0, w, h, null, 0, w)
    val gray = ByteArray(w * h) { val p = px[it]; ((((p shr 16) and 255) * 299 + ((p shr 8) and 255) * 587 + (p and 255) * 114) / 1000).toByte() }
    SceneSession.set(an, GuideImage(w, h, gray, s))
    SceneSession.spotsOff = SpotsOff.load(dir, key)
    val o = UserObjects.load(dir, key); val win = UserObjects.load(dir, key, "windows"); if (o.isNotEmpty()) SceneSession.setUserObjects(o); if (win.isNotEmpty()) SceneSession.setUserWindows(win)
    val sam = UserObjects.load(dir, key, "sam2"); if (sam.isNotEmpty()) SceneSession.setSamMasks(sam)
    val sc = SceneContext(an, SceneSession.spots.filterNot { SceneSession.isOff(it) }, WorldMapper(an.width.toFloat() / an.height, 2.17f), SceneSession.luma, paint = FloorPaint.load(dir, key))
    val e = GameEngine(); e.configure(sc)
    val gf = e.javaClass.getDeclaredField("ground"); gf.isAccessible = true; val gm = gf.get(e) as GroundModel
    println("horizon ${gm.horizon} spots ${sc.spots.size}")
    var list = listOf<Enemy>(); val born = HashMap<Int, Float>(); val first = HashMap<Int, Enemy>(); val maxH = HashMap<Int, Float>(); val maxF = HashMap<Int, Float>()
    val heat = Array(20) { IntArray(40) }; var t = 0f; val kinds = HashMap<String, Int>(); var openTime = 0; var tot = 0; val big = IntArray(4)
    var frame = 0; var chk = 0; var through = 0; var part = 0; val who = HashMap<String, Int>()
    while (t < secs) {
        list = e.update(list, 0.033f); list = list.filter { (t - (born[it.id] ?: t)) < 9f }
        list = e.replenish(list, 4, 2.17f)
        for (x in list) { if (x.id !in born) { born[x.id] = t; first[x.id] = x }
            val f = x.position.y + x.radius; val hh = x.radius * 2.2f
            if (x.kind == EnemyKind.Open) { maxH[x.id] = maxOf(maxH[x.id] ?: 0f, hh); maxF[x.id] = maxOf(maxF[x.id] ?: 0f, f); openTime++
                heat[(f * 20).toInt().coerceIn(0, 19)][(x.position.x * 40).toInt().coerceIn(0, 39)]++; big[when { hh < .13f -> 0; hh < .2f -> 1; hh < .3f -> 2; else -> 3 }]++ }
            tot++ }
        frame++
        if (frame % 10 == 0) for (x in list) if (x.kind == EnemyKind.Open && x.spot == null && x.leap <= 0f) {
            val fd = Occlusion.feetDepth(sc, x); if (!fd.isFinite()) continue
            val near = Occlusion.nearerSpots(sc, x); val lim = Occlusion.depthLimit(fd); val lift = Hover.lift(x, t.toDouble()); var bad = 0; var cov = 0; var n = 0; val labs = HashMap<String, Int>()
            for (i in -2..2) for (j in 0..5) { val wx = x.position.x + i * 0.3f * x.radius / 2.17f; val wy = x.position.y - lift + x.radius * (0.7f - j * 0.4f)
                if (wx < 0.02f || wx > 0.98f || wy < 0.02f || wy > 0.98f) continue; n++
                val c = Occlusion.coveredBy(sc, x, near, wx, wy, lim); if (c) cov++
                val d = sc.depthAt(wx, wy)
                if (!c && d.isFinite() && d < fd * 0.72f && !sc.isWalkable(wx, wy)) { bad++; val l = Ade20kClasses.name(an.labelAt(sc.mapper.photoX(wx), sc.mapper.photoY(wy)).toInt() and 255) + "@%.1f,%.1f".format(wx, wy); labs[l] = (labs[l] ?: 0) + 1 } }
            if (n > 0) { chk++; if (bad * 100 / n >= 15) { through++; for ((k, v) in labs) who[k] = (who[k] ?: 0) + v }; if (cov * 100 / n in 25..85) part++ } }
        t += 0.033f }
    for (x in first.values) { val k = if (x.kind != EnemyKind.Open) x.kind.name else if (x.leap > 0f) "Leap" else if (x.spot != null) "Emerge" else if (x.position.x < 0f || x.position.x > 1f) "Edge" else if (x.dirY > 0) "Far" else "Other"; kinds[k] = (kinds[k] ?: 0) + 1 }
    println("spawned ${first.size} $kinds openShare ${openTime * 100 / tot}%  time by height <13% ${big[0] * 100 / openTime} <20% ${big[1] * 100 / openTime} <30% ${big[2] * 100 / openTime} more ${big[3] * 100 / openTime}")
    run { val cf = e.javaClass.getDeclaredField("coverFail"); cf.isAccessible = true; val m = e.javaClass.declaredMethods.first { it.name == "spawnAtSpot" }; m.isAccessible = true
        for (q in sc.spots) if (q.kind != SpotKind.WINDOW && q.cellCount > 250) { val b = (cf.get(e) as IntArray).copyOf(); var ok = 0; for (k in 0 until 60) if (m.invoke(e, q, false) != null) ok++; val c = cf.get(e) as IntArray
            println("SPOT ${Ade20kClasses.name(q.classIndex)} x%.2f-%.2f y%.2f-%.2f ok$ok ".format(q.minX, q.maxX, q.minY, q.maxY) + c.indices.filter { c[it] > b[it] }.joinToString(",") { "r$it:${c[it] - b[it]}" }) } }
    println("CUT through ${through * 100 / maxOf(chk, 1)}% partly-hidden ${part * 100 / maxOf(chk, 1)}% " + who.entries.sortedByDescending { it.value }.take(5).joinToString(" ") { it.key + ":" + it.value * 100 / maxOf(1, who.values.sum()) + "%" })
    println("avg max height %.2f, avg feet %.2f".format(maxH.values.average(), maxF.values.average()))
    val pk = first.values.filter { it.kind == EnemyKind.Peek || it.spot != null }.groupBy { it.spot!!.id }.map { (k, v) -> val q = v[0].spot!!; "%s x%.2f-%.2f:%d h%.2f".format(Ade20kClasses.name(q.classIndex), sc.mapper.worldX(q.minX), sc.mapper.worldX(q.maxX), v.size, v[0].radius * 2.2f) }; println(pk)
    for (r in 0 until 20) { val y = (r + .5f) / 20; println("%.2f ".format(y) + (0 until 40).joinToString("") { c -> val n = heat[r][c]; if (n > 0) (n * 99 / openTime).let { if (it > 0) minOf(it, 9).toString() else "+" } else if (sc.isWalkable((c + .5f) / 40, y)) "." else " " }) }
}

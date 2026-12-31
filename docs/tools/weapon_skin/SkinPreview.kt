import com.arsniper.ui.game.SkinFilter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Runs the game's own filter on a computer. Args: work folder made by preview.py; job lines: "sprite.raw w h mask.raw hw hh tile.raw skin x y deg lx ly rx ry out.raw" (raw = little-endian ARGB ints) */
fun load(f: String): IntArray { val b = ByteBuffer.wrap(File(f).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer(); return IntArray(b.remaining()).also { b.get(it) } }
fun main(a: Array<String>) {
    val mats = HashMap<String, SkinFilter.Material>()
    var ns = 0L; var k = 0
    for (l in File(a[0]).readLines()) {
        val p = l.split(' '); val px = load(p[0]); val mask = load(p[3])
        val mat = mats.getOrPut(p[7]) { SkinFilter.Material(load(p[6]), SkinFilter.STYLES.getValue(p[7])) }
        val f = p.subList(8, 15).map { it.toFloat() }
        val t = System.nanoTime()
        SkinFilter.apply(px, p[1].toInt(), p[2].toInt(), mask, p[4].toInt(), p[5].toInt(), mat, SkinFilter.Pose(f[0], f[1], f[2], f[3], f[4], f[5], f[6]))
        if (k++ > 8) ns += System.nanoTime() - t
        val o = ByteBuffer.allocate(px.size * 4).order(ByteOrder.LITTLE_ENDIAN); o.asIntBuffer().put(px); File(p[15]).writeBytes(o.array())
    }
    println("ms per sprite: " + ns / 1e6 / maxOf(1, k - 9))
}

import java.io.File
fun main(a: Array<String>) { for (f in a) { val t = System.currentTimeMillis(); com.arsniper.ml.PackedModel.unpack(File(f), File(f + ".out")); println("RES unpack $f ${System.currentTimeMillis() - t} ms") } }

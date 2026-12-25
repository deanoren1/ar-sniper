package com.arsniper.ui.scene

import android.os.Bundle
import android.util.Log
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.arsniper.data.StageAssets
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.JourneyStages
import com.arsniper.ml.AnalysisCache
import com.arsniper.ml.ModelStore
import com.arsniper.ml.Sam2Segmenter
import com.arsniper.ml.SamAuto
import com.arsniper.ml.SceneSession
import com.arsniper.ml.UserObjects
import java.io.File

/**
 * דיבאג בלבד (אמולטור ב-CI): מריץ את זיהוי העצמים האוטומטי (SAM) על כל תמונות השלבים הרשמיים,
 * בדיוק כמו במכשיר, ושומר את התוצאה לכל שלב: stage_sam/<world>_s<N>.sam2.bin
 * (נכנס לאפליקציה כ-assets/journey/<world>/s<N>_photo.sam2.bin, כך שהשלב נפתח מיד ועם קצוות מדויקים).
 * am start -n com.arsniper/com.arsniper.ui.scene.StageSamActivity
 */
class StageSamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = TextView(this).apply { textSize = 18f; text = "Stage SAM..." }
        setContentView(text)
        val out = File(getExternalFilesDir(null), "stage_sam").apply { mkdirs() }
        File(out, "done.txt").delete()
        // אפשר להריץ רק את שלבי המעבדה ובחלקים (כמה אמולטורים במקביל): --es only lab --es shard 2/5
        val only = intent.getStringExtra("only") ?: ""
        val shard = intent.getStringExtra("shard")?.split("/")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
        Thread {
            val log = StringBuilder()
            try {
                val files = kotlinx.coroutines.runBlocking { ModelStore.ensureSamModels(this@StageSamActivity) { _, _, _ -> } }
                var order = -1
                for (style in ArenaStyle.values()) {
                    if (only == "lab") break
                    if (!JourneyStages.hasStages(style)) continue
                    for (stage in 1..JourneyStages.COUNT) {
                        order++
                        // --es only official --es shard 2/6: רק השלבים הרשמיים, מחולקים בין כמה אמולטורים
                        if (only == "official" && shard != null && order % shard[1] != shard[0]) continue
                        val name = "${style.stageKey}_s$stage"
                        // --es only missing: רק שלבים שהתמונה שלהם הוחלפה ועדיין אין להם סריקה (ה-sam2.bin הישן נמחק)
                        if (only == "missing" && runCatching { assets.open("journey/${style.stageKey}/s${stage}_photo.sam2.bin").close() }.isSuccess) continue
                        val t0 = System.currentTimeMillis()
                        val photo = StageAssets.install(this, style, stage)
                        if (photo == null) { log.append("$name: no photo\n"); continue }
                        val key = AnalysisCache.keyFor(photo)
                        val analysis = AnalysisCache.load(filesDir, key)
                        if (analysis == null) { log.append("$name: no analysis\n"); continue }
                        val bmp = android.graphics.BitmapFactory.decodeFile(photo.absolutePath)
                        SceneSession.set(analysis, null)
                        val masks = Sam2Segmenter(files).use { sam ->
                            sam.encode(bmp)
                            SamAuto.run(analysis, SceneSession.finderSpots, { x, y -> sam.segment(x, y) }, { _, _ -> })
                        }
                        UserObjects.save(out, name, masks, "sam2", SamAuto.MAX_MASKS)
                        val line = "$name: ${masks.size} objects, ${(System.currentTimeMillis() - t0) / 1000}s"
                        log.append(line).append('\n')
                        Log.i("StageSam", line)
                        runOnUiThread { text.text = line }
                    }
                }
                // שלבי המעבדה (כלי יוצר)
                val from = intent.getStringExtra("from")?.toIntOrNull() ?: 0
                val labIds = StageAssets.labIds(this).filter { it >= from && only != "official" && only != "missing" }.let { ids -> if (shard == null) ids else ids.filterIndexed { i, _ -> i % shard[1] == shard[0] } }
                for (n in labIds) {
                    val name = "lab_s$n"
                    val t0 = System.currentTimeMillis()
                    StageAssets.prefetchLab(this, n)
                    val photo = StageAssets.installLab(this, n) ?: continue
                    val key = AnalysisCache.keyFor(photo)
                    val analysis = AnalysisCache.load(filesDir, key)
                    if (analysis == null) { log.append("$name: no analysis\n"); continue }
                    val bmp = android.graphics.BitmapFactory.decodeFile(photo.absolutePath)
                    SceneSession.set(analysis, null)
                    val masks = Sam2Segmenter(files).use { sam ->
                        sam.encode(bmp)
                        SamAuto.run(analysis, SceneSession.finderSpots, { x, y -> sam.segment(x, y) }, { _, _ -> })
                    }
                    UserObjects.save(out, name, masks, "sam2", SamAuto.MAX_MASKS)
                    val line = "$name: ${masks.size} objects, ${(System.currentTimeMillis() - t0) / 1000}s"
                    log.append(line).append('\n')
                    Log.i("StageSam", line)
                    runOnUiThread { text.text = line }
                }
            } catch (e: Throwable) {
                log.append("FAILED: ").append(Log.getStackTraceString(e))
                Log.e("StageSam", "failed", e)
            }
            File(out, "log.txt").writeText(log.toString())
            File(out, "done.txt").writeText("1")
        }.start()
    }
}

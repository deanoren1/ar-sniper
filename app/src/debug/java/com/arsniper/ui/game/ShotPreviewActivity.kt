package com.arsniper.ui.game

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntSize
import com.arsniper.R
import com.arsniper.game.engine.Shot
import com.arsniper.game.engine.ShotKind

/**
 * דיבאג בלבד: כמה כדורי אנרגיה בשלבי טיסה שונים על רקע, כדי לצלם אותם באמולטור.
 * am start -n com.arsniper/com.arsniper.ui.game.ShotPreviewActivity
 */
class ShotPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var time by remember { mutableFloatStateOf(0f) }
            LaunchedEffect(Unit) {
                val start = withFrameNanos { it }
                while (true) withFrameNanos { time = (it - start) / 1e9f }
            }
            val bg = remember { ImageBitmap.imageResource(resources, R.drawable.cg_background) }
            val arts = remember {
                listOf("shot_orb_candy_big", "shot_orb_haunted_big").map { n ->
                    val id = resources.getIdentifier(n, "drawable", packageName)
                    if (id != 0) ImageBitmap.imageResource(resources, id) else null
                }
            }
            Canvas(Modifier.fillMaxSize()) {
                drawImage(bg, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                Shot.targetX = 0.5f
                Shot.targetY = 1.0f
                val flight = 1.8f
                // שלושה כדורים: ירוק כללי, ממתקים ורדוף. כל אחד בשלב אחר בטיסה, בלולאה
                val setups = listOf(
                    Triple(0.5f, Color(0xFF7CFF4F), null as ImageBitmap?),
                    Triple(0.2f, Color(0xFFFF6FB5), arts[0]),
                    Triple(0.8f, Color(0xFF64FFDA), arts[1])
                )
                // כל כדור קפוא בשלב אחר של הטיסה (30%, 60%, 85%), והאנימציה הפנימית רצה
                val stages = listOf(0.6f, 0.3f, 0.85f)
                setups.forEachIndexed { i, (x, color, art) ->
                    val born = time - stages[i] * flight
                    val s = Shot(id = i + 1, x = x, y = 0.28f, kind = ShotKind.Orb, born = born, flight = flight, baseRadius = 0.07f, maxHp = 1, hp = 1)
                    val p = s.progressAt(time)
                    val pos = s.posAt(time)
                    val r = 0.07f * (0.35f + 0.65f * p) * size.height
                    drawEnergyOrb(s, time, r, p, Offset(pos.x * size.width, pos.y * size.height), color, art)
                }
            }
        }
    }
}

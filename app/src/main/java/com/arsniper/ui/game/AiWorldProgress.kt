package com.arsniper.ui.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.ui.components.GameButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.MiniBar
import com.arsniper.ui.components.PopButton
import com.arsniper.ui.components.PopColor
import com.arsniper.ui.components.PopupLayer
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.shop.tsp
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.arsniper.ui.theme.GameButtonStyle
import com.arsniper.ui.theme.GameColors
import kotlin.math.exp

/**
 * מסך יצירת עולם AI: התמונה שלך, שלבים והתקדמות. ההתקדמות מוערכת לפי זמן (השרת לא מדווח אחוזים),
 * ונעצרת ב-95% עד שהעולם מוכן. אפשר להתחיל לשחק עכשיו על התמונה המקורית: היצירה ממשיכה והעולם נכנס כשמוכן.
 */
@Composable
fun AiWorldProgress(
    styleTitle: String,
    photo: ImageBitmap?,
    onPlayNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    var seconds by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        while (true) {
            kotlinx.coroutines.delay(100)
            seconds = (System.nanoTime() - start) / 1e9f
        }
    }
    val progress = 0.95f * (1f - exp(-seconds / 25f))
    val steps = listOf("Reading your photo" to true, "Painting it in $styleTitle style" to (progress > 0.15f), "Building the world" to false)
    PopupLayer(modifier, Color(0xD9050B1C)) { m ->
        val u = m.u
        SystemPanel(m, Modifier.width(u * 1280f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(u * 24f), modifier = Modifier.fillMaxWidth().padding(u * 36f)) {
                OutlinedText("CREATING YOUR AI WORLD", fontSize = (u * 66f).tsp(), color = Ds.Gold, outlineWidth = 10f, maxLines = 1, tight = true)
                Row(horizontalArrangement = Arrangement.spacedBy(u * 30f), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.weight(1.1f).height(u * 330f).clip(RoundedCornerShape(u * 30f)).background(Ds.Well).border(u * 5f, Ds.Border, RoundedCornerShape(u * 30f))
                    ) { if (photo != null) Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(u * 26f)) {
                        for ((text, done) in steps) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 18f)) {
                            if (done) CheckDot(u * 56f) else Box(Modifier.size(u * 56f).background(Ds.Well, RoundedCornerShape(50)).border(u * 5f, Ds.Border, RoundedCornerShape(50)))
                            OutlinedText(text, fontSize = (u * 35f).tsp(), color = if (done) Color.White else Ds.Muted, maxLines = 2)
                        }
                    }
                }
                MiniBar(m, progress, "${(progress * 100).toInt()}%", u * 66f, Modifier.fillMaxWidth())
                PopButton(m, "PLAY NOW", PopColor.Green, Modifier.width(u * 520f), icon = GameIcon.Play, onClick = onPlayNow)
                OutlinedText("The new world appears in the arena when it is ready", fontSize = (u * 30f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            }
        }
    }
}

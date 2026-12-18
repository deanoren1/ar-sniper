package com.arsniper.ui.menu

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import com.arsniper.data.StageAssets
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.ScreenHeader
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.ResponsiveBox

/**
 * מעבדת שלבים (כלי יוצר): כל תמונות הבדיקה בגריד. לחיצה על תמונה = משחק עליה (עולם Classic, תמונה רגילה),
 * לחיצה על הכוכב = מסמן שלב טוב. COPY מעתיק את רשימת המסומנים כדי לשלוח אותה.
 */
@Composable
fun StageLabScreen(onBack: () -> Unit, onPlay: (Int) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("stage_lab", Context.MODE_PRIVATE) }
    val count = remember { StageAssets.labCount(context) }
    var marked by remember { mutableStateOf((1..count).filter { prefs.getBoolean("fav_$it", false) }.toSet()) }
    val played = remember { (1..count).filter { prefs.getBoolean("played_$it", false) }.toSet() }
    val clipboard = LocalClipboardManager.current
    ResponsiveBox(modifier = modifier.background(GameColors.Navy900)) { ui ->
        com.arsniper.ui.components.MenuBackdrop()
        Column(Modifier.padding(ui.dp(12f))) {
            ScreenHeader(title = "STAGE LAB", onBack = onBack) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedText("★ ${marked.size} / $count", fontSize = (ui.factor * 18f).sp, color = GameColors.Yellow)
                    Spacer(Modifier.size(ui.dp(10f)))
                    Box(
                        Modifier.clip(RoundedCornerShape(ui.dp(10f))).background(Color(0xFF2E7DFF))
                            .clickable { clipboard.setText(AnnotatedString("Good stages: " + marked.sorted().joinToString(", "))) }
                            .padding(horizontal = ui.dp(12f), vertical = ui.dp(6f))
                    ) { OutlinedText("COPY LIST", fontSize = (ui.factor * 14f).sp) }
                }
            }
            Spacer(Modifier.height(ui.dp(8f)))
            if (count == 0) {
                OutlinedText("No lab stages in this build yet", fontSize = (ui.factor * 18f).sp)
                return@Column
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(ui.dp(8f)),
                verticalArrangement = Arrangement.spacedBy(ui.dp(8f)),
                modifier = Modifier.fillMaxSize()
            ) {
                items((1..count).toList()) { n ->
                    val thumb = remember(n) { StageAssets.labThumb(context, n)?.asImageBitmap() }
                    val on = n in marked
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(400f / 299f).clip(RoundedCornerShape(ui.dp(10f)))
                            .border(ui.dp(3f), if (on) GameColors.Yellow else Color(0x55FFFFFF), RoundedCornerShape(ui.dp(10f)))
                            .clickable {
                                prefs.edit().putBoolean("played_$n", true).apply()
                                onPlay(n)
                            }
                    ) {
                        if (thumb != null) Image(thumb, "Stage $n", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        OutlinedText(
                            "$n" + if (n in played) " ✓" else "", fontSize = (ui.factor * 16f).sp,
                            modifier = Modifier.align(Alignment.TopStart).padding(ui.dp(6f))
                        )
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(ui.dp(4f)).size(ui.dp(40f))
                                .clip(RoundedCornerShape(ui.dp(20f))).background(Color(0x88000000))
                                .clickable {
                                    val v = !on
                                    prefs.edit().putBoolean("fav_$n", v).apply()
                                    marked = if (v) marked + n else marked - n
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedText(if (on) "★" else "☆", fontSize = (ui.factor * 24f).sp, color = if (on) GameColors.Yellow else Color.White, outline = null)
                        }
                    }
                }
            }
        }
    }
}

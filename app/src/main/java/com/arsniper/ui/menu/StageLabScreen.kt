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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.arsniper.ui.theme.ResponsiveBox

/**
 * מעבדת שלבים (כלי יוצר): כל תמונות הבדיקה בגריד. לחיצה על תמונה = משחק עליה (עולם Classic, תמונה רגילה),
 * לחיצה על הכוכב = דירוג השלב מ-1 עד 5 (5 = הכי טוב). COPY מעתיק את הדירוגים מקובצים לפי ציון.
 */
@Composable
fun StageLabScreen(
    onBack: () -> Unit,
    onPlay: (Int) -> Unit,
    onPlayStage: (com.arsniper.game.progress.ArenaStyle, Int) -> Unit = { _, _ -> },
    onEditStage: (com.arsniper.game.progress.ArenaStyle, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("stage_lab", Context.MODE_PRIVATE) }
    val ids = remember { StageAssets.labIds(context) }
    val count = ids.size
    val grouped = remember(ids) {
        val map = try {
            context.assets.open("journey/lab_worlds.txt").bufferedReader().readLines().mapNotNull { line ->
                val sp = line.indexOf(' ')
                if (sp <= 0) null else line.substring(0, sp).toIntOrNull()?.let { it to line.substring(sp + 1).trim() }
            }.toMap()
        } catch (_: Exception) { emptyMap() }
        val groups = ids.groupBy { map[it] ?: "OTHER" }
        val order = LAB_WORLD_ORDER + (groups.keys - LAB_WORLD_ORDER.toSet()).sorted()
        order.mapNotNull { w -> groups[w]?.let { w.uppercase() to it } }
    }
    // דירוג 1-5 לכל שלב. סימון ישן (כוכב אחד = שלב טוב) הופך פעם אחת ל-5
    var ratings by remember {
        mutableStateOf(ids.associateWith { n ->
            val r = prefs.getInt("rate_$n", -1)
            if (r >= 0) r else if (prefs.getBoolean("fav_$n", false)) 5.also { prefs.edit().putInt("rate_$n", 5).apply() } else 0
        })
    }
    var picking by remember { mutableStateOf<Int?>(null) }
    // שלב שהניתוח וה-SAM שלו יורדים עכשיו (לא בתוך האפליקציה, כדי שתהיה קטנה מספיק להתקנה)
    var loading by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    fun setRating(n: Int, v: Int) {
        prefs.edit().putInt("rate_$n", v).apply()
        ratings = ratings + (n to v)
    }
    val ratedCount = ratings.values.count { it > 0 }
    val played = remember { ids.filter { prefs.getBoolean("played_$it", false) }.toSet() }
    val clipboard = LocalClipboardManager.current
    ResponsiveBox(modifier = modifier.background(GameColors.Navy900)) { ui ->
        com.arsniper.ui.components.MenuBackdrop()
        Column(Modifier.padding(ui.dp(12f))) {
            ScreenHeader(title = "STAGE LAB", onBack = onBack) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedText("★ $ratedCount / $count", fontSize = (ui.factor * 18f).sp, color = GameColors.Yellow)
                    Spacer(Modifier.size(ui.dp(10f)))
                    Box(
                        Modifier.clip(RoundedCornerShape(ui.dp(10f))).background(Color(0xFF2E7DFF))
                            .clickable {
                                val text = (5 downTo 1).mapNotNull { v ->
                                    val list = ids.filter { ratings[it] == v }
                                    if (list.isEmpty()) null else "$v★: " + list.joinToString(", ")
                                }.joinToString("\n")
                                clipboard.setText(AnnotatedString("Stage ratings (5 = best)\n$text"))
                            }
                            .padding(horizontal = ui.dp(12f), vertical = ui.dp(6f))
                    ) { OutlinedText("COPY LIST", fontSize = (ui.factor * 14f).sp) }
                }
            }
            Spacer(Modifier.height(ui.dp(8f)))
            if (count == 0) {
                OutlinedText("No lab stages in this build yet", fontSize = (ui.factor * 18f).sp)
                return@Column
            }
            // חזרה ממשחק: הרשימה נפתחת באותו מקום שבו היית
            val gridState = rememberLazyGridState(prefs.getInt("scroll_index", 0), prefs.getInt("scroll_offset", 0))
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(ui.dp(8f)),
                verticalArrangement = Arrangement.spacedBy(ui.dp(8f)),
                modifier = Modifier.fillMaxSize()
            ) {
                // השלבים הרשמיים של המסע (למשל הטונדרה): משחק בעולם עצמו, ו-EDIT פותח את עורך הסצנה (רצפה, SPOTS, OBJ)
                for (world in com.arsniper.game.progress.ArenaStyle.values().filter { com.arsniper.game.progress.JourneyStages.hasStages(it) }) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        OutlinedText(world.title.uppercase() + "  ·  OFFICIAL STAGES", fontSize = (ui.factor * 18f).sp, color = GameColors.Yellow)
                    }
                    items((1..com.arsniper.game.progress.JourneyStages.COUNT).toList()) { st ->
                        val thumb = remember(world, st) { StageAssets.thumb(context, world, st, ai = true)?.asImageBitmap() }
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(400f / 299f).clip(RoundedCornerShape(ui.dp(10f)))
                                .border(ui.dp(3f), Color(0xFF7FD8FF), RoundedCornerShape(ui.dp(10f)))
                                .clickable(enabled = loading == null) { onPlayStage(world, st) }
                        ) {
                            if (thumb != null) Image(thumb, "${world.title} $st", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            OutlinedText("$st", fontSize = (ui.factor * 16f).sp, modifier = Modifier.align(Alignment.TopStart).padding(ui.dp(6f)))
                            Box(
                                Modifier.align(Alignment.BottomEnd).padding(ui.dp(4f)).clip(RoundedCornerShape(ui.dp(8f)))
                                    .background(Color(0xFF2E7DFF)).clickable { onEditStage(world, st) }
                                    .padding(horizontal = ui.dp(10f), vertical = ui.dp(4f))
                            ) { OutlinedText("EDIT", fontSize = (ui.factor * 13f).sp) }
                        }
                    }
                }
                // תמונות המעבדה מסודרות לפי העולם שהוצע לכל שלב, בסדר העולמות במסע
                for ((name, list) in grouped) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    OutlinedText("LAB · $name", fontSize = (ui.factor * 18f).sp, color = GameColors.Yellow)
                }
                items(list) { n ->
                    val thumb = remember(n) { StageAssets.labThumb(context, n)?.asImageBitmap() }
                    val rating = ratings[n] ?: 0
                    val on = rating > 0
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(400f / 299f).clip(RoundedCornerShape(ui.dp(10f)))
                            .border(ui.dp(3f), if (on) GameColors.Yellow else Color(0x55FFFFFF), RoundedCornerShape(ui.dp(10f)))
                            .clickable(enabled = loading == null) {
                                prefs.edit().putBoolean("played_$n", true)
                                    .putInt("scroll_index", gridState.firstVisibleItemIndex)
                                    .putInt("scroll_offset", gridState.firstVisibleItemScrollOffset).apply()
                                loading = n
                                scope.launch {
                                    withContext(Dispatchers.IO) { StageAssets.prefetchLab(context, n) }
                                    loading = null
                                    onPlay(n)
                                }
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
                                .clickable { picking = n },
                            contentAlignment = Alignment.Center
                        ) {
                            OutlinedText(if (on) "★" else "☆", fontSize = (ui.factor * 24f).sp, color = if (on) GameColors.Yellow else Color.White, outline = null)
                        }
                        if (on) {
                            OutlinedText(
                                "$rating★", fontSize = (ui.factor * 20f).sp, color = GameColors.Yellow,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(ui.dp(6f))
                            )
                        }
                    }
                }
                }
            }
        }
        loading?.let { n ->
            Box(Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { }, contentAlignment = Alignment.Center) {
                OutlinedText("LOADING STAGE $n…", fontSize = (ui.factor * 26f).sp, color = GameColors.Yellow)
            }
        }
        // בחירת דירוג: חלון באמצע עם 5 כוכבים גדולים (לחיצה על הדירוג הנוכחי מנקה אותו)
        picking?.let { n ->
            val cur = ratings[n] ?: 0
            Box(
                Modifier.fillMaxSize().background(Color(0xAA000000)).clickable { picking = null },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    Modifier.clip(RoundedCornerShape(ui.dp(18f))).background(GameColors.Navy900)
                        .border(ui.dp(3f), GameColors.Yellow, RoundedCornerShape(ui.dp(18f)))
                        .clickable { }
                        .padding(horizontal = ui.dp(24f), vertical = ui.dp(16f)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    OutlinedText("STAGE $n  —  5 = BEST", fontSize = (ui.factor * 20f).sp)
                    Spacer(Modifier.height(ui.dp(10f)))
                    Row(horizontalArrangement = Arrangement.spacedBy(ui.dp(6f))) {
                        for (v in 1..5) {
                            Column(
                                Modifier.clip(RoundedCornerShape(ui.dp(12f))).background(Color(0x33FFFFFF))
                                    .clickable { setRating(n, if (v == cur) 0 else v); picking = null }
                                    .padding(horizontal = ui.dp(10f), vertical = ui.dp(6f)),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                OutlinedText(if (v <= cur) "★" else "☆", fontSize = (ui.factor * 44f).sp, color = if (v <= cur) GameColors.Yellow else Color.White, outline = null)
                                OutlinedText("$v", fontSize = (ui.factor * 16f).sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** סדר העולמות במסע, לסידור תמונות המעבדה */
private val LAB_WORLD_ORDER = listOf(
    "Classic", "Frozen Tundra", "Jungle", "Cyberpunk", "Military Base", "Volcano", "Industrial Warehouse", "Ruins",
    "Underwater", "Space", "Urban Bazaar", "Rocky Forest", "Candy World", "Desert", "Haunted World", "Crystal Cave",
    "Pirate", "Cloud World"
)

package com.arsniper.ui.menu

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Journey
import com.arsniper.game.progress.JourneyStages
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.NavyPanel
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.ScreenHeader
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.ResponsiveBox

/**
 * פרופיל הדמות (Dean): אווטאר ושם לבחירה, רמה ו-XP, גביעים (גביע על כל שלב שהושלם: ארד = כוכב אחד,
 * כסף = שניים, זהב = שלושה), וסטטיסטיקות שאפשר להסתיר.
 */
@Composable
fun ProfileScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    var tab by remember { mutableStateOf(0) }
    var pickAvatar by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(false) }

    ResponsiveBox(modifier = modifier.background(GameColors.Navy900)) { ui ->
        com.arsniper.ui.components.MenuBackdrop()
        Column(Modifier.fillMaxSize().padding(ui.dp(14f))) {
            ScreenHeader(title = "PROFILE", onBack = onBack) {
                CurrencyBar(PlayerProfile.coins, PlayerProfile.diamonds)
            }
            Spacer(Modifier.height(ui.dp(10f)))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(ui.dp(12f))) {
                // ---- הדמות
                NavyPanel(Modifier.weight(0.36f).fillMaxHeight(), borderColor = GameColors.Yellow) {
                    Column(
                        Modifier.fillMaxSize().padding(ui.dp(12f)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Box(contentAlignment = Alignment.BottomEnd) {
                            AvatarCircle(PlayerProfile.avatar, ui.dp(120f), Modifier.clickable { pickAvatar = true })
                            OutlinedText(
                                "EDIT", fontSize = (ui.factor * 13f).sp, color = Color.White, outline = null,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(GameColors.Purple)
                                    .clickable { pickAvatar = true }.padding(horizontal = ui.dp(10f), vertical = ui.dp(2f))
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { editName = true }) {
                            OutlinedText(PlayerProfile.playerName, fontSize = (ui.factor * 30f).sp, maxLines = 1, tight = true)
                            Spacer(Modifier.width(ui.dp(8f)))
                            OutlinedText("✎", fontSize = (ui.factor * 22f).sp, color = GameColors.Yellow, outline = null)
                        }
                        val (lvl, into, need) = PlayerProfile.xpLevel()
                        // גביעים ודרגה (מתעדכנת לפי היתרה), רמה וכוכבים
                        val tr = PlayerProfile.trophies
                        val tier = PlayerProfile.tierOf(tr)
                        val title = if (PlayerProfile.hasFlag("title_master")) " · MASTER" else ""
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(ui.dp(10f))) {
                            LevelBadge(lvl, ui.dp(52f))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TrophyIcon(3, ui.dp(26f))
                                    Spacer(Modifier.width(ui.dp(4f)))
                                    OutlinedText("$tr", fontSize = (ui.factor * 22f).sp, color = GameColors.Yellow, tight = true)
                                    Spacer(Modifier.width(ui.dp(10f)))
                                    OutlinedText("★ ${PlayerProfile.totalStageStars()}", fontSize = (ui.factor * 18f).sp, color = Color(0xFFFFE27A), tight = true)
                                }
                                OutlinedText(tier.name + title, fontSize = (ui.factor * 15f).sp, color = Color(0xFFBFD3FF), outline = null, tight = true)
                            }
                        }
                        tier.to?.let { top ->
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                XpBar((tr - tier.from).toFloat() / (top - tier.from), Modifier.fillMaxWidth().height(ui.dp(12f)), gold = true)
                                OutlinedText("$tr / $top TROPHIES", fontSize = (ui.factor * 12f).sp, color = Color(0xFFBFD3FF), outline = null)
                            }
                        }
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            XpBar(into.toFloat() / need, Modifier.fillMaxWidth().height(ui.dp(18f)))
                            Spacer(Modifier.height(ui.dp(4f)))
                            OutlinedText("$into / $need XP", fontSize = (ui.factor * 15f).sp, color = Color(0xFFBFD3FF), outline = null)
                        }
                    }
                }
                // ---- גביעים / סטטיסטיקות
                NavyPanel(Modifier.weight(0.64f).fillMaxHeight()) {
                    Column(Modifier.fillMaxSize().padding(ui.dp(12f))) {
                        Row(horizontalArrangement = Arrangement.spacedBy(ui.dp(10f))) {
                            TabPill("TROPHY ROAD", tab == 0, ui.dp(38f)) { tab = 0 }
                            TabPill("JOURNEY", tab == 1, ui.dp(38f)) { tab = 1 }
                            TabPill("STATS", tab == 2, ui.dp(38f)) { tab = 2 }
                        }
                        Spacer(Modifier.height(ui.dp(10f)))
                        when (tab) {
                            0 -> RoadTab(ui.dp(1f))
                            1 -> TrophiesTab(ui.dp(1f))
                            else -> StatsTab(ui.dp(1f))
                        }
                    }
                }
            }
        }

        if (pickAvatar) AvatarPicker(ui.dp(1f)) { pickAvatar = false }
        if (editName) NameDialog { editName = false }
    }
}

/** האווטאר בעיגול עם מסגרת זהב (גם בתפריט הראשי) */
@Composable
fun AvatarCircle(index: Int, size: Dp, modifier: Modifier = Modifier, selected: Boolean = true) {
    val context = LocalContext.current
    val res = remember(index) { context.resources.getIdentifier("avatar_%02d".format(index), "drawable", context.packageName) }
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A5BD9), Color(0xFF101A52))))
            .border(size * 0.05f, if (selected) GameColors.Yellow else Color(0xFF4A5C9A), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (res != 0) Image(painterResource(res), "Avatar", contentScale = ContentScale.Fit, modifier = Modifier.size(size * 0.82f))
    }
}

/** תג רמה: משושה זהב עם המספר */
@Composable
fun LevelBadge(level: Int, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width
            val h = this.size.height
            val p = Path().apply {
                moveTo(w * 0.5f, 0f); lineTo(w, h * 0.25f); lineTo(w, h * 0.75f)
                lineTo(w * 0.5f, h); lineTo(0f, h * 0.75f); lineTo(0f, h * 0.25f); close()
            }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFFE27A), Color(0xFFE08A12))))
            drawPath(p, Color(0xFF6A2E00), style = Stroke(width = w * 0.07f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedText("LV", fontSize = (size.value * 0.2f).sp, color = Color.White, outlineWidth = 4f, tight = true)
            OutlinedText("$level", fontSize = (size.value * 0.36f).sp, color = Color.White, outlineWidth = 6f, tight = true)
        }
    }
}

@Composable
private fun XpBar(fraction: Float, modifier: Modifier, gold: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(50)).background(Color(0xFF061032)).border(2.dp, Color(0xFF2F8BFF), RoundedCornerShape(50))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0.02f, 1f)).clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(if (gold) listOf(Color(0xFFE08A12), Color(0xFFFFE27A)) else listOf(Color(0xFF3DDC84), Color(0xFFB6FF5A))))
        )
    }
}

@Composable
private fun TabPill(text: String, selected: Boolean, height: Dp, onClick: () -> Unit) {
    Box(
        Modifier.height(height).clip(RoundedCornerShape(50))
            .background(if (selected) Brush.verticalGradient(listOf(Color(0xFFFFD84A), Color(0xFFE89A10))) else Brush.verticalGradient(listOf(Color(0xFF1C3A80), Color(0xFF0E1D45))))
            .border(2.dp, if (selected) Color(0xFF6A2E00) else Color(0xFF2F8BFF), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = height * 0.6f),
        contentAlignment = Alignment.Center
    ) {
        OutlinedText(text, fontSize = (height.value * 0.45f).sp, color = Color.White, maxLines = 1, tight = true)
    }
}

/** כמה גביעים יש ומכמה: גביע לכל שלב בכל עולם במסע */
private fun trophyCounts(): Pair<Int, Int> {
    var have = 0
    var total = 0
    for (w in Journey.worlds) {
        val st = w.style ?: continue
        if (st.testMode) continue
        for (s in 1..JourneyStages.COUNT) {
            total++
            if (PlayerProfile.stageStars(st, s) > 0) have++
        }
    }
    return have to total
}

@Composable
private fun TrophiesTab(u: Dp) {
    val (have, total) = trophyCounts()
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedText("$have / $total STAGES", fontSize = (u.value * 22f).sp, color = GameColors.Yellow, tight = true)
        Spacer(Modifier.width(u * 12f))
        OutlinedText("Bronze 1★  ·  Silver 2★  ·  Gold 3★", fontSize = (u.value * 13f).sp, color = Color(0xFFBFD3FF), outline = null)
    }
    Spacer(Modifier.height(u * 8f))
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 6f)) {
        for ((i, w) in Journey.worlds.withIndex()) {
            val st = w.style ?: continue
            if (st.testMode) continue
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(u * 14f)).background(Color(0x55061032)).padding(horizontal = u * 10f, vertical = u * 4f)
            ) {
                OutlinedText("${i + 1}. ${w.title}", fontSize = (u.value * 16f).sp, maxLines = 1, tight = true, modifier = Modifier.weight(1f))
                for (s in 1..JourneyStages.COUNT) {
                    TrophyIcon(PlayerProfile.stageStars(st, s), u * (if (s == JourneyStages.BOSS) 34f else 28f))
                    Spacer(Modifier.width(u * 4f))
                }
            }
        }
    }
}

/** גביע: 0 = עוד לא (קו מתאר), 1 ארד, 2 כסף, 3 זהב */
@Composable
fun TrophyIcon(stars: Int, size: Dp, modifier: Modifier = Modifier) {
    val (top, bottom) = when (stars) {
        3 -> Color(0xFFFFE27A) to Color(0xFFE08A12)
        2 -> Color(0xFFF2F6FF) to Color(0xFF8C9BB8)
        1 -> Color(0xFFF0B07A) to Color(0xFF9A5520)
        else -> Color(0x33FFFFFF) to Color(0x22FFFFFF)
    }
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val brush = Brush.verticalGradient(listOf(top, bottom))
        val outline = if (stars > 0) Color(0xFF3A1800) else Color(0x66FFFFFF)
        val sw = w * 0.06f
        // הכוס
        val cup = Path().apply {
            moveTo(w * 0.22f, h * 0.08f); lineTo(w * 0.78f, h * 0.08f)
            cubicTo(w * 0.78f, h * 0.45f, w * 0.65f, h * 0.58f, w * 0.5f, h * 0.6f)
            cubicTo(w * 0.35f, h * 0.58f, w * 0.22f, h * 0.45f, w * 0.22f, h * 0.08f); close()
        }
        // ידיות
        drawArc(outline, 90f, 180f, false, Offset(w * 0.06f, h * 0.14f), Size(w * 0.26f, h * 0.28f), style = Stroke(width = sw * 1.4f))
        drawArc(outline, -90f, 180f, false, Offset(w * 0.68f, h * 0.14f), Size(w * 0.26f, h * 0.28f), style = Stroke(width = sw * 1.4f))
        drawPath(cup, brush)
        drawPath(cup, outline, style = Stroke(width = sw))
        // רגל ובסיס
        drawRect(brush, Offset(w * 0.44f, h * 0.6f), Size(w * 0.12f, h * 0.16f))
        drawRoundRect(brush, Offset(w * 0.26f, h * 0.76f), Size(w * 0.48f, h * 0.16f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f))
        drawRoundRect(outline, Offset(w * 0.26f, h * 0.76f), Size(w * 0.48f, h * 0.16f), androidx.compose.ui.geometry.CornerRadius(w * 0.04f), style = Stroke(width = sw))
        if (stars > 0) drawCircle(Color.White.copy(alpha = 0.45f), w * 0.06f, Offset(w * 0.36f, h * 0.2f))
    }
}

@Composable
private fun StatsTab(u: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedText("Show stats", fontSize = (u.value * 16f).sp, tight = true)
        Spacer(Modifier.width(u * 10f))
        val on = PlayerProfile.showStats
        Box(
            Modifier.size(u * 54f, u * 28f).clip(RoundedCornerShape(50))
                .background(if (on) Color(0xFF3DDC84) else Color(0xFF3A4670))
                .clickable { PlayerProfile.showStats = !on },
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(Modifier.padding(u * 3f).size(u * 22f).clip(CircleShape).background(Color.White))
        }
    }
    Spacer(Modifier.height(u * 10f))
    if (!PlayerProfile.showStats) {
        Box(Modifier.fillMaxWidth().padding(top = u * 30f), contentAlignment = Alignment.Center) {
            OutlinedText("Stats are hidden", fontSize = (u.value * 18f).sp, color = Color(0xFFBFD3FF), outline = null)
        }
        return
    }
    val games = PlayerProfile.gamesPlayed
    val rate = if (games > 0) "${PlayerProfile.wins * 100 / games}%" else "-"
    val (have, total) = trophyCounts()
    val tiles = listOf(
        "GAMES" to "$games",
        "WINS" to "${PlayerProfile.wins}",
        "WIN RATE" to rate,
        "KILLS" to "${PlayerProfile.kills}",
        "BEST WAVE" to "${PlayerProfile.bestWave}",
        "BEST RUN" to "${PlayerProfile.bestRunCoins}",
        "TROPHIES" to "${PlayerProfile.trophies}",
        "COINS EARNED" to "${PlayerProfile.lifetimeCoins}"
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = u * 8f
        val tileW = (maxWidth - gap * 3) / 4
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            for (row in tiles.chunked(4)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for ((label, value) in row) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(tileW).clip(RoundedCornerShape(u * 14f)).background(Color(0x66061032))
                                .border(1.5.dp, Color(0xFF2F8BFF), RoundedCornerShape(u * 14f)).padding(vertical = u * 8f)
                        ) {
                            OutlinedText(value, fontSize = (u.value * 24f).sp, color = GameColors.Yellow, maxLines = 1, tight = true)
                            OutlinedText(label, fontSize = (u.value * 12f).sp, color = Color(0xFFBFD3FF), outline = null, maxLines = 1, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/** Trophy Road: פרסים לפי שיא הגביעים. פרס שהגיעו אליו נאסף בלחיצה ונשאר לתמיד */
@Composable
private fun RoadTab(u: Dp) {
    val best = PlayerProfile.trophiesBest
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedText("BEST $best", fontSize = (u.value * 20f).sp, color = GameColors.Yellow, tight = true)
        Spacer(Modifier.width(u * 12f))
        OutlinedText("Rewards unlock by your best trophy count and stay yours", fontSize = (u.value * 13f).sp, color = Color(0xFFBFD3FF), outline = null)
    }
    Spacer(Modifier.height(u * 8f))
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 6f)) {
        for ((i, r) in PlayerProfile.ROAD.withIndex()) {
            val claimed = PlayerProfile.roadClaimed(i)
            val ready = PlayerProfile.roadReady(i)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(u * 14f))
                    .background(if (ready) Color(0x66FFB020) else Color(0x55061032)).padding(horizontal = u * 10f, vertical = u * 6f)
            ) {
                TrophyIcon(if (best >= r.at) 3 else 0, u * 30f)
                Spacer(Modifier.width(u * 6f))
                OutlinedText("${r.at}", fontSize = (u.value * 18f).sp, color = GameColors.Yellow, tight = true, modifier = Modifier.width(u * 60f))
                OutlinedText(r.title, fontSize = (u.value * 16f).sp, maxLines = 1, tight = true, modifier = Modifier.weight(1f))
                when {
                    claimed -> OutlinedText("✓", fontSize = (u.value * 22f).sp, color = Color(0xFF3DDC84), tight = true)
                    ready -> TabPill("CLAIM", true, u * 32f) { PlayerProfile.claimRoad(i) }
                    else -> OutlinedText("🔒", fontSize = (u.value * 18f).sp, outline = null, tight = true)
                }
            }
        }
    }
}

@Composable
private fun AvatarPicker(u: Dp, onClose: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000010))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        NavyPanel(Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}, borderColor = GameColors.Yellow) {
            Column(Modifier.padding(u * 16f), horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedText("CHOOSE AVATAR", fontSize = (u.value * 24f).sp, tight = true)
                Spacer(Modifier.height(u * 10f))
                for (row in (1..PlayerProfile.AVATARS).chunked(8)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(u * 8f)) {
                        for (i in row) {
                            AvatarCircle(i, u * 64f, Modifier.clickable { PlayerProfile.setAvatar(i); onClose() }, selected = i == PlayerProfile.avatar)
                        }
                    }
                    Spacer(Modifier.height(u * 8f))
                }
            }
        }
    }
}

@Composable
private fun NameDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf(PlayerProfile.playerName) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        title = { androidx.compose.material3.Text("Your name") },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = text, onValueChange = { text = it.take(PlayerProfile.MAX_NAME) }, singleLine = true
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { if (text.isNotBlank()) PlayerProfile.setPlayerName(text); onClose() }) {
                androidx.compose.material3.Text("SAVE")
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose) { androidx.compose.material3.Text("CANCEL") } }
    )
}

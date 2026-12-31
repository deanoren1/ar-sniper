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
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Journey
import com.arsniper.game.progress.JourneyStages
import com.arsniper.R
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GreenButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.components.SystemPanel
import com.arsniper.ui.components.SystemScreen
import com.arsniper.ui.components.SystemTab
import com.arsniper.ui.components.fadeRight
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.theme.GameColors

/**
 * PROFILE (Dean's mockups, 31 Dec): the player on the left; OVERVIEW, STATS, JOURNEY and CUSTOMIZE on the right.
 * Every number is real and comes from PlayerProfile / PlayerHub.
 */
@Composable
fun ProfileScreen(
    onBack: () -> Unit, modifier: Modifier = Modifier, initialTab: Int = 0, initialSub: Int = 0,
    onRoad: () -> Unit = {}, onArmory: () -> Unit = {}, onGoals: () -> Unit = {}, onShop: (() -> Unit)? = null
) {
    PlayerProfile.revision.hashCode()
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var editName by remember { mutableStateOf(false) }
    SystemScreen("PROFILE", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier, onShop = onShop) { m ->
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(m.gutter)) {
            PlayerCard(m, Modifier.width(m.w * 0.285f).fillMaxHeight(), onAvatar = { tab = 3 }, onName = { editName = true })
            SystemPanel(m, Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().padding(m.u * 26f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(m.u * 16f), modifier = Modifier.fillMaxWidth()) {
                        SystemTab(m, "OVERVIEW", R.drawable.hi_person, tab == 0, Modifier.weight(1.08f)) { tab = 0 }
                        SystemTab(m, "STATS", R.drawable.hi_bars, tab == 1, Modifier.weight(0.92f)) { tab = 1 }
                        SystemTab(m, "JOURNEY", R.drawable.ds_ic_flag, tab == 2, Modifier.weight(1f)) { tab = 2 }
                        SystemTab(m, "CUSTOMIZE", R.drawable.hi_shirt, tab == 3, Modifier.weight(1.1f)) { tab = 3 }
                    }
                    Spacer(Modifier.height(m.u * 20f))
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (tab) {
                            0 -> OverviewTab(m, onRoad, onArmory, onGoals)
                            1 -> StatsTab(m)
                            2 -> JourneyTab(m, initialSub)
                            else -> CustomizeTab(m, initialSub)
                        }
                    }
                }
            }
        }
    }
    if (editName) NameDialog { editName = false }
}

/** the player: avatar, name, tier and level, then the two bars (always whole, labels inside) */
@Composable
private fun PlayerCard(m: ShopMetrics, modifier: Modifier, onAvatar: () -> Unit, onName: () -> Unit) {
    val u = m.u
    val (lvl, into, need) = PlayerProfile.xpLevel()
    val tr = PlayerProfile.trophies
    val tier = PlayerProfile.tierOf(tr)
    SystemPanel(m, modifier) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = u * 26f, vertical = u * 24f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // the avatar takes the height that the rest leaves
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val av = minOf(maxHeight, maxWidth * 0.76f)
                Box(Modifier.size(av), contentAlignment = Alignment.Center) {
                    AvatarCircle(PlayerProfile.avatar, av, Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onAvatar))
                    OutlinedText(
                        "EDIT", fontSize = (av * 0.12f).tsp(), maxLines = 1, tight = true,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = av * 0.04f)
                            .background(Brush.verticalGradient(listOf(Color(0xFFB06BFF), Color(0xFF6A1FD8))), RoundedCornerShape(50))
                            .border(u * 3f, Color(0xFFD9B8FF), RoundedCornerShape(50))
                            .clickable(remember { MutableInteractionSource() }, null, onClick = onAvatar)
                            .padding(horizontal = av * 0.09f, vertical = av * 0.025f)
                    )
                }
            }
            Spacer(Modifier.height(u * 8f))
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val w = maxWidth
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onName)
                ) {
                    OutlinedText(PlayerProfile.playerName, fontSize = fitFont(PlayerProfile.playerName, u * 66f, w - u * 80f), color = Color(PlayerHub.COLORS[PlayerHub.nameColor].argb), maxLines = 1, tight = true)
                    Spacer(Modifier.width(u * 16f))
                    Image(painterResource(R.drawable.ds_ic_pencil), "Edit name", modifier = Modifier.size(u * 50f))
                }
            }
            Spacer(Modifier.height(u * 8f))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val left = maxWidth - u * (146f + 112f + 40f)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    TierEmblem(PlayerProfile.TIERS[PlayerHub.badge], u * 146f)
                    Spacer(Modifier.width(u * 14f))
                    LevelBadge(lvl, u * 112f)
                    Spacer(Modifier.width(u * 22f))
                    Column {
                        OutlinedText(tier.name, fontSize = fitFont(tier.name, u * 46f, left), maxLines = 1, tight = true)
                        PlayerHub.title.takeIf { it > 0 }?.let { PlayerHub.TITLES[it].name }?.let {
                            OutlinedText(it, fontSize = fitFont(it, u * 28f, left), color = Color(0xFF7FD6FF), maxLines = 1, tight = true)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.arm_star), "Stars", modifier = Modifier.size(u * 38f))
                            Spacer(Modifier.width(u * 8f))
                            OutlinedText("${PlayerProfile.totalStageStars()}", fontSize = (u * 36f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(u * 14f))
            val top = tier.to
            LabelBar(
                m, if (top == null) 1f else tr.toFloat() / top,
                if (top == null) "$tr TROPHIES" else "$tr / $top TROPHIES", gold = true, modifier = Modifier.fillMaxWidth()
            ) { h -> Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(h)) }
            Spacer(Modifier.height(u * 14f))
            LabelBar(m, into.toFloat() / need, "$into / $need XP", gold = false, modifier = Modifier.fillMaxWidth()) { h ->
                OutlinedText("XP", fontSize = (h * 0.66f).tsp(), color = Color(0xFF8BF552), maxLines = 1, tight = true)
            }
        }
    }
}

internal val FRAME_ART = intArrayOf(0, R.drawable.ds_frame, R.drawable.ds_frame_ice, R.drawable.ds_frame_jungle, R.drawable.ds_frame_fire)

/** האווטאר בעיגול עם מסגרת זהב (גם בתפריט הראשי) */
@Composable
fun AvatarCircle(index: Int, size: Dp, modifier: Modifier = Modifier, selected: Boolean = true, framed: Boolean = true) {
    val context = LocalContext.current
    val res = remember(index) { context.resources.getIdentifier("avatar_%02d".format(index), "drawable", context.packageName) }
    // the PROFILE FRAME reward of the Trophy Road: a real frame around the player's own avatar
    val frame = PlayerHub.frame
    if (selected && framed && frame > 0) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(size * 0.72f).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF3A5BD9), Color(0xFF101A52)))),
                contentAlignment = Alignment.Center
            ) { if (res != 0) Image(painterResource(res), "Avatar", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Image(painterResource(FRAME_ART[frame]), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        return
    }
    Box(
        modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFF3A5BD9), Color(0xFF101A52))))
            .border(size * 0.05f, if (selected) GameColors.Yellow else Color(0xFF4A5C9A), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (res != 0) Image(painterResource(res), "Avatar", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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

/** the WORLDS half of JOURNEY: a trophy for every finished stage, two worlds in a row */
@Composable
internal fun TrophiesTab(m: ShopMetrics) {
    val u = m.u
    val (have, total) = trophyCounts()
    val list = Journey.worlds.withIndex().filter { it.value.style?.testMode == false }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedText("$have / $total STAGES", fontSize = (u * 46f).tsp(), color = Ds.Gold, maxLines = 1, tight = true, modifier = Modifier.weight(1f))
            for ((n, t) in listOf(1 to "1 star", 2 to "2 stars", 3 to "3 stars")) {
                TrophyIcon(n, u * 46f)
                Spacer(Modifier.width(u * 8f))
                OutlinedText(t, fontSize = (u * 30f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
                Spacer(Modifier.width(u * 24f))
            }
        }
        Spacer(Modifier.height(u * 18f))
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(u * 16f)) {
            for (pair in list.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth()) {
                    for ((i, w) in pair) SystemCard(m, Modifier.weight(1f)) {
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = u * 22f, vertical = u * 14f)) {
                            val t = "${i + 1}. ${w.title}"
                            val tw = maxWidth
                            Column {
                                OutlinedText(t, fontSize = fitFont(t, u * 36f, tw), maxLines = 1, tight = true)
                                Spacer(Modifier.height(u * 8f))
                                Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    for (s in 1..JourneyStages.COUNT) TrophyIcon(
                                        PlayerProfile.stageStars(w.style!!, s).let { n -> if (n == 3 && s == JourneyStages.BOSS) 4 else n }, u * 76f
                                    )
                                }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** גביע מצויר: 0 = עוד לא (כהה ושקוף), 1 ארד, 2 כסף, 3 זהב, 4 = האגדי (שלב בוס ב-3 כוכבים) */
@Composable
fun TrophyIcon(stars: Int, size: Dp, modifier: Modifier = Modifier) {
    val res = when (stars) {
        4 -> com.arsniper.R.drawable.trophy_legend
        3 -> com.arsniper.R.drawable.trophy_gold
        2 -> com.arsniper.R.drawable.trophy_silver
        1 -> com.arsniper.R.drawable.trophy_bronze
        else -> com.arsniper.R.drawable.trophy_wood
    }
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(res), "Trophy",
        modifier = modifier.size(size), alpha = if (stars > 0) 1f else 0.35f,
        colorFilter = if (stars > 0) null else androidx.compose.ui.graphics.ColorFilter.tint(Color(0xFF55608A), androidx.compose.ui.graphics.BlendMode.SrcAtop)
    )
}

/** סמל הדרגה (ROOKIE עד CHAMPION) */
@Composable
fun TierEmblem(tier: PlayerProfile.Tier, size: Dp, modifier: Modifier = Modifier) {
    val list = listOf(
        com.arsniper.R.drawable.tier_1, com.arsniper.R.drawable.tier_2, com.arsniper.R.drawable.tier_3,
        com.arsniper.R.drawable.tier_4, com.arsniper.R.drawable.tier_5, com.arsniper.R.drawable.tier_6
    )
    val i = PlayerProfile.TIERS.indexOfFirst { it.name == tier.name }.coerceIn(0, list.size - 1)
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(list[i]), tier.name, modifier = modifier.size(size))
}

@Composable
private fun NameDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf(PlayerProfile.playerName) }
    com.arsniper.ui.components.GameDialog("YOUR NAME", null, "SAVE", { if (text.isNotBlank()) PlayerProfile.setPlayerName(text); onClose() }, com.arsniper.R.drawable.hi_person, onDismiss = onClose) {
        androidx.compose.material3.OutlinedTextField(
            value = text, onValueChange = { text = it.take(PlayerProfile.MAX_NAME) }, singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 22.sp),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = Color(0xFF0A1738), focusedContainerColor = Color(0xFF0A1738), unfocusedBorderColor = Color(0xFF398DEB), focusedBorderColor = Color(0xFFFFC52E), cursorColor = Color.White
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

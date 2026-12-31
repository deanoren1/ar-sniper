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
 * פרופיל הדמות (Dean): אווטאר ושם לבחירה, רמה ו-XP, גביעים (גביע על כל שלב שהושלם: ארד = כוכב אחד,
 * כסף = שניים, זהב = שלושה), וסטטיסטיקות שאפשר להסתיר.
 */
@Composable
fun ProfileScreen(onBack: () -> Unit, modifier: Modifier = Modifier, initialTab: Int = 0, initialPicker: Boolean = false) {
    PlayerProfile.revision.hashCode()
    var tab by remember { mutableStateOf(initialTab) }
    var pickAvatar by remember { mutableStateOf(initialPicker) }
    var editName by remember { mutableStateOf(false) }

    SystemScreen(
        "PROFILE", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier,
        overlay = { m -> if (pickAvatar) AvatarPicker(m) { pickAvatar = false } }
    ) { m ->
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(m.gutter)) {
            PlayerCard(m, Modifier.width(m.w * 0.31f).fillMaxHeight(), onAvatar = { pickAvatar = true }, onName = { editName = true })
            SystemPanel(m, Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().padding(m.u * 30f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(m.u * 20f), modifier = Modifier.fillMaxWidth()) {
                        SystemTab(m, "TROPHY ROAD", R.drawable.trophy_gold, tab == 0, Modifier.weight(1.22f)) { tab = 0 }
                        SystemTab(m, "JOURNEY", R.drawable.ds_ic_flag, tab == 1, Modifier.weight(1f)) { tab = 1 }
                        SystemTab(m, "STATS", R.drawable.ds_ic_stats, tab == 2, Modifier.weight(0.9f)) { tab = 2 }
                    }
                    Spacer(Modifier.height(m.u * 26f))
                    Box(Modifier.fillMaxWidth().weight(1f)) {
                        when (tab) {
                            0 -> RoadTab(m)
                            1 -> TrophiesTab(m)
                            else -> StatsTab(m)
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
    SystemPanel(m, modifier, gold = true) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = u * 34f, vertical = u * 24f),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // the avatar takes the height that the rest leaves
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val av = minOf(maxHeight, maxWidth * 0.7f)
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
                    OutlinedText(PlayerProfile.playerName, fontSize = fitFont(PlayerProfile.playerName, u * 66f, w - u * 80f), maxLines = 1, tight = true)
                    Spacer(Modifier.width(u * 16f))
                    Image(painterResource(R.drawable.ds_ic_pencil), "Edit name", modifier = Modifier.size(u * 50f))
                }
            }
            Spacer(Modifier.height(u * 8f))
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val left = maxWidth - u * (146f + 112f + 40f)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    TierEmblem(tier, u * 146f)
                    Spacer(Modifier.width(u * 14f))
                    LevelBadge(lvl, u * 112f)
                    Spacer(Modifier.width(u * 22f))
                    Column {
                        OutlinedText(tier.name, fontSize = fitFont(tier.name, u * 46f, left), maxLines = 1, tight = true)
                        if (PlayerProfile.hasFlag("title_master"))
                            OutlinedText("MASTER TITLE", fontSize = fitFont("MASTER TITLE", u * 28f, left), color = Ds.Gold, maxLines = 1, tight = true)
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

/** האווטאר בעיגול עם מסגרת זהב (גם בתפריט הראשי) */
@Composable
fun AvatarCircle(index: Int, size: Dp, modifier: Modifier = Modifier, selected: Boolean = true, framed: Boolean = true) {
    val context = LocalContext.current
    val res = remember(index) { context.resources.getIdentifier("avatar_%02d".format(index), "drawable", context.packageName) }
    // the PROFILE FRAME reward of the Trophy Road: a real frame around the player's own avatar
    if (selected && framed && PlayerProfile.hasFlag("frame_gold")) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(size * 0.72f).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0xFF3A5BD9), Color(0xFF101A52)))),
                contentAlignment = Alignment.Center
            ) { if (res != 0) Image(painterResource(res), "Avatar", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            Image(painterResource(R.drawable.ds_frame), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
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

/** the avatar as a tile, as on Dean's sheet: the whole picture, light blue rim, gold when chosen */
@Composable
private fun AvatarTile(index: Int, h: Dp, selected: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val res = remember(index) { context.resources.getIdentifier("avatar_%02d".format(index), "drawable", context.packageName) }
    val shape = RoundedCornerShape(h * 0.17f)
    Box(
        Modifier.size(h * (353f / 309f), h).clip(shape).background(Color(0xFF2A1470))
            .border(h * (if (selected) 0.04f else 0.018f), if (selected) Ds.Gold else Color(0xFFB9C8FF), shape)
            .clickable(onClick = onClick)
    ) { if (res != 0) Image(painterResource(res), "Avatar $index", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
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

/** JOURNEY: a trophy for every finished stage, two worlds in a row */
@Composable
private fun TrophiesTab(m: ShopMetrics) {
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
private fun StatsTab(m: ShopMetrics) {
    val u = m.u
    val on = PlayerProfile.showStats
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedText("Show stats", fontSize = (u * 38f).tsp(), maxLines = 1, tight = true)
            Spacer(Modifier.width(u * 20f))
            Box(
                Modifier.size(u * 112f, u * 60f).clip(RoundedCornerShape(50))
                    .background(if (on) Color(0xFF35D65C) else Ds.Disabled).border(u * 4f, Color(0xFF0A1738), RoundedCornerShape(50))
                    .clickable(remember { MutableInteractionSource() }, null) { PlayerProfile.showStats = !on },
                contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
            ) { Box(Modifier.padding(u * 8f).size(u * 44f).clip(CircleShape).background(Color.White)) }
        }
        Spacer(Modifier.height(u * 20f))
        if (!on) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OutlinedText("Stats are hidden", fontSize = (u * 44f).tsp(), color = Ds.Muted, outline = null)
            }
            return@Column
        }
        val games = PlayerProfile.gamesPlayed
        val f = { v: Int -> String.format(java.util.Locale.US, "%,d", v) }
        val tiles = listOf(
            "Games" to f(games), "Wins" to f(PlayerProfile.wins),
            "Win rate" to if (games > 0) "${PlayerProfile.wins * 100 / games}%" else "-", "Kills" to f(PlayerProfile.kills),
            "Best wave" to f(PlayerProfile.bestWave), "Best run" to f(PlayerProfile.bestRunCoins),
            "Trophies" to f(PlayerProfile.trophies), "Coins earned" to f(PlayerProfile.lifetimeCoins)
        )
        for ((r, row) in tiles.chunked(4).withIndex()) {
            if (r > 0) Spacer(Modifier.height(u * 18f))
            Row(horizontalArrangement = Arrangement.spacedBy(u * 18f), modifier = Modifier.fillMaxWidth().weight(1f)) {
                for ((label, value) in row) SystemCard(m, Modifier.weight(1f).fillMaxHeight()) {
                    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = u * 14f), contentAlignment = Alignment.Center) {
                        val w = maxWidth
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            OutlinedText(value, fontSize = fitFont(value, u * 68f, w), color = Ds.Gold, maxLines = 1, tight = true)
                            Spacer(Modifier.height(u * 6f))
                            OutlinedText(label, fontSize = fitFont(label, u * 34f, w), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
                        }
                    }
                }
            }
        }
    }
}

/** the picture of a Trophy Road reward */
private fun rewardArt(r: PlayerProfile.RoadReward): Int = when {
    r.coins >= 1000 -> R.drawable.shop_coin3
    r.coins > 0 -> R.drawable.shop_coin1
    r.item == "smg" -> R.drawable.arm_w_smg
    r.item == "rocket_pod" -> R.drawable.arm_w_rocket_pod
    r.item == "skin_jungle" -> R.drawable.arm_w_skin_jungle
    r.item == "skin_galaxy" -> R.drawable.arm_w_skin_galaxy
    r.flag == "frame_gold" -> R.drawable.ds_frame
    r.flag == "shot_fx" -> R.drawable.ds_shotfx
    else -> R.drawable.ds_medal
}

/** Trophy Road: a road that scrolls sideways. A card per reward and, under it, its node on the progress line.
 *  Rewards open by the best trophy count and stay for good (they have to be claimed). */
@Composable
private fun RoadTab(m: ShopMetrics) {
    val u = m.u
    val best = PlayerProfile.trophiesBest
    val road = PlayerProfile.ROAD
    // open at the first reward that is not claimed yet
    val start = remember { road.indices.firstOrNull { !PlayerProfile.roadClaimed(it) }?.let { maxOf(0, it - 1) } ?: 0 }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val gap = u * 18f
        // 4.4 cards: the cut card shows that the road goes on
        val cw = (maxWidth - gap * 4f) / 4.4f
        val lineH = u * 118f
        val ch = maxHeight - lineH - u * 14f
        val state = androidx.compose.foundation.lazy.rememberLazyListState(start)
        androidx.compose.foundation.lazy.LazyRow(state = state, modifier = Modifier.fillMaxSize().fadeRight(u * 70f) { state.canScrollForward }) {
            items(road.size) { i ->
                val r = road[i]
                val claimed = PlayerProfile.roadClaimed(i)
                val ready = PlayerProfile.roadReady(i)
                val reached = best >= r.at
                Column(Modifier.width(cw + gap)) {
                    SystemCard(m, Modifier.size(cw, ch), selected = ready) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize().padding(horizontal = u * 14f, vertical = u * 18f)
                        ) {
                            Image(
                                painterResource(rewardArt(r)), null, contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth().weight(1f), alpha = if (reached) 1f else 0.8f
                            )
                            Spacer(Modifier.height(u * 8f))
                            val title = r.title.substringAfter(": ")
                            val words = title.split(' ')
                            val lines = if (words.size > 1) listOf(words.dropLast(1).joinToString(" "), words.last()) else listOf(title)
                            val fs = lines.minOf { l -> fitFont(l, u * 40f, cw - u * 32f).value }
                            Box(Modifier.height(u * 96f), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    for (l in lines) OutlinedText(l, fontSize = fs.sp, maxLines = 1, tight = true)
                                }
                            }
                            Spacer(Modifier.height(u * 10f))
                            val bw = cw - u * 40f
                            val bh = u * 78f
                            if (ready) GreenButton(m, "CLAIM", bw, bh) { PlayerProfile.claimRoad(i) }
                            else Box(
                                Modifier.size(bw, bh).background(if (claimed) Color(0x3335D65C) else Color(0xFF2A4174), RoundedCornerShape(bh * 0.42f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (claimed) OutlinedText("CLAIMED", fontSize = fitFont("CLAIMED", bh * 0.44f, bw * 0.8f), color = Color(0xFF8BF552), maxLines = 1, tight = true)
                                else com.arsniper.ui.components.IconGlyph(com.arsniper.ui.components.GameIcon.Lock, size = bh * 0.62f, tint = Color(0xFFC9D8F5))
                            }
                        }
                    }
                    Spacer(Modifier.height(u * 14f))
                    // this reward's piece of the line: from the previous node to this one, and half way on
                    Canvas(Modifier.width(cw + gap).height(u * 56f)) {
                        val cx = cw.toPx() / 2f
                        val y = size.height / 2f
                        val t = u.toPx() * 18f
                        val step = size.width
                        val prevAt = if (i == 0) 0 else road[i - 1].at
                        // how far the best count is between the two nodes; the segment left of the node lies half here, half in the previous cell
                        val seg = ((best - prevAt).toFloat() / (r.at - prevAt)).coerceIn(0f, 1f)
                        val x0 = if (i == 0) 0f else cx - step
                        val dark = Color(0xFF3E5C94)
                        drawLine(dark, Offset(maxOf(0f, x0), y), Offset(cx, y), t)
                        val gx = x0 + (cx - x0) * seg
                        if (gx > 0f) drawLine(Ds.Gold, Offset(maxOf(0f, x0), y), Offset(gx, y), t)
                        if (i < road.size - 1) {
                            val nseg = ((best - r.at).toFloat() / (road[i + 1].at - r.at)).coerceIn(0f, 1f)
                            drawLine(dark, Offset(cx, y), Offset(step, y), t)
                            val nx = cx + step * nseg
                            if (nseg > 0f) drawLine(Ds.Gold, Offset(cx, y), Offset(minOf(step, nx), y), t)
                        }
                        val rad = size.height / 2f
                        drawCircle(Color(0xFF0A1738), rad, Offset(cx, y))
                        drawCircle(if (claimed) Color(0xFF2DBE4E) else if (reached) Ds.Gold else Color(0xFF6E8CC4), rad * 0.84f, Offset(cx, y))
                        if (claimed) {
                            val p = Path().apply { moveTo(cx - rad * 0.38f, y); lineTo(cx - rad * 0.1f, y + rad * 0.3f); lineTo(cx + rad * 0.42f, y - rad * 0.32f) }
                            drawPath(p, Color.White, style = Stroke(width = rad * 0.22f, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        } else drawCircle(if (reached) Color(0xFFB87512) else Color(0xFF1B3266), rad * 0.5f, Offset(cx, y))
                    }
                    Box(Modifier.width(cw).height(u * 62f), contentAlignment = Alignment.Center) {
                        OutlinedText("%,d".format(java.util.Locale.US, r.at), fontSize = (u * 44f).tsp(), color = if (reached) Ds.Gold else Color.White, maxLines = 1, tight = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun AvatarPicker(m: ShopMetrics, onClose: () -> Unit) {
    val u = m.u
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000010))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.Center
    ) {
        SystemPanel(m, Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}, gold = true) {
            Column(Modifier.padding(u * 40f), horizontalAlignment = Alignment.CenterHorizontally) {
                OutlinedText("CHOOSE AVATAR", fontSize = (u * 60f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                Spacer(Modifier.height(u * 26f))
                for (row in (1..PlayerProfile.AVATARS).chunked(4)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(u * 20f)) {
                        for (i in row) {
                            AvatarTile(i, u * 204f, selected = i == PlayerProfile.avatar) { PlayerProfile.setAvatar(i); onClose() }
                        }
                    }
                    Spacer(Modifier.height(u * 20f))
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

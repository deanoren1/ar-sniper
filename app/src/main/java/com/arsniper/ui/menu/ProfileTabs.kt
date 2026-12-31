package com.arsniper.ui.menu

import androidx.annotation.DrawableRes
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerHub
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.ArenaStyle
import com.arsniper.game.progress.Goals
import com.arsniper.ui.components.CheckDot
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.GoldButton
import com.arsniper.ui.components.LabelBar
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SmallTab
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.fitFont
import com.arsniper.ui.shop.tsp

internal fun num(v: Int): String = String.format(java.util.Locale.US, "%,d", v)
internal fun worldName(st: ArenaStyle): String = st.title.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

/** a drawable by its name (arm_w_smg, jw_bg_jungle); 0 = there is none */
@Composable
internal fun drawableId(name: String): Int {
    val c = LocalContext.current
    return remember(name) { c.resources.getIdentifier(name, "drawable", c.packageName) }
}

/** the trophies between the present rank and the next one, for the bars */
internal fun trophyBar(): Pair<Float, String> {
    val t = PlayerProfile.trophies
    val top = PlayerProfile.tierOf(t).to
    return if (top == null) 1f to num(t) else t.toFloat() / top to "${num(t)} / ${num(top)}"
}

/** one statistic: icon and label on top, the number under them */
@Composable
internal fun StatTile(m: ShopMetrics, @DrawableRes icon: Int, label: String, value: String, modifier: Modifier) {
    SystemCard(m, modifier) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = m.u * 12f, vertical = m.u * 8f), contentAlignment = Alignment.Center) {
            val w = maxWidth
            val h = minOf(maxHeight, m.u * 180f)
            val ic = h * 0.5f
            val lines = label.split('\n')
            val fs = lines.minOf { fitFont(it, h * 0.2f, w - ic - m.u * 14f).value }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(icon), null, modifier = Modifier.size(ic))
                    Spacer(Modifier.width(m.u * 12f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        for (l in lines) OutlinedText(l, fontSize = fs.sp, outlineWidth = 5f, maxLines = 1, tight = true)
                    }
                }
                OutlinedText(value, fontSize = fitFont(value, h * 0.4f, w), maxLines = 1, tight = true)
            }
        }
    }
}

// ───────────── OVERVIEW ─────────────

@Composable
internal fun OverviewTab(m: ShopMetrics, onRoad: () -> Unit, onArmory: () -> Unit, onGoals: () -> Unit) {
    val u = m.u
    val hidden = !PlayerProfile.showStats
    fun v(s: String) = if (hidden) "•••" else s
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(u * 18f)) {
        RoadBanner(m, Modifier.fillMaxWidth().weight(1.32f), onRoad)
        Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth().weight(0.95f)) {
            StatTile(m, R.drawable.hi_target, "BATTLES\nPLAYED", v(num(PlayerProfile.gamesPlayed)), Modifier.weight(1f).fillMaxHeight())
            StatTile(m, R.drawable.arm_star, "TOTAL\nSTARS", v(num(PlayerProfile.totalStageStars())), Modifier.weight(1f).fillMaxHeight())
            StatTile(m, R.drawable.hi_monster, "MONSTERS\nDEFEATED", v(num(PlayerProfile.kills)), Modifier.weight(1f).fillMaxHeight())
            StatTile(m, R.drawable.hi_hourglass, "PLAY\nTIME", v(PlayerHub.playTimeText()), Modifier.weight(1f).fillMaxHeight())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth().weight(1.2f)) {
            Loadout(m, Modifier.weight(1.62f).fillMaxHeight(), onArmory)
            // achievements: the goals that were reached, of all goals
            SystemCard(m, Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, null, onClick = onGoals)) {
                val done = Goals.all.count { PlayerProfile.isClaimed(it) || PlayerProfile.canClaim(it) }
                BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = u * 20f, vertical = u * 14f)) {
                    val h = maxHeight
                    val w = maxWidth
                    Column(Modifier.fillMaxSize()) {
                        OutlinedText("ACHIEVEMENTS", fontSize = fitFont("ACHIEVEMENTS", u * 34f, w), maxLines = 1, tight = true)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().weight(1f)) {
                            Image(painterResource(R.drawable.hi_laurel), null, modifier = Modifier.size(minOf(h * 0.68f, u * 136f)))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { OutlinedText("$done / ${Goals.all.size}", fontSize = (u * 50f).tsp(), maxLines = 1, tight = true) }
                            Chevron(u * 44f)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun Chevron(size: Dp) {
    Canvas(Modifier.size(size * 0.7f, size)) {
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(this@Canvas.size.width * 0.2f, this@Canvas.size.height * 0.08f); lineTo(this@Canvas.size.width * 0.8f, this@Canvas.size.height * 0.5f); lineTo(this@Canvas.size.width * 0.2f, this@Canvas.size.height * 0.92f)
        }
        val st = { w: Float -> androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round) }
        drawPath(p, Color(0xFF06122E), style = st(this.size.height * 0.34f))
        drawPath(p, Color(0xFF6FD0FF), style = st(this.size.height * 0.18f))
    }
}

/** the purple strip that leads to the TROPHY ROAD: progress to the next rank, and the next reward in the sun */
@Composable
private fun RoadBanner(m: ShopMetrics, modifier: Modifier, onRoad: () -> Unit) {
    val u = m.u
    val shape = RoundedCornerShape(u * 30f)
    val next = PlayerProfile.ROAD.indices.firstOrNull { !PlayerProfile.roadClaimed(it) }
    val ready = PlayerHub.roadReadyCount() > 0
    BoxWithConstraints(modifier.clip(shape).border(u * 5f, Color(0xFFB07BFF), shape).clickable(remember { MutableInteractionSource() }, null, onClick = onRoad)) {
        val w = maxWidth
        val h = maxHeight
        Image(painterResource(R.drawable.hub_banner), null, contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd, modifier = Modifier.fillMaxSize())
        // the left side is calmer, for the words
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0x99250A6E), 0.55f to Color(0x33250A6E), 0.7f to Color.Transparent)))
        Column(Modifier.width(w * 0.6f).fillMaxHeight().padding(start = u * 30f, top = u * 10f, bottom = u * 18f), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(minOf(h * 0.48f, u * 110f)))
                Spacer(Modifier.width(u * 16f))
                OutlinedText("TROPHY ROAD", fontSize = fitFont("TROPHY ROAD", u * 62f, w * 0.6f - u * 180f), color = Ds.Gold, outline = Color(0xFF2A0A5E), outlineWidth = 12f, maxLines = 1, tight = true)
            }
            val (f, t) = trophyBar()
            LabelBar(m, f, t, gold = true, modifier = Modifier.fillMaxWidth()) { bh -> Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(bh)) }
        }
        val bw = minOf(w * 0.3f, u * 340f)
        Column(Modifier.align(Alignment.CenterEnd).width(bw + u * 24f).fillMaxHeight().padding(end = u * 24f, top = u * 8f, bottom = u * 18f), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(if (next != null) rewardArt(PlayerProfile.ROAD[next]) else R.drawable.hi_laurel), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().weight(1f))
            GoldButton(m, if (ready) "CLAIM REWARD" else "VIEW ROAD", bw, u * 74f, onClick = onRoad)
        }
    }
}

/** the weapon, the ability and the skin in use; a tap opens the armory */
@Composable
private fun Loadout(m: ShopMetrics, modifier: Modifier, onArmory: () -> Unit) {
    val u = m.u
    SystemCard(m, modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onArmory)) {
        val gun = PlayerProfile.armoryWeapon
        BoxWithConstraints(Modifier.fillMaxSize().padding(u * 14f)) {
            val h = maxHeight
            val tile = minOf(h, (maxWidth - u * 28f) * 0.26f)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(u * 14f), modifier = Modifier.fillMaxSize()) {
                val shape = RoundedCornerShape(u * 24f)
                // the gun fills its tile; its name and level stand on the left
                BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFF32107E), Color(0xFF7A35E8), Color(0xFF4A1BA8))), shape).border(u * 3f, Color(0xFF9A6BFF), shape)) {
                    val w = maxWidth
                    val art = drawableId("arm_w_$gun")
                    val wide = w > h * 1.9f
                    if (art != 0) Image(
                        painterResource(art), null, contentScale = ContentScale.Fit, alignment = if (wide) Alignment.CenterEnd else Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize().padding(start = u * 8f, end = u * 10f, top = u * 6f, bottom = if (wide) u * 6f else h * 0.24f)
                    )
                    Column(Modifier.align(if (wide) Alignment.CenterStart else Alignment.BottomStart).padding(start = u * 16f, bottom = if (wide) u * 0f else u * 6f)) {
                        val room = if (wide) w - h * 1.5f else w - u * 24f
                        if (wide) OutlinedText("LOADOUT", fontSize = fitFont("LOADOUT", u * 34f, room), maxLines = 1, tight = true)
                        val t = Armory.item(gun)?.title ?: ""
                        if (wide) for (l in t.split(' ')) OutlinedText(l, fontSize = fitFont(l, u * 26f, room), color = Color(0xFFE0D0FF), outline = null, maxLines = 1, tight = true)
                        OutlinedText("Lv. ${PlayerProfile.armoryLevel(gun)}", fontSize = (u * 34f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                    }
                }
                Slot(m, "ABILITY", PlayerProfile.armoryAbility, tile)
                Slot(m, "SKIN", PlayerProfile.armorySkin, tile)
            }
        }
    }
}

@Composable
private fun Slot(m: ShopMetrics, label: String, id: String, size: Dp) {
    val u = m.u
    val shape = RoundedCornerShape(u * 24f)
    val art = if (id.isEmpty()) 0 else drawableId("arm_w_$id")
    Box(Modifier.size(size).background(Brush.verticalGradient(listOf(Color(0xFF17479E), Color(0xFF0B2358))), shape).border(u * 4f, Color(0xFF8FD4FF), shape)) {
        if (art != 0) Image(painterResource(art), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(start = u * 8f, end = u * 8f, top = u * 6f, bottom = size * 0.22f))
        else Box(Modifier.fillMaxSize().padding(bottom = size * 0.18f), contentAlignment = Alignment.Center) { OutlinedText("+", fontSize = (size * 0.44f).tsp(), color = Ds.Muted, maxLines = 1, tight = true) }
        OutlinedText(label, fontSize = fitFont(label, size * 0.2f, size * 0.86f), maxLines = 1, tight = true, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 6f))
    }
}

// ───────────── STATS ─────────────

@Composable
internal fun StatsTab(m: ShopMetrics) {
    val u = m.u
    val on = PlayerProfile.showStats
    fun v(s: String) = if (on) s else "•••"
    val (open, all) = PlayerHub.worldsUnlocked()
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(u * 14f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedText("GAME STATISTICS", fontSize = (u * 42f).tsp(), maxLines = 1, tight = true, modifier = Modifier.weight(1f))
            OutlinedText("Show stats", fontSize = (u * 30f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            Spacer(Modifier.width(u * 14f))
            Toggle(m, on) { PlayerProfile.showStats = !on }
        }
        val tiles = listOf(
            Triple(R.drawable.hi_target, "BATTLES\nPLAYED", num(PlayerProfile.gamesPlayed)),
            Triple(R.drawable.arm_star, "STARS\nCOLLECTED", num(PlayerProfile.totalStageStars())),
            Triple(R.drawable.hi_monster, "MONSTERS\nDEFEATED", num(PlayerProfile.kills)),
            Triple(R.drawable.hi_boss, "BOSSES\nDEFEATED", num(PlayerHub.bosses)),
            Triple(R.drawable.hi_map, "WORLDS\nUNLOCKED", "$open / $all"),
            Triple(R.drawable.hi_photo, "PHOTO\nARENAS", num(PlayerProfile.photoCount)),
            Triple(R.drawable.hi_chip, "AI WORLDS\nCREATED", num(PlayerHub.aiWorlds)),
            Triple(R.drawable.hi_hourglass, "PLAY\nTIME", PlayerHub.playTimeText())
        )
        for (row in tiles.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth().weight(1f)) {
            for ((ic, l, x) in row) StatTile(m, ic, l, v(x), Modifier.weight(1f).fillMaxHeight())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(u * 16f), modifier = Modifier.fillMaxWidth().weight(1.08f)) {
            val top = PlayerHub.topStage()
            SystemCard(m, Modifier.weight(1.35f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(u * 14f)) {
                    val pic = drawableId("jw_bg_" + (top?.first ?: ArenaStyle.Classic).name.lowercase())
                    val shape = RoundedCornerShape(u * 22f)
                    if (pic != 0) Image(painterResource(pic), null, contentScale = ContentScale.Crop, modifier = Modifier.weight(0.8f).fillMaxHeight().clip(shape).border(u * 4f, Color(0xFF8FD4FF), shape))
                    Spacer(Modifier.width(u * 20f))
                    BoxWithConstraints(Modifier.weight(1f)) {
                        val w = maxWidth
                        Column {
                            OutlinedText("TOP STAGE", fontSize = (u * 34f).tsp(), maxLines = 1, tight = true)
                            val t = if (top == null || !on) (if (on) "Play the journey!" else "•••") else "${worldName(top.first)}, stage ${top.second}"
                            OutlinedText(t, fontSize = fitFont(t, u * 30f, w), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
                            Spacer(Modifier.height(u * 4f))
                            Row(horizontalArrangement = Arrangement.spacedBy(u * 6f)) {
                                for (i in 1..3) Image(painterResource(if (on && (top?.third ?: 0) >= i) R.drawable.arm_star else R.drawable.arm_star_off), null, modifier = Modifier.size(u * 44f))
                            }
                        }
                    }
                }
            }
            SystemCard(m, Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxSize().padding(u * 14f)) {
                    Image(painterResource(R.drawable.hi_flame), null, modifier = Modifier.size(u * 118f))
                    Spacer(Modifier.width(u * 14f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        OutlinedText("BEST STREAK", fontSize = (u * 34f).tsp(), maxLines = 1, tight = true)
                        val b = PlayerHub.bestStreak
                        OutlinedText(v(if (b == 1) "1 stage" else "$b stages"), fontSize = (u * 44f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
                    }
                }
            }
        }
    }
}

/** the on / off switch of the system screens */
@Composable
internal fun Toggle(m: ShopMetrics, on: Boolean, onClick: () -> Unit) {
    val u = m.u
    Box(
        Modifier.size(u * 112f, u * 60f).clip(RoundedCornerShape(50))
            .background(if (on) Color(0xFF35D65C) else Ds.Disabled).border(u * 4f, Color(0xFF0A1738), RoundedCornerShape(50))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart
    ) { Box(Modifier.padding(u * 8f).size(u * 44f).clip(CircleShape).background(Color.White)) }
}

// ───────────── JOURNEY ─────────────

private val DAY = java.text.SimpleDateFormat("MMM d", java.util.Locale.US)

@Composable
internal fun JourneyTab(m: ShopMetrics, initialSub: Int) {
    val u = m.u
    var sub by rememberSaveable { mutableStateOf(initialSub.coerceIn(0, 1)) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OutlinedText("YOUR GAME JOURNEY", fontSize = (u * 42f).tsp(), maxLines = 1, tight = true, modifier = Modifier.weight(1f))
            SmallTab(m, "STORY", sub == 0, Modifier.width(u * 190f), u * 62f) { sub = 0 }
            Spacer(Modifier.width(u * 14f))
            SmallTab(m, "WORLDS", sub == 1, Modifier.width(u * 190f), u * 62f) { sub = 1 }
        }
        Spacer(Modifier.height(u * 16f))
        if (sub == 1) { TrophiesTab(m); return@Column }
        val list = PlayerHub.journal()
        if (list.isEmpty()) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Image(painterResource(R.drawable.hi_island), null, modifier = Modifier.size(u * 260f))
                OutlinedText("Your story starts with the first world you finish", fontSize = (u * 36f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            }
            return@Column
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            for ((i, e) in list.withIndex()) JournalRow(m, e, first = i == 0, last = i == list.size - 1)
        }
    }
}

@Composable
private fun JournalRow(m: ShopMetrics, e: PlayerHub.Entry, first: Boolean, last: Boolean) {
    val u = m.u
    val h = u * 104f
    val st = ArenaStyle.values().firstOrNull { it.name == e.arg }
    val (title, text) = when (e.type) {
        "world" -> "${st?.let { worldName(it) } ?: e.arg} unlocked" to "A new world is open for you!"
        "done" -> "${st?.let { worldName(it) } ?: e.arg} finished" to "You defeated the boss of this world!"
        "ai" -> "First AI world" to "You created your first AI world!"
        "stars" -> "${e.arg} stars reached" to "Amazing! You collected ${e.arg} stars."
        "tier" -> "${e.arg.lowercase().replaceFirstChar { it.uppercase() }} rank" to "You advanced to the ${e.arg.lowercase()} rank!"
        "level" -> "Level ${e.arg}" to "You reached player level ${e.arg}!"
        else -> e.arg to ""
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(h + u * 10f)) {
        // the green line of the story
        Box(Modifier.width(u * 74f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val x = size.width / 2f
                drawLine(
                    Color(0xFF35D65C), Offset(x, if (first) size.height / 2f else 0f), Offset(x, if (last) size.height / 2f else size.height), u.toPx() * 6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(u.toPx() * 14f, u.toPx() * 10f))
                )
            }
            CheckDot(u * 52f)
        }
        SystemCard(m, Modifier.weight(1f).height(h)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(start = u * 8f, end = u * 26f)) {
                Box(Modifier.width(u * 200f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val ic = Modifier.size(h * 0.82f)
                    when (e.type) {
                        "world", "done" -> {
                            val pic = st?.let { drawableId("jw_bg_" + it.name.lowercase()) } ?: 0
                            val s = RoundedCornerShape(u * 20f)
                            if (pic != 0) Image(painterResource(pic), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().padding(vertical = u * 8f).clip(s))
                            if (e.type == "done") Image(painterResource(R.drawable.trophy_gold), null, modifier = Modifier.size(h * 0.7f))
                        }
                        "ai" -> Image(painterResource(R.drawable.hi_cards), null, modifier = ic)
                        "stars" -> Image(painterResource(R.drawable.arm_star), null, modifier = ic)
                        "tier" -> PlayerProfile.TIERS.firstOrNull { it.name == e.arg }?.let { TierEmblem(it, h * 0.86f) }
                        else -> LevelBadge(e.arg.toIntOrNull() ?: 0, h * 0.8f)
                    }
                }
                Spacer(Modifier.width(u * 24f))
                BoxWithConstraints(Modifier.weight(1f)) {
                    val w = maxWidth
                    Column {
                        OutlinedText(title, fontSize = fitFont(title, u * 38f, w), maxLines = 1, tight = true)
                        OutlinedText(text, fontSize = fitFont(text, u * 28f, w), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
                    }
                }
                OutlinedText(if (e.at == 0L) "Earlier" else DAY.format(java.util.Date(e.at)), fontSize = (u * 28f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
            }
        }
    }
}

// ───────────── CUSTOMIZE ─────────────

@Composable
internal fun CustomizeTab(m: ShopMetrics, initialSub: Int) {
    val u = m.u
    var sub by rememberSaveable { mutableStateOf(initialSub) }
    Column(Modifier.fillMaxSize()) {
        OutlinedText("CUSTOMIZE YOUR PROFILE", fontSize = (u * 42f).tsp(), maxLines = 1, tight = true)
        Spacer(Modifier.height(u * 14f))
        Row(horizontalArrangement = Arrangement.spacedBy(u * 14f), modifier = Modifier.fillMaxWidth()) {
            listOf("AVATAR", "FRAME", "TITLE", "BADGE", "NAME COLOR").forEachIndexed { i, t -> SmallTab(m, t, sub == i, Modifier.weight(if (i == 4) 1.3f else 1f)) { sub = i } }
        }
        Spacer(Modifier.height(u * 20f))
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (sub) {
                0 -> Grid(m, PlayerProfile.AVATARS, 6, 353f / 309f, { PlayerProfile.avatar == it + 1 }, { null }, { PlayerProfile.setAvatar(it + 1) }) { i, _ ->
                    val r = drawableId("avatar_%02d".format(i + 1))
                    if (r != 0) Image(painterResource(r), "Avatar ${i + 1}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                1 -> Grid(m, PlayerHub.FRAMES.size, 5, 0.78f, { PlayerHub.frame == it }, { PlayerHub.FRAMES[it].lock() }, { PlayerHub.setFrame(it) }, { PlayerHub.FRAMES[it].name }) { i, h ->
                    val s = h * 0.62f
                    Box(Modifier.size(s), contentAlignment = Alignment.Center) {
                        val r = drawableId("avatar_%02d".format(PlayerProfile.avatar))
                        val a = if (i == 0) s * 0.94f else s * 0.72f
                        Box(Modifier.size(a).clip(CircleShape).then(if (i == 0) Modifier.border(s * 0.05f, Ds.Gold, CircleShape) else Modifier)) {
                            if (r != 0) Image(painterResource(r), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        if (i > 0) Image(painterResource(FRAME_ART[i]), null, modifier = Modifier.fillMaxSize())
                    }
                }
                2 -> Grid(m, PlayerHub.TITLES.size, 4, 1.7f, { PlayerHub.title == it }, { PlayerHub.TITLES[it].lock() }, { PlayerHub.setTitle(it) }) { i, _ ->
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = u * 18f), contentAlignment = Alignment.Center) {
                        val w = maxWidth
                        val words = PlayerHub.TITLES[i].name.split(' ')
                        val fs = words.minOf { fitFont(it, u * 44f, w).value }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) { for (l in words) OutlinedText(l, fontSize = fs.sp, color = if (i == 0) Ds.Muted else Color(0xFF7FD6FF), maxLines = 1, tight = true) }
                    }
                }
                3 -> Grid(m, PlayerProfile.TIERS.size, 6, 0.86f, { PlayerHub.badge == it }, { i -> PlayerProfile.TIERS[i].from.let { if (PlayerProfile.trophiesBest >= it) null else "${num(it)} trophies" } }, { PlayerHub.setBadge(it) }, { PlayerProfile.TIERS[it].name }) { i, h ->
                    TierEmblem(PlayerProfile.TIERS[i], h * 0.6f)
                }
                else -> Grid(m, PlayerHub.COLORS.size, 3, 2.2f, { PlayerHub.nameColor == it }, { i -> PlayerHub.COLORS[i].level.let { if (PlayerProfile.level >= it) null else "Level $it" } }, { PlayerHub.setNameColor(it) }) { i, _ ->
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = u * 18f), contentAlignment = Alignment.Center) {
                        OutlinedText(PlayerProfile.playerName, fontSize = fitFont(PlayerProfile.playerName, u * 60f, maxWidth), color = Color(PlayerHub.COLORS[i].argb), maxLines = 1, tight = true)
                    }
                }
            }
        }
    }
}

private fun PlayerHub.Look.lock(): String? = if (open()) null else need

/** tiles to choose from, as big as fits; green rim and a check on the chosen one, a lock and the way to open it on the others */
@Composable
private fun Grid(
    m: ShopMetrics, n: Int, cols: Int, aspect: Float, chosen: (Int) -> Boolean, lock: (Int) -> String?, pick: (Int) -> Unit,
    name: ((Int) -> String)? = null, art: @Composable (Int, Dp) -> Unit
) {
    val u = m.u
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val gap = u * 20f
        val rows = (n + cols - 1) / cols
        val h = minOf((maxHeight - gap * (rows - 1) - u * 12f) / rows, (maxWidth - gap * (cols - 1) - u * 12f) / cols / aspect)
        val w = h * aspect
        Column(verticalArrangement = Arrangement.spacedBy(gap), modifier = Modifier.padding(top = u * 6f)) {
            for (row in (0 until n).chunked(cols)) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                for (i in row) {
                    val on = chosen(i)
                    val need = lock(i)
                    val shape = RoundedCornerShape(minOf(h * 0.17f, u * 34f))
                    Box(Modifier.size(w, h)) {
                        Box(
                            Modifier.fillMaxSize().clip(shape).background(Brush.verticalGradient(listOf(Ds.CardTop, Ds.CardBottom)))
                                .border(u * (if (on) 9f else 5f), if (on) Color(0xFF3FE060) else Color(0xFF8FB4FF), shape)
                                .clickable(enabled = need == null) { pick(i) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                art(i, h)
                                name?.let { f -> OutlinedText(f(i), fontSize = fitFont(f(i), u * 36f, w * 0.86f), maxLines = 1, tight = true, modifier = Modifier.padding(top = u * 8f)) }
                                // the place of the lock line stays free, so the art does not jump
                                if (name != null) Spacer(Modifier.height(u * 34f))
                            }
                            if (need != null) {
                                Box(Modifier.fillMaxSize().background(Color(0x7A061030)))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC0A1738)).padding(vertical = u * 6f)
                                ) {
                                    Image(painterResource(R.drawable.hi_lock), "Locked", modifier = Modifier.size(u * 34f))
                                    Spacer(Modifier.width(u * 8f))
                                    OutlinedText(need, fontSize = fitFont(need, u * 28f, w * 0.72f), outline = null, maxLines = 1, tight = true)
                                }
                            }
                        }
                        if (on) CheckDot(minOf(h * 0.3f, u * 60f), Modifier.align(Alignment.TopEnd).padding(u * 2f))
                    }
                }
            }
        }
    }
}

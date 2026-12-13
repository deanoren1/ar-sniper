package com.arsniper.ui.shop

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.Armory
import com.arsniper.game.progress.ArmoryItem
import com.arsniper.game.progress.ArmoryTab
import com.arsniper.game.progress.Rarity
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.theme.GameButtonStyle

/**
 * ARMORY, after Dean's reference (purple cave, tabs on the left, 6 cards, details panel on the right).
 * Responsive: the header is 11% of the height; the body is split 16.5 / 51.5 / 30.5 of the usable width
 * (sidebar / cards / details) with equal gutters; the cards and the details panel size everything inside them
 * from the space they actually get (see ShopKit). All values shown are the player's real data.
 */
@Composable
fun ArmoryScreen(onBack: () -> Unit, onGetCurrency: () -> Unit = {}) {
    var tab by remember { mutableStateOf(ArmoryTab.Guns) }
    var selectedId by remember { mutableStateOf(PlayerProfile.armoryWeapon) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(1800); message = null } }
    PlayerProfile.revision.hashCode()

    val items = Armory.tab(tab)
    val selected = items.firstOrNull { it.id == selectedId } ?: items.first()

    androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
    Box(Modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.arm_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        ShopSafeArea { m ->
            Column(Modifier.fillMaxSize()) {
                ShopHeader(
                    m, onBack, PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets,
                    onCoins = onGetCurrency, onDiamonds = onGetCurrency, onAi = onGetCurrency,
                    titleAlignment = Alignment.CenterStart, showAi = false
                ) { hh -> ArmoryTitle(hh) }

                // the reference leaves the floor of the background open under the panels: details panel down to 92.5% of the
                // height, cards panel down to 77.5% (the sidebar's mascot still reaches the bottom)
                val panelH = m.h * 0.925f - m.headerH
                val cardsH = m.h * 0.775f - m.headerH
                Row(
                    horizontalArrangement = Arrangement.spacedBy(m.gutter),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter, end = m.gutter)
                ) {
                    ArmorySidebar(tab, m, Modifier.weight(17f).fillMaxHeight()) { t ->
                        tab = t
                        val list = Armory.tab(t)
                        selectedId = when (t) {
                            ArmoryTab.Skins -> PlayerProfile.armorySkin.ifEmpty { list.first().id }
                            ArmoryTab.Abilities -> PlayerProfile.armoryAbility.ifEmpty { list.first().id }
                            else -> list.firstOrNull { it.id == PlayerProfile.armoryWeapon }?.id ?: list.first().id
                        }
                    }

                    // middle: category bar and the 3x2 cards
                    Column(Modifier.weight(43f).height(cardsH), verticalArrangement = Arrangement.spacedBy(m.small)) {
                        CategoryBar(tab, m.u, Modifier.fillMaxWidth().height(m.u * 96f))
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            GlowFrame(Modifier.fillMaxSize(), corner = m.u * 60f, alpha = 0.55f)
                            BoxWithConstraints(Modifier.fillMaxSize().padding(m.u * 16f)) {
                                val g = gridCells(maxWidth, maxHeight, 3, 2, gap = m.u * 16f, minAspect = 0.84f, maxAspect = 1.1f)
                                items.take(6).forEachIndexed { i, item ->
                                    ItemTile(
                                        item, item.id == selected.id, g.cw, g.ch,
                                        Modifier.offset(g.x(i % 3), g.y(i / 3)).size(g.cw, g.ch)
                                    ) { selectedId = item.id }
                                }
                            }
                        }
                    }

                    // right: details of the selected item inside Dean's frame
                    Box(Modifier.weight(38.5f).height(panelH)) {
                        GlowFrame(Modifier.fillMaxSize(), corner = m.u * 70f)
                        DetailPanel(selected, Modifier.fillMaxSize(), onMessage = { message = it }, onGetCurrency = onGetCurrency)
                    }
                }
            }

            message?.let {
                OutlinedText(
                    it, fontSize = 16.sp, outline = null, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                        .background(Color(0xE6081028), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
    }
}

/** the "ARMORY" title: a rounded pill with a yellow crosshair, vertically centred in the header (reference) */
@Composable
private fun ArmoryTitle(hh: Dp) {
    val k = hh / 104f
    val shape = RoundedCornerShape(k * 40f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(hh * 0.78f)
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1868), Color(0xFF120A38))), shape)
            .border(k * 4f, Brush.horizontalGradient(listOf(Color(0xFF8A4DFF), Color(0xFFE07BFF), Color(0xFF8A4DFF))), shape)
            .padding(start = k * 22f, end = k * 34f)
    ) {
        Crosshair(Modifier.size(k * 62f))
        Spacer(Modifier.width(k * 16f))
        OutlinedText("ARMORY", fontSize = (k * 52f).tsp(), maxLines = 1, tight = true)
    }
}

/** the reference's yellow crosshair: ring, four ticks, centre dot, with a dark outline */
@Composable
private fun Crosshair(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val c = center
        val r = size.minDimension * 0.34f
        val yellow = Color(0xFFFFC21E)
        val dark = Color(0xFF3A1E00)
        for ((col, extra) in listOf(dark to size.minDimension * 0.05f, yellow to 0f)) {
            val sw = size.minDimension * 0.10f + extra
            drawCircle(col, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = sw))
            val a = size.minDimension * 0.5f - extra / 2f
            val b = r * 0.45f
            drawLine(col, androidx.compose.ui.geometry.Offset(c.x - a, c.y), androidx.compose.ui.geometry.Offset(c.x - b, c.y), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(col, androidx.compose.ui.geometry.Offset(c.x + a, c.y), androidx.compose.ui.geometry.Offset(c.x + b, c.y), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(col, androidx.compose.ui.geometry.Offset(c.x, c.y - a), androidx.compose.ui.geometry.Offset(c.x, c.y - b), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(col, androidx.compose.ui.geometry.Offset(c.x, c.y + a), androidx.compose.ui.geometry.Offset(c.x, c.y + b), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            drawCircle(col, size.minDimension * 0.07f + extra / 2f, c)
        }
    }
}

/**
 * The left menu, after the reference's GUNS button: every tab is the same drawn button (dark navy, blue rim, icon,
 * white label); the selected one is the same button in yellow with an arrow tip and a dark label. One shape, one
 * language, whichever is pressed. The mascot fills what is left below.
 */
@Composable
private fun ArmorySidebar(current: ArmoryTab, m: ShopMetrics, modifier: Modifier, onSelect: (ArmoryTab) -> Unit) {
    BoxWithConstraints(modifier) {
        val tabs = ArmoryTab.values()
        val gap = m.small
        val tabH = minOf(maxWidth / 3.2f, (maxHeight * 0.62f - gap * (tabs.size - 1)) / tabs.size)
        val tip = tabH * 0.32f
        val colW = maxWidth // read here: the column's scope cannot reach the outer constraints implicitly
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(gap)) {
            for (t in tabs) {
                val on = t == current
                val shape = TabShape(if (on) tip else 0.dp, tabH * 0.24f)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.width(if (on) colW else colW - tip).height(tabH)
                        .background(
                            if (on) Brush.verticalGradient(listOf(Color(0xFFFFE45A), Color(0xFFFFB31A), Color(0xFFF59300)))
                            else Brush.verticalGradient(listOf(Color(0xFF2B2F95), Color(0xFF1A1B66), Color(0xFF12124A))),
                            shape
                        )
                        .border(tabH * 0.05f, if (on) Color(0xFFFFF3B0) else Color(0xFF5468FF), shape)
                        .clickable(MutableInteractionSource(), null) { onSelect(t) }
                        .padding(start = tabH * 0.16f, end = tabH * 0.12f + (if (on) tip else 0.dp))
                ) {
                    TabIcon(t, Modifier.size(tabH * 0.66f))
                    Spacer(Modifier.width(tabH * 0.14f))
                    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        val label = t.title
                        OutlinedText(
                            label, fontSize = fitFont(label, tabH * 0.4f, maxWidth),
                            color = if (on) Color(0xFF1C1446) else Color.White,
                            outline = if (on) null else Color(0xFF0A0A2A),
                            maxLines = 1, tight = true
                        )
                    }
                }
            }
            Image(
                painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit, alignment = Alignment.BottomStart,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        }
    }
}

/** rounded button; with [tip] > 0 its right end is an arrow point (the selected tab) */
private class TabShape(private val tip: Dp, private val corner: Dp) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val t = with(density) { tip.toPx() }
        val r = with(density) { corner.toPx() }.coerceAtMost(size.height / 2f)
        val body = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width - t, size.height, r, r))
        }
        if (t <= 0f) return androidx.compose.ui.graphics.Outline.Generic(body)
        val arrow = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width - t - r, 0f)
            lineTo(size.width - t * 0.35f, size.height * 0.36f)
            quadraticTo(size.width, size.height * 0.5f, size.width - t * 0.35f, size.height * 0.64f)
            lineTo(size.width - t - r, size.height)
            close()
        }
        return androidx.compose.ui.graphics.Outline.Generic(
            androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Union, body, arrow)
        )
    }
}

/** the reference's double blue chevron between the levels */
@Composable
private fun DoubleChevron(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        for (x0 in listOf(0.04f, 0.5f)) {
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * x0, h * 0.06f)
                lineTo(w * (x0 + 0.24f), h * 0.06f)
                lineTo(w * (x0 + 0.46f), h * 0.5f)
                lineTo(w * (x0 + 0.24f), h * 0.94f)
                lineTo(w * x0, h * 0.94f)
                lineTo(w * (x0 + 0.22f), h * 0.5f)
                close()
            }
            drawPath(path, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF8FE4FF), Color(0xFF2E7BFF))))
        }
    }
}

/** the reference's big yellow up-arrow on the UPGRADE button */
@Composable
private fun UpArrow(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.5f, h * 0.02f)
            lineTo(w * 0.98f, h * 0.5f)
            lineTo(w * 0.7f, h * 0.5f)
            lineTo(w * 0.7f, h * 0.98f)
            lineTo(w * 0.3f, h * 0.98f)
            lineTo(w * 0.3f, h * 0.5f)
            lineTo(w * 0.02f, h * 0.5f)
            close()
        }
        drawPath(path, Color(0xFF5A3000), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.12f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFFFFE45A), Color(0xFFFFA514))))
    }
}

/** ASSAULT RIFLE -> Assault Rifle; short all-caps words stay (SMG, AR, AI) */
private fun titleCase(t: String): String = t.split(' ').joinToString(" ") { w ->
    if (w in setOf("SMG", "AR", "AI", "UFO")) w else w.lowercase().replaceFirstChar { it.uppercase() }
}

/** category bar above the cards: the tab's icon, name and tagline (the tagline shrinks to fit the bar) */
@Composable
private fun CategoryBar(tab: ArmoryTab, u: Dp, modifier: Modifier) {
    val tagline = when (tab) {
        ArmoryTab.Guns -> "Versatile primary weapons for any battle."
        ArmoryTab.Heavy -> "High-damage weapons with explosive power!"
        ArmoryTab.Special -> "Unique weapons that change the battle!"
        ArmoryTab.Skins -> "Customize your weapons with unique looks!"
        ArmoryTab.Abilities -> "Powers you trigger in battle."
    }
    BoxWithConstraints(
        modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1660), Color(0xFF140A36))), RoundedCornerShape(u * 43f))
            .border(u * 3f, Brush.horizontalGradient(listOf(Color(0xFF7A4DFF), Color(0xFFC06BFF), Color(0xFF7A4DFF))), RoundedCornerShape(u * 43f))
            .padding(horizontal = u * 18f)
    ) {
        val barW = maxWidth // read here: the bar's scope is not reachable implicitly inside the Row
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
            TabIcon(tab, Modifier.size(u * 76f, u * 68f))
            Spacer(Modifier.width(u * 14f))
            OutlinedText(tab.title, fontSize = fitFont(tab.title, u * 56f, barW * 0.34f), maxLines = 1, tight = true)
            Spacer(Modifier.width(u * 26f))
            OutlinedText("/", fontSize = (u * 40f).tsp(), color = Color(0xFF6A5AB0), maxLines = 1, tight = true)
            Spacer(Modifier.width(u * 12f))
            BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                // two balanced lines, split at the space nearest the middle, both at one size that fits
                val words = tagline.split(' ')
                var best = 1
                var bestDiff = Int.MAX_VALUE
                for (i in 1 until words.size) {
                    val d = kotlin.math.abs(words.take(i).joinToString(" ").length - words.drop(i).joinToString(" ").length)
                    if (d < bestDiff) { bestDiff = d; best = i }
                }
                val l1 = words.take(best).joinToString(" ")
                val l2 = words.drop(best).joinToString(" ")
                val fs = minOf(fitFont(l1, u * 28f, maxWidth).value, fitFont(l2, u * 28f, maxWidth).value).sp
                Column {
                    OutlinedText(l1, fontSize = fs, color = Color(0xFFE6DCFF), maxLines = 1, tight = true)
                    OutlinedText(l2, fontSize = fs, color = Color(0xFFE6DCFF), maxLines = 1, tight = true)
                }
            }
        }
    }
}

private fun iconOf(item: ArmoryItem): Int = when (item.id) {
    "assault_rifle" -> R.drawable.arm_w_assault_rifle
    "smg" -> R.drawable.arm_w_smg
    "shotgun" -> R.drawable.arm_w_shotgun
    "frost_cannon" -> R.drawable.arm_w_frost_cannon
    "pulse_rifle" -> R.drawable.arm_w_pulse_rifle
    "bio_rifle" -> R.drawable.arm_w_bio_rifle
    "rocket_launcher" -> R.drawable.arm_w_rocket_launcher
    "mortar" -> R.drawable.arm_w_mortar
    "grenade_launcher" -> R.drawable.arm_w_grenade_launcher
    "minigun" -> R.drawable.arm_w_minigun
    "flamethrower" -> R.drawable.arm_w_flamethrower
    "rocket_pod" -> R.drawable.arm_w_rocket_pod
    "portal_gun" -> R.drawable.arm_w_portal_gun
    "tesla_blaster" -> R.drawable.arm_w_tesla_blaster
    "time_freezer" -> R.drawable.arm_w_time_freezer
    "gravity_gun" -> R.drawable.arm_w_gravity_gun
    "shield_projector" -> R.drawable.arm_w_shield_projector
    "drone_launcher" -> R.drawable.arm_w_drone_launcher
    "skin_galaxy" -> R.drawable.arm_w_skin_galaxy
    "skin_jungle" -> R.drawable.arm_w_skin_jungle
    "skin_arctic" -> R.drawable.arm_w_skin_arctic
    "skin_volcano" -> R.drawable.arm_w_skin_volcano
    "skin_candy" -> R.drawable.arm_w_skin_candy
    "skin_gold" -> R.drawable.arm_w_skin_gold
    "ab_shield" -> R.drawable.arm_w_ab_shield
    "ab_bomb" -> R.drawable.arm_w_ab_bomb
    "ab_turret" -> R.drawable.arm_w_ab_turret
    "ab_freeze" -> R.drawable.arm_w_ab_freeze
    "ab_heal" -> R.drawable.arm_w_ab_heal
    else -> R.drawable.arm_w_ab_timeslow
}

private fun rarityColor(r: Rarity) = when (r) {
    Rarity.Common -> Color(0xFF3FAE5A)
    Rarity.Rare -> Color(0xFF2E8BFF)
    Rarity.Epic -> Color(0xFFB54DFF)
    Rarity.Legendary -> Color(0xFFFFB21C)
}

private fun equippedId(tab: ArmoryTab) = when (tab) {
    ArmoryTab.Skins -> PlayerProfile.armorySkin
    ArmoryTab.Abilities -> PlayerProfile.armoryAbility
    else -> PlayerProfile.armoryWeapon
}

/** a weapon card; everything inside is sized from the card itself (cu = one unit of the 270x288 reference card) */
@Composable
private fun ItemTile(item: ArmoryItem, selected: Boolean, cw: Dp, ch: Dp, modifier: Modifier, onClick: () -> Unit) {
    val cu = minOf(cw / 270f, ch / 288f)
    val owned = PlayerProfile.ownsItem(item.id)
    val equipped = owned && equippedId(item.tab) == item.id
    val shape = RoundedCornerShape(cu * 34f)
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        GlowFrame(Modifier.fillMaxSize(), corner = cu * 52f, res = R.drawable.arm_tile, srcFrac = 0.22f)
        // selected: thick glowing yellow-orange border, as in the design
        if (selected) {
            Box(Modifier.fillMaxSize().border(cu * 14f, Color(0x55FFB020), shape))
            Box(Modifier.fillMaxSize().padding(cu * 3f).border(cu * 7f, Brush.verticalGradient(listOf(Color(0xFFFFE04A), Color(0xFFFF9A1A))), shape))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize().padding(top = cu * 24f, bottom = cu * 16f, start = cu * 14f, end = cu * 14f)
        ) {
            // the art takes all the height the name and stars leave, keeping its proportions
            Image(
                painterResource(iconOf(item)), null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.94f).weight(1f)
            )
            Spacer(Modifier.height(cu * 4f))
            val name = titleCase(item.title)
            OutlinedText(
                name, fontSize = fitFont(name, cu * 36f, cw - cu * 40f), textAlign = TextAlign.Center,
                maxLines = 1, tight = true
            )
            Spacer(Modifier.height(cu * 4f))
            if (owned) {
                if (item.tab == ArmoryTab.Skins) {
                    OutlinedText(item.rarity.title, fontSize = (cu * 24f).tsp(), color = rarityColor(item.rarity), maxLines = 1, tight = true)
                } else {
                    Stars(PlayerProfile.armoryLevel(item.id), cu)
                }
            } else {
                LockBadge(cu)
            }
        }
        if (equipped) CheckBadge(cu, Modifier.align(Alignment.TopEnd).offset(cu * 4f, cu * -10f))
    }
}

@Composable
private fun Stars(level: Int, unit: Dp) {
    Row {
        for (i in 1..Armory.MAX_LEVEL) {
            Image(painterResource(if (i <= level) R.drawable.arm_star else R.drawable.arm_star_off), null, modifier = Modifier.size(unit * 34f))
        }
    }
}

/** an item not bought yet: a lock where the stars go (its price is in the details panel) */
@Composable
private fun LockBadge(unit: Dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(unit * 40f).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF3A2C86), Color(0xFF1C1450))))
            .border(unit * 3f, Color(0xFF8A6CFF), CircleShape)
    ) {
        com.arsniper.ui.components.IconGlyph(com.arsniper.ui.components.GameIcon.Lock, size = unit * 26f, tint = Color(0xFFFFD34A))
    }
}

@Composable
private fun CheckBadge(unit: Dp, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(unit * 52f).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF6BF26F), Color(0xFF1E9E36))))
            .border(unit * 3f, Color.White, CircleShape)
    ) {
        OutlinedText("✓", fontSize = (unit * 34f).tsp(), outline = null)
    }
}

/**
 * Details of the selected item, laid out like the reference (pu = one unit of its 625x760 panel):
 * category icon + name with the rarity badge under it; the item big on its pedestal (takes the height that is left);
 * "Lv.3 >> Lv.4"; the stats with continuous bars and the next level's gain in green; cost box + action button.
 */
@Composable
private fun DetailPanel(item: ArmoryItem, modifier: Modifier, onMessage: (String) -> Unit, onGetCurrency: () -> Unit) {
    BoxWithConstraints(modifier) {
        val pu = minOf(maxWidth / 625f, maxHeight / 760f)
        val owned = PlayerProfile.ownsItem(item.id)
        val equipped = owned && equippedId(item.tab) == item.id
        val level = PlayerProfile.armoryLevel(item.id)
        val levels = owned && item.tab != ArmoryTab.Skins
        val next = levels && level < Armory.MAX_LEVEL
        val cost = if (next) Armory.upgradeCost(level) else 0
        Column(Modifier.fillMaxSize().padding(start = pu * 30f, end = pu * 30f, top = pu * 20f, bottom = pu * 26f)) {
            // header: category icon, name, rarity badge under the name
            Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
                TabIcon(item.tab, Modifier.size(pu * 86f, pu * 70f))
                Spacer(Modifier.width(pu * 16f))
                BoxWithConstraints(Modifier.weight(1f)) {
                    val name = titleCase(item.title)
                    val nameW = maxWidth
                    Column {
                        OutlinedText(name, fontSize = fitFont(name, pu * 50f, nameW), maxLines = 1, tight = true)
                        Spacer(Modifier.height(pu * 4f))
                        OutlinedText(
                            item.rarity.title.uppercase(), fontSize = (pu * 26f).tsp(), maxLines = 1, tight = true,
                            modifier = Modifier
                                .background(Brush.verticalGradient(listOf(rarityColor(item.rarity), rarityColor(item.rarity).copy(alpha = 0.75f))), RoundedCornerShape(pu * 20f))
                                .border(pu * 3f, Color(0xFFF0D8FF), RoundedCornerShape(pu * 20f))
                                .padding(horizontal = pu * 22f, vertical = pu * 4f)
                        )
                    }
                }
            }
            // the item on its pedestal: no video (Dean's choice), so the weapon gets the whole width
            Spacer(Modifier.height(pu * 10f))
            Box(
                Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(pu * 24f))
                    .border(pu * 2f, Color(0x663FA2FF), RoundedCornerShape(pu * 24f)),
                contentAlignment = Alignment.Center
            ) {
                // blue rays and the glowing ring under the item (Dean's design), across the whole window
                Image(
                    painterResource(R.drawable.arm_pedestal), null, contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )
                Image(
                    painterResource(iconOf(item)), null, contentScale = ContentScale.Fit,
                    // as big as the box allows, but never taller than in the reference (tall panels on squarer screens)
                    modifier = Modifier.fillMaxWidth(0.95f).fillMaxHeight(1f).heightIn(max = pu * 250f).align(Alignment.TopCenter)
                )
            }
            Spacer(Modifier.height(pu * 8f))
            // Lv.3 >> Lv.4
            if (levels) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(pu * 64f)
                            .background(Color(0xFF120A38), RoundedCornerShape(pu * 22f))
                            .border(pu * 3f, Color(0xFF3E338F), RoundedCornerShape(pu * 22f))
                            .padding(horizontal = pu * 34f)
                    ) {
                        val gold = Color(0xFFFFD34A)
                        OutlinedText("Lv. $level", fontSize = (pu * 46f).tsp(), color = gold, maxLines = 1, tight = true)
                        if (next) {
                            Spacer(Modifier.width(pu * 26f))
                            DoubleChevron(Modifier.size(pu * 58f, pu * 40f))
                            Spacer(Modifier.width(pu * 26f))
                            OutlinedText("Lv. ${level + 1}", fontSize = (pu * 46f).tsp(), color = gold, maxLines = 1, tight = true)
                        } else {
                            Spacer(Modifier.width(pu * 20f))
                            OutlinedText("MAX", fontSize = (pu * 40f).tsp(), color = Color(0xFF7DF55A), maxLines = 1, tight = true)
                        }
                    }
                }
                Spacer(Modifier.height(pu * 12f))
            }
            // stats, grouped in one box
            Column(
                verticalArrangement = Arrangement.spacedBy(pu * 2f),
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0x99060420), RoundedCornerShape(pu * 22f))
                    .border(pu * 2f, Color(0x553A2CA0), RoundedCornerShape(pu * 22f))
                    .padding(horizontal = pu * 18f, vertical = pu * 10f)
            ) {
                if (Armory.isWeapon(item)) {
                    val lv = level.coerceAtLeast(1)
                    val nx = if (next) lv + 1 else lv
                    val spec = com.arsniper.game.progress.Catalog.spec(item.base)
                    val dmg = { l: Int -> Math.round(item.stats[0] * Armory.levelDamage(l)) }
                    val mag = { l: Int -> Math.round(spec.baseMagazine * item.magazine * Armory.levelMagazine(l)).coerceAtLeast(1) }
                    val rel = { l: Int -> spec.baseReloadSeconds * item.reload * Armory.levelReload(l) }
                    StatRow(R.drawable.arm_ic_damage, "Damage", dmg(lv) / 100f, "${dmg(lv)}", if (next) "+${dmg(nx) - dmg(lv)}" else null, pu)
                    StatRow(R.drawable.arm_ic_rate, "Fire Rate", item.stats[1] / 100f, "${item.stats[1]}", null, pu)
                    StatRow(R.drawable.arm_ic_range, "Range", item.stats[2] / 100f, "${item.stats[2]}", null, pu)
                    StatRow(
                        R.drawable.arm_ic_range, "Reload", ((3f - rel(lv)) / 2.4f).coerceIn(0.05f, 1f), "%.1f s".format(rel(lv)),
                        if (next) "-%.1f".format(rel(lv) - rel(nx)) else null, pu
                    )
                    StatRow(
                        R.drawable.arm_ic_mag, "Magazine", (item.stats[3] * Armory.levelMagazine(lv) / 100f).coerceAtMost(1f), "${mag(lv)}",
                        if (next) "+${mag(nx) - mag(lv)}" else null, pu
                    )
                } else {
                    val l1 = if (item.tab == ArmoryTab.Abilities) item.tagline else "Cosmetic only: no battle advantage."
                    val l2 = if (item.tab == ArmoryTab.Abilities) "Stronger, faster cooldown every level." else "Custom look for your weapon."
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val tw = maxWidth
                        Column {
                            OutlinedText(l1, fontSize = fitFont(l1, pu * 30f, tw), maxLines = 1, tight = true)
                            OutlinedText(l2, fontSize = fitFont(l2, pu * 24f, tw), color = Color(0xFFC8B8F0), maxLines = 1, tight = true)
                        }
                    }
                }
            }
            Spacer(Modifier.height(pu * 18f))
            val upgrade = {
                if (PlayerProfile.upgradeItem(item.id)) onMessage("${titleCase(item.title)} upgraded to Lv.${level + 1}")
                else { onMessage("Not enough coins"); onGetCurrency() }
            }
            val equip = { PlayerProfile.equipItem(item.id); onMessage("${titleCase(item.title)} equipped") }
            val priceIcon = if (item.diamonds > 0) R.drawable.ui_icon_gem else R.drawable.ui_icon_coin
            val priceText = if (item.diamonds > 0) "%,d".format(item.diamonds) else if (item.coins == 0) "FREE" else "%,d".format(item.coins)
            // bottom row: cost box (left) + action button (right), as in the reference
            Row(horizontalArrangement = Arrangement.spacedBy(pu * 16f), modifier = Modifier.fillMaxWidth().height(pu * 104f)) {
                when {
                    !owned -> {
                        CostBox("Price", priceIcon, priceText, pu, Modifier.weight(0.42f).fillMaxHeight())
                        BigActionButton("BUY", pu, Modifier.weight(0.58f).fillMaxHeight(), arrow = false) {
                            if (PlayerProfile.buyItem(item.id)) onMessage("${titleCase(item.title)} unlocked!")
                            else { onMessage(if (item.diamonds > 0) "Not enough diamonds" else "Not enough coins"); onGetCurrency() }
                        }
                    }
                    item.tab == ArmoryTab.Skins && equipped -> PanelButton("REMOVE SKIN", GameButtonStyle.Secondary, pu, Modifier.weight(1f)) {
                        PlayerProfile.unequipSkin(); onMessage("Original look restored")
                    }
                    item.tab == ArmoryTab.Skins -> PanelButton("EQUIP", GameButtonStyle.Secondary, pu, Modifier.weight(1f), onClick = equip)
                    !equipped && cost > 0 -> {
                        PanelButton("EQUIP", GameButtonStyle.Secondary, pu, Modifier.weight(0.42f), onClick = equip)
                        GreenActionButton("UP", pu, Modifier.weight(0.58f).fillMaxHeight(), price = "%,d".format(cost), arrow = true, onClick = upgrade)
                    }
                    !equipped -> PanelButton("EQUIP", GameButtonStyle.Secondary, pu, Modifier.weight(1f), onClick = equip)
                    cost > 0 -> {
                        CostBox("Upgrade Cost", R.drawable.ui_icon_coin, "%,d".format(cost), pu, Modifier.weight(0.42f).fillMaxHeight())
                        BigActionButton("UPGRADE", pu, Modifier.weight(0.58f).fillMaxHeight(), arrow = true, onClick = upgrade)
                    }
                    else -> GreenActionButton("✓ EQUIPPED", pu, Modifier.weight(1f).fillMaxHeight(), enabled = false) {}
                }
            }
        }
    }
}

/** the one icon of each tab (sidebar, category bar, details panel); the atom is drawn, the others are cut from the tab art */
@Composable
private fun TabIcon(tab: ArmoryTab, modifier: Modifier) {
    val res = when (tab) {
        ArmoryTab.Guns -> R.drawable.armi_guns
        ArmoryTab.Heavy -> R.drawable.armi_heavy
        ArmoryTab.Skins -> R.drawable.armi_skins
        ArmoryTab.Abilities -> R.drawable.armi_abilities
        ArmoryTab.Special -> 0
    }
    if (res != 0) Image(painterResource(res), null, contentScale = ContentScale.Fit, modifier = modifier)
    else AtomIcon(modifier)
}

/** SPECIAL: three white orbits with a dark outline around a cyan nucleus */
@Composable
private fun AtomIcon(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val d = size.minDimension
        val c = center
        val rx = d * 0.46f
        val ry = d * 0.17f
        for ((col, w) in listOf(Color(0xFF1A1446) to d * 0.12f, Color.White to d * 0.06f)) {
            for (angle in listOf(0f, 60f, 120f)) {
                rotate(angle, c) {
                    drawOval(
                        col, topLeft = androidx.compose.ui.geometry.Offset(c.x - rx, c.y - ry),
                        size = androidx.compose.ui.geometry.Size(rx * 2f, ry * 2f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = w)
                    )
                }
            }
        }
        drawCircle(Color(0xFF1A1446), d * 0.13f, c)
        drawCircle(Color(0xFF3FF0FF), d * 0.095f, c)
        drawCircle(Color(0xCCFFFFFF), d * 0.035f, androidx.compose.ui.geometry.Offset(c.x - d * 0.03f, c.y - d * 0.03f))
    }
}

/** "Upgrade Cost" / "Price" box: small label over a coin and the amount */
@Composable
private fun CostBox(label: String, icon: Int, amount: String, pu: Dp, modifier: Modifier) {
    BoxWithConstraints(
        modifier
            .background(Color(0xCC0C0830), RoundedCornerShape(pu * 22f))
            .border(pu * 3f, Color(0xFF3E338F), RoundedCornerShape(pu * 22f))
            .padding(horizontal = pu * 12f, vertical = pu * 8f),
        contentAlignment = Alignment.Center
    ) {
        val w = maxWidth
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            OutlinedText(label, fontSize = fitFont(label, pu * 26f, w), maxLines = 1, tight = true)
            Spacer(Modifier.height(pu * 4f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(icon), null, modifier = Modifier.size(pu * 44f))
                Spacer(Modifier.width(pu * 8f))
                OutlinedText(amount, fontSize = fitFont(amount, pu * 40f, w - pu * 56f), maxLines = 1, tight = true)
            }
        }
    }
}

/** the big green button of the reference: yellow arrow and a large label */
@Composable
private fun BigActionButton(text: String, pu: Dp, modifier: Modifier, arrow: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(pu * 26f)
    BoxWithConstraints(
        modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF8BF552), Color(0xFF1E9E2E))), shape)
            .border(pu * 4f, Color(0xFF0B5A18), shape)
            .clickable(MutableInteractionSource(), null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        val w = maxWidth
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (arrow) {
                UpArrow(Modifier.size(pu * 52f, pu * 60f))
                Spacer(Modifier.width(pu * 14f))
            }
            OutlinedText(text, fontSize = fitFont(text, pu * 48f, w - pu * (if (arrow) 90f else 30f)), maxLines = 1, tight = true)
        }
    }
}

@Composable
private fun StatRow(icon: Int, label: String, fill: Float, value: String, gain: String?, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(unit * 37f)) {
        Image(painterResource(icon), null, modifier = Modifier.size(unit * 34f))
        Spacer(Modifier.width(unit * 14f))
        OutlinedText(label, fontSize = fitFont(label, unit * 26f, unit * 136f), maxLines = 1, tight = true, modifier = Modifier.width(unit * 140f))
        Box(
            Modifier.weight(1f).height(unit * 22f)
                .background(Brush.verticalGradient(listOf(Color(0xFF2E2A6A), Color(0xFF221E52))), RoundedCornerShape(unit * 6f))
        ) {
            Box(
                Modifier.fillMaxWidth(fill.coerceIn(0.03f, 1f)).fillMaxHeight()
                    .background(Brush.verticalGradient(listOf(Color(0xFF7DF55A), Color(0xFF22B83A))), RoundedCornerShape(unit * 6f))
            )
        }
        Spacer(Modifier.width(unit * 14f))
        OutlinedText(value, fontSize = fitFont(value, unit * 28f, unit * 96f), textAlign = TextAlign.End, maxLines = 1, tight = true, modifier = Modifier.width(unit * 100f))
        Box(Modifier.width(unit * 66f), contentAlignment = Alignment.CenterEnd) {
            if (gain != null) OutlinedText(gain, fontSize = fitFont(gain, unit * 28f, unit * 62f), color = Color(0xFF6BF26F), maxLines = 1, tight = true)
        }
    }
}

@Composable
private fun PanelButton(text: String, style: GameButtonStyle, unit: Dp, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    com.arsniper.ui.components.GameButton(
        text = text, onClick = onClick, style = style, enabled = enabled,
        height = unit * 87f, fontSize = fitFont(text, unit * 34f, unit * 200f), modifier = modifier
    )
}

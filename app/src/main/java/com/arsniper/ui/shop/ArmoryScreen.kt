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

    Box(Modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.arm_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        ShopSafeArea { m ->
            Column(Modifier.fillMaxSize()) {
                ShopHeader(
                    m, onBack, PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets,
                    onCoins = onGetCurrency, onDiamonds = onGetCurrency, onAi = onGetCurrency,
                    titleAlignment = Alignment.TopStart
                ) { hh -> ArmoryTitle(hh) }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(m.gutter),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(start = m.gutter, end = m.gutter, bottom = m.gutter)
                ) {
                    val tabArt = mapOf(
                        ArmoryTab.Guns to (R.drawable.armt_guns_on to R.drawable.armt_guns_off),
                        ArmoryTab.Heavy to (R.drawable.armt_heavy_on to R.drawable.armt_heavy_off),
                        ArmoryTab.Special to (R.drawable.armt_special_on to R.drawable.armt_special_off),
                        ArmoryTab.Skins to (R.drawable.armt_skins_on to R.drawable.armt_skins_off),
                        ArmoryTab.Abilities to (R.drawable.armt_abilities_on to R.drawable.armt_abilities_off)
                    )
                    ShopSidebar(
                        m,
                        ArmoryTab.values().map { t ->
                            val (on, off) = tabArt.getValue(t)
                            SideTab(on, off, t == tab) {
                                tab = t
                                val list = Armory.tab(t)
                                selectedId = when (t) {
                                    ArmoryTab.Skins -> PlayerProfile.armorySkin.ifEmpty { list.first().id }
                                    ArmoryTab.Abilities -> PlayerProfile.armoryAbility.ifEmpty { list.first().id }
                                    else -> list.firstOrNull { it.id == PlayerProfile.armoryWeapon }?.id ?: list.first().id
                                }
                            }
                        },
                        aspect = 3.0f, offWidth = 0.92f,
                        modifier = Modifier.weight(16.5f).fillMaxHeight()
                    )

                    // middle: category bar and the 3x2 cards
                    Column(Modifier.weight(51.5f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(m.small)) {
                        CategoryBar(tab, m.u, Modifier.fillMaxWidth().height(m.u * 86f))
                        Box(Modifier.fillMaxWidth().weight(1f)) {
                            GlowFrame(Modifier.fillMaxSize(), corner = m.u * 60f, alpha = 0.55f)
                            BoxWithConstraints(Modifier.fillMaxSize().padding(m.u * 16f)) {
                                val g = gridCells(maxWidth, maxHeight, 3, 2, gap = m.u * 16f, minAspect = 0.8f, maxAspect = 1.15f)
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
                    Box(Modifier.weight(30.5f).fillMaxHeight()) {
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

/** the "ARMORY" title tab hanging from the top edge, sized from the header height */
@Composable
private fun ArmoryTitle(hh: Dp) {
    val k = hh / 104f
    val shape = RoundedCornerShape(bottomStart = k * 40f, bottomEnd = k * 40f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(hh * 0.9f)
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1868), Color(0xFF120A38))), shape)
            .border(k * 3f, Brush.horizontalGradient(listOf(Color(0xFF7A4DFF), Color(0xFFD06BFF))), shape)
            .padding(start = k * 18f, end = k * 30f, top = k * 4f)
    ) {
        Image(painterResource(R.drawable.arm_ic_range), null, modifier = Modifier.size(k * 70f))
        Spacer(Modifier.width(k * 12f))
        OutlinedText("ARMORY", fontSize = (k * 54f).tsp())
    }
}

/** category bar above the cards: the tab's icon, name and tagline (the tagline shrinks to fit the bar) */
@Composable
private fun CategoryBar(tab: ArmoryTab, u: Dp, modifier: Modifier) {
    val tabIcon = when (tab) {
        ArmoryTab.Guns -> R.drawable.arm_w_smg
        ArmoryTab.Heavy -> R.drawable.arm_w_rocket_launcher
        ArmoryTab.Special -> R.drawable.arm_w_tesla_blaster
        ArmoryTab.Skins -> R.drawable.arm_w_skin_gold
        ArmoryTab.Abilities -> R.drawable.arm_w_ab_shield
    }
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
            Image(painterResource(tabIcon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(u * 92f, u * 68f))
            Spacer(Modifier.width(u * 14f))
            OutlinedText(tab.title, fontSize = fitFont(tab.title, u * 56f, barW * 0.34f), maxLines = 1, tight = true)
            Spacer(Modifier.width(u * 26f))
            BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                OutlinedText(tagline, fontSize = fitFont(tagline, u * 30f, maxWidth), maxLines = 1, tight = true)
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
        Image(painterResource(R.drawable.arm_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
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
            OutlinedText(
                item.title, fontSize = fitFont(item.title, cu * 34f, cw - cu * 40f), textAlign = TextAlign.Center,
                maxLines = 1, tight = true
            )
            if (owned) {
                if (item.tab == ArmoryTab.Skins) {
                    OutlinedText(item.rarity.title, fontSize = (cu * 24f).tsp(), color = rarityColor(item.rarity), maxLines = 1, tight = true)
                } else {
                    Stars(PlayerProfile.armoryLevel(item.id), cu)
                }
            } else {
                PriceTag(item, cu)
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

@Composable
private fun PriceTag(item: ArmoryItem, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(unit * 34f)) {
        Image(
            painterResource(if (item.diamonds > 0) R.drawable.ui_icon_gem else R.drawable.ui_icon_coin), null,
            modifier = Modifier.size(unit * 30f)
        )
        Spacer(Modifier.width(unit * 6f))
        OutlinedText(
            if (item.diamonds > 0) "${item.diamonds}" else if (item.coins == 0) "FREE" else "%,d".format(item.coins),
            fontSize = (unit * 26f).tsp(), color = Color(0xFFFFE066), maxLines = 1, tight = true
        )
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
 * Details of the selected item. Sized from the panel it gets (pu = one unit of the 520x782 reference panel);
 * the weapon art takes whatever height is left, so the stats, level, progress and button are always fully visible.
 */
@Composable
private fun DetailPanel(item: ArmoryItem, modifier: Modifier, onMessage: (String) -> Unit, onGetCurrency: () -> Unit) {
    BoxWithConstraints(modifier) {
        val pu = minOf(maxWidth / 520f, maxHeight / 782f)
        val innerW = maxWidth - pu * 66f
        val owned = PlayerProfile.ownsItem(item.id)
        val equipped = owned && equippedId(item.tab) == item.id
        val level = PlayerProfile.armoryLevel(item.id)
        Column(Modifier.fillMaxSize().padding(start = pu * 36f, end = pu * 30f, top = pu * 22f, bottom = pu * 30f)) {
            // name and rarity badge on one row (the name gets exactly the width the badge leaves, measured),
            // then the tagline on its own full-width line: nothing wraps, so the art keeps its height
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                BoxWithConstraints(Modifier.weight(1f)) {
                    OutlinedText(item.title, fontSize = fitFont(item.title, pu * 52f, maxWidth - pu * 10f), maxLines = 1, tight = true)
                }
                OutlinedText(
                    item.rarity.title.uppercase(), fontSize = (pu * 30f).tsp(), maxLines = 1, tight = true,
                    modifier = Modifier
                        .background(Brush.verticalGradient(listOf(rarityColor(item.rarity).copy(alpha = 0.95f), rarityColor(item.rarity).copy(alpha = 0.7f))), RoundedCornerShape(pu * 24f))
                        .border(pu * 3f, Color(0xFFF0D8FF), RoundedCornerShape(pu * 24f))
                        .padding(horizontal = pu * 20f, vertical = pu * 6f)
                )
            }
            Spacer(Modifier.height(pu * 4f))
            OutlinedText(item.tagline, fontSize = fitFont(item.tagline, pu * 28f, innerW), maxLines = 1, tight = true)
            // the item on its pedestal: takes the height that is left
            Box(Modifier.fillMaxWidth().weight(1f).padding(vertical = pu * 6f), contentAlignment = Alignment.Center) {
                Image(
                    painterResource(R.drawable.arm_pedestal), null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(0.36f).align(Alignment.BottomCenter)
                )
                Image(
                    painterResource(iconOf(item)), null, contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.9f).align(Alignment.TopCenter)
                )
            }
            // stats, grouped in one box
            Column(
                verticalArrangement = Arrangement.spacedBy(pu * 4f),
                modifier = Modifier.fillMaxWidth()
                    .background(Color(0x99060420), RoundedCornerShape(pu * 22f))
                    .border(pu * 2f, Color(0x553A2CA0), RoundedCornerShape(pu * 22f))
                    .padding(horizontal = pu * 14f, vertical = pu * 12f)
            ) {
                if (Armory.isWeapon(item)) {
                    val boost = Armory.levelDamage(level)
                    StatRow(R.drawable.arm_ic_damage, "Damage", (item.stats[0] * boost).toInt().coerceAtMost(100), pu)
                    StatRow(R.drawable.arm_ic_rate, "Fire Rate", item.stats[1], pu)
                    StatRow(R.drawable.arm_ic_range, "Range", item.stats[2], pu)
                    StatRow(R.drawable.arm_ic_mag, "Magazine", (item.stats[3] * Armory.levelMagazine(level)).toInt().coerceAtMost(100), pu)
                } else if (item.tab == ArmoryTab.Abilities) {
                    OutlinedText(item.tagline, fontSize = fitFont(item.tagline, pu * 30f, innerW - pu * 28f), maxLines = 1, tight = true)
                    val l2 = "Stronger, faster cooldown every level."
                    OutlinedText(l2, fontSize = fitFont(l2, pu * 24f, innerW - pu * 28f), color = Color(0xFFC8B8F0), maxLines = 1, tight = true)
                } else {
                    val l1 = "Cosmetic only: no battle advantage."
                    val l2 = "Custom look for your weapon."
                    OutlinedText(l1, fontSize = fitFont(l1, pu * 28f, innerW - pu * 28f), maxLines = 1, tight = true)
                    OutlinedText(l2, fontSize = fitFont(l2, pu * 24f, innerW - pu * 28f), color = Color(0xFFC8B8F0), maxLines = 1, tight = true)
                }
            }
            Spacer(Modifier.height(pu * 14f))
            val canLevel = owned && item.tab != ArmoryTab.Skins
            val cost = if (canLevel && level < Armory.MAX_LEVEL) Armory.upgradeCost(level) else 0
            if (canLevel) {
                // level label, then how many coins you have out of the next upgrade's cost
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    OutlinedText(
                        if (level >= Armory.MAX_LEVEL) "Level MAX" else "Level $level / ${Armory.MAX_LEVEL}",
                        fontSize = (pu * 32f).tsp(), maxLines = 1, tight = true,
                        modifier = Modifier
                            .background(Color(0xFF120A38), RoundedCornerShape(pu * 24f))
                            .border(pu * 3f, Color(0xFF8A6CFF), RoundedCornerShape(pu * 24f))
                            .padding(horizontal = pu * 24f, vertical = pu * 4f)
                    )
                }
                Spacer(Modifier.height(pu * 6f))
                val have = PlayerProfile.coins
                val k = if (cost > 0) (have.toFloat() / cost).coerceIn(0f, 1f) else 1f
                Box(
                    Modifier.fillMaxWidth().height(pu * 40f)
                        .background(Color(0xFF14103A), RoundedCornerShape(pu * 20f))
                        .border(pu * 3f, Color(0xFF3E338F), RoundedCornerShape(pu * 20f))
                        .padding(pu * 4f)
                ) {
                    Box(
                        Modifier.fillMaxWidth(k).fillMaxHeight()
                            .background(Brush.verticalGradient(listOf(Color(0xFF8BF552), Color(0xFF22A834))), RoundedCornerShape(pu * 16f))
                    )
                    OutlinedText(
                        if (cost > 0) "%,d / %,d".format(minOf(have, cost), cost) else "MAX",
                        fontSize = (pu * 26f).tsp(), maxLines = 1, tight = true, modifier = Modifier.align(Alignment.Center)
                    )
                }
                Spacer(Modifier.height(pu * 16f))
            }
            val upgrade = {
                if (PlayerProfile.upgradeItem(item.id)) onMessage("${item.title} upgraded to Lv.${level + 1}")
                else { onMessage("Not enough coins"); onGetCurrency() }
            }
            val equip = { PlayerProfile.equipItem(item.id); onMessage("${item.title} equipped") }
            Row(horizontalArrangement = Arrangement.spacedBy(pu * 12f), modifier = Modifier.fillMaxWidth().height(pu * 87f)) {
                when {
                    !owned -> GreenActionButton(
                        "BUY", pu, Modifier.weight(1f).fillMaxSize(),
                        price = if (item.diamonds > 0) "${item.diamonds}" else if (item.coins == 0) "FREE" else "%,d".format(item.coins),
                        priceIcon = if (item.diamonds > 0) R.drawable.ui_icon_gem else R.drawable.ui_icon_coin
                    ) {
                        if (PlayerProfile.buyItem(item.id)) onMessage("${item.title} unlocked!")
                        else { onMessage(if (item.diamonds > 0) "Not enough diamonds" else "Not enough coins"); onGetCurrency() }
                    }
                    item.tab == ArmoryTab.Skins && equipped -> PanelButton("REMOVE SKIN", GameButtonStyle.Secondary, pu, Modifier.weight(1f)) {
                        PlayerProfile.unequipSkin(); onMessage("Original look restored")
                    }
                    !equipped && cost > 0 -> {
                        PanelButton("EQUIP", GameButtonStyle.Secondary, pu, Modifier.weight(0.42f), onClick = equip)
                        GreenActionButton("UP", pu, Modifier.weight(0.58f).fillMaxSize(), price = "%,d".format(cost), arrow = true, onClick = upgrade)
                    }
                    !equipped -> PanelButton("EQUIP", GameButtonStyle.Secondary, pu, Modifier.weight(1f), onClick = equip)
                    cost > 0 -> GreenActionButton("UPGRADE", pu, Modifier.weight(1f).fillMaxSize(), price = "%,d".format(cost), arrow = true, onClick = upgrade)
                    else -> GreenActionButton("✓ EQUIPPED", pu, Modifier.weight(1f).fillMaxSize(), enabled = false) {}
                }
            }
        }
    }
}

@Composable
private fun StatRow(icon: Int, label: String, value: Int, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(unit * 40f)) {
        Image(painterResource(icon), null, modifier = Modifier.size(unit * 38f))
        Spacer(Modifier.width(unit * 12f))
        OutlinedText(label, fontSize = fitFont(label, unit * 28f, unit * 146f), maxLines = 1, tight = true, modifier = Modifier.width(unit * 150f))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(unit * 3f)) {
            val segs = 8
            val on = Math.round(value / 100f * segs)
            for (i in 0 until segs) {
                Box(
                    Modifier.weight(1f).height(unit * 24f)
                        .background(
                            if (i < on) Brush.verticalGradient(listOf(Color(0xFF7DF55A), Color(0xFF22B83A)))
                            else Brush.verticalGradient(listOf(Color(0xFF2E2A6A), Color(0xFF221E52))),
                            RoundedCornerShape(unit * 6f)
                        )
                )
            }
        }
        OutlinedText("$value", fontSize = (unit * 30f).tsp(), textAlign = TextAlign.End, maxLines = 1, tight = true, modifier = Modifier.width(unit * 64f))
    }
}

@Composable
private fun PanelButton(text: String, style: GameButtonStyle, unit: Dp, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    com.arsniper.ui.components.GameButton(
        text = text, onClick = onClick, style = style, enabled = enabled,
        height = unit * 87f, fontSize = fitFont(text, unit * 34f, unit * 200f), modifier = modifier
    )
}

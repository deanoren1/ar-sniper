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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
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
import com.arsniper.ui.components.CurrencyBar
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.theme.GameButtonStyle

/**
 * ARMORY: חנות הנשקים לפי ההדמיה הסופית של דין (מערה סגולה, לשוניות משמאל, 6 כרטיסים, פאנל פרטים מימין).
 * כל הציורים נחתכו מגיליונות ה-ChatGPT (arm_*). המיקומים ביחידות של ההדמיה (1672x941), מוקטנים למסך.
 */
private const val DW = 1672f
private const val DH = 941f

@Composable
fun ArmoryScreen(onBack: () -> Unit, onGetCurrency: () -> Unit = {}) {
    var tab by remember { mutableStateOf(ArmoryTab.Guns) }
    var selectedId by remember { mutableStateOf(PlayerProfile.armoryWeapon) }
    var message by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(1800); message = null } }
    PlayerProfile.revision.hashCode()

    val items = Armory.tab(tab)
    val selected = items.firstOrNull { it.id == selectedId } ?: items.first()

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.arm_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        val unit: Dp = minOf(maxWidth / DW, maxHeight / DH)
        val offX = (maxWidth - unit * DW) / 2f
        val offY = (maxHeight - unit * DH) / 2f
        fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = this.offset(offX + unit * x, offY + unit * y).size(unit * w, unit * h)

        // שורה עליונה
        GameIconButton(GameIcon.Back, onClick = onBack, modifier = Modifier.at(22f, 14f, 96f, 70f), size = unit * 70f)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(150f, 10f, 560f, 80f)
                .background(Brush.verticalGradient(listOf(Color(0xFF3A1E7A), Color(0xFF1C0E44))), RoundedCornerShape(unit * 36f))
                .border(unit * 3f, Color(0xFF9B5CFF), RoundedCornerShape(unit * 36f))
                .padding(horizontal = unit * 26f)
        ) {
            Image(painterResource(R.drawable.arm_ic_range), null, modifier = Modifier.size(unit * 52f))
            Spacer(Modifier.width(unit * 14f))
            OutlinedText("ARMORY", fontSize = (unit.value * 48f).sp)
            if (tab == ArmoryTab.Abilities || tab == ArmoryTab.Heavy) {
                OutlinedText(if (tab == ArmoryTab.Abilities) " – ABILITIES" else " – WEAPON SHOP", fontSize = (unit.value * 34f).sp, color = Color(0xFFFFD34A))
            }
        }
        CurrencyBar(
            coins = PlayerProfile.coins, diamonds = PlayerProfile.diamonds, onPlus = onGetCurrency,
            modifier = Modifier.offset(offX + unit * 1080f, offY + unit * 18f)
        )

        // לשוניות
        val tabArt = mapOf(
            ArmoryTab.Guns to (R.drawable.armt_guns_on to R.drawable.armt_guns_off),
            ArmoryTab.Heavy to (R.drawable.armt_heavy_on to R.drawable.armt_heavy_off),
            ArmoryTab.Special to (R.drawable.armt_special_on to R.drawable.armt_special_off),
            ArmoryTab.Skins to (R.drawable.armt_skins_on to R.drawable.armt_skins_off),
            ArmoryTab.Abilities to (R.drawable.armt_abilities_on to R.drawable.armt_abilities_off)
        )
        ArmoryTab.values().forEachIndexed { i, t ->
            val on = t == tab
            val (a, b) = tabArt.getValue(t)
            Image(
                painterResource(if (on) a else b), null, contentScale = ContentScale.Fit,
                modifier = Modifier.at(14f, 118f + i * 98f, if (on) 286f else 258f, 92f)
                    .clickable(MutableInteractionSource(), null) {
                        tab = t
                        val list = Armory.tab(t)
                        selectedId = when (t) {
                            ArmoryTab.Skins -> PlayerProfile.armorySkin.ifEmpty { list.first().id }
                            ArmoryTab.Abilities -> PlayerProfile.armoryAbility.ifEmpty { list.first().id }
                            else -> list.firstOrNull { it.id == PlayerProfile.armoryWeapon }?.id ?: list.first().id
                        }
                    }
            )
        }
        Image(painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit, modifier = Modifier.at(0f, 625f, 285f, 310f))

        // כותרת הקטגוריה
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(292f, 112f, 818f, 86f)
                .background(Brush.verticalGradient(listOf(Color(0xFF2A1660), Color(0xFF140A36))), RoundedCornerShape(unit * 40f))
                .border(unit * 3f, Color(0xFF8A4DFF), RoundedCornerShape(unit * 40f))
                .padding(horizontal = unit * 30f)
        ) {
            OutlinedText(tab.title, fontSize = (unit.value * 50f).sp)
            Spacer(Modifier.width(unit * 26f))
            OutlinedText(
                when (tab) {
                    ArmoryTab.Guns -> "Versatile primary weapons for any battle."
                    ArmoryTab.Heavy -> "High-damage weapons with explosive power!"
                    ArmoryTab.Special -> "Unique weapons that change the battle!"
                    ArmoryTab.Skins -> "Customize your weapons with unique looks!"
                    ArmoryTab.Abilities -> "Powers you trigger in battle."
                },
                fontSize = (unit.value * 26f).sp, outline = null
            )
        }

        // 6 הכרטיסים
        items.forEachIndexed { i, item ->
            val c = i % 3
            val r = i / 3
            ItemTile(item, item.id == selected.id, unit, Modifier.at(290f + c * 280f, 214f + r * 318f, 262f, 300f)) { selectedId = item.id }
        }

        // פאנל הפרטים
        DetailPanel(selected, unit, Modifier.at(1132f, 104f, 524f, 790f), onMessage = { message = it }, onGetCurrency = onGetCurrency)

        message?.let {
            OutlinedText(
                it, fontSize = 16.sp, outline = null, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                    .background(Color(0xE6081028), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 8.dp)
            )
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

@Composable
private fun ItemTile(item: ArmoryItem, selected: Boolean, unit: Dp, modifier: Modifier, onClick: () -> Unit) {
    val owned = PlayerProfile.ownsItem(item.id)
    val equipped = owned && equippedId(item.tab) == item.id
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(
            painterResource(if (selected) R.drawable.arm_tile_sel else R.drawable.arm_tile), null,
            contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize()
        )
        Image(
            painterResource(iconOf(item)), null, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 30f).size(unit * 210f, unit * 150f)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 22f)
        ) {
            OutlinedText(item.title, fontSize = (unit.value * 25f).sp, textAlign = TextAlign.Center)
            if (owned) {
                if (item.tab == ArmoryTab.Skins) {
                    OutlinedText(item.rarity.title, fontSize = (unit.value * 18f).sp, color = rarityColor(item.rarity))
                } else {
                    Stars(PlayerProfile.armoryLevel(item.id), unit)
                }
            } else {
                PriceTag(item, unit)
            }
        }
        if (equipped) CheckBadge(unit, Modifier.align(Alignment.TopEnd).padding(unit * 8f))
    }
}

@Composable
private fun Stars(level: Int, unit: Dp) {
    Row {
        for (i in 1..Armory.MAX_LEVEL) {
            Image(painterResource(if (i <= level) R.drawable.arm_star else R.drawable.arm_star_off), null, modifier = Modifier.size(unit * 30f))
        }
    }
}

@Composable
private fun PriceTag(item: ArmoryItem, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(if (item.diamonds > 0) R.drawable.ui_icon_gem else R.drawable.ui_icon_coin), null,
            modifier = Modifier.size(unit * 30f)
        )
        Spacer(Modifier.width(unit * 6f))
        OutlinedText(
            if (item.diamonds > 0) "${item.diamonds}" else if (item.coins == 0) "FREE" else "%,d".format(item.coins),
            fontSize = (unit.value * 24f).sp, color = Color(0xFFFFE066)
        )
    }
}

@Composable
private fun CheckBadge(unit: Dp, modifier: Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(unit * 48f).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF6BF26F), Color(0xFF1E9E36))))
            .border(unit * 3f, Color.White, CircleShape)
    ) {
        OutlinedText("✓", fontSize = (unit.value * 30f).sp, outline = null)
    }
}

@Composable
private fun DetailPanel(item: ArmoryItem, unit: Dp, modifier: Modifier, onMessage: (String) -> Unit, onGetCurrency: () -> Unit) {
    val owned = PlayerProfile.ownsItem(item.id)
    val equipped = owned && equippedId(item.tab) == item.id
    val level = PlayerProfile.armoryLevel(item.id)
    val shape = RoundedCornerShape(unit * 34f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF241256), Color(0xFF120838))), shape)
            .border(unit * 4f, Brush.verticalGradient(listOf(Color(0xFFB06BFF), Color(0xFF5A2AD0))), shape)
            .padding(unit * 22f)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                OutlinedText(item.title, fontSize = (unit.value * 40f).sp)
                OutlinedText(item.tagline, fontSize = (unit.value * 22f).sp, color = Color(0xFFD8C8FF), outline = null)
            }
            OutlinedText(
                item.rarity.title, fontSize = (unit.value * 22f).sp,
                modifier = Modifier.background(rarityColor(item.rarity), RoundedCornerShape(unit * 20f)).padding(horizontal = unit * 16f, vertical = unit * 2f)
            )
        }
        Box(Modifier.fillMaxWidth().height(unit * 230f), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.arm_pedestal), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            Image(painterResource(iconOf(item)), null, contentScale = ContentScale.Fit, modifier = Modifier.size(unit * 380f, unit * 190f).align(Alignment.TopCenter))
        }
        Spacer(Modifier.height(unit * 10f))
        // מאפיינים: לנשקים פסים, ליכולות ולסקינים תיאור
        Column(
            verticalArrangement = Arrangement.spacedBy(unit * 8f),
            modifier = Modifier.fillMaxWidth().background(Color(0x66000020), RoundedCornerShape(unit * 18f)).padding(unit * 14f)
        ) {
            if (Armory.isWeapon(item)) {
                val boost = Armory.levelDamage(level)
                StatRow(R.drawable.arm_ic_damage, "Damage", (item.stats[0] * boost).toInt().coerceAtMost(100), unit)
                StatRow(R.drawable.arm_ic_rate, "Fire Rate", item.stats[1], unit)
                StatRow(R.drawable.arm_ic_range, "Range", item.stats[2], unit)
                StatRow(R.drawable.arm_ic_mag, "Magazine", (item.stats[3] * Armory.levelMagazine(level)).toInt().coerceAtMost(100), unit)
            } else if (item.tab == ArmoryTab.Abilities) {
                OutlinedText(item.tagline, fontSize = (unit.value * 26f).sp, outline = null)
                OutlinedText("Stronger and faster cooldown with every level.", fontSize = (unit.value * 20f).sp, color = Color(0xFFC8B8F0), outline = null)
            } else {
                OutlinedText("Cosmetic only: no battle advantage.", fontSize = (unit.value * 24f).sp, outline = null)
                OutlinedText("Custom look for your weapon.", fontSize = (unit.value * 20f).sp, color = Color(0xFFC8B8F0), outline = null)
            }
        }
        Spacer(Modifier.weight(1f))
        val canLevel = owned && item.tab != ArmoryTab.Skins
        if (canLevel) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                OutlinedText(
                    if (level >= Armory.MAX_LEVEL) "Lv.$level MAX" else "Lv.$level  »  Lv.${level + 1}",
                    fontSize = (unit.value * 28f).sp, color = Color(0xFFFFD34A),
                    modifier = Modifier.weight(1f)
                )
                if (level < Armory.MAX_LEVEL) {
                    Image(painterResource(R.drawable.ui_icon_coin), null, modifier = Modifier.size(unit * 30f))
                    OutlinedText(" %,d".format(Armory.upgradeCost(level)), fontSize = (unit.value * 26f).sp)
                }
            }
            Spacer(Modifier.height(unit * 10f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(unit * 12f), modifier = Modifier.fillMaxWidth()) {
            when {
                !owned -> PanelButton(
                    text = if (item.diamonds > 0) "BUY  ${item.diamonds} ◆" else "BUY  %,d".format(item.coins),
                    style = GameButtonStyle.Success, unit = unit, modifier = Modifier.weight(1f)
                ) {
                    if (PlayerProfile.buyItem(item.id)) onMessage("${item.title} unlocked!")
                    else { onMessage(if (item.diamonds > 0) "Not enough diamonds" else "Not enough coins"); onGetCurrency() }
                }
                !equipped -> PanelButton("EQUIP", GameButtonStyle.Secondary, unit, Modifier.weight(1f)) {
                    PlayerProfile.equipItem(item.id); onMessage("${item.title} equipped")
                }
                item.tab == ArmoryTab.Skins -> PanelButton("REMOVE SKIN", GameButtonStyle.Secondary, unit, Modifier.weight(1f)) {
                    PlayerProfile.unequipSkin(); onMessage("Original look restored")
                }
                else -> PanelButton("✓ EQUIPPED", GameButtonStyle.Secondary, unit, Modifier.weight(1f), enabled = false) {}
            }
            if (canLevel && level < Armory.MAX_LEVEL) {
                Box(
                    Modifier.weight(1f).height(unit * 86f).clickable(MutableInteractionSource(), null) {
                        if (PlayerProfile.upgradeItem(item.id)) onMessage("${item.title} upgraded to Lv.${level + 1}")
                        else onMessage("Not enough coins")
                    }
                ) {
                    Image(painterResource(R.drawable.arm_upgrade), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun StatRow(icon: Int, label: String, value: Int, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), null, modifier = Modifier.size(unit * 34f))
        Spacer(Modifier.width(unit * 10f))
        OutlinedText(label, fontSize = (unit.value * 24f).sp, outline = null, modifier = Modifier.width(unit * 140f))
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(unit * 4f)) {
            val segs = 7
            val on = Math.round(value / 100f * segs)
            for (i in 0 until segs) {
                Box(
                    Modifier.weight(1f).height(unit * 22f)
                        .background(if (i < on) Color(0xFF4BE04B) else Color(0xFF3A3870), RoundedCornerShape(unit * 5f))
                )
            }
        }
        OutlinedText("$value", fontSize = (unit.value * 24f).sp, textAlign = TextAlign.End, modifier = Modifier.width(unit * 56f))
    }
}

@Composable
private fun PanelButton(text: String, style: GameButtonStyle, unit: Dp, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    com.arsniper.ui.components.GameButton(
        text = text, onClick = onClick, style = style, enabled = enabled,
        height = unit * 86f, fontSize = (unit.value * 30f).sp, modifier = modifier
    )
}

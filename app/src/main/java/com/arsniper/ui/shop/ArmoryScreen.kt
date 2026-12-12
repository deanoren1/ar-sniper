package com.arsniper.ui.shop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.windowInsetsPadding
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

    Box(Modifier.fillMaxSize().background(Color(0xFF120A2E))) {
        Image(painterResource(R.drawable.arm_bg), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        // content inside the safe area (camera cutout, rounded corners); the background stays full-bleed
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)) {
        val lay = shopLayout(maxWidth, maxHeight)
        val unit: Dp = lay.unit
        val E = lay.extra // design units of width beyond (or short of) 16:9
        fun Modifier.at(x: Float, y: Float, w: Float, h: Float) = this.offset(lay.offX + unit * x, lay.offY + unit * y).size(unit * w, unit * h)
        val at: (Float, Float, Float, Float) -> Modifier = { x, y, w, h -> Modifier.at(x, y, w, h) }

        // שורה עליונה (מידות מההדמיה 1672x941): חזרה, לוגו, כותרת ARMORY, שלושת המטבעות
        GameIconButton(GameIcon.Back, onClick = onBack, modifier = Modifier.at(18f, 14f, 90f, 62f), size = unit * 62f)
        Image(painterResource(R.drawable.cg_logo), null, contentScale = ContentScale.Fit, modifier = Modifier.at(126f, 6f, 200f, 76f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(345f, -6f, 360f, 96f)
                .background(Brush.verticalGradient(listOf(Color(0xFF2A1868), Color(0xFF120A38))), RoundedCornerShape(bottomStart = unit * 40f, bottomEnd = unit * 40f))
                .border(unit * 3f, Brush.horizontalGradient(listOf(Color(0xFF7A4DFF), Color(0xFFD06BFF))), RoundedCornerShape(bottomStart = unit * 40f, bottomEnd = unit * 40f))
                .padding(start = unit * 18f, top = unit * 6f)
        ) {
            Image(painterResource(R.drawable.arm_ic_range), null, modifier = Modifier.size(unit * 72f))
            Spacer(Modifier.width(unit * 12f))
            OutlinedText("ARMORY", fontSize = (unit.value * 56f).sp)
        }
        TopCurrencies(
            PlayerProfile.coins, PlayerProfile.diamonds, PlayerProfile.aiTickets, unit, at,
            x = floatArrayOf(985f + E, 1232f + E, 1462f + E), y = 14f, w = floatArrayOf(232f, 214f, 190f), h = 64f,
            onCoins = onGetCurrency, onDiamonds = onGetCurrency, onAi = onGetCurrency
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
                painterResource(if (on) a else b), null, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                modifier = Modifier.at(16f, 128f + i * 98f, if (on) 264f else 242f, 88f)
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
        Image(painterResource(R.drawable.arm_mascot), null, contentScale = ContentScale.Fit, modifier = Modifier.at(0f, 612f, 265f, 330f))

        // כותרת הקטגוריה: אייקון הלשונית, שם ותיאור
        val tabIcon = when (tab) {
            ArmoryTab.Guns -> R.drawable.arm_w_smg
            ArmoryTab.Heavy -> R.drawable.arm_w_rocket_launcher
            ArmoryTab.Special -> R.drawable.arm_w_tesla_blaster
            ArmoryTab.Skins -> R.drawable.arm_w_skin_gold
            ArmoryTab.Abilities -> R.drawable.arm_w_ab_shield
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.at(290f, 110f, 822f + E, 86f)
                .background(Brush.verticalGradient(listOf(Color(0xFF2A1660), Color(0xFF140A36))), RoundedCornerShape(unit * 43f))
                .border(unit * 3f, Brush.horizontalGradient(listOf(Color(0xFF7A4DFF), Color(0xFFC06BFF), Color(0xFF7A4DFF))), RoundedCornerShape(unit * 43f))
                .padding(horizontal = unit * 16f)
        ) {
            Image(painterResource(tabIcon), null, contentScale = ContentScale.Fit, modifier = Modifier.size(unit * 92f, unit * 70f))
            Spacer(Modifier.width(unit * 14f))
            OutlinedText(tab.title, fontSize = (unit.value * 58f).sp)
            Spacer(Modifier.width(unit * 30f))
            OutlinedText(
                when (tab) {
                    ArmoryTab.Guns -> "Versatile primary weapons for any battle."
                    ArmoryTab.Heavy -> "High-damage weapons with explosive power!"
                    ArmoryTab.Special -> "Unique weapons that change the battle!"
                    ArmoryTab.Skins -> "Customize your weapons with unique looks!"
                    ArmoryTab.Abilities -> "Powers you trigger in battle."
                },
                fontSize = (unit.value * 30f * ((822f + E) / 822f).coerceIn(0.72f, 1f)).sp
            )
        }

        // לוח הכרטיסים (מסגרת עדינה מאחור) ו-6 הכרטיסים
        GlowFrame(Modifier.at(268f, 204f, 864f + E, 650f), corner = unit * 60f, alpha = 0.55f)
        // cards spread over the middle: a little wider on wide screens (gaps take the rest), narrower to fit narrow ones
        val room = 833f + E
        val tw = cardWidth(270f, room, 15f, E, 330f)
        val gap = (room - 3f * tw) / 2f
        items.forEachIndexed { i, item ->
            val c = i % 3
            val r = i / 3
            ItemTile(item, item.id == selected.id, unit, tw, Modifier.at(282f + c * (tw + gap), 225f + r * 310f, tw, 288f)) { selectedId = item.id }
        }

        // פאנל הפרטים בתוך המסגרת של דין
        GlowFrame(Modifier.at(1132f + E, 105f, 520f, 782f), corner = unit * 70f)
        DetailPanel(selected, unit, Modifier.at(1132f + E, 105f, 520f, 782f), onMessage = { message = it }, onGetCurrency = onGetCurrency)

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
private fun ItemTile(item: ArmoryItem, selected: Boolean, unit: Dp, w: Float, modifier: Modifier, onClick: () -> Unit) {
    val k = (w / 270f).coerceAtMost(1f) // narrow cards: smaller art and name
    val owned = PlayerProfile.ownsItem(item.id)
    val equipped = owned && equippedId(item.tab) == item.id
    val shape = RoundedCornerShape(unit * 34f)
    Box(modifier.clickable(MutableInteractionSource(), null, onClick = onClick)) {
        Image(painterResource(R.drawable.arm_tile), null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        // selected: thick glowing yellow-orange border, as in the design
        if (selected) {
            Box(Modifier.fillMaxSize().border(unit * 14f, Color(0x55FFB020), shape))
            Box(Modifier.fillMaxSize().padding(unit * 3f).border(unit * 7f, Brush.verticalGradient(listOf(Color(0xFFFFE04A), Color(0xFFFF9A1A))), shape))
        }
        Image(
            painterResource(iconOf(item)), null, contentScale = ContentScale.Fit,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = unit * 28f).size(unit * w * 0.87f, unit * 164f * k.coerceAtLeast(0.85f))
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = unit * 14f)
        ) {
            OutlinedText(item.title, fontSize = (unit.value * 34f * k.coerceAtLeast(0.78f)).sp, textAlign = TextAlign.Center)
            if (owned) {
                if (item.tab == ArmoryTab.Skins) {
                    OutlinedText(item.rarity.title, fontSize = (unit.value * 24f).sp, color = rarityColor(item.rarity))
                } else {
                    Stars(PlayerProfile.armoryLevel(item.id), unit)
                }
            } else {
                PriceTag(item, unit)
            }
        }
        if (equipped) CheckBadge(unit, Modifier.align(Alignment.TopEnd).offset(unit * 6f, unit * -13f))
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
        modifier = modifier.size(unit * 56f).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF6BF26F), Color(0xFF1E9E36))))
            .border(unit * 3f, Color.White, CircleShape)
    ) {
        OutlinedText("✓", fontSize = (unit.value * 36f).sp, outline = null)
    }
}

@Composable
private fun DetailPanel(item: ArmoryItem, unit: Dp, modifier: Modifier, onMessage: (String) -> Unit, onGetCurrency: () -> Unit) {
    val owned = PlayerProfile.ownsItem(item.id)
    val equipped = owned && equippedId(item.tab) == item.id
    val level = PlayerProfile.armoryLevel(item.id)
    Column(modifier.padding(start = unit * 36f, end = unit * 30f, top = unit * 18f, bottom = unit * 30f)) {
        // שם, תיאור ותג נדירות
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                OutlinedText(item.title, fontSize = (unit.value * 52f).sp)
                OutlinedText(item.tagline, fontSize = (unit.value * 28f).sp)
            }
            OutlinedText(
                item.rarity.title.uppercase(), fontSize = (unit.value * 32f).sp,
                modifier = Modifier.padding(top = unit * 6f)
                    .background(Brush.verticalGradient(listOf(rarityColor(item.rarity).copy(alpha = 0.95f), rarityColor(item.rarity).copy(alpha = 0.7f))), RoundedCornerShape(unit * 24f))
                    .border(unit * 3f, Color(0xFFF0D8FF), RoundedCornerShape(unit * 24f))
                    .padding(horizontal = unit * 22f, vertical = unit * 2f)
            )
        }
        // הנשק על הכן
        Box(Modifier.fillMaxWidth().height(unit * 236f), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.arm_pedestal), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth().height(unit * 84f).align(Alignment.BottomCenter))
            Image(painterResource(iconOf(item)), null, contentScale = ContentScale.Fit, modifier = Modifier.size(unit * 440f, unit * 210f).align(Alignment.TopCenter))
        }
        Spacer(Modifier.height(unit * 8f))
        // מאפיינים
        Column(
            verticalArrangement = Arrangement.spacedBy(unit * 6f),
            modifier = Modifier.fillMaxWidth().height(unit * 188f)
                .background(Color(0x99060420), RoundedCornerShape(unit * 22f))
                .border(unit * 2f, Color(0x553A2CA0), RoundedCornerShape(unit * 22f))
                .padding(horizontal = unit * 14f, vertical = unit * 12f)
        ) {
            if (Armory.isWeapon(item)) {
                val boost = Armory.levelDamage(level)
                StatRow(R.drawable.arm_ic_damage, "Damage", (item.stats[0] * boost).toInt().coerceAtMost(100), unit)
                StatRow(R.drawable.arm_ic_rate, "Fire Rate", item.stats[1], unit)
                StatRow(R.drawable.arm_ic_range, "Range", item.stats[2], unit)
                StatRow(R.drawable.arm_ic_mag, "Magazine", (item.stats[3] * Armory.levelMagazine(level)).toInt().coerceAtMost(100), unit)
            } else if (item.tab == ArmoryTab.Abilities) {
                OutlinedText(item.tagline, fontSize = (unit.value * 30f).sp)
                OutlinedText("Stronger and faster cooldown with every level.", fontSize = (unit.value * 24f).sp, color = Color(0xFFC8B8F0))
            } else {
                OutlinedText("Cosmetic only: no battle advantage.", fontSize = (unit.value * 28f).sp)
                OutlinedText("Custom look for your weapon.", fontSize = (unit.value * 24f).sp, color = Color(0xFFC8B8F0))
            }
        }
        Spacer(Modifier.weight(1f))
        val canLevel = owned && item.tab != ArmoryTab.Skins
        val cost = if (canLevel && level < Armory.MAX_LEVEL) Armory.upgradeCost(level) else 0
        if (canLevel) {
            // רמה: תווית במרכז ומתחתיה כמה מטבעות יש לך מתוך מחיר השדרוג הבא
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                OutlinedText(
                    if (level >= Armory.MAX_LEVEL) "Level MAX" else "Level $level / ${Armory.MAX_LEVEL}",
                    fontSize = (unit.value * 32f).sp,
                    modifier = Modifier
                        .background(Color(0xFF120A38), RoundedCornerShape(unit * 24f))
                        .border(unit * 3f, Color(0xFF8A6CFF), RoundedCornerShape(unit * 24f))
                        .padding(horizontal = unit * 24f, vertical = unit * 2f)
                )
            }
            Spacer(Modifier.height(unit * 4f))
            val have = PlayerProfile.coins
            val k = if (cost > 0) (have.toFloat() / cost).coerceIn(0f, 1f) else 1f
            Box(
                Modifier.fillMaxWidth().height(unit * 40f)
                    .background(Color(0xFF14103A), RoundedCornerShape(unit * 20f))
                    .border(unit * 3f, Color(0xFF3E338F), RoundedCornerShape(unit * 20f))
                    .padding(unit * 4f)
            ) {
                Box(
                    Modifier.fillMaxWidth(k).height(unit * 32f)
                        .background(Brush.verticalGradient(listOf(Color(0xFF8BF552), Color(0xFF22A834))), RoundedCornerShape(unit * 16f))
                )
                OutlinedText(
                    if (cost > 0) "%,d / %,d".format(minOf(have, cost), cost) else "MAX",
                    fontSize = (unit.value * 26f).sp, modifier = Modifier.align(Alignment.Center)
                )
            }
            Spacer(Modifier.height(unit * 18f))
        }
        val upgrade = {
            if (PlayerProfile.upgradeItem(item.id)) onMessage("${item.title} upgraded to Lv.${level + 1}")
            else { onMessage("Not enough coins"); onGetCurrency() }
        }
        val equip = { PlayerProfile.equipItem(item.id); onMessage("${item.title} equipped") }
        Row(horizontalArrangement = Arrangement.spacedBy(unit * 12f), modifier = Modifier.fillMaxWidth().height(unit * 87f)) {
            when {
                !owned -> GreenActionButton(
                    "BUY", unit, Modifier.weight(1f).fillMaxSize(),
                    price = if (item.diamonds > 0) "${item.diamonds}" else if (item.coins == 0) "FREE" else "%,d".format(item.coins),
                    priceIcon = if (item.diamonds > 0) R.drawable.ui_icon_gem else R.drawable.ui_icon_coin
                ) {
                    if (PlayerProfile.buyItem(item.id)) onMessage("${item.title} unlocked!")
                    else { onMessage(if (item.diamonds > 0) "Not enough diamonds" else "Not enough coins"); onGetCurrency() }
                }
                item.tab == ArmoryTab.Skins && equipped -> PanelButton("REMOVE SKIN", GameButtonStyle.Secondary, unit, Modifier.weight(1f)) {
                    PlayerProfile.unequipSkin(); onMessage("Original look restored")
                }
                !equipped && cost > 0 -> {
                    PanelButton("EQUIP", GameButtonStyle.Secondary, unit, Modifier.weight(0.42f), onClick = equip)
                    GreenActionButton("UP", unit, Modifier.weight(0.58f).fillMaxSize(), price = "%,d".format(cost), arrow = true, onClick = upgrade)
                }
                !equipped -> PanelButton("EQUIP", GameButtonStyle.Secondary, unit, Modifier.weight(1f), onClick = equip)
                cost > 0 -> GreenActionButton("UPGRADE", unit, Modifier.weight(1f).fillMaxSize(), price = "%,d".format(cost), arrow = true, onClick = upgrade)
                else -> GreenActionButton("✓ EQUIPPED", unit, Modifier.weight(1f).fillMaxSize(), enabled = false) {}
            }
        }
    }
}

@Composable
private fun StatRow(icon: Int, label: String, value: Int, unit: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(unit * 38f)) {
        Image(painterResource(icon), null, modifier = Modifier.size(unit * 38f))
        Spacer(Modifier.width(unit * 12f))
        OutlinedText(label, fontSize = (unit.value * 28f).sp, modifier = Modifier.width(unit * 150f))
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
        OutlinedText("$value", fontSize = (unit.value * 30f).sp, textAlign = TextAlign.End, modifier = Modifier.width(unit * 64f))
    }
}

@Composable
private fun PanelButton(text: String, style: GameButtonStyle, unit: Dp, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    com.arsniper.ui.components.GameButton(
        text = text, onClick = onClick, style = style, enabled = enabled,
        height = unit * 87f, fontSize = (unit.value * 34f).sp, modifier = modifier
    )
}

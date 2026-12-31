package com.arsniper.ui.game

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import com.arsniper.ui.components.BigStars
import com.arsniper.ui.components.Crest
import com.arsniper.ui.components.CrestPopup
import com.arsniper.ui.components.Ds
import com.arsniper.ui.components.PopButton
import com.arsniper.ui.components.PopColor
import com.arsniper.ui.components.PopupLayer
import com.arsniper.ui.components.RewardTile
import com.arsniper.ui.shop.tsp
import com.arsniper.ui.components.CurrencyPill
import com.arsniper.ui.components.GameButton
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.NavyPanel
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.StarRow
import com.arsniper.ui.theme.GameButtonStyle
import com.arsniper.ui.theme.GameColors
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.Image
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** לב אחד, מצויר ידנית (לא טקסט: בסמסונג התו ♥ מוצג כאימוג'י אדום תמיד, בלי קשר לצבע) */
@Composable
fun HeartIcon(filled: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(width = 34.dp, height = 30.dp)) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            moveTo(0.5f * w, 0.95f * h)
            cubicTo(-0.1f * w, 0.5f * h, 0.1f * w, -0.05f * h, 0.5f * w, 0.3f * h)
            cubicTo(0.9f * w, -0.05f * h, 1.1f * w, 0.5f * h, 0.5f * w, 0.95f * h)
            close()
        }
        drawPath(path, if (filled) Color(0xFFFF1744) else Color(0xFF555555))
    }
}

/** לבבות החיים בעיצוב ה-HUD החדש: תא עם לבבות אדומים (חיים) ואפורים (אבדו) */
@Composable
fun HeartsRow(hearts: Int, max: Int, modifier: Modifier = Modifier, scale: Float = 1f) {
    val k = 190f / 400f * scale
    Box(modifier = modifier.size(width = (190 * scale).dp, height = (46 * scale).dp)) {
        GlowPill(Modifier.fillMaxSize())
        for (i in 0 until max) {
            val fx = 0.5f + (i - (max - 1) / 2f) * 0.275f
            HudImage(
                if (i < hearts) com.arsniper.R.drawable.hud_heart_red else com.arsniper.R.drawable.hud_heart_gray,
                Modifier
                    .size(width = (96f * k).dp, height = (75f * k).dp)
                    .offset(x = (190f * scale * fx - 96f * k / 2f).dp, y = (23f * scale - 75f * k / 2f).dp)
            )
        }
    }
}

/** מצב הגל: מספר הגל וכמה מפלצות נשארו. waves = 0: אינסופי, בלי "מתוך" */
@Composable
fun WaveStatus(wave: Int, waves: Int, left: Int, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width = 215.dp, height = 33.dp)
    ) {
        GlowPill(Modifier.fillMaxSize())
        Row {
            Text(text = (if (waves > 0) "WAVE $wave/$waves" else "WAVE $wave") + "  \u00B7  ", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(text = "$left LEFT", color = Color(0xFFFFEB3B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** כמה זמן כל כרזה נמשכת בסך הכול (כניסה + עצירה + יציאה), בשניות */
fun bannerTotal(title: String): Float = when (title) {
    "BOSS!" -> 2.6f
    "WAVE CLEAR!" -> 1.2f
    "ENRAGED!" -> 1.3f
    else -> 1.0f
}

private fun easeOutBack(t: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val x = t - 1f
    return 1f + c3 * x * x * x + c1 * x * x
}

private fun easeOut(t: Float): Float = 1f - (1f - t) * (1f - t)

/**
 * כרזה דינמית באמצע המסך. age = שניות מאז שהופיעה.
 * גל: נכנסת מלמעלה בקפיצה, עוצרת ומתכווצת. בוס: פיצוץ עם טבעת ויוצאת הצידה.
 * זעם: נכנסת משמאל. סוף גל: קופצת פנימה. כותרת לא מוכרת חוזרת לטקסט.
 */
@Composable
fun ArenaBanner(title: String, subtitle: String?, age: Float, modifier: Modifier = Modifier) {
    val waveNumber = if (title.startsWith("WAVE ") && title != "WAVE CLEAR!") title.removePrefix("WAVE ").trim().toIntOrNull() else null
    val waveRes = intArrayOf(
        com.arsniper.R.drawable.banner_wave_1, com.arsniper.R.drawable.banner_wave_2,
        com.arsniper.R.drawable.banner_wave_3, com.arsniper.R.drawable.banner_wave_4,
        com.arsniper.R.drawable.banner_wave_5, com.arsniper.R.drawable.banner_wave_6
    )
    val bannerRes = when {
        waveNumber != null && waveNumber <= 6 -> waveRes[(waveNumber - 1).coerceIn(0, 5)] // מגל 7 (אינסופי) אין ציור: טקסט
        title == "BOSS!" -> com.arsniper.R.drawable.banner_boss
        title == "WAVE CLEAR!" ->
            if (subtitle != null) com.arsniper.R.drawable.banner_clear_heart_base else com.arsniper.R.drawable.banner_clear_base
        title == "ENRAGED!" -> com.arsniper.R.drawable.banner_enraged
        else -> null
    }
    val bannerW = when (title) {
        "WAVE CLEAR!" -> 200.dp
        "BOSS!" -> 230.dp
        "ENRAGED!" -> 210.dp
        else -> 170.dp
    }
    val total = bannerTotal(title)
    if (age < 0f || age > total) return
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    var scale = 1f
    var alpha = 1f
    var tx = 0f   // dp
    var ty = 0f   // dp
    when {
        title == "BOSS!" -> {
            val inT = 0.25f; val outT = 0.35f
            if (age < inT) {
                val p = age / inT
                scale = 2.4f - 1.4f * easeOutBack(p)
                alpha = p.coerceIn(0f, 1f)
            } else if (age > total - outT) {
                val p = (age - (total - outT)) / outT
                tx = 520f * p * p
                alpha = 1f - p * p
            }
        }
        title == "ENRAGED!" -> {
            val inT = 0.18f; val outT = 0.25f
            if (age < inT) {
                tx = -420f * (1f - easeOut(age / inT))
            } else if (age > total - outT) {
                alpha = ((total - age) / outT).coerceIn(0f, 1f)
            }
            if (age >= inT && age < total - outT) {
                scale = 1f + 0.04f * kotlin.math.sin(age * 40f)
            }
        }
        title == "WAVE CLEAR!" -> {
            val inT = 0.3f; val outT = 0.3f
            if (age < inT) {
                scale = 0.3f + 0.7f * easeOutBack(age / inT)
                alpha = (age / (inT * 0.5f)).coerceIn(0f, 1f)
            } else if (age > total - outT) {
                alpha = ((total - age) / outT).coerceIn(0f, 1f)
                scale = 0.9f + 0.1f * alpha
            } else if (subtitle != null) {
                // יש לב: הבאנר פועם קלות
                scale = 1f + 0.05f * kotlin.math.sin((age - inT) * 9f).coerceAtLeast(0f)
            }
        }
        else -> {
            val inT = 0.22f; val outT = 0.25f
            if (age < inT) {
                val p = age / inT
                ty = -170f * (1f - easeOut(p))
                scale = 1.6f - 0.6f * easeOutBack(p)
                alpha = (p * 2f).coerceIn(0f, 1f)
            } else if (age > total - outT) {
                val p = (age - (total - outT)) / outT
                alpha = 1f - p
                scale = 1f - 0.2f * p
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        if (bannerRes != null) {
            val layerMod = Modifier.graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
                scaleX = scale
                scaleY = scale
                translationX = tx * density
                translationY = ty * density
            }
            if (title == "WAVE CLEAR!") {
                ClearBanner(bannerRes, hasHeart = subtitle != null, age = age, width = bannerW, modifier = layerMod)
                return@Column
            }
            Image(
                painter = androidx.compose.ui.res.painterResource(bannerRes),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                modifier = Modifier
                    .width(bannerW)
                    .drawBehind {
                        if (title == "BOSS!" && age < 0.6f) {
                            val p = age / 0.6f
                            drawCircle(
                                Color(0xFFFFC107).copy(alpha = (1f - p) * 0.9f),
                                radius = size.width * (0.2f + 1.0f * p),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 14f * (1f - p) + 2f)
                            )
                            drawCircle(
                                Color(0xFFFF5252).copy(alpha = (1f - p) * 0.6f),
                                radius = size.width * (0.15f + 0.8f * p),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 8f * (1f - p) + 1f)
                            )
                        }
                    }
                    .graphicsLayer {
                        this.alpha = alpha.coerceIn(0f, 1f)
                        scaleX = scale
                        scaleY = scale
                        translationX = tx * density
                        translationY = ty * density
                    }
            )
        } else {
            Text(
                text = title,
                color = Color(0xFFFFEB3B),
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer { this.alpha = alpha.coerceIn(0f, 1f) }
            )
        }
    }
}

/**
 * הבהוב אדום כשהשחקן נפגע: רק בקצוות המסך (המרכז נשאר נקי, לא צובע את כל המסך ואת הממשק).
 * alpha 0 = לא נראה. לא תופס לחיצות
 */
@Composable
fun DamageFlash(alpha: Float, modifier: Modifier = Modifier) {
    if (alpha > 0.01f) {
        androidx.compose.foundation.Canvas(modifier = modifier.fillMaxSize()) {
            val a = (alpha / 0.55f).coerceIn(0f, 1f)
            drawRect(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    0.0f to Color.Transparent,
                    0.55f to Color.Transparent,
                    0.8f to Color(0xFFFF1744).copy(alpha = 0.35f * a),
                    1.0f to Color(0xFFFF1744).copy(alpha = 0.75f * a),
                    center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f),
                    radius = kotlin.math.hypot(size.width, size.height) / 2f
                )
            )
        }
    }
}

/** the end of a battle: VICTORY or DEFEAT, one family (PopupKit) */
@Composable
fun EndOverlay(
    won: Boolean,
    stars: Int,
    score: Int,
    wave: Int,
    diamondsGained: Int,
    totalCoins: Int,
    reviveCost: Int,
    diamonds: Int,
    onRevive: () -> Unit,
    onRetry: () -> Unit,
    onMenu: () -> Unit = {},
    onNext: (() -> Unit)? = null,
    nextLabel: String = "WORLD MAP",
    bonusText: String? = null,
    /** an own world: the record (waves beaten) and whether it was broken now. -1 = not an own world */
    ownBest: Int = -1,
    newRecord: Boolean = false,
    /** an own world after a victory: go on without an end */
    onKeepGoing: (() -> Unit)? = null,
    /** revive by watching an ad: null = not offered (co-op), otherwise how its loading stands */
    adRevive: com.arsniper.ads.ReviveAd.State? = null,
    onAdRevive: () -> Unit = {},
    /** what this battle changed; 0 = not shown */
    trophies: Int = 0,
    xp: Int = 0,
    modifier: Modifier = Modifier
) = PopupLayer(modifier) { m ->
    val u = m.u
    val own = ownBest >= 0
    val medal = if (own) com.arsniper.game.progress.OwnWorld.medal(ownBest) else null
    val next = if (own) com.arsniper.game.progress.OwnWorld.next(ownBest) else null
    val medalRes = medal?.let { medalArt(it) } ?: com.arsniper.R.drawable.trophy_wood
    val num = { v: Int -> String.format(java.util.Locale.US, "%,d", v) }
    val home: @Composable (Modifier) -> Unit = { PopButton(m, "", PopColor.Blue, it, icon = GameIcon.Home, onClick = onMenu) }
    if (won) CrestPopup(m, Crest.Win, if (own) "WORLD BEATEN!" else "VICTORY!", width = 1060f, crestW = 580f) {
        if (!own) BigStars(m, stars, if (bonusText != null) 146f else 170f)
        val tiles = 1 + (if (own) 1 else 0) + (if (diamondsGained > 0) 1 else 0) + (if (trophies != 0) 1 else 0) + (if (xp > 0) 1 else 0)
        val th = if (own) 220f else 168f
        // one tile alone does not stretch over the whole panel
        Row(horizontalArrangement = Arrangement.spacedBy(u * 18f), modifier = Modifier.fillMaxWidth(if (tiles == 1) 0.45f else 1f)) {
            if (own) RewardTile(m, medalRes, "WAVE $ownBest", (if (newRecord) "NEW RECORD!" else "BEST") + (if (next != null) "  -  ${next.title}: wave ${next.waves}" else ""), Modifier.weight(1.4f), th, Ds.Gold)
            RewardTile(m, com.arsniper.R.drawable.shop_coin2, "+${num(score)}", "COINS", Modifier.weight(1f), th)
            if (diamondsGained > 0) RewardTile(m, com.arsniper.R.drawable.ui_icon_gem, "+$diamondsGained", "GEMS", Modifier.weight(1f), th)
            if (trophies != 0) RewardTile(m, com.arsniper.R.drawable.hi_laurel, if (trophies > 0) "+$trophies" else "$trophies", "TROPHIES", Modifier.weight(1f), th)
            if (xp > 0) RewardTile(m, com.arsniper.R.drawable.hi_xp, "+$xp", "XP", Modifier.weight(1f), th)
        }
        if (bonusText != null) OutlinedText(bonusText, fontSize = com.arsniper.ui.shop.fitFont(bonusText, u * 36f, u * 980f), color = Ds.Gold, maxLines = 1, tight = true)
        if (onKeepGoing != null) OutlinedText("KEEP GOING: endless waves, a boss every 5. Your coins are safe.", fontSize = (u * 31f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
        Row(horizontalArrangement = Arrangement.spacedBy(u * 20f)) {
            val main = onKeepGoing ?: onNext
            home(Modifier.width(u * 130f))
            PopButton(m, "PLAY AGAIN", if (main == null) PopColor.Green else PopColor.Blue, Modifier.weight(1f), icon = GameIcon.Restart, onClick = onRetry)
            if (main != null) PopButton(m, if (onKeepGoing != null) "KEEP GOING" else nextLabel, PopColor.Green, Modifier.weight(1.2f), icon = GameIcon.Play, onClick = main)
        }
    } else CrestPopup(m, Crest.Lose, "DEFEAT", width = 900f, crestW = 580f) {
        Row {
            OutlinedText("YOU REACHED WAVE ", fontSize = (u * 48f).tsp(), maxLines = 1, tight = true)
            OutlinedText("$wave", fontSize = (u * 48f).tsp(), color = Ds.Gold, maxLines = 1, tight = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(u * 18f), modifier = Modifier.fillMaxWidth(if (own || trophies != 0) 1f else 0.5f)) {
            RewardTile(m, com.arsniper.R.drawable.shop_coin2, "+${num(score)}", "COINS", Modifier.weight(1f), 160f)
            if (own) RewardTile(m, medalRes, "WAVE $ownBest", if (newRecord) "NEW RECORD!" else if (next != null) "BEST  -  ${next.title}: wave ${next.waves}" else "BEST", Modifier.weight(1f), 160f)
            if (trophies != 0) RewardTile(m, com.arsniper.R.drawable.hi_laurel, "$trophies", "TROPHIES", Modifier.weight(1f), 160f, Color(0xFFFF9A8E))
        }
        if (bonusText != null) OutlinedText(bonusText, fontSize = com.arsniper.ui.shop.fitFont(bonusText, u * 34f, u * 820f), color = Ds.Gold, maxLines = 1, tight = true)
        // both ways to go on are equal: the same size, side by side
        if (reviveCost > 0 || adRevive != null) Row(horizontalArrangement = Arrangement.spacedBy(u * 20f)) {
            if (reviveCost > 0) PopButton(m, "REVIVE  $reviveCost", PopColor.Blue, Modifier.weight(1f), 124f, artAfter = com.arsniper.R.drawable.ui_icon_gem, enabled = diamonds >= reviveCost, onClick = onRevive)
            if (adRevive != null) {
                val ready = adRevive == com.arsniper.ads.ReviveAd.State.Ready
                PopButton(m, if (ready) (if (reviveCost > 0) "REVIVE" else "WATCH AD TO REVIVE") else if (adRevive == com.arsniper.ads.ReviveAd.State.Loading) "LOADING" else "NO AD NOW", PopColor.Green, Modifier.weight(1f), 124f, artAfter = com.arsniper.R.drawable.hi_ad, enabled = ready, onClick = onAdRevive)
            }
        }
        if (reviveCost > 0 && diamonds < reviveCost) OutlinedText("You have $diamonds gems, a revive costs $reviveCost", fontSize = (u * 30f).tsp(), color = Ds.Muted, outline = null, maxLines = 1, tight = true)
        Row(horizontalArrangement = Arrangement.spacedBy(u * 20f)) {
            home(Modifier.width(u * 130f))
            PopButton(m, "PLAY AGAIN", if (reviveCost > 0 || adRevive != null) PopColor.Blue else PopColor.Green, Modifier.weight(1f), icon = GameIcon.Restart, onClick = onRetry)
        }
    }
}

/** הציור של גביע העולם האישי */
fun medalArt(medal: com.arsniper.game.progress.OwnWorld.Medal): Int = when (medal) {
    com.arsniper.game.progress.OwnWorld.Medal.Bronze -> com.arsniper.R.drawable.trophy_bronze
    com.arsniper.game.progress.OwnWorld.Medal.Silver -> com.arsniper.R.drawable.trophy_silver
    com.arsniper.game.progress.OwnWorld.Medal.Gold -> com.arsniper.R.drawable.trophy_gold
    com.arsniper.game.progress.OwnWorld.Medal.Diamond -> com.arsniper.R.drawable.trophy_legend
}

/** קו החיים של הבוס: פס רחב עם שם, שנהיה אדום ורועד קלות כשהוא כועס. fraction = החיים שנשארו (0..1) */
@Composable
fun BossBar(fraction: Float, enraged: Boolean, modifier: Modifier = Modifier, name: String = "BOSS", big: Boolean = false) {
    val barW = if (big) 480f else 300f
    val barH = if (big) 26f else 18f
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        OutlinedText(
            text = if (enraged) "$name  \u00B7  ENRAGED" else name,
            fontSize = if (big) 19.sp else 14.sp,
            color = if (enraged) Color(0xFFFF6B5E) else Color.White
        )
        // אותה מסגרת כחולה זוהרת של הלבבות ומצב הגל
        Box(modifier = Modifier.size(width = barW.dp, height = barH.dp)) {
            GlowPill(Modifier.fillMaxSize())
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp)) {
                val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f)
                val shown = fraction.coerceIn(0f, 1f)
                if (shown > 0f) {
                    val fill = androidx.compose.ui.geometry.Size((size.width * shown).coerceAtLeast(size.height), size.height)
                    drawRoundRect(
                        brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                            if (enraged) listOf(Color(0xFFFF7A6B), Color(0xFFE3202A), Color(0xFF9E0F1C))
                            else listOf(Color(0xFFFFD75A), Color(0xFFFF9A1F), Color(0xFFD9650A))
                        ),
                        size = fill, cornerRadius = r
                    )
                    // ברק עליון
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.35f),
                        topLeft = androidx.compose.ui.geometry.Offset(size.height * 0.4f, size.height * 0.16f),
                        size = androidx.compose.ui.geometry.Size((fill.width - size.height * 0.8f).coerceAtLeast(0f), size.height * 0.2f),
                        cornerRadius = r
                    )
                }
                // סימן בשליש: מתי הוא נהיה כועס
                drawRect(
                    color = Color.White.copy(alpha = 0.8f),
                    topLeft = androidx.compose.ui.geometry.Offset(size.width / 3f, 0f),
                    size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)
                )
            }
        }
    }
}


/**
 * סוף גל: הבאנר החדש (כוכבים ולב כבר מצוירים בו). שלושת הכוכבים מהבהבים בזה אחר זה בהילה, ואם יש לב הוא נדלק אחריהם.
 * המיקומים הם חלק מרוחב ומגובה התמונה
 */
@Composable
private fun ClearBanner(baseRes: Int, hasHeart: Boolean, age: Float, width: androidx.compose.ui.unit.Dp, modifier: Modifier) {
    val aspect = if (hasHeart) 344f / 800f else 341f / 800f
    val stars = arrayOf(floatArrayOf(0.41f, 0.24f, 0.05f), floatArrayOf(0.49f, 0.16f, 0.07f), floatArrayOf(0.57f, 0.24f, 0.05f))
    val heart = floatArrayOf(0.54f, 0.83f, 0.07f)
    val starTimes = floatArrayOf(0.15f, 0.3f, 0.45f)
    val heartTime = 0.65f
    Box(modifier = modifier.width(width).height(width * aspect)) {
        Image(
            painter = androidx.compose.ui.res.painterResource(baseRes),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            modifier = Modifier.fillMaxSize().drawBehind {
                fun flash(x: Float, y: Float, r: Float, t0: Float, col: Color) {
                    val t = (age - t0) / 0.5f
                    if (t <= 0f || t >= 1f) return
                    val c = androidx.compose.ui.geometry.Offset(x * size.width, y * size.height)
                    drawCircle(col.copy(alpha = 0.75f * (1f - t)), radius = size.width * r * (1f + 1.6f * t), center = c)
                }
                for (i in 0 until 3) flash(stars[i][0], stars[i][1], stars[i][2], starTimes[i], Color(0xFFFFF176))
                if (hasHeart) flash(heart[0], heart[1], heart[2], heartTime, Color(0xFFFF5252))
            }
        )
    }
}

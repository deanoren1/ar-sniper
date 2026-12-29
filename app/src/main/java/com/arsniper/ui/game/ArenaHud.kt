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

/** מסך סיום: ניצחון (עם כוכבים) או הפסד. REVIVE ביהלומים, PLAY AGAIN, ויציאה לתפריט */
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
    bonusText: String? = null,
    difficultyTitle: String? = null,
    /** עולם אישי: השיא (גלים שהושלמו), והאם הוא נשבר עכשיו. -1 = לא עולם אישי */
    ownBest: Int = -1,
    newRecord: Boolean = false,
    /** עולם אישי אחרי ניצחון: להמשיך לאינסופי */
    onKeepGoing: (() -> Unit)? = null,
    /** החייאה בצפייה בפרסומת: null = לא זמינה (כבר נוצלה), אחרת מצב הטעינה שלה */
    adRevive: com.arsniper.ads.ReviveAd.State? = null,
    onAdRevive: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB3081028))
    ) {
        if (!won) GameOverPanel(
            wave = wave, score = score, totalCoins = totalCoins, diamonds = diamonds,
            reviveCost = reviveCost, difficultyTitle = difficultyTitle,
            onRevive = onRevive, onRetry = onRetry, onMenu = onMenu, adRevive = adRevive, onAdRevive = onAdRevive
        )
        if (!won && ownBest >= 0) OwnRecord(ownBest, newRecord, Modifier.align(Alignment.CenterStart).padding(start = 12.dp).width(112.dp))
        if (won) NavyPanel(modifier = Modifier.width(380.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                OutlinedText(
                    text = if (ownBest >= 0) "WORLD BEATEN!" else if (won) "ARENA CLEAR!" else "GAME OVER",
                    fontSize = 30.sp,
                    color = if (won) GameColors.Yellow else Color(0xFFFF6E6E),
                    outlineWidth = 10f
                )
                if (ownBest >= 0) {
                    OwnRecord(ownBest, newRecord, Modifier.fillMaxWidth(), wide = true)
                } else if (won) {
                    StarRow(stars = stars, size = 32.dp, animate = true)
                } else {
                    OutlinedText("You reached wave $wave", fontSize = 18.sp, outline = null)
                }
                OutlinedText("EARNED THIS GAME", fontSize = 12.sp, color = GameColors.Ice, outline = null)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CurrencyPill(amount = score, isGems = false, prefix = "+")
                    if (diamondsGained > 0) CurrencyPill(amount = diamondsGained, isGems = true, prefix = "+")
                }
                if (bonusText != null) {
                    OutlinedText(bonusText, fontSize = 14.sp, color = GameColors.Yellow, outline = null)
                }
                OutlinedText(
                    "Total: $totalCoins coins  \u00B7  $diamonds gems" + (if (difficultyTitle != null) "  \u00B7  $difficultyTitle" else ""),
                    fontSize = 14.sp, color = GameColors.Ice, outline = null
                )
                if (!won && reviveCost > 0) {
                    GameButton(
                        text = "REVIVE  $reviveCost GEMS",
                        onClick = onRevive,
                        enabled = diamonds >= reviveCost,
                        style = GameButtonStyle.Secondary,
                        height = 46.dp,
                        fontSize = 18.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (diamonds < reviveCost) {
                        OutlinedText("Need $reviveCost gems (you have $diamonds)", fontSize = 12.sp, color = GameColors.Sky, outline = null)
                    }
                }
                if (onKeepGoing != null) {
                    GameButton(
                        text = "KEEP GOING",
                        onClick = onKeepGoing,
                        icon = GameIcon.Play,
                        style = GameButtonStyle.Primary,
                        height = 46.dp,
                        fontSize = 20.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedText("Endless waves, a boss every 5. Your coins are safe.", fontSize = 12.sp, color = GameColors.Ice, outline = null)
                }
                if (won && onNext != null) {
                    GameButton(
                        text = "NEXT ARENA",
                        onClick = onNext,
                        icon = GameIcon.Play,
                        style = GameButtonStyle.Primary,
                        height = 44.dp,
                        fontSize = 18.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    GameIconButton(GameIcon.Home, onClick = onMenu, style = GameButtonStyle.Secondary, size = 44.dp)
                    GameButton(
                        text = "PLAY AGAIN",
                        onClick = onRetry,
                        icon = GameIcon.Restart,
                        style = GameButtonStyle.Success,
                        height = 44.dp,
                        fontSize = 18.sp,
                        modifier = Modifier.width(220.dp)
                    )
                }
            }
        }
    }
}

/** צבע הלוח של GAME OVER מתחת לכפתורים */
private val PANEL_NAVY = Color(0xFF012269)

/** הציור של גביע העולם האישי */
fun medalArt(medal: com.arsniper.game.progress.OwnWorld.Medal): Int = when (medal) {
    com.arsniper.game.progress.OwnWorld.Medal.Bronze -> com.arsniper.R.drawable.trophy_bronze
    com.arsniper.game.progress.OwnWorld.Medal.Silver -> com.arsniper.R.drawable.trophy_silver
    com.arsniper.game.progress.OwnWorld.Medal.Gold -> com.arsniper.R.drawable.trophy_gold
    com.arsniper.game.progress.OwnWorld.Medal.Diamond -> com.arsniper.R.drawable.trophy_legend
}

/** השיא והגביע של העולם, ומה צריך לגביע הבא */
@Composable
private fun OwnRecord(best: Int, newRecord: Boolean, modifier: Modifier, wide: Boolean = false) {
    val medal = com.arsniper.game.progress.OwnWorld.medal(best)
    val next = com.arsniper.game.progress.OwnWorld.next(best)
    val art: @Composable () -> Unit = {
        Image(
            androidx.compose.ui.res.painterResource(medal?.let { medalArt(it) } ?: com.arsniper.R.drawable.trophy_wood), medal?.title,
            modifier = Modifier.size(if (wide) 62.dp else 80.dp)
        )
    }
    val text: @Composable () -> Unit = {
        OutlinedText(if (newRecord) "NEW RECORD!" else "BEST", fontSize = 14.sp, color = GameColors.Yellow, outline = null, maxLines = 1)
        OutlinedText("WAVE $best", fontSize = 20.sp, maxLines = 1)
        if (next != null) OutlinedText("${next.title}: wave ${next.waves}", fontSize = 12.sp, color = GameColors.Ice, outline = null, maxLines = 1)
    }
    if (wide) Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        art()
        Column(horizontalAlignment = Alignment.CenterHorizontally) { text() }
    } else Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xE60A1A4A)).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) { art(); text() }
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
 * מסך GAME OVER מהעיצוב החדש: התמונה היא המסגרת, והמספרים והכפתורים מצוירים עליה.
 * עם revive: התמונה המלאה. בלי revive: גרסה בלי שורת ההחייאה.
 * הקואורדינטות בפיקסלים של התמונה (950 רוחב).
 */
@Composable
private fun GameOverPanel(
    wave: Int,
    score: Int,
    totalCoins: Int,
    diamonds: Int,
    reviveCost: Int,
    difficultyTitle: String?,
    onRevive: () -> Unit,
    onRetry: () -> Unit,
    onMenu: () -> Unit,
    adRevive: com.arsniper.ads.ReviveAd.State? = null,
    onAdRevive: () -> Unit = {}
) {
    // כפתור הפרסומת תמיד מוצג (null = משחק משותף, אין פרסומות)
    val adOffer = adRevive != null
    val canRevive = reviveCost > 0 || adOffer
    val imgH = if (canRevive) 925f else 798f
    val shift = if (canRevive) 0f else -127f
    androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val hPx = constraints.maxHeight * 0.97f
        val wPx = minOf(hPx * 950f / imgH, constraints.maxWidth * 0.86f)
        val k = wPx / 950f
        fun u(px: Float) = with(density) { (px * k).toDp() }
        fun f(px: Float) = with(density) { (px * k).toSp() }
        Box(modifier = Modifier.width(u(950f)).height(u(imgH))) {
            Image(
                painter = androidx.compose.ui.res.painterResource(
                    if (canRevive) com.arsniper.R.drawable.gameover_panel_revive else com.arsniper.R.drawable.gameover_panel
                ),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            // You reached wave N
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.offset(x = u(130f), y = u(296f)).width(u(690f)).height(u(60f))
            ) {
                OutlinedText("You reached wave ", fontSize = f(40f), outline = null)
                OutlinedText("$wave", fontSize = f(40f), color = Color(0xFFFFD43B), outline = null)
            }
            // מטבעות שהרווחת
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.offset(x = u(556f), y = u(447f)).width(u(140f)).height(u(64f))
            ) {
                OutlinedText(
                    "$score",
                    fontSize = f(if ("$score".length > 4) 38f else 46f),
                    outline = null
                )
            }
            // סה"כ
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.offset(x = u(415f), y = u(536f)).width(u(385f)).height(u(40f))
            ) {
                OutlinedText(
                    "Total: $totalCoins coins" + (if (difficultyTitle != null) "  \u00B7  " else ""),
                    fontSize = f(28f), color = Color(0xFFE3E9FF), outline = null
                )
                if (difficultyTitle != null) {
                    OutlinedText(difficultyTitle, fontSize = f(28f), color = Color(0xFF2AA8FF), outline = null)
                }
            }
            if (adOffer) {
                // שני כפתורים (או אחד רחב) במקום הכפתור המצויר של היהלומים
                val ready = adRevive == com.arsniper.ads.ReviveAd.State.Ready
                Row(
                    horizontalArrangement = Arrangement.spacedBy(u(18f)),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.offset(x = u(62f), y = u(607f)).size(width = u(829f), height = u(121f)).background(PANEL_NAVY)
                ) {
                    if (reviveCost > 0) GameButton(
                        text = "REVIVE  $reviveCost GEMS", onClick = onRevive, enabled = diamonds >= reviveCost,
                        style = GameButtonStyle.Secondary, height = u(109f), fontSize = f(34f), modifier = Modifier.weight(1f)
                    )
                    GameButton(
                        text = if (ready) (if (reviveCost > 0) "WATCH AD" else "WATCH AD TO REVIVE")
                            else if (adRevive == com.arsniper.ads.ReviveAd.State.Loading) "LOADING" else "NO AD NOW",
                        onClick = onAdRevive, enabled = ready, icon = GameIcon.Play,
                        style = GameButtonStyle.Success, height = u(109f), fontSize = f(if (reviveCost > 0) 34f else 42f), modifier = Modifier.weight(1f)
                    )
                }
            } else if (canRevive) {
                val enabled = diamonds >= reviveCost
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(x = u(68f), y = u(613f)).size(width = u(817f), height = u(109f))
                        .clip(RoundedCornerShape(u(40f)))
                        .then(if (enabled) Modifier else Modifier.background(Color(0xCC0A1230)))
                        .clickable(enabled = enabled, onClick = onRevive)
                ) {
                    if (!enabled) OutlinedText("Need $reviveCost gems (you have $diamonds)", fontSize = f(34f), color = GameColors.Sky, outline = null)
                }
            }
            Box(
                modifier = Modifier
                    .offset(x = u(70f), y = u(745f + shift)).size(width = u(175f), height = u(123f))
                    .clip(RoundedCornerShape(u(30f))).clickable(onClick = onMenu)
            )
            Box(
                modifier = Modifier
                    .offset(x = u(275f), y = u(745f + shift)).size(width = u(608f), height = u(127f))
                    .clip(RoundedCornerShape(u(40f))).clickable(onClick = onRetry)
            )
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

package com.arsniper.ui.menu

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.AddCurrencyButton
import com.arsniper.ui.components.CurrencyItem
import com.arsniper.ui.components.GameButton
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameIconButton
import com.arsniper.ui.components.NavyPanel
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.SpriteButton
import com.arsniper.ui.theme.GameButtonStyle
import com.arsniper.ui.theme.GameColors
import java.io.File

// יחסי הגובה/רוחב של האמנות (כפי שנחתכה מגיליון הנכסים)
private const val LOGO_RATIO = 708f / 177f
private const val TITLE_RATIO = 1415f / 240f
private const val JOURNEY_RATIO = 1400f / 1132f
private const val CARD_RATIO = 1300f / 308f

/**
 * CHOOSE YOUR GAME: נפתח אחרי PLAY במסך הראשי.
 * שמאל: WORLD JOURNEY (הכרטיס הגדול). ימין: CLASSIC, RANDOM, MY WORLDS. מעל: הלוגו והכותרת.
 * כל כרטיס הוא תמונה אחת שלמה ולחיצה על כל השטח שלו (כולל PLAY שבתוך WORLD JOURNEY) פותחת את המצב.
 * המונים ו-+ זהים למסך הראשי. כל המידות יחסיות לגובה המסך, והקבוצה מוקטנת אם המסך צר.
 */
@Composable
fun ChooseGameScreen(
    onBack: () -> Unit,
    onJourney: () -> Unit,
    onClassic: () -> Unit,
    onRandom: () -> Unit,
    onMyWorlds: () -> Unit,
    onShop: () -> Unit,
    modifier: Modifier = Modifier
) {
    PlayerProfile.revision.hashCode()
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(GameColors.Navy900).clipToBounds()) {
        val w = maxWidth
        val h = maxHeight
        // רקע: הסמטה בלילה כולה, מוקטנת ל-85% מהגובה וצמודה לתחתית (רואים את ההשתקפויות ברצפה),
        // והשוליים מלמעלה ובצדדים מושלמים בשיקוף. טשטוש כ-15px ב-4000 רוחב, מעט כהה. ממלא את כל המסך בלי עיוות
        Image(
            painter = painterResource(R.drawable.cg_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // הרקע רגוע יותר, כדי שהכרטיסים יובילו
        Box(Modifier.fillMaxSize().background(Color(0x590A1A48)))

        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val safeL = insets.calculateLeftPadding(dir)
        val safeR = insets.calculateRightPadding(dir)
        // אותה יחידה כמו במסך הראשי (קנבס 2560x1180), כדי שהמונים ו-+ יהיו באותו גודל בדיוק
        // אותה יחידה כמו במסך הראשי (קנבס 2560x1180), כדי שהמונים ו-+ יהיו באותו גודל בדיוק
        val unit = h / 1180f
        val margin = maxOf(unit * 28f, 10.dp)
        val backSize = maxOf(unit * 110f, 40.dp)

        // לוגו משמאל לכותרת, באמצע בין כפתור החזרה למונים (המונים מימין, לכן הקבוצה מוזזת מעט שמאלה).
        // הכותרת והכרטיסים יחד ממורכזים לגובה: אותו מרווח מעליהם ומתחתם
        val headL = maxOf(margin, safeL) + backSize + 8.dp
        val headR = maxOf(unit * 28f, safeR) + 196.dp
        val headW = w - headL - headR
        // לוגו וכותרת חולקים את המקום שבין כפתור החזרה למונים
        val logoGap = h * 0.02f
        val wantTitle = h * 0.135f * TITLE_RATIO
        val wantLogo = h * 0.13f * LOGO_RATIO
        val fit = minOf(1f, headW / (wantTitle + wantLogo + logoGap))
        val titleW = wantTitle * fit
        val titleH = titleW / TITLE_RATIO
        val logoW = wantLogo * fit
        val logoH = logoW / LOGO_RATIO
        val cardsAreaH = h * 0.73f
        val titleY = maxOf((h - (titleH + h * 0.03f + cardsAreaH)) / 2, insets.calculateTopPadding())
        val groupW = logoW + logoGap + titleW
        val groupX = headL + (headW - groupW) / 2

        // אזור הכרטיסים: מתחת לכותרת, עם מרווח כפול מלמטה. הכרטיסים שומרים על הפרופורציות שלהם
        val colGap = h * 0.03f
        val rowGap = h * 0.025f
        val areaTop = titleY + titleH + h * 0.03f
        val areaH = cardsAreaH
        var journeyH = areaH
        var cardH = (areaH - rowGap * 2) / 3
        val naturalW = journeyH * JOURNEY_RATIO + colGap + cardH * CARD_RATIO
        val maxW = w - maxOf(margin, safeL) - maxOf(margin, safeR)
        // מסך צר: כל הקבוצה קטנה באותו יחס
        if (naturalW > maxW) {
            val k = maxW / naturalW
            journeyH *= k
            cardH *= k
        }
        val jW = journeyH * JOURNEY_RATIO
        val cW = cardH * CARD_RATIO
        val left = (w - (jW + colGap + cW)) / 2
        val top = areaTop + (areaH - journeyH) / 2

        val cards = listOf(
            Triple(R.drawable.cg_journey, "World Journey", onJourney),
            Triple(R.drawable.cg_classic, "New photo", onClassic),
            Triple(R.drawable.cg_random, "Random", onRandom),
            Triple(R.drawable.cg_myworlds, "My Worlds", onMyWorlds)
        )
        // מיקום וגודל של כל כרטיס: הראשון הוא WORLD JOURNEY, השאר בעמודה הימנית
        fun rect(i: Int): Pair<Pair<Dp, Dp>, Pair<Dp, Dp>> =
            if (i == 0) (left to top) to (jW to journeyH)
            else ((left + jW + colGap) to (top + (cardH + rowGap) * (i - 1))) to (cW to cardH)

        // במקום זוהר ניאון: צל רך וכהה שמרים את הכרטיס מהרקע (Android 12 ומעלה)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            cards.forEachIndexed { i, (sprite, _, _) ->
                val (pos, size) = rect(i)
                Image(
                    painter = painterResource(sprite), contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color(0xB3030818)),
                    modifier = Modifier
                        .offset(x = pos.first, y = pos.second + cardH * 0.05f)
                        .requiredSize(size.first, size.second)
                        .blur(cardH * 0.07f, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                )
            }
        }
        cards.forEachIndexed { i, (sprite, label, action) ->
            val (pos, size) = rect(i)
            SpriteButton(
                sprite = sprite, contentDescription = label, onClick = action,
                width = size.first, height = size.second,
                modifier = Modifier.offset(x = pos.first, y = pos.second)
            )
            // הכרטיס של תמונה חדשה: הטקסט נמחק מהציור ונכתב כאן, כותרת ושורה מתחתיה כמו בכרטיס MY WORLDS
            if (i == 1) {
                androidx.compose.runtime.CompositionLocalProvider(com.arsniper.ui.theme.LocalGameFont provides com.arsniper.ui.theme.GameType.Display) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.offset(x = pos.first + size.first * 0.245f, y = pos.second).requiredSize(size.first * 0.39f, size.second)
                    ) {
                        OutlinedText("NEW PHOTO", fontSize = (size.second.value * 0.27f).sp, color = Color.White, outlineWidth = 8f, maxLines = 1, tight = true)
                        OutlinedText("Camera or gallery", fontSize = (size.second.value * 0.16f).sp, color = Color.White, outlineWidth = 5f, maxLines = 1, tight = true)
                    }
                }
            }
        }

        Image(
            painter = painterResource(R.drawable.cg_title), contentDescription = "Choose your game",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(x = groupX + logoW + logoGap, y = titleY).requiredSize(titleW, titleH)
        )
        Image(
            painter = painterResource(R.drawable.cg_logo), contentDescription = "SnapBoo",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(x = groupX, y = titleY + (titleH - logoH) / 2).requiredSize(logoW, logoH)
        )

        // כפתור חזרה בפינה השמאלית העליונה
        GameIconButton(
            GameIcon.Back, onClick = onBack, style = GameButtonStyle.Secondary, size = backSize,
            modifier = Modifier.align(Alignment.TopStart).padding(start = maxOf(margin, safeL), top = maxOf(margin, insets.calculateTopPadding()))
        )
        // מטבעות, יהלומים ו-+: כמו במסך הראשי
        Row(
            horizontalArrangement = Arrangement.spacedBy(unit * 24f),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = maxOf(unit * 28f, insets.calculateTopPadding()), end = maxOf(unit * 28f, safeR))
        ) {
            CurrencyItem(R.drawable.ui_icon_coin, PlayerProfile.coins, "Coins", unit)
            CurrencyItem(R.drawable.ui_icon_gem, PlayerProfile.diamonds, "Gems", unit)
            AddCurrencyButton(onClick = onShop, unit = unit)
        }
    }
}

/**
 * RANDOM / MY WORLDS: הבורר המשותף פתוח על הלשונית המתאימה (בלי שורת הלשוניות), ו-PLAY כשנבחר עולם.
 * random = true: הגרלת עולם קהילה ציבורי. false: העולמות השמורים של השחקן.
 */
@Composable
fun WorldPlayScreen(
    random: Boolean,
    onBack: () -> Unit,
    onPlay: (source: File, style: com.arsniper.game.progress.ArenaStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val pick = remember(random) { WorldPickerState(if (random) 0 else 1) }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(GameColors.Navy900).clipToBounds()) {
        Image(
            painter = painterResource(R.drawable.cg_background), contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
        Box(Modifier.fillMaxSize().background(Color(0xCC081028)))
        val screenH = maxHeight
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val dir = LocalLayoutDirection.current
        GameIconButton(
            GameIcon.Back, onClick = onBack, style = GameButtonStyle.Secondary, size = 44.dp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = maxOf(12.dp, insets.calculateLeftPadding(dir)), top = 12.dp)
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.align(Alignment.Center).widthIn(max = 520.dp).fillMaxWidth(0.62f)
                .verticalScroll(rememberScrollState()).padding(vertical = 12.dp)
        ) {
            // כותרת: הכרטיס המעוצב של המצב (אותה אמנות כמו ב-CHOOSE YOUR GAME)
            val headerH = screenH * 0.2f
            Image(
                painter = painterResource(if (random) R.drawable.cg_random else R.drawable.cg_myworlds),
                contentDescription = if (random) "Random" else "My Worlds",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.size(headerH * CARD_RATIO, headerH)
            )
            NavyPanel(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    WorldPicker(
                        state = pick,
                        library = emptyList(),
                        onNewPhoto = {},
                        onGallery = {},
                        showTabs = false
                    )
                    if (pick.error.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedText(pick.error, fontSize = 12.sp, color = Color(0xFFFFB4B4), outline = null)
                    }
                }
            }
            val world = pick.world
            GameButton(
                text = "PLAY",
                onClick = { if (world != null) onPlay(world.source, world.style) },
                enabled = world != null,
                icon = GameIcon.Play,
                style = GameButtonStyle.Success,
                height = 52.dp,
                fontSize = 22.sp,
                modifier = Modifier.fillMaxWidth(0.6f)
            )
        }
    }
}

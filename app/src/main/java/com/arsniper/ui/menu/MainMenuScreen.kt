package com.arsniper.ui.menu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.arsniper.R
import com.arsniper.data.PhotoImport
import com.arsniper.ui.components.AddCurrencyButton
import com.arsniper.ui.components.CurrencyItem
import com.arsniper.ui.components.SpriteButton
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.PlayerBadge
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.game.MonsterSprites
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.ResponsiveBox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * התפריט הראשי: תמונת הפתיחה המאושרת (הלוגו והמפלצות כלולים בה ולא נוגעים בה) ומעליה רכיבי ממשק נפרדים:
 * מונה מטבעות ויהלומים בפינה הימנית העליונה, PLAY גדול ושורת ארבעה כפתורים מתחתיו.
 * אין כאן לוגיקת משחק ולא מצב מטבעות משלו: רק ניווט, והמספרים מגיעים מ-PlayerProfile.
 *
 * הקנבס המתוכנן הוא 2560x1180. כל המיקומים נמדדים ביחס לרוחב המסך (כל פיקסל קנבס = UNIT),
 * והרקע והממשק משתמשים באותו מלבן "במה", כך שהאלמנטים נשארים באותו מקום ביחס לדמויות בכל מסך.
 */
private const val CANVAS_W = 2560f
private const val CANVAS_H = 1180f

// מיקומים וגדלים בפיקסלי קנבס (2560x1180). PLAY הוזז מ-Y=790 ל-872 והוקטן מ-850 ל-760: במידות המקוריות הוא כיסה את המפלצת המרכזית
private const val PLAY_CENTER_X = 1280f
private const val PLAY_CENTER_Y = 872f
private const val PLAY_WIDTH = 760f
private const val PLAY_SPRITE_RATIO = 235f / 900f
private const val ROW_CENTER_Y = 1068f
private const val ICON_HEIGHT = 140f
private const val ICON_WIDTH = ICON_HEIGHT * 300f / 287f
private const val ICON_GAP = 24f
private const val CORNER_MARGIN = 28f
private const val COUNTER_GAP = 24f

@Composable
fun MainMenuScreen(
    onStart: () -> Unit,
    onShop: (tab: Int) -> Unit,
    onMultiplayer: () -> Unit,
    onArmory: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onProfile: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    // המסך הראשי נפרש גם מאחורי חריץ המצלמה (אחרת נשאר פס שחור בצד); בעזיבה חוזרים להגדרה הקודמת
    val activity = LocalContext.current as? android.app.Activity
    androidx.compose.runtime.DisposableEffect(activity) {
        val window = activity?.window
        val previous = if (android.os.Build.VERSION.SDK_INT >= 28) window?.attributes?.layoutInDisplayCutoutMode else null
        if (android.os.Build.VERSION.SDK_INT >= 28 && window != null) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        onDispose {
            if (android.os.Build.VERSION.SDK_INT >= 28 && window != null && previous != null) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = previous }
            }
        }
    }
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(GameColors.Navy900).clipToBounds()) {
        // במה: מלבן ביחס 2560:1180 שמכסה את כל המסך (cover): הרקע תמיד ממלא את המסך בלי שוליים, ושאר הרכיבים
        // נמדדים על אותה במה. במסך צר/רחב מהיחס נחתך קצת מהקצוות, כמו הרקע.
        val coverW = maxOf(maxWidth, maxHeight * (CANVAS_W / CANVAS_H))
        val stageW = coverW
        val stageH = stageW * (CANVAS_H / CANVAS_W)
        val stageLeft = (maxWidth - stageW) / 2
        val stageTop = (maxHeight - stageH) / 2
        // the buttons follow the real screen, not the cropped artwork: height sets their size (so they never get cut
        // off or blown up on very wide or narrow phones), and they stay centred on the screen
        val unit = maxHeight / CANVAS_H
        val uiLeft = maxWidth / 2 - unit * (CANVAS_W / 2)

        Image(
            painter = painterResource(R.drawable.title_art),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.offset(x = stageLeft, y = stageTop).requiredSize(stageW, stageH)
        )

        // מונים בפינה הימנית העליונה: מטבעות קודם, יהלומים אחריהם. שוליים לפי אזורי המערכת (חריץ, פינות)
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        Row(
            horizontalArrangement = Arrangement.spacedBy(unit * COUNTER_GAP),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(
                    top = maxOf(unit * CORNER_MARGIN, insets.calculateTopPadding()),
                    end = maxOf(unit * CORNER_MARGIN, insets.calculateRightPadding(layoutDirection))
                )
        ) {
            CurrencyItem(R.drawable.ui_icon_coin, PlayerProfile.coins, "Coins", unit)
            CurrencyItem(R.drawable.ui_icon_gem, PlayerProfile.diamonds, "Gems", unit)
            AddCurrencyButton(onClick = { onShop(0) }, unit = unit)
        }

        // פרופיל: אווטאר, שם ורמה בפינה השמאלית העליונה (לחיצה פותחת את הפרופיל והגביעים)
        run {
            val av = unit * 130f
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(
                        top = maxOf(unit * CORNER_MARGIN, insets.calculateTopPadding()),
                        start = maxOf(unit * CORNER_MARGIN, insets.calculateLeftPadding(layoutDirection))
                    )
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xE60E2358), Color(0x99071236))))
                    .border(unit * 4f, Color(0xFF2F8BFF), androidx.compose.foundation.shape.RoundedCornerShape(50))
                    .clickable(onClick = onProfile)
                    .padding(end = unit * 30f)
            ) {
                AvatarCircle(PlayerProfile.avatar, av)
                Spacer(Modifier.width(unit * 14f))
                Column {
                    OutlinedText(PlayerProfile.playerName, fontSize = (unit.value * 40f).sp, maxLines = 1, tight = true)
                    Spacer(Modifier.height(unit * 6f))
                    Box(
                        Modifier.width(unit * 200f).height(unit * 16f).clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(Color(0xFF061032))
                    ) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(PlayerProfile.levelProgress.coerceIn(0.03f, 1f)).background(Color(0xFF3DDC84)))
                    }
                }
                Spacer(Modifier.width(unit * 12f))
                LevelBadge(PlayerProfile.level, unit * 84f)
            }
        }

        // PLAY: במרכז הקנבס
        val playW = unit * PLAY_WIDTH
        val playH = playW * PLAY_SPRITE_RATIO
        SpriteButton(
            sprite = R.drawable.ui_btn_play,
            contentDescription = "Play",
            onClick = onStart,
            width = playW,
            height = playH,
            modifier = Modifier.offset(
                x = uiLeft + unit * PLAY_CENTER_X - maxOf(playW, 48.dp) / 2,
                y = unit * PLAY_CENTER_Y - maxOf(playH, 48.dp) / 2
            )
        )

        // ארבעת הכפתורים: שורה אחת ממורכזת מתחת ל-PLAY. אותו גודל ואותו עיצוב, בלי תוויות
        val iconW = unit * ICON_WIDTH
        val iconH = unit * ICON_HEIGHT
        val rowW = iconW * 4 + unit * ICON_GAP * 3
        val items = listOf(
            Triple(R.drawable.ui_btn_multiplayer, "Multiplayer", onMultiplayer),
            Triple(R.drawable.ui_btn_armory, "Armory", onArmory),
            Triple(R.drawable.ui_btn_settings, "Settings", onSettings),
            Triple(R.drawable.ui_btn_stats, "Stats", onStats)
        )
        items.forEachIndexed { i, (sprite, label, action) ->
            SpriteButton(
                sprite = sprite,
                contentDescription = label,
                onClick = action,
                width = iconW,
                height = iconH,
                modifier = Modifier.offset(
                    x = uiLeft + unit * PLAY_CENTER_X - rowW / 2 + (iconW + unit * ICON_GAP) * i - (maxOf(iconW, 48.dp) - iconW) / 2,
                    y = unit * ROW_CENTER_Y - maxOf(iconH, 48.dp) / 2
                )
            )
        }
    }
}

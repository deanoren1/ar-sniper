package com.arsniper.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * כפתורי התפריט הראשי: ציור מוכן (webp שקוף) עם מצבי לחיצה והשבתה באותו סגנון.
 * לחיצה: הקטנה קלה והכהיה. מושבת: בלי צבע ושקוף חלקית. שטח המגע לפחות 48dp גם כשהציור קטן.
 */
@Composable
fun SpriteButton(
    @DrawableRes sprite: Int,
    contentDescription: String,
    onClick: () -> Unit,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.94f else 1f, label = "spriteScale")
    val filter = when {
        !enabled -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        pressed -> ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            0.8f, 0f, 0f, 0f, 0f,
            0f, 0.8f, 0f, 0f, 0f,
            0f, 0f, 0.8f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )))
        else -> null
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(maxOf(width, 48.dp), maxOf(height, 48.dp))
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    ) {
        Image(
            painter = painterResource(sprite),
            contentDescription = contentDescription,
            contentScale = ContentScale.FillBounds,
            colorFilter = filter,
            modifier = Modifier.size(width, height).scale(scale).alpha(if (enabled) 1f else 0.55f)
        )
    }
}

/**
 * פריט מטבע/יהלום לפי הרפרנס: אייקון בולט ומספר לבן עבה עם קו מתאר כחול כהה, בלי פס רקע.
 * unit = גודל "פיקסל קנבס" (2560 רוחב) ב-dp.
 */
/** גודל אייקון המטבע/היהלום בכל המשחק */
val CURRENCY_ICON = 23.8.dp // 28 פחות 15% (Dean, 31 בדצמבר)

/** מטבעות ויהלומים (ו-+ ירוק אם יש לאן) בגודל האחיד, לכל המסכים ולמשחק */
@Composable
fun CurrencyRow(coins: Int, diamonds: Int, modifier: Modifier = Modifier, onShop: (() -> Unit)? = null, aiTickets: Int? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        CurrencyItem(com.arsniper.R.drawable.ui_icon_coin, coins, "Coins", 0.dp)
        CurrencyItem(com.arsniper.R.drawable.ui_icon_gem, diamonds, "Gems", 0.dp)
        // כרטיסי AI: רק במסכים שקשורים ל-AI (כמו בחנות), באותו מבנה כמו המטבעות והיהלומים
        if (aiTickets != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(CURRENCY_ICON + 6.dp)) {
                Image(painter = painterResource(com.arsniper.R.drawable.jw_icon_ticket), contentDescription = "AI tickets", modifier = Modifier.size(CURRENCY_ICON * (196f / 139f), CURRENCY_ICON))
                Spacer(Modifier.width(CURRENCY_ICON * 0.08f))
                OutlinedText(
                    String.format(java.util.Locale.US, "%,d", aiTickets),
                    fontSize = (CURRENCY_ICON.value * 0.66f).sp, color = Color.White,
                    outline = Color(0xFF0B1B52), outlineWidth = 6.8f
                )
            }
        }
        if (onShop != null) AddCurrencyButton(onClick = onShop, unit = 0.dp)
    }
}

@Composable
fun CurrencyItem(
    @DrawableRes icon: Int,
    value: Int,
    label: String,
    unit: Dp,
    modifier: Modifier = Modifier
) {
    // אותו גודל בכל המסכים ובמשחק (לא תלוי בגודל המסך), קטן מספיק כדי לא לעלות על הכותרות
    val iconSize = CURRENCY_ICON
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.height(iconSize + 6.dp)) {
        Image(painter = painterResource(icon), contentDescription = label, modifier = Modifier.size(iconSize))
        Spacer(Modifier.width(iconSize * 0.08f))
        OutlinedText(
            String.format(java.util.Locale.US, "%,d", value),
            fontSize = (iconSize.value * 0.66f).sp,
            color = Color.White,
            outline = Color(0xFF0B1B52),
            outlineWidth = 6.8f
        )
    }
}

/** כפתור + ירוק גדול שפותח את החנות */
@Composable
fun AddCurrencyButton(onClick: () -> Unit, unit: Dp, modifier: Modifier = Modifier) {
    val size = CURRENCY_ICON + 3.4.dp
    SpriteButton(
        sprite = com.arsniper.R.drawable.ui_btn_plus_green,
        contentDescription = "Add coins or gems",
        onClick = onClick,
        width = size,
        height = size * 118f / 120f,
        modifier = modifier
    )
}

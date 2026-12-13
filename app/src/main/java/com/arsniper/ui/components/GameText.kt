package com.arsniper.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.GameType

/**
 * טקסט בסגנון קריקטורה: משקל כבד, ואופציונלית קו מתאר כהה עבה סביב האותיות וצל קל.
 * outline = null: בלי מתאר (למשל טקסט כהה על כפתור צהוב).
 */
@Composable
fun OutlinedText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    color: Color = Color.White,
    outline: Color? = GameColors.Outline,
    outlineWidth: Float = 6f,
    letterSpacing: TextUnit = 0.sp,
    textAlign: TextAlign? = null,
    /** 1 = always one line, never wraps (text that must fit a measured width) */
    maxLines: Int = Int.MAX_VALUE,
    /** tight line box (no font padding, 1.15em line): for text inside fixed-height rows, so descenders are not clipped */
    tight: Boolean = false,
    /** a gradient fill instead of [color] (e.g. the yellow-to-orange shop titles) */
    brush: androidx.compose.ui.graphics.Brush? = null,
    /** a soft glow around the letters (e.g. the shop titles) */
    glow: Color? = null
) {
    val base = if (tight) LocalTextStyle.current.merge(TextStyle(
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeight = 1.15.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
    )) else LocalTextStyle.current
    val wrap = maxLines != 1
    // only the opt-in modes draw past their box; every other caller keeps the default clipping
    val ovf = if (tight || maxLines == 1) TextOverflow.Visible else TextOverflow.Clip
    Box(modifier = modifier) {
        if (outline != null) {
            Text(
                text = text,
                fontSize = fontSize,
                fontFamily = com.arsniper.ui.theme.LocalGameFont.current,
                fontWeight = GameType.Heavy,
                letterSpacing = letterSpacing,
                textAlign = textAlign,
                maxLines = maxLines, softWrap = wrap, overflow = ovf,
                style = base.merge(TextStyle(
                    color = outline,
                    drawStyle = Stroke(width = outlineWidth, join = StrokeJoin.Round),
                    shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 4f), 4f)
                ))
            )
        }
        Text(
            text = text,
            fontSize = fontSize,
            fontFamily = com.arsniper.ui.theme.LocalGameFont.current,
            fontWeight = GameType.Heavy,
            letterSpacing = letterSpacing,
            textAlign = textAlign,
            maxLines = maxLines, softWrap = wrap, overflow = ovf,
            style = (if (brush != null) base.merge(TextStyle(brush = brush)) else base)
                .let { if (glow != null) it.merge(TextStyle(shadow = Shadow(glow, Offset.Zero, fontSize.value * 0.9f))) else it },
            color = if (brush != null) Color.Unspecified else color
        )
    }
}


/** כותרת מסך: מילוי מדורג (צהוב בהיר למעלה, כתום למטה), מתאר כהה עבה וזוהר זהוב מתחת */
@Composable
fun GradientTitle(text: String, modifier: Modifier = Modifier, fontSize: TextUnit = 40.sp, letterSpacing: TextUnit = 1.sp) {
    Box(modifier = modifier) {
        // זוהר רך מאחור
        Text(
            text = text, fontSize = fontSize, fontFamily = com.arsniper.ui.theme.LocalGameFont.current, fontWeight = GameType.Heavy, letterSpacing = letterSpacing,
            style = LocalTextStyle.current.merge(TextStyle(
                color = Color(0xFFFFB300),
                shadow = Shadow(Color(0xFFFFA000).copy(alpha = 0.85f), Offset(0f, 6f), 28f)
            ))
        )
        // מתאר כהה
        Text(
            text = text, fontSize = fontSize, fontFamily = com.arsniper.ui.theme.LocalGameFont.current, fontWeight = GameType.Heavy, letterSpacing = letterSpacing,
            style = LocalTextStyle.current.merge(TextStyle(
                color = Color(0xFF3A1A00),
                drawStyle = Stroke(width = 9f, join = StrokeJoin.Round),
                shadow = Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 6f), 5f)
            ))
        )
        // מילוי מדורג
        Text(
            text = text, fontSize = fontSize, fontFamily = com.arsniper.ui.theme.LocalGameFont.current, fontWeight = GameType.Heavy, letterSpacing = letterSpacing,
            style = LocalTextStyle.current.merge(TextStyle(
                brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0xFFFFF3A0), Color(0xFFFFD21F), Color(0xFFFF9A00))
                )
            ))
        )
    }
}

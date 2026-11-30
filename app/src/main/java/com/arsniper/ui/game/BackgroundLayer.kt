package com.arsniper.ui.game

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

/**
 * תמונת הארנה. התמונה תמיד ממלאת את כל הגובה (כמו WorldMapper), כדי שלא ייחתכו שמיים, גגות וחלונות.
 * תמונה צרה מהמסך: במרכז, ובצדדים אותה תמונה מוגדלת, מטושטשת ומוחשכת, עם מעבר רך בין השתיים.
 * תמונה רחבה מהמסך (פנורמה): נחתכת בצדדים כמו קודם.
 */
@Composable
fun BackgroundLayer(
    photo: ImageBitmap?,
    modifier: Modifier = Modifier,
    colorFilter: androidx.compose.ui.graphics.ColorFilter? = null
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0F14))
    ) {
        if (photo == null) return@BoxWithConstraints
        val screenAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 2f
        val photoAspect = photo.width.toFloat() / photo.height.coerceAtLeast(1)
        if (photoAspect >= screenAspect - 0.01f) {
            Image(
                bitmap = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
            return@BoxWithConstraints
        }
        // הצדדים: אותה תמונה ממלאת את כל המסך, מטושטשת ומוחשכת
        Image(
            bitmap = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = colorFilter,
            modifier = Modifier
                .fillMaxSize()
                .blur(28.dp)
                .drawWithContent {
                    drawContent()
                    drawRect(Color.Black.copy(alpha = SIDE_DARKEN))
                }
        )
        // התמונה עצמה, כל הגובה, במרכז. הקצוות שלה נמוגים לתוך הרקע (בלי קו חד)
        val photoWidth = maxHeight * photoAspect
        Image(
            bitmap = photo,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            colorFilter = colorFilter,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .width(photoWidth)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val fade = EDGE_FADE
                    drawRect(
                        brush = Brush.horizontalGradient(
                            0f to Color.Transparent,
                            fade to Color.Black,
                            1f - fade to Color.Black,
                            1f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                }
        )
    }
}

/** כמה מחשיכים את הצדדים המטושטשים, כדי שהעין תישאר על הארנה */
private const val SIDE_DARKEN = 0.35f

/** רוחב המעבר הרך בקצוות התמונה (חלק מרוחב התמונה) */
private const val EDGE_FADE = 0.025f

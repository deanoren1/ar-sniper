package com.arsniper.ui.review

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.arsniper.R
import com.arsniper.ui.components.BrushSizeIcon
import com.arsniper.ui.components.BrushToolIcon
import com.arsniper.ui.components.EraserToolIcon
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameSpinner
import com.arsniper.ui.components.PhotoMessage
import com.arsniper.ui.components.PhotoOverlay
import com.arsniper.ui.components.PhotoTool
import com.arsniper.ui.components.PhotoTools
import com.arsniper.ui.components.PopButton
import com.arsniper.ui.components.PopColor
import com.arsniper.ui.components.ScanSweep
import com.arsniper.ui.components.ToolArt
import com.arsniper.ui.components.UndoToolIcon

/** what the check screen shows over the photo; all the work is in [ReviewScreen] */
class ReviewUi(
    val title: String,
    val sub: String? = null,
    val scanning: Boolean = false,
    val busy: Boolean = false,
    val brush: Boolean = false,
    val erase: Boolean = false,
    val brushSize: Int = 1,
    val canRetake: Boolean = true,
    val canBrush: Boolean = true,
    val canUndo: Boolean = false,
    val canOk: Boolean = true
)

@Composable
fun ReviewOverlay(
    ui: ReviewUi, onRetake: () -> Unit, onBrush: () -> Unit, onUndo: () -> Unit, onErase: () -> Unit, onSize: () -> Unit, onOk: () -> Unit
) {
    if (ui.scanning) ScanSweep()
    PhotoOverlay { m ->
        val u = m.u
        PhotoMessage(m, ui.title, ui.sub, Modifier.align(Alignment.TopCenter).padding(top = u * 40f))
        if (ui.scanning || ui.busy) GameSpinner(m, Modifier.align(Alignment.Center), size = 200f)
        PhotoTools(m, Modifier.align(Alignment.BottomStart).padding(start = u * 48f, bottom = u * 46f).pointerInput(Unit) { detectTapGestures { } }) {
            PhotoTool(m, "RETAKE", enabled = ui.canRetake, onClick = onRetake) { ToolArt(R.drawable.hi_camera, it) }
            PhotoTool(m, "BRUSH", selected = ui.brush, enabled = ui.canBrush, onClick = onBrush) { BrushToolIcon(it) }
            if (ui.brush && ui.canBrush) {
                PhotoTool(m, "ERASER", selected = ui.erase, onClick = onErase) { EraserToolIcon(it) }
                PhotoTool(m, "SIZE", onClick = onSize) { BrushSizeIcon(it, ui.brushSize) }
            }
            PhotoTool(m, "UNDO", enabled = ui.canUndo, onClick = onUndo) { UndoToolIcon(it) }
        }
        PopButton(
            m, "OK", PopColor.Green, Modifier.align(Alignment.BottomEnd).padding(end = u * 52f, bottom = u * 54f).width(u * 330f),
            height = 136f, icon = GameIcon.Check, enabled = ui.canOk, onClick = onOk
        )
    }
}

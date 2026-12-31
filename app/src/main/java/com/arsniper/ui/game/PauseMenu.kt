package com.arsniper.ui.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.GameIcon
import com.arsniper.ui.components.GameToggle
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.Crest
import com.arsniper.ui.components.CrestPopup
import com.arsniper.ui.components.PopButton
import com.arsniper.ui.components.PopColor
import com.arsniper.ui.components.PopupLayer
import com.arsniper.ui.components.SystemCard
import com.arsniper.ui.shop.ShopMetrics
import com.arsniper.ui.shop.tsp
import androidx.compose.foundation.layout.height

/**
 * תפריט השהיה: המשחק עומד מאחורי. המשך, התחלה מחדש, הגדרות (צליל ורטט) ויציאה לתפריט הראשי.
 * אין כאן לוגיקת משחק: הפעולות מגיעות כפונקציות.
 */
@Composable
fun PauseMenu(
    onResume: () -> Unit,
    /** null = no restart (VERSUS) */
    onRestart: (() -> Unit)?,
    onMainMenu: () -> Unit,
    modifier: Modifier = Modifier,
    /** null = אין ג'ירו לבחירה כאן (פנורמה, שם הוא תמיד פועל) */
    onRecenter: (() -> Unit)? = null
) {
    var showSettings by remember { mutableStateOf(false) }
    // "restart" / "menu" כשמחכים לאישור, אחרת null
    var confirm by remember { mutableStateOf<String?>(null) }
    PlayerProfile.revision.hashCode()
    val title = if (confirm != null) "SURE?" else if (showSettings) "SETTINGS" else if (onRestart == null) "MENU" else "PAUSED"
    PopupLayer(modifier) { m ->
        val wide = Modifier.fillMaxWidth()
        CrestPopup(m, Crest.Pause, title, width = if (confirm != null || showSettings) 760f else 640f, crestW = 500f, gap = 18f) {
            if (confirm != null) {
                OutlinedText(
                    if (confirm == "restart") "Restart this battle? Your progress in it will be lost."
                    else if (onRestart == null) "Leave the match? The others go on without you."
                    else "Leave to the main menu? Your progress in this battle will be lost.",
                    fontSize = (m.u * 40f).tsp(), textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(m.u * 20f)) {
                    PopButton(m, "CANCEL", PopColor.Blue, Modifier.weight(1f)) { confirm = null }
                    PopButton(m, "YES", PopColor.Red, Modifier.weight(1f)) { val c = confirm; confirm = null; if (c == "restart") onRestart?.invoke() else onMainMenu() }
                }
            } else if (showSettings) {
                ToggleRow(m, "SOUND", PlayerProfile.soundOn) { PlayerProfile.soundOn = it }
                ToggleRow(m, "VIBRATION", PlayerProfile.vibrationOn) { PlayerProfile.vibrationOn = it }
                if (onRecenter != null) {
                    ToggleRow(m, "GYRO AIM", PlayerProfile.gyroAim) { PlayerProfile.gyroAim = it }
                    if (PlayerProfile.gyroAim) com.arsniper.ui.menu.GyroSensitivityRow()
                }
                PopButton(m, "BACK", PopColor.Blue, wide, icon = GameIcon.Back) { showSettings = false }
            } else {
                val h = if (onRecenter != null && PlayerProfile.gyroAim) 96f else 108f
                PopButton(m, "RESUME", PopColor.Green, wide, h, GameIcon.Play, onClick = onResume)
                if (onRestart != null) PopButton(m, "RESTART", PopColor.Blue, wide, h, GameIcon.Restart) { confirm = "restart" }
                if (onRecenter != null && PlayerProfile.gyroAim) PopButton(m, "RE-CENTER AIM", PopColor.Blue, wide, h, onClick = onRecenter)
                PopButton(m, "SETTINGS", PopColor.Blue, wide, h, GameIcon.Gear) { showSettings = true }
                PopButton(m, if (onRestart == null) "LEAVE MATCH" else "MAIN MENU", PopColor.Red, wide, h, GameIcon.Home) { confirm = "menu" }
            }
        }
    }
}

@Composable
private fun ToggleRow(m: ShopMetrics, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SystemCard(m, Modifier.fillMaxWidth().height(m.u * 100f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = m.u * 26f)) {
            OutlinedText(label, fontSize = (m.u * 42f).tsp(), maxLines = 1, tight = true, modifier = Modifier.weight(1f))
            GameToggle(checked = checked, onChange = { onChange(it); com.arsniper.audio.UiSound.click() })
        }
    }
}

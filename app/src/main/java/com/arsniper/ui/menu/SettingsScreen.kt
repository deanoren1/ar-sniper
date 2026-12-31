package com.arsniper.ui.menu

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.arsniper.ui.shop.tsp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arsniper.data.PlayerProfile
import com.arsniper.ui.components.GameButton
import com.arsniper.ui.components.GameToggle
import com.arsniper.ui.theme.GameButtonStyle
import com.arsniper.ui.components.NavyPanel
import com.arsniper.ui.components.OutlinedText
import com.arsniper.ui.components.ScreenHeader
import com.arsniper.ui.theme.GameColors
import com.arsniper.ui.theme.ResponsiveBox

/** הגדרות: צלילים ורטט. נשמרות בפרופיל ופועלות מיד */
@Composable
fun SettingsScreen(onBack: () -> Unit, onArtLab: () -> Unit, onScanLab: () -> Unit, onSceneDebug: () -> Unit, onCoop: () -> Unit = {}, onStageLab: () -> Unit = {}, modifier: Modifier = Modifier) {
    PlayerProfile.revision.hashCode()
    val context = androidx.compose.ui.platform.LocalContext.current
    com.arsniper.ui.components.SystemScreen(
        "SETTINGS", PlayerProfile.coins, PlayerProfile.diamonds, onBack, modifier,
        icon = com.arsniper.R.drawable.hi_gear, art = com.arsniper.R.drawable.hub_soft_bg
    ) { m ->
        val u = m.u
        Row(horizontalArrangement = Arrangement.spacedBy(u * 26f), modifier = Modifier.fillMaxSize().padding(horizontal = u * 20f)) {
            // the player's settings
            com.arsniper.ui.components.SystemPanel(m, Modifier.weight(1.1f).fillMaxHeight()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(u * 16f),
                    modifier = Modifier.fillMaxSize().padding(u * 26f).clip(RoundedCornerShape(u * 30f)).verticalScroll(rememberScrollState())
                ) {
                    SettingRow(m, "MUSIC", PlayerProfile.musicOn) { PlayerProfile.musicOn = it; com.arsniper.audio.Music.setEnabled(context, it) }
                    SettingRow(m, "SOUND EFFECTS", PlayerProfile.soundOn) { PlayerProfile.soundOn = it }
                    SettingRow(m, "VIBRATION", PlayerProfile.vibrationOn) { PlayerProfile.vibrationOn = it }
                    SettingRow(m, "GYRO AIMING", PlayerProfile.gyroAim) { PlayerProfile.gyroAim = it }
                    if (PlayerProfile.gyroAim) com.arsniper.ui.components.SystemCard(m, Modifier.fillMaxWidth()) { Box(Modifier.padding(horizontal = u * 26f, vertical = u * 14f)) { GyroSensitivityRow() } }
                    OutlinedText(
                        "Turn the phone to aim in the normal arena. The joystick still works. Panorama arenas always use the gyro.",
                        fontSize = (u * 30f).tsp(), color = com.arsniper.ui.components.Ds.Muted, outline = null, tight = true
                    )
                }
            }
            // tests and creator tools
            com.arsniper.ui.components.SystemPanel(m, Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(u * 16f),
                    modifier = Modifier.fillMaxSize().padding(u * 26f).clip(RoundedCornerShape(u * 30f)).verticalScroll(rememberScrollState())
                ) {
                    OutlinedText("CREATOR TOOLS", fontSize = (u * 40f).tsp(), color = com.arsniper.ui.components.Ds.Gold, maxLines = 1, tight = true)
                    SettingRow(m, "UNLOCK ALL WORLDS", PlayerProfile.openAllWorlds) { PlayerProfile.openAllWorlds = it }
                    SettingRow(m, "FPS METER", PlayerProfile.fpsMeter) { PlayerProfile.fpsMeter = it }
                        OwnerKeyField()
                        GameButton(
                            text = "SCENE ANALYSIS (DEBUG)",
                            onClick = onSceneDebug,
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        GameButton(
                            text = "SCAN LAB (TEST)",
                            onClick = onScanLab,
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        // כרטיסי AI לבדיקות: ממלא ל-10
                        GameButton(
                            text = "REFILL AI TICKETS (${PlayerProfile.aiTickets} → 10)",
                            onClick = { if (PlayerProfile.aiTickets < 10) PlayerProfile.addTickets(10 - PlayerProfile.aiTickets) },
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        var confirmReset by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        GameButton(
                            text = "RESET COINS & GEMS (TEST)",
                            onClick = { confirmReset = true },
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        // כלי יוצר: מעבדת שלבים, לשחק בכל תמונות הבדיקה ולסמן את הטובות
                        GameButton(
                            text = "STAGE LAB (CREATOR)",
                            onClick = onStageLab,
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        // כלי יוצר: העולמות מההתחלה, כמו שחקן חדש
                        var confirmWorlds by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        GameButton(
                            text = "RESET WORLDS - NEW PLAYER (CREATOR)",
                            onClick = { confirmWorlds = true },
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (confirmWorlds) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { confirmWorlds = false },
                                title = { androidx.compose.material3.Text("Start the worlds over?") },
                                text = { androidx.compose.material3.Text("All stars, stages and opened worlds go back to the start, like a new player. Coins, gems and weapons stay. This cannot be undone.") },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { PlayerProfile.resetWorldProgress(); confirmWorlds = false }) {
                                        androidx.compose.material3.Text("RESET")
                                    }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { confirmWorlds = false }) {
                                        androidx.compose.material3.Text("CANCEL")
                                    }
                                }
                            )
                        }
                        // כלי יוצר: כל הנשקים לרמה הבסיסית, לבדיקת ההתקדמות
                        var confirmWeapons by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        GameButton(
                            text = "RESET WEAPON LEVELS (CREATOR)",
                            onClick = { confirmWeapons = true },
                            style = GameButtonStyle.Secondary,
                            height = 44.dp,
                            fontSize = 16.sp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (confirmWeapons) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { confirmWeapons = false },
                                title = { androidx.compose.material3.Text("Reset all weapon levels?") },
                                text = { androidx.compose.material3.Text("Every weapon and ability goes back to Lv.1. Weapons you bought stay yours. This cannot be undone.") },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { PlayerProfile.resetWeaponLevels(); confirmWeapons = false }) {
                                        androidx.compose.material3.Text("RESET")
                                    }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { confirmWeapons = false }) {
                                        androidx.compose.material3.Text("CANCEL")
                                    }
                                }
                            )
                        }
                        if (confirmReset) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { confirmReset = false },
                                title = { androidx.compose.material3.Text("Reset coins and gems?") },
                                text = { androidx.compose.material3.Text("Your coins (${PlayerProfile.coins}) and gems (${PlayerProfile.diamonds}) will be set to 0. Weapons and upgrades you already bought stay. This cannot be undone.") },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = { PlayerProfile.resetCurrency(); confirmReset = false }) {
                                        androidx.compose.material3.Text("RESET")
                                    }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { confirmReset = false }) {
                                        androidx.compose.material3.Text("CANCEL")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
}

@Composable
private fun SettingRow(m: com.arsniper.ui.shop.ShopMetrics, label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    com.arsniper.ui.components.SystemCard(m, Modifier.fillMaxWidth().height(m.u * 104f)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize().padding(horizontal = m.u * 28f)) {
            OutlinedText(label, fontSize = (m.u * 40f).tsp(), maxLines = 1, tight = true, modifier = Modifier.weight(1f))
            Toggle(m, checked) { onChange(!checked) }
        }
    }
}

/** רגישות הג'ירו: שלוש רמות */
@Composable
internal fun GyroSensitivityRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedText("SENSITIVITY", fontSize = 16.sp, outline = null, modifier = Modifier.weight(1f))
        listOf("LOW", "MID", "HIGH").forEachIndexed { i, label ->
            GameButton(
                text = label,
                onClick = { PlayerProfile.gyroSensitivity = i },
                style = if (PlayerProfile.gyroSensitivity == i) GameButtonStyle.Success else GameButtonStyle.Secondary,
                height = 34.dp,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun SoundTest() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = androidx.compose.runtime.remember { com.arsniper.audio.SoundPlayer(context) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { player.release() } }
    val items = listOf(
        "BLASTER" to com.arsniper.audio.Sfx.Blaster, "MINIGUN" to com.arsniper.audio.Sfx.Minigun,
        "SNIPER" to com.arsniper.audio.Sfx.SniperShot, "ROCKET" to com.arsniper.audio.Sfx.Rocket,
        "TESLA" to com.arsniper.audio.Sfx.Tesla, "ICE" to com.arsniper.audio.Sfx.Ice,
        "GROWL" to com.arsniper.audio.Sfx.MonsterGrowl, "SPAWN" to com.arsniper.audio.Sfx.MonsterSpawn,
        "SCUTTLE" to com.arsniper.audio.Sfx.MonsterScuttle, "CHITTER" to com.arsniper.audio.Sfx.MonsterChitter,
        "DRAGON ROAR" to com.arsniper.audio.Sfx.DragonRoar, "BOSS ENTRANCE" to com.arsniper.audio.Sfx.BossEntrance,
        "WAVE START" to com.arsniper.audio.Sfx.WaveStartNew, "BOSS WINDUP" to com.arsniper.audio.Sfx.BossWindup,
        "MONSTER HIT" to com.arsniper.audio.Sfx.HitCartoon, "MONSTER POP" to com.arsniper.audio.Sfx.DefeatPop,
        "EXPLOSION" to com.arsniper.audio.Sfx.ExplosionArcade, "FREEZE" to com.arsniper.audio.Sfx.Freeze,
        "COIN" to com.arsniper.audio.Sfx.CoinPickup, "GEM" to com.arsniper.audio.Sfx.GemPickup,
        "COMBO UP" to com.arsniper.audio.Sfx.ComboUp, "BOSS HIT" to com.arsniper.audio.Sfx.BossHit,
        "CLICK" to com.arsniper.audio.Sfx.UiClick, "WEAPON SELECT" to com.arsniper.audio.Sfx.WeaponSelect,
        "RELOAD" to com.arsniper.audio.Sfx.ReloadNew, "UPGRADE" to com.arsniper.audio.Sfx.UpgradeOk,
        "CHEST" to com.arsniper.audio.Sfx.ChestOpen, "VICTORY" to com.arsniper.audio.Sfx.Victory,
        "DEFEAT" to com.arsniper.audio.Sfx.Defeat, "COUNTDOWN" to com.arsniper.audio.Sfx.CountTick,
        "PAUSE/RESUME" to com.arsniper.audio.Sfx.PauseResume
    ) + com.arsniper.audio.Sfx.foeSounds.map { it.name.removePrefix("Foe").replace(Regex("(?<=[a-z])(?=[A-Z])"), " ").uppercase() to it }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedText("SOUND TEST", fontSize = 18.sp, outline = null)
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (name, sfx) ->
                    GameButton(
                        text = name,
                        onClick = { player.play(sfx) },
                        style = GameButtonStyle.Secondary,
                        height = 38.dp,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** שדה נסתר למפתח הבעלים: לחיצה ארוכה על הכותרת "AI ACCESS" פותחת אותו. המפתח נשמר במכשיר בלבד */
@Composable
private fun OwnerKeyField() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var text by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    var saved by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.arsniper.ml.OwnerKey.get(context).isNotEmpty()) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedText(
            if (saved) "AI ACCESS: UNLIMITED" else "AI ACCESS",
            fontSize = 12.sp, color = if (saved) GameColors.Green else GameColors.Ice, outline = null,
            modifier = Modifier.androidx_combinedClickable { open = !open }
        )
        if (open) {
            androidx.compose.material3.OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { androidx.compose.material3.Text("Owner key") },
                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameButton(text = "SAVE", onClick = {
                    com.arsniper.ml.OwnerKey.set(context, text); saved = text.trim().isNotEmpty(); text = ""; open = false
                }, style = GameButtonStyle.Success, height = 36.dp, fontSize = 14.sp)
                GameButton(text = "CLEAR", onClick = {
                    com.arsniper.ml.OwnerKey.set(context, ""); saved = false; text = ""
                }, style = GameButtonStyle.Secondary, height = 36.dp, fontSize = 14.sp)
            }
        }
    }
}

private fun Modifier.androidx_combinedClickable(onClick: () -> Unit): Modifier =
    this.clickable(onClick = onClick)

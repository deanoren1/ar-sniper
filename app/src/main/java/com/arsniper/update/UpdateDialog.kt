package com.arsniper.update

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** בודק פעם אחת בפתיחת האפליקציה; אם יש גרסה חדשה מציג חלון עדכון */
@Composable
fun UpdateDialog() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<AppUpdater.Info?>(null) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var error by remember { mutableStateOf<String?>(null) }
    var dismissed by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { info = AppUpdater.check(context) }

    val update = info ?: return
    if (dismissed) return
    val downloading = progress >= 0f

    val confirm = confirm@{
                    if (!AppUpdater.canInstall(context)) {
                        error = "Allow \"Install unknown apps\" for SnapBoo, then tap UPDATE again"
                        AppUpdater.openInstallPermission(context)
                        return@confirm
                    }
                    error = null
                    progress = 0f
                    scope.launch {
                        try {
                            val apk = AppUpdater.download(context, update) { p -> progress = p }
                            AppUpdater.install(context, apk)
                        } catch (t: Throwable) {
                            error = "Update failed: ${t.message ?: t.javaClass.simpleName}"
                        }
                        progress = -1f
                    }
    }
    com.arsniper.ui.components.GameDialog(
        "UPDATE AVAILABLE", "Build ${update.versionCode}" + (if (update.size > 0) "  ·  ${update.size / 1_000_000} MB" else "") + (if (update.notes.isNotBlank()) "\n" + update.notes.take(300) else ""),
        "UPDATE", { confirm() }, com.arsniper.R.drawable.hi_update, dismiss = "LATER", onDismiss = { dismissed = true }, cancelable = !downloading, enabled = !downloading
    ) { m ->
        if (downloading) com.arsniper.ui.components.MiniBar(m, progress, "${(progress * 100).toInt()}%", m.u * 60f, Modifier.fillMaxWidth())
        error?.let { com.arsniper.ui.components.OutlinedText(it, fontSize = 13.sp, color = androidx.compose.ui.graphics.Color(0xFFFF9A8E), outline = null) }
    }
}

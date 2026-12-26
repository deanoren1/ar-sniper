package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.arsniper.R
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle
import kotlinx.coroutines.delay

/** עוצמת הרקע במשחק: שומעים אותו כששקט, והיריות מעליו */
private const val VOLUME = 0.55f
private const val FADE_STEPS = 24
private const val FADE_STEP_MS = 40L

/** רעש הרקע של כל עולם (רוח בטונדרה, ציפורים ביער...) */
private fun ambienceOf(style: ArenaStyle): Int = when (style) {
    ArenaStyle.Classic, ArenaStyle.Sky -> R.raw.amb_classic
    ArenaStyle.Tundra -> R.raw.amb_tundra
    ArenaStyle.Jungle -> R.raw.amb_jungle
    ArenaStyle.Military -> R.raw.amb_military
    ArenaStyle.Ruins -> R.raw.amb_ruins
    ArenaStyle.Market -> R.raw.amb_market
    ArenaStyle.Cyber -> R.raw.amb_cyber
    ArenaStyle.Forest -> R.raw.amb_forest
    ArenaStyle.Industrial -> R.raw.amb_industrial
    ArenaStyle.Underwater -> R.raw.amb_underwater
    ArenaStyle.Space -> R.raw.amb_space
    ArenaStyle.Candy -> R.raw.amb_candy
    ArenaStyle.Desert -> R.raw.amb_desert
    ArenaStyle.Haunted -> R.raw.amb_haunted
    ArenaStyle.Crystal -> R.raw.amb_crystal
    ArenaStyle.Pirate -> R.raw.amb_pirate
    ArenaStyle.Cloud -> R.raw.amb_cloud
    ArenaStyle.Volcano -> R.raw.amb_volcano
    ArenaStyle.Toxic -> R.raw.amb_toxic
}

private fun open(context: Context, res: Int): MediaPlayer? = try {
    context.resources.openRawResourceFd(res).use { fd ->
        MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            isLooping = true
            setVolume(0f, 0f)
            prepare()
        }
    }
} catch (e: Exception) {
    Log.e("SnapSound", "ambience failed", e)
    null
}

/** מנגן את רעש הרקע של העולם כל עוד המסך פתוח. active=false (השהיה) או אפליקציה ברקע: נעצר */
@Composable
fun WorldAmbience(style: ArenaStyle, active: Boolean) {
    PlayerProfile.revision.hashCode()
    val context = LocalContext.current
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var foreground by remember { mutableStateOf(true) }
    val on = PlayerProfile.ambienceOn
    // נפתח רק כשהמתג דלוק, ומחוץ לחוט הראשי, כדי לא לעכב את פתיחת השלב
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) foreground = false
            if (event == Lifecycle.Event.ON_START) foreground = true
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(style, on) {
        var closed = false
        if (on) {
            Thread {
                val p = open(context, ambienceOf(style))
                val main = android.os.Handler(android.os.Looper.getMainLooper())
                main.post { if (closed) p?.release() else player = p }
            }.start()
        }
        onDispose {
            closed = true
            player?.let { runCatching { it.release() } }
            player = null
        }
    }
    val playing = active && foreground
    LaunchedEffect(player, playing) {
        val p = player ?: return@LaunchedEffect
        runCatching {
            if (playing) {
                p.start()
                if (com.arsniper.StageTest.on) Log.i("SnapSound", "ambience ${style.name} playing=${p.isPlaying} ${p.duration}ms")
                for (i in 1..FADE_STEPS) {
                    val v = VOLUME * i / FADE_STEPS
                    p.setVolume(v, v)
                    delay(FADE_STEP_MS)
                }
            } else if (p.isPlaying) {
                p.pause()
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
    }
}

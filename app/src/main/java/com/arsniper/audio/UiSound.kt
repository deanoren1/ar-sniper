package com.arsniper.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * The sounds of the menus (Dean's ElevenLabs set): a click for everything that can be pressed, and special ones for choosing a
 * weapon and for an upgrade. One listener at the root of the app ([menuClicks]) hears every press that some button took, so a new
 * button needs nothing. In a battle the listener is off; the popups there (PopButton) call [click] themselves, dialogs too.
 */
object UiSound {
    private var pool: SoundPool? = null
    private val ids = HashMap<Sfx, Int>()
    /** false in a battle: FIRE, the joystick and the abilities have their own sounds */
    @Volatile var menus = true
    private var last = 0L
    /** this press landed on an empty part of a screen that only blocks what is behind it */
    private var blank = false
    /** how many clicks were asked for (tests) */
    internal var clicks = 0

    fun init(context: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
        for (s in listOf(Sfx.UiClick, Sfx.WeaponSelect, Sfx.UpgradeOk)) ids[s] = p.load(context.applicationContext, s.res, 1)
        pool = p
    }

    /** a click, unless this same press already made a sound of its own */
    fun click() {
        clicks++
        if (android.os.SystemClock.uptimeMillis() - last > 120) play(Sfx.UiClick)
    }

    fun play(s: Sfx) {
        last = android.os.SystemClock.uptimeMillis()
        if (!com.arsniper.data.PlayerProfile.soundOn) return
        val v = if (s == Sfx.UiClick) 0.6f else s.volume
        pool?.play(ids[s] ?: return, v, v, 1, 0, 1f)
    }

    /** a tap (not a scroll) that a button under it consumed */
    fun Modifier.menuClicks(): Modifier = pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var moved = false
            blank = false
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                if (!c.pressed) { if (menus && !moved && !blank && c.isConsumed) click(); break }
            }
        }
    }

    /** blocks presses from reaching what is behind, silently (instead of an empty clickable) */
    fun Modifier.blockTaps(): Modifier = pointerInput(Unit) {
        awaitEachGesture { awaitFirstDown().consume(); blank = true }
    }
}

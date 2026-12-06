package com.arsniper.ui.arena

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.arsniper.data.PlayerProfile
import com.arsniper.game.progress.ArenaStyle

/**
 * דיבאג בלבד: מסך העולם (CREATE / OFFICIAL / RANDOM / MY WORLDS) לצילום באמולטור.
 * am start -n com.arsniper/com.arsniper.ui.arena.ArenaModePreviewActivity --es style Underwater
 */
class ArenaModePreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerProfile.init(this)
        val style = runCatching { ArenaStyle.valueOf(intent.getStringExtra("style") ?: "Tundra") }.getOrDefault(ArenaStyle.Tundra)
        setContent {
            ArenaModeScreen(
                style = style, onBack = {}, onShop = {}, onUseLast = {}, onPlayWorld = { _, _, _ -> },
                onCamera = {}, onGalleryImported = {}
            )
        }
    }
}

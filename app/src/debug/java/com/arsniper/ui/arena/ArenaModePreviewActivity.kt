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
        if (intent.getStringExtra("gallery") != null) {
            // גלריית העולמות עם עולמות לדוגמה (תמונות הרקע של העולמות)
            val styles = listOf(ArenaStyle.Tundra, ArenaStyle.Tundra, ArenaStyle.Jungle, ArenaStyle.Cyber, ArenaStyle.Military, ArenaStyle.Candy, ArenaStyle.Tundra)
            val worlds = styles.mapIndexed { i, st ->
                val f = java.io.File(cacheDir, "pv_$i.jpg")
                if (!f.exists()) {
                    val id = resources.getIdentifier("wm_bg_%02d".format(com.arsniper.game.progress.Journey.indexOf(st) + 1), "drawable", packageName)
                    val bmp = android.graphics.BitmapFactory.decodeResource(resources, id)
                    f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }
                }
                SavedWorld(f, f, st, "pv$i")
            }
            setContent {
                MyWorldsGallery(
                    worlds = worlds.drop(1), photos = listOf(worlds[0].world), favorites = setOf("pv1", "pv3"), initialFilter = "all",
                    shareState = { if (it.key == "pv1") ShareState.Shared else ShareState.Share },
                    onBack = {}, onPlay = {}, onShare = {}, onDelete = {}, onToggleFavorite = {}
                )
            }
            return
        }
        setContent {
            ArenaModeScreen(
                style = style, onBack = {}, onShop = {}, onUseLast = {}, onPlayWorld = { _, _, _ -> },
                onCamera = {}, onGalleryImported = {}
            )
        }
    }
}

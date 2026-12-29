package com.arsniper.ui.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.arsniper.ads.ReviveAd
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** GAME OVER: יהלומים ופרסומת, רק פרסומת, בטעינה, בלי יהלומים, ובלי כלום */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w832dp-h384dp-land-450dpi")
class GameOverShots {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, cost: Int, gems: Int, ad: ReviveAd.State?) {
        rule.setContent {
            EndOverlay(
                won = false, stars = 0, score = 1240, wave = 4, diamondsGained = 0, totalCoins = 5321, reviveCost = cost, diamonds = gems,
                onRevive = {}, onRetry = {}, difficultyTitle = "NORMAL", adRevive = ad
            )
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun both() = shot("over_both", 3, 12, ReviveAd.State.Ready)
    @Test fun adOnly() = shot("over_ad", 0, 12, ReviveAd.State.Ready)
    @Test fun loading() = shot("over_loading", 3, 1, ReviveAd.State.Loading)
    @Test fun noAd() = shot("over_noad", 3, 12, ReviveAd.State.None)
    @Test fun gemsOnly() = shot("over_gems", 3, 12, null)
    @Test fun none() = shot("over_none", 0, 12, null)
}

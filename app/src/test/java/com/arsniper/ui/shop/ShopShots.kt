package com.arsniper.ui.shop

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.arsniper.data.PlayerProfile
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders SHOP and ARMORY at the landscape sizes of real phones (16:10 … 21:9, and a tablet),
 * so the responsive layout can be checked for clipping, overlaps and empty space on every one of them.
 * Run by .github/workflows/ui-shots.yml; the PNGs land in app/build/shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ShopShots {
    @get:Rule val rule = createComposeRule()

    private fun shot(name: String, content: @Composable () -> Unit) {
        PlayerProfile.init(RuntimeEnvironment.getApplication())
        // five and six digits: the number must not run under the +
        PlayerProfile.addCoins(113573)
        PlayerProfile.addDiamonds(23325)
        rule.setContent(content)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun armory_16x10() = shot("armory_16x10") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun shop_coins_16x10() = shot("shop_coins_16x10") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun shop_bundles_16x10() = shot("shop_bundles_16x10") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun armory_16x9() = shot("armory_16x9") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun shop_coins_16x9() = shot("shop_coins_16x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w640dp-h360dp-land-xhdpi")
    fun shop_bundles_16x9() = shot("shop_bundles_16x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w720dp-h360dp-land-xhdpi")
    fun armory_18x9() = shot("armory_18x9") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w720dp-h360dp-land-xhdpi")
    fun shop_coins_18x9() = shot("shop_coins_18x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w720dp-h360dp-land-xhdpi")
    fun shop_bundles_18x9() = shot("shop_bundles_18x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    fun armory_19_5x9() = shot("armory_19_5x9") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    fun shop_coins_19_5x9() = shot("shop_coins_19_5x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xhdpi")
    fun shop_bundles_19_5x9() = shot("shop_bundles_19_5x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun armory_20x9() = shot("armory_20x9") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun shop_coins_20x9() = shot("shop_coins_20x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun shop_bundles_20x9() = shot("shop_bundles_20x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun armory_21x9() = shot("armory_21x9") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun shop_coins_21x9() = shot("shop_coins_21x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w840dp-h360dp-land-xhdpi")
    fun shop_bundles_21x9() = shot("shop_bundles_21x9") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun armory_tablet() = shot("armory_tablet") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun shop_coins_tablet() = shot("shop_coins_tablet") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun shop_bundles_tablet() = shot("shop_bundles_tablet") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 3) }

    /** Galaxy A54 exactly: 2340 x 1080 px (780 x 360 dp at xxhdpi; the layout is proportional, so the dpi does not change it) */
    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun armory_a54() = shot("armory_a54") { ArmoryScreen(onBack = {}) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun shop_coins_a54() = shot("shop_coins_a54") { CurrencyShopScreen(onBack = {}, onArmory = {}, initialTab = 0) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun armory_heavy_a54() = shot("armory_heavy_a54") { ArmoryScreen(onBack = {}, initialTab = com.arsniper.game.progress.ArmoryTab.Heavy) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun armory_special_a54() = shot("armory_special_a54") { ArmoryScreen(onBack = {}, initialTab = com.arsniper.game.progress.ArmoryTab.Special) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun armory_skins_a54() = shot("armory_skins_a54") { ArmoryScreen(onBack = {}, initialTab = com.arsniper.game.progress.ArmoryTab.Skins) }

    @Test @Config(qualifiers = "w780dp-h360dp-land-xxhdpi")
    fun armory_abilities_a54() = shot("armory_abilities_a54") { ArmoryScreen(onBack = {}, initialTab = com.arsniper.game.progress.ArmoryTab.Abilities) }

    @Test @Config(qualifiers = "w640dp-h400dp-land-xhdpi")
    fun armory_abilities_16x10() = shot("armory_abilities_16x10") { ArmoryScreen(onBack = {}, initialTab = com.arsniper.game.progress.ArmoryTab.Abilities) }
}

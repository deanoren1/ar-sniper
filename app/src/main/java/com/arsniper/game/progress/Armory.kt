package com.arsniper.game.progress

/**
 * חנות הנשקים (ARMORY) והכלכלה שסוכמה עם דין (Economy V1):
 * 6 Guns, 6 Heavy, 6 Special, 6 Skins, 6 Abilities. שדרוג נשק באותו מסך, 5 רמות.
 * כל המחירים במטבעות, חוץ מסקינים (יהלומים). Kotlin טהור.
 *
 * עד שהנשקים התלת-ממדיים של דין מוכנים, כל נשק בחנות "יורה כמו" אחד מארבעת הנשקים שכבר במשחק (base),
 * עם מכפילי נזק/מחסנית/טעינה משלו, כך שכל קנייה משנה משהו אמיתי במשחק.
 */
enum class ArmoryTab(val title: String) { Guns("GUNS"), Heavy("HEAVY"), Special("SPECIAL"), Skins("SKINS"), Abilities("ABILITIES") }

enum class Rarity(val title: String) { Common("COMMON"), Rare("RARE"), Epic("EPIC"), Legendary("LEGENDARY") }

/** צבע הנשק והכפפות ביד. סגול = הנשק הסגול עצמו, השאר = הרובה הראשי בצבע אחר (WeaponTint) */
enum class HandLook { Orange, Purple, Blue, Red, Green, Yellow }

class ArmoryItem(
    val id: String,
    val tab: ArmoryTab,
    val title: String,
    val tagline: String,
    val coins: Int,
    val diamonds: Int = 0,
    val rarity: Rarity = Rarity.Common,
    /** איך הנשק יורה במשחק כרגע (אחד מהקיימים) */
    val base: WeaponId = WeaponId.Plasma,
    /** איזה נשק רואים ביד: לפי הצבע של התמונה בחנות, ולא לפי צורת הירי (null = הרובה הכתום) */
    val look: HandLook? = null,
    val damage: Float = 1f,
    val magazine: Float = 1f,
    val reload: Float = 1f,
    /** תצוגת הסטטיסטיקות בחנות (0..100) */
    val stats: IntArray = intArrayOf(50, 50, 50, 50)
)

object Armory {

    /** 30 רמות (Dean: הרבה יותר רמות, כל אחת מוסיפה נזק, ובעולמות מתקדמים בלי שדרוג לא מורידים מספיק חיים) */
    const val MAX_LEVEL = 30

    /** עלות השדרוג לרמה הבאה: 200 ועולה ב-13% לכל רמה (מעוגל ל-50). רמה 2 = 200, רמה 10 = 550, רמה 30 = 6,150 */
    fun upgradeCost(level: Int): Int =
        if (level < 1 || level >= MAX_LEVEL) 0
        else (Math.round(200f * Math.pow(1.13, (level - 1).toDouble()).toFloat() / 50f) * 50)

    /** כל רמה: נזק פי 1.11 (רמה 30 בערך פי 21, כמו החיים בסוף המסע), מחסנית +2%, טעינה -1.5% (עד 40% פחות) */
    fun levelDamage(level: Int): Float = Math.pow(1.11, (level - 1).coerceAtLeast(0).toDouble()).toFloat()
    fun levelMagazine(level: Int) = 1f + 0.02f * (level - 1)
    fun levelReload(level: Int) = (1f - 0.015f * (level - 1)).coerceAtLeast(0.6f)

    val items: List<ArmoryItem> = listOf(
        // GUNS: הכתום (Assault Rifle) ראשון וחינמי
        ArmoryItem("assault_rifle", ArmoryTab.Guns, "ASSAULT RIFLE", "Reliable all-rounder", 0, rarity = Rarity.Common, base = WeaponId.Plasma, stats = intArrayOf(55, 60, 55, 50)),
        ArmoryItem("smg", ArmoryTab.Guns, "SMG", "Hold to spray", 1500, rarity = Rarity.Common, base = WeaponId.Auto, look = HandLook.Purple, damage = 0.9f, magazine = 1.1f, stats = intArrayOf(40, 90, 40, 70)),
        ArmoryItem("shotgun", ArmoryTab.Guns, "SHOTGUN", "Wide close blast", 2500, rarity = Rarity.Rare, base = WeaponId.Spread, damage = 1.1f, stats = intArrayOf(80, 35, 30, 40)),
        ArmoryItem("frost_cannon", ArmoryTab.Guns, "FROST CANNON", "Heavy icy shot", 4000, rarity = Rarity.Rare, base = WeaponId.Plasma, look = HandLook.Blue, damage = 1.4f, magazine = 0.8f, stats = intArrayOf(75, 45, 60, 45)),
        ArmoryItem("pulse_rifle", ArmoryTab.Guns, "PULSE RIFLE", "Fast energy bursts", 5500, rarity = Rarity.Epic, base = WeaponId.Auto, look = HandLook.Red, damage = 1.15f, magazine = 1.2f, stats = intArrayOf(60, 80, 65, 60)),
        ArmoryItem("bio_rifle", ArmoryTab.Guns, "BIO RIFLE", "Long-range precision", 7500, rarity = Rarity.Epic, base = WeaponId.Sniper, look = HandLook.Green, damage = 1.1f, stats = intArrayOf(90, 30, 95, 40)),

        // HEAVY
        ArmoryItem("rocket_launcher", ArmoryTab.Heavy, "ROCKET LAUNCHER", "Big explosive hits", 2500, rarity = Rarity.Rare, base = WeaponId.Sniper, look = HandLook.Green, damage = 1.3f, magazine = 0.8f, reload = 1.15f, stats = intArrayOf(95, 25, 80, 30)),
        ArmoryItem("mortar", ArmoryTab.Heavy, "MORTAR", "Lobbed blast", 4000, rarity = Rarity.Rare, base = WeaponId.Spread, look = HandLook.Yellow, damage = 1.3f, magazine = 0.8f, stats = intArrayOf(85, 30, 70, 35)),
        ArmoryItem("grenade_launcher", ArmoryTab.Heavy, "GRENADE LAUNCHER", "Bouncing blasts", 5500, rarity = Rarity.Epic, base = WeaponId.Spread, damage = 1.45f, stats = intArrayOf(85, 40, 60, 40)),
        ArmoryItem("minigun", ArmoryTab.Heavy, "MINIGUN", "Endless bullet storm", 7500, rarity = Rarity.Epic, base = WeaponId.Auto, look = HandLook.Yellow, damage = 1.1f, magazine = 2f, reload = 1.3f, stats = intArrayOf(60, 100, 50, 30)),
        ArmoryItem("flamethrower", ArmoryTab.Heavy, "FLAMETHROWER", "Burns at close range", 9000, rarity = Rarity.Epic, base = WeaponId.Auto, look = HandLook.Red, damage = 1.3f, magazine = 1.5f, stats = intArrayOf(75, 95, 25, 40)),
        ArmoryItem("rocket_pod", ArmoryTab.Heavy, "ROCKET POD", "Salvo of rockets", 11000, rarity = Rarity.Legendary, base = WeaponId.Spread, look = HandLook.Blue, damage = 1.7f, magazine = 1.2f, stats = intArrayOf(95, 55, 75, 35)),

        // SPECIAL
        ArmoryItem("portal_gun", ArmoryTab.Special, "PORTAL GUN", "Warps the shot", 3000, rarity = Rarity.Rare, base = WeaponId.Plasma, look = HandLook.Purple, damage = 1.25f, stats = intArrayOf(65, 55, 70, 55)),
        ArmoryItem("tesla_blaster", ArmoryTab.Special, "TESLA BLASTER", "Chain lightning", 4500, rarity = Rarity.Rare, base = WeaponId.Spread, look = HandLook.Blue, damage = 1.25f, magazine = 1.2f, stats = intArrayOf(70, 60, 55, 55)),
        ArmoryItem("time_freezer", ArmoryTab.Special, "TIME FREEZER", "Chilling beam", 6000, rarity = Rarity.Epic, base = WeaponId.Auto, look = HandLook.Blue, damage = 1.2f, stats = intArrayOf(55, 75, 60, 60)),
        ArmoryItem("gravity_gun", ArmoryTab.Special, "GRAVITY GUN", "Crushing force", 8000, rarity = Rarity.Epic, base = WeaponId.Sniper, look = HandLook.Green, damage = 1.3f, magazine = 1.2f, stats = intArrayOf(85, 40, 75, 45)),
        ArmoryItem("shield_projector", ArmoryTab.Special, "SHIELD PROJECTOR", "Energy bolts", 10000, rarity = Rarity.Epic, base = WeaponId.Plasma, look = HandLook.Blue, damage = 1.6f, magazine = 1.3f, stats = intArrayOf(75, 65, 70, 65)),
        ArmoryItem("drone_launcher", ArmoryTab.Special, "DRONE LAUNCHER", "Seeker swarm", 12000, rarity = Rarity.Legendary, base = WeaponId.Auto, look = HandLook.Yellow, damage = 1.5f, magazine = 1.5f, stats = intArrayOf(80, 85, 70, 60)),

        // SKINS (יהלומים, בלי יתרון קרבי)
        ArmoryItem("skin_galaxy", ArmoryTab.Skins, "GALAXY SKIN", "Starfield finish", 0, diamonds = 350, rarity = Rarity.Epic),
        ArmoryItem("skin_jungle", ArmoryTab.Skins, "JUNGLE SKIN", "Vine camo", 0, diamonds = 100, rarity = Rarity.Common),
        ArmoryItem("skin_arctic", ArmoryTab.Skins, "ARCTIC SKIN", "Frozen chrome", 0, diamonds = 200, rarity = Rarity.Rare),
        ArmoryItem("skin_volcano", ArmoryTab.Skins, "VOLCANO SKIN", "Molten cracks", 0, diamonds = 200, rarity = Rarity.Rare),
        ArmoryItem("skin_candy", ArmoryTab.Skins, "CANDY SKIN", "Sweet swirl", 0, diamonds = 100, rarity = Rarity.Common),
        ArmoryItem("skin_gold", ArmoryTab.Skins, "GOLD ELITE", "Pure gold", 0, diamonds = 500, rarity = Rarity.Legendary),

        // ABILITIES
        ArmoryItem("ab_shock", ArmoryTab.Abilities, "SHOCKWAVE", "Zaps every monster", 0, rarity = Rarity.Common),
        ArmoryItem("ab_shield", ArmoryTab.Abilities, "SHIELD", "Blocks hits for 5s", 1500, rarity = Rarity.Common),
        ArmoryItem("ab_bomb", ArmoryTab.Abilities, "MEGA BOMB", "Blasts every monster", 2000, rarity = Rarity.Rare),
        ArmoryItem("ab_turret", ArmoryTab.Abilities, "AUTO TURRET", "Shoots for you", 2500, rarity = Rarity.Rare),
        ArmoryItem("ab_freeze", ArmoryTab.Abilities, "FREEZE", "Stops monsters 3s", 3000, rarity = Rarity.Epic),
        ArmoryItem("ab_heal", ArmoryTab.Abilities, "HEAL", "Restores a heart", 3500, rarity = Rarity.Epic),
        ArmoryItem("ab_timeslow", ArmoryTab.Abilities, "TIME SLOW", "Slows the world 5s", 4000, rarity = Rarity.Legendary)
    )

    fun tab(t: ArmoryTab) = items.filter { it.tab == t }
    fun item(id: String) = items.firstOrNull { it.id == id }
    fun isWeapon(i: ArmoryItem) = i.tab == ArmoryTab.Guns || i.tab == ArmoryTab.Heavy || i.tab == ArmoryTab.Special
}

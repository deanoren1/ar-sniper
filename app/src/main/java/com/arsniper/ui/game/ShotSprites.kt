package com.arsniper.ui.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.arsniper.game.engine.ShotKind

/** שתי גרסאות לאותו קליע: קטנה ופשוטה (מרחוק) ומפותחת (מקרוב) */
/** ירייה עם שובל אלכסוני (השובל לימין-למעלה). cx,cy = מרכז הכדור בתמונה, dia = קוטרו, בפיקסלים של התמונה */
class SideSprite(val image: ImageBitmap, val cx: Float, val cy: Float, val dia: Float, val trailDeg: Float)

/**
 * ירייה שגדלה בדרך: שורת פריימים (כל אחד עם הכדור באותו גודל ובאותה נקודה, השובל לימין). הפריים נבחר לפי התקדמות הטיסה.
 * cx, cy = מרכז הכדור בתא, dia = קוטרו, בפיקסלים של התמונה
 */
class FlightSprite(val image: ImageBitmap, val frames: Int, val cx: Float, val cy: Float, val dia: Float)

class ShotPair(
    val small: ImageBitmap?,
    val big: ImageBitmap?,
    val side: SideSprite? = null,
    val flight: FlightSprite? = null,
    /** כדור סליים שגדל בטיסה (החילזון): 6 פריימים, הכדור באותו גודל, בלי שובל (השובל נוצר בקוד) */
    val grow: FlightSprite? = null,
    /** ציור מעולם מסוים (shot_<סוג>_<עולם>), לא מהסט הכללי */
    val world: Boolean = false
) {
    /** צבע הזוהר: ממוצע הפיקסלים הרוויים בציור עצמו, כך שהזוהר תמיד תואם את הגרסה (כחול, זהוב, ירוק...) */
    val glow: androidx.compose.ui.graphics.Color = computeGlow(big ?: small)

    private fun computeGlow(image: ImageBitmap?): androidx.compose.ui.graphics.Color {
        if (image == null) return androidx.compose.ui.graphics.Color.White
        val bmp = image.asAndroidBitmap()
        val step = maxOf(1, bmp.width / 24)
        var r = 0f; var g = 0f; var b = 0f; var n = 0
        val hsv = FloatArray(3)
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val c = bmp.getPixel(x, y)
                if (android.graphics.Color.alpha(c) > 200) {
                    android.graphics.Color.colorToHSV(c, hsv)
                    if (hsv[1] > 0.5f && hsv[2] > 0.45f) {
                        r += android.graphics.Color.red(c); g += android.graphics.Color.green(c); b += android.graphics.Color.blue(c); n++
                    }
                }
                x += step
            }
            y += step
        }
        if (n == 0) return androidx.compose.ui.graphics.Color(0xFFFFE0A0)
        return androidx.compose.ui.graphics.Color(r / n / 255f, g / n / 255f, b / n / 255f)
    }
}

/**
 * ציורי הקליעים: קבצים shot_<סוג>_<a|b>_<small|big> בתיקיית drawable-nodpi.
 * a = צבעים רגילים, b = גרסה שנייה (קרה/עתידנית). חסר קובץ: מחזיר null והקליע מצויר בקוד.
 */
class ShotSprites private constructor(
    private val map: Map<ShotKind, ShotPair>,
    /** סלע המקדש של הקולוסוס: 6 פריימי סיבוב (fx_boulder_0..5) */
    val boulder: List<ImageBitmap> = emptyList(),
    /** טילים מצוירים (fx_rocket_0..3: צבאי, סייבר, תעשייה, בזאר), פונים ימינה */
    val rockets: List<ImageBitmap> = emptyList(),
    /** הבזקי לוע (fx_muzzle_0..5), על רקע שחור (מיזוג Screen) */
    val muzzles: List<ImageBitmap> = emptyList(),
    /** איזה טיל לעולם הזה */
    val rocketIndex: Int = 0,
    /** הקליע הייחודי של בוס העולם (shot_boss_<ארנה>_small/_big), אם צויר */
    val bossShot: ShotPair? = null
) {
    fun get(kind: ShotKind): ShotPair? = map[kind]

    companion object {
        private val NAMES = mapOf(
            ShotKind.Bomb to "bomb", ShotKind.Orb to "orb", ShotKind.Gas to "gas",
            ShotKind.Rock to "rock", ShotKind.Spike to "spike", ShotKind.Fire to "fire"
        )

        /** מרכז הכדור (x, y) וקוטרו בתמונות shot_<סוג>_side */
        private val SIDE_ANCHORS = mapOf(
            "bomb" to floatArrayOf(69.2f, 57.3f, 88.7f, -12.7f),
            "orb" to floatArrayOf(87.0f, 95.5f, 162.0f, 0f),
            "gas" to floatArrayOf(81.0f, 72.5f, 112.0f, -31.3f),
            "rock" to floatArrayOf(95.2f, 72.0f, 113.9f, -37.8f),
            "spike" to floatArrayOf(92.1f, 71.4f, 140.3f, -24.7f),
            "fire" to floatArrayOf(85.8f, 75.0f, 134.2f, -24.0f)
        )

        private fun decode(context: Context, name: String): ImageBitmap? {
            val id = context.resources.getIdentifier(name, "drawable", context.packageName)
            if (id == 0) return null
            val options = BitmapFactory.Options().apply {
                inScaled = false
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeResource(context.resources, id, options) ?: return null
            bitmap.density = Bitmap.DENSITY_NONE
            return bitmap.asImageBitmap()
        }

        /**
         * arena: קליעים בעיצוב של העולם (shot_<סוג>_<ארנה>_big/_small), למשל קוקוס בג'ונגל ופגז בבסיס הצבאי.
         * סוג בלי ציור של העולם נשאר עם הציור הרגיל.
         */
        /** לכל סוג קליע: אילו ציורים של אותו עולם מתאימים במקומו, לפי הסדר */
        private val SUBSTITUTES = mapOf(
            "fire" to listOf("orb", "spike", "rock", "bomb", "gas"),
            "bomb" to listOf("rock", "orb", "gas", "spike"),
            "rock" to listOf("spike", "bomb", "orb"),
            "orb" to listOf("spike", "gas", "rock", "bomb"),
            "gas" to listOf("orb", "bomb", "spike"),
            "spike" to listOf("rock", "orb", "bomb")
        )

        fun load(context: Context, alt: Boolean, arena: String? = null): ShotSprites {
            val variant = if (alt) "b" else "a"
            val map = HashMap<ShotKind, ShotPair>()
            for ((kind, name) in NAMES) {
                if (arena != null) {
                    val ab = decode(context, "shot_${name}_${arena}_big")
                    if (ab != null) {
                        map[kind] = ShotPair(decode(context, "shot_${name}_${arena}_small") ?: ab, ab, world = true)
                        continue
                    }
                }
                val small = decode(context, "shot_${name}_${variant}_small")
                val big = decode(context, "shot_${name}_${variant}_big")
                val side = if (alt) null else SIDE_ANCHORS[name]?.let { a ->
                    decode(context, "shot_${name}_side")?.let { SideSprite(it, a[0], a[1], a[2], a[3]) }
                }
                val flight = if (alt || (name != "orb" && name != "rock" && name != "bomb" && name != "fire")) null else decode(context, if (name == "bomb") "shot_balloon_flight" else "shot_${name}_flight")?.let { FlightSprite(it, 6, 100f, 115f, 162f) }
                val grow = if (name != "gas" && name != "spike") null else decode(context, "shot_${name}_grow")?.let { FlightSprite(it, 6, 128f, 128f, 150f) }
                if (small != null || big != null) map[kind] = ShotPair(small ?: big, big ?: small, side, flight, grow)
            }
            // עולם שיש לו ציורי קליעים משלו: סוג שחסר לו מקבל ציור קרוב מאותו עולם, ולא את הציור הכללי
            // (בלון אדום בחלל, כדור לבה בממתקים). ההתנהגות של הסוג נשארת, רק הציור מתחלף
            if (arena != null && map.values.any { it.world }) {
                val names = NAMES.toMap()
                val byName = map.entries.filter { it.value.world }.associate { names[it.key] to it.value }
                for ((kind, name) in NAMES) {
                    if (map[kind]?.world == true) continue
                    val sub = SUBSTITUTES[name]?.firstNotNullOfOrNull { byName[it] } ?: continue
                    map[kind] = sub
                }
            }
            fun seq(prefix: String, n: Int) = (0 until n).mapNotNull { decode(context, "${prefix}_$it") }
            val rocketIndex = when (arena) {
                "cyber" -> 1
                "industrial" -> 2
                "market" -> 3
                else -> 0
            }
            val bossBig = arena?.let { decode(context, "shot_boss_${it}_big") }
            val bossShot = bossBig?.let { ShotPair(decode(context, "shot_boss_${arena}_small") ?: it, it, world = true) }
            return ShotSprites(map, seq("fx_boulder", 6), seq("fx_rocket", 4), seq("fx_muzzle", 6), rocketIndex, bossShot)
        }
    }
}

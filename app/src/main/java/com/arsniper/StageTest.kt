package com.arsniper

/**
 * פתיחה ישירה של שלב או מפת עולם, לבדיקת השלבים באמולטור (stage_check.sh):
 * am start -n com.arsniper/.MainActivity --es stagetest Tundra:3   (שלב 0 = מפת העולם)
 * Tundra:5:boss = ישר בגל האחרון;  Lab:601 = שלב מעבדה (גם פנורמות);  Tundra:3:play / Tundra:5:boss:play = השחקן האוטומטי משחק;  Profile:0 = מסך הפרופיל והגביעים
 */
object StageTest {
    @Volatile var world: String? = null
    @Volatile var stage: Int = 0

    @Volatile var boss: Boolean = false

    /** השחקן האוטומטי (StageBot) משחק את השלב מההתחלה עד הסוף */
    @Volatile var play: Boolean = false

    /** Classic:1:Spread:play או Classic:1:smg:play = לשחק עם נשק מסוים (צורת ירי, או נשק מהחנות) */
    @Volatile var weapon: String? = null

    /** Tundra:3:own:play = התמונה של השלב כעולם אישי: 5 גלים, ואז השחקן האוטומטי ממשיך עד גל 10 */
    @Volatile var own: Boolean = false

    /**
     * אפשרויות לניסוי, בסוף השורה אחרי play:  Ruins:1:smg:play:lvl=20:ab=bomb:skill=human
     *  lvl=N      הנזק, המחסנית והטעינה האמיתיים של הנשק ברמה הזאת (בלי זה: נשק התחלתי עם נזק שמותאם לשלב)
     *  ab=...     none, all או שם אחד (shock shield bomb turret freeze heal timeslow), מהגל הראשון. abl=N רמת היכולת
     *  skin=...   galaxy arctic volcano candy jungle gold
     *  skill=...  child, human או robot (ברירת המחדל): זמן תגובה, מהירות ודיוק
     */
    @Volatile var opts: Map<String, String> = emptyMap()
    val level: Int? get() = opts["lvl"]?.toIntOrNull()
    val ability: String? get() = opts["ab"]
    val abilityLevel: Int get() = opts["abl"]?.toIntOrNull() ?: 1
    /** photo=1: בלי כפתורים ונשק על המסך, ותקריב אחד של כל מקום, לדף הבדיקה /review */
    val photo: Boolean get() = opts["photo"] == "1"
    /** skin=gold: משחק עם סקין על הנשק, והזמן של הפילטר נרשם ביומן */
    val skin: String? get() = opts["skin"]?.let { "skin_$it" }
    val skill: String get() = opts["skill"] ?: "robot"

    val on: Boolean get() = world != null

    fun read(intent: android.content.Intent?) {
        val v = try { intent?.getStringExtra("stagetest") } catch (_: Exception) { null } ?: return
        val parts = v.split(':')
        world = parts[0]
        stage = parts.getOrNull(1)?.toIntOrNull() ?: 0
        own = parts.getOrNull(2) == "own"
        boss = parts.getOrNull(2) == "boss"
        weapon = parts.getOrNull(2)?.takeIf { p -> com.arsniper.game.progress.WeaponId.entries.any { it.name == p } || com.arsniper.game.progress.Armory.item(p) != null }
        opts = parts.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
        com.arsniper.game.progress.Progression.oldRules = opts["rules"] == "old"
        opts["hp"]?.toFloatOrNull()?.let { com.arsniper.game.progress.Progression.span = it }
        opts["shift"]?.toIntOrNull()?.let { com.arsniper.game.progress.Progression.shiftMax = it }
        opts["pr"]?.toFloatOrNull()?.let { com.arsniper.game.progress.Progression.press = it }
        play = parts.getOrNull(2) == "play" || parts.getOrNull(3) == "play"
    }
}

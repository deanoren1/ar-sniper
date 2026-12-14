package com.arsniper.game.progress

/** סוג החלקיקים שנעים מעל התמונה בארנה */
enum class ParticleKind { Snow, Rain, Rise, Drift }

/**
 * סגנון ארנה: גוון, חשכה בקצוות וחלקיקים שמונחים מעל התמונה של השחקן.
 * הצבעים הם ARGB כמספר שלם. הארנות נפתחות לפי הסדר: צריך לפחות כוכב אחד בקודמת. Kotlin טהור.
 */
enum class ArenaStyle(
    val title: String,
    val tint: Long,
    val tintAlpha: Float,
    val vignette: Float,
    val particle: ParticleKind,
    val particleColor: Long,
    val particleCount: Int,
    /** עוצמת הערפל לאורך האופק (0 = בלי) */
    val fog: Float = 0.12f
) {
    /** הארנה הראשונה: בלי קונספט, התמונה של השחקן כמו שהיא עם המפלצות הרגילות */
    Classic("CLASSIC", 0xFF000000, 0f, 0f, ParticleKind.Drift, 0xFFFFFFFF, 0, fog = 0f),
    Tundra("FROZEN TUNDRA", 0xFF9FD8FF, 0.22f, 0.35f, ParticleKind.Snow, 0xFFFFFFFF, 46, fog = 0.22f),
    Jungle("JUNGLE", 0xFF1E7A3A, 0.26f, 0.45f, ParticleKind.Rise, 0xFFC8FF5A, 26, fog = 0.16f),
    Military("MILITARY BASE", 0xFF6B7A3A, 0.24f, 0.40f, ParticleKind.Drift, 0xFFD8D2B0, 30),
    Ruins("ANCIENT RUINS", 0xFFD9A441, 0.26f, 0.42f, ParticleKind.Drift, 0xFFFFE2A0, 34),
    Market("BAZAAR", 0xFFFF8A3D, 0.20f, 0.30f, ParticleKind.Rise, 0xFFFFD27A, 28),
    Cyber("CYBERPUNK", 0xFFB02CFF, 0.30f, 0.50f, ParticleKind.Rain, 0xFF5CF2FF, 36, fog = 0.18f),
    Forest("ROCKY FOREST", 0xFF3FBF8F, 0.24f, 0.45f, ParticleKind.Rise, 0xFFB9FFE6, 30),
    Industrial("INDUSTRIAL", 0xFF8A5A3A, 0.28f, 0.50f, ParticleKind.Rise, 0xFFFF9A3C, 32),
    Underwater("UNDERWATER", 0xFF1E6FA8, 0.26f, 0.45f, ParticleKind.Rise, 0xFFBFEFFF, 30, fog = 0.18f),
    Space("SPACE", 0xFF3A2A8A, 0.28f, 0.55f, ParticleKind.Drift, 0xFFFFFFFF, 40, fog = 0.10f),
    Candy("CANDY WORLD", 0xFFFF7AC8, 0.20f, 0.30f, ParticleKind.Drift, 0xFFFFD6F0, 30),
    Desert("DESERT", 0xFFE0A84A, 0.24f, 0.38f, ParticleKind.Drift, 0xFFFFE6B0, 36, fog = 0.16f),
    Haunted("HAUNTED WORLD", 0xFF5A3A8A, 0.30f, 0.55f, ParticleKind.Rise, 0xFF9CFFD8, 26, fog = 0.22f),
    Crystal("CRYSTAL CAVE", 0xFF8A4AD0, 0.26f, 0.50f, ParticleKind.Drift, 0xFFE6B8FF, 34, fog = 0.16f),
    Pirate("PIRATE", 0xFF2A7A9A, 0.22f, 0.40f, ParticleKind.Drift, 0xFFFFE6A8, 28, fog = 0.14f),
    Cloud("CLOUD WORLD", 0xFF8FCBFF, 0.18f, 0.25f, ParticleKind.Drift, 0xFFFFFFFF, 30, fog = 0.20f),
    /** עולם הלבה (נוסף אחרי שאר העולמות כדי לא לשנות את המספור של הקיימים) */
    Volcano("VOLCANO", 0xFFFF5A1F, 0.24f, 0.45f, ParticleKind.Rise, 0xFFFFB04A, 34, fog = 0.18f),

    /**
     * מצב הניסוי "צליפה בחלונות" (היה בעבר עולם העננים; נפתח בלחיצה על עולם "בקרוב" במפה): "צליפה בחלונות" (בלי קשר לעננים): התמונה כמו שהיא, ורק מפלצות שמציצות
     * מחלונות. פתוח תמיד כדי שאפשר יהיה לנסות אותו.
     */
    Sky("WINDOW TEST", 0xFF000000, 0f, 0f, ParticleKind.Drift, 0xFFFFFFFF, 0, fog = 0f),

    /** עולם הפסולת הרעילה: העולם הראשון במסע (במקום הקלאסי). נוסף בסוף כדי לא לשנות את המספור של הקיימים */
    Toxic("TOXIC WASTELAND", 0xFF7CFF3A, 0.16f, 0.35f, ParticleKind.Rise, 0xFFC8FF4A, 28, fog = 0.10f);

    /** מצב צליפה בחלונות: מפלצות רק בחלונות, בלי מפלצות שהולכות */
    val windowSniper: Boolean get() = this == Sky

    /** פתוח תמיד (מצב ניסוי) ולא נכנס להגרלת ארנה אקראית */
    val testMode: Boolean get() = this == Sky

    /** שם העולם לנכסים (מפלצות, ירי, מסגרות, בוס). עולם העננים משתמש בנכסים של הקלאסי */
    val worldKey: String get() = if (this == Sky || this == Toxic) "classic" else name.lowercase()

    /** שם העולם לשלבים הרשמיים של המסע (assets/journey/<stageKey>) */
    val stageKey: String get() = name.lowercase()

    /** הארנה שצריך לנצח לפניה, או null לראשונה (נשאר לתאימות; הפתיחה בפועל לפי שכנים במפה) */
    val previous: ArenaStyle? get() = values().getOrNull(ordinal - 1)

    /** השכנים במפה (הדרכים בין האיים): ארנה נפתחת כשמנצחים באחד מהשכנים בכוכב אחד לפחות */
    val neighbors: List<ArenaStyle>
        get() = when (this) {
            Classic -> listOf(Tundra, Cyber)
            Toxic -> listOf(Tundra)
            Tundra -> listOf(Classic, Jungle)
            Jungle -> listOf(Tundra, Military, Cyber)
            Military -> listOf(Jungle, Ruins, Volcano)
            Ruins -> listOf(Military, Market)
            Market -> listOf(Ruins, Industrial)
            Cyber -> listOf(Classic, Jungle, Forest)
            Forest -> listOf(Cyber, Industrial)
            Industrial -> listOf(Forest, Market, Volcano)
            Underwater -> listOf(Ruins, Space)
            Space -> listOf(Underwater, Market)
            Candy -> listOf(Forest, Desert)
            Desert -> listOf(Candy, Haunted)
            Haunted -> listOf(Desert, Crystal)
            Crystal -> listOf(Haunted, Pirate)
            Pirate -> listOf(Crystal, Cloud)
            Cloud -> listOf(Pirate)
            Volcano -> listOf(Military, Industrial)
            Sky -> listOf(Classic)
        }

    /** מיקום האי במפה, כשבר מרוחב וגובה התמונה (0..1) */
    val mapX: Float
        get() = when (this) {
            Classic, Toxic -> 0.15f; Tundra -> 0.16f; Jungle -> 0.37f; Military -> 0.56f; Ruins -> 0.83f
            Market -> 0.88f; Cyber -> 0.48f; Forest -> 0.68f; Industrial -> 0.88f; Sky -> 0.5f
            Underwater, Space, Candy, Desert, Haunted, Crystal, Pirate, Cloud, Volcano -> 0.5f
        }
    val mapY: Float
        get() = when (this) {
            Classic, Toxic -> 0.79f; Tundra -> 0.34f; Jungle -> 0.44f; Military -> 0.31f; Ruins -> 0.24f
            Market -> 0.54f; Cyber -> 0.80f; Forest -> 0.78f; Industrial -> 0.87f; Sky -> 0.5f
            Underwater, Space, Candy, Desert, Haunted, Crystal, Pirate, Cloud, Volcano -> 0.5f
        }
}

package com.arsniper.ml

import com.arsniper.game.spots.GuideImage
import com.arsniper.game.spots.HidingSpot
import com.arsniper.game.spots.HidingSpotFinder
import com.arsniper.game.spots.SpotRefiner
import com.arsniper.game.spots.WindowFinder

/**
 * תוצאת ניתוח הסצנה של הזירה הנוכחית, שעוברת ממסך הסצנה למסך המשחק (בזיכרון בלבד).
 * המחבואים = מה שנמצא אוטומטית לפי סוגי העצמים + עצמים שהשחקן סימן בנגיעה (SAM).
 */
object SceneSession {

    var analysis: SceneAnalysis? = null
        private set

    /** כל המחבואים: האוטומטיים ואחריהם אלה שהשחקן סימן */
    var spots: List<HidingSpot> = emptyList()
        private set

    /** בהירות התמונה (0..255) ברזולוציית רשת הניתוח, להתאמת צבע האויבים לתאורה */
    var luma: ByteArray? = null
        private set

    /** מחבואים שכובו ביד לתמונה הזו (נקודות בתמונה) */
    var spotsOff: List<Pair<Float, Float>> = emptyList()

    /** רצפה שסומנה ביד לתמונה הזו (כלי יוצר), או null */
    var floorPaint: FloorPaint? = null

    /** העצמים שהשחקן סימן: מסכות logit של SAM (256x256) */
    var userObjects: List<FloatArray> = emptyList()
        private set

    /** חלונות שהיוצר סימן ביד (מצב OBJ, ADD WINDOW): מפלצות מציצות מהם כמו מחלון שזוהה */
    var userWindows: List<FloatArray> = emptyList()
        private set

    fun setUserWindows(windows: List<FloatArray>) {
        if (analysis == null) return
        userWindows = windows
        rebuild()
    }

    /** העצמים ש-SAM מצא לבד (זיהוי אוטומטי). אם יש: מחליפים את המחבואים האוטומטיים (חוץ מחלונות) */
    var samMasks: List<FloatArray> = emptyList()
        private set

    /** עצם שסומן ידנית מחליף מחבוא רק אם שטחו לא יותר מפי כך משטח המחבוא */
    private const val REPLACE_MAX_RATIO = 2.5f

    private var autoSpots: List<HidingSpot> = emptyList()

    /** מחבואי צמחים שנוספו מתמונת ה-AI (נשמרים גם אחרי בנייה מחדש של הרשימה) */
    private var extraSpots: List<HidingSpot> = emptyList()
    private var guide: GuideImage? = null

    /** מחבואים מהתמונה המקורית שעולם ה-AI מחק (במקומם רצפה/קיר/שמיים): לא מסתתרים מאחוריהם */
    private var prunedIds: Set<Int> = emptySet()

    /** המחבואים שנמצאו לפי סוגי העצמים (לפני כל שינוי): הבסיס לזיהוי האוטומטי של SAM */
    val finderSpots: List<HidingSpot> get() = autoSpots

    /**
     * שומר את הניתוח, מוצא מחבואים, ואם יש תמונת עזר (guide) מלטש את הקצוות שלהם
     * ושומר גם מפת בהירות. עצמים ש-SAM מצא וששחקן סימן מוסיפים בנפרד.
     */
    fun set(analysis: SceneAnalysis, guide: GuideImage? = null) {
        this.analysis = analysis
        this.guide = guide
        floorPaint = null
        spotsOff = emptyList()
        // חצאית מתחת לכל מחבוא (גם דלת מהזיהוי הרגיל), כדי שכף רגל של דמות לא תציץ מתחתיו
        val byClass = HidingSpotFinder.find(analysis).map { UserObjects.addSkirt(it) }
        // חלונות שהמודל לא זיהה (זכוכית כהה שסווגה כ"בניין", במיוחד בלילה): לפי ניגודיות מול הקיר שסביבם
        val extraWindows = if (guide != null) {
            WindowFinder.find(analysis, buildLuma(analysis, guide), byClass, (byClass.maxOfOrNull { it.id } ?: -1) + 1)
        } else {
            emptyList()
        }
        // "חלון" שהתחתית שלו קרובה לרצפה הוא דלת (דלת זכוכית, דלת עם סורג): לא חלון למפלצות
        val found = (byClass + extraWindows).filter { it.kind != com.arsniper.game.spots.SpotKind.WINDOW || !isDoorLike(analysis, it) }
        this.autoSpots = if (guide != null) {
            // במקביל: ההצמדה לקצה האמיתי לומדת צבעים סביב כל עצם, ועשרים עצמים בזה אחר זה מאריכים את הטעינה
            found.parallelStream().map { SpotRefiner.refine(it, guide) }.toArray().map { it as HidingSpot }
        } else {
            found
        }
        this.userObjects = emptyList()
        this.userWindows = emptyList()
        this.samMasks = emptyList()
        this.extraSpots = emptyList()
        this.prunedIds = emptySet()
        this.spots = autoSpots
        this.luma = if (guide != null) buildLuma(analysis, guide) else null
    }

    /** קובע את העצמים שהשחקן סימן (מחליף את הקודמים) ובונה מחדש את רשימת המחבואים */
    fun setUserObjects(objects: List<FloatArray>) {
        if (analysis == null) return
        userObjects = objects
        rebuild()
    }

    /** קובע את העצמים ש-SAM מצא אוטומטית (רשימה ריקה = חוזרים לזיהוי לפי סוגים) */
    fun setSamMasks(masks: List<FloatArray>) {
        if (analysis == null) return
        samMasks = masks
        rebuild()
    }

    /**
     * בונה את המחבואים: בסיס = המחבואים לפי סוגים, או (אם SAM רץ) החלונות + עצמי SAM.
     * מעל זה עצמים שהשחקן סימן: הם מחליפים מחבוא בסיס שהוא בעצם אותו עצם.
     */
    private fun rebuild() {
        val current = analysis ?: return
        var nextId = (autoSpots.maxOfOrNull { it.id } ?: -1) + 1
        val g = guide

        val base: List<HidingSpot> = if (samMasks.isEmpty()) {
            autoSpots
        } else {
            val fromSam = ArrayList<HidingSpot>()
            val coverOnly = ArrayList<HidingSpot>()
            for (logits in samMasks) {
                val spot = UserObjects.toSpot(current, logits, nextId) ?: continue
                // SAM מסמן גם כתמי צל ומשטחים על הרצפה (כביש, מדרכה). מפלצת שיצאה "מאחוריהם" נראתה חתוכה באוויר
                // ועצם שרובו קיר/תקרה/בניין (SAM חותך קטעי קיר): מפלצת "מאחוריו" עמדה באוויר באמצע הקיר
                // ...אבל השם שהמודל נותן טועה הרבה (ארגז בטון = "בניין", סלע = "אדמה"): עצם שהעומק קופץ אחורה
                // בצדדים שלו הוא עצם אמיתי, גם אם קוראים לו קיר
                val sides = ObjectSense.measure(current, spot).sides
                val stands = HidingSpotFinder.standsOnFloor(current, spot)
                if (groundShare(current, spot) >= SAM_GROUND_SHARE && !(stands && sides >= OBJECT_SIDES)) continue
                // מחסה חייב לעמוד על הרצפה (אחרת המפלצת שמציצה ממנו מרחפת). עצם בולט שלא נוגע ברצפה
                // (עציץ על אדן, מה שמונח על שולחן, גזע שהבסיס שלו בצמחים) נשאר רק כדי להסתיר מפלצות שעוברות מאחוריו
                if (!stands) {
                    if (sides < COVER_ONLY_SIDES) continue
                    coverOnly.add((if (g != null) SpotRefiner.refine(spot, g) else spot).copy(coverOnly = true))
                    nextId++
                    continue
                }
                fromSam.add((if (g != null) SpotRefiner.refine(spot, g) else spot).copy(standsOut = sides >= OBJECT_SIDES))
                nextId++
            }
            // מחבואים שהמערכת מצאה לפי סוג (דלת, עציץ, פח...) ו-SAM פספס: נשארים. SAM לא תמיד מצליח
            // (דלת לבנה על קיר בהיר, עציץ שהמסכה שלו נבלעה בעץ שמעליו), ובלי זה המפלצת עמדה "על" העציץ.
            // מחבוא כזה נשאר רק אם רובו לא כבר מכוסה במחבוא של SAM
            val doorIndex = Ade20kClasses.NAMES.indexOf("door")
            val missed = autoSpots.filter { a ->
                a.kind == com.arsniper.game.spots.SpotKind.COVER &&
                    (if (a.classIndex == doorIndex) fromSam.none { s -> mostlyInside(a, s) }
                    else fromSam.none { s -> overlap(a, s) > 0.3f })
            }
            // חלק של עצם שכבר נמצא (מכסה מנוע של רכב) לא מוסיף כלום
            val solid = missed + fromSam
            val covers = coverOnly.filter { c -> solid.none { s -> overlap(c, s) > 0.7f } }
            autoSpots.filter { it.kind == com.arsniper.game.spots.SpotKind.WINDOW } + solid + covers
        }

        val raw = ArrayList<HidingSpot>()
        val extra = ArrayList<HidingSpot>()
        for (logits in userObjects) {
            val spot = (UserObjects.toSpot(current, logits, nextId) ?: continue).copy(userMarked = true)
            // עצם שסומן ב-OBJ והוא בעצם חלון (רובו חלון בניתוח, ולא עומד על הרצפה): נשאר חלון.
            // קודם הוא הפך למחסה, החלון האוטומטי שמתחתיו נמחק, ומפלצות "עמדו" לידו באוויר
            val win = asWindow(current, spot, base)
            if (win != null) {
                raw.add(win)
                extra.add(win)
                nextId++
                continue
            }
            raw.add(spot)
            extra.add(if (g != null) SpotRefiner.refine(spot, g) else spot)
            nextId++
        }
        for (logits in userWindows) {
            val spot = UserObjects.toSpot(current, logits, nextId) ?: continue
            // בלי "חצאית": לעצם מוסיפים פס מתחתיו (כדי להסתיר רגליים), אבל לחלון זה הוריד את האדן אל הקיר,
            // והמפלצת הופיעה מתחת לחלון ונחתכה בקו ישר בתחתית החצאית
            val h = spot.maskHeight - spot.skirtCells.coerceIn(0, spot.maskHeight - 1)
            val m = spot.mask.copyOf(h * spot.maskWidth)
            val win = spot.copy(
                kind = com.arsniper.game.spots.SpotKind.WINDOW, manual = true,
                maskHeight = h, mask = m, cellCount = m.count { it }, skirtCells = 0
            )
            raw.add(win)
            extra.add(if (g != null) SpotRefiner.refine(win, g) else win)
            nextId++
        }
        // חלון אוטומטי שאותו חלון סומן עליו ביד (OBJ): נשאר רק המסומן, כדי שלא יהיו שני חלונות באותו מקום
        val kept = base.filter { b ->
            raw.none { user ->
                mostlyInside(b, user) || partOf(b, user) || (b.kind == com.arsniper.game.spots.SpotKind.WINDOW && user.kind == com.arsniper.game.spots.SpotKind.WINDOW &&
                    (overlap(user, b) > 0.5f || overlap(b, user) > 0.5f))
            }
        }
        spots = (kept + extra + extraSpots).filter { it.id !in prunedIds }
        userSpotIds = raw.map { it.id }.toSet()
    }

    /** מחבואים שסומנו ביד (OBJ / ADD WINDOW, או סימון של השלב). אפשר לכבות גם אותם ב-SPOTS */
    var userSpotIds: Set<Int> = emptySet()
        private set

    fun isUserSpot(spot: HidingSpot): Boolean = spot.id in userSpotIds

    /**
     * המחבואים למשחק, בלי מה שכובה ב-SPOTS. עצם שסומן ביד וכובה כבר לא מחבוא, אבל הוא עדיין עצם אמיתי:
     * הוא ממשיך להסתיר מפלצות שעוברות מאחוריו
     */
    fun playSpots(): List<HidingSpot> = spots.mapNotNull {
        if (!isOff(it)) it
        else if (isUserSpot(it) && it.kind != com.arsniper.game.spots.SpotKind.WINDOW) it.copy(coverOnly = true)
        else null
    }

    /**
     * האם מחבוא כבוי. נקודת כיבוי שייכת רק למחבוא האוטומטי הקטן ביותר שמכיל אותה (כמו בלחיצה),
     * ולא לכל מחבוא שחופף לה: קודם כיבוי חלון אוטומטי כיבה גם את החלון שסומן מעליו ב-OBJ.
     * למחבואים שסומנו ביד יש נקודות משלהם (SpotsOff.MARK_SHIFT)
     */
    fun isOff(spot: HidingSpot, off: List<Pair<Float, Float>> = spotsOff): Boolean {
        if (off.isEmpty()) return false
        val marked = spot.id in userSpotIds
        val autos = spots.filter { (it.id in userSpotIds) == marked }
        return off.any { (sx, y) ->
            if ((sx >= SpotsOff.MARK_SHIFT) != marked) return@any false
            val x = if (marked) sx - SpotsOff.MARK_SHIFT else sx
            SpotsOff.contains(spot, x, y) && autos.filter { SpotsOff.contains(it, x, y) }.minByOrNull { it.cellCount }?.id == spot.id
        }
    }

    /** חלק מעצם שסומן בשלמותו (פאה אחת של ארגז), באותו מרחק: מפלצת שעולה ממנו נחתכת באמצע העצם */
    private fun partOf(inner: HidingSpot, outer: HidingSpot): Boolean {
        val cover = com.arsniper.game.spots.SpotKind.COVER
        if (inner.kind != cover || outer.kind != cover) return false
        val same = kotlin.math.abs(inner.depth - outer.depth) < 0.12f * outer.depth
        return same && overlap(inner, outer) > 0.85f
    }

    /**
     * האם המחבוא הוא בעצם אותו עצם שהשחקן סימן: יותר ממחצית תאי המסכה שלו בתוך העצם שסומן,
     * והעצם שסומן לא גדול ממנו בהרבה (אחרת זו מסכה רחבה, כמו מדרגות, שמכילה עצמים קטנים אחרים).
     */
    private fun mostlyInside(inner: HidingSpot, outer: HidingSpot): Boolean {
        if (outer.cellCount > REPLACE_MAX_RATIO * inner.cellCount) return false
        var total = 0
        var inside = 0
        for (ly in 0 until inner.maskHeight) {
            for (lx in 0 until inner.maskWidth) {
                if (!inner.mask[ly * inner.maskWidth + lx]) continue
                total++
                val nx = (inner.cellX + lx + 0.5f) / inner.gridWidth
                val ny = (inner.cellY + ly + 0.5f) / inner.gridHeight
                if (outer.contains(nx, ny)) inside++
            }
        }
        return total > 0 && inside * 2 > total
    }

    /**
     * מוסיף מחבואים (צמחים) מניתוח ממוזג של תמונת ה-AI, בלי לגעת במחבואים הקיימים (כדי שדמויות שכבר במשחק לא יושפעו).
     * מחבוא שרוב שטחו כבר מכוסה במחבוא קיים לא נוסף. מחזיר כמה נוספו.
     */
    /**
     * עולם ה-AI לפעמים מוחק עצם שהיה בתמונה המקורית (משטח, ארגז). דמות שמסתתרת מאחורי מחבוא כזה נראית חתוכה באוויר.
     * מסירים מחבוא (לא חלון) שברוב שטחו עולם ה-AI מראה רקע בלבד. מחזיר כמה הוסרו
     */
    fun pruneMissing(ai: SceneAnalysis, background: Set<Int>): Int {
        val removed = HashSet<Int>()
        for (spot in spots) {
            // חלון שהעולם המצויר מחק (מערה, יער): מפלצת "בחלון" נראתה תלויה על הסלע. חלון שצויר אחרת מסווג לרוב
            // כקיר או בניין ועדיין נראה חלון, ולכן בודקים רק מה שבטוח אינו חלון
            val window = spot.kind == com.arsniper.game.spots.SpotKind.WINDOW
            if (window && (spot.manual || spot.userMarked)) continue
            val gone = if (window) windowGone else background
            if (extraSpots.any { it.id == spot.id }) continue
            // סימון מדויק נעשה על הציור עצמו, אז העצם בוודאי שם, גם אם המודל קורא לו קיר
            if (spot.exact) continue
            var total = 0
            var bg = 0
            for (ly in 0 until spot.maskHeight - spot.skirtCells.coerceAtMost(spot.maskHeight - 1)) {
                for (lx in 0 until spot.maskWidth) {
                    if (!spot.mask[ly * spot.maskWidth + lx]) continue
                    total++
                    val nx = (spot.cellX + lx + 0.5f) / spot.gridWidth
                    val ny = (spot.cellY + ly + 0.5f) / spot.gridHeight
                    val ax = (nx * ai.width).toInt().coerceIn(0, ai.width - 1)
                    val ay = (ny * ai.height).toInt().coerceIn(0, ai.height - 1)
                    if (ai.labelIndex(ay * ai.width + ax) in gone) bg++
                }
            }
            if (total > 0 && bg >= total * PRUNE_BACKGROUND_SHARE) removed.add(spot.id)
        }
        if (removed.isEmpty()) return 0
        prunedIds = prunedIds + removed
        spots = spots.filter { it.id !in prunedIds }
        return removed.size
    }

    private const val PRUNE_BACKGROUND_SHARE = 0.55f

    private val windowGone: Set<Int> by lazy {
        listOf("ceiling", "mountain", "tree", "rock", "earth", "plant", "hill").map { Ade20kClasses.NAMES.indexOf(it) }.filter { it >= 0 }.toSet()
    }

    /** עצם SAM שחלק כזה ממנו (לפי הסגמנטציה) הוא רצפה, כביש או מדרכה: לא מחבוא (צל, כתם, משטח) */
    private const val SAM_GROUND_SHARE = 0.5f

    /** חלק קצות הצד עם מדרגת עומק שממנו מסכה שהמודל קרא לה "קיר" או "אדמה" נחשבת עצם (כוילה על 90 שלבים) */
    private const val OBJECT_SIDES = 0.35f

    /** אותו דבר לעצם שלא עומד על הרצפה: נשאר רק כדי להסתיר */
    private const val COVER_ONLY_SIDES = 0.45f

    private val GROUND_NAMES = listOf(
        "floor", "earth", "road", "sidewalk", "path", "rug", "grass", "sand", "dirt track", "land",
        "runway", "field", "water", "ground",
        // רקע: קירות, תקרה, בניינים ושמיים הם לא עצם שמסתתרים מאחוריו
        "wall", "ceiling", "building", "sky", "house", "skyscraper"
    )

    private val groundLabels: BooleanArray by lazy {
        val b = BooleanArray(256)
        for (name in GROUND_NAMES) {
            val i = com.arsniper.ml.Ade20kClasses.NAMES.indexOf(name)
            if (i in 0..255) b[i] = true
        }
        b
    }

    /** איזה חלק מתאי המחבוא מסווג כקרקע בסגמנטציה */
    private val windowLabel: Int by lazy { Ade20kClasses.NAMES.indexOf("windowpane") }

    /**
     * עצם מסומן שהוא חלון ושלא עומד על הרצפה: מחזיר אותו כחלון (בלי החצאית שמתחתיו), אחרת null.
     * חלון = חופף לחלון שהמערכת מצאה (הניתוח לרוב מסמן את פנים החלון כ"בניין"), או שרובו מסומן חלון בניתוח
     */
    private fun asWindow(a: SceneAnalysis, spot: HidingSpot, found: List<HidingSpot>): HidingSpot? {
        if (windowLabel < 0) return null
        val h = spot.maskHeight - spot.skirtCells.coerceIn(0, spot.maskHeight - 1)
        var total = 0
        var win = 0
        for (ly in 0 until h) {
            for (lx in 0 until spot.maskWidth) {
                if (!spot.mask[ly * spot.maskWidth + lx]) continue
                total++
                val nx = (spot.cellX + lx + 0.5f) / spot.gridWidth
                val ny = (spot.cellY + ly + 0.5f) / spot.gridHeight
                val ax = (nx * a.width).toInt().coerceIn(0, a.width - 1)
                val ay = (ny * a.height).toInt().coerceIn(0, a.height - 1)
                if (a.labelIndex(ay * a.width + ax) == windowLabel) win++
            }
        }
        val onWindow = found.any { w ->
            w.kind == com.arsniper.game.spots.SpotKind.WINDOW && (overlap(w, spot) > 0.5f || overlap(spot, w) > 0.5f)
        }
        if (total == 0 || (!onWindow && win < total * OBJECT_WINDOW_SHARE)) return null
        if (HidingSpotFinder.standsOnFloor(a, spot)) return null
        val m = spot.mask.copyOf(h * spot.maskWidth)
        return spot.copy(
            kind = com.arsniper.game.spots.SpotKind.WINDOW, classIndex = windowLabel,
            maskHeight = h, mask = m, cellCount = m.count { it }, skirtCells = 0
        )
    }

    private fun groundShare(a: SceneAnalysis, spot: HidingSpot): Float {
        var total = 0
        var ground = 0
        for (ly in 0 until spot.maskHeight) {
            for (lx in 0 until spot.maskWidth) {
                if (!spot.mask[ly * spot.maskWidth + lx]) continue
                total++
                val nx = (spot.cellX + lx + 0.5f) / spot.gridWidth
                val ny = (spot.cellY + ly + 0.5f) / spot.gridHeight
                val ax = (nx * a.width).toInt().coerceIn(0, a.width - 1)
                val ay = (ny * a.height).toInt().coerceIn(0, a.height - 1)
                if (groundLabels[a.labelIndex(ay * a.width + ax).coerceIn(0, 255)]) ground++
            }
        }
        return if (total == 0) 0f else ground.toFloat() / total
    }

    /** מלטש מחדש את קצוות המחבואים (לא אלה שנוספו מה-AI) לפי תמונת עולם ה-AI. מחזיר כמה לוטשו */
    fun refineEdges(aiGuide: GuideImage?): Int {
        if (aiGuide == null) return 0
        val extra = extraSpots.map { it.id }.toSet()
        fun mine(spot: HidingSpot) = spot.id !in extra
        val n = spots.count { mine(it) }
        spots = spots.parallelStream().map { if (mine(it)) SpotRefiner.refine(it, aiGuide) else it }.toArray().map { it as HidingSpot }
        return n
    }

    fun addExtraSpots(merged: SceneAnalysis, classes: Set<Int>, aiGuide: GuideImage?): Int {
        val current = analysis ?: return 0
        if (merged.width != current.width || merged.height != current.height) return 0
        // מעל כל מספר שכבר היה בשימוש, גם של מחבוא שנמחק: אחרת החדש נחשב סימון יד (SPOTS לא הצליח לכבות אותו)
        var nextId = ((spots.map { it.id } + userSpotIds + prunedIds).maxOrNull() ?: -1) + 1
        val added = ArrayList<HidingSpot>()
        for (found in HidingSpotFinder.find(merged)) {
            if (found.kind != com.arsniper.game.spots.SpotKind.COVER || found.classIndex !in classes) continue
            if (spots.any { existing -> overlap(found, existing) > 0.5f }) continue
            var spot = UserObjects.addSkirt(found.copy(id = nextId))
            if (aiGuide != null) spot = SpotRefiner.refine(spot, aiGuide)
            added.add(spot)
            nextId++
        }
        if (added.isEmpty()) return 0
        extraSpots = extraSpots + added
        spots = spots + added
        return added.size
    }

    /** איזה חלק משטח inner נמצא בתוך outer (0..1) */
    private fun overlap(inner: HidingSpot, outer: HidingSpot): Float {
        var total = 0
        var inside = 0
        for (ly in 0 until inner.maskHeight) {
            for (lx in 0 until inner.maskWidth) {
                if (!inner.mask[ly * inner.maskWidth + lx]) continue
                total++
                val nx = (inner.cellX + lx + 0.5f) / inner.gridWidth
                val ny = (inner.cellY + ly + 0.5f) / inner.gridHeight
                if (outer.contains(nx, ny)) inside++
            }
        }
        return if (total == 0) 1f else inside.toFloat() / total
    }

    fun clear() {
        extraSpots = emptyList()
        analysis = null
        spots = emptyList()
        autoSpots = emptyList()
        userObjects = emptyList()
        samMasks = emptyList()
        guide = null
        luma = null
    }

    /** דוגם את תמונת העזר לרזולוציית הרשת */
    private fun buildLuma(analysis: SceneAnalysis, guide: GuideImage): ByteArray {
        val s = guide.scale
        val out = ByteArray(analysis.width * analysis.height)
        for (y in 0 until analysis.height) {
            for (x in 0 until analysis.width) {
                val fx = (x * s + s / 2).coerceAtMost(guide.width - 1)
                val fy = (y * s + s / 2).coerceAtMost(guide.height - 1)
                out[y * analysis.width + x] = guide.gray[fy * guide.width + fx]
            }
        }
        return out
    }

    /** רצפה עד DOOR_FLOOR_GAP מגובה התמונה מתחת לתחתית החלון, בשלוש נקודות לרוחבו */
    private fun isDoorLike(analysis: SceneAnalysis, spot: com.arsniper.game.spots.HidingSpot): Boolean {
        val walk = BooleanArray(256)
        for (n in com.arsniper.game.engine.SceneContext.WALKABLE_NAMES) {
            val i = Ade20kClasses.NAMES.indexOf(n)
            if (i in 0..255) walk[i] = true
        }
        val w = analysis.width
        val h = analysis.height
        val bottom = spot.cellY + spot.maskHeight
        // תחתית כמעט בקצה התמונה: מה שמתחת חתוך, ואי אפשר לדעת שזה חלון. כמעט תמיד דלת או ויטרינה
        if (bottom >= h * (1f - DOOR_FLOOR_GAP)) return true
        val gap = (h * DOOR_FLOOR_GAP).toInt().coerceAtLeast(2)
        for (i in 0..2) {
            val x = (spot.cellX + spot.maskWidth * (0.2f + 0.3f * i)).toInt().coerceIn(0, w - 1)
            for (y in bottom until minOf(h, bottom + gap)) {
                if (walk[analysis.labelIndex(y * w + x)]) return true
            }
        }
        return false
    }

    /** כמה (חלק מגובה התמונה) מתחת לתחתית "חלון" מחפשים רצפה כדי לקבוע שזו דלת */
    private const val DOOR_FLOOR_GAP = 0.06f

    /** מאיזה חלק של עצם מסומן שמסומן כחלון בניתוח הוא נחשב חלון */
    private const val OBJECT_WINDOW_SHARE = 0.5f
}

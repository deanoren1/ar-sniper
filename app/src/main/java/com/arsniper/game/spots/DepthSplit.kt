package com.arsniper.game.spots

import com.arsniper.ml.SceneAnalysis
import kotlin.math.max
import kotlin.math.min

/**
 * מפצל רכיב של תאים מאותו סוג (כמה ערימות ארגזים, שני שיחים) לעצמים נפרדים לפי העומק. בלי זה ערימה רחוקה שנוגעת בתמונה
 * בערימה קרובה נחשבה חלק ממנה, ומפלצת שהציצה מהערימה הקרובה נחתכה גם על ידי הרחוקה: נשארו ממנה רק עיניים ופה.
 * מחפשים קפיצה חדה בעומק (קצה של עצם), ולא עומק שמשתנה לאט: רכב או שולחן שנמשכים לעומק נשארים שלמים.
 */
object DepthSplit {
    /** פי כמה העומק קופץ בין תאים סמוכים (עד REACH תאים) כדי שזה יהיה קצה בין שני עצמים */
    private const val STEP = 1.16f
    private const val REACH = 3

    /** פי כמה שני החלקים רחוקים זה מזה (חציון) כדי שיהיו שני עצמים */
    private const val APART = 1.22f

    /** חלק קטן מזה מהרכיב הוא רעש ולא עצם */
    private const val MIN_SHARE = 0.06f

    fun split(a: SceneAnalysis, cells: IntArray, minCells: Int): List<IntArray> {
        val w = a.width
        val h = a.height
        var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
        for (c in cells) { val x = c % w; val y = c / w; x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y) }
        val bw = x1 - x0 + 1
        val bh = y1 - y0 + 1
        val inside = BooleanArray(bw * bh)
        for (c in cells) inside[(c / w - y0) * bw + (c % w - x0)] = true
        fun depth(i: Int): Float = a.depth[(i / bw + y0) * w + (i % bw + x0)]

        // קצה: העומק קופץ בין שני הצדדים של התא, לרוחב או לגובה
        val edge = BooleanArray(bw * bh)
        var edges = 0
        for (i in inside.indices) {
            if (!inside[i]) continue
            val x = i % bw
            val y = i / bw
            fun jump(i0: Int, i1: Int): Boolean {
                if (!inside[i0] || !inside[i1]) return false
                val p = depth(i0)
                val q = depth(i1)
                return p > 0f && q > 0f && max(p, q) > STEP * min(p, q)
            }
            if ((x >= REACH && x < bw - REACH && jump(i - REACH, i + REACH)) || (y >= REACH && y < bh - REACH && jump(i - REACH * bw, i + REACH * bw))) {
                edge[i] = true
                edges++
            }
        }
        if (edges == 0) return listOf(cells)

        val part = IntArray(bw * bh) { -1 }
        val queue = IntArray(cells.size)
        val sizes = ArrayList<Int>()
        for (s in inside.indices) {
            if (!inside[s] || edge[s] || part[s] >= 0) continue
            val id = sizes.size
            var head = 0
            var tail = 0
            queue[tail++] = s
            part[s] = id
            while (head < tail) {
                val i = queue[head++]
                val x = i % bw
                fun visit(n: Int) { if (inside[n] && !edge[n] && part[n] < 0) { part[n] = id; queue[tail++] = n } }
                if (x > 0) visit(i - 1)
                if (x < bw - 1) visit(i + 1)
                if (i >= bw) visit(i - bw)
                if (i + bw < part.size) visit(i + bw)
            }
            sizes.add(tail)
        }
        val least = max(minCells, (cells.size * MIN_SHARE).toInt())
        val big = sizes.indices.filter { sizes[it] >= least }
        if (big.size < 2) return listOf(cells)

        // חלקים באותו מרחק הם אותו עצם (הקצה ביניהם הוא קפל, לא רווח)
        val median = FloatArray(sizes.size)
        for (id in big) {
            val d = ArrayList<Float>()
            for (i in part.indices) if (part[i] == id && i % 3 == 0) d.add(depth(i))
            d.sort()
            median[id] = if (d.isEmpty()) 0f else d[d.size / 2]
        }
        val order = big.sortedBy { median[it] }
        val group = IntArray(sizes.size) { -1 }
        var groups = 0
        var front = 0f
        for (id in order) {
            if (groups == 0 || median[id] > APART * front) { groups++; front = median[id] }
            group[id] = groups - 1
        }
        if (groups < 2) return listOf(cells)

        // תאי הקצה והשאריות הקטנות מצטרפים לחלק הסמוך שהעומק שלו הכי דומה
        val owner = IntArray(part.size) { if (part[it] >= 0) group[part[it]] else -1 }
        val groupDepth = FloatArray(groups) { g -> order.first { group[it] == g }.let { median[it] } }
        var left = true
        while (left) {
            left = false
            val next = owner.copyOf()
            for (i in inside.indices) {
                if (!inside[i] || owner[i] >= 0) continue
                val x = i % bw
                var best = -1
                var bestD = Float.MAX_VALUE
                fun look(n: Int) {
                    val g = owner[n]
                    if (g < 0) return
                    val d = kotlin.math.abs(kotlin.math.ln(max(0.1f, depth(i)) / max(0.1f, groupDepth[g])))
                    if (d < bestD) { bestD = d; best = g }
                }
                if (x > 0) look(i - 1)
                if (x < bw - 1) look(i + 1)
                if (i >= bw) look(i - bw)
                if (i + bw < owner.size) look(i + bw)
                if (best >= 0) { next[i] = best; left = true }
            }
            next.copyInto(owner)
        }
        // כל קבוצה יכולה להיות כמה גופים נפרדים (שתי ערימות רחוקות): כל גוף הוא עצם
        val out = ArrayList<IntArray>()
        val done = BooleanArray(owner.size)
        for (s in owner.indices) {
            if (owner[s] < 0 || done[s]) continue
            var head = 0
            var tail = 0
            queue[tail++] = s
            done[s] = true
            while (head < tail) {
                val i = queue[head++]
                val x = i % bw
                fun visit(n: Int) { if (owner[n] == owner[s] && !done[n]) { done[n] = true; queue[tail++] = n } }
                if (x > 0) visit(i - 1)
                if (x < bw - 1) visit(i + 1)
                if (i >= bw) visit(i - bw)
                if (i + bw < owner.size) visit(i + bw)
            }
            if (tail >= minCells) out.add(IntArray(tail) { (queue[it] / bw + y0) * w + (queue[it] % bw + x0) })
        }
        return if (out.size < 2) listOf(cells) else out
    }
}

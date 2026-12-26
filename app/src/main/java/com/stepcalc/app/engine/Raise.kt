package com.stepcalc.app.engine

/** One piece of display text: normal, raised (an exponent) or the cursor bar. Pieces never contain a caret. */
class Piece(val text: String, val raised: Boolean, val ghost: Boolean = false, val cursor: Boolean = false)

/**
 * Splits text into normal and raised pieces so that no screen shows a caret:
 * x^2 -> x + raised 2, e^(2x) -> e + raised 2x, and unicode superscripts are raised too.
 * The stored text keeps the caret; cursor is an index into the stored text.
 * A caret with nothing after it gets a raised placeholder.
 */
object Raise {
    private const val SUP = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁽⁾ⁿˣʸ"
    private const val NORM = "0123456789+-()nxy"
    private val NAMES: List<String> = Parser.FUNS.keys.sortedByDescending { it.length }

    private class Cell(val ch: Char, val raised: Boolean, val ghost: Boolean)

    /** Raised source range [a, b); scanning resumes at end. */
    private class Grp(val a: Int, val b: Int, val end: Int)

    private fun matchParen(s: String, open: Int): Int {
        var depth = 0
        var i = open
        while (i < s.length) {
            val c = s[i]
            if (c == '(') depth++
            else if (c == ')') {
                depth--
                if (depth == 0) return i
            }
            i++
        }
        return -1
    }

    /** End (exclusive) of one operand at j: number, name, function call or bracketed group; -1 if none. */
    private fun atom(s: String, j: Int): Int {
        if (j >= s.length) return -1
        val c = s[j]
        if (c.isDigit()) {
            var e = j
            while (e < s.length && (s[e].isDigit() || (s[e] == '.' && e + 1 < s.length && s[e + 1].isDigit()))) e++
            return e
        }
        if (c == '.' && j + 1 < s.length && s[j + 1].isDigit()) return atom(s, j + 1)
        if (c == '(') {
            val m = matchParen(s, j)
            return if (m >= 0) m + 1 else s.length
        }
        if (c == 'π' || c == '∞') return j + 1
        if (c.isLetter()) {
            if (s.startsWith("pi", j)) return j + 2
            for (nm in NAMES) {
                if (s.startsWith(nm, j) && j + nm.length < s.length && s[j + nm.length] == '(') {
                    val m = matchParen(s, j + nm.length)
                    return if (m >= 0) m + 1 else s.length
                }
            }
            return j + 1
        }
        return -1
    }

    /** The exponent that follows the caret at k, or null when nothing valid follows. */
    private fun scan(s: String, k: Int): Grp? {
        val j = k + 1
        if (j >= s.length) return null
        val c = s[j]
        if (c == '(') {
            val m = matchParen(s, j)
            val b = if (m >= 0) m else s.length
            val end = if (m >= 0) m + 1 else s.length
            return Grp(j + 1, b, end)
        }
        if (c == '+' || c == '-' || c == '−') {
            val e = atom(s, j + 1)
            return if (e < 0) null else Grp(j, e, e)
        }
        val e = atom(s, j)
        return if (e < 0) null else Grp(j, e, e)
    }

    /** Exponent text with nested carets turned into unicode superscripts; minus signs typographic. */
    private fun flatten(x: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < x.length) {
            val c = x[i]
            if (c == '^') {
                val g = scan(x, i)
                if (g == null) { i++; continue }
                for (ch in x.substring(g.a, g.b)) {
                    val k = NORM.indexOf(ch)
                    sb.append(if (ch == '−') '⁻' else if (k >= 0) SUP[k] else ch)
                }
                i = g.end
            } else {
                sb.append(if (c == '-') '−' else c)
                i++
            }
        }
        return sb.toString()
    }

    fun pieces(s: String, cursor: Int = -1): List<Piece> {
        val n = s.length
        val cells = ArrayList<Cell>()
        val slot = IntArray(n + 1) { -1 }
        val slotRaised = BooleanArray(n + 1)
        var i = 0
        while (i < n) {
            val c = s[i]
            if (slot[i] < 0) { slot[i] = cells.size; slotRaised[i] = false }
            if (c == '^') {
                slot[i] = cells.size
                slotRaised[i] = false
                val g = scan(s, i)
                if (g == null) {
                    if (slot[i + 1] < 0) { slot[i + 1] = cells.size; slotRaised[i + 1] = true }
                    cells.add(Cell('□', true, true))
                    i += 1
                    continue
                }
                if (s[i + 1] == '(') { slot[i + 1] = cells.size; slotRaised[i + 1] = true }
                if (g.a == g.b) {
                    for (t in g.a..g.b) { slot[t] = cells.size; slotRaised[t] = true }
                    cells.add(Cell('□', true, true))
                } else {
                    val flat = flatten(s.substring(g.a, g.b))
                    val base = cells.size
                    for (idx in 0..(g.b - g.a)) {
                        slot[g.a + idx] = base + minOf(idx, flat.length)
                        slotRaised[g.a + idx] = true
                    }
                    for (ch in flat) cells.add(Cell(ch, true, false))
                }
                i = g.end
                continue
            }
            if (SUP.indexOf(c) >= 0) {
                var r = i
                while (r < n && SUP.indexOf(s[r]) >= 0) {
                    if (r > i) { slot[r] = cells.size; slotRaised[r] = true }
                    val nc = NORM[SUP.indexOf(s[r])]
                    cells.add(Cell(if (nc == '-') '−' else nc, true, false))
                    r++
                }
                slot[r] = cells.size
                slotRaised[r] = true
                i = r
                continue
            }
            cells.add(Cell(c, false, false))
            i++
        }
        if (slot[n] < 0) { slot[n] = cells.size; slotRaised[n] = false }

        val out = ArrayList<Piece>()
        val cur = if (cursor in 0..n) cursor else -1
        val at = if (cur >= 0) slot[cur] else -1
        val sb = StringBuilder()
        var rr = false
        var gg = false
        fun flush() {
            if (sb.isNotEmpty()) { out.add(Piece(sb.toString(), rr, gg)); sb.setLength(0) }
        }
        for (idx in 0..cells.size) {
            if (idx == at) { flush(); out.add(Piece("|", slotRaised[cur], false, true)) }
            if (idx < cells.size) {
                val cl = cells[idx]
                if (sb.isNotEmpty() && (cl.raised != rr || cl.ghost != gg)) flush()
                rr = cl.raised
                gg = cl.ghost
                sb.append(cl.ch)
            }
        }
        flush()
        return out
    }
}

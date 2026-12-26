package com.stepcalc.app.engine

import java.math.BigInteger

/** Shows how products and powers of sums are multiplied out: one line per multiplication. */
object ExpandTrace {
    private fun termsOf(e: Expr): List<Expr> = if (e is Add) e.ts else listOf(e)

    private fun sumOf(ts: List<Expr>): Expr = if (ts.size == 1) ts[0] else Add(ts)

    private fun rawProduct(a: Expr, b: Expr): List<Expr> = termsOf(a).flatMap { x -> termsOf(b).map { y -> Simp.simp(Mul(listOf(x, y))) } }

    private fun line(head: String, a: Expr, b: Expr, out: MutableList<String>): Expr {
        val raw = rawProduct(a, b)
        val rawE = sumOf(raw)
        val comb = Simp.simp(rawE)
        val sb = StringBuilder(head + " = ")
        if (raw.size <= 12 && rawE.str() != comb.str()) sb.append(rawE.str()).append(" = ")
        sb.append(comb.str())
        out.add(sb.toString())
        return comb
    }

    /** Expands e (already simplified) and appends the lines; the result equals Simp.expand(e) when the trace is complete. */
    fun run(e: Expr, out: MutableList<String>): Expr = when (e) {
        is Add -> Simp.simp(Add(e.ts.map { run(it, out) }))
        is Mul -> {
            val facs = e.fs.map { run(it, out) }
            var acc: Expr = facs[0]
            for (k in 1 until facs.size) {
                val b = facs[k]
                acc = if (acc is Add || b is Add) line(Mul(listOf(acc, b)).str(), acc, b, out) else Simp.simp(Mul(listOf(acc, b)))
            }
            acc
        }
        is Pow -> {
            val x = e.e
            val base = run(e.b, out)
            if (base is Add && x is Num && x.v.isInt && x.v.n >= BigInteger.valueOf(2) && x.v.n <= BigInteger.valueOf(8)) {
                var acc: Expr = base
                for (k in 2..x.v.n.toInt()) {
                    acc = line(Pow(base, num(k.toLong())).str() + " = " + Mul(listOf(base, acc)).str(), base, acc, out)
                }
                acc
            } else Simp.simp(Pow(base, x))
        }
        is Fn -> Simp.simp(Fn(e.name, run(e.a, out)))
        else -> e
    }

    /** Lines that show the expansion of e, or an empty list when there is nothing to show or the trace is not reliable. */
    fun lines(e: Expr, expanded: Expr): List<String> {
        return try {
            val out = ArrayList<String>()
            val r = run(Simp.simp(e), out)
            if (r.key() == expanded.key() && out.isNotEmpty()) out else emptyList()
        } catch (t: Throwable) {
            emptyList()
        }
    }
}

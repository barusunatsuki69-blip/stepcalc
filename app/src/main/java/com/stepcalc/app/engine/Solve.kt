package com.stepcalc.app.engine

import java.math.BigInteger

class Root(val exact: Expr?, val value: Double, val mult: Int = 1)

private fun par(r: Rational): String = if (r.sign < 0 || !r.isInt) "(" + fmtRat(r) + ")" else fmtRat(r)

fun primitive(p: Poly): Poly {
    if (p.isZero) return p
    val ic = PolyTools.intCoefs(p).first
    var g = BigInteger.ZERO
    for (k in ic) g = g.gcd(k)
    var q = Poly(ic.map { Rational.of(it.divide(g)) })
    if (q.lead.sign < 0) q = -q
    return q
}

object Numeric {
    fun roots(f: (Double) -> Double, lo: Double, hi: Double, n: Int): List<Double> {
        val out = ArrayList<Double>()
        val h = (hi - lo) / n
        var x0 = lo
        var f0 = f(x0)
        for (i in 1..n) {
            val x1 = lo + h * i
            val f1 = f(x1)
            if (f0.isFinite() && f1.isFinite()) {
                if (f0 == 0.0) add(out, x0)
                else if (f0 * f1 < 0) {
                    var a = x0
                    var b = x1
                    var fa = f0
                    for (k in 0 until 100) {
                        val m = (a + b) / 2
                        val fm = f(m)
                        if (fm == 0.0) { a = m; b = m; break }
                        if (fa * fm < 0) b = m else { a = m; fa = fm }
                    }
                    val r = (a + b) / 2
                    if (Math.abs(f(r)) < 1e-6 * (1 + Math.abs(f0) + Math.abs(f1))) add(out, r)
                }
            }
            x0 = x1
            f0 = f1
        }
        if (f0.isFinite() && f0 == 0.0) add(out, x0)
        return out
    }

    private fun add(l: MutableList<Double>, x: Double) {
        if (l.none { Math.abs(it - x) < 1e-7 }) l.add(x)
    }
}

object Ruffini {
    /** Text table for the synthetic division of coefficients (highest degree first) by (x - r). */
    fun table(c: List<BigInteger>, r: BigInteger): List<String> {
        val n = c.size
        val q = ArrayList<BigInteger>()
        val prods = ArrayList<BigInteger>()
        var carry = BigInteger.ZERO
        for (i in 0 until n) {
            val cur = if (i == 0) c[0] else c[i].add(carry)
            q.add(cur)
            carry = cur.multiply(r)
            prods.add(carry)
        }
        var w = 0
        for (x in c) w = maxOf(w, x.toString().length)
        for (x in q) w = maxOf(w, x.toString().length)
        for (x in prods) w = maxOf(w, x.toString().length)
        w += 2
        fun cell(s: String) = s.padStart(w)
        val pre = r.toString().length + 2
        val l1 = " ".repeat(pre) + c.joinToString("") { cell(it.toString()) }
        val l2 = "$r |" + cell("") + (0 until n - 1).joinToString("") { cell(prods[it].toString()) }
        val l3 = " ".repeat(pre) + "-".repeat(w * n)
        val l4 = " ".repeat(pre) + (0 until n - 1).joinToString("") { cell(q[it].toString()) } + " |" + q[n - 1].toString().padStart(w - 1)
        return listOf(l1, l2, l3, l4)
    }
}

class EqSolver(private val v: String, private val log: StepLog) {
    private fun vx(): Expr = Sym(v)

    // ------------------------------------------------------------ entry point

    fun run(lhs: Expr, rhs: Expr): Solution {
        log.add("s.given", listOf(v), listOf(lhs.str() + " = " + rhs.str()))
        val f = eSub(lhs, rhs)
        val rf = toRatFunc(f, v)
        if (rf == null) return numericFallback(f)
        val n = rf.first
        val d = rf.second
        if (n.isZero) {
            log.add("s.identity")
            return Solution(log.steps, listOf(Tx.title("a.all")))
        }
        val pl = toPoly(Simp.simp(lhs), v)
        val pr = toPoly(Simp.simp(rhs), v)
        if (d.deg == 0 && pl != null && pr != null && maxOf(pl.deg, pr.deg) == 1 && (pl - pr).deg == 1) return classicLinear(lhs, rhs, pl, pr)
        val nP = primitive(n)
        val rhsZero = Simp.simp(rhs) == ZERO
        var dP: Poly? = null
        if (d.deg > 0) {
            val dp = primitive(d)
            dP = dp
            val dRoots = try { EqSolver(v, StepLog()).solvePoly(dp) } catch (e: MathError) { null }
            val dStr = factorPoly(dp).toExpr(v).str()
            val lines = ArrayList<String>()
            lines.add("$dStr ≠ 0")
            if (dRoots != null && dRoots.isNotEmpty()) lines.add(dRoots.joinToString(",  ") { "$v ≠ " + (it.exact?.str() ?: fmtDouble(it.value, 8)) })
            log.add("s.cond", listOf(dStr), lines)
            log.add("s.rational", emptyList(), listOf("N($v) = 0", fromPoly(nP, v).str() + " = 0"))
        } else if (!rhsZero) {
            log.add("s.move", emptyList(), listOf(fromPoly(nP, v).str() + " = 0"))
        }
        val roots = solvePoly(nP) ?: run {
            log.add("s.identity")
            return Solution(log.steps, listOf(Tx.title("a.all")))
        }
        var good = roots
        if (dP != null) {
            val keep = ArrayList<Root>()
            val dl = ArrayList<String>()
            for (r in roots) {
                val dv = dP.evalD(r.value)
                val rs = (r.exact?.str() ?: fmtDouble(r.value, 8))
                if (Math.abs(dv) < 1e-9) {
                    log.add("s.reject", listOf(rs), listOf("D($rs) = 0"))
                } else {
                    keep.add(r)
                    dl.add("D($rs) ≠ 0")
                }
            }
            if (dl.isNotEmpty()) log.add("s.check", emptyList(), dl)
            good = keep
        }
        return finish(good)
    }

    private fun finish(roots: List<Root>): Solution {
        val ans = answerLines(roots)
        log.add("s.result", emptyList(), ans)
        return Solution(log.steps, ans)
    }

    private fun answerLines(roots: List<Root>): List<String> {
        if (roots.isEmpty()) return listOf(Tx.title("a.none"))
        return roots.map { r ->
            val ex = r.exact
            val sb = StringBuilder()
            if (ex != null) {
                sb.append("$v = ").append(ex.str())
                if (ex !is Num) sb.append(" ≈ ").append(fmtDouble(r.value, 8))
            } else sb.append("$v ≈ ").append(fmtDouble(r.value, 8))
            if (r.mult == 2) sb.append("  (" + Tx.title("a.double") + ")")
            else if (r.mult == 3) sb.append("  (" + Tx.title("a.triple") + ")")
            else if (r.mult > 3) sb.append("  (×" + r.mult + ")")
            sb.toString()
        }
    }

    private fun merge(rs: List<Root>): List<Root> {
        val out = ArrayList<Root>()
        for (r in rs.sortedBy { it.value }) {
            val last = out.lastOrNull()
            if (last != null && Math.abs(last.value - r.value) < 1e-9) out[out.size - 1] = Root(last.exact, last.value, last.mult + r.mult)
            else out.add(r)
        }
        return out
    }

    // ------------------------------------------------------------ linear

    private fun termOf(k: Rational): Expr = Mul(listOf(Num(k), vx()))

    private fun sumStr(ts: List<Expr>): String = if (ts.isEmpty()) "0" else if (ts.size == 1) ts[0].str() else Add(ts).str()

    private fun classicLinear(lhs: Expr, rhs: Expr, pl: Poly, pr: Poly): Solution {
        val a1 = pl[1]
        val b1 = pl[0]
        val a2 = pr[1]
        val b2 = pr[0]
        val sides = fromPoly(pl, v).str() + " = " + fromPoly(pr, v).str()
        if (sides != lhs.str() + " = " + rhs.str()) log.add("s.lin.sides", emptyList(), listOf(sides))
        val left = ArrayList<Expr>()
        val right = ArrayList<Expr>()
        if (!a1.isZero) left.add(termOf(a1))
        if (!a2.isZero) left.add(termOf(-a2))
        if (!b2.isZero) right.add(Num(b2))
        if (!b1.isZero) right.add(Num(-b1))
        val moved = sumStr(left) + " = " + sumStr(right)
        if (!b1.isZero || !a2.isZero) log.add("s.lin.move", listOf(v), listOf(moved))
        val k = a1 - a2
        val m = b2 - b1
        log.add("s.lin.combine", emptyList(), listOf(termOf(k).str() + " = " + fmtRat(m)))
        val sol = m / k
        val lines = ArrayList<String>()
        if (k != Rational.ONE) lines.add("$v = " + fmtRat(m) + "/" + par(k))
        lines.add("$v = " + fmtRat(sol))
        log.add("s.lin.div", listOf(v), lines)
        return finish(listOf(Root(Num(sol), sol.toDouble())))
    }

    private fun linear(p: Poly): List<Root> {
        val a = p[1]
        val b = p[0]
        val sol = -b / a
        log.add("s.lin.form", listOf(fmtRat(a), fmtRat(b)), listOf(termOf(a).str() + " + " + par(b) + " = 0", "$v = " + fmtRat(sol)))
        return listOf(Root(Num(sol), sol.toDouble()))
    }

    // ------------------------------------------------------------ polynomial dispatcher

    /** null = identity (every x); empty = no real solution */
    fun solvePoly(p: Poly): List<Root>? {
        if (p.isZero) return null
        if (p.deg == 0) {
            log.add("s.impossible", listOf(fmtRat(p[0])), listOf("0 = " + fmtRat(p[0])))
            return emptyList()
        }
        if (p.deg == 1) return linear(p)
        log.add("s.poly", listOf(p.deg.toString()), listOf(fromPoly(p, v).str() + " = 0"))
        return merge(if (p.deg == 2) quadratic(p) else highDegree(p))
    }

    // ------------------------------------------------------------ quadratic

    private fun quadratic(p: Poly): List<Root> {
        val a = p[2]
        val b = p[1]
        val c = p[0]
        log.add("s.quad.coef", listOf(fmtRat(a), fmtRat(b), fmtRat(c)), listOf("a = " + fmtRat(a) + ",  b = " + fmtRat(b) + ",  c = " + fmtRat(c)))
        if (b.isZero && c.isZero) {
            log.add("s.quad.mono", emptyList(), listOf(Mul(listOf(Num(a), Pow(vx(), num(2)))).str() + " = 0", "$v = 0"))
            return listOf(Root(ZERO, 0.0, 2))
        }
        if (c.isZero) {
            val r2 = -b / a
            val lin = fromPoly(Poly(listOf(b, a)), v).str()
            log.add("s.quad.spur", emptyList(), listOf("$v·($lin) = 0", "$v = 0   ∨   $lin = 0", "$v = 0   ∨   $v = " + fmtRat(r2)))
            return listOf(Root(ZERO, 0.0), Root(Num(r2), r2.toDouble()))
        }
        if (b.isZero) {
            val q = -c / a
            val lines = ArrayList<String>()
            lines.add(Pow(vx(), num(2)).str() + " = " + fmtRat(q))
            if (q.sign < 0) {
                lines.add(fmtRat(q) + " < 0")
                log.add("s.quad.pure", emptyList(), lines)
                return emptyList()
            }
            val sq = Simp.simp(Pow(Num(q), HALF))
            lines.add("$v = ±" + sq.str())
            log.add("s.quad.pure", emptyList(), lines)
            val sv = Math.sqrt(q.toDouble())
            return listOf(Root(Simp.simp(eNeg(sq)), -sv), Root(sq, sv))
        }
        val disc = b * b - Rational.of(4) * a * c
        log.add("s.quad.delta", emptyList(), listOf("Δ = b² - 4ac", "Δ = " + par(b) + "² - 4·" + par(a) + "·" + par(c) + " = " + fmtRat(disc)))
        if (disc.sign < 0) {
            log.add("s.quad.neg")
            return emptyList()
        }
        val twoA = a * Rational.of(2)
        if (disc.isZero) {
            val r = -b / twoA
            log.add("s.quad.zero", emptyList(), listOf("$v = -b/(2a) = " + fmtRat(-b) + "/" + par(twoA), "$v = " + fmtRat(r)))
            return listOf(Root(Num(r), r.toDouble(), 2))
        }
        val sq = Simp.simp(Pow(Num(disc), HALF))
        val sqv = Math.sqrt(disc.toDouble())
        val inv = Pow(Num(twoA), MINUS_ONE)
        val r1 = Simp.expand(Mul(listOf(Add(listOf(Num(-b), eNeg(sq))), inv)))
        val r2 = Simp.expand(Mul(listOf(Add(listOf(Num(-b), sq)), inv)))
        val v1 = (-b.toDouble() - sqv) / (2 * a.toDouble())
        val v2 = (-b.toDouble() + sqv) / (2 * a.toDouble())
        val roots = listOf(Root(r1, v1), Root(r2, v2)).sortedBy { it.value }
        log.add(
            "s.quad.pos", emptyList(),
            listOf("$v = (-b ± √Δ) / (2a)", "$v = (" + fmtRat(-b) + " ± " + sq.str() + ") / " + par(twoA), roots.joinToString("   ∨   ") { "$v = " + it.exact!!.str() })
        )
        return roots
    }

    // ------------------------------------------------------------ degree >= 3

    private fun highDegree(p: Poly): List<Root> {
        val n = p.deg
        var onlyEnds = true
        for (i in 1 until n) if (!p[i].isZero) onlyEnds = false
        if (onlyEnds) return binomial(p)
        var even = n % 2 == 0 && n >= 4
        for (i in 0..n) if (i % 2 == 1 && !p[i].isZero) even = false
        if (even) return biquad(p)
        return ruffiniPath(p)
    }

    private fun binomial(p: Poly): List<Root> {
        val n = p.deg
        val q = -p[0] / p[n]
        val absq = q.abs()
        val root = Simp.simp(Pow(Num(absq), Num(Rational.of(1, n.toLong()))))
        val rv = Math.pow(absq.toDouble(), 1.0 / n)
        log.add("s.pure", listOf(n.toString(), fmtRat(q)), listOf(Pow(vx(), num(n.toLong())).str() + " = " + fmtRat(q)))
        if (n % 2 == 1) {
            return if (q.sign >= 0) listOf(Root(root, rv)) else listOf(Root(Simp.simp(eNeg(root)), -rv))
        }
        if (q.sign < 0) return emptyList()
        return listOf(Root(Simp.simp(eNeg(root)), -rv), Root(root, rv))
    }

    private fun biquad(p: Poly): List<Root> {
        val m = p.deg / 2
        val q = Poly((0..m).map { p[2 * it] })
        log.add("s.biquad", emptyList(), listOf("t = " + Pow(vx(), num(2)).str(), fromPoly(q, "t").str() + " = 0"))
        log.depth++
        val tRoots = EqSolver("t", log).solvePoly(q) ?: emptyList()
        log.depth--
        val out = ArrayList<Root>()
        val back = ArrayList<String>()
        for (t in tRoots) {
            val tv = t.value
            val ts = t.exact?.str() ?: fmtDouble(tv, 8)
            if (Math.abs(tv) < 1e-12) {
                out.add(Root(ZERO, 0.0, 2 * t.mult))
                back.add("t = 0  →  $v = 0")
            } else if (tv > 0) {
                val ex = t.exact
                val sq = if (ex != null) Simp.simp(Pow(ex, HALF)) else null
                val sv = Math.sqrt(tv)
                out.add(Root(if (sq != null) Simp.simp(eNeg(sq)) else null, -sv, t.mult))
                out.add(Root(sq, sv, t.mult))
                back.add("t = $ts  →  $v = ±" + (sq?.str() ?: fmtDouble(sv, 8)))
            } else back.add("t = $ts < 0  →  ∅")
        }
        log.add("s.biquad.back", emptyList(), back)
        return out
    }

    private fun ruffiniReduce(p0: Poly, out: MutableList<Root>): Poly {
        var cur = primitive(p0)
        var k = 0
        while (cur.deg > 0 && cur[0].isZero) { cur = Poly(cur.c.drop(1)); k++ }
        if (k > 0) {
            val xk: Expr = if (k == 1) vx() else Pow(vx(), num(k.toLong()))
            log.add("s.common", emptyList(), listOf("P($v) = " + Mul(listOf(xk, fromPoly(cur, v))).str()))
            out.add(Root(ZERO, 0.0, k))
        }
        while (cur.deg >= 3) {
            val rts = PolyTools.rationalRoots(cur)
            if (rts.isEmpty()) break
            val r = rts[0]
            val lin = Poly(listOf(Rational.of(r.n.negate()), Rational.of(r.d)))
            val dm = cur.divMod(lin)
            val lines = ArrayList<String>()
            if (r.isInt) {
                val coefs = (cur.deg downTo 0).map { cur[it].n }
                lines.addAll(Ruffini.table(coefs, r.n))
            }
            lines.add("P($v) = " + Mul(listOf(fromPoly(lin, v), fromPoly(dm.first, v))).str())
            log.add(if (r.isInt) "s.ruffini" else "s.divide", listOf(fmtRat(r)), lines)
            out.add(Root(Num(r), r.toDouble()))
            cur = primitive(dm.first)
        }
        return cur
    }

    private fun ruffiniPath(p0: Poly): List<Root> {
        val out = ArrayList<Root>()
        val cur = ruffiniReduce(p0, out)
        log.add("s.factor", emptyList(), listOf("P($v) = " + factorPoly(p0).toExpr(v).str() + " = 0"))
        log.add("s.zeroprod", emptyList(), listOf(rootFactorsLine(out, cur)))
        when {
            cur.deg == 2 -> { log.depth++; out.addAll(quadratic(cur)); log.depth-- }
            cur.deg == 1 -> out.addAll(linear(cur))
            cur.deg >= 3 -> {
                log.add("s.numeric", listOf(v), listOf(fromPoly(cur, v).str() + " = 0"))
                var bound = 1.0
                for (i in 0 until cur.deg) bound = maxOf(bound, 1.0 + Math.abs((cur[i] / cur.lead).toDouble()))
                for (x in Numeric.roots({ cur.evalD(it) }, -bound, bound, 6000)) out.add(Root(null, x))
            }
        }
        return out
    }

    /** Logs the factorisation steps of p (common factor, Ruffini, special products). */
    fun factorSteps(p0: Poly) {
        val f0 = factorPoly(p0)
        if (f0.content != Rational.ONE) {
            log.add("s.common", emptyList(), listOf("P($v) = " + Mul(listOf(Num(f0.content), fromPoly(primitive(p0), v))).str()))
        }
        val out = ArrayList<Root>()
        val cur = ruffiniReduce(p0, out)
        if (cur.deg == 2) {
            val a = cur[2]
            val b = cur[1]
            val c = cur[0]
            val ra = Simp.simp(Pow(Num(a), HALF))
            val rc = if (c.sign < 0) Simp.simp(Pow(Num(-c), HALF)) else null
            if (b.isZero && rc != null && ra is Num && rc is Num) {
                val x = vx()
                log.add("f.diffsq", emptyList(), listOf(fromPoly(cur, v).str() + " = (" + Mul(listOf(ra, x)).str() + " - " + rc.str() + ")(" + Mul(listOf(ra, x)).str() + " + " + rc.str() + ")"))
            } else {
                val disc = b * b - Rational.of(4) * a * c
                val sq = if (disc.sign >= 0) Simp.simp(Pow(Num(disc), HALF)) else null
                if (sq is Num) {
                    log.depth++
                    quadratic(cur)
                    log.depth--
                } else log.add("f.irreducible", emptyList(), listOf(fromPoly(cur, v).str()))
            }
        } else if (cur.deg >= 3) log.add("f.irreducible", emptyList(), listOf(fromPoly(cur, v).str()))
    }

    private fun rootFactorsLine(found: List<Root>, rest: Poly): String {
        val parts = ArrayList<String>()
        for (r in found) {
            val ex = r.exact
            if (ex is Num && ex.v.isZero) parts.add("$v = 0")
            else if (ex != null) parts.add("$v = " + ex.str())
        }
        if (rest.deg >= 1) parts.add(fromPoly(rest, v).str() + " = 0")
        return parts.joinToString("   ∨   ")
    }

    // ------------------------------------------------------------ numeric fallback

    private fun numericFallback(f: Expr): Solution {
        log.add("s.numeric", listOf(v), listOf(f.str() + " = 0"))
        val fn = { x: Double -> try { f.eval(mapOf(v to x)) } catch (e: MathError) { Double.NaN } }
        val all = Numeric.roots(fn, -50.0, 50.0, 10000)
        val rs = all.sortedBy { Math.abs(it) }.take(12).sorted()
        val ans = ArrayList<String>()
        if (rs.isEmpty()) ans.add(Tx.title("a.none")) else rs.forEach { ans.add("$v ≈ " + fmtDouble(it, 8)) }
        if (all.size > rs.size) ans.add(Tx.title("a.more"))
        log.add("s.result", emptyList(), ans)
        return Solution(log.steps, ans, true)
    }
}

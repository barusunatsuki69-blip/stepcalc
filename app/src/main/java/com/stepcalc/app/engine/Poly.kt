package com.stepcalc.app.engine

import java.math.BigInteger

class Poly(coef: List<Rational>) {
    val c: List<Rational>

    init {
        var n = coef.size
        while (n > 0 && coef[n - 1].isZero) n--
        c = coef.subList(0, n).toList()
    }

    companion object {
        fun constant(r: Rational): Poly = Poly(listOf(r))
        val ZEROP = Poly(emptyList())
        val ONEP = Poly(listOf(Rational.ONE))
        val X = Poly(listOf(Rational.ZERO, Rational.ONE))

        fun gcd(a: Poly, b: Poly): Poly {
            var x = a
            var y = b
            while (!y.isZero) { val r = x.divMod(y).second; x = y; y = r }
            return if (x.isZero) x else x.monic()
        }
    }

    val deg: Int get() = c.size - 1
    val isZero: Boolean get() = c.isEmpty()
    val lead: Rational get() = c.last()
    operator fun get(i: Int): Rational = if (i >= 0 && i < c.size) c[i] else Rational.ZERO

    operator fun plus(o: Poly): Poly {
        val n = maxOf(c.size, o.c.size)
        return Poly((0 until n).map { this[it] + o[it] })
    }

    operator fun minus(o: Poly): Poly {
        val n = maxOf(c.size, o.c.size)
        return Poly((0 until n).map { this[it] - o[it] })
    }

    operator fun unaryMinus(): Poly = Poly(c.map { -it })

    operator fun times(o: Poly): Poly {
        if (isZero || o.isZero) return ZEROP
        val r = MutableList(c.size + o.c.size - 1) { Rational.ZERO }
        for (i in c.indices) for (j in o.c.indices) r[i + j] = r[i + j] + c[i] * o.c[j]
        return Poly(r)
    }

    fun scale(k: Rational): Poly = Poly(c.map { it * k })
    fun monic(): Poly = scale(lead.inv())

    fun pow(k: Int): Poly {
        var r = ONEP
        for (i in 0 until k) r = r * this
        return r
    }

    fun eval(x: Rational): Rational {
        var r = Rational.ZERO
        for (i in c.indices.reversed()) r = r * x + c[i]
        return r
    }

    fun evalD(x: Double): Double {
        var r = 0.0
        for (i in c.indices.reversed()) r = r * x + c[i].toDouble()
        return r
    }

    fun derivative(): Poly = Poly((1 until c.size).map { c[it] * Rational.of(it.toLong()) })

    fun divMod(d: Poly): Pair<Poly, Poly> {
        if (d.isZero) throw MathError("err.divzero")
        var r = this
        val q = MutableList(maxOf(0, c.size - d.c.size + 1)) { Rational.ZERO }
        while (!r.isZero && r.deg >= d.deg) {
            val k = r.lead / d.lead
            val sh = r.deg - d.deg
            q[sh] = k
            val sub = MutableList(sh + d.c.size) { Rational.ZERO }
            for (i in d.c.indices) sub[sh + i] = d.c[i] * k
            r = r - Poly(sub)
        }
        return Pair(Poly(q), r)
    }

    override fun equals(other: Any?): Boolean = other is Poly && c == other.c
    override fun hashCode(): Int = c.hashCode()
}

fun toPoly(e: Expr, v: String): Poly? { return when (e) {
    is Num -> Poly.constant(e.v)
    is Sym -> if (e.name == v) Poly.X else null
    is Cst -> null
    is Add -> {
        var r = Poly.ZEROP
        for (t in e.ts) { val p = toPoly(t, v) ?: return null; r = r + p }
        r
    }
    is Mul -> {
        var r = Poly.ONEP
        for (f in e.fs) { val p = toPoly(f, v) ?: return null; r = r * p }
        r
    }
    is Pow -> {
        val x = e.e
        if (x is Num && x.v.isInt && x.v.sign >= 0 && x.v.n.bitLength() < 7) {
            val b = toPoly(e.b, v) ?: return null
            b.pow(x.v.n.toInt())
        } else null
    }
    is Fn -> null
} }

fun fromPoly(p: Poly, v: String): Expr {
    if (p.isZero) return ZERO
    val x = Sym(v)
    val ts = ArrayList<Expr>()
    for (i in p.deg downTo 0) {
        val k = p[i]
        if (k.isZero) continue
        ts.add(
            when (i) {
                0 -> Num(k)
                1 -> if (k == Rational.ONE) x else Mul(listOf(Num(k), x))
                else -> if (k == Rational.ONE) Pow(x, num(i.toLong())) else Mul(listOf(Num(k), Pow(x, num(i.toLong()))))
            }
        )
    }
    return if (ts.size == 1) ts[0] else Add(ts)
}

object PolyTools {
    fun lcm(a: BigInteger, b: BigInteger): BigInteger = a.divide(a.gcd(b)).multiply(b)

    private fun divisors(n: BigInteger): List<BigInteger>? {
        val a = n.abs()
        if (a.signum() == 0 || a.bitLength() > 40) return null
        val x = a.toLong()
        val res = ArrayList<BigInteger>()
        var i = 1L
        while (i * i <= x) {
            if (x % i == 0L) {
                res.add(BigInteger.valueOf(i))
                if (i != x / i) res.add(BigInteger.valueOf(x / i))
            }
            i++
        }
        return res
    }

    /** integer coefficients proportional to p (denominators cleared) and the multiplier L (p*L = result) */
    fun intCoefs(p: Poly): Pair<List<BigInteger>, BigInteger> {
        var l = BigInteger.ONE
        for (k in p.c) l = lcm(l, k.d)
        return Pair(p.c.map { it.n.multiply(l.divide(it.d)) }, l)
    }

    fun rationalRoots(p0: Poly): List<Rational> {
        var p = p0
        val roots = ArrayList<Rational>()
        if (p.deg <= 0) return roots
        if (p[0].isZero) {
            roots.add(Rational.ZERO)
            while (p.deg > 0 && p[0].isZero) p = Poly(p.c.drop(1))
        }
        if (p.deg <= 0) return roots
        val ic = intCoefs(p).first
        val dA0 = divisors(ic.first()) ?: return roots
        val dAn = divisors(ic.last()) ?: return roots
        if (dA0.size.toLong() * dAn.size > 40000L) return roots
        val seen = HashSet<Rational>()
        for (pp in dA0) for (qq in dAn) for (sg in intArrayOf(1, -1)) {
            val r = Rational.of(pp.multiply(BigInteger.valueOf(sg.toLong())), qq)
            if (seen.add(r) && p.eval(r).isZero) roots.add(r)
        }
        return roots.sorted()
    }
}

class Factored(val content: Rational, val factors: List<Pair<Poly, Int>>) {
    fun toExpr(v: String): Expr {
        val fs = ArrayList<Expr>()
        if (content != Rational.ONE) fs.add(Num(content))
        for ((p, m) in factors) {
            val b = fromPoly(p, v)
            fs.add(if (m == 1) b else Pow(b, num(m.toLong())))
        }
        return when (fs.size) {
            0 -> ONE
            1 -> fs[0]
            else -> Mul(fs)
        }
    }
}

fun squareFree(p: Poly): List<Pair<Poly, Int>> {
    val dp = p.derivative()
    val a0 = Poly.gcd(p, dp)
    if (a0.deg <= 0) return listOf(Pair(p, 1))
    var b = p.divMod(a0).first
    var c = dp.divMod(a0).first
    var d = c - b.derivative()
    val res = ArrayList<Pair<Poly, Int>>()
    var i = 1
    while (b.deg > 0 && i < 64) {
        val a = Poly.gcd(b, d)
        if (a.deg > 0) res.add(Pair(a, i))
        b = b.divMod(a).first
        c = d.divMod(a).first
        d = c - b.derivative()
        i++
    }
    return res
}

/** Factor over Q: x^k, rational roots (Ruffini), repeated factors; irreducible leftovers kept whole. */
fun factorPoly(p0: Poly): Factored {
    if (p0.isZero) return Factored(Rational.ZERO, emptyList())
    val ic = PolyTools.intCoefs(p0)
    var g = BigInteger.ZERO
    for (k in ic.first) g = g.gcd(k)
    var cur = Poly(ic.first.map { Rational.of(it.divide(g)) })
    if (cur.lead.sign < 0) cur = -cur
    val xs = ArrayList<Pair<Poly, Int>>()
    val lins = ArrayList<Triple<Rational, Poly, Int>>()
    val others = ArrayList<Pair<Poly, Int>>()
    var xm = 0
    while (cur.deg > 0 && cur[0].isZero) { cur = Poly(cur.c.drop(1)); xm++ }
    if (xm > 0) xs.add(Pair(Poly.X, xm))
    if (cur.deg >= 1) {
        val sf = if (cur.deg >= 2) squareFree(cur) else listOf(Pair(cur, 1))
        for ((a, m) in sf) {
            var rest = primitive(a)
            while (rest.deg >= 1) {
                val rts = PolyTools.rationalRoots(rest)
                if (rts.isEmpty()) break
                val r = rts[0]
                val lin = Poly(listOf(Rational.of(r.n.negate()), Rational.of(r.d)))
                lins.add(Triple(r, lin, m))
                rest = primitive(rest.divMod(lin).first)
            }
            if (rest.deg >= 1) others.add(Pair(rest, m))
        }
    }
    lins.sortBy { it.first }
    val factors = ArrayList<Pair<Poly, Int>>()
    factors.addAll(xs)
    for (t in lins) factors.add(Pair(t.second, t.third))
    factors.addAll(others)
    var prod = Poly.ONEP
    for ((f, m) in factors) prod = prod * f.pow(m)
    return Factored(p0.lead / prod.lead, factors)
}

fun toRatFunc(e: Expr, v: String): Pair<Poly, Poly>? { return when (e) {
    is Num -> Pair(Poly.constant(e.v), Poly.ONEP)
    is Sym -> if (e.name == v) Pair(Poly.X, Poly.ONEP) else null
    is Add -> {
        var n = Poly.ZEROP
        var d = Poly.ONEP
        for (t in e.ts) {
            val r = toRatFunc(t, v) ?: return null
            n = n * r.second + r.first * d
            d = d * r.second
        }
        Pair(n, d)
    }
    is Mul -> {
        var n = Poly.ONEP
        var d = Poly.ONEP
        for (f in e.fs) {
            val r = toRatFunc(f, v) ?: return null
            n = n * r.first
            d = d * r.second
        }
        Pair(n, d)
    }
    is Pow -> {
        val x = e.e
        if (x is Num && x.v.isInt && x.v.n.bitLength() < 7) {
            val r = toRatFunc(e.b, v) ?: return null
            val k = x.v.n.toInt()
            if (k >= 0) Pair(r.first.pow(k), r.second.pow(k))
            else if (r.first.isZero) null
            else Pair(r.second.pow(-k), r.first.pow(-k))
        } else null
    }
    else -> null
} }

/** Normalised numerator / denominator (coprime, integer coefficients, positive leading denominator). */
fun ratParts(e: Expr, v: String): Pair<Poly, Poly>? {
    val r = toRatFunc(e, v) ?: return null
    if (r.second.isZero) return null
    if (r.first.isZero) return Pair(Poly.ZEROP, Poly.ONEP)
    val g = Poly.gcd(r.first, r.second)
    var n = r.first.divMod(g).first
    var d = r.second.divMod(g).first
    var l = BigInteger.ONE
    for (k in n.c) l = PolyTools.lcm(l, k.d)
    for (k in d.c) l = PolyTools.lcm(l, k.d)
    n = n.scale(Rational.of(l))
    d = d.scale(Rational.of(l))
    var gg = BigInteger.ZERO
    for (k in n.c) gg = gg.gcd(k.n)
    for (k in d.c) gg = gg.gcd(k.n)
    if (gg.signum() != 0 && gg != BigInteger.ONE) {
        n = n.scale(Rational.of(BigInteger.ONE, gg))
        d = d.scale(Rational.of(BigInteger.ONE, gg))
    }
    if (d.lead.sign < 0) { n = -n; d = -d }
    return Pair(n, d)
}

private fun flat(e: Expr): List<Expr> = if (e is Mul) e.fs else listOf(e)

/** Final presentation form of an answer: expanded polynomial, or numerator / factored denominator. */
fun finalForm(e: Expr): Expr {
    val s = Simp.simp(e)
    val vars = s.syms()
    if (vars.size != 1) return s
    val v = vars.first()
    val rp = ratParts(s, v) ?: return cancelAgainstDenominator(s)
    val n = rp.first
    val d = rp.second
    if (n.isZero) return ZERO
    if (d.deg == 0) return fromPoly(n.scale(d[0].inv()), v)
    val den = factorPoly(d).toExpr(v)
    return Mul(flat(fromPoly(n, v)) + Pow(den, MINUS_ONE))
}

/** Fully factored form (numerator and denominator) when the expression is a rational function. */
fun factoredForm(e: Expr): Expr {
    val s = Simp.simp(e)
    val vars = s.syms()
    if (vars.size != 1) return finalForm(e)
    val v = vars.first()
    val rp = ratParts(s, v) ?: return finalForm(e)
    val n = rp.first
    val d = rp.second
    if (n.isZero) return ZERO
    if (d.deg == 0) return factorPoly(n.scale(d[0].inv())).toExpr(v)
    val num = factorPoly(n).toExpr(v)
    val den = factorPoly(d).toExpr(v)
    if (num == ONE) return Pow(den, MINUS_ONE)
    return Mul(flat(num) + Pow(den, MINUS_ONE))
}

private fun expOf(t: Expr, key: String): Rational? {
    val fs = if (t is Mul) t.fs else listOf(t)
    for (f in fs) {
        if (f is Pow && f.b.key() == key) { val x = f.e; return if (x is Num) x.v else null }
        if (f !is Pow && f.key() == key) return Rational.ONE
    }
    return Rational.ZERO
}

private fun pullBases(a: Add, bases: Map<String, Expr>): Expr {
    var terms: List<Expr> = a.ts
    val common = ArrayList<Expr>()
    for ((key, base) in bases) {
        var mn: Rational? = null
        var ok = true
        for (t in terms) {
            val x = expOf(t, key)
            if (x == null) { ok = false; break }
            if (mn == null || x < mn) mn = x
        }
        if (!ok || mn == null || mn.sign <= 0) continue
        val m = mn
        terms = terms.map { Simp.simp(Mul(listOf(it, Pow(base, Num(-m))))) }
        common.add(Simp.simp(Pow(base, Num(m))))
    }
    if (common.isEmpty()) return a
    return Mul(common + Add(terms))
}

/** (x - 2x ln x) / x^4  ->  (1 - 2 ln x) / x^3 : pull common factors out of numerators when the denominator has them. */
fun cancelAgainstDenominator(s: Expr): Expr {
    if (s !is Mul) return s
    val bases = LinkedHashMap<String, Expr>()
    for (f in s.fs) if (f is Pow && f.e is Num && (f.e as Num).v.sign < 0) bases[f.b.key()] = f.b
    if (bases.isEmpty()) return s
    var changed = false
    val nf = s.fs.map { f ->
        if (f is Add) { val r = pullBases(f, bases); if (r !== f) changed = true; r } else f
    }
    return if (changed) Simp.simp(Mul(nf)) else s
}

package com.stepcalc.app.engine

import java.math.BigInteger

object Simp {
    private val TWO_BI: BigInteger = BigInteger.valueOf(2)

    fun simp(e0: Expr): Expr {
        var e = step(e0)
        for (k in 0 until 5) {
            val n = step(e)
            if (n == e) return n
            e = n
        }
        return e
    }

    private fun step(e: Expr): Expr = when (e) {
        is Num, is Sym, is Cst -> e
        is Add -> simpAdd(e.ts.map { step(it) })
        is Mul -> simpMul(e.fs.map { step(it) })
        is Pow -> simpPow(step(e.b), step(e.e))
        is Fn -> simpFn(e.name, step(e.a))
    }

    fun weight(e: Expr): Double = when (e) {
        is Num -> 0.0
        is Sym -> 1.0
        is Cst -> 0.0
        is Fn -> 0.5
        is Pow -> { val x = e.e; if (x is Num) weight(e.b) * x.v.toDouble() else 0.75 }
        is Mul -> e.fs.sumOf { weight(it) }
        is Add -> e.ts.maxOf { weight(it) }
    }

    fun splitCoef(t: Expr): Pair<Rational, Expr> {
        if (t is Mul && t.fs.size >= 2) {
            val f = t.fs[0]
            if (f is Num) {
                val rest = t.fs.drop(1)
                return Pair(f.v, if (rest.size == 1) rest[0] else Mul(rest))
            }
        }
        return Pair(Rational.ONE, t)
    }

    fun withCoef(c: Rational, k: Expr): Expr = when {
        c == Rational.ONE -> k
        k is Mul -> Mul(listOf<Expr>(Num(c)) + k.fs)
        else -> Mul(listOf(Num(c), k))
    }

    private val TERM_ORDER = Comparator<Expr> { a, b ->
        val wa = weight(a)
        val wb = weight(b)
        if (wa != wb) wb.compareTo(wa) else splitCoef(a).second.key().compareTo(splitCoef(b).second.key())
    }

    private fun rank(f: Expr): Int = when {
        f is Cst -> 1
        f is Sym -> 2
        f is Pow && f.b is Sym -> 2
        f is Fn -> 3
        f is Pow && f.b is Fn -> 3
        f is Pow && f.b is Cst -> 4
        f is Add -> 5
        f is Pow && f.b is Add -> 5
        else -> 6
    }

    private fun baseKey(f: Expr): String = if (f is Pow) f.b.key() else f.key()

    private val FACTOR_ORDER = Comparator<Expr> { a, b ->
        val ra = rank(a)
        val rb = rank(b)
        if (ra != rb) ra.compareTo(rb)
        else {
            val c = baseKey(a).compareTo(baseKey(b))
            if (c != 0) c else a.key().compareTo(b.key())
        }
    }

    private fun simpAdd(ts0: List<Expr>): Expr {
        val flat = ArrayList<Expr>()
        fun addTerm(t: Expr) {
            if (t is Add) t.ts.forEach { addTerm(it) }
            else if (t is Mul && t.fs.size == 2 && t.fs[0] is Num && t.fs[1] is Add) {
                val c = (t.fs[0] as Num).v
                (t.fs[1] as Add).ts.forEach { addTerm(simpMul(listOf(Num(c), it))) }
            } else flat.add(t)
        }
        ts0.forEach { addTerm(it) }
        var const = Rational.ZERO
        val map = LinkedHashMap<String, Pair<Expr, Rational>>()
        for (t in flat) {
            if (t is Num) { const = const + t.v; continue }
            val sp = splitCoef(t)
            val key = sp.second.key()
            val old = map[key]
            map[key] = if (old == null) Pair(sp.second, sp.first) else Pair(sp.second, old.second + sp.first)
        }
        val out = ArrayList<Expr>()
        for (p in map.values) if (!p.second.isZero) out.add(withCoef(p.second, p.first))
        if (!const.isZero) out.add(Num(const))
        out.sortWith(TERM_ORDER)
        return when (out.size) {
            0 -> ZERO
            1 -> out[0]
            else -> Add(out)
        }
    }

    private fun simpMul(fs0: List<Expr>): Expr {
        var coef = Rational.ONE
        val flat = ArrayList<Expr>()
        for (f in fs0) if (f is Mul) flat.addAll(f.fs) else flat.add(f)
        val bases = LinkedHashMap<String, Pair<Expr, Expr>>()
        for (f in flat) {
            if (f is Num) { coef = coef * f.v; continue }
            val b: Expr
            val ex: Expr
            if (f is Pow) { b = f.b; ex = f.e } else { b = f; ex = ONE }
            val k = b.key()
            val old = bases[k]
            bases[k] = if (old == null) Pair(b, ex) else Pair(b, simpAdd(listOf(old.second, ex)))
        }
        if (coef.isZero) return ZERO
        val out = ArrayList<Expr>()
        var again = false
        for (p in bases.values) {
            val f = simpPow(p.first, p.second)
            if (f is Num) coef = coef * f.v
            else if (f is Mul) { again = true; out.addAll(f.fs) }
            else out.add(f)
        }
        if (coef.isZero) return ZERO
        if (again) return simpMul(listOf<Expr>(Num(coef)) + out)
        out.sortWith(FACTOR_ORDER)
        return when {
            out.isEmpty() -> Num(coef)
            coef == Rational.ONE && out.size == 1 -> out[0]
            coef == Rational.ONE -> Mul(out)
            else -> Mul(listOf<Expr>(Num(coef)) + out)
        }
    }

    private fun isEvenInt(x: Expr): Boolean = x is Num && x.v.isInt && x.v.n.mod(TWO_BI).signum() == 0

    private fun simpPow(b: Expr, ex: Expr): Expr {
        if (ex is Num) {
            val r = ex.v
            if (r.isZero) return ONE
            if (r == Rational.ONE) return b
            if (b is Num) return numPow(b.v, r)
            if (b is Pow && r.isInt) return simpPow(b.b, simpMul(listOf(b.e, ex)))
            if (b is Mul && r.isInt) return simpMul(b.fs.map { simpPow(it, ex) })
            if (b is Fn && b.name == "abs" && r.isInt && r.n.mod(TWO_BI).signum() == 0) return simpPow(b.a, ex)
            if (b is Pow && isEvenInt(b.e) && r.d == TWO_BI) {
                val m = (b.e as Num).v * r
                return simpPow(simpFn("abs", b.b), Num(m))
            }
        }
        if (b is Num && b.v == Rational.ONE) return ONE
        if (b is Num && b.v.isZero && ex is Num && ex.v.sign > 0) return ZERO
        if (b is Cst && b.name == "e" && ex is Fn && ex.name == "ln") return ex.a
        return Pow(b, ex)
    }

    private fun iroot(x: BigInteger, q: Int): BigInteger? {
        if (x.signum() == 0) return BigInteger.ZERO
        if (x.bitLength() > 900) return null
        val g = Math.round(Math.pow(x.toDouble(), 1.0 / q))
        for (c in longArrayOf(g - 1, g, g + 1)) {
            if (c >= 0) { val bc = BigInteger.valueOf(c); if (bc.pow(q) == x) return bc }
        }
        return null
    }

    /** n = a^2 * m with m squarefree (n small enough for Long) */
    private fun sqrtParts(n: BigInteger): Pair<Long, Long>? {
        if (n.bitLength() > 60) return null
        var rest = n.toLong()
        var a = 1L
        var m = 1L
        var p = 2L
        while (p * p <= rest) {
            var c = 0
            while (rest % p == 0L) { rest /= p; c++ }
            for (k in 0 until c / 2) a *= p
            if (c % 2 == 1) m *= p
            p++
            if (p > 3_000_000L) return null
        }
        m *= rest
        return Pair(a, m)
    }

    fun numPow(b: Rational, ex: Rational): Expr {
        if (ex.isInt) {
            val k = ex.toLongOrNull()
            if (k == null || Math.abs(k) > 2000) return Pow(Num(b), Num(ex))
            if (b.isZero && k < 0) throw MathError("err.divzero")
            return Num(b.pow(k.toInt()))
        }
        if (b.sign < 0 || ex.d.bitLength() > 7 || ex.n.bitLength() > 10) return Pow(Num(b), Num(ex))
        val q = ex.d.toInt()
        val p = ex.n.toInt()
        val rn = iroot(b.n, q)
        val rd = iroot(b.d, q)
        if (rn != null && rd != null) return Num(Rational.of(rn, rd).pow(p))
        if (q == 2) {
            val s = if (p > 0) 1 else -1
            val whole = (p - s) / 2
            val sq = sqrtOf(b, s) ?: return Pow(Num(b), Num(ex))
            return if (whole == 0) sq else simpMul(listOf(Num(b.pow(whole)), sq))
        }
        return Pow(Num(b), Num(ex))
    }

    /** b^(s/2) for s = +1 or -1, b > 0 rational */
    private fun sqrtOf(b: Rational, s: Int): Expr? {
        // sqrt(n/d) = sqrt(n d)/d ; 1/sqrt(n/d) = sqrt(n d)/n
        val nd = b.n.multiply(b.d)
        val parts = sqrtParts(nd) ?: return null
        val a = parts.first
        val m = parts.second
        val denom = if (s > 0) b.d else b.n
        val coef = Rational.of(BigInteger.valueOf(a), denom)
        val root: Expr = Pow(num(m), HALF)
        if (m == 1L) return Num(coef)
        return if (coef == Rational.ONE) root else Mul(listOf(Num(coef), root))
    }

    private val ODD = setOf("sin", "tan", "cot", "asin", "atan", "sinh", "tanh", "csc", "sgn")
    private val EVEN = setOf("cos", "cosh", "abs", "sec")

    private fun isNegLead(a: Expr): Boolean =
        (a is Num && a.v.sign < 0) || (a is Mul && a.fs[0].let { it is Num && it.v.sign < 0 })

    fun simpFn(n: String, a: Expr): Expr {
        if (a is Num) {
            val v = a.v
            when (n) {
                "sin", "tan", "asin", "atan", "sinh", "tanh" -> if (v.isZero) return ZERO
                "cos", "cosh" -> if (v.isZero) return ONE
                "ln" -> if (v == Rational.ONE) return ZERO
                "lg" -> if (v == Rational.ONE) return ZERO
                "abs" -> return Num(v.abs())
                "sgn" -> return num(v.sign.toLong())
                "fact" -> if (v.isInt && v.sign >= 0 && v.n.bitLength() < 8) {
                    var r = BigInteger.ONE
                    for (k in 2..v.n.toInt()) r = r.multiply(BigInteger.valueOf(k.toLong()))
                    return Num(Rational.of(r))
                }
            }
        }
        if (n == "ln" && a is Cst && a.name == "e") return ONE
        if (n == "ln" && a is Pow && a.b is Cst && (a.b as Cst).name == "e") return a.e
        if (n in ODD && isNegLead(a)) return simpMul(listOf(MINUS_ONE, simpFn(n, simpMul(listOf(MINUS_ONE, a)))))
        if (n in EVEN && isNegLead(a)) return simpFn(n, simpMul(listOf(MINUS_ONE, a)))
        if (n == "abs" && a is Pow && isEvenInt(a.e)) return a
        if (n == "abs" && a is Fn && a.name == "abs") return a
        return Fn(n, a)
    }

    // ---------- expansion ----------

    fun expand(e0: Expr): Expr = simp(expd(simp(e0)))

    private fun terms(e: Expr): List<Expr> = if (e is Add) e.ts else listOf(e)

    private fun expd(e: Expr): Expr = when (e) {
        is Add -> Add(e.ts.map { expd(it) })
        is Mul -> {
            var acc: List<Expr> = listOf(ONE)
            var ok = true
            for (f in e.fs) {
                val ft = terms(expd(f))
                if (acc.size * ft.size > 4000) { ok = false; break }
                acc = acc.flatMap { a -> ft.map { b -> simp(Mul(listOf(a, b))) } }
            }
            if (ok) Add(acc) else e
        }
        is Pow -> {
            val x = e.e
            if (x is Num && x.v.isInt && x.v.sign > 0 && x.v.n < BigInteger.valueOf(40)) {
                val base = expd(e.b)
                var acc: Expr = base
                for (k in 1 until x.v.n.toInt()) acc = simp(expd(Mul(listOf(acc, base))))
                acc
            } else Pow(expd(e.b), e.e)
        }
        is Fn -> Fn(e.name, expd(e.a))
        else -> e
    }
}

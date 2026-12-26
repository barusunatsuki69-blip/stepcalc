package com.stepcalc.app.engine

import java.math.BigInteger

class MathError(val key: String, vararg val args: String) : Exception(key)

sealed class Expr
data class Num(val v: Rational) : Expr()
data class Sym(val name: String) : Expr()
data class Cst(val name: String) : Expr()
data class Add(val ts: List<Expr>) : Expr()
data class Mul(val fs: List<Expr>) : Expr()
data class Pow(val b: Expr, val e: Expr) : Expr()
data class Fn(val name: String, val a: Expr) : Expr()

fun num(n: Long): Num = Num(Rational.of(n))
fun numR(n: Long, d: Long): Num = Num(Rational.of(n, d))
val ZERO: Expr = num(0)
val ONE: Expr = num(1)
val MINUS_ONE: Expr = num(-1)
val PI: Expr = Cst("pi")
val EULER: Expr = Cst("e")
val INF: Expr = Cst("inf")
val HALF: Expr = numR(1, 2)

fun eAdd(vararg t: Expr): Expr = Add(t.toList())
fun eMul(vararg t: Expr): Expr = Mul(t.toList())
fun eNeg(a: Expr): Expr = Mul(listOf(MINUS_ONE, a))
fun eSub(a: Expr, b: Expr): Expr = Add(listOf(a, eNeg(b)))
fun eDiv(a: Expr, b: Expr): Expr = Mul(listOf(a, Pow(b, MINUS_ONE)))
fun ePow(a: Expr, k: Long): Expr = Pow(a, num(k))
fun eSqrt(a: Expr): Expr = Pow(a, HALF)

fun Expr.has(v: String): Boolean = when (this) {
    is Num -> false
    is Cst -> false
    is Sym -> name == v
    is Add -> ts.any { it.has(v) }
    is Mul -> fs.any { it.has(v) }
    is Pow -> b.has(v) || e.has(v)
    is Fn -> a.has(v)
}

fun Expr.syms(out: MutableSet<String> = linkedSetOf()): MutableSet<String> {
    when (this) {
        is Sym -> out.add(name)
        is Add -> ts.forEach { it.syms(out) }
        is Mul -> fs.forEach { it.syms(out) }
        is Pow -> { b.syms(out); e.syms(out) }
        is Fn -> a.syms(out)
        else -> {}
    }
    return out
}

fun Expr.key(): String = when (this) {
    is Num -> "N$v"
    is Sym -> "S$name"
    is Cst -> "C$name"
    is Add -> "A(" + ts.joinToString(",") { it.key() } + ")"
    is Mul -> "M(" + fs.joinToString(",") { it.key() } + ")"
    is Pow -> "P(" + b.key() + "," + e.key() + ")"
    is Fn -> "F$name(" + a.key() + ")"
}

object Fmt {
    var italian: Boolean = true

    fun fnName(n: String): String = if (italian) when (n) {
        "sin" -> "sen"
        "tan" -> "tg"
        "cot" -> "cotg"
        "asin" -> "arcsen"
        "acos" -> "arccos"
        "atan" -> "arctg"
        "sinh" -> "senh"
        "tanh" -> "tgh"
        "csc" -> "cosec"
        else -> n
    } else when (n) {
        "asin" -> "arcsin"
        "acos" -> "arccos"
        "atan" -> "arctan"
        else -> n
    }
}

fun fmtRat(r: Rational): String = if (r.isInt) r.n.toString() else r.n.toString() + "/" + r.d.toString()

fun fmtDouble(x: Double, digits: Int = 10): String {
    if (x.isNaN()) return "NaN"
    if (x.isInfinite()) return if (x > 0) "∞" else "-∞"
    if (x == 0.0) return "0"
    val ax = Math.abs(x)
    val s = if (ax >= 1e15 || ax < 1e-9) String.format(java.util.Locale.ROOT, "%." + (digits - 1) + "e", x)
    else java.math.BigDecimal(x).round(java.math.MathContext(digits)).stripTrailingZeros().toPlainString()
    return if (Fmt.italian) s.replace('.', ',') else s
}

private const val SUPS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

private fun rootSign(q: BigInteger): String? = when (q) {
    BigInteger.valueOf(2) -> "√"
    BigInteger.valueOf(3) -> "∛"
    BigInteger.valueOf(4) -> "∜"
    else -> null
}

private fun isAtom(e: Expr): Boolean = when (e) {
    is Num -> e.v.isInt && e.v.sign >= 0
    is Sym, is Cst, is Fn -> true
    else -> false
}

private fun simpleDen(x: Expr): Boolean {
    if (isAtom(x)) return true
    if (x is Pow && x.e is Num) {
        val r = (x.e as Num).v
        if (r.sign > 0 && !r.isInt && r.n == BigInteger.ONE && rootSign(r.d) != null) return true
        if (r.isInt && r.sign > 0 && (isAtom(x.b) || x.b is Add || x.b is Mul)) return true
    }
    return false
}

fun isNegTerm(e: Expr): Boolean = when (e) {
    is Num -> e.v.sign < 0
    is Mul -> { val f = e.fs[0]; f is Num && f.v.sign < 0 }
    else -> false
}

fun posPart(e: Expr): Expr = when (e) {
    is Num -> Num(-e.v)
    is Mul -> {
        val c = (e.fs[0] as Num).v
        val rest = e.fs.drop(1)
        val nc = -c
        if (nc == Rational.ONE) { if (rest.size == 1) rest[0] else Mul(rest) } else Mul(listOf<Expr>(Num(nc)) + rest)
    }
    else -> e
}

fun Expr.str(): String = pr(this, 0)

/** Text of the expression as an operand: p = 2 for a factor of a product, 3 for the base of a power. */
fun Expr.strP(p: Int): String = pr(this, p)

private fun pr(e: Expr, p: Int): String = when (e) {
    is Num -> { val s = fmtRat(e.v); if (p >= 3 && (e.v.sign < 0 || !e.v.isInt)) "($s)" else s }
    is Sym -> e.name
    is Cst -> when (e.name) { "pi" -> "π"; "inf" -> "∞"; else -> e.name }
    is Fn -> if (e.name == "abs") "|" + pr(e.a, 0) + "|" else Fmt.fnName(e.name) + "(" + pr(e.a, 0) + ")"
    is Add -> {
        val sb = StringBuilder()
        e.ts.forEachIndexed { i, t ->
            if (i == 0) sb.append(pr(t, 0))
            else if (isNegTerm(t)) sb.append(" - ").append(pr(posPart(t), 1))
            else sb.append(" + ").append(pr(t, 1))
        }
        if (p >= 2) "($sb)" else sb.toString()
    }
    is Mul -> prMul(e, p)
    is Pow -> prPow(e, p)
}

private fun joinParts(cn: BigInteger, parts: List<String>): String {
    if (parts.isEmpty()) return cn.toString()
    val head = if (cn == BigInteger.ONE) parts[0]
    else if (parts[0][0].isDigit()) cn.toString() + "·" + parts[0]
    else cn.toString() + parts[0]
    val sb = StringBuilder(head)
    for (i in 1 until parts.size) {
        val prev = parts[i - 1]
        val q = parts[i]
        val fnCall = prev.endsWith(")") && prev.isNotEmpty() && prev[0].isLetter()
        val implicit = q.startsWith("(") && prev.isNotEmpty() && !fnCall && !prev.contains('^') && !prev.startsWith("√") && !prev.startsWith("∛") && !prev.startsWith("∜") &&
            (prev.endsWith(")") || prev.last().isLetterOrDigit() || SUPS.indexOf(prev.last()) >= 0)
        sb.append(if (implicit) "" else "·").append(q)
    }
    return sb.toString()
}

private fun prMul(e: Mul, p: Int): String {
    var coef = Rational.ONE
    val nf = ArrayList<Expr>()
    val df = ArrayList<Expr>()
    for (f in e.fs) {
        if (f is Num) coef = coef * f.v
        else if (f is Pow && f.e is Num && (f.e as Num).v.sign < 0) {
            val k = -(f.e as Num).v
            df.add(if (k == Rational.ONE) f.b else Pow(f.b, Num(k)))
        } else nf.add(f)
    }
    val neg = coef.sign < 0
    if (neg) coef = -coef
    val cn = coef.n
    val cd = coef.d
    val numStr = joinParts(cn, nf.map { pr(it, 2) })
    var s = numStr
    if (cd != BigInteger.ONE || df.isNotEmpty()) {
        val multi = (if (cd != BigInteger.ONE) 1 else 0) + df.size > 1
        val dstr = joinParts(cd, df.map { pr(it, if (multi) 2 else 1) })
        val simple = !multi && (df.isEmpty() || simpleDen(df[0]))
        s = numStr + "/" + (if (simple) dstr else "($dstr)")
    }
    val body = (if (neg) "-" else "") + s
    return if (p >= 3 || (p == 2 && neg)) "($body)" else body
}

private fun prDen(x: Expr): String = if (simpleDen(x)) pr(x, 2) else "(" + pr(x, 0) + ")"

private fun prPow(e: Pow, p: Int): String {
    val ex = e.e
    val s: String
    if (ex is Num && ex.v.sign < 0) {
        val k = -ex.v
        val d: Expr = if (k == Rational.ONE) e.b else Pow(e.b, Num(k))
        s = "1/" + prDen(d)
    } else if (ex is Num && !ex.v.isInt && rootSign(ex.v.d) != null) {
        val inner: Expr = if (ex.v.n == BigInteger.ONE) e.b else Pow(e.b, Num(Rational.of(ex.v.n)))
        s = rootSign(ex.v.d)!! + (if (isAtom(inner)) pr(inner, 3) else "(" + pr(inner, 0) + ")")
    } else if (ex is Num && ex.v.isInt) {
        s = pr(e.b, 3) + ex.v.n.toString().map { SUPS[it - '0'] }.joinToString("")
    } else {
        s = pr(e.b, 3) + "^" + (if (isAtom(ex)) pr(ex, 3) else "(" + pr(ex, 0) + ")")
    }
    return if (p >= 3) "($s)" else s
}

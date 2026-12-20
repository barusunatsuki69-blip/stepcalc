package com.stepcalc.app.engine

fun Expr.eval(env: Map<String, Double> = emptyMap(), deg: Boolean = false): Double = when (this) {
    is Num -> v.toDouble()
    is Sym -> env[name] ?: throw MathError("err.unknownvar", name)
    is Cst -> when (name) { "pi" -> Math.PI; "e" -> Math.E; else -> Double.POSITIVE_INFINITY }
    is Add -> { var s = 0.0; for (t in ts) s += t.eval(env, deg); s }
    is Mul -> { var s = 1.0; for (f in fs) s *= f.eval(env, deg); s }
    is Pow -> {
        val bv = b.eval(env, deg)
        val ev = e.eval(env, deg)
        val ee = e
        if (bv < 0 && ee is Num && !ee.v.isInt && ee.v.d.testBit(0)) {
            val r = Math.pow(-bv, ev)
            if (ee.v.n.testBit(0)) -r else r
        } else Math.pow(bv, ev)
    }
    is Fn -> evalFn(name, a.eval(env, deg), deg)
}

private fun conv(y: Double, deg: Boolean): Double = if (deg) Math.toDegrees(y) else y

fun evalFn(n: String, x: Double, deg: Boolean): Double {
    val r = if (deg) Math.toRadians(x) else x
    return when (n) {
        "sin" -> Math.sin(r)
        "cos" -> Math.cos(r)
        "tan" -> Math.tan(r)
        "cot" -> 1.0 / Math.tan(r)
        "sec" -> 1.0 / Math.cos(r)
        "csc" -> 1.0 / Math.sin(r)
        "asin" -> conv(Math.asin(x), deg)
        "acos" -> conv(Math.acos(x), deg)
        "atan" -> conv(Math.atan(x), deg)
        "sinh" -> Math.sinh(x)
        "cosh" -> Math.cosh(x)
        "tanh" -> Math.tanh(x)
        "ln" -> Math.log(x)
        "lg" -> Math.log10(x)
        "abs" -> Math.abs(x)
        "sgn" -> Math.signum(x)
        "fact" -> factorial(x)
        else -> Double.NaN
    }
}

private fun factorial(x: Double): Double {
    if (x < 0 || x != Math.floor(x) || x > 170) return Double.NaN
    var r = 1.0
    for (k in 2..x.toInt()) r *= k
    return r
}

/** Snap tiny floating point noise (sin(pi) = 1e-16) to zero. */
fun cleanNum(x: Double): Double = if (Math.abs(x) < 1e-13) 0.0 else x

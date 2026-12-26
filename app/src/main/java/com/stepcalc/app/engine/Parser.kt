package com.stepcalc.app.engine

class Parser private constructor(src: String) {
    private val s: String = normalize(src)
    private var i = 0

    companion object {
        val FUNS: Map<String, String> = mapOf(
            "arcsin" to "asin", "arcsen" to "asin", "asin" to "asin",
            "arccos" to "acos", "acos" to "acos",
            "arctan" to "atan", "arctg" to "atan", "atan" to "atan",
            "sinh" to "sinh", "senh" to "sinh", "cosh" to "cosh", "tanh" to "tanh", "tgh" to "tanh",
            "sin" to "sin", "sen" to "sin", "cos" to "cos", "tan" to "tan", "tg" to "tan",
            "cotg" to "cot", "cot" to "cot", "ctg" to "cot", "sec" to "sec", "cosec" to "csc", "csc" to "csc",
            "ln" to "ln", "log" to "log", "lg" to "lg", "exp" to "exp", "sqrt" to "sqrt", "radq" to "sqrt",
            "cbrt" to "cbrt", "abs" to "abs", "sgn" to "sgn"
        )
        private val NAMES: List<String> = FUNS.keys.sortedByDescending { it.length }
        private const val SUPCH = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁽⁾ⁿˣʸ"
        private const val SUPNORM = "0123456789+-()nxy"

        fun normalize(x: String): String {
            val sb = StringBuilder()
            var k = 0
            while (k < x.length) {
                val c = x[k]
                if (SUPCH.indexOf(c) >= 0) {
                    val run = StringBuilder()
                    while (k < x.length && SUPCH.indexOf(x[k]) >= 0) { run.append(SUPNORM[SUPCH.indexOf(x[k])]); k++ }
                    val r = run.toString()
                    if (r.all { it.isDigit() }) sb.append('^').append(r) else sb.append("^(").append(r).append(')')
                    continue
                }
                when (c) {
                    '−', '–', '—' -> sb.append('-')
                    '×', '·', '⋅', '∙' -> sb.append('*')
                    '÷' -> sb.append('/')
                    'π' -> sb.append("pi")
                    '∞' -> sb.append("inf")
                    '[', '{' -> sb.append('(')
                    ']', '}' -> sb.append(')')
                    else -> sb.append(c)
                }
                k++
            }
            return sb.toString().replace("**", "^").replace(Regex("(?<=\\d),(?=\\d)"), ".")
        }

        fun parse(src: String): Expr = Parser(src).parseAll()

        fun parseEquation(src: String): Pair<Expr, Expr>? {
            val k = src.indexOf('=')
            if (k < 0) return null
            return Pair(parse(src.substring(0, k)), parse(src.substring(k + 1)))
        }
    }

    private fun peek(): Char = if (i < s.length) s[i] else '\u0000'
    private fun skip() { while (i < s.length && s[i] == ' ') i++ }
    private fun startsPrimary(c: Char): Boolean = c.isLetter() || c.isDigit() || c == '(' || c == '√' || c == '∛' || c == '∜' || c == '.'

    private fun parseAll(): Expr {
        if (s.isBlank()) throw MathError("err.empty")
        val e = additive()
        skip()
        if (i < s.length) throw MathError("err.syntax", s.substring(i))
        return e
    }

    private fun additive(): Expr {
        val ts = ArrayList<Expr>()
        ts.add(term())
        while (true) {
            skip()
            val c = peek()
            if (c == '+') { i++; ts.add(term()) }
            else if (c == '-') { i++; ts.add(eNeg(term())) }
            else break
        }
        return if (ts.size == 1) ts[0] else Add(ts)
    }

    private fun term(): Expr {
        val fs = ArrayList<Expr>()
        fs.add(unary())
        while (true) {
            skip()
            val c = peek()
            if (c == '*') { i++; fs.add(unary()) }
            else if (c == '/') { i++; fs.add(Pow(unary(), MINUS_ONE)) }
            else if (startsPrimary(c)) fs.add(unary())
            else break
        }
        return if (fs.size == 1) fs[0] else Mul(fs)
    }

    private fun unary(): Expr {
        skip()
        val c = peek()
        if (c == '-') { i++; return eNeg(unary()) }
        if (c == '+') { i++; return unary() }
        return power()
    }

    private fun power(): Expr {
        val base = postfix()
        skip()
        if (peek() == '^') { i++; return Pow(base, unary()) }
        return base
    }

    private fun postfix(): Expr {
        var e = primary()
        while (true) {
            skip()
            val c = peek()
            if (c == '!') { i++; e = Fn("fact", e) }
            else if (c == '%') { i++; e = Mul(listOf(e, Pow(num(100), MINUS_ONE))) }
            else break
        }
        return e
    }

    private fun primary(): Expr {
        skip()
        val c = peek()
        if (c.isDigit() || c == '.') return number()
        if (c == '(') {
            i++
            val e = additive()
            skip()
            if (peek() == ')') i++ else if (i < s.length) throw MathError("err.syntax", s.substring(i))
            return e
        }
        if (c == '|') {
            i++
            val e = additive()
            skip()
            if (peek() == '|') i++ else if (i < s.length) throw MathError("err.syntax", s.substring(i))
            return Fn("abs", e)
        }
        if (c == '√') { i++; return Pow(primary(), HALF) }
        if (c == '∛') { i++; return Pow(primary(), numR(1, 3)) }
        if (c == '∜') { i++; return Pow(primary(), numR(1, 4)) }
        if (c.isLetter()) return ident()
        throw MathError("err.syntax", if (i < s.length) s.substring(i) else "")
    }

    private fun number(): Expr {
        val st = i
        while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
        val txt = s.substring(st, i)
        return Num(Rational.parse(txt) ?: throw MathError("err.syntax", txt))
    }

    private fun ident(): Expr {
        if (s.startsWith("pi", i)) { i += 2; return PI }
        if (s.startsWith("inf", i)) { i += 3; return INF }
        for (nm in NAMES) {
            if (s.startsWith(nm, i)) { i += nm.length; return applyFn(FUNS[nm]!!) }
        }
        val ch = s[i]
        i++
        return if (ch == 'e') EULER else Sym(ch.toString())
    }

    private fun applyFn(canon: String): Expr {
        skip()
        val args = ArrayList<Expr>()
        if (peek() == '(') {
            i++
            args.add(additive())
            skip()
            while (peek() == ';') { i++; args.add(additive()); skip() }
            if (peek() == ')') i++ else if (i < s.length) throw MathError("err.syntax", s.substring(i))
        } else {
            args.add(if (peek() == '-') { i++; eNeg(power()) } else power())
        }
        val a = args[0]
        return when (canon) {
            "sqrt" -> Pow(a, HALF)
            "cbrt" -> Pow(a, numR(1, 3))
            "exp" -> Pow(EULER, a)
            "log" -> if (args.size >= 2) Mul(listOf(Fn("ln", a), Pow(Fn("ln", args[1]), MINUS_ONE))) else Fn("ln", a)
            else -> Fn(canon, a)
        }
    }
}

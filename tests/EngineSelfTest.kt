import com.stepcalc.app.engine.*

// Self-test for the math engine. Run (see HANDOFF.md):
//   kotlinc app/src/main/java/com/stepcalc/app/engine/*.kt tests/EngineSelfTest.kt -d out.jar
//   java -Dfile.encoding=UTF-8 -cp out.jar:kotlinc/lib/kotlin-stdlib.jar EngineSelfTestKt
// Derivatives are checked against finite differences, equation roots by substitution; every step key must exist in Tx.

fun same(a: Double, b: Double) = Math.abs(a - b) <= 1e-5 * (1 + Math.abs(a))
val xs = listOf(0.4, 0.7, 1.3, 2.6, -0.5, -1.7)

fun checkKeys(sol: Solution, bad: MutableList<String>) {
    for (st in sol.steps) if (!Tx.has(st.key)) bad.add("missing key " + st.key)
}

fun main() {
    Fmt.italian = false
    val missing = ArrayList<String>()
    var bad = 0
    println("=== DERIVATIVES ===")
    for (s in listOf("3x^4-2sin(x)+5", "x^2*sin(x)", "(x^2+1)/(x-1)", "sqrt(x)", "1/x", "e^(2x)", "ln(x^2+1)", "x*e^x", "sin(x)^2", "cos(3x+1)",
        "tan(x)", "atan(x)", "x^x", "2^x", "(x+1)^3/(x-2)^2", "sqrt(1-x^2)", "asin(x/2)", "ln(sin(x))", "x/ln(x)", "abs(x)", "(2x+1)^5",
        "sin(x)cos(x)", "1/(x^2+1)", "x^3-3x^2+2", "sec(x)", "ln(x)/x^2", "e^(-x^2)", "x^(1/3)", "5", "3x", "(x+1)(x-1)(x+2)", "cosh(x)*x", "lg(x)", "1/sqrt(x)")) {
        try {
            val e = Parser.parse(s)
            val sol = Engine.derive(s)
            checkKeys(sol, missing)
            val dres = Parser.parse(sol.answers.last().substringAfter("= "))
            var ok = true
            for (x in xs) {
                val f0 = e.eval(mapOf("x" to x))
                if (f0.isNaN() || f0.isInfinite()) continue
                val h = 1e-6
                val num = (e.eval(mapOf("x" to x + h)) - e.eval(mapOf("x" to x - h))) / (2 * h)
                val ex = dres.eval(mapOf("x" to x))
                if (num.isNaN() || num.isInfinite()) continue
                if (!same(num, ex)) ok = false
            }
            if (!ok) bad++
            println("%s %-20s -> %s   [%d steps]".format(if (ok) "ok " else "BAD", s, sol.answers[0], sol.steps.size))
        } catch (t: Throwable) { bad++; println("EXC $s -> $t"); t.printStackTrace() }
    }
    println("=== SOLVE ===")
    for (s in listOf("3x-2=2x+7", "2(x-3)+4=x+1", "x^2-5x+6=0", "x^2+x+1=0", "2x^2-8=0", "x^2-4x=0", "x^2=0", "x^3-6x^2+11x-6=0", "x^4-5x^2+6=0",
        "x^4-5x^2+4=0", "x^3=8", "x^3=5", "1/x+1/(x-1)=2", "(x^2-1)/(x-1)=0", "x/(x-2)=1/(x-2)", "x^3+x=0", "6x^2+5x-4=0", "x^2-2x-1=0",
        "x^5-x=0", "x^2=2", "(x+1)^2=4", "x(x-1)(x+2)=0", "sin(x)=0.5", "e^x=2", "2x+3=2x+5", "2x+3=3+2x", "x/2+x/3=5", "x^3-x^2-x+1=0", "x^4=16", "3x^2-x=0",
        "x^3-3x+1=0", "(x-1)^2(x+3)=0", "x^6-1=0", "5=2x+1")) {
        try {
            val sol = Engine.solve(s)
            checkKeys(sol, missing)
            val eq = Parser.parseEquation(s)!!
            val f = eSub(eq.first, eq.second)
            var ok = true
            for (a in sol.answers) {
                val r = a.substringAfter("= ", "").substringBefore(" ≈").substringBefore("  (")
                val rr = if (a.contains("≈")) a.substringAfter("≈ ").substringBefore("  (").trim().toDoubleOrNull() else null
                val value = rr ?: (try { Parser.parse(r).eval() } catch (t: Throwable) { Double.NaN })
                if (!value.isNaN()) { val fv = f.eval(mapOf("x" to value)); if (Math.abs(fv) > 1e-5 * (1 + Math.abs(value))) ok = false }
            }
            if (!ok) bad++
            println("%s %-22s -> %s   [%d steps]".format(if (ok) "ok " else "BAD", s, sol.answers.joinToString(" ; "), sol.steps.size))
        } catch (t: MathError) { println("ERR %-22s -> %s".format(s, t.key)) }
        catch (t: Throwable) { bad++; println("EXC $s -> $t"); t.printStackTrace() }
    }
    println("=== FACTOR ===")
    for (s in listOf("x^3-6x^2+11x-6", "2x^3-3x^2-2x", "x^4-1", "x^2+x+1", "6x^2+5x-4", "x^3+x", "4x^2-9", "x^5-x", "2x^2-2", "x^2-2", "x^2-5x+6", "-x^2+4")) {
        try {
            val sol = Engine.factor(s)
            checkKeys(sol, missing)
            println("factor %-18s = %s   [%d steps]".format(s, sol.answers[0], sol.steps.size))
        } catch (t: Throwable) { bad++; println("EXC $s -> $t"); t.printStackTrace() }
    }
    println("=== CALC ===")
    for (s in listOf("400/64", "1/3", "sqrt(8)", "2^10", "sin(30)", "0.1+0.2", "5!", "ln(e^2)", "1/0", "sqrt(-1)", "2^0.5*2^0.5", "50%*80", "10/4")) {
        try { println("calc %-14s = %s".format(s, Engine.calc(s, true).answers.joinToString(" | "))) } catch (t: MathError) { println("calc %-14s ERR %s".format(s, t.key)) } catch (t: Throwable) { println("EXC $s $t") }
    }
    bad += extraTests(missing)
    println("missing keys: " + missing.distinct())
    println("bad=$bad")
}

// ---------------------------------------------------------------- build 2: raised exponents, narration, instantiated rules

fun chk(name: String, cond: Boolean, detail: String = ""): Int {
    if (!cond) println("FAIL $name $detail")
    return if (cond) 0 else 1
}

fun showPieces(s: String, cursor: Int = -1): String = Raise.pieces(s, cursor).joinToString("") {
    when {
        it.cursor -> if (it.raised) "¦" else "|"
        it.ghost -> "⟦□⟧"
        it.raised -> "⟦" + it.text + "⟧"
        else -> it.text
    }
}

fun printed(s: String): String = Simp.simp(Parser.parse(s)).str()

fun stepsOf(sol: Solution): List<Step> = sol.steps.filter { it.key != "s.given" && it.key != "s.result" }

fun allLines(sol: Solution): List<String> = sol.steps.flatMap { it.math }

fun extraTests(missing: MutableList<String>): Int {
    var bad = 0
    Fmt.italian = false
    println("=== RAISED EXPONENTS ===")
    val raise = listOf(
        "2^2" to "2⟦2⟧", "2^910" to "2⟦910⟧", "x^2+1" to "x⟦2⟧+1", "x^-2" to "x⟦−2⟧", "x^(n+1)" to "x⟦n+1⟧",
        "e^(2x)+1" to "e⟦2x⟧+1", "x^" to "x⟦□⟧", "x^(" to "x⟦□⟧", "2^(1/5)" to "2⟦1/5⟧", "x²" to "x⟦2⟧", "x⁻¹" to "x⟦−1⟧",
        "x^sin(x)" to "x⟦sin(x)⟧", "x^2y" to "x⟦2⟧y", "2^(3^4)" to "2⟦3⁴⟧", "2^1000+1" to "2⟦1000⟧+1", "(x+1)^2" to "(x+1)⟦2⟧", "2⁹¹⁰" to "2⟦910⟧"
    )
    for ((src, want) in raise) {
        val got = showPieces(src)
        bad += chk("raise '$src'", got == want, "got '$got' want '$want'")
    }
    bad += chk("cursor inside exponent", showPieces("2^910", 4) == "2⟦91⟧¦⟦0⟧", showPieces("2^910", 4))
    bad += chk("cursor before caret", showPieces("2^9", 1) == "2|⟦9⟧", showPieces("2^9", 1))
    bad += chk("cursor after caret", showPieces("2^9", 2) == "2¦⟦9⟧", showPieces("2^9", 2))
    bad += chk("cursor at end of exponent", showPieces("x^2", 3) == "x⟦2⟧¦", showPieces("x^2", 3))
    bad += chk("cursor after dangling caret", showPieces("2^", 2) == "2¦⟦□⟧", showPieces("2^", 2))
    bad += chk("cursor at start", showPieces("2^9", 0) == "|2⟦9⟧", showPieces("2^9", 0))
    bad += chk("cursor after group", showPieces("x^(n+1)+2", 7) == "x⟦n+1⟧|+2", showPieces("x^(n+1)+2", 7))
    val rnd = java.util.Random(12345)
    val alpha = "0123456789x^()+-*/n²"
    var fuzz = 0
    for (t in 0 until 3000) {
        val sb = StringBuilder()
        repeat(rnd.nextInt(14)) { sb.append(alpha[rnd.nextInt(alpha.length)]) }
        val str = sb.toString()
        for (c in -1..str.length) {
            val ps = Raise.pieces(str, c)
            if (ps.any { it.text.contains('^') }) fuzz++
            val cur = ps.count { it.cursor }
            if (c >= 0 && cur != 1) fuzz++
            if (c < 0 && cur != 0) fuzz++
        }
    }
    bad += chk("raise fuzz: no caret on screen, one cursor", fuzz == 0, "$fuzz violations")

    println("=== PARSER / PRINTER ===")
    fun ev(s: String, vararg kv: Pair<String, Double>): Double = Parser.parse(s).eval(mapOf(*kv))
    bad += chk("parse x⁻¹", same(ev("x⁻¹", "x" to 2.0), 0.5))
    bad += chk("parse 2⁻³", same(ev("2⁻³"), 0.125))
    bad += chk("parse e⁻ˣ", same(ev("e⁻ˣ", "x" to 1.0), Math.exp(-1.0)))
    bad += chk("parse xⁿ⁺¹", same(ev("xⁿ⁺¹", "x" to 2.0, "n" to 2.0), 8.0))
    bad += chk("parse 2⁹¹⁰", Math.abs(ev("2⁹¹⁰") / Math.pow(2.0, 910.0) - 1) < 1e-9)
    bad += chk("parse ∛8", same(ev("∛8"), 2.0))
    bad += chk("parse ∜16", same(ev("∜16"), 2.0))
    bad += chk("parse 2∛x", same(ev("2∛x", "x" to 27.0), 6.0))
    val prints = listOf(
        "x^200" to "x²⁰⁰", "x^(1/3)" to "∛x", "x^(1/4)" to "∜x", "x^(3/2)" to "√(x³)", "x^(2/3)" to "∛(x²)", "x^(1/5)" to "x^(1/5)",
        "x^(-1/3)" to "1/∛x", "(x+1)^(1/3)" to "∛(x + 1)", "x^300*x^20" to "x³²⁰"
    )
    for ((src, want) in prints) {
        val got = printed(src)
        bad += chk("print '$src'", got == want, "got '$got' want '$want'")
        val a = Parser.parse(src).eval(mapOf("x" to 2.3))
        val b = Parser.parse(got).eval(mapOf("x" to 2.3))
        bad += chk("round trip '$src'", same(a, b), "$a vs $b")
    }
    bad += chk("calc x^200 answer", Engine.calc("x^200", true).answers[0] == "x²⁰⁰", Engine.calc("x^200", true).answers[0])

    println("=== NARRATION ===")
    val s1 = Engine.solve("2x+4=0")
    bad += chk("2x+4=0 keys", stepsOf(s1).map { it.key } == listOf("s.lin.move", "s.lin.div"), stepsOf(s1).map { it.key }.toString())
    bad += chk("2x+4=0 lines", stepsOf(s1).flatMap { it.math } == listOf("2x = -4", "x = -4/2", "x = -2"), stepsOf(s1).flatMap { it.math }.toString())
    bad += chk("2x+4=0 answer", s1.answers == listOf("x = -2"), s1.answers.toString())
    val s2 = Engine.solve("2(x-3)+4=x+1")
    bad += chk("2(x-3)+4=x+1 keys", stepsOf(s2).map { it.key } == listOf("s.lin.expand", "s.lin.sides", "s.lin.move", "s.lin.combine"), stepsOf(s2).map { it.key }.toString())
    bad += chk("2(x-3)+4=x+1 lines", stepsOf(s2).flatMap { it.math } == listOf("2x - 6 + 4 = x + 1", "2x - 2 = x + 1", "2x - x = 1 + 2", "x = 3"), stepsOf(s2).flatMap { it.math }.toString())
    val s3 = Engine.solve("x+4=0")
    bad += chk("x+4=0 is one step", stepsOf(s3).map { it.key } == listOf("s.lin.move") && stepsOf(s3)[0].math == listOf("x = -4"), stepsOf(s3).map { it.key }.toString())
    val s4 = Engine.solve("3x+2x=10")
    bad += chk("3x+2x=10 keys", stepsOf(s4).map { it.key } == listOf("s.lin.sides", "s.lin.div") && s4.answers == listOf("x = 2"), stepsOf(s4).map { it.key }.toString())
    for (ita in listOf(false, true)) {
        Fmt.italian = ita
        for (inp in listOf("2x+4=0", "2(x-3)+4=x+1", "x^2-5x+6=0", "x^2+x+1=0", "x^2-4x=0", "2x^2-8=0", "x^3-6x^2+11x-6=0", "1/x+1/(x-1)=2", "x/(x-2)=1/(x-2)", "x^4-5x^2+4=0", "x^3=8", "x^3-3x+1=0", "2x+3=2x+5", "2x+3=3+2x", "sin(x)=0.5")) {
            val sol = Engine.solve(inp)
            checkKeys(sol, missing)
            val blank = stepsOf(sol).filter { it.note.isBlank() }.map { it.key }
            bad += chk("notes ita=$ita solve $inp", blank.isEmpty(), blank.toString())
        }
        for (inp in listOf("x^2*e^x", "(x^2+1)/(x-1)", "sin(3x)", "(3x+1)^5", "x^x", "2^x", "sqrt(x)", "ln(x)/x^2", "3x^4-2sin(x)+5")) {
            val sol = Engine.derive(inp)
            checkKeys(sol, missing)
            val blank = sol.steps.filter { it.note.isBlank() && it.key != "d.given" && it.key != "d.result" }.map { it.key }
            bad += chk("notes ita=$ita derive $inp", blank.isEmpty(), blank.toString())
        }
        for (inp in listOf("x^3-6x^2+11x-6", "4x^2-9", "2x^2-2", "x^2+x+1")) {
            val sol = Engine.factor(inp)
            checkKeys(sol, missing)
            val blank = sol.steps.filter { it.note.isBlank() && it.key != "f.given" }.map { it.key }
            bad += chk("notes ita=$ita factor $inp", blank.isEmpty(), blank.toString())
        }
    }
    Fmt.italian = true
    val it1 = Engine.solve("2x+4=0")
    bad += chk("italian note", stepsOf(it1)[0].note.contains("passa a destra e diventa"), stepsOf(it1)[0].note)
    Fmt.italian = false

    println("=== RULES WITH THE REAL EXPRESSION ===")
    bad += chk("product rule instantiated", "D[x²·e^x] = D[x²]·e^x + x²·D[e^x]" in allLines(Engine.derive("x^2*e^x")), allLines(Engine.derive("x^2*e^x")).toString())
    bad += chk("chain rule instantiated", "D[sin(3x)] = cos(3x)·D[3x]" in allLines(Engine.derive("sin(3x)")), allLines(Engine.derive("sin(3x)")).toString())
    bad += chk("power chain instantiated", "D[(3x + 1)⁵] = 5·(3x + 1)⁴·D[3x + 1]" in allLines(Engine.derive("(3x+1)^5")), allLines(Engine.derive("(3x+1)^5")).toString())
    bad += chk("quotient instantiated", "D[(x² + 1)/(x - 1)] = (D[x² + 1]·(x - 1) - (x² + 1)·D[x - 1]) / (x - 1)²" in allLines(Engine.derive("(x^2+1)/(x-1)")), allLines(Engine.derive("(x^2+1)/(x-1)")).toString())
    bad += chk("power rule shows the exponent", "D[x²] = 2·x^(2 - 1) = 2x" in allLines(Engine.derive("x^2")), allLines(Engine.derive("x^2")).toString())
    val ex3 = Engine.expand("(x+1)^3")
    bad += chk("expand (x+1)^3 shows each power", "(x + 1)² = (x + 1)(x + 1) = x² + x + x + 1 = x² + 2x + 1" in allLines(ex3) &&
        "(x + 1)³ = (x + 1)(x² + 2x + 1) = x³ + 2x² + x + x² + 2x + 1 = x³ + 3x² + 3x + 1" in allLines(ex3), allLines(ex3).toString())
    val ex2 = Engine.expand("(2x-3)(x+4)")
    bad += chk("expand binomials", "(2x - 3)(x + 4) = 2x² + 8x - 3x - 12 = 2x² + 5x - 12" in allLines(ex2) && ex2.answers == listOf("2x² + 5x - 12"), allLines(ex2).toString())
    val sf = Engine.simplify("(x^2-1)/(x-1)")
    bad += chk("simplify fraction steps", sf.steps.map { it.key } == listOf("m.given", "m.fraction.factor", "m.fraction.cancel") && sf.answers == listOf("x + 1"), sf.steps.map { it.key }.toString())
    val sd = Engine.simplify("(x+1)^2-(x-1)^2")
    bad += chk("simplify shows the expansions", sd.steps.map { it.key } == listOf("m.given", "m.expand") && sd.steps[1].math.size >= 3 && sd.answers == listOf("4x"), sd.steps.map { it.key }.toString() + sd.answers)
    for (src in listOf("(x+1)^3", "(2x-3)(x+4)", "(x-2)^2(x+1)", "(x+1)^2-(x-1)^2", "3(x+2)", "(x^2-1)/(x-1)", "(x^2-4)/(x^2-5x+6)")) {
        for (sol in listOf(Engine.expand(src), Engine.simplify(src))) {
            checkKeys(sol, missing)
            val a = Parser.parse(src).eval(mapOf("x" to 1.7))
            val b = Parser.parse(sol.answers.last().substringAfter("= ")).eval(mapOf("x" to 1.7))
            bad += chk("expand/simplify value '$src'", same(a, b), "$a vs ${sol.answers}")
        }
    }
    Fmt.italian = false
    return bad
}

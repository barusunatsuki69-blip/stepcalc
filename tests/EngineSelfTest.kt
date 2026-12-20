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
    println("missing keys: " + missing.distinct())
    println("bad=$bad")
}

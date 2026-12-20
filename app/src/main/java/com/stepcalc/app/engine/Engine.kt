package com.stepcalc.app.engine

object Engine {
    private fun pickVar(e: Expr): String {
        val s = e.syms()
        return if (s.contains("x")) "x" else (s.firstOrNull() ?: "x")
    }

    /** Main answer first, optional exact form second. */
    fun calc(input: String, deg: Boolean): Solution {
        val e = Parser.parse(input)
        if (e.syms().isNotEmpty()) return Solution(emptyList(), listOf(finalForm(e).str()))
        val sm = Simp.simp(e)
        val value = cleanNum(e.eval(emptyMap(), deg))
        if (value.isNaN()) throw MathError("err.undefined")
        val answers = ArrayList<String>()
        if (sm is Num) {
            if (sm.v.isInt) answers.add(fmtRat(sm.v))
            else {
                answers.add(fmtDouble(sm.v.toDouble()))
                answers.add("= " + fmtRat(sm.v))
            }
        } else {
            answers.add(fmtDouble(value))
            if (sm.str() != e.str()) answers.add("= " + sm.str())
        }
        return Solution(emptyList(), answers)
    }

    fun derive(input: String, order: Int = 1): Solution {
        val e = Parser.parse(input)
        return Calculus.derivative(e, pickVar(e), order)
    }

    fun solve(input: String): Solution {
        val eq = Parser.parseEquation(input) ?: Pair(Parser.parse(input), ZERO)
        val syms = LinkedHashSet<String>()
        eq.first.syms(syms)
        eq.second.syms(syms)
        if (syms.isEmpty()) throw MathError("err.novar")
        val v = if (syms.contains("x")) "x" else syms.first()
        if (syms.any { it != v }) throw MathError("err.params")
        return EqSolver(v, StepLog()).run(eq.first, eq.second)
    }

    fun simplify(input: String): Solution {
        val e = Parser.parse(input)
        val log = StepLog()
        log.add("m.given", emptyList(), listOf(e.str()))
        val ex = Simp.expand(e)
        val ff = finalForm(e)
        var last = e.str()
        if (ex.str() != last && ex.str() != ff.str()) { log.add("m.expand", emptyList(), listOf(ex.str())); last = ex.str() }
        if (ff.str() != last) log.add("m.simplify", emptyList(), listOf(ff.str()))
        return Solution(log.steps, listOf(ff.str()))
    }

    fun expand(input: String): Solution {
        val e = Parser.parse(input)
        val log = StepLog()
        log.add("m.given", emptyList(), listOf(e.str()))
        val ex = Simp.expand(e)
        val ff = finalForm(ex)
        if (ex.str() != e.str()) log.add("m.expand", emptyList(), listOf(ex.str()))
        if (ff.str() != ex.str()) log.add("m.collect", emptyList(), listOf(ff.str()))
        return Solution(log.steps, listOf(ff.str()))
    }

    fun factor(input: String): Solution {
        val e = Parser.parse(input)
        val syms = e.syms()
        if (syms.size != 1) throw MathError("err.nofactor")
        val v = syms.first()
        val p = toPoly(Simp.simp(e), v) ?: throw MathError("err.nofactor")
        if (p.deg < 1) throw MathError("err.nofactor")
        val log = StepLog()
        log.add("f.given", emptyList(), listOf(fromPoly(p, v).str()))
        EqSolver(v, log).factorSteps(p)
        val fac = factorPoly(p).toExpr(v)
        return Solution(log.steps, listOf(fac.str()))
    }
}

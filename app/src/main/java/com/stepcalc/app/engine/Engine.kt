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

    private fun isFraction(s: Expr, v: String): Boolean {
        if (s !is Mul) return false
        var hasDen = false
        for (f in s.fs) {
            if (f is Pow && f.e is Num && (f.e as Num).v.isInt && (f.e as Num).v.sign < 0) {
                if (toPoly(f.b, v) == null) return false
                hasDen = true
            } else if (toPoly(f, v) == null) return false
        }
        return hasDen
    }

    /** Factor-and-cancel steps for a single algebraic fraction; returns true when the fraction was fully handled. */
    private fun fractionSteps(e: Expr, log: StepLog): Boolean {
        val s = Simp.simp(e)
        val vars = s.syms()
        if (vars.size != 1) return false
        val v = vars.first()
        if (!isFraction(s, v)) return false
        val rf = toRatFunc(s, v) ?: return false
        if (rf.second.deg < 1 || rf.first.isZero) return false
        val g = Poly.gcd(rf.first, rf.second)
        if (g.deg < 1) return false
        val num0 = factorPoly(rf.first).toExpr(v)
        val den0 = factorPoly(rf.second).toExpr(v)
        val gStr = factorPoly(g).toExpr(v).str()
        log.add("m.fraction.factor", emptyList(), listOf(Mul(listOf(num0, Pow(den0, MINUS_ONE))).str()),
            L("Scomponiamo il numeratore e il denominatore: ${factorPoly(rf.first).toExpr(v).str()} sopra e ${factorPoly(rf.second).toExpr(v).str()} sotto.",
                "Factor the numerator and the denominator: ${factorPoly(rf.first).toExpr(v).str()} on top and ${factorPoly(rf.second).toExpr(v).str()} below."))
        val cf = factoredForm(e)
        val ff = finalForm(e)
        val lines = ArrayList<String>()
        lines.add(cf.str())
        if (ff.str() != cf.str()) lines.add(ff.str())
        log.add("m.fraction.cancel", emptyList(), lines,
            L("Il fattore $gStr compare sia sopra sia sotto: lo semplifichiamo.", "The factor $gStr appears both above and below: we cancel it."))
        return true
    }

    private fun expandNote(trace: List<String>): String =
        if (trace.isNotEmpty()) L("Moltiplichiamo ogni termine di un fattore per ogni termine dell'altro, poi sommiamo i termini simili.",
            "Multiply every term of one factor by every term of the other, then add the like terms.")
        else L("Sviluppiamo i prodotti.", "Expand the products.")

    private fun expandLines(trace: List<String>, ex: Expr): List<String> {
        if (trace.isEmpty()) return listOf(ex.str())
        return if (trace.last().endsWith(ex.str())) trace else trace + ex.str()
    }

    fun simplify(input: String): Solution {
        val e = Parser.parse(input)
        val log = StepLog()
        log.add("m.given", emptyList(), listOf(e.str()))
        val ff = finalForm(e)
        if (fractionSteps(e, log)) return Solution(log.steps, listOf(ff.str()))
        val ex = Simp.expand(e)
        var last = e.str()
        val trace = ExpandTrace.lines(e, ex)
        if (trace.isNotEmpty() || (ex.str() != last && ex.str() != ff.str())) {
            log.add("m.expand", emptyList(), expandLines(trace, ex), expandNote(trace))
            last = ex.str()
        }
        if (ff.str() != last) log.add("m.simplify", emptyList(), listOf(ff.str()),
            L("Sommiamo i termini simili e riduciamo l'espressione alla forma più semplice.", "Add the like terms and reduce the expression to its simplest form."))
        return Solution(log.steps, listOf(ff.str()))
    }

    fun expand(input: String): Solution {
        val e = Parser.parse(input)
        val log = StepLog()
        log.add("m.given", emptyList(), listOf(e.str()))
        val ex = Simp.expand(e)
        val ff = finalForm(ex)
        if (ex.str() != e.str()) {
            val trace = ExpandTrace.lines(e, ex)
            log.add("m.expand", emptyList(), expandLines(trace, ex), expandNote(trace))
        }
        if (ff.str() != ex.str()) log.add("m.collect", emptyList(), listOf(ff.str()),
            L("Mettiamo in ordine il risultato: termini simili sommati e potenze decrescenti.", "Tidy up the result: like terms added and powers in decreasing order."))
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

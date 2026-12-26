package com.stepcalc.app.engine

class Deriver(private val v: String, private val log: StepLog) {
    private fun s(e: Expr): String = e.str()
    private fun sx(e: Expr): String = Simp.simp(e).str()
    private fun dd(e: Expr): String = "D[" + s(e) + "]"
    private fun f2(e: Expr): String = e.strP(2)

    fun d(e: Expr): Expr {
        if (!e.has(v)) {
            log.add("d.const", listOf(s(e)), listOf(dd(e) + " = 0"),
                L("${s(e)} non contiene $v: è una costante, quindi la sua derivata è 0.", "${s(e)} does not contain $v: it is a constant, so its derivative is 0."))
            return ZERO
        }
        return when (e) {
            is Sym -> {
                log.add("d.var", listOf(v), listOf("D[$v] = 1"), L("La derivata di $v rispetto a $v è 1.", "The derivative of $v with respect to $v is 1."))
                ONE
            }
            is Add -> dAdd(e)
            is Mul -> dMul(e)
            is Pow -> dPow(e)
            is Fn -> dFn(e)
            else -> ZERO
        }
    }

    private fun dAdd(e: Add): Expr {
        log.add("d.sum", emptyList(), listOf(dd(e) + " = " + e.ts.joinToString(" + ") { dd(it) }),
            L("Deriviamo ogni termine separatamente e poi sommiamo i risultati.", "Differentiate each term separately, then add the results."))
        log.depth++
        val parts = e.ts.map { d(it) }
        log.depth--
        return Add(parts)
    }

    private fun dMul(e: Mul): Expr {
        val indep = e.fs.filter { !it.has(v) }
        val dep = e.fs.filter { it.has(v) }
        if (indep.isNotEmpty() && dep.isNotEmpty()) {
            val c: Expr = if (indep.size == 1) indep[0] else Mul(indep)
            val rest: Expr = if (dep.size == 1) dep[0] else Mul(dep)
            log.add("d.constmul", listOf(s(c)), listOf(dd(e) + " = " + s(c) + "·" + dd(rest)),
                L("Il fattore costante ${s(c)} resta davanti: deriviamo solo ${s(rest)}.", "The constant factor ${s(c)} stays in front: we only differentiate ${s(rest)}."))
            log.depth++
            val dr = d(rest)
            log.depth--
            return Mul(listOf(c, dr))
        }
        val numF = ArrayList<Expr>()
        val denF = ArrayList<Expr>()
        for (f in e.fs) {
            if (f is Pow && f.e is Num && (f.e as Num).v.isInt && (f.e as Num).v.sign < 0) {
                val k = -(f.e as Num).v
                denF.add(if (k == Rational.ONE) f.b else Pow(f.b, Num(k)))
            } else numF.add(f)
        }
        if (denF.isNotEmpty()) {
            val f: Expr = if (numF.isEmpty()) ONE else if (numF.size == 1) numF[0] else Mul(numF)
            val g: Expr = if (denF.size == 1) denF[0] else Mul(denF)
            log.add("d.quotient", emptyList(),
                listOf(dd(e) + " = (" + dd(f) + "·" + f2(g) + " - " + f2(f) + "·" + dd(g) + ") / " + Pow(g, num(2)).strP(2), "f = " + s(f), "g = " + s(g)),
                L("Regola del quoziente con f = ${s(f)} e g = ${s(g)}: derivata del numeratore per il denominatore, meno il numeratore per la derivata del denominatore, tutto diviso g².",
                    "Quotient rule with f = ${s(f)} and g = ${s(g)}: derivative of the top times the bottom, minus the top times the derivative of the bottom, all over g²."))
            log.depth++
            val df = d(f)
            val dg = d(g)
            log.depth--
            return eDiv(eSub(eMul(df, g), eMul(f, dg)), ePow(g, 2))
        }
        val f = e.fs[0]
        val g: Expr = if (e.fs.size == 2) e.fs[1] else Mul(e.fs.drop(1))
        log.add("d.product", emptyList(),
            listOf(dd(e) + " = " + dd(f) + "·" + f2(g) + " + " + f2(f) + "·" + dd(g), "f = " + s(f), "g = " + s(g)),
            L("Regola del prodotto con f = ${s(f)} e g = ${s(g)}: deriviamo f tenendo fermo g, poi g tenendo fermo f.",
                "Product rule with f = ${s(f)} and g = ${s(g)}: differentiate f keeping g, then g keeping f."))
        log.depth++
        val df = d(f)
        val dg = d(g)
        log.depth--
        return Add(listOf(Mul(listOf(df, g)), Mul(listOf(f, dg))))
    }

    private fun dPow(e: Pow): Expr {
        val b = e.b
        val x = e.e
        if (!x.has(v)) {
            if (b is Sym && b.name == v) {
                val res = Mul(listOf(x, Pow(b, eSub(x, ONE))))
                log.add("d.power", emptyList(), listOf(dd(e) + " = " + x.strP(3) + "·" + Pow(b, eSub(x, ONE)).str() + " = " + sx(res)),
                    L("L'esponente ${s(x)} scende davanti e il nuovo esponente è ${s(x)} − 1.", "The exponent ${s(x)} comes down in front and the new exponent is ${s(x)} − 1."))
                return res
            }
            log.add("d.powerchain", emptyList(),
                listOf(dd(e) + " = " + x.strP(3) + "·" + Simp.simp(Pow(b, eSub(x, ONE))).strP(2) + "·" + dd(b)),
                L("Potenza di una funzione: l'esponente ${s(x)} scende davanti, l'esponente diventa ${s(x)} − 1 e moltiplichiamo per la derivata della base ${s(b)}.",
                    "Power of a function: the exponent ${s(x)} comes down, the new exponent is ${s(x)} − 1, and we multiply by the derivative of the base ${s(b)}."))
            log.depth++
            val db = d(b)
            log.depth--
            return Mul(listOf(x, Pow(b, eSub(x, ONE)), db))
        }
        if (!b.has(v)) {
            if (b is Cst && b.name == "e") {
                log.add("d.expe", emptyList(), listOf(dd(e) + " = " + s(e) + "·" + dd(x)),
                    L("L'esponenziale di base e si riscrive uguale e si moltiplica per la derivata dell'esponente ${s(x)}.",
                        "The exponential with base e stays the same and is multiplied by the derivative of the exponent ${s(x)}."))
                log.depth++
                val du = d(x)
                log.depth--
                return Mul(listOf(e, du))
            }
            log.add("d.expa", emptyList(), listOf(dd(e) + " = " + s(e) + "·ln(" + s(b) + ")·" + dd(x)),
                L("L'esponenziale di base ${s(b)} si riscrive uguale, per ln(${s(b)}) e per la derivata dell'esponente ${s(x)}.",
                    "The exponential with base ${s(b)} stays the same, times ln(${s(b)}) and the derivative of the exponent ${s(x)}."))
            log.depth++
            val du = d(x)
            log.depth--
            return Mul(listOf(e, Fn("ln", b), du))
        }
        log.add("d.genpow", emptyList(),
            listOf(dd(e) + " = " + s(e) + "·(" + dd(x) + "·ln(" + s(b) + ") + " + f2(x) + "·" + dd(b) + "/" + f2(b) + ")"),
            L("Base ed esponente contengono $v: scriviamo ${s(e)} = e^(${s(x)}·ln ${s(b)}) e deriviamo.",
                "Both the base and the exponent contain $v: write ${s(e)} = e^(${s(x)}·ln ${s(b)}) and differentiate."))
        log.depth++
        val db = d(b)
        val dx = d(x)
        log.depth--
        return Mul(listOf(e, Add(listOf(Mul(listOf(dx, Fn("ln", b))), Mul(listOf(x, db, Pow(b, MINUS_ONE)))))))
    }

    private fun dFn(e: Fn): Expr {
        val u = e.a
        val fname = Fmt.fnName(e.name)
        val formula = sx(outer(e.name, Sym("u")))
        if (u is Sym && u.name == v) {
            val res = outer(e.name, u)
            log.add("d.fn", listOf(fname, sx(res)), listOf(dd(e) + " = " + sx(res)),
                L("Derivata notevole di $fname.", "Standard derivative of $fname."))
            return res
        }
        log.add("d.chain", listOf(fname, formula), listOf(dd(e) + " = " + sx(outer(e.name, u)) + "·" + dd(u)),
            L("Funzione composta: la funzione esterna è $fname e l'argomento è u = ${s(u)}. Deriviamo la funzione esterna e moltiplichiamo per D[u].",
                "Chain rule: the outer function is $fname and the inner function is u = ${s(u)}. Differentiate the outer function and multiply by D[u]."))
        log.depth++
        val du = d(u)
        log.depth--
        return Mul(listOf(outer(e.name, u), du))
    }

    companion object {
        fun outer(name: String, u: Expr): Expr = when (name) {
            "sin" -> Fn("cos", u)
            "cos" -> eNeg(Fn("sin", u))
            "tan" -> Pow(Fn("cos", u), num(-2))
            "cot" -> eNeg(Pow(Fn("sin", u), num(-2)))
            "sec" -> Mul(listOf(Fn("sec", u), Fn("tan", u)))
            "csc" -> eNeg(Mul(listOf(Fn("csc", u), Fn("cot", u))))
            "asin" -> Pow(eSub(ONE, Pow(u, num(2))), numR(-1, 2))
            "acos" -> eNeg(Pow(eSub(ONE, Pow(u, num(2))), numR(-1, 2)))
            "atan" -> Pow(Add(listOf(ONE, Pow(u, num(2)))), MINUS_ONE)
            "sinh" -> Fn("cosh", u)
            "cosh" -> Fn("sinh", u)
            "tanh" -> Pow(Fn("cosh", u), num(-2))
            "ln" -> Pow(u, MINUS_ONE)
            "lg" -> Mul(listOf(Pow(u, MINUS_ONE), Pow(Fn("ln", num(10)), MINUS_ONE)))
            "abs" -> Mul(listOf(u, Pow(Fn("abs", u), MINUS_ONE)))
            else -> throw MathError("err.nosteps")
        }
    }
}

object Calculus {
    fun derivative(input: Expr, v: String, order: Int = 1): Solution {
        val log = StepLog()
        var cur = Simp.simp(input)
        log.add("d.given", listOf(v), listOf("f($v) = " + input.str()))
        var expanded: Expr = cur
        var factored: Expr = cur
        for (k in 1..order) {
            if (order > 1) log.add("d.order", listOf(k.toString()), listOf("f" + "'".repeat(k - 1) + "($v) = " + cur.str()))
            val raw = Deriver(v, log).d(cur)
            val combined = Simp.simp(raw)
            expanded = finalForm(raw)
            factored = factoredForm(raw)
            log.add("d.combine", emptyList(), listOf("D = " + combined.str()),
                L("Sostituiamo le derivate trovate nei passaggi precedenti.", "Substitute the derivatives found in the steps above."))
            if (expanded.str() != combined.str()) log.add("d.simplify", emptyList(), listOf("D = " + expanded.str()),
                L("Sviluppiamo e sommiamo i termini simili.", "Expand and add the like terms."))
            cur = expanded
        }
        val label = "f" + "'".repeat(order) + "($v)"
        val ans = ArrayList<String>()
        if (factored.str() != expanded.str()) ans.add("$label = " + factored.str())
        ans.add("$label = " + expanded.str())
        log.add("d.result", emptyList(), ans)
        return Solution(log.steps, ans)
    }
}

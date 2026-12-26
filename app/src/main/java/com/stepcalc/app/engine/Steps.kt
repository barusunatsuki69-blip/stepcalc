package com.stepcalc.app.engine

class Step(val key: String, val args: List<String>, val math: List<String>, val depth: Int, val note: String = "") {
    val title: String get() = Tx.title(key, args)
    val explanation: String get() = Tx.expl(key, args)
}

class StepLog {
    val steps = ArrayList<Step>()
    var depth = 0
    fun add(key: String, args: List<String> = emptyList(), math: List<String> = emptyList(), note: String = "") {
        steps.add(Step(key, args, math, depth, note))
    }
}

class Solution(val steps: List<Step>, val answers: List<String>, val approx: Boolean = false)

/** Text in the current language: L(italian, english). */
fun L(i: String, e: String): String = if (Fmt.italian) i else e

object Tx {
    private val T = HashMap<String, List<String>>()
    private fun m(k: String, ti: String, te: String, ei: String = "", ee: String = "") { T[k] = listOf(ti, te, ei, ee) }

    private fun fill(s: String, args: List<String>): String {
        var r = s
        for (i in args.indices) r = r.replace("{" + i + "}", args[i])
        return r
    }

    private fun pick(k: String, idx: Int): String {
        val l = T[k] ?: return if (idx < 2) k else ""
        return if (Fmt.italian) l[idx - idx % 2] else l[idx - idx % 2 + 1]
    }

    fun title(key: String, args: List<String> = emptyList()): String = fill(pick(key, 0), args)
    fun expl(key: String, args: List<String> = emptyList()): String = fill(pick(key, 2), args)
    fun has(key: String): Boolean = T.containsKey(key)
    fun keys(): Set<String> = T.keys

    init {
        // ---- errors / labels ----
        m("err.empty", "Inserisci un'espressione", "Enter an expression")
        m("err.syntax", "Espressione non valida", "Invalid expression")
        m("err.divzero", "Divisione per zero", "Division by zero")
        m("err.unknownvar", "Variabile sconosciuta: {0}", "Unknown variable: {0}")
        m("err.nosteps", "Passaggi non ancora disponibili per questa funzione", "Steps not available yet for this function")
        m("err.noeq", "Inserisci un'equazione con il segno =", "Enter an equation with an = sign")
        m("err.params", "Le equazioni con parametri non sono ancora supportate", "Equations with parameters are not supported yet")
        m("err.novar", "Manca la variabile", "No variable found")
        m("err.undefined", "Non definito nei numeri reali", "Undefined over the real numbers")
        m("err.nofactor", "La scomposizione è disponibile per polinomi in una sola variabile", "Factoring works for polynomials in one variable")
        m("a.none", "Nessuna soluzione reale", "No real solutions")
        m("a.all", "Ogni x reale (identità)", "Every real x (identity)")
        m("a.more", "…e altre soluzioni fuori dall'intervallo mostrato", "…and more solutions outside the range shown")
        m("a.double", "doppia", "double")
        m("a.triple", "tripla", "triple")
        m("c.exact", "Valore esatto", "Exact value")
        m("c.approx", "Valore approssimato", "Approximate value")

        // ---- derivatives ----
        m("d.given", "Funzione da derivare", "Function to differentiate",
            "Calcoliamo la derivata rispetto a {0}.", "We compute the derivative with respect to {0}.")
        m("d.const", "Derivata di una costante", "Derivative of a constant",
            "{0} non dipende dalla variabile, quindi la sua derivata è 0.", "{0} does not depend on the variable, so its derivative is 0.")
        m("d.var", "Derivata di {0}", "Derivative of {0}",
            "La derivata della variabile rispetto a se stessa vale 1.", "The derivative of the variable with respect to itself is 1.")
        m("d.sum", "Derivata di una somma", "Derivative of a sum",
            "La derivata di una somma è la somma delle derivate dei singoli termini: D[f + g] = D[f] + D[g].",
            "The derivative of a sum is the sum of the derivatives of its terms: D[f + g] = D[f] + D[g].")
        m("d.constmul", "Costante moltiplicativa", "Constant multiple",
            "Un fattore costante esce dalla derivata: D[k·f] = k·D[f].", "A constant factor can be taken out of the derivative: D[k·f] = k·D[f].")
        m("d.product", "Regola del prodotto", "Product rule",
            "D[f·g] = D[f]·g + f·D[g]: si deriva un fattore alla volta tenendo fermo l'altro.",
            "D[f·g] = D[f]·g + f·D[g]: differentiate one factor at a time, keeping the other fixed.")
        m("d.quotient", "Regola del quoziente", "Quotient rule",
            "D[f/g] = (D[f]·g − f·D[g]) / g². Vale dove g ≠ 0.", "D[f/g] = (D[f]·g − f·D[g]) / g². It holds where g ≠ 0.")
        m("d.power", "Regola della potenza", "Power rule",
            "D[x^n] = n·x^(n−1): l'esponente scende davanti e diminuisce di 1.",
            "D[x^n] = n·x^(n−1): the exponent comes down in front and decreases by 1.")
        m("d.powerchain", "Potenza di una funzione", "Power of a function",
            "Se f è una funzione di x: D[f^n] = n·f^(n−1)·D[f] (derivata della funzione composta: si moltiplica per la derivata della base).",
            "If f is a function of x: D[f^n] = n·f^(n−1)·D[f] (chain rule: multiply by the derivative of the base).")
        m("d.expe", "Esponenziale di base e", "Exponential with base e", "D[e^u] = e^u·D[u].", "D[e^u] = e^u·D[u].")
        m("d.expa", "Esponenziale di base a", "Exponential with any base", "D[a^u] = a^u·ln(a)·D[u].", "D[a^u] = a^u·ln(a)·D[u].")
        m("d.genpow", "Base e esponente variabili", "Variable base and exponent",
            "Scriviamo f^g = e^(g·ln f) e deriviamo: D[f^g] = f^g·(D[g]·ln f + g·D[f]/f).",
            "Write f^g = e^(g·ln f) and differentiate: D[f^g] = f^g·(D[g]·ln f + g·D[f]/f).")
        m("d.fn", "Derivata di {0}", "Derivative of {0}", "Derivata notevole: D[{0}(x)] = {1}.", "Standard derivative: D[{0}(x)] = {1}.")
        m("d.chain", "Funzione composta: {0}", "Chain rule: {0}",
            "D[{0}(u)] = {1}·D[u]: si deriva la funzione esterna e si moltiplica per la derivata dell'argomento u.",
            "D[{0}(u)] = {1}·D[u]: differentiate the outer function and multiply by the derivative of the argument u.")
        m("d.combine", "Mettiamo insieme i pezzi", "Putting the pieces together",
            "Sostituiamo le derivate appena trovate.", "We substitute the derivatives we just found.")
        m("d.simplify", "Semplificazione", "Simplification",
            "Riduciamo i termini simili e semplifichiamo l'espressione.", "We combine like terms and simplify.")
        m("d.order", "Derivata di ordine {0}", "Derivative of order {0}",
            "Deriviamo di nuovo il risultato precedente.", "We differentiate the previous result again.")
        m("d.result", "Risultato", "Result")

        // ---- equations ----
        m("s.given", "Equazione", "Equation",
            "Risolviamo l'equazione nell'incognita {0}.", "We solve the equation for the unknown {0}.")
        m("s.move", "Portiamo tutto al primo membro", "Move everything to one side",
            "Spostiamo tutti i termini a sinistra cambiando segno, per ottenere la forma P(x) = 0.",
            "We move all terms to the left, changing signs, to get the form P(x) = 0.")
        m("s.lin.expand", "Eliminiamo le parentesi", "Expand the brackets",
            "Applichiamo la proprietà distributiva: il fattore fuori dalla parentesi moltiplica tutti i termini dentro.",
            "We apply the distributive property: the factor outside the brackets multiplies every term inside.")
        m("s.lin.sides", "Sommiamo i termini simili in ogni membro", "Combine like terms on each side",
            "Riduciamo i termini simili in ciascun membro.",
            "We combine like terms on each side.")
        m("s.lin.move", "Portiamo i termini dall'altra parte", "Move the terms to the other side",
            "Portiamo i termini con {0} a sinistra e i termini noti a destra, cambiando segno a ciò che attraversa l'uguale.",
            "We move the terms with {0} to the left and the constants to the right, changing the sign of whatever crosses the equals sign.")
        m("s.lin.combine", "Sommiamo i termini simili", "Combine like terms",
            "Riduciamo i termini simili in ciascun membro.", "We combine like terms on each side.")
        m("s.lin.div", "Dividiamo entrambi i membri per {0}", "Divide both sides by {0}",
            "Dividiamo entrambi i membri per il coefficiente di {1}, che è diverso da zero.",
            "We divide both sides by the coefficient of {1}, which is not zero.")
        m("s.lin.form", "Equazione di primo grado", "Linear equation",
            "Ha la forma a·x + b = 0 con a = {0} e b = {1}, quindi x = −b/a.", "It has the form a·x + b = 0 with a = {0} and b = {1}, so x = −b/a.")
        m("s.identity", "Identità", "Identity",
            "Otteniamo 0 = 0: l'equazione è vera per ogni valore dell'incognita (equazione indeterminata).",
            "We get 0 = 0: the equation holds for every value of the unknown (indeterminate equation).")
        m("s.impossible", "Equazione impossibile", "Impossible equation",
            "Otteniamo un'uguaglianza falsa ({0} = 0): nessun valore dell'incognita la verifica.",
            "We get a false statement ({0} = 0): no value of the unknown satisfies it.")
        m("s.poly", "Equazione di grado {0}", "Equation of degree {0}",
            "Dopo aver sviluppato e ridotto, l'equazione ha la forma P(x) = 0 con P polinomio di grado {0}.",
            "After expanding and simplifying, the equation has the form P(x) = 0 with P a polynomial of degree {0}.")
        m("s.quad.coef", "Individuiamo i coefficienti", "Identify the coefficients",
            "Equazione di secondo grado a·x² + b·x + c = 0 con a = {0}, b = {1}, c = {2}.",
            "Quadratic equation a·x² + b·x + c = 0 with a = {0}, b = {1}, c = {2}.")
        m("s.quad.mono", "Equazione monomia", "Monomial equation",
            "Con b = c = 0 resta a·x² = 0, quindi x = 0 (soluzione doppia).", "With b = c = 0 we get a·x² = 0, so x = 0 (double solution).")
        m("s.quad.spur", "Equazione spuria (c = 0)", "Incomplete equation (c = 0)",
            "Con c = 0 si raccoglie x: x·(a·x + b) = 0. Per la legge di annullamento del prodotto si annulla uno dei due fattori.",
            "With c = 0 take out the common factor x: x·(a·x + b) = 0. By the zero-product property one of the two factors is zero.")
        m("s.quad.pure", "Equazione pura (b = 0)", "Incomplete equation (b = 0)",
            "Con b = 0 isoliamo x²: x² = −c/a. Se −c/a è positivo ci sono due soluzioni opposte ±√(−c/a); se è negativo non ci sono soluzioni reali.",
            "With b = 0 isolate x²: x² = −c/a. If −c/a is positive there are two opposite solutions ±√(−c/a); if it is negative there are no real solutions.")
        m("s.quad.delta", "Calcoliamo il discriminante", "Compute the discriminant",
            "Δ = b² − 4·a·c. Il segno di Δ dice quante soluzioni reali ci sono.", "Δ = b² − 4·a·c. The sign of Δ tells how many real solutions there are.")
        m("s.quad.pos", "Δ > 0: due soluzioni reali distinte", "Δ > 0: two distinct real solutions",
            "Applichiamo la formula risolutiva x = (−b ± √Δ) / (2a).", "We use the quadratic formula x = (−b ± √Δ) / (2a).")
        m("s.quad.zero", "Δ = 0: due soluzioni coincidenti", "Δ = 0: one repeated solution",
            "Le due soluzioni coincidono: x = −b / (2a).", "The two solutions coincide: x = −b / (2a).")
        m("s.quad.neg", "Δ < 0: nessuna soluzione reale", "Δ < 0: no real solutions",
            "Il radicando è negativo: nei numeri reali l'equazione non ha soluzioni (le soluzioni sarebbero complesse coniugate).",
            "The radicand is negative: over the real numbers the equation has no solutions (they would be complex conjugates).")
        m("s.pure", "Equazione binomia", "Binomial equation",
            "Isoliamo la potenza: x^{0} = {1}. Poi estraiamo la radice {0}-esima.", "Isolate the power: x^{0} = {1}. Then take the {0}-th root.")
        m("s.biquad", "Equazione biquadratica", "Biquadratic equation",
            "Poniamo t = x²: otteniamo un'equazione di grado più basso in t. Poi risolviamo x² = t, accettando solo t ≥ 0.",
            "Put t = x²: we get an equation of lower degree in t. Then solve x² = t, accepting only t ≥ 0.")
        m("s.biquad.back", "Torniamo alla variabile x", "Back to the variable x",
            "Per ogni t ≥ 0 le soluzioni sono x = ±√t; i valori t < 0 non danno soluzioni reali.",
            "For every t ≥ 0 the solutions are x = ±√t; values t < 0 give no real solutions.")
        m("s.common", "Raccoglimento totale", "Taking out the common factor",
            "Raccogliamo il fattore comune a tutti i termini.", "We take out the factor common to all terms.")
        m("s.ruffini", "Regola di Ruffini", "Ruffini's rule (synthetic division)",
            "Le radici razionali possibili sono p/q con p divisore del termine noto e q divisore del coefficiente direttore. Proviamo x = {0}: il polinomio si annulla, quindi (x − {0}) è un fattore. Dividiamo con la regola di Ruffini.",
            "The possible rational roots are p/q with p a divisor of the constant term and q a divisor of the leading coefficient. We try x = {0}: the polynomial vanishes, so (x − {0}) is a factor. We divide using Ruffini's rule.")
        m("s.divide", "Divisione per un fattore", "Division by a factor",
            "Per x = {0} il polinomio si annulla: (x − {0}) è un fattore. Dividiamo il polinomio per il fattore trovato.",
            "For x = {0} the polynomial vanishes: (x − {0}) is a factor. We divide the polynomial by that factor.")
        m("s.factor", "Scomposizione in fattori", "Factorisation",
            "Scriviamo il polinomio come prodotto di fattori.", "We write the polynomial as a product of factors.")
        m("s.zeroprod", "Legge di annullamento del prodotto", "Zero-product property",
            "Un prodotto è nullo quando almeno un fattore è nullo: poniamo ogni fattore uguale a zero.",
            "A product is zero when at least one factor is zero: we set each factor equal to zero.")
        m("s.cond", "Condizioni di esistenza", "Domain conditions",
            "I denominatori non possono annullarsi: imponiamo {0} ≠ 0.", "Denominators cannot be zero: we require {0} ≠ 0.")
        m("s.rational", "Equazione fratta", "Rational equation",
            "Riduciamo allo stesso denominatore: una frazione è nulla se il numeratore è nullo (e il denominatore no). Risolviamo N(x) = 0.",
            "We put everything over a common denominator: a fraction is zero when its numerator is zero (and its denominator is not). Solve N(x) = 0.")
        m("s.check", "Verifica delle soluzioni", "Check the solutions",
            "Una soluzione è accettabile solo se non annulla alcun denominatore.", "A solution is acceptable only if it does not make any denominator zero.")
        m("s.reject", "Soluzione non accettabile", "Rejected solution",
            "x = {0} annulla il denominatore, quindi va scartata.", "x = {0} makes the denominator zero, so it is rejected.")
        m("s.numeric", "Soluzione numerica", "Numerical solution",
            "Non si può isolare {0} con passaggi algebrici elementari: cerchiamo le soluzioni numericamente (cambi di segno e bisezione) in [−50, 50]. I valori sono approssimati.",
            "{0} cannot be isolated with elementary algebra: we look for the solutions numerically (sign changes and bisection) in [−50, 50]. The values are approximate.")
        m("s.result", "Soluzioni", "Solutions")

        // ---- algebra ----
        m("m.given", "Espressione", "Expression")
        m("m.expand", "Sviluppiamo i prodotti", "Expand the products",
            "Applichiamo la proprietà distributiva e i prodotti notevoli.", "We apply the distributive property and the special products.")
        m("m.collect", "Riduciamo i termini simili", "Combine like terms",
            "Sommiamo i termini con la stessa parte letterale e ordiniamo per grado decrescente.",
            "We add the terms with the same variable part and order by decreasing degree.")
        m("m.simplify", "Semplifichiamo", "Simplify",
            "Riduciamo l'espressione alla forma più semplice (per le frazioni algebriche: stesso denominatore e semplificazione dei fattori comuni).",
            "We reduce the expression to its simplest form (for algebraic fractions: common denominator and cancelling common factors).")
        m("m.fraction.factor", "Scomponiamo numeratore e denominatore", "Factor the numerator and the denominator",
            "Scomponiamo in fattori: così si vedono i fattori comuni.", "We factor both parts so the common factors become visible.")
        m("m.fraction.cancel", "Semplifichiamo i fattori comuni", "Cancel the common factors",
            "Un fattore presente sia sopra sia sotto si può semplificare (con la condizione che non sia zero).",
            "A factor that appears both above and below can be cancelled (as long as it is not zero).")
        m("m.result", "Risultato", "Result")
        m("f.given", "Polinomio da scomporre", "Polynomial to factor")
        m("f.diffsq", "Differenza di quadrati", "Difference of squares",
            "a² − b² = (a − b)(a + b).", "a² − b² = (a − b)(a + b).")
        m("f.irreducible", "Fattore irriducibile", "Irreducible factor",
            "Questo fattore non ha radici razionali: non si scompone ulteriormente nei razionali.",
            "This factor has no rational roots: it cannot be factored further over the rationals.")
        m("f.result", "Scomposizione", "Factorisation")
    }
}

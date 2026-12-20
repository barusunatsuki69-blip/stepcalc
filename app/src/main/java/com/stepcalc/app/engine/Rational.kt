package com.stepcalc.app.engine

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

class Rational private constructor(val n: BigInteger, val d: BigInteger) : Comparable<Rational> {
    companion object {
        val ZERO = Rational(BigInteger.ZERO, BigInteger.ONE)
        val ONE = Rational(BigInteger.ONE, BigInteger.ONE)
        val MINUS_ONE = Rational(BigInteger.ONE.negate(), BigInteger.ONE)

        fun of(n: BigInteger, d: BigInteger = BigInteger.ONE): Rational {
            if (d.signum() == 0) throw MathError("err.divzero")
            var a = n
            var b = d
            if (b.signum() < 0) { a = a.negate(); b = b.negate() }
            val g = a.gcd(b)
            if (g.signum() != 0 && g != BigInteger.ONE) { a = a.divide(g); b = b.divide(g) }
            return Rational(a, b)
        }

        fun of(n: Long, d: Long = 1L): Rational = of(BigInteger.valueOf(n), BigInteger.valueOf(d))

        fun parse(s: String): Rational? = try {
            val bd = BigDecimal(s.trim().replace(',', '.'))
            val sc = bd.scale()
            if (sc >= 0) of(bd.unscaledValue(), BigInteger.TEN.pow(sc))
            else of(bd.unscaledValue().multiply(BigInteger.TEN.pow(-sc)))
        } catch (e: Exception) {
            null
        }
    }

    val isInt: Boolean get() = d == BigInteger.ONE
    val isZero: Boolean get() = n.signum() == 0
    val sign: Int get() = n.signum()

    operator fun plus(o: Rational): Rational = of(n.multiply(o.d).add(o.n.multiply(d)), d.multiply(o.d))
    operator fun minus(o: Rational): Rational = of(n.multiply(o.d).subtract(o.n.multiply(d)), d.multiply(o.d))
    operator fun times(o: Rational): Rational = of(n.multiply(o.n), d.multiply(o.d))
    operator fun div(o: Rational): Rational = of(n.multiply(o.d), d.multiply(o.n))
    operator fun unaryMinus(): Rational = Rational(n.negate(), d)
    fun abs(): Rational = if (n.signum() < 0) -this else this
    fun inv(): Rational = of(d, n)
    fun pow(k: Int): Rational = if (k >= 0) Rational(n.pow(k), d.pow(k)) else of(d.pow(-k), n.pow(-k))
    fun toDouble(): Double = if (isInt) n.toDouble() else BigDecimal(n).divide(BigDecimal(d), MathContext.DECIMAL64).toDouble()
    fun toLongOrNull(): Long? = if (isInt && n.bitLength() < 63) n.toLong() else null

    override fun compareTo(other: Rational): Int = n.multiply(other.d).compareTo(other.n.multiply(d))
    override fun equals(other: Any?): Boolean = other is Rational && n == other.n && d == other.d
    override fun hashCode(): Int = n.hashCode() * 31 + d.hashCode()
    override fun toString(): String = if (isInt) n.toString() else "$n/$d"
}

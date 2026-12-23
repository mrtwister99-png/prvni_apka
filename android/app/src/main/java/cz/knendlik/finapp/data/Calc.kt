package cz.knendlik.finapp.data

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Rychlá kalkulačka pro gesto zdola. Počítá jen uživatelský výraz, ne finance. */
object Calc {
    private class Parser(private val s: String) {
        private var i = 0

        private fun skip() {
            while (i < s.length && s[i] == ' ') i++
        }

        fun parse(): BigDecimal? {
            val v = expr() ?: return null
            skip()
            return if (i == s.length) v else null
        }

        private fun expr(): BigDecimal? {
            var v = term() ?: return null
            while (true) {
                skip()
                if (i >= s.length) break
                val c = s[i]
                if (c == '+' || c == '-' || c == '−') {
                    i++
                    val r = term() ?: return null
                    v = if (c == '+') add(v, r) else subtract(v, r)
                } else break
            }
            return v
        }

        private fun term(): BigDecimal? {
            var v = factor() ?: return null
            while (true) {
                skip()
                if (i >= s.length) break
                val c = s[i]
                if (c == '*' || c == '×' || c == '/' || c == ':') {
                    i++
                    val r = factor() ?: return null
                    if ((c == '/' || c == ':') && r.compareTo(BigDecimal.ZERO) == 0) return null
                    v = if (c == '*' || c == '×') multiply(v, r) else divide(v, r)
                } else break
            }
            return v
        }

        private fun factor(): BigDecimal? {
            skip()
            if (i >= s.length) return null
            val c = s[i]
            if (c == '-') {
                i++
                return factor()?.negate()
            }
            if (c == '+') {
                i++
                return factor()
            }
            if (c == '(') {
                i++
                val v = expr() ?: return null
                skip()
                if (i >= s.length || s[i] != ')') return null
                i++
                return v
            }
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == ',' || s[i] == '.')) i++
            if (start == i) return null
            val text = s.substring(start, i).replace(',', '.')
            return try {
                BigDecimal(text)
            } catch (_: NumberFormatException) {
                null
            }
        }
    }

    private fun add(a: BigDecimal, b: BigDecimal) = a.add(b)
    private fun subtract(a: BigDecimal, b: BigDecimal) = a.subtract(b)
    private fun multiply(a: BigDecimal, b: BigDecimal) = a.multiply(b)
    private fun divide(a: BigDecimal, b: BigDecimal) = a.divide(b, MathContext.DECIMAL64)

    fun evaluate(input: String): BigDecimal? {
        if (input.isBlank()) return null
        return Parser(input).parse()
    }

    /** Číslo pro displej: bez zbytečných nul, s českou čárkou. */
    fun format(value: BigDecimal): String =
        value.setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')
}

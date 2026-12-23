package cz.knendlik.finapp.data

import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Formátování čísel a časů. Počítání zůstatků dělá jen jádro. */
object Fmt {
    private val cz = Locale.forLanguageTag("cs-CZ")
    private val whole = NumberFormat.getIntegerInstance(cz)
    private val dateTime = SimpleDateFormat("d. M. yyyy H:mm", cz)
    private val dateOnly = SimpleDateFormat("d. M. yyyy", cz)

    /** Haléře na „1 250 Kč“ (nebo „1 250,50 Kč“). */
    fun kc(halere: Long): String {
        val abs = kotlin.math.abs(halere)
        val crowns = abs / 100
        val cents = abs % 100
        val sign = if (halere < 0) "-" else ""
        val tail = if (cents == 0L) "" else "," + (if (cents < 10) "0$cents" else "$cents")
        return sign + whole.format(crowns) + tail + " Kč"
    }

    fun plusKc(halere: Long): String = (if (halere > 0) "+" else "") + kc(halere)

    fun dateTime(ms: Long): String = dateTime.format(Date(ms))

    fun date(ms: Long): String = dateOnly.format(Date(ms))

    /** Haléře na čisté číslo pro pole formuláře: „25000“ nebo „25000,50“. */
    fun plain(halere: Long): String {
        val abs = kotlin.math.abs(halere)
        val sign = if (halere < 0) "-" else ""
        val crowns = abs / 100
        val cents = abs % 100
        return if (cents == 0L) "$sign$crowns" else "$sign$crowns," + (if (cents < 10) "0$cents" else "$cents")
    }

    /** Datum „RRRR-MM-DD“ na „d. M. yyyy“; nesmysl vrátí beze změny. */
    fun dueDate(due: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            parser.isLenient = false
            val d = parser.parse(due) ?: return due
            dateOnly.format(d)
        } catch (_: Exception) {
            due
        }
    }

    /** Částka se znaménkem pro počáteční stav: prázdné pole = 0, nesmysl = `null`. */
    fun parseSignedKc(text: String): Long? {
        val clean = text.trim().replace(" ", "").replace("Kč", "").replace(',', '.')
        if (clean.isEmpty()) return 0L
        val value = try {
            BigDecimal(clean)
        } catch (_: NumberFormatException) {
            return null
        }
        return value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    /** „1 250“ nebo „1250,50“ na haléře; `null` když to není kladné číslo. */
    fun parseKc(text: String): Long? {
        val clean = text.trim().replace(" ", "").replace("Kč", "").replace(',', '.')
        if (clean.isEmpty()) return null
        val value = try {
            BigDecimal(clean)
        } catch (_: NumberFormatException) {
            return null
        }
        val halere = value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        return if (halere > 0) halere else null
    }
}

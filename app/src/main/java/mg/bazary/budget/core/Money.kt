package mg.bazary.budget.core

import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Informations sur une devise. Les montants sont stockés en plus petite unité
 * (ex. centimes pour EUR, ariary pour MGA qui n'a pas de décimales).
 */
data class CurrencyInfo(
    val code: String,
    val symbol: String,
    val decimals: Int,
)

val MGA = CurrencyInfo(code = "MGA", symbol = "Ar", decimals = 0)
val EUR = CurrencyInfo(code = "EUR", symbol = "€", decimals = 2)
val USD = CurrencyInfo(code = "USD", symbol = "$", decimals = 2)

fun currencyFor(code: String?): CurrencyInfo = when (code?.uppercase(Locale.ROOT)) {
    "EUR" -> EUR
    "USD" -> USD
    else -> MGA
}

fun minorToUnits(amountMinor: Long, currency: CurrencyInfo): Double =
    amountMinor / Math.pow(10.0, currency.decimals.toDouble())

fun unitsToMinor(units: Double, currency: CurrencyInfo): Long =
    (units * Math.pow(10.0, currency.decimals.toDouble())).roundToLong()

private fun numberFormat(decimals: Int): NumberFormat =
    NumberFormat.getNumberInstance(Locale.FRANCE).apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
        isGroupingUsed = true
    }

/** Ex. 1250000 -> "12 500 Ar" (MGA) / "1 250,00 €" (EUR). */
fun formatMoney(amountMinor: Long, currency: CurrencyInfo, withSymbol: Boolean = true): String {
    val text = numberFormat(currency.decimals).format(minorToUnits(amountMinor, currency))
    return if (withSymbol) "$text ${currency.symbol}" else text
}

fun formatSigned(amountMinor: Long, currency: CurrencyInfo, isExpense: Boolean): String {
    val sign = if (isExpense) "−" else "+"
    return "$sign${formatMoney(abs(amountMinor), currency)}"
}

/** Accepte "12 500", "12500", "12,5", "12.5", "1 250 Ar". */
fun parseMoneyToMinor(raw: String, currency: CurrencyInfo): Long? {
    val cleaned = raw
        .replace('\u00A0', ' ')
        .replace(" ", "")
        .replace("Ar", "", ignoreCase = true)
        .replace("€", "")
        .replace("$", "")
        .replace(',', '.')
        .trim()
    if (cleaned.isEmpty()) return null
    val value = cleaned.toDoubleOrNull() ?: return null
    if (value < 0) return null
    return unitsToMinor(value, currency)
}

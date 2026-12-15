package mg.bazary.budget.core

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FRENCH_MONTHS = listOf(
    "janvier", "février", "mars", "avril", "mai", "juin",
    "juillet", "août", "septembre", "octobre", "novembre", "décembre",
)

private val FRENCH_DAYS = listOf(
    "lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche",
)

fun monthKeyOf(date: LocalDate): String = YearMonth.from(date).toString()

fun monthKeyOf(month: YearMonth): String = month.toString()

fun parseMonthKey(key: String): YearMonth = YearMonth.parse(key)

fun YearMonth.startEpochDay(): Long = atDay(1).toEpochDay()

fun YearMonth.endEpochDay(): Long = atEndOfMonth().toEpochDay()

fun YearMonth.labelFr(): String =
    "${FRENCH_MONTHS[monthValue - 1].replaceFirstChar { it.uppercase(Locale.FRENCH) }} $year"

fun LocalDate.dayLabelFr(): String =
    "${FRENCH_DAYS[dayOfWeek.value - 1].replaceFirstChar { it.uppercase(Locale.FRENCH) }} ${dayOfMonth} " +
        FRENCH_MONTHS[monthValue - 1]

fun LocalDate.shortLabelFr(): String = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRANCE).format(this)

fun Long.toLocalDate(): LocalDate = LocalDate.ofEpochDay(this)

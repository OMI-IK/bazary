package mg.bazary.budget.data.ingest

import java.time.LocalDate
import java.util.Locale

data class ParsedReceipt(
    val merchant: String? = null,
    val totalMinor: Long? = null,
    val currencyCode: String = "MGA",
    val date: LocalDate? = null,
    val rawText: String = "",
)

/**
 * Extrait le marchand, le montant total et la date depuis le texte brut d'un reçu (OCR ML Kit).
 */
object ReceiptParser {

    private val TOTAL_LABELS = listOf(
        "net a payer", "net à payer", "total ttc", "total à payer", "total a payer",
        "montant total", "total general", "total général", "a payer", "à payer", "total",
    )

    private val NUMBER_TOKEN = Regex(
        """(\d{1,3}(?:[\s.,\u00A0]\d{3})+|\d+(?:[.,]\d{1,2})?)""",
    )

    private val DATE_DMY = Regex("""\b(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{2,4})\b""")
    private val DATE_YMD = Regex("""\b(\d{4})[/.\-](\d{1,2})[/.\-](\d{1,2})\b""")

    fun parse(rawText: String, defaultCurrencyCode: String = "MGA"): ParsedReceipt {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return ParsedReceipt(currencyCode = defaultCurrencyCode, rawText = rawText)

        val lowerAll = rawText.lowercase(Locale.ROOT)
        val currency = when {
            lowerAll.contains("eur") || lowerAll.contains("€") -> "EUR"
            lowerAll.contains("usd") || lowerAll.contains("$") -> "USD"
            lowerAll.contains("mga") || lowerAll.contains("ariary") || Regex("""\bar\b""").containsMatchIn(lowerAll) -> "MGA"
            else -> defaultCurrencyCode
        }

        val merchant = lines.firstOrNull { line ->
            line.length in 3..42 &&
                line.any { it.isLetter() } &&
                !DATE_DMY.containsMatchIn(line) &&
                !line.lowercase(Locale.ROOT).startsWith("tel") &&
                !line.lowercase(Locale.ROOT).startsWith("facture") &&
                !line.lowercase(Locale.ROOT).startsWith("ticket") &&
                !line.lowercase(Locale.ROOT).startsWith("recu") &&
                !line.lowercase(Locale.ROOT).startsWith("reçu")
        }

        var totalMinor: Long? = null
        // 1. Lignes contenant explicitement un libellé de total (du bas vers le haut).
        for (line in lines.asReversed()) {
            val lower = line.lowercase(Locale.ROOT)
            if (TOTAL_LABELS.any { lower.contains(it) }) {
                val candidate = NUMBER_TOKEN.findAll(line)
                    .mapNotNull { BankMessageParser.parseAmountToMinor(it.value, currency) }
                    .maxOrNull()
                if (candidate != null && candidate > 0L) {
                    totalMinor = candidate
                    break
                }
            }
        }

        // 2. Repli : plus grand montant trouvé sur une ligne avec devise ou format prix.
        if (totalMinor == null) {
            totalMinor = lines.flatMap { line ->
                val hasCurrency = line.contains("ar", ignoreCase = true) ||
                    line.contains("mga", ignoreCase = true) ||
                    line.contains("eur", ignoreCase = true) ||
                    line.contains("€") ||
                    line.contains("usd", ignoreCase = true) ||
                    line.contains("$")
                if (!hasCurrency) emptyList()
                else NUMBER_TOKEN.findAll(line)
                    .mapNotNull { BankMessageParser.parseAmountToMinor(it.value, currency) }
                    .toList()
            }.maxOrNull()
        }

        val date = extractDate(rawText)
        return ParsedReceipt(
            merchant = merchant,
            totalMinor = totalMinor,
            currencyCode = currency,
            date = date,
            rawText = rawText,
        )
    }

    private fun extractDate(text: String): LocalDate? {
        DATE_YMD.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo != null && d != null) {
                runCatching { return LocalDate.of(y, mo, d) }
            }
        }
        DATE_DMY.find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val rawY = m.groupValues[3].toIntOrNull()
            val y = if (rawY != null && rawY < 100) 2000 + rawY else rawY
            if (y != null && mo != null && d != null && y in 2000..2100) {
                runCatching { return LocalDate.of(y, mo, d) }
            }
        }
        return null
    }
}

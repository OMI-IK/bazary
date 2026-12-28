package mg.bazary.budget.data.ingest

import mg.bazary.budget.data.db.TxType
import java.security.MessageDigest
import java.util.Locale

data class ParsedBankTransaction(
    val amountMinor: Long,
    val currencyCode: String,
    val type: TxType,
    val provider: String,
    val note: String,
    val fingerprint: String,
)

/**
 * Analyseur heuristique de SMS et notifications bancaires / Mobile Money
 * courants à Madagascar (MVola, Orange Money, Airtel Money, BNI, BOA, SG, BMOI).
 */
object BankMessageParser {

    private val PROVIDER_RULES = listOf(
        "MVola" to listOf("mvola", "telma", "yas"),
        "Orange Money" to listOf("orange money", "orangemoney", "om "),
        "Airtel Money" to listOf("airtel money", "airtelmoney"),
        "BNI" to listOf("bni"),
        "BOA" to listOf("boa"),
        "SG Madagasikara" to listOf("bfv", "societe generale", "sg madagasikara", "sg "),
        "BMOI" to listOf("bmoi"),
    )

    private val INCOME_KEYWORDS = listOf(
        "recu", "reçu", "credit", "crédit", "virement recu", "virement reçu",
        "depot", "dépôt", "depot recu", "remboursement", "salaire", "nahazo",
        "voaray", "received", "credited",
    )

    private val EXPENSE_KEYWORDS = listOf(
        "paye", "payé", "paiement", "achat", "debit", "débit", "retrait",
        "envoye", "envoyé", "transfert", "facture", "nandoa", "nalefa",
        "paid", "debited", "sent", "withdraw",
    )

    // Montant suivi d'une devise : "15 000 Ar", "25,50 EUR", "100.000 MGA", "12.50 USD"
    private val AMOUNT_AFTER_CURRENCY = Regex(
        """(?i)(?:^|[^0-9])(\d{1,3}(?:[\s.,\u00A0]\d{3})+|\d+(?:[.,]\d{1,2})?)\s*(ar|mga|ariary|eur|€|usd|\$)\b""",
    )

    // Devise avant le montant : "MGA 15000", "Ar 15 000", "EUR 20,50"
    private val AMOUNT_BEFORE_CURRENCY = Regex(
        """(?i)\b(ar|mga|ariary|eur|€|usd|\$)\s*(\d{1,3}(?:[\s.,\u00A0]\d{3})+|\d+(?:[.,]\d{1,2})?)""",
    )

    // Contrepartie simple : "a/à/chez/vers/de <Nom>"
    private val COUNTERPARTY_REGEX = Regex(
        """(?i)\b(?:a|à|chez|vers|de|auprès de|tamin'ny|avy amin'i)\s+([A-ZÀ-ÿ][A-Za-zÀ-ÿ0-9'’\-\s]{2,36})""",
    )

    fun parse(title: String = "", body: String): ParsedBankTransaction? {
        val combined = listOf(title.trim(), body.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" — ")
        if (combined.length < 6) return null

        val lower = combined.lowercase(Locale.ROOT)
        val amountMatch = AMOUNT_AFTER_CURRENCY.find(combined)
            ?.let { it.groupValues[1] to it.groupValues[2] }
            ?: AMOUNT_BEFORE_CURRENCY.find(combined)
                ?.let { it.groupValues[2] to it.groupValues[1] }
            ?: return null

        val currency = normalizeCurrency(amountMatch.second)
        val amountMinor = parseAmountToMinor(amountMatch.first, currency) ?: return null
        if (amountMinor <= 0L) return null

        val hasIncome = INCOME_KEYWORDS.any { lower.contains(it) }
        val hasExpense = EXPENSE_KEYWORDS.any { lower.contains(it) }
        val type = when {
            hasIncome && !hasExpense -> TxType.INCOME
            else -> TxType.EXPENSE
        }

        val provider = detectProvider(lower)
        val counterparty = COUNTERPARTY_REGEX.find(combined)
            ?.groupValues?.getOrNull(1)
            ?.trim()
            ?.trimEnd('.', ',', ';', ':')
            ?.take(40)
            ?.takeIf { it.isNotBlank() }

        val note = buildString {
            append(provider)
            if (!counterparty.isNullOrBlank()) {
                append(" · ")
                append(counterparty)
            }
        }

        val fingerprint = sha256("$provider|$type|$currency|$amountMinor|${lower.take(120)}")
        return ParsedBankTransaction(
            amountMinor = amountMinor,
            currencyCode = currency,
            type = type,
            provider = provider,
            note = note,
            fingerprint = fingerprint,
        )
    }

    private fun detectProvider(lower: String): String {
        for ((name, keywords) in PROVIDER_RULES) {
            if (keywords.any { lower.contains(it) }) return name
        }
        return "Banque / SMS"
    }

    private fun normalizeCurrency(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "eur", "€" -> "EUR"
        "usd", "$" -> "USD"
        else -> "MGA"
    }

    internal fun parseAmountToMinor(raw: String, currencyCode: String): Long? {
        val cleaned = raw.replace("\u00A0", "").replace(" ", "").trim()
        if (cleaned.isEmpty()) return null
        val isMga = currencyCode == "MGA"
        return if (isMga) {
            // Ariary sans décimales : les points/virgules entre groupes de 3 chiffres sont des séparateurs de milliers.
            val digitsOnly = cleaned.replace(".", "").replace(",", "")
            digitsOnly.toLongOrNull()
        } else {
            val normalized = when {
                cleaned.contains(',') && cleaned.contains('.') -> {
                    val lastComma = cleaned.lastIndexOf(',')
                    val lastDot = cleaned.lastIndexOf('.')
                    if (lastComma > lastDot) {
                        cleaned.replace(".", "").replace(',', '.')
                    } else {
                        cleaned.replace(",", "")
                    }
                }
                cleaned.contains(',') -> {
                    val parts = cleaned.split(',')
                    if (parts.size == 2 && parts[1].length <= 2) cleaned.replace(',', '.')
                    else cleaned.replace(",", "")
                }
                cleaned.contains('.') -> {
                    val parts = cleaned.split('.')
                    if (parts.size == 2 && parts[1].length <= 2) cleaned
                    else cleaned.replace(".", "")
                }
                else -> cleaned
            }
            val value = normalized.toDoubleOrNull() ?: return null
            Math.round(value * 100.0)
        }
    }

    private fun sha256(value: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return bytes.take(8).joinToString("") { "%02x".format(it) }
    }
}

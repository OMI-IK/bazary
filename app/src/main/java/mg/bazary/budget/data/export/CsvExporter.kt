package mg.bazary.budget.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import mg.bazary.budget.data.repo.CategoryRepository
import mg.bazary.budget.data.repo.TransactionRepository
import mg.bazary.budget.data.prefs.SettingsRepository
import mg.bazary.budget.data.db.TxType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Export CSV de toutes les transactions, lisible par Excel / LibreOffice.
 * Le séparateur est le point-virgule (convention française).
 */
class CsvExporter(
    private val context: Context,
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val settingsRepository: SettingsRepository,
) {
    suspend fun export(): Uri {
        val settings = settingsRepository.current()
        val currency = settings.currency
        val categories = categoryRepository.getAll().associateBy { it.id }
        val transactions = transactionRepository.getAll()

        val builder = StringBuilder()
        builder.append('\uFEFF') // BOM pour Excel
        builder.append("Date;Type;Montant;Devise;Catégorie;Contributeur;Note\n")
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        for (tx in transactions) {
            val category = categories[tx.categoryId]?.name ?: "?"
            val type = if (tx.type == TxType.EXPENSE.name) "Dépense" else "Revenu"
            val amount = tx.amountMinor / Math.pow(10.0, currency.decimals.toDouble())
            val amountText = String.format(Locale.US, "%.${currency.decimals}f", amount)
            val note = tx.note.replace(";", ",").replace("\n", " ")
            builder.append(dateFormat.format(Date(tx.dateEpochDay * 86_400_000)))
            builder.append(';').append(type)
            builder.append(';').append(amountText)
            builder.append(';').append(currency.code)
            builder.append(';').append(category.replace(";", ","))
            builder.append(';').append(tx.contributor.replace(";", ","))
            builder.append(';').append(note)
            builder.append('\n')
        }

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "bazary_$timestamp.csv")
        file.writeText(builder.toString(), Charsets.UTF_8)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}

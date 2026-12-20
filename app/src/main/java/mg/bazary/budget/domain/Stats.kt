package mg.bazary.budget.domain

import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.data.db.TransactionEntity

data class MonthSummary(
    val expensesMinor: Long,
    val incomesMinor: Long,
) {
    val balanceMinor: Long get() = incomesMinor - expensesMinor
}

fun List<TransactionEntity>.summary(): MonthSummary {
    var expenses = 0L
    var incomes = 0L
    for (tx in this) {
        if (tx.type == TxType.EXPENSE.name) expenses += tx.amountMinor else incomes += tx.amountMinor
    }
    return MonthSummary(expenses, incomes)
}

data class CategoryAmount(
    val category: CategoryEntity?,
    val totalMinor: Long,
)

/** Agrège les dépenses par catégorie, triées décroissant. */
fun List<TransactionEntity>.expensesByCategory(
    categoriesById: Map<String, CategoryEntity>,
): List<CategoryAmount> = groupBy { it.categoryId }
    .map { (categoryId, txs) ->
        CategoryAmount(
            category = categoriesById[categoryId],
            totalMinor = txs.sumOf { it.amountMinor },
        )
    }
    .sortedByDescending { it.totalMinor }

data class ContributionAmount(
    val contributor: String,
    val totalMinor: Long,
    val count: Int,
)

/** Revenus du mois regroupés par membre contributeur (les revenus non attribués sont inclus). */
fun List<TransactionEntity>.incomeByContributor(): List<ContributionAmount> =
    filter { it.type == TxType.INCOME.name }
        .groupBy { it.contributor.trim().ifEmpty { "Sans attribution" } }
        .map { (contributor, list) ->
            ContributionAmount(
                contributor = contributor,
                totalMinor = list.sumOf { it.amountMinor },
                count = list.size,
            )
        }
        .sortedByDescending { it.totalMinor }

data class BudgetProgress(
    val category: CategoryEntity,
    val limitMinor: Long,
    val spentMinor: Long,
) {
    val remainingMinor: Long get() = (limitMinor - spentMinor).coerceAtLeast(0)
    val fraction: Float
        get() = if (limitMinor <= 0) 0f else (spentMinor.toFloat() / limitMinor.toFloat())
    val isOver: Boolean get() = spentMinor > limitMinor
    val isWarning: Boolean get() = !isOver && fraction >= 0.8f
}

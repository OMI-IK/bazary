package mg.bazary.budget.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.dayLabelFr
import mg.bazary.budget.core.endEpochDay
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.startEpochDay
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.EmptyHint
import mg.bazary.budget.ui.components.MonthSelector
import mg.bazary.budget.ui.components.PageHeader
import mg.bazary.budget.ui.components.TransactionRow
import java.time.LocalDate
import java.time.YearMonth

enum class TxFilter { ALL, EXPENSE, INCOME }

data class TransactionsUiState(
    val month: YearMonth = YearMonth.now(),
    val filter: TxFilter = TxFilter.ALL,
    val currency: CurrencyInfo = MGA,
    val transactions: List<TransactionEntity> = emptyList(),
    val categories: Map<String, CategoryEntity> = emptyMap(),
    val totalExpensesMinor: Long = 0,
    val totalIncomesMinor: Long = 0,
)

private data class Query(val month: YearMonth, val filter: TxFilter)

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(container: AppContainer) : ViewModel() {

    private val query = MutableStateFlow(Query(YearMonth.now(), TxFilter.ALL))

    val state: StateFlow<TransactionsUiState> = query
        .flatMapLatest { q ->
            combine(
                container.settingsRepository.settings,
                container.transactionRepository.observeBetween(
                    q.month.startEpochDay(),
                    q.month.endEpochDay(),
                ),
                container.categoryRepository.observeActive(),
            ) { settings, txs, categories ->
                val filtered = when (q.filter) {
                    TxFilter.ALL -> txs
                    TxFilter.EXPENSE -> txs.filter { it.type == TxType.EXPENSE.name }
                    TxFilter.INCOME -> txs.filter { it.type == TxType.INCOME.name }
                }
                TransactionsUiState(
                    month = q.month,
                    filter = q.filter,
                    currency = settings.currency,
                    transactions = filtered,
                    categories = categories.associateBy { it.id },
                    totalExpensesMinor = txs.filter { it.type == TxType.EXPENSE.name }.sumOf { it.amountMinor },
                    totalIncomesMinor = txs.filter { it.type == TxType.INCOME.name }.sumOf { it.amountMinor },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsUiState())

    fun changeMonth(month: YearMonth) {
        query.value = query.value.copy(month = month)
    }

    fun changeFilter(filter: TxFilter) {
        query.value = query.value.copy(filter = filter)
    }
}

@Composable
fun TransactionsScreen(
    onAddTransaction: () -> Unit,
    onEditTransaction: (String) -> Unit,
) {
    val viewModel = bazaryViewModel { TransactionsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                PageHeader(
                    title = "Transactions",
                    subtitle = "Dépenses ${formatMoney(state.totalExpensesMinor, state.currency)} • " +
                        "Revenus ${formatMoney(state.totalIncomesMinor, state.currency)}",
                )
            }
            item {
                MonthSelector(
                    month = state.month,
                    onMonthChange = viewModel::changeMonth,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = state.filter == TxFilter.ALL,
                        onClick = { viewModel.changeFilter(TxFilter.ALL) },
                        label = { Text("Tout") },
                    )
                    FilterChip(
                        selected = state.filter == TxFilter.EXPENSE,
                        onClick = { viewModel.changeFilter(TxFilter.EXPENSE) },
                        label = { Text("Dépenses") },
                    )
                    FilterChip(
                        selected = state.filter == TxFilter.INCOME,
                        onClick = { viewModel.changeFilter(TxFilter.INCOME) },
                        label = { Text("Revenus") },
                    )
                }
            }
            if (state.transactions.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EmptyHint("Aucune transaction sur ce mois.")
                        OutlinedButton(onClick = onAddTransaction) {
                            Text("Ajouter une transaction")
                        }
                    }
                }
            } else {
                val grouped = state.transactions
                    .groupBy { it.dateEpochDay }
                    .toSortedMap(compareByDescending { it })
                grouped.forEach { (epochDay, dayTransactions) ->
                    item(key = "day-$epochDay") {
                        DayHeader(
                            date = LocalDate.ofEpochDay(epochDay),
                            dayTransactions = dayTransactions,
                            currency = state.currency,
                        )
                    }
                    items(dayTransactions, key = { it.id }) { tx ->
                        TransactionRow(
                            tx = tx,
                            category = state.categories[tx.categoryId],
                            currency = state.currency,
                            onClick = { onEditTransaction(tx.id) },
                        )
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(96.dp)) }
        }

        FloatingActionButton(
            onClick = onAddTransaction,
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Ajouter")
        }
    }
}

@Composable
private fun DayHeader(
    date: LocalDate,
    dayTransactions: List<TransactionEntity>,
    currency: CurrencyInfo,
) {
    val expenses = dayTransactions.filter { it.type == TxType.EXPENSE.name }.sumOf { it.amountMinor }
    val incomes = dayTransactions.filter { it.type == TxType.INCOME.name }.sumOf { it.amountMinor }
    val net = incomes - expenses
    Column {
        HorizontalDivider(modifier = Modifier.padding(top = 12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = date.dayLabelFr(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = (if (net >= 0) "+" else "−") + formatMoney(kotlin.math.abs(net), currency),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (net >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

package mg.bazary.budget.ui.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.endEpochDay
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.minorToUnits
import mg.bazary.budget.core.parseMoneyToMinor
import mg.bazary.budget.core.startEpochDay
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.BudgetBar
import mg.bazary.budget.ui.components.CategoryBadge
import mg.bazary.budget.ui.components.EmptyHint
import mg.bazary.budget.ui.components.MonthSelector
import mg.bazary.budget.ui.components.PageHeader
import java.time.YearMonth
import java.util.Locale

data class BudgetRowState(
    val category: CategoryEntity,
    val limitMinor: Long,
    val spentMinor: Long,
)

data class BudgetsUiState(
    val month: YearMonth = YearMonth.now(),
    val currency: CurrencyInfo = MGA,
    val rows: List<BudgetRowState> = emptyList(),
) {
    val totalLimit: Long get() = rows.sumOf { it.limitMinor }
    val totalSpent: Long get() = rows.filter { it.limitMinor > 0 }.sumOf { it.spentMinor }
    val totalSpentAll: Long get() = rows.sumOf { it.spentMinor }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(private val container: AppContainer) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<BudgetsUiState> = month
        .flatMapLatest { m ->
            combine(
                container.settingsRepository.settings,
                container.categoryRepository.observeActive(),
                container.budgetRepository.observeForMonth(m.toString()),
                container.transactionRepository.observeBetween(m.startEpochDay(), m.endEpochDay()),
            ) { settings, categories, budgets, txs ->
                val limits = budgets.associate { it.categoryId to it.limitMinor }
                val spent = txs.filter { it.type == TxType.EXPENSE.name }
                    .groupBy { it.categoryId }
                    .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
                BudgetsUiState(
                    month = m,
                    currency = settings.currency,
                    rows = categories
                        .filter { it.type == TxType.EXPENSE.name }
                        .map {
                            BudgetRowState(
                                category = it,
                                limitMinor = limits[it.id] ?: 0L,
                                spentMinor = spent[it.id] ?: 0L,
                            )
                        },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsUiState())

    fun changeMonth(newMonth: YearMonth) {
        month.value = newMonth
    }

    fun setLimit(categoryId: String, text: String, currency: CurrencyInfo) {
        val parsed = parseMoneyToMinor(text, currency) ?: 0L
        viewModelScope.launch {
            container.budgetRepository.setLimit(categoryId, month.value.toString(), parsed)
        }
    }

    fun copyPreviousMonth() {
        val current = month.value
        viewModelScope.launch {
            container.budgetRepository.copyFrom(current.minusMonths(1).toString(), current.toString())
        }
    }
}

@Composable
fun BudgetsScreen(
    onOpenRecurring: () -> Unit,
    onOpenMarket: () -> Unit,
) {
    val viewModel = bazaryViewModel { BudgetsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editingRow by remember { mutableStateOf<BudgetRowState?>(null) }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            PageHeader(
                title = "Budgets",
                subtitle = "Limites mensuelles par catégorie",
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
            BudgetSummaryCard(state = state, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        item {
            OutlinedCard(
                onClick = { viewModel.copyPreviousMonth() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Reprendre les budgets du mois précédent",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        item {
            OutlinedCard(
                onClick = onOpenRecurring,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Repeat, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dépenses récurrentes", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Loyer, abonnements, factures",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
        }
        item {
            OutlinedCard(
                onClick = onOpenMarket,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.ShoppingCart, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Marché & Menus", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Menu de la semaine, courses, prévisionnel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
        }
        item {
            Text(
                text = "Catégories de dépenses",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp),
            )
        }
        if (state.rows.isEmpty()) {
            item { EmptyHint("Aucune catégorie de dépense.") }
        } else {
            items(state.rows, key = { it.category.id }) { row ->
                BudgetRow(
                    row = row,
                    currency = state.currency,
                    onClick = { editingRow = row },
                )
            }
        }
        item { Spacer(modifier = Modifier.height(90.dp)) }
    }

    val row = editingRow
    if (row != null) {
        BudgetLimitDialog(
            row = row,
            currency = state.currency,
            onDismiss = { editingRow = null },
            onConfirm = { text ->
                viewModel.setLimit(row.category.id, text, state.currency)
                editingRow = null
            },
        )
    }
}

@Composable
private fun BudgetSummaryCard(state: BudgetsUiState, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = "Total budgété",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                text = formatMoney(state.totalLimit, state.currency),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column {
                    Text(
                        "Dépensé",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        formatMoney(state.totalSpent, state.currency),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                Column {
                    Text(
                        "Reste",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        formatMoney((state.totalLimit - state.totalSpent).coerceAtLeast(0), state.currency),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun BudgetRow(
    row: BudgetRowState,
    currency: CurrencyInfo,
    onClick: () -> Unit,
) {
    val hasLimit = row.limitMinor > 0
    val fraction = if (hasLimit) row.spentMinor.toFloat() / row.limitMinor.toFloat() else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 9.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(emoji = row.category.emoji, colorArgb = row.category.colorArgb, size = 36.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(row.category.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (hasLimit) {
                        "${formatMoney(row.spentMinor, currency)} / ${formatMoney(row.limitMinor, currency)}"
                    } else {
                        "Dépensé : ${formatMoney(row.spentMinor, currency)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (hasLimit && fraction >= 1f) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            Text(
                text = if (hasLimit) {
                    "${(fraction * 100).toInt()} %"
                } else {
                    "Définir"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (hasLimit) {
            Spacer(modifier = Modifier.height(6.dp))
            BudgetBar(fraction = fraction)
        }
    }
}

@Composable
private fun BudgetLimitDialog(
    row: BudgetRowState,
    currency: CurrencyInfo,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val initial = remember {
        if (row.limitMinor == 0L) "" else {
            if (currency.decimals == 0) row.limitMinor.toString()
            else String.format(Locale.US, "%.${currency.decimals}f", minorToUnits(row.limitMinor, currency))
        }
    }
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Budget : ${row.category.name}") },
        text = {
            Column {
                Text(
                    text = "Dépensé ce mois : ${formatMoney(row.spentMinor, currency)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { value ->
                        text = value.filter { it.isDigit() || it == ',' || it == '.' || it == ' ' }
                    },
                    label = { Text("Limite mensuelle") },
                    suffix = { Text(currency.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

package mg.bazary.budget.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.endEpochDay
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.startEpochDay
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.domain.BudgetProgress
import mg.bazary.budget.domain.MonthSummary
import mg.bazary.budget.domain.summary
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.BrandWordmark
import mg.bazary.budget.ui.components.BudgetBar
import mg.bazary.budget.ui.components.CategoryBadge
import mg.bazary.budget.ui.components.EmptyHint
import mg.bazary.budget.ui.components.MonthSelector
import mg.bazary.budget.ui.components.PageHeader
import mg.bazary.budget.ui.components.TransactionRow
import mg.bazary.budget.ui.whatsnew.WhatsNewDialog
import mg.bazary.budget.ui.whatsnew.WhatsNewRepository
import java.time.YearMonth

data class HomeUiState(
    val month: YearMonth = YearMonth.now(),
    val household: String = "Ny tranoko",
    val currency: CurrencyInfo = MGA,
    val summary: MonthSummary = MonthSummary(0, 0),
    val recent: List<TransactionEntity> = emptyList(),
    val categories: Map<String, CategoryEntity> = emptyMap(),
    val budgets: List<BudgetProgress> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(container: AppContainer) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<HomeUiState> = month
        .flatMapLatest { m ->
            combine(
                container.settingsRepository.settings,
                container.transactionRepository.observeBetween(m.startEpochDay(), m.endEpochDay()),
                container.categoryRepository.observeActive(),
                container.transactionRepository.observeRecent(6),
                container.budgetRepository.observeForMonth(m.toString()),
            ) { settings, txs, categories, recent, budgets ->
                val categoriesById = categories.associateBy { it.id }
                val spentByCategory = txs
                    .filter { it.type == TxType.EXPENSE.name }
                    .groupBy { it.categoryId }
                    .mapValues { (_, list) -> list.sumOf { it.amountMinor } }
                val progress = budgets.mapNotNull { budget ->
                    val category = categoriesById[budget.categoryId] ?: return@mapNotNull null
                    BudgetProgress(
                        category = category,
                        limitMinor = budget.limitMinor,
                        spentMinor = spentByCategory[budget.categoryId] ?: 0L,
                    )
                }.sortedByDescending { it.fraction }
                HomeUiState(
                    month = m,
                    household = settings.householdName,
                    currency = settings.currency,
                    summary = txs.summary(),
                    recent = recent,
                    categories = categoriesById,
                    budgets = progress,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun changeMonth(newMonth: YearMonth) {
        month.value = newMonth
    }
}

@Composable
fun HomeScreen(
    onAddTransaction: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTransactions: () -> Unit,
    onOpenBudgets: () -> Unit,
) {
    val viewModel = bazaryViewModel { HomeViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val whatsNew = remember { WhatsNewRepository.load(context) }
    val seenVersion by WhatsNewRepository.seenVersionFlow(context)
        .collectAsStateWithLifecycle(initialValue = null)
    var showWhatsNew by remember { mutableStateOf(false) }

    val hasUnseenNews = whatsNew != null && seenVersion != null && seenVersion != whatsNew.version

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                PageHeader(
                    title = "Bazary",
                    subtitle = state.household,
                    titleContent = { BrandWordmark() },
                    actions = {
                        IconButton(onClick = { if (whatsNew != null) showWhatsNew = true }) {
                            BadgedBox(
                                badge = {
                                    if (hasUnseenNews) {
                                        Badge()
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = "Nouveautés")
                            }
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Réglages")
                        }
                    },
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
                BalanceCard(
                    summary = state.summary,
                    currency = state.currency,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item {
                SectionHeader(
                    title = "Budgets du mois",
                    actionLabel = "Voir tout",
                    onAction = onOpenBudgets,
                )
            }
            if (state.budgets.isEmpty()) {
                item {
                    OutlinedCard(
                        onClick = onOpenBudgets,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Text(
                            text = "Aucun budget défini pour ce mois — Appuie ici pour fixer des limites par catégorie.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(state.budgets.take(4)) { progress ->
                    BudgetLine(
                        progress = progress,
                        currency = state.currency,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
            }
            item {
                SectionHeader(
                    title = "Dernières transactions",
                    actionLabel = "Voir tout",
                    onAction = onOpenTransactions,
                )
            }
            if (state.recent.isEmpty()) {
                item { EmptyHint("Aucune transaction pour le moment.\nAppuie sur + pour enregistrer ta première dépense.") }
            } else {
                items(state.recent, key = { it.id }) { tx ->
                    TransactionRow(
                        tx = tx,
                        category = state.categories[tx.categoryId],
                        currency = state.currency,
                        onClick = onOpenTransactions,
                    )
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
            Icon(Icons.Filled.Add, contentDescription = "Ajouter une transaction")
        }
    }

    if (showWhatsNew && whatsNew != null) {
        WhatsNewDialog(
            content = whatsNew,
            onDismiss = {
                showWhatsNew = false
                scope.launch {
                    WhatsNewRepository.markSeen(context.applicationContext, whatsNew.version)
                }
            },
        )
    }
}

@Composable
private fun BalanceCard(
    summary: MonthSummary,
    currency: CurrencyInfo,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiary),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Solde du mois",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.8f),
            )
            Text(
                text = formatMoney(summary.balanceMinor, currency),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onTertiary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MiniStat(
                    label = "Revenus",
                    value = formatMoney(summary.incomesMinor, currency),
                    icon = Icons.Filled.TrendingUp,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f))
                        .padding(12.dp),
                )
                MiniStat(
                    label = "Dépenses",
                    value = formatMoney(summary.expensesMinor, currency),
                    icon = Icons.Filled.TrendingDown,
                    contentColor = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.28f))
                        .padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniStat(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.width(16.dp),
                tint = contentColor.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.85f),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 18.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun BudgetLine(
    progress: BudgetProgress,
    currency: CurrencyInfo,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryBadge(
                emoji = progress.category.emoji,
                colorArgb = progress.category.colorArgb,
                size = 34.dp,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = progress.category.name,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${formatMoney(progress.spentMinor, currency)} / ${formatMoney(progress.limitMinor, currency)}",
                style = MaterialTheme.typography.labelMedium,
                color = if (progress.isOver) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        BudgetBar(fraction = progress.fraction)
    }
}

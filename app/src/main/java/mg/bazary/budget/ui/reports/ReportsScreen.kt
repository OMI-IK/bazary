package mg.bazary.budget.ui.reports

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
import mg.bazary.budget.core.endEpochDay
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.labelFr
import mg.bazary.budget.core.startEpochDay
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.domain.ContributionAmount
import mg.bazary.budget.domain.incomeByContributor
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.EmptyHint
import mg.bazary.budget.ui.components.MonthSelector
import mg.bazary.budget.ui.components.PageHeader
import java.time.YearMonth
import kotlin.math.roundToInt

data class CategorySlice(
    val category: CategoryEntity?,
    val amountMinor: Long,
    val share: Float,
)

data class MonthBar(
    val month: YearMonth,
    val expensesMinor: Long,
)

data class ReportsUiState(
    val month: YearMonth = YearMonth.now(),
    val currency: CurrencyInfo = MGA,
    val expensesMinor: Long = 0,
    val incomesMinor: Long = 0,
    val slices: List<CategorySlice> = emptyList(),
    val trend: List<MonthBar> = emptyList(),
    val contributions: List<ContributionAmount> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(container: AppContainer) : ViewModel() {

    private val month = MutableStateFlow(YearMonth.now())

    val state: StateFlow<ReportsUiState> = month
        .flatMapLatest { m ->
            val start = m.minusMonths(5).atDay(1)
            val end = m.atEndOfMonth()
            combine(
                container.settingsRepository.settings,
                container.categoryRepository.observeActive(),
                container.transactionRepository.observeBetween(start.toEpochDay(), end.toEpochDay()),
            ) { settings, categories, txs ->
                val categoriesById = categories.associateBy { it.id }
                val monthTxs = txs.filter {
                    it.dateEpochDay in m.startEpochDay()..m.endEpochDay()
                }
                val expenses = monthTxs.filter { it.type == TxType.EXPENSE.name }
                    .sumOf { it.amountMinor }
                val incomes = monthTxs.filter { it.type == TxType.INCOME.name }
                    .sumOf { it.amountMinor }
                val slices = monthTxs
                    .filter { it.type == TxType.EXPENSE.name }
                    .groupBy { it.categoryId }
                    .map { (categoryId, list) ->
                        val total = list.sumOf { it.amountMinor }
                        CategorySlice(
                            category = categoriesById[categoryId],
                            amountMinor = total,
                            share = if (expenses == 0L) 0f else total.toFloat() / expenses.toFloat(),
                        )
                    }
                    .sortedByDescending { it.amountMinor }
                val trend = (0..5).map { offset ->
                    val tm = m.minusMonths((5 - offset).toLong())
                    val total = txs.filter {
                        it.type == TxType.EXPENSE.name &&
                            it.dateEpochDay in tm.startEpochDay()..tm.endEpochDay()
                    }.sumOf { it.amountMinor }
                    MonthBar(month = tm, expensesMinor = total)
                }
                ReportsUiState(
                    month = m,
                    currency = settings.currency,
                    expensesMinor = expenses,
                    incomesMinor = incomes,
                    slices = slices,
                    trend = trend,
                    contributions = monthTxs.incomeByContributor(),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReportsUiState())

    fun changeMonth(newMonth: YearMonth) {
        month.value = newMonth
    }
}

@Composable
fun ReportsScreen() {
    val viewModel = bazaryViewModel { ReportsViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            PageHeader(title = "Rapports", subtitle = "Répartition et évolution des dépenses")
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
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SummaryTile(
                    label = "Dépenses",
                    value = formatMoney(state.expensesMinor, state.currency),
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                SummaryTile(
                    label = "Revenus",
                    value = formatMoney(state.incomesMinor, state.currency),
                    container = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Contributions aux revenus",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Qui a apporté les revenus du foyer ce mois",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (state.contributions.isEmpty()) {
                        EmptyHint("Aucun revenu enregistré ce mois.")
                    } else {
                        state.contributions.forEach { contribution ->
                            val share = if (state.incomesMinor == 0L) 0f
                            else contribution.totalMinor.toFloat() / state.incomesMinor.toFloat()
                            Column(modifier = Modifier.padding(vertical = 5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = contribution.contributor,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = "${(share * 100).roundToInt()} %",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = formatMoney(contribution.totalMinor, state.currency),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.surface),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(share.coerceIn(0f, 1f))
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(MaterialTheme.colorScheme.primary),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Dépenses par catégorie",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (state.slices.isEmpty()) {
                        EmptyHint("Aucune dépense enregistrée ce mois.")
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpensePieChart(
                                slices = state.slices,
                                modifier = Modifier.size(150.dp),
                            )
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                state.slices.take(5).forEach { slice ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(sliceColor(slice)),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${slice.category?.name ?: "?"}  ${(slice.share * 100).roundToInt()} %",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        state.slices.take(8).forEach { slice ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(sliceColor(slice)),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = slice.category?.name ?: "Sans catégorie",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatMoney(slice.amountMinor, state.currency),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "6 derniers mois",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    ExpenseTrendChart(state = state)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(90.dp)) }
    }
}

private fun sliceColor(slice: CategorySlice): Color =
    Color(slice.category?.colorArgb ?: 0xFF8A7E73)

@Composable
private fun ExpensePieChart(
    slices: List<CategorySlice>,
    modifier: Modifier = Modifier,
) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier = modifier) {
        val strokeWidth = size.minDimension * 0.22f
        val inset = strokeWidth / 2f
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        drawArc(
            color = track,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeWidth),
        )
        var startAngle = -90f
        slices.forEach { slice ->
            val sweep = slice.share * 360f
            if (sweep > 0f) {
                drawArc(
                    color = sliceColor(slice),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth),
                )
            }
            startAngle += sweep
        }
    }
}

@Composable
private fun ExpenseTrendChart(state: ReportsUiState) {
    val max = state.trend.maxOfOrNull { it.expensesMinor } ?: 0L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        state.trend.forEach { bar ->
            val fraction = if (max == 0L) 0f else bar.expensesMinor.toFloat() / max.toFloat()
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .width(24.dp)
                        .height((110.dp * fraction).coerceAtLeast(4.dp))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(
                            if (bar.month == state.month) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = bar.month.labelFr().take(4),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SummaryTile(
    label: String,
    value: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.8f))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = content,
            )
        }
    }
}

package mg.bazary.budget.ui.recurring

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.parseMoneyToMinor
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.RecurringEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.CategoryBadge
import mg.bazary.budget.ui.components.EmptyHint
import mg.bazary.budget.ui.components.PageHeader

data class RecurringUiState(
    val rules: List<RecurringEntity> = emptyList(),
    val categories: Map<String, CategoryEntity> = emptyMap(),
    val allCategories: List<CategoryEntity> = emptyList(),
    val currency: CurrencyInfo = MGA,
    val members: List<String> = emptyList(),
)

class RecurringViewModel(private val container: AppContainer) : ViewModel() {

    val state: StateFlow<RecurringUiState> = combine(
        container.settingsRepository.settings,
        container.categoryRepository.observeActive(),
        container.recurringRepository.observeAll(),
    ) { settings, categories, rules ->
        RecurringUiState(
            rules = rules,
            categories = categories.associateBy { it.id },
            allCategories = categories,
            currency = settings.currency,
            members = settings.members,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecurringUiState())

    fun add(amountText: String, type: TxType, categoryId: String, day: Int, note: String, contributor: String = "") {
        val currency = state.value.currency
        val amount = parseMoneyToMinor(amountText, currency) ?: return
        if (amount <= 0) return
        viewModelScope.launch {
            container.recurringRepository.save(
                amountMinor = amount,
                type = type,
                categoryId = categoryId,
                note = note,
                dayOfMonth = day,
                contributor = if (type == TxType.INCOME) contributor else "",
            )
            container.generateRecurring()
        }
    }

    fun delete(id: String) {
        viewModelScope.launch { container.recurringRepository.delete(id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringScreen(onBack: () -> Unit) {
    val viewModel = bazaryViewModel { RecurringViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "Retour")
                    }
                    Text("Dépenses récurrentes", style = MaterialTheme.typography.titleLarge)
                }
            }
            item {
                Text(
                    "Ces transactions sont créées automatiquement chaque mois à la date choisie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
            if (state.rules.isEmpty()) {
                item { EmptyHint("Aucune dépense récurrente.\nAjoute le loyer, l'électricité ou un abonnement.") }
            } else {
                items(state.rules, key = { it.id }) { rule ->
                    val category = state.categories[rule.categoryId]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(
                            emoji = category?.emoji ?: "🔁",
                            colorArgb = category?.colorArgb ?: 0xFF8A5A44,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category?.name ?: "Catégorie",
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = (if (rule.note.isNotBlank()) rule.note + " • " else "") +
                                    (if (rule.type == TxType.INCOME.name && rule.contributor.isNotBlank()) {
                                        "👤 ${rule.contributor} • "
                                    } else "") +
                                    "Le ${rule.dayOfMonth} de chaque mois",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = formatMoney(rule.amountMinor, state.currency),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        IconButton(onClick = { viewModel.delete(rule.id) }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Supprimer",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(96.dp)) }
        }

        FloatingActionButton(
            onClick = { showDialog = true },
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Ajouter une dépense récurrente")
        }
    }

    if (showDialog) {
        AddRecurringDialog(
            currency = state.currency,
            categories = state.allCategories,
            members = state.members,
            onDismiss = { showDialog = false },
            onConfirm = { amount, type, categoryId, day, note, contributor ->
                viewModel.add(amount, type, categoryId, day, note, contributor)
                showDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRecurringDialog(
    currency: CurrencyInfo,
    categories: List<CategoryEntity>,
    members: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String, TxType, String, Int, String, String) -> Unit,
) {
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var contributor by remember { mutableStateOf("") }
    var dayText by remember { mutableStateOf("1") }
    var type by remember { mutableStateOf(TxType.EXPENSE) }
    val filtered = categories.filter { it.type == type.name }
    var categoryId by remember { mutableStateOf(filtered.firstOrNull()?.id.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle dépense récurrente") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TxType.EXPENSE,
                        onClick = {
                            type = TxType.EXPENSE
                            categoryId = categories.firstOrNull { it.type == type.name }?.id.orEmpty()
                        },
                        label = { Text("Dépense") },
                    )
                    FilterChip(
                        selected = type == TxType.INCOME,
                        onClick = {
                            type = TxType.INCOME
                            categoryId = categories.firstOrNull { it.type == type.name }?.id.orEmpty()
                            if (contributor.isBlank() && members.size == 1) contributor = members.first()
                        },
                        label = { Text("Revenu") },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = amount,
                    onValueChange = { value ->
                        amount = value.filter { it.isDigit() || it == ',' || it == '.' || it == ' ' }
                    },
                    label = { Text("Montant") },
                    suffix = { Text(currency.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { value -> dayText = value.filter { it.isDigit() }.take(2) },
                    label = { Text("Jour du mois (1-28)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (ex. Loyer)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (type == TxType.INCOME) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Contribution au foyer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (members.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            members.forEach { member ->
                                FilterChip(
                                    selected = contributor.equals(member, ignoreCase = true),
                                    onClick = {
                                        contributor = if (contributor.equals(member, ignoreCase = true)) "" else member
                                    },
                                    label = { Text(member) },
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = contributor,
                        onValueChange = { contributor = it },
                        label = { Text("Membre contributeur (optionnel)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Catégorie",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    filtered.forEach { category ->
                        FilterChip(
                            selected = categoryId == category.id,
                            onClick = { categoryId = category.id },
                            label = { Text(category.name) },
                            leadingIcon = { Text(category.emoji) },
                        )
                    }
                }
                if (error != null) {
                    Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val day = dayText.toIntOrNull() ?: 0
                if (amount.isBlank() || categoryId.isBlank() || day !in 1..28) {
                    error = "Vérifie le montant, la catégorie et le jour (1-28)."
                } else {
                    onConfirm(amount, type, categoryId, day, note, if (type == TxType.INCOME) contributor else "")
                }
            }) { Text("Ajouter") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

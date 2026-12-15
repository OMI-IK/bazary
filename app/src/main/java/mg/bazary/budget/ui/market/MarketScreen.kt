package mg.bazary.budget.ui.market

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestaurantMenu
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.minorToUnits
import mg.bazary.budget.core.parseMoneyToMinor
import mg.bazary.budget.data.db.GroceryItemEntity
import mg.bazary.budget.data.db.MealPlanEntity
import mg.bazary.budget.data.db.MealSlot
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.EmptyHint
import java.time.LocalDate
import java.util.Locale

private val DAY_LABELS = listOf("", "Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")
private val DAY_FULL_LABELS = listOf("", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
private val DEFAULT_AISLES = listOf(
    "Féculents",
    "Protéines",
    "Œufs & Légumineuses",
    "Légumes",
    "Fruits",
    "Petit-déjeuner",
    "Produits divers",
)

data class MarketUiState(
    val currency: CurrencyInfo = MGA,
    val meals: List<MealPlanEntity> = emptyList(),
    val groceries: List<GroceryItemEntity> = emptyList(),
    val feedback: String? = null,
) {
    val totalEstimatedMinor: Long get() = groceries.sumOf { it.estimatedTotalMinor }
    val checkedCount: Int get() = groceries.count { it.checked }
    val checkedTotalMinor: Long
        get() = groceries.filter { it.checked }.sumOf {
            if (it.actualTotalMinor > 0L) it.actualTotalMinor else it.estimatedTotalMinor
        }
}

class MarketViewModel(private val container: AppContainer) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    val state: StateFlow<MarketUiState> = combine(
        container.settingsRepository.settings,
        container.marketRepository.observeMeals(),
        container.marketRepository.observeGroceries(),
        feedback,
    ) { settings, meals, groceries, msg ->
        MarketUiState(
            currency = settings.currency,
            meals = meals,
            groceries = groceries,
            feedback = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MarketUiState())

    fun saveMeal(day: Int, slot: String, title: String, note: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            container.marketRepository.saveMeal(day, slot, title, note)
        }
    }

    fun toggleGrocery(item: GroceryItemEntity) {
        viewModelScope.launch {
            container.marketRepository.toggleChecked(item)
        }
    }

    fun saveGrocery(
        id: String?,
        aisle: String,
        name: String,
        quantityLabel: String,
        estimatedText: String,
        actualText: String,
        note: String,
    ) {
        if (name.isBlank()) return
        val currency = state.value.currency
        val estimated = parseMoneyToMinor(estimatedText, currency) ?: 0L
        val actual = parseMoneyToMinor(actualText, currency) ?: 0L
        viewModelScope.launch {
            container.marketRepository.saveGrocery(
                id = id,
                aisle = aisle,
                name = name,
                quantityLabel = quantityLabel,
                estimatedTotalMinor = estimated,
                actualTotalMinor = actual,
                note = note,
            )
        }
    }

    fun deleteGrocery(id: String) {
        viewModelScope.launch {
            container.marketRepository.deleteGrocery(id)
        }
    }

    fun resetChecked() {
        viewModelScope.launch {
            container.marketRepository.resetChecked()
            feedback.value = "Liste réinitialisée pour une nouvelle semaine."
        }
    }

    fun recordCheckedAsExpense() {
        viewModelScope.launch {
            val total = container.marketRepository.recordCheckedAsExpense()
            feedback.value = if (total > 0L) {
                "Dépense de ${formatMoney(total, state.value.currency)} enregistrée dans Alimentation."
            } else {
                "Aucun montant défini sur les articles cochés."
            }
        }
    }

    fun consumeFeedback() {
        feedback.value = null
    }
}

@Composable
fun MarketScreen(onBack: () -> Unit) {
    val viewModel = bazaryViewModel { MarketViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var editingGrocery by remember { mutableStateOf<GroceryItemEntity?>(null) }
    var addingGrocery by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Marché & Menus", style = MaterialTheme.typography.titleLarge)
                Text(
                    "5 adultes + 3 enfants",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (tab == 1 && state.checkedCount > 0) {
                IconButton(onClick = viewModel::resetChecked) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Tout décocher")
                }
            }
        }

        TabRow(selectedTabIndex = tab) {
            Tab(
                selected = tab == 0,
                onClick = { tab = 0 },
                text = { Text("Menus", maxLines = 1, softWrap = false) },
                icon = { Icon(Icons.Filled.RestaurantMenu, contentDescription = null) },
            )
            Tab(
                selected = tab == 1,
                onClick = { tab = 1 },
                text = { Text("Courses", maxLines = 1, softWrap = false) },
                icon = { Icon(Icons.Filled.ShoppingCart, contentDescription = null) },
            )
            Tab(
                selected = tab == 2,
                onClick = { tab = 2 },
                text = { Text("Budget", maxLines = 1, softWrap = false) },
                icon = { Icon(Icons.Filled.PieChart, contentDescription = null) },
            )
        }

        state.feedback?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { viewModel.consumeFeedback() },
            ) {
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            when (tab) {
                0 -> MenusTab(
                    meals = state.meals,
                    onSaveMeal = viewModel::saveMeal,
                )
                1 -> GroceriesTab(
                    state = state,
                    onToggle = viewModel::toggleGrocery,
                    onEdit = { editingGrocery = it },
                    onAdd = { addingGrocery = true },
                    onRecordExpense = viewModel::recordCheckedAsExpense,
                )
                else -> BudgetPreviewTab(state = state)
            }
        }
    }

    val target = editingGrocery
    if (target != null || addingGrocery) {
        GroceryEditDialog(
            item = target,
            currency = state.currency,
            onDismiss = {
                editingGrocery = null
                addingGrocery = false
            },
            onSave = { aisle, name, qty, estimated, actual, note ->
                viewModel.saveGrocery(target?.id, aisle, name, qty, estimated, actual, note)
                editingGrocery = null
                addingGrocery = false
            },
            onDelete = target?.let {
                {
                    viewModel.deleteGrocery(it.id)
                    editingGrocery = null
                }
            },
        )
    }
}

@Composable
private fun MenusTab(
    meals: List<MealPlanEntity>,
    onSaveMeal: (Int, String, String, String) -> Unit,
) {
    val todayIndex = remember { LocalDate.now().dayOfWeek.value }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayIndex) }
    var editingSlot by remember { mutableStateOf<Pair<MealSlot, MealPlanEntity?>?>(null) }

    val dayMeals = remember(meals, selectedDay) {
        meals.filter { it.dayOfWeek == selectedDay }.associateBy { it.slot }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items((1..7).toList()) { day ->
                FilterChip(
                    selected = selectedDay == day,
                    onClick = { selectedDay = day },
                    label = { Text(DAY_LABELS[day]) },
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = DAY_FULL_LABELS.getOrElse(selectedDay) { "" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            items(MealSlot.entries) { slot ->
                val meal = dayMeals[slot.name]
                OutlinedCard(
                    onClick = { editingSlot = slot to meal },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = slot.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = meal?.title?.ifBlank { "Non défini" } ?: "Non défini",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (!meal?.note.isNullOrBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = meal?.note.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Modifier",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val editing = editingSlot
    if (editing != null) {
        MealEditDialog(
            dayLabel = DAY_FULL_LABELS.getOrElse(selectedDay) { "" },
            slot = editing.first,
            existing = editing.second,
            onDismiss = { editingSlot = null },
            onSave = { title, note ->
                onSaveMeal(selectedDay, editing.first.name, title, note)
                editingSlot = null
            },
        )
    }
}

@Composable
private fun GroceriesTab(
    state: MarketUiState,
    onToggle: (GroceryItemEntity) -> Unit,
    onEdit: (GroceryItemEntity) -> Unit,
    onAdd: () -> Unit,
    onRecordExpense: () -> Unit,
) {
    val grouped = remember(state.groceries) {
        state.groceries.groupBy { it.aisle }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f)) {
            if (state.groceries.isEmpty()) {
                EmptyHint("Liste de courses vide.\nAppuie sur + pour ajouter un produit.")
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 88.dp),
                ) {
                    grouped.forEach { (aisle, itemsInAisle) ->
                        item(key = "aisle-$aisle") {
                            Text(
                                text = aisle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp),
                            )
                        }
                        items(itemsInAisle, key = { it.id }) { item ->
                            GroceryRow(
                                item = item,
                                currency = state.currency,
                                onToggle = { onToggle(item) },
                                onClick = { onEdit(item) },
                            )
                        }
                    }
                }
            }

            FloatingActionButton(
                onClick = onAdd,
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Ajouter un article")
            }
        }

        if (state.checkedCount > 0) {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${state.checkedCount} article(s) coché(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = formatMoney(state.checkedTotalMinor, state.currency),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Button(onClick = onRecordExpense) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Valider dépense")
                    }
                }
            }
        }
    }
}

@Composable
private fun GroceryRow(
    item: GroceryItemEntity,
    currency: CurrencyInfo,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val displayedAmount = if (item.actualTotalMinor > 0L) item.actualTotalMinor else item.estimatedTotalMinor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.checked, onCheckedChange = { onToggle() })
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val details = listOfNotNull(
                item.quantityLabel.takeIf { it.isNotBlank() },
                item.perMealLabel.takeIf { it.isNotBlank() }?.let { "repas : $it" },
            ).joinToString(" • ")
            if (details.isNotBlank()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (displayedAmount > 0L) {
            Text(
                text = formatMoney(displayedAmount, currency),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (item.actualTotalMinor > 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BudgetPreviewTab(state: MarketUiState) {
    val byAisle = remember(state.groceries) {
        state.groceries.groupBy { it.aisle }.map { (aisle, list) ->
            Triple(
                aisle,
                list.sumOf { it.estimatedTotalMinor },
                list.filter { it.checked || it.actualTotalMinor > 0L }.sumOf {
                    if (it.actualTotalMinor > 0L) it.actualTotalMinor else it.estimatedTotalMinor
                },
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "Budget courses estimatif (semaine)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = formatMoney(state.totalEstimatedMinor, state.currency),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Repère : ~${formatMoney(state.totalEstimatedMinor / 7L, state.currency)} / jour pour 8 personnes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                    )
                    if (state.checkedTotalMinor > 0L) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Panier coché : ${formatMoney(state.checkedTotalMinor, state.currency)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        items(byAisle) { (aisle, estimated, actual) ->
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(aisle, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        if (actual > 0L) {
                            Text(
                                text = "Coché / réel : ${formatMoney(actual, state.currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Text(
                        text = formatMoney(estimated, state.currency),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun MealEditDialog(
    dayLabel: String,
    slot: MealSlot,
    existing: MealPlanEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var note by remember { mutableStateOf(existing?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$dayLabel • ${slot.label}") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Plat / menu") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (enfants, portions, variantes…)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, note) }, enabled = title.isNotBlank()) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

@Composable
private fun GroceryEditDialog(
    item: GroceryItemEntity?,
    currency: CurrencyInfo,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String) -> Unit,
    onDelete: (() -> Unit)?,
) {
    fun formatMinorInput(minor: Long): String = when {
        minor <= 0L -> ""
        currency.decimals == 0 -> minor.toString()
        else -> String.format(Locale.US, "%.${currency.decimals}f", minorToUnits(minor, currency))
    }

    var aisle by remember { mutableStateOf(item?.aisle ?: DEFAULT_AISLES.first()) }
    var name by remember { mutableStateOf(item?.name.orEmpty()) }
    var quantity by remember { mutableStateOf(item?.quantityLabel.orEmpty()) }
    var estimated by remember { mutableStateOf(formatMinorInput(item?.estimatedTotalMinor ?: 0L)) }
    var actual by remember { mutableStateOf(formatMinorInput(item?.actualTotalMinor ?: 0L)) }
    var note by remember { mutableStateOf(item?.note.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (item == null) "Nouvel article" else "Modifier l'article") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(DEFAULT_AISLES) { option ->
                        FilterChip(
                            selected = aisle == option,
                            onClick = { aisle = option },
                            label = { Text(option) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Produit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantité (ex. 8 kg, 30 pcs)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = estimated,
                    onValueChange = { estimated = it.filter { c -> c.isDigit() || c == ',' || c == '.' || c == ' ' } },
                    label = { Text("Budget estimé") },
                    suffix = { Text(currency.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = actual,
                    onValueChange = { actual = it.filter { c -> c.isDigit() || c == ',' || c == '.' || c == ' ' } },
                    label = { Text("Montant réel payé (optionnel)") },
                    suffix = { Text(currency.symbol) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(6.dp))
                        Text("Supprimer cet article", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(aisle, name, quantity, estimated, actual, note) },
                enabled = name.isNotBlank(),
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

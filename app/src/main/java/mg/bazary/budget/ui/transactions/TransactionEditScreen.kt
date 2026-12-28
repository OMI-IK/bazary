package mg.bazary.budget.ui.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import mg.bazary.budget.core.LocalAppStrings
import mg.bazary.budget.core.currencyFor
import mg.bazary.budget.data.ingest.ReceiptScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.minorToUnits
import mg.bazary.budget.core.parseMoneyToMinor
import mg.bazary.budget.core.shortLabelFr
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.CategoryBadge
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

data class TransactionEditUiState(
    val loading: Boolean = true,
    val amountText: String = "",
    val type: TxType = TxType.EXPENSE,
    val categoryId: String? = null,
    val note: String = "",
    val contributor: String = "",
    val members: List<String> = emptyList(),
    val date: LocalDate = LocalDate.now(),
    val categories: List<CategoryEntity> = emptyList(),
    val currency: CurrencyInfo = MGA,
    val isEditing: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
)

class TransactionEditViewModel(
    private val container: AppContainer,
    private val txId: String?,
) : ViewModel() {

    private val _state = MutableStateFlow(TransactionEditUiState())
    val state: StateFlow<TransactionEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val settings = container.settingsRepository.current()
            val categories = container.categoryRepository.getAll()
            val existing = txId?.let { container.transactionRepository.get(it) }
            val type = existing?.let { TxType.valueOf(it.type) } ?: TxType.EXPENSE
            _state.value = TransactionEditUiState(
                loading = false,
                amountText = existing?.let { editableAmount(it.amountMinor, settings.currency) } ?: "",
                type = type,
                categoryId = existing?.categoryId
                    ?: categories.firstOrNull { it.type == type.name }?.id,
                note = existing?.note ?: "",
                contributor = existing?.contributor.orEmpty(),
                members = settings.members,
                date = existing?.let { LocalDate.ofEpochDay(it.dateEpochDay) } ?: LocalDate.now(),
                categories = categories,
                currency = settings.currency,
                isEditing = existing != null,
            )
        }
    }

    fun setAmount(value: String) {
        val filtered = value.filter { it.isDigit() || it == ',' || it == '.' || it == ' ' }
        _state.update { it.copy(amountText = filtered, error = null) }
    }

    fun setType(type: TxType) {
        _state.update { current ->
            val categories = current.categories.filter { it.type == type.name }
            current.copy(
                type = type,
                categoryId = categories.firstOrNull()?.id,
                contributor = if (type == TxType.INCOME) current.contributor else "",
            )
        }
    }

    fun setCategory(id: String) = _state.update { it.copy(categoryId = id) }

    fun setNote(value: String) = _state.update { it.copy(note = value) }

    fun setContributor(value: String) = _state.update { it.copy(contributor = value) }

    fun setDate(date: LocalDate) = _state.update { it.copy(date = date) }

    fun save(onSaved: () -> Unit) {
        val current = _state.value
        val amount = parseMoneyToMinor(current.amountText, current.currency)
        if (amount == null || amount <= 0) {
            _state.update { it.copy(error = "Saisis un montant valide.") }
            return
        }
        val categoryId = current.categoryId
        if (categoryId == null) {
            _state.update { it.copy(error = "Choisis une catégorie.") }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            container.transactionRepository.save(
                id = txId,
                amountMinor = amount,
                type = current.type,
                categoryId = categoryId,
                note = current.note,
                date = current.date,
                contributor = if (current.type == TxType.INCOME) current.contributor else "",
            )
            _state.update { it.copy(saving = false) }
            onSaved()
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val id = txId ?: return
        viewModelScope.launch {
            container.transactionRepository.delete(id)
            onDeleted()
        }
    }
}

private fun editableAmount(amountMinor: Long, currency: CurrencyInfo): String =
    if (currency.decimals == 0) {
        amountMinor.toString()
    } else {
        String.format(Locale.US, "%.${currency.decimals}f", minorToUnits(amountMinor, currency))
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditScreen(
    txId: String?,
    onBack: () -> Unit,
) {
    val viewModel = bazaryViewModel { TransactionEditViewModel(it, txId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var scanningReceipt by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }

    val receiptPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scanningReceipt = true
        scanMessage = null
        scope.launch {
            try {
                val parsed = ReceiptScanner.scanUri(
                    context = context,
                    uri = uri,
                    defaultCurrencyCode = state.currency.code,
                )
                val targetCurrency = currencyFor(parsed.currencyCode)
                parsed.totalMinor?.let { total ->
                    viewModel.setAmount(editableAmount(total, targetCurrency))
                }
                parsed.merchant?.takeIf { it.isNotBlank() }?.let { merchant ->
                    if (state.note.isBlank()) viewModel.setNote(merchant)
                }
                parsed.date?.let { viewModel.setDate(it) }
                scanMessage = if (parsed.totalMinor != null || !parsed.merchant.isNullOrBlank()) {
                    strings.scanReceiptSuccess
                } else {
                    strings.scanReceiptError
                }
            } catch (e: Exception) {
                scanMessage = "${strings.scanReceiptError} (${e.message ?: "OCR"})"
            } finally {
                scanningReceipt = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = strings.back)
            }
            Text(
                text = if (state.isEditing) strings.editTransaction else strings.newTransaction,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (state.isEditing) {
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        if (state.loading) {
            Spacer(modifier = Modifier.height(48.dp))
            Text(
                text = strings.loading,
                modifier = Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = state.type == TxType.EXPENSE,
                onClick = { viewModel.setType(TxType.EXPENSE) },
                label = { Text(strings.expense) },
            )
            FilterChip(
                selected = state.type == TxType.INCOME,
                onClick = { viewModel.setType(TxType.INCOME) },
                label = { Text(strings.income) },
            )
        }

        OutlinedButton(
            onClick = { receiptPicker.launch("image/*") },
            enabled = !scanningReceipt,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Icon(Icons.Filled.DocumentScanner, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (scanningReceipt) strings.scanningReceipt else strings.scanReceipt)
        }
        if (scanMessage != null) {
            Text(
                text = scanMessage.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }

        OutlinedTextField(
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            label = { Text("Montant") },
            suffix = { Text(state.currency.symbol, style = MaterialTheme.typography.titleMedium) },
            textStyle = MaterialTheme.typography.headlineSmall,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            isError = state.error != null,
        )

        Text(
            text = "Catégorie",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.categories.filter { it.type == state.type.name }.forEach { category ->
                FilterChip(
                    selected = state.categoryId == category.id,
                    onClick = { viewModel.setCategory(category.id) },
                    label = { Text(category.name) },
                    leadingIcon = { Text(category.emoji) },
                )
            }
        }

        OutlinedCard(
            onClick = { showDatePicker = true },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.DateRange, contentDescription = null)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Date",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = state.date.shortLabelFr(),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        if (state.type == TxType.INCOME) {
            Text(
                text = "Contribution au foyer",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            if (state.members.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.members.forEach { member ->
                        FilterChip(
                            selected = state.contributor.equals(member, ignoreCase = true),
                            onClick = {
                                viewModel.setContributor(
                                    if (state.contributor.equals(member, ignoreCase = true)) "" else member,
                                )
                            },
                            label = { Text(member) },
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.contributor,
                onValueChange = viewModel::setContributor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                label = { Text("Membre contributeur (optionnel)") },
                singleLine = true,
            )
        }

        OutlinedTextField(
            value = state.note,
            onValueChange = viewModel::setNote,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            label = { Text("Note (optionnelle)") },
            singleLine = true,
        )

        if (state.error != null) {
            Text(
                text = state.error.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }

        Button(
            onClick = { viewModel.save(onBack) },
            enabled = !state.saving,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
                .height(52.dp),
        ) {
            Text(if (state.saving) "Enregistrement…" else "Enregistrer")
        }

        if (state.isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(emoji = "🗑️", colorArgb = 0xFFB3261E, size = 36.dp)
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = { showDeleteDialog = true }) {
                    Text("Supprimer cette transaction", color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.date.toEpochDay() * 86_400_000L,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        viewModel.setDate(
                            Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate(),
                        )
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Annuler") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Supprimer la transaction ?") },
            text = { Text("Cette action est définitive.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete(onBack)
                }) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Annuler") }
            },
        )
    }
}

package mg.bazary.budget.ui.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.ai.AssistantEngine
import mg.bazary.budget.ai.ChatTurn
import mg.bazary.budget.ai.GroqException
import mg.bazary.budget.ai.TransactionProposal
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.shortLabelFr
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.MarkdownText
import mg.bazary.budget.ui.components.PageHeader
import java.io.IOException
import java.net.UnknownHostException
import java.util.UUID

data class AssistantMessage(
    val id: String = UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String,
    val tools: List<String> = emptyList(),
    val proposals: List<TransactionProposal> = emptyList(),
    val isError: Boolean = false,
)

data class AssistantUiState(
    val messages: List<AssistantMessage> = emptyList(),
    val loading: Boolean = false,
    val enabled: Boolean = true,
    val hasApiKey: Boolean = false,
    val currency: CurrencyInfo = MGA,
)

class AssistantViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val messages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    private val loading = MutableStateFlow(false)
    private val settings = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    private val engine = AssistantEngine(container)
    private val historyRepository = container.assistantHistoryRepository

    init {
        // Recharge la conversation précédente : elle survit au redémarrage.
        viewModelScope.launch {
            messages.value = historyRepository.load()
        }
    }

    /** Met à jour l'affichage puis sauvegarde l'historique sur l'appareil. */
    private fun updateMessages(transform: (List<AssistantMessage>) -> List<AssistantMessage>) {
        messages.update(transform)
        viewModelScope.launch { historyRepository.save(messages.value) }
    }

    val state: StateFlow<AssistantUiState> = combine(messages, loading, settings) { msgs, isLoading, prefs ->
        AssistantUiState(
            messages = msgs,
            loading = isLoading,
            enabled = prefs.assistantEnabled,
            hasApiKey = prefs.groqApiKey.isNotBlank(),
            currency = prefs.currency,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantUiState())

    fun send(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || loading.value) return
        val prefs = settings.value
        if (prefs.groqApiKey.isBlank()) {
            updateMessages {
                it + AssistantMessage(
                    fromUser = false,
                    text = "Ajoute d'abord ta clé API Groq dans les réglages pour discuter avec l'assistant.",
                    isError = true,
                )
            }
            return
        }
        val history = messages.value.filter { !it.isError }.map { ChatTurn(it.fromUser, it.text) }
        updateMessages { it + AssistantMessage(fromUser = true, text = trimmed) }
        loading.value = true
        viewModelScope.launch {
            try {
                val reply = engine.ask(
                    apiKey = prefs.groqApiKey,
                    model = prefs.groqModel,
                    history = history,
                    userText = trimmed,
                    webSearchEnabled = prefs.webSearchEnabled,
                )
                updateMessages {
                    it + AssistantMessage(
                        fromUser = false,
                        text = reply.text,
                        tools = reply.usedTools.distinct(),
                        proposals = reply.proposals,
                    )
                }
            } catch (e: GroqException) {
                val friendly = when (e.code) {
                    401 -> "Clé API Groq invalide. Vérifie-la dans les réglages."
                    429 -> "Trop de requêtes ou quota atteint. Réessaie dans un instant."
                    400 -> "Le modèle a refusé la requête. Essaie de reformuler."
                    else -> "Erreur Groq (${e.code}). Réessaie plus tard."
                }
                updateMessages { it + AssistantMessage(fromUser = false, text = friendly, isError = true) }
            } catch (e: UnknownHostException) {
                updateMessages { it + AssistantMessage(fromUser = false, text = "Pas de connexion Internet.", isError = true) }
            } catch (e: IOException) {
                updateMessages { it + AssistantMessage(fromUser = false, text = "Erreur réseau : ${e.message}", isError = true) }
            } catch (e: Exception) {
                updateMessages { it + AssistantMessage(fromUser = false, text = "Erreur inattendue : ${e.message}", isError = true) }
            } finally {
                loading.value = false
            }
        }
    }

    fun confirmProposal(messageId: String, proposal: TransactionProposal) {
        viewModelScope.launch {
            container.transactionRepository.save(
                amountMinor = proposal.amountMinor,
                type = proposal.type,
                categoryId = proposal.categoryId,
                note = proposal.note,
                date = proposal.date,
            )
            updateMessages { list ->
                list.map { message ->
                    if (message.id == messageId) {
                        message.copy(proposals = message.proposals.filterNot { it.id == proposal.id })
                    } else {
                        message
                    }
                } + AssistantMessage(
                    fromUser = false,
                    text = "✅ ${formatMoney(proposal.amountMinor, settings.value.currency)} enregistré dans ${proposal.categoryName}.",
                )
            }
        }
    }

    fun dismissProposal(messageId: String, proposal: TransactionProposal) {
        updateMessages { list ->
            list.map { message ->
                if (message.id == messageId) {
                    message.copy(proposals = message.proposals.filterNot { it.id == proposal.id })
                } else {
                    message
                }
            }
        }
    }

    fun clear() {
        messages.value = emptyList()
        viewModelScope.launch { historyRepository.clear() }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AssistantPane(onOpenSettings: () -> Unit) {
    val viewModel = bazaryViewModel { AssistantViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible
    var input by remember { mutableStateOf("") }

    LaunchedEffect(state.messages.size, state.loading, imeVisible) {
        val total = state.messages.size + if (state.loading) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        // Sur petit écran, le clavier ouvert masque tout : en-tête retiré pendant la saisie.
        if (!imeVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Assistant IA",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        if (state.hasApiKey) "Pose une question sur votre budget"
                        else "Clé Groq à configurer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.messages.isNotEmpty()) {
                    IconButton(onClick = viewModel::clear) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Effacer la conversation")
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Réglages")
                }
            }
        }

        if (!state.enabled) {
            AssistantSetupCard(
                title = "Assistant désactivé",
                message = "Active l'assistant dans les réglages pour poser des questions sur votre budget.",
                actionLabel = "Ouvrir les réglages",
                onAction = onOpenSettings,
            )
            return@Column
        }
        if (!state.hasApiKey) {
            AssistantSetupCard(
                title = "Connecte ton assistant",
                message = "Bazary utilise ta clé API Groq. Colle-la dans les réglages : elle reste sur cet appareil.",
                actionLabel = "Ouvrir les réglages",
                onAction = onOpenSettings,
            )
            return@Column
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.messages.isEmpty()) {
                item {
                    Column {
                        Text(
                            "Bonjour 👋 Je peux analyser les dépenses du foyer, vérifier les budgets et préparer une transaction à valider.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        val suggestions = listOf(
                            "Combien avons-nous dépensé ce mois ?",
                            "Où part notre argent ?",
                            "État des budgets",
                            "Prépare 50 000 Ar d'alimentation",
                        )
                        suggestions.forEach { suggestion ->
                            SuggestionChip(
                                onClick = { viewModel.send(suggestion) },
                                label = { Text(suggestion) },
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            items(state.messages, key = { it.id }) { message ->
                AssistantBubble(
                    message = message,
                    currency = state.currency,
                    onConfirm = { proposal -> viewModel.confirmProposal(message.id, proposal) },
                    onDismiss = { proposal -> viewModel.dismissProposal(message.id, proposal) },
                )
            }

            if (state.loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "L'assistant réfléchit…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Écris ta question…") },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (input.isNotBlank()) {
                            viewModel.send(input)
                            input = ""
                        }
                    },
                ),
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                onClick = {
                    if (input.isNotBlank()) {
                        viewModel.send(input)
                        input = ""
                    }
                },
                enabled = input.isNotBlank() && !state.loading,
            ) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "Envoyer",
                    tint = if (input.isNotBlank()) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AssistantSetupCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun AssistantBubble(
    message: AssistantMessage,
    currency: CurrencyInfo,
    onConfirm: (TransactionProposal) -> Unit,
    onDismiss: (TransactionProposal) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (message.fromUser) Alignment.End else Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .background(
                    color = when {
                        message.isError -> MaterialTheme.colorScheme.errorContainer
                        message.fromUser -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (message.fromUser) 18.dp else 4.dp,
                        bottomEnd = if (message.fromUser) 4.dp else 18.dp,
                    ),
                )
                .padding(12.dp),
        ) {
            if (message.fromUser || message.isError) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = when {
                        message.isError -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onPrimary
                    },
                )
            } else {
                MarkdownText(
                    markdown = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (message.tools.isNotEmpty()) {
            Text(
                text = "🔧 " + message.tools.joinToString(", "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }
        message.proposals.forEach { proposal ->
            ProposalCard(
                proposal = proposal,
                currency = currency,
                onConfirm = { onConfirm(proposal) },
                onDismiss = { onDismiss(proposal) },
            )
        }
    }
}

@Composable
private fun ProposalCard(
    proposal: TransactionProposal,
    currency: CurrencyInfo,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth(0.9f)
            .padding(top = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                "Proposition de transaction",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                text = "${formatMoney(proposal.amountMinor, currency)} • ${proposal.categoryName}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Text(
                text = proposal.date.shortLabelFr() + if (proposal.note.isNotBlank()) " • ${proposal.note}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm) { Text("Enregistrer") }
                TextButton(onClick = onDismiss) { Text("Ignorer") }
            }
        }
    }
}

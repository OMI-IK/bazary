package mg.bazary.budget.ui.assistant

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mg.bazary.budget.AppContainer
import mg.bazary.budget.ai.AssistantEngine
import mg.bazary.budget.ai.ChatTurn
import mg.bazary.budget.ai.EngineAttachment
import mg.bazary.budget.ai.GroqException
import mg.bazary.budget.ai.TransactionProposal
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.formatMoney
import mg.bazary.budget.core.shortLabelFr
import mg.bazary.budget.data.attachments.AssistantAttachment
import mg.bazary.budget.data.attachments.AttachmentPolicy
import mg.bazary.budget.data.attachments.AttachmentStore
import mg.bazary.budget.data.attachments.AttachmentTooLargeException
import mg.bazary.budget.data.attachments.MediaInsight
import mg.bazary.budget.data.attachments.PendingAttachment
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.data.repo.MemoryScope
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.MarkdownText
import mg.bazary.budget.ui.components.VoiceInputButton
import java.io.File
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
    val createdAt: Long = System.currentTimeMillis(),
    val attachments: List<AssistantAttachment> = emptyList(),
)

data class AssistantUiState(
    val messages: List<AssistantMessage> = emptyList(),
    val loading: Boolean = false,
    val enabled: Boolean = true,
    val hasApiKey: Boolean = false,
    val currency: CurrencyInfo = MGA,
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val attachError: String? = null,
    val voiceMode: String = "AUTO",
    val groqApiKey: String = "",
)

class AssistantViewModel(
    private val container: AppContainer,
) : ViewModel() {

    private val messages = MutableStateFlow<List<AssistantMessage>>(emptyList())
    private val loading = MutableStateFlow(false)
    private val pending = MutableStateFlow<List<PendingAttachment>>(emptyList())
    private val attachError = MutableStateFlow<String?>(null)
    private val settings = container.settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())
    private val engine = AssistantEngine(container)
    private val historyRepository = container.assistantHistoryRepository

    init {
        // Recharge la conversation précédente et purge les pièces jointes expirées (24 h).
        viewModelScope.launch {
            runCatching { historyRepository.expireAttachments() }
            messages.value = historyRepository.load()
        }
    }

    /** Met à jour l'affichage puis sauvegarde l'historique sur l'appareil. */
    private fun updateMessages(transform: (List<AssistantMessage>) -> List<AssistantMessage>) {
        messages.update(transform)
        viewModelScope.launch { historyRepository.save(messages.value) }
    }

    private fun replaceMessageAttachments(messageId: String, attachments: List<AssistantAttachment>) {
        updateMessages { list ->
            list.map { message ->
                if (message.id == messageId) message.copy(attachments = attachments) else message
            }
        }
    }

    private val baseFlow = combine(messages, loading, settings) { msgs, isLoading, prefs ->
        Triple(msgs, isLoading, prefs)
    }
    private val pendingFlow = combine(pending, attachError) { p, e -> p to e }

    val state: StateFlow<AssistantUiState> = combine(baseFlow, pendingFlow) { base, pendingState ->
        val (msgs, isLoading, prefs) = base
        AssistantUiState(
            messages = msgs,
            loading = isLoading,
            enabled = prefs.assistantEnabled,
            hasApiKey = prefs.hasGroqAccess,
            currency = prefs.currency,
            pendingAttachments = pendingState.first,
            attachError = pendingState.second,
            voiceMode = prefs.voiceInputMode,
            groqApiKey = prefs.groqApiKey,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AssistantUiState())

    fun attach(context: Context, uri: Uri) {
        if (pending.value.size >= AttachmentPolicy.MAX_FILES_PER_MESSAGE) {
            attachError.value = "Maximum ${AttachmentPolicy.MAX_FILES_PER_MESSAGE} pièces jointes par message."
            return
        }
        viewModelScope.launch {
            try {
                val imported = withContext(Dispatchers.IO) {
                    AttachmentStore.importPending(context.applicationContext, uri)
                }
                pending.update { it + imported }
            } catch (e: AttachmentTooLargeException) {
                attachError.value = e.message
            } catch (e: Exception) {
                attachError.value = e.message ?: "Impossible d'ajouter la pièce jointe."
            }
        }
    }

    fun removePending(id: String) {
        pending.update { list ->
            list.filterNot { it.id == id }.also { kept ->
                list.firstOrNull { it.id == id }?.let { AttachmentStore.deleteFile(it.localPath) }
                kept
            }
        }
    }

    fun consumeAttachError() {
        attachError.value = null
    }

    fun send(text: String) {
        val trimmed = text.trim()
        val files = pending.value
        if ((trimmed.isEmpty() && files.isEmpty()) || loading.value) return
        val prefs = settings.value
        if (!prefs.hasGroqAccess) {
            updateMessages {
                it + AssistantMessage(
                    fromUser = false,
                    text = "Connecte-toi avec Google pour utiliser l'assistant, ou ajoute une clé Groq personnelle dans les réglages.",
                    isError = true,
                )
            }
            return
        }
        val history = messages.value
            .filter { !it.isError }
            .map { ChatTurn(it.fromUser, it.text) }
        val displayText = trimmed.ifBlank { "Analyse les pièces jointes." }
        val userMessageId = UUID.randomUUID().toString()
        pending.value = emptyList()
        loading.value = true
        viewModelScope.launch {
            try {
                // 1) Import local des pièces jointes (24 h) + extraction de texte.
                val now = System.currentTimeMillis()
                val initialAttachments = withContext(Dispatchers.IO) {
                    files.map { attachment ->
                        val promoted = AttachmentStore.promote(container.appContext, attachment, assistant = true)
                        val extracted = AttachmentStore.extractText(
                            container.appContext,
                            promoted,
                            attachment.mime,
                            attachment.name,
                        )
                        val needsVision = AttachmentStore.isImageMime(attachment.mime) ||
                            (AttachmentStore.isPdfMime(attachment.mime) && extracted.length < 25)
                        val fallbackDescription = if (!needsVision && extracted.isNotBlank()) {
                            "**${attachment.name}**\n\n${extracted.take(1800)}"
                        } else {
                            ""
                        }
                        AssistantAttachment(
                            id = attachment.id,
                            kind = attachment.kind,
                            name = attachment.name,
                            mime = attachment.mime,
                            sizeBytes = promoted.length(),
                            localPath = promoted.absolutePath,
                            extractedText = extracted,
                            descriptionMarkdown = fallbackDescription,
                            createdAt = now,
                            expiresAt = now + AttachmentPolicy.ASSISTANT_TTL_MS,
                        )
                    }
                }
                updateMessages {
                    it + AssistantMessage(
                        id = userMessageId,
                        fromUser = true,
                        text = displayText,
                        createdAt = now,
                        attachments = initialAttachments,
                    )
                }

                // 2) Description Markdown des images / PDF scannés par le modèle vision
                //    (le binaire n'est jamais conservé en mémoire, seulement la description).
                var prepared = initialAttachments
                if (prepared.isNotEmpty()) {
                    val withDescriptions = prepared.map { attachment ->
                        val file = attachment.localPath?.let { File(it) }?.takeIf { it.exists() }
                        if (file == null || attachment.descriptionMarkdown.isNotBlank()) {
                            return@map attachment
                        }
                        val needsVision = AttachmentStore.isImageMime(attachment.mime) ||
                            (AttachmentStore.isPdfMime(attachment.mime) && attachment.extractedText.length < 25)
                        if (!needsVision) {
                            if (prefs.rememberPhotoInfo && attachment.extractedText.length > 20 &&
                                attachment.descriptionMarkdown.isNotBlank()
                            ) {
                                runCatching {
                                    val insight = MediaInsight(
                                        descriptionMarkdown = attachment.descriptionMarkdown,
                                        extractedText = attachment.extractedText,
                                        memoryWorthy = true,
                                        category = "Documents",
                                        title = attachment.name.substringBeforeLast('.').take(60),
                                        summary = attachment.extractedText.lineSequence().firstOrNull()
                                            .orEmpty().trim().take(180),
                                        scope = if (prefs.shareHouseholdInfo) MemoryScope.SHARED else MemoryScope.PRIVATE,
                                    )
                                    container.attachmentManager.rememberMediaInsight(
                                        insight = insight,
                                        settings = prefs,
                                        fallbackTitle = attachment.name,
                                    )
                                }
                            }
                            return@map attachment
                        }
                        if (!prefs.hasGroqAccess) return@map attachment
                        val images = AttachmentStore.visionSources(
                            container.appContext,
                            file,
                            attachment.mime,
                            attachment.name,
                            attachment.extractedText,
                        )
                        if (images.isEmpty()) return@map attachment
                        val insight = runCatching {
                            engine.describeMedia(
                                apiKey = prefs.groqApiKey,
                                visionModel = prefs.visionModel,
                                images = images,
                                fileName = attachment.name,
                                mime = attachment.mime,
                                extractedText = attachment.extractedText,
                                question = trimmed.takeIf { it.isNotBlank() },
                            )
                        }.getOrNull() ?: return@map attachment
                        if (prefs.rememberPhotoInfo && insight.memoryWorthy) {
                            runCatching {
                                container.attachmentManager.rememberMediaInsight(
                                    insight = insight,
                                    settings = prefs,
                                    fallbackTitle = attachment.name,
                                )
                            }
                        }
                        attachment.copy(
                            descriptionMarkdown = insight.descriptionMarkdown,
                            extractedText = insight.extractedText.ifBlank { attachment.extractedText },
                        )
                    }
                    prepared = withDescriptions
                    replaceMessageAttachments(userMessageId, prepared)
                }

                // 3) Réponse de l'assistant (routage automatique texte/vision).
                val reply = engine.ask(
                    apiKey = prefs.groqApiKey,
                    model = prefs.groqModel,
                    visionModel = prefs.visionModel,
                    history = history,
                    userText = trimmed.ifBlank { "Analyse les pièces jointes." },
                    attachments = prepared.map { attachment ->
                        EngineAttachment(
                            id = attachment.id,
                            kind = attachment.kind,
                            name = attachment.name,
                            mime = attachment.mime,
                            localPath = attachment.localPath,
                            extractedText = attachment.extractedText,
                            descriptionMarkdown = attachment.descriptionMarkdown,
                        )
                    },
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
                if (prepared.isNotEmpty()) {
                    // Les binaires de l'assistant ne servent qu'à cet échange.
                    // Ils restent 24 h maximum, puis sont purgés par le Worker.
                }
                // 4) Apprentissage silencieux : résumé roulant + souvenirs durables.
                if (prefs.learnFromConversations) {
                    runCatching { learnInBackground(prefs) }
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

    private suspend fun learnInBackground(prefs: AppSettings) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        val all = messages.value.filter { !it.isError }
        if (all.isEmpty()) return
        val lastExtracted = historyRepository.lastExtractedAt()
        val fresh = all.filter { it.createdAt > lastExtracted }
        if (fresh.isEmpty()) return
        val transcript = fresh.takeLast(20).joinToString("\n") { message ->
            val role = if (message.fromUser) "Utilisateur" else "Assistant"
            val attachmentInfo = message.attachments.joinToString(" ") { attachment ->
                if (attachment.descriptionMarkdown.isNotBlank()) {
                    "[Pièce jointe ${attachment.name} : ${attachment.descriptionMarkdown.take(600)}]"
                } else if (attachment.extractedText.isNotBlank()) {
                    "[Pièce jointe ${attachment.name} : ${attachment.extractedText.take(600)}]"
                } else {
                    "[Pièce jointe ${attachment.name}]"
                }
            }
            "$role: ${message.text} $attachmentInfo".trim()
        }
        val now = System.currentTimeMillis()
        val actor = prefs.myName.ifBlank {
            FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { "Moi" }
        }
        if (fresh.size >= 4 && transcript.length > 200) {
            val drafts = engine.extractMemoryDrafts(
                apiKey = prefs.groqApiKey,
                model = prefs.groqModel,
                transcript = transcript,
                allowShared = prefs.shareHouseholdInfo,
            )
            if (drafts.isNotEmpty()) {
                container.memoryRepository.mergeDrafts(
                    drafts = drafts,
                    ownerUid = uid,
                    actor = actor,
                    allowShared = prefs.shareHouseholdInfo,
                    source = "conversation",
                )
            }
            historyRepository.setLastExtractedAt(now)
        }
        if (fresh.size >= 6) {
            val previous = historyRepository.loadContext()
            val summary = engine.summarizeConversation(
                apiKey = prefs.groqApiKey,
                model = prefs.groqModel,
                previousSummary = previous.summary,
                transcript = transcript,
            )
            if (summary.isNotBlank()) {
                historyRepository.saveContext(summary, now)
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
                contributor = proposal.contributor,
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
        pending.value = emptyList()
        viewModelScope.launch { historyRepository.clear() }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun AssistantPane(
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit = {},
) {
    val accountKey = FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() } ?: "guest"
    val viewModel = bazaryViewModel(key = "assistant-$accountKey") { AssistantViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible
    var input by remember { mutableStateOf("") }
    var attachMenuOpen by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.attach(context, uri) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.attach(context, uri) }

    LaunchedEffect(state.attachError) {
        val error = state.attachError ?: return@LaunchedEffect
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
        viewModel.consumeAttachError()
    }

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
                IconButton(onClick = onOpenMemory) {
                    Icon(Icons.Filled.Psychology, contentDescription = "Mémoire de l'assistant")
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
                message = "Bazary utilise un service sécurisé connecté à ton compte Google. Connecte-toi pour activer l'assistant.",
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
                            "Bonjour 👋 Je peux analyser les dépenses du foyer, vérifier les budgets et préparer une transaction à valider. Envoie-moi une photo ou un document si besoin.",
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

        if (state.pendingAttachments.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.pendingAttachments.forEach { attachment ->
                    AssistChip(
                        onClick = { viewModel.removePending(attachment.id) },
                        label = {
                            Text(
                                text = attachment.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 140.dp),
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Retirer",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                IconButton(onClick = { attachMenuOpen = true }) {
                    Icon(
                        Icons.Filled.AttachFile,
                        contentDescription = "Joindre",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(
                    expanded = attachMenuOpen,
                    onDismissRequest = { attachMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Photo ou image") },
                        onClick = {
                            attachMenuOpen = false
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Fichier (PDF, texte, CSV…)") },
                        onClick = {
                            attachMenuOpen = false
                            filePicker.launch(
                                arrayOf(
                                    "application/pdf",
                                    "text/*",
                                    "application/json",
                                    "image/*",
                                ),
                            )
                        },
                    )
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Écris ta question…") },
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (input.isNotBlank() || state.pendingAttachments.isNotEmpty()) {
                            viewModel.send(input)
                            input = ""
                        }
                    },
                ),
            )
            VoiceInputButton(
                apiKey = state.groqApiKey,
                mode = state.voiceMode,
                onText = { dictated ->
                    input = if (input.isBlank()) dictated else input.trimEnd() + " " + dictated
                },
            )
            IconButton(
                onClick = {
                    if (input.isNotBlank() || state.pendingAttachments.isNotEmpty()) {
                        viewModel.send(input)
                        input = ""
                    }
                },
                enabled = (input.isNotBlank() || state.pendingAttachments.isNotEmpty()) && !state.loading,
            ) {
                Icon(
                    Icons.Filled.Send,
                    contentDescription = "Envoyer",
                    tint = if (input.isNotBlank() || state.pendingAttachments.isNotEmpty()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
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
    val textColor = when {
        message.isError -> MaterialTheme.colorScheme.onErrorContainer
        message.fromUser -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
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
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                message.attachments.forEach { attachment ->
                    AssistantAttachmentView(attachment = attachment, textColor = textColor)
                }
                if (message.fromUser || message.isError) {
                    if (message.text.isNotBlank()) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                        )
                    }
                } else {
                    MarkdownText(
                        markdown = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
private fun AssistantAttachmentView(
    attachment: AssistantAttachment,
    textColor: Color,
) {
    val gone = attachment.expired ||
        attachment.localPath?.let { File(it).exists() } != true ||
        attachment.expiresAt <= System.currentTimeMillis()
    val imageAvailable = attachment.kind == AttachmentPolicy.KIND_IMAGE && !gone
    val file = attachment.localPath?.let { File(it) }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        if (imageAvailable && file != null && file.exists()) {
            AsyncImage(
                model = file,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp, max = 220.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Text(
                text = when {
                    gone && attachment.descriptionMarkdown.isNotBlank() ->
                        "⏳ Pièce jointe expirée (description conservée)"
                    gone -> "⏳ Pièce jointe expirée"
                    else -> "📎 ${attachment.name}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (attachment.descriptionMarkdown.isNotBlank()) {
            MarkdownText(
                markdown = attachment.descriptionMarkdown.take(500),
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.9f),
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
                text = proposal.date.shortLabelFr() +
                    (if (proposal.note.isNotBlank()) " • ${proposal.note}" else "") +
                    (if (proposal.contributor.isNotBlank()) " • 👤 ${proposal.contributor}" else ""),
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

package mg.bazary.budget.ui.foyer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlinx.coroutines.withContext
import mg.bazary.budget.AppContainer
import mg.bazary.budget.ai.AssistantEngine
import mg.bazary.budget.ai.ChatLine
import mg.bazary.budget.ai.GroqException
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.dayLabelFr
import mg.bazary.budget.data.attachments.AttachmentPolicy
import mg.bazary.budget.data.attachments.AttachmentStore
import mg.bazary.budget.data.attachments.AttachmentTooLargeException
import mg.bazary.budget.data.attachments.MediaUsage
import mg.bazary.budget.data.attachments.PendingAttachment
import mg.bazary.budget.data.db.ChatAttachmentEntity
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.auth.GoogleSignInDiagnostics
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.notifications.ChatNotifier
import mg.bazary.budget.ui.assistant.AssistantPane
import mg.bazary.budget.ui.auth.GoogleSignInButton
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.MarkdownText
import mg.bazary.budget.ui.components.PageHeader
import mg.bazary.budget.ui.components.VoiceInputButton
import coil.compose.AsyncImage
import java.io.File
import mg.bazary.budget.ui.theme.Green400
import mg.bazary.budget.ui.theme.Green600
import mg.bazary.budget.ui.theme.Green700
import mg.bazary.budget.ui.theme.SplashGoldDeep
import mg.bazary.budget.ui.theme.Terracotta600
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.absoluteValue

private const val AUTO_SUMMARY_THRESHOLD = 8

/** Taille lisible d'un média local (Mo, ou Ko en dessous de 0,1 Mo). */
private fun formatMediaSize(bytes: Long): String {
    if (bytes <= 0) return "0 Mo"
    val mb = bytes / (1024.0 * 1024.0)
    if (mb >= 0.1) return String.format(Locale.FRANCE, "%.1f Mo", mb)
    return "${(bytes / 1024).coerceAtLeast(1)} Ko"
}

data class DiscussionUiState(
    val messages: List<ChatMessageEntity> = emptyList(),
    val members: List<String> = emptyList(),
    val myName: String = "",
    val summary: String = "",
    val summaryUpTo: Long = 0L,
    val summarizing: Boolean = false,
    val summaryError: String? = null,
    val currency: CurrencyInfo = MGA,
    val googleName: String? = null,
    val authError: String? = null,
    val attachmentsByMessage: Map<String, List<ChatAttachmentEntity>> = emptyMap(),
    val pendingAttachments: List<PendingAttachment> = emptyList(),
    val attachError: String? = null,
    val voiceMode: String = "AUTO",
    val hasApiKey: Boolean = false,
    val groqApiKey: String = "",
    val mediaUsage: MediaUsage = MediaUsage(),
) {
    val newMessages: Int get() = messages.count { it.createdAt > summaryUpTo }
}

private data class DiscussionBase(
    val messages: List<ChatMessageEntity>,
    val attachmentsByMessage: Map<String, List<ChatAttachmentEntity>>,
    val settings: AppSettings,
)

class FoyerViewModel(private val container: AppContainer) : ViewModel() {

    private val engine = AssistantEngine(container)
    private val summarizing = MutableStateFlow(false)
    private val summaryError = MutableStateFlow<String?>(null)
    private val authError = MutableStateFlow<String?>(null)
    private val pending = MutableStateFlow<List<PendingAttachment>>(emptyList())
    private val attachError = MutableStateFlow<String?>(null)
    private val mediaUsage = MutableStateFlow(MediaUsage())

    private val baseFlow = combine(
        container.chatRepository.observeAll(),
        container.chatAttachmentRepository.observeAll(),
        container.settingsRepository.settings,
    ) { messages, attachments, settings ->
        DiscussionBase(
            messages = messages,
            attachmentsByMessage = attachments.groupBy { it.messageId },
            settings = settings,
        )
    }

    private val statusFlow = combine(summarizing, summaryError, authError) { s, e, a ->
        Triple(s, e, a)
    }

    private val pendingFlow = combine(pending, attachError, mediaUsage) { p, e, m -> Triple(p, e, m) }

    val state: StateFlow<DiscussionUiState> = combine(baseFlow, statusFlow, pendingFlow) { base, status, pendingState ->
        val settings = base.settings
        DiscussionUiState(
            messages = base.messages,
            members = settings.members,
            myName = settings.myName,
            summary = settings.chatSummary,
            summaryUpTo = settings.chatSummaryUpTo,
            summarizing = status.first,
            summaryError = status.second,
            currency = settings.currency,
            googleName = container.authRepository.currentUser?.displayName,
            authError = status.third,
            attachmentsByMessage = base.attachmentsByMessage,
            pendingAttachments = pendingState.first,
            attachError = pendingState.second,
            voiceMode = settings.voiceInputMode,
            hasApiKey = settings.groqApiKey.isNotBlank(),
            groqApiKey = settings.groqApiKey,
            mediaUsage = pendingState.third,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscussionUiState())

    init {
        container.syncRepository.start()
        refreshMediaUsage()
        viewModelScope.launch {
            combine(
                container.chatRepository.observeAll(),
                container.settingsRepository.settings,
            ) { messages, settings -> messages to settings }
                .collect { (messages, settings) ->
                    val fresh = messages.count { it.createdAt > settings.chatSummaryUpTo }
                    if (fresh >= AUTO_SUMMARY_THRESHOLD &&
                        !summarizing.value &&
                        settings.assistantEnabled &&
                        settings.groqApiKey.isNotBlank()
                    ) {
                        launchSummarize(settings, messages)
                    }
                }
        }
    }

    fun send(text: String, author: String? = null) {
        val trimmed = text.trim()
        val files = pending.value
        if (trimmed.isEmpty() && files.isEmpty()) return
        viewModelScope.launch {
            val name = author?.trim().takeUnless { it.isNullOrEmpty() }
                ?: container.settingsRepository.current().myName.ifBlank { "Moi" }
            val message = container.chatRepository.post(name, trimmed.ifBlank { "📎 Pièce jointe" })
            if (files.isNotEmpty()) {
                pending.value = emptyList()
                val now = System.currentTimeMillis()
                val createdIds = mutableListOf<String>()
                for (attachment in files) {
                    val promoted = withContext(kotlinx.coroutines.Dispatchers.IO) {
                        AttachmentStore.promote(container.appContext, attachment, assistant = false)
                    }
                    val entity = ChatAttachmentEntity(
                        id = attachment.id,
                        messageId = message.id,
                        kind = attachment.kind,
                        name = attachment.name,
                        mime = attachment.mime,
                        sizeBytes = promoted.length(),
                        localPath = promoted.absolutePath,
                        createdAt = now,
                        expiresAt = now + AttachmentPolicy.CHAT_TTL_MS,
                        uploadedBy = name,
                    )
                    container.chatAttachmentRepository.upsert(entity)
                    createdIds += attachment.id
                }
                createdIds.forEach { id ->
                    viewModelScope.launch {
                        runCatching { container.attachmentManager.processChatAttachment(id) }
                    }
                }
                refreshMediaUsage()
            }
        }
    }

    fun refreshMediaUsage() {
        viewModelScope.launch {
            mediaUsage.value = runCatching { container.attachmentManager.localMediaUsage() }
                .getOrDefault(MediaUsage())
        }
    }

    /** Supprime les binaires conservés sur ce téléphone (tous ou seulement les plus de 7 jours). */
    fun cleanLocalMedia(all: Boolean) {
        viewModelScope.launch {
            runCatching {
                container.attachmentManager.cleanLocalMedia(
                    olderThanMs = if (all) 0L else AttachmentPolicy.CHAT_TTL_MS,
                )
            }
            refreshMediaUsage()
        }
    }

    fun attach(context: Context, uri: Uri) {
        if (pending.value.size >= AttachmentPolicy.MAX_FILES_PER_MESSAGE) {
            attachError.value = "Maximum ${AttachmentPolicy.MAX_FILES_PER_MESSAGE} pièces jointes par message."
            return
        }
        viewModelScope.launch {
            try {
                val imported = withContext(kotlinx.coroutines.Dispatchers.IO) {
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

    fun setMyName(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val settings = container.settingsRepository.current()
            container.settingsRepository.setMyName(trimmed)
            container.settingsRepository.setMembers(settings.members + trimmed)
        }
    }

    /** Connexion du membre avec son compte Google (Firebase Auth). */
    fun signInWithGoogle(context: Context) {
        viewModelScope.launch {
            authError.value = null
            try {
                val name = container.authRepository.signInWithGoogle(context) ?: return@launch
                val settings = container.settingsRepository.current()
                container.settingsRepository.setMembers(settings.members + name)
                container.settingsRepository.setMyName(name)
                container.syncRepository.start()
            } catch (e: Exception) {
                authError.value = GoogleSignInDiagnostics.friendlyMessage(context, e)
            }
        }
    }

    /** Reprend le nom du compte Google déjà connecté (après réinstallation par exemple). */
    fun syncGoogleIdentity() {
        viewModelScope.launch {
            val name = container.authRepository.currentUser?.displayName ?: return@launch
            val settings = container.settingsRepository.current()
            if (settings.myName.isBlank()) {
                container.settingsRepository.setMembers(settings.members + name)
                container.settingsRepository.setMyName(name)
            }
        }
    }

    fun summarizeNow() {
        viewModelScope.launch {
            val settings = container.settingsRepository.current()
            val messages = container.chatRepository.getAll()
            launchSummarize(settings, messages)
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            val attachments = container.chatAttachmentRepository.getAll()
            attachments.forEach { attachment ->
                AttachmentStore.deleteFile(attachment.localPath)
                container.chatAttachmentRepository.delete(attachment.id)
            }
            container.chatRepository.clear()
            container.settingsRepository.clearChatSummary()
            refreshMediaUsage()
        }
    }

    /** Marque la discussion comme lue (badge et notification retombent). */
    fun markRead(at: Long) {
        if (at <= 0L) return
        viewModelScope.launch { container.settingsRepository.setChatLastReadAt(at) }
    }

    private fun launchSummarize(settings: AppSettings, messages: List<ChatMessageEntity>) {
        if (summarizing.value || messages.isEmpty()) return
        summarizing.value = true
        summaryError.value = null
        viewModelScope.launch {
            try {
                val fresh = messages.filter { it.createdAt > settings.chatSummaryUpTo }
                val batch = if (fresh.size >= AUTO_SUMMARY_THRESHOLD) {
                    fresh.takeLast(60)
                } else {
                    messages.takeLast(40)
                }
                if (batch.isEmpty()) return@launch
                val text = engine.summarizeChat(
                    apiKey = settings.groqApiKey,
                    model = settings.groqModel,
                    household = settings.householdName,
                    lines = batch.map { ChatLine(it.author, it.text) },
                )
                if (text.isNotBlank()) {
                    container.settingsRepository.setChatSummary(text, messages.maxOf { it.createdAt })
                }
            } catch (e: Exception) {
                summaryError.value = friendlyError(e)
            } finally {
                summarizing.value = false
            }
        }
    }

    private fun friendlyError(e: Exception): String = when (e) {
        is GroqException -> when (e.code) {
            401 -> "Clé Groq invalide : vérifie les réglages."
            429 -> "Quota Groq atteint, réessaie plus tard."
            else -> "Erreur Groq (${e.code})."
        }
        else -> "Résumé impossible : ${e.message ?: "erreur réseau"}"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FoyerScreen(
    onOpenSettings: () -> Unit,
    onOpenMemory: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val imeVisible = WindowInsets.isImeVisible

    Column(modifier = Modifier.fillMaxSize()) {
        // Petit écran : pendant la saisie, on garde l'espace pour les messages.
        if (!imeVisible) {
            PageHeader(
                title = "Chat",
                subtitle = "Discussion de la famille et assistant du budget",
            )
            TabRow(selectedTabIndex = tab) {
                Tab(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    text = { Text("Discussion") },
                    icon = { Icon(Icons.Filled.Forum, contentDescription = null) },
                )
                Tab(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    text = { Text("Assistant") },
                    icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                )
            }
        }
        when (tab) {
            0 -> DiscussionPane()
            else -> AssistantPane(onOpenSettings = onOpenSettings, onOpenMemory = onOpenMemory)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscussionPane() {
    val viewModel = bazaryViewModel { FoyerViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val imeVisible = WindowInsets.isImeVisible
    var input by remember { mutableStateOf("") }
    var showNameDialog by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showMediaDialog by remember { mutableStateOf(false) }
    var chatMenuOpen by remember { mutableStateOf(false) }
    var summaryOpen by rememberSaveable { mutableStateOf(false) }
    var pendingText by remember { mutableStateOf<String?>(null) }
    var attachMenuOpen by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri -> if (uri != null) viewModel.attach(context, uri) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.attach(context, uri) }

    LaunchedEffect(Unit) {
        viewModel.syncGoogleIdentity()
    }

    // La discussion affichée est lue : badge à zéro et notification retirée.
    LaunchedEffect(state.messages.size) {
        val newest = state.messages.maxOfOrNull { it.createdAt } ?: return@LaunchedEffect
        viewModel.markRead(newest)
        ChatNotifier.cancel(context)
    }

    // Envoie le message en attente dès qu'une identité (Google ou manuelle) est disponible.
    LaunchedEffect(showNameDialog, pendingText, state.myName) {
        val pending = pendingText
        if (showNameDialog && pending != null && state.myName.isNotBlank()) {
            viewModel.send(pending, state.myName)
            input = ""
            pendingText = null
            showNameDialog = false
        }
    }

    LaunchedEffect(state.attachError) {
        val error = state.attachError ?: return@LaunchedEffect
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
        viewModel.consumeAttachError()
    }

    val rows = remember(state.messages) {
        val items = mutableListOf<Any>()
        var lastDay: LocalDate? = null
        state.messages.forEach { message ->
            val day = Instant.ofEpochMilli(message.createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            if (day != lastDay) {
                items += day
                lastDay = day
            }
            items += message
        }
        items
    }

    LaunchedEffect(rows.size, imeVisible) {
        if (rows.isNotEmpty()) {
            listState.animateScrollToItem(rows.lastIndex)
        }
    }

    fun trySend() {
        val text = input.trim()
        if (text.isEmpty() && state.pendingAttachments.isEmpty()) return
        if (state.myName.isBlank()) {
            pendingText = text
            showNameDialog = true
        } else {
            viewModel.send(text)
            input = ""
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
        ) {
            // Sur petit écran, le clavier ouvert masque tout : on retire les
            // rangées secondaires pour laisser de la place aux messages.
            if (!imeVisible) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        AssistChip(
                            onClick = { showNameDialog = true },
                            label = {
                                Text(
                                    state.myName.ifBlank { "Choisir mon nom" },
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                    AssistChip(
                        onClick = { summaryOpen = true },
                        label = {
                            Text(
                                text = if (state.newMessages > 0) {
                                    "Résumé · ${state.newMessages}"
                                } else {
                                    "Résumé IA"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        leadingIcon = {
                            if (state.summarizing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                    )
                    if (state.messages.isNotEmpty()) {
                        Box {
                            IconButton(onClick = { chatMenuOpen = true }) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Options de la discussion",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DropdownMenu(
                                expanded = chatMenuOpen,
                                onDismissRequest = { chatMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (state.mediaUsage.totalBytes > 0) {
                                                "Nettoyer les médias · ${formatMediaSize(state.mediaUsage.totalBytes)}"
                                            } else {
                                                "Nettoyer les médias"
                                            },
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Filled.CleaningServices, contentDescription = null)
                                    },
                                    enabled = state.mediaUsage.totalBytes > 0,
                                    onClick = {
                                        chatMenuOpen = false
                                        showMediaDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Vider la discussion") },
                                    leadingIcon = {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                                    },
                                    onClick = {
                                        chatMenuOpen = false
                                        showClearDialog = true
                                    },
                                )
                            }
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (rows.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "Aucun message pour l'instant.\nÉchangez ici : l'IA résumera les décisions et les dépenses évoquées.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                        )
                    }
                }
                items(
                    count = rows.size,
                    key = { index ->
                        when (val row = rows[index]) {
                            is LocalDate -> "day-${row.toEpochDay()}"
                            else -> (row as ChatMessageEntity).id
                        }
                    },
                ) { index ->
                    when (val row = rows[index]) {
                        is LocalDate -> DayDivider(row)
                        else -> {
                            val chatMessage = row as ChatMessageEntity
                            MessageBubble(
                                message = chatMessage,
                                isMine = chatMessage.author.equals(state.myName, ignoreCase = true),
                                attachments = state.attachmentsByMessage[chatMessage.id].orEmpty(),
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
                    placeholder = { Text("Écrire au foyer…") },
                    maxLines = 4,
                )
                VoiceInputButton(
                    apiKey = state.groqApiKey,
                    mode = state.voiceMode,
                    onText = { dictated ->
                        input = if (input.isBlank()) dictated else input.trimEnd() + " " + dictated
                    },
                )
                IconButton(
                    onClick = { trySend() },
                    enabled = input.isNotBlank() || state.pendingAttachments.isNotEmpty(),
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

        // Voile sombre : un appui à côté du casier le referme.
        AnimatedVisibility(
            visible = summaryOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { summaryOpen = false },
            )
        }

        // Casier latéral du résumé de l'IA, ouvert depuis la puce « Résumé ».
        AnimatedVisibility(
            visible = summaryOpen,
            modifier = Modifier.align(Alignment.CenterEnd),
            enter = slideInHorizontally(initialOffsetX = { it }),
            exit = slideOutHorizontally(targetOffsetX = { it }),
        ) {
            SummaryPanel(
                state = state,
                onSummarize = viewModel::summarizeNow,
                onClose = { summaryOpen = false },
            )
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Vider la discussion ?") },
            text = {
                Text("Tous les messages du foyer seront supprimés pour l'ensemble des appareils connectés.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearChat()
                    },
                ) {
                    Text("Supprimer", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Annuler") }
            },
        )
    }

    if (showMediaDialog) {
        AlertDialog(
            onDismissRequest = { showMediaDialog = false },
            title = { Text("Nettoyer les médias ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Photos et fichiers envoyés depuis ce téléphone : " +
                            "${formatMediaSize(state.mediaUsage.totalBytes)} " +
                            "(${state.mediaUsage.totalCount} fichier(s)).",
                    )
                    Text(
                        "Les fichiers de plus de 7 jours " +
                            "(${formatMediaSize(state.mediaUsage.oldBytes)}, " +
                            "${state.mediaUsage.oldCount} fichier(s)) ne sont plus utiles : " +
                            "leur description Markdown reste visible dans la discussion.",
                    )
                }
            },
            confirmButton = {
                Row {
                    TextButton(
                        onClick = {
                            showMediaDialog = false
                            viewModel.cleanLocalMedia(all = true)
                        },
                    ) {
                        Text("Tout", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(
                        enabled = state.mediaUsage.oldBytes > 0,
                        onClick = {
                            showMediaDialog = false
                            viewModel.cleanLocalMedia(all = false)
                        },
                    ) {
                        Text("Plus de 7 jours", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showMediaDialog = false }) { Text("Annuler") }
            },
        )
    }

    if (showNameDialog) {
        MemberDialog(
            members = state.members,
            myName = state.myName,
            googleName = state.googleName,
            authError = state.authError,
            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
            onDismiss = {
                showNameDialog = false
                pendingText = null
            },
            onPick = { name ->
                viewModel.setMyName(name)
                showNameDialog = false
                pendingText?.let { pending ->
                    viewModel.send(pending, name)
                    input = ""
                    pendingText = null
                }
            },
        )
    }
}

@Composable
private fun SummaryPanel(
    state: DiscussionUiState,
    onSummarize: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(max = 360.dp)
            .fillMaxWidth(0.9f),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        shadowElevation = 12.dp,
        shape = RoundedCornerShape(topStart = 26.dp, bottomStart = 26.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Résumé de l'IA",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Décisions, montants et tâches du foyer",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = "Fermer le résumé")
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (state.newMessages > 0) {
                        "${state.newMessages} nouveau(x) message(s) depuis ce résumé"
                    } else {
                        "Résumé à jour"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (state.summarizing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                MarkdownText(
                    markdown = state.summary.ifBlank {
                        "L'IA résumera ici les décisions, les montants et les tâches évoqués dans la discussion."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (state.summaryError != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.summaryError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
            Button(
                onClick = onSummarize,
                enabled = !state.summarizing && state.messages.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (state.summarizing) "Résumé en cours…" else "Résumer maintenant")
            }
        }
    }
}

@Composable
private fun DayDivider(date: LocalDate) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = date.dayLabelFr(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessageEntity,
    isMine: Boolean,
    attachments: List<ChatAttachmentEntity> = emptyList(),
) {
    val time = remember(message.createdAt) {
        Instant.ofEpochMilli(message.createdAt)
            .atZone(ZoneId.systemDefault())
            .toLocalTime()
            .format(DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE))
    }
    val textColor = if (isMine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val hidePlaceholder = attachments.isNotEmpty() && message.text.trim() == "📎 Pièce jointe"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            if (!isMine) {
                AuthorAvatar(message.author)
                Spacer(modifier = Modifier.width(6.dp))
            }
            Column(horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
                if (!isMine) {
                    Text(
                        text = message.author,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(
                    modifier = Modifier
                        .widthIn(max = 280.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = 16.dp,
                                topEnd = 16.dp,
                                bottomStart = if (isMine) 16.dp else 4.dp,
                                bottomEnd = if (isMine) 4.dp else 16.dp,
                            ),
                        )
                        .background(
                            if (isMine) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    attachments.forEach { attachment ->
                        AttachmentView(attachment = attachment, textColor = textColor)
                    }
                    if (message.text.isNotBlank() && !hidePlaceholder) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
                Text(
                    text = time,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AttachmentView(
    attachment: ChatAttachmentEntity,
    textColor: Color,
) {
    val context = LocalContext.current
    val localExists = attachment.localPath?.let { File(it).exists() } == true
    // Le binaire local de l'émetteur reste disponible sans limite ; les autres
    // copies (cloud/autres téléphones) suivent la règle des 7 jours.
    val gone = !localExists && (attachment.expired || attachment.expiresAt <= System.currentTimeMillis())
    val imageAvailable = attachment.kind == AttachmentPolicy.KIND_IMAGE && !gone
    val model: Any? = when {
        !imageAvailable -> null
        localExists -> File(attachment.localPath)
        !attachment.remoteUrl.isNullOrBlank() -> attachment.remoteUrl
        else -> null
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = attachment.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else if (!gone && localExists) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable {
                    runCatching {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            File(attachment.localPath),
                        )
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, attachment.mime.ifBlank { "*/*" })
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(intent)
                    }
                },
            ) {
                Icon(
                    Icons.Filled.Description,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else if (!gone) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Description,
                    contentDescription = null,
                    tint = textColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = attachment.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (gone) {
            Text(
                text = "⏳ ${attachment.name} — expiré",
                style = MaterialTheme.typography.labelSmall,
                color = textColor.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if ((gone || model == null) && attachment.descriptionMarkdown.isNotBlank()) {
            MarkdownText(
                markdown = attachment.descriptionMarkdown.take(600),
                style = MaterialTheme.typography.bodySmall,
                color = textColor.copy(alpha = 0.9f),
            )
        }
    }
}

@Composable
private fun AuthorAvatar(name: String, size: Dp = 26.dp) {
    val palette = listOf(Green600, Terracotta600, Green400, SplashGoldDeep, Green700)
    val color = palette[name.hashCode().absoluteValue % palette.size]
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1).uppercase(Locale.FRANCE),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

@Composable
private fun MemberDialog(
    members: List<String>,
    myName: String,
    googleName: String?,
    authError: String?,
    onGoogleSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Qui écrit ?") },
        text = {
            Column {
                Text(
                    "Choisis ton nom dans le foyer. Il identifiera tes messages.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (googleName.isNullOrBlank()) {
                    GoogleSignInButton(
                        onClick = onGoogleSignIn,
                        modifier = Modifier.fillMaxWidth(),
                        text = "Se connecter avec Google",
                        height = 46.dp,
                    )
                } else {
                    TextButton(onClick = onGoogleSignIn) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Connecté : $googleName")
                    }
                }
                if (authError != null) {
                    Text(
                        authError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (members.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        members.forEach { member ->
                            FilterChip(
                                selected = member.equals(myName, ignoreCase = true),
                                onClick = { onPick(member) },
                                label = { Text(member) },
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Ou ajoute un nouveau nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onPick(name.trim()) },
                enabled = name.isNotBlank(),
            ) { Text("C'est moi") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

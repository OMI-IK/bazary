package mg.bazary.budget.ui.memory

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mg.bazary.budget.AppContainer
import mg.bazary.budget.data.db.MemoryEntryEntity
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.data.repo.MemoryCategories
import mg.bazary.budget.data.repo.MemoryScope
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.MarkdownText
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MemoryUiState(
    val settings: AppSettings = AppSettings(),
    val mine: List<MemoryEntryEntity> = emptyList(),
    val shared: List<MemoryEntryEntity> = emptyList(),
    val message: String? = null,
    val busy: Boolean = false,
)

class MemoryViewModel(private val container: AppContainer) : ViewModel() {

    private val uid: String get() = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    private val message = MutableStateFlow<String?>(null)
    private val busy = MutableStateFlow(false)

    val state: StateFlow<MemoryUiState> = combine(
        container.settingsRepository.settings,
        container.memoryRepository.observePrivate(uid),
        container.memoryRepository.observeShared(),
        message,
        busy,
    ) { settings, mine, shared, msg, isBusy ->
        MemoryUiState(settings = settings, mine = mine, shared = shared, message = msg, busy = isBusy)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MemoryUiState())

    private fun actor(settings: AppSettings): String = settings.myName.ifBlank {
        FirebaseAuth.getInstance().currentUser?.displayName.orEmpty().ifBlank { "Moi" }
    }

    fun save(
        id: String?,
        scope: String,
        category: String,
        title: String,
        summary: String,
        details: String,
        pinned: Boolean,
    ) {
        val currentUid = uid
        if (scope == MemoryScope.PRIVATE && currentUid.isBlank()) {
            message.value = "Connecte-toi avec Google pour enregistrer une mémoire personnelle."
            return
        }
        if (title.isBlank()) return
        viewModelScope.launch {
            val settings = container.settingsRepository.current()
            val existing = id?.let { container.memoryRepository.get(it) }
            container.memoryRepository.save(
                id = id,
                scope = scope,
                ownerUid = currentUid,
                category = category,
                title = title,
                summary = summary,
                detailsMarkdown = details,
                source = existing?.source ?: "manual",
                actor = actor(settings),
                pinned = pinned || (existing?.pinned ?: false),
            )
            message.value = "Souvenir enregistré."
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            container.memoryRepository.delete(id)
            message.value = "Souvenir supprimé."
        }
    }

    fun export(context: Context, scope: String) {
        viewModelScope.launch {
            busy.value = true
            try {
                val settings = container.settingsRepository.current()
                val markdown = container.memoryRepository.exportMarkdown(
                    scope = scope,
                    ownerUid = uid,
                    householdName = settings.householdName,
                )
                val uri = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val file = File(dir, "bazary_memoire_${scope.lowercase()}_$timestamp.md")
                    file.writeText(markdown, Charsets.UTF_8)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/markdown"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Exporter la mémoire (Markdown)"))
                message.value = "Export Markdown prêt."
            } catch (e: Exception) {
                message.value = "Export impossible : ${e.message}"
            } finally {
                busy.value = false
            }
        }
    }

    fun import(context: Context, uri: Uri, scope: String) {
        val currentUid = uid
        if (scope == MemoryScope.PRIVATE && currentUid.isBlank()) {
            message.value = "Connecte-toi avec Google pour importer une mémoire personnelle."
            return
        }
        viewModelScope.launch {
            busy.value = true
            try {
                val markdown = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        .orEmpty()
                }
                val settings = container.settingsRepository.current()
                val count = container.memoryRepository.importMarkdown(
                    markdown = markdown,
                    scope = scope,
                    ownerUid = currentUid,
                    actor = actor(settings),
                )
                message.value = if (count > 0) "$count souvenir(s) importé(s)." else "Aucun souvenir reconnu dans ce fichier."
            } catch (e: Exception) {
                message.value = "Import impossible : ${e.message}"
            } finally {
                busy.value = false
            }
        }
    }

    fun consumeMessage() {
        message.value = null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val accountKey = FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() } ?: "guest"
    val viewModel = bazaryViewModel(key = "memory-$accountKey") { MemoryViewModel(it) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(0) }
    val scope = if (tab == 0) MemoryScope.PRIVATE else MemoryScope.SHARED
    val entries = if (tab == 0) state.mine else state.shared
    var editing by remember { mutableStateOf<MemoryEntryEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.import(context, uri, scope) }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        kotlinx.coroutines.delay(2500)
        viewModel.consumeMessage()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "Retour")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Mémoire de l'assistant", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Privée par compte Google · partagée dans le foyer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { editing = null; showEditor = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Ajouter un souvenir")
            }
        }
        TabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Moi (privé)") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Foyer (partagé)") })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = { viewModel.export(context, scope) },
                enabled = !state.busy,
            ) {
                Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.width(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Exporter (.md)")
            }
            TextButton(
                onClick = { importLauncher.launch(arrayOf("text/*", "text/markdown", "application/octet-stream")) },
                enabled = !state.busy,
            ) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.width(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Importer (.md)")
            }
        }
        HorizontalDivider()
        if (state.message != null) {
            Text(
                text = state.message.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entries.isEmpty()) {
                item {
                    Text(
                        text = if (tab == 0) {
                            "Aucun souvenir personnel. L'assistant apprend de tes conversations et des médias analysés ; tu peux aussi ajouter ou importer un souvenir."
                        } else {
                            "Aucun souvenir partagé du foyer. Les informations concernant la famille et validées par le partage apparaissent ici pour tous ses membres."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            MemoryCategories.forEach { category ->
                val categoryEntries = entries.filter { it.category == category }
                if (categoryEntries.isNotEmpty()) {
                    item(key = "cat-$category") {
                        Text(
                            text = category,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(categoryEntries, key = { it.id }) { entry ->
                        MemoryCard(
                            entry = entry,
                            onEdit = { editing = entry; showEditor = true },
                            onDelete = { viewModel.delete(entry.id) },
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        MemoryEditorDialog(
            initial = editing,
            scope = scope,
            onDismiss = { showEditor = false },
            onSave = { category, title, summary, details, pinned ->
                viewModel.save(
                    id = editing?.id,
                    scope = scope,
                    category = category,
                    title = title,
                    summary = summary,
                    details = details,
                    pinned = pinned,
                )
                showEditor = false
            },
        )
    }
}

@Composable
private fun MemoryCard(
    entry: MemoryEntryEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = (if (entry.pinned) "📌 " else "") + entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = listOf(entry.category, sourceLabel(entry.source)).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Modifier le souvenir")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Supprimer le souvenir")
                }
            }
            if (entry.summary.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(entry.summary, style = MaterialTheme.typography.bodyMedium)
            }
            if (entry.detailsMarkdown.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                MarkdownText(
                    markdown = entry.detailsMarkdown,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.updatedBy.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Mis à jour par ${entry.updatedBy}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "conversation" -> "Appris en conversation"
    "media" -> "Extrait d'un média"
    "import" -> "Importé"
    else -> "Ajouté à la main"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemoryEditorDialog(
    initial: MemoryEntryEntity?,
    scope: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Boolean) -> Unit,
) {
    var category by remember { mutableStateOf(initial?.category ?: "Autres") }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var summary by remember { mutableStateOf(initial?.summary.orEmpty()) }
    var details by remember { mutableStateOf(initial?.detailsMarkdown.orEmpty()) }
    var pinned by remember { mutableStateOf(initial?.pinned ?: false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) {
                    if (scope == MemoryScope.SHARED) "Nouveau souvenir du foyer" else "Nouveau souvenir personnel"
                } else {
                    "Modifier le souvenir"
                },
            )
        },
        text = {
            Column {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MemoryCategories.forEach { value ->
                        FilterChip(
                            selected = category == value,
                            onClick = { category = value },
                            label = { Text(value) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it },
                    label = { Text("Résumé en une phrase") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Détails (Markdown)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.width(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Épingler ce souvenir", modifier = Modifier.weight(1f))
                    Switch(checked = pinned, onCheckedChange = { pinned = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (title.isNotBlank()) onSave(category, title.trim(), summary.trim(), details.trim(), pinned) },
                enabled = title.isNotBlank(),
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

package mg.bazary.budget.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import mg.bazary.budget.AppContainer
import mg.bazary.budget.BuildConfig
import mg.bazary.budget.core.CrashLog
import mg.bazary.budget.core.LocalAppStrings
import mg.bazary.budget.core.currencyFor
import mg.bazary.budget.core.stringsFor
import mg.bazary.budget.data.auth.GoogleSignInDiagnostics
import mg.bazary.budget.data.ingest.BankMessageParser
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.notifications.BankNotificationListenerService
import android.provider.Settings as AndroidSettings
import java.time.LocalDate
import mg.bazary.budget.ui.auth.GoogleSignInButton
import mg.bazary.budget.ui.bazaryViewModel
import mg.bazary.budget.ui.components.PageHeader
import mg.bazary.budget.ui.whatsnew.WhatsNewDialog
import mg.bazary.budget.ui.whatsnew.WhatsNewRepository
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val settingsRepository = container.settingsRepository

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _exportUri = MutableStateFlow<Uri?>(null)
    val exportUri: StateFlow<Uri?> = _exportUri.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val authUser: StateFlow<FirebaseUser?> = container.authRepository.user

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    fun signInWithGoogle(context: Context) {
        if (_authBusy.value) return
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            try {
                val name = container.authRepository.signInWithGoogle(context)
                if (name != null) {
                    val settings = container.settingsRepository.current()
                    if (settings.myName.isBlank()) {
                        container.settingsRepository.setMembers(settings.members + name)
                        container.settingsRepository.setMyName(name)
                    }
                }
                container.syncRepository.start()
            } catch (e: Exception) {
                _authError.value = GoogleSignInDiagnostics.friendlyMessage(context, e)
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun signOut() {
        container.syncRepository.stop()
        container.authRepository.signOut()
    }

    fun setCurrency(code: String) {
        viewModelScope.launch { settingsRepository.setCurrency(code) }
    }

    fun setHousehold(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { settingsRepository.setHouseholdName(name.trim()) }
    }

    fun setAssistantEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAssistantEnabled(enabled) }
    }

    fun setWebSearchEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setWebSearchEnabled(enabled) }
    }

    fun saveGroqKey(key: String) {
        viewModelScope.launch {
            settingsRepository.setGroqApiKey(key)
            _message.value = if (key.isBlank()) "Clé supprimée." else "Clé enregistrée."
        }
    }

    fun saveGroqModel(model: String) {
        viewModelScope.launch {
            settingsRepository.setGroqModel(model.ifBlank { "openai/gpt-oss-120b" })
            _message.value = "Modèle enregistré."
        }
    }

    fun saveVisionModel(model: String) {
        viewModelScope.launch {
            settingsRepository.setVisionModel(model.ifBlank { "qwen/qwen3.8-27b" })
            _message.value = "Modèle vision enregistré."
        }
    }

    fun setVoiceMode(mode: String) {
        viewModelScope.launch { settingsRepository.setVoiceInputMode(mode) }
    }

    fun setLearnFromConversations(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLearnFromConversations(enabled) }
    }

    fun setShareHouseholdInfo(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShareHouseholdInfo(enabled) }
    }

    fun setRememberPhotoInfo(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setRememberPhotoInfo(enabled) }
    }

    fun setLanguage(language: String) {
        viewModelScope.launch { settingsRepository.setLanguage(language) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBiometricLockEnabled(enabled) }
    }

    fun setBankNotifImportEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBankNotifImportEnabled(enabled) }
    }

    fun importBankMessage(rawText: String) {
        viewModelScope.launch {
            val strings = stringsFor(settingsRepository.current().language)
            val parsed = BankMessageParser.parse(body = rawText)
            if (parsed == null) {
                _message.value = strings.bankImportNoMatch
                return@launch
            }
            val category = container.categoryRepository.getAll()
                .firstOrNull { it.type == parsed.type.name }
            if (category == null) {
                _message.value = strings.bankImportNoMatch
                return@launch
            }
            container.transactionRepository.save(
                id = null,
                amountMinor = parsed.amountMinor,
                type = parsed.type,
                categoryId = category.id,
                note = "[SMS] ${parsed.note}",
                date = LocalDate.now(),
            )
            _message.value = "${strings.bankImportSuccess} (${parsed.note})"
        }
    }

    fun refreshRates() {
        viewModelScope.launch {
            val ok = container.exchangeRateService.refresh()
            _message.value =
                if (ok) "Taux de change actualisés." else "Impossible de récupérer les taux (connexion ?)."
        }
    }

    fun exportCsv() {
        if (_exporting.value) return
        _exporting.value = true
        viewModelScope.launch {
            try {
                _exportUri.value = container.csvExporter.export()
            } catch (e: Exception) {
                _message.value = "Export impossible : ${e.message}"
            } finally {
                _exporting.value = false
            }
        }
    }

    fun consumeExportUri() {
        _exportUri.value = null
    }

    fun consumeMessage() {
        _message.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenMemory: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
) {
    val viewModel = bazaryViewModel { SettingsViewModel(it) }
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val exporting by viewModel.exporting.collectAsStateWithLifecycle()
    val exportUri by viewModel.exportUri.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val authUser by viewModel.authUser.collectAsStateWithLifecycle()
    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val strings = LocalAppStrings.current

    var keyInput by remember { mutableStateOf("") }
    var modelInput by remember { mutableStateOf("") }
    var visionInput by remember { mutableStateOf("") }
    var householdInput by remember { mutableStateOf("") }
    var bankTextInput by remember { mutableStateOf("") }
    var initialized by remember { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }
    val whatsNew = remember { WhatsNewRepository.load(context) }

    LaunchedEffect(settings) {
        if (!initialized) {
            keyInput = settings.groqApiKey
            modelInput = settings.groqModel
            visionInput = settings.visionModel
            householdInput = settings.householdName
            initialized = true
        }
    }

    LaunchedEffect(exportUri) {
        val uri = exportUri ?: return@LaunchedEffect
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Partager l'export CSV"))
        viewModel.consumeExportUri()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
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
            Text(strings.settingsTitle, style = MaterialTheme.typography.titleLarge)
        }

        SettingsSection(title = strings.sectionHousehold) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = householdInput,
                    onValueChange = { householdInput = it },
                    label = { Text(strings.householdNameLabel) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.width(8.dp))
                TextButton(onClick = { viewModel.setHousehold(householdInput) }) { Text(strings.ok) }
            }
        }

        SettingsSection(title = strings.sectionLanguage) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = settings.language != "mg",
                    onClick = { viewModel.setLanguage("fr") },
                    label = { Text(strings.languageFr) },
                )
                FilterChip(
                    selected = settings.language == "mg",
                    onClick = { viewModel.setLanguage("mg") },
                    label = { Text(strings.languageMg) },
                )
            }
        }

        SettingsSection(title = strings.sectionSecurity) {
            ToggleRow(
                title = strings.biometricSettingTitle,
                subtitle = strings.biometricSettingSubtitle,
                checked = settings.biometricLockEnabled,
                onCheckedChange = viewModel::setBiometricLockEnabled,
            )
        }

        SettingsSection(title = strings.sectionBankImport) {
            ToggleRow(
                title = strings.bankNotifTitle,
                subtitle = strings.bankNotifSubtitle,
                checked = settings.bankNotifImportEnabled,
                onCheckedChange = viewModel::setBankNotifImportEnabled,
            )
            if (settings.bankNotifImportEnabled && !BankNotificationListenerService.isEnabled(context)) {
                TextButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                ) {
                    Text(strings.bankNotifOpenAccess)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = bankTextInput,
                onValueChange = { bankTextInput = it },
                label = { Text(strings.bankPasteLabel) },
                placeholder = { Text(strings.bankPasteHint) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 4,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = {
                    viewModel.importBankMessage(bankTextInput)
                    bankTextInput = ""
                },
                enabled = bankTextInput.isNotBlank(),
            ) {
                Text(strings.bankImportButton)
            }
        }

        SettingsSection(title = strings.sectionGoogle) {
            GoogleAccountCard(
                user = authUser,
                busy = authBusy,
                error = authError,
                onSignIn = { viewModel.signInWithGoogle(context) },
                onSignOut = viewModel::signOut,
            )
        }

        SettingsSection(title = "Devise") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("MGA", "EUR", "USD").forEach { code ->
                    FilterChip(
                        selected = settings.currencyCode == code,
                        onClick = { viewModel.setCurrency(code) },
                        label = {
                            val info = currencyFor(code)
                            Text("${info.code} ${info.symbol}")
                        },
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Les montants existants ne sont pas convertis automatiquement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text("Taux du jour", style = MaterialTheme.typography.bodyLarge)
            if (settings.rateEurMga > 0) {
                Text(
                    "1 € = ${formatRate(settings.rateEurMga)} Ar · 1 $ = ${formatRate(settings.rateUsdMga)} Ar",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Mis à jour le ${formatRateDate(settings.ratesUpdatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Pas encore de taux enregistré : ils seront récupérés automatiquement.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = viewModel::refreshRates) { Text("Actualiser les taux") }
        }

        SettingsSection(title = "Assistant IA") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Activer l'assistant", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Les questions et les données envoyées passent par l'API Groq.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.assistantEnabled, onCheckedChange = viewModel::setAssistantEnabled)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Recherche web", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Laisse l'IA vérifier une info récente ou externe (prix, actualité). Inclus dans l'abonnement Groq.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = settings.webSearchEnabled, onCheckedChange = viewModel::setWebSearchEnabled)
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text("Dictée vocale", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Auto : reconnaissance vocale Android, avec Groq Whisper en repli si elle échoue ou n'est pas disponible. Tu peux aussi forcer Whisper.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "AUTO" to "Auto",
                    "SYSTEM" to "Système",
                    "WHISPER" to "Whisper",
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = settings.voiceInputMode == value,
                        onClick = { viewModel.setVoiceMode(value) },
                        label = { Text(label) },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            ToggleRow(
                title = "Apprendre de mes conversations",
                subtitle = "Résumé roulant et souvenirs durables extraits automatiquement (propres à mon compte).",
                checked = settings.learnFromConversations,
                onCheckedChange = viewModel::setLearnFromConversations,
            )
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(
                title = "Partager les infos du foyer",
                subtitle = "Les informations concernant la famille peuvent être rangées dans la mémoire partagée du foyer.",
                checked = settings.shareHouseholdInfo,
                onCheckedChange = viewModel::setShareHouseholdInfo,
            )
            Spacer(modifier = Modifier.height(8.dp))
            ToggleRow(
                title = "Retenir les infos importantes des photos",
                subtitle = "Les images et documents analysés sont décrits en Markdown ; seules les infos utiles sont retenues.",
                checked = settings.rememberPhotoInfo,
                onCheckedChange = viewModel::setRememberPhotoInfo,
            )
            Spacer(modifier = Modifier.height(12.dp))
            DisclosureRow(
                title = "Configurer l'assistant",
                subtitle = "Modèle et clé personnelle facultative",
            ) {
                Text(
                    "L'assistant passe par un service sécurisé relié à ton compte Google : aucune clé n'est incluse dans l'APK. " +
                        "Tu peux aussi saisir ta propre clé Groq ici ; elle reste sur cet appareil.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text("Clé Groq personnelle (facultatif)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    label = { Text("Modèle Groq") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { viewModel.saveGroqKey(keyInput) }) { Text("Enregistrer la clé") }
                    TextButton(onClick = { viewModel.saveGroqModel(modelInput) }) { Text("Enregistrer le modèle") }
                }
                OutlinedTextField(
                    value = visionInput,
                    onValueChange = { visionInput = it },
                    label = { Text("Modèle vision (images et PDF scannés)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.saveVisionModel(visionInput) }) { Text("Enregistrer le modèle vision") }
                }
                Text(
                    "Modèle conseillé : openai/gpt-oss-120b (texte et outils), qwen/qwen3.8-27b (vision, 3 images max).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        SettingsSection(title = "Mémoire & nouveautés") {
            OutlinedCard(onClick = onOpenMemory, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mémoire de l'assistant", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Privée par compte Google et partagée dans le foyer · export/import Markdown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedCard(
                onClick = { showWhatsNew = whatsNew != null },
                modifier = Modifier.fillMaxWidth(),
                enabled = whatsNew != null,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Nouveautés", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            whatsNew?.title ?: "Aucune nouveauté pour cette version",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
        }

        SettingsSection(title = "Données") {
            OutlinedCard(
                onClick = viewModel::exportCsv,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Exporter en CSV", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (exporting) "Préparation de l'export…" else "Sauvegarde lisible dans Excel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedCard(onClick = onOpenRecurring, modifier = Modifier.fillMaxWidth()) {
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

        SettingsSection(title = "Mise à jour") {
            OutlinedCard(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Vérifier les mises à jour", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Version installée ${BuildConfig.VERSION_NAME} · télécharger et installer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(Icons.Filled.ChevronRight, contentDescription = null)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "La vérification automatique tourne en arrière-plan toutes les 15 h ; " +
                    "ce bouton vérifie immédiatement et propose l'installation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsSection(title = "À propos") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Bazary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Suivi du budget familial • version ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Créé par LAHINIRIKO Odilon Michel — créateur des applications Bazary et KINTANA.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Données stockées localement (Room/SQLite). Avec un compte Google, le foyer est synchronisé entre les téléphones via Firestore.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (message != null) {
            Text(
                text = message.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(20.dp),
            )
            LaunchedEffect(message) {
                kotlinx.coroutines.delay(2500)
                viewModel.consumeMessage()
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    if (showWhatsNew && whatsNew != null) {
        WhatsNewDialog(
            content = whatsNew,
            onDismiss = {
                showWhatsNew = false
                scope.launch { WhatsNewRepository.markSeen(context.applicationContext, whatsNew.version) }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        content()
        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider()
    }
}

/**
 * Connexion Google visible dans les réglages : bouton de connexion si le
 * compte n'est pas connecté, sinon compte + déconnexion. Le diagnostic
 * (empreinte SHA-1, version, rapport à copier) est replié sous « Diagnostic ».
 */
@Composable
private fun GoogleAccountCard(
    user: FirebaseUser?,
    busy: Boolean,
    error: String?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val crashReport = remember(context) { CrashLog.read(context) }
    val displayName = user?.displayName
    val email = user?.email
    val account = listOfNotNull(displayName, email).distinct().joinToString(" • ")
        .ifBlank { "non connecté" }
    val fingerprint = remember { GoogleSignInDiagnostics.sha1Fingerprint(context) }
    val playServices = remember {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
    }
    var copied by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (user == null) {
                Text(
                    "Connecte-toi avec ton compte Google pour utiliser Bazary et synchroniser le foyer entre les téléphones. Les données restent accessibles hors ligne.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                GoogleSignInButton(
                    onClick = onSignIn,
                    modifier = Modifier.fillMaxWidth(),
                    text = "Se connecter avec Google",
                    enabled = !busy,
                    loading = busy,
                    height = 46.dp,
                )
                if (error != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            } else {
                InfoRow("Compte", account)
                InfoRow("Google Play Services", playServicesLabel(playServices))
                Spacer(modifier = Modifier.height(4.dp))
                TextButton(onClick = { confirmSignOut = true }) {
                    Text("Se déconnecter")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            DisclosureRow(
                title = "Diagnostic",
                subtitle = "Empreinte SHA-1, version, rapport à copier",
            ) {
                InfoRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoRow("Google Play Services", "${playServicesLabel(playServices)} (code $playServices)")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Empreinte SHA-1 de cette APK",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = fingerprint ?: "indisponible",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                if (crashReport != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Dernier crash enregistré",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = crashReport.take(600),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = {
                        CrashLog.clear(context)
                        copied = false
                    }) { Text("Effacer le rapport de crash") }
                }
                TextButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val report = buildString {
                            appendLine("Bazary ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                            appendLine("Compte Google : $account")
                            appendLine("Google Play Services : ${playServicesLabel(playServices)} (code $playServices)")
                            appendLine("Empreinte SHA-1 : ${fingerprint ?: "indisponible"}")
                            appendLine("Projet Firebase bazary-mg • app mg.bazary.budget")
                            if (crashReport != null) {
                                appendLine("--- Dernier crash ---")
                                append(crashReport)
                            }
                        }
                        clipboard.setPrimaryClip(ClipData.newPlainText("Bazary — diagnostic Google", report))
                        copied = true
                    },
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.width(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (copied) "Diagnostic copié" else "Copier le diagnostic")
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Se déconnecter ?") },
            text = {
                Text(
                    "Le budget reste sur ce téléphone, mais l'accès à l'application sera de nouveau demandé et la synchronisation s'arrêtera jusqu'à la reconnexion.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmSignOut = false
                        onSignOut()
                    },
                ) { Text("Se déconnecter") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Annuler") }
            },
        )
    }
}

/**
 * Ligne discrète dépliable : le titre reste visible, le contenu n'apparaît
 * qu'après un appui (replié par défaut).
 */
@Composable
private fun DisclosureRow(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = !expanded }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = if (expanded) "Masquer" else "Afficher",
            )
        }
        if (expanded) {
            Spacer(modifier = Modifier.height(6.dp))
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1.2f),
        )
    }
}

private fun playServicesLabel(code: Int): String = when (code) {
    ConnectionResult.SUCCESS -> "à jour"
    ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> "mise à jour requise"
    ConnectionResult.SERVICE_MISSING -> "absent (à installer)"
    ConnectionResult.SERVICE_DISABLED -> "désactivé"
    ConnectionResult.SERVICE_INVALID -> "incompatible avec cette app"
    else -> "état inconnu"
}

private fun formatRate(value: Double): String =
    String.format(Locale.FRANCE, "%,.0f", value)

private fun formatRateDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))

package mg.bazary.budget.ui.whatsnew

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import mg.bazary.budget.R
import org.json.JSONObject

data class WhatsNewItem(
    val emoji: String,
    val title: String,
    val text: String,
)

data class WhatsNewContent(
    val version: String,
    val title: String,
    val subtitle: String,
    val items: List<WhatsNewItem>,
)

private val Context.whatsNewDataStore by preferencesDataStore(name = "bazary_whats_new")

/** Contenu « Nouveautés » lu depuis res/raw/whats_new.json et acquittement par appareil. */
object WhatsNewRepository {

    private val SEEN_VERSION = stringPreferencesKey("seen_version")

    fun load(context: Context): WhatsNewContent? = runCatching {
        val raw = context.resources.openRawResource(R.raw.whats_new)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val json = JSONObject(raw)
        val itemsArray = json.optJSONArray("items")
        val items = mutableListOf<WhatsNewItem>()
        if (itemsArray != null) {
            for (index in 0 until itemsArray.length()) {
                val item = itemsArray.optJSONObject(index) ?: continue
                items += WhatsNewItem(
                    emoji = item.optString("emoji"),
                    title = item.optString("title"),
                    text = item.optString("text"),
                )
            }
        }
        WhatsNewContent(
            version = json.optString("version"),
            title = json.optString("title", "Nouveautés"),
            subtitle = json.optString("subtitle"),
            items = items,
        )
    }.getOrNull()?.takeIf { it.items.isNotEmpty() }

    suspend fun seenVersion(context: Context): String =
        context.whatsNewDataStore.data.first()[SEEN_VERSION].orEmpty()

    /** Version acquittée sur cet appareil, observable pour rafraîchir le badge. */
    fun seenVersionFlow(context: Context): Flow<String> =
        context.whatsNewDataStore.data.map { it[SEEN_VERSION].orEmpty() }

    suspend fun markSeen(context: Context, version: String) {
        context.whatsNewDataStore.edit { it[SEEN_VERSION] = version }
    }
}

@Composable
fun WhatsNewDialog(
    content: WhatsNewContent,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(content.title) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                if (content.subtitle.isNotBlank()) {
                    Text(
                        content.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                }
                content.items.forEach { item ->
                    Row(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(item.emoji, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                item.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("C'est noté") }
        },
    )
}

/**
 * Affiche une seule fois par version (et par appareil) la boîte « Nouveautés »
 * après le splash et la connexion.
 */
@Composable
fun WhatsNewAutoPopup() {
    val context = LocalContext.current
    val content = remember { WhatsNewRepository.load(context) }
    var visible by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    LaunchedEffect(content?.version) {
        val loaded = content ?: return@LaunchedEffect
        val seen = WhatsNewRepository.seenVersion(context)
        if (seen != loaded.version) visible = true
    }

    if (visible && content != null) {
        WhatsNewDialog(
            content = content,
            onDismiss = {
                visible = false
                scope.launch {
                    WhatsNewRepository.markSeen(context.applicationContext, content.version)
                }
            },
        )
    }
}

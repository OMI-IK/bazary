package mg.bazary.budget.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import mg.bazary.budget.ai.TransactionProposal
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.assistant.AssistantMessage
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.UUID

private val Context.assistantDataStore by preferencesDataStore(name = "bazary_assistant")

/**
 * Historique de la conversation avec l'Assistant IA, conservé sur l'appareil.
 *
 * DataStore séparé (JSON) volontairement : la base Room du budget reste en
 * version 3 avec `fallbackToDestructiveMigration`, on ne touche à rien.
 */
class AssistantHistoryRepository(private val context: Context) {

    private object Keys {
        val HISTORY = stringPreferencesKey("assistant_history")
    }

    val history: Flow<List<AssistantMessage>> = context.assistantDataStore.data.map { prefs ->
        decode(prefs[Keys.HISTORY].orEmpty())
    }

    suspend fun load(): List<AssistantMessage> = history.first()

    suspend fun save(messages: List<AssistantMessage>) = context.assistantDataStore.edit { prefs ->
        prefs[Keys.HISTORY] = encode(messages.takeLast(MAX_MESSAGES))
    }

    suspend fun clear() = context.assistantDataStore.edit { it.remove(Keys.HISTORY) }

    private fun encode(messages: List<AssistantMessage>): String {
        val array = JSONArray()
        messages.forEach { message ->
            array.put(
                JSONObject()
                    .put("id", message.id)
                    .put("fromUser", message.fromUser)
                    .put("text", message.text)
                    .put("tools", JSONArray(message.tools))
                    .put(
                        "proposals",
                        JSONArray(
                            message.proposals.map { proposal ->
                                JSONObject()
                                    .put("id", proposal.id)
                                    .put("amountMinor", proposal.amountMinor)
                                    .put("type", proposal.type.name)
                                    .put("categoryId", proposal.categoryId)
                                    .put("categoryName", proposal.categoryName)
                                    .put("date", proposal.date.toString())
                                    .put("note", proposal.note)
                            },
                        ),
                    )
                    .put("isError", message.isError),
            )
        }
        return array.toString()
    }

    private fun decode(raw: String): List<AssistantMessage> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.optJSONObject(index) ?: return@mapNotNull null
                AssistantMessage(
                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                    fromUser = obj.optBoolean("fromUser"),
                    text = obj.optString("text"),
                    tools = obj.optJSONArray("tools").toStringList(),
                    proposals = obj.optJSONArray("proposals").toProposalList(),
                    isError = obj.optBoolean("isError"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }
    }

    private fun JSONArray?.toProposalList(): List<TransactionProposal> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { parseProposal(optJSONObject(it)) }
    }

    private fun parseProposal(obj: JSONObject?): TransactionProposal? {
        if (obj == null) return null
        return TransactionProposal(
            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
            amountMinor = obj.optLong("amountMinor"),
            type = runCatching { TxType.valueOf(obj.optString("type")) }.getOrDefault(TxType.EXPENSE),
            categoryId = obj.optString("categoryId"),
            categoryName = obj.optString("categoryName"),
            date = runCatching { LocalDate.parse(obj.optString("date")) }.getOrDefault(LocalDate.now()),
            note = obj.optString("note"),
        )
    }

    private companion object {
        const val MAX_MESSAGES = 100
    }
}

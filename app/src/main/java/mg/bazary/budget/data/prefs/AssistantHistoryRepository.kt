package mg.bazary.budget.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import mg.bazary.budget.ai.TransactionProposal
import mg.bazary.budget.data.attachments.AssistantAttachment
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.ui.assistant.AssistantMessage
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

private val Context.assistantDataStore by preferencesDataStore(name = "bazary_assistant")

data class ConversationContext(
    val summary: String = "",
    val upTo: Long = 0L,
)

/**
 * Historique et mémoire de contexte de l'Assistant IA, conservés sur l'appareil.
 * Chaque compte (UID Firebase) possède son propre historique et son propre
 * résumé roulant de conversation ; le mode invité utilise une clé « guest ».
 */
class AssistantHistoryRepository(private val context: Context) {

    private fun currentUid(): String =
        FirebaseAuth.getInstance().currentUser?.uid?.takeIf { it.isNotBlank() } ?: "guest"

    private fun historyKey(uid: String) = stringPreferencesKey("assistant_history_$uid")
    private fun contextKey(uid: String) = stringPreferencesKey("assistant_context_$uid")
    private fun contextUpKey(uid: String) = longPreferencesKey("assistant_context_up_$uid")
    private fun extractKey(uid: String) = longPreferencesKey("assistant_extracted_$uid")

    fun historyFlow(uid: String = currentUid()): Flow<List<AssistantMessage>> =
        context.assistantDataStore.data.map { prefs -> decode(prefs[historyKey(uid)].orEmpty()) }

    suspend fun load(uid: String = currentUid()): List<AssistantMessage> =
        historyFlow(uid).first()

    suspend fun save(messages: List<AssistantMessage>, uid: String = currentUid()) =
        context.assistantDataStore.edit { prefs ->
            prefs[historyKey(uid)] = encode(messages.takeLast(MAX_MESSAGES))
        }

    suspend fun clear(uid: String = currentUid()) = context.assistantDataStore.edit { prefs ->
        prefs.remove(historyKey(uid))
        prefs.remove(contextKey(uid))
        prefs.remove(contextUpKey(uid))
        prefs.remove(extractKey(uid))
    }

    suspend fun loadContext(uid: String = currentUid()): ConversationContext {
        val prefs = context.assistantDataStore.data.first()
        return ConversationContext(
            summary = prefs[contextKey(uid)].orEmpty(),
            upTo = prefs[contextUpKey(uid)] ?: 0L,
        )
    }

    suspend fun saveContext(summary: String, upTo: Long, uid: String = currentUid()) =
        context.assistantDataStore.edit { prefs ->
            prefs[contextKey(uid)] = summary.trim()
            prefs[contextUpKey(uid)] = upTo
        }

    suspend fun clearContext(uid: String = currentUid()) = context.assistantDataStore.edit { prefs ->
        prefs.remove(contextKey(uid))
        prefs.remove(contextUpKey(uid))
    }

    suspend fun lastExtractedAt(uid: String = currentUid()): Long {
        val prefs = context.assistantDataStore.data.first()
        return prefs[extractKey(uid)] ?: 0L
    }

    suspend fun setLastExtractedAt(at: Long, uid: String = currentUid()) =
        context.assistantDataStore.edit { prefs -> prefs[extractKey(uid)] = at }

    /**
     * Supprime les binaires expirés (24 h) et marque leurs pièces jointes comme
     * expirées dans l'historique, en conservant les descriptions Markdown.
     */
    suspend fun expireAttachments(now: Long = System.currentTimeMillis(), uid: String = currentUid()): Int {
        val messages = load(uid)
        if (messages.isEmpty()) return 0
        var expiredCount = 0
        var changed = false
        val updated = messages.map { message ->
            if (message.attachments.isEmpty()) return@map message
            var messageChanged = false
            val newAttachments = message.attachments.map { attachment ->
                if (!attachment.expired && attachment.expiresAt <= now) {
                    attachment.localPath?.let { File(it).delete() }
                    expiredCount++
                    messageChanged = true
                    attachment.copy(expired = true, localPath = null)
                } else {
                    attachment
                }
            }
            if (messageChanged) {
                changed = true
                message.copy(attachments = newAttachments)
            } else {
                message
            }
        }
        if (changed) save(updated, uid)
        return expiredCount
    }

    private fun encode(messages: List<AssistantMessage>): String {
        val array = JSONArray()
        messages.forEach { message ->
            array.put(
                JSONObject()
                    .put("id", message.id)
                    .put("fromUser", message.fromUser)
                    .put("text", message.text)
                    .put("tools", JSONArray(message.tools))
                    .put("createdAt", message.createdAt)
                    .put(
                        "attachments",
                        JSONArray(
                            message.attachments.map { attachment ->
                                JSONObject()
                                    .put("id", attachment.id)
                                    .put("kind", attachment.kind)
                                    .put("name", attachment.name)
                                    .put("mime", attachment.mime)
                                    .put("sizeBytes", attachment.sizeBytes)
                                    .put("localPath", attachment.localPath)
                                    .put("extractedText", attachment.extractedText.take(4000))
                                    .put("descriptionMarkdown", attachment.descriptionMarkdown.take(4000))
                                    .put("createdAt", attachment.createdAt)
                                    .put("expiresAt", attachment.expiresAt)
                                    .put("expired", attachment.expired)
                            },
                        ),
                    )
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
                                    .put("contributor", proposal.contributor)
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
                    createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    attachments = obj.optJSONArray("attachments").toAttachmentList(),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).map { optString(it) }
    }

    private fun JSONArray?.toAttachmentList(): List<AssistantAttachment> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { index ->
            val obj = optJSONObject(index) ?: return@mapNotNull null
            AssistantAttachment(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                kind = obj.optString("kind").ifBlank { "FILE" },
                name = obj.optString("name").ifBlank { "piece_jointe" },
                mime = obj.optString("mime"),
                sizeBytes = obj.optLong("sizeBytes"),
                localPath = obj.optString("localPath").takeIf { it.isNotBlank() },
                extractedText = obj.optString("extractedText"),
                descriptionMarkdown = obj.optString("descriptionMarkdown"),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                expiresAt = obj.optLong("expiresAt"),
                expired = obj.optBoolean("expired"),
            )
        }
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
            contributor = obj.optString("contributor"),
        )
    }

    private companion object {
        const val MAX_MESSAGES = 100
    }
}

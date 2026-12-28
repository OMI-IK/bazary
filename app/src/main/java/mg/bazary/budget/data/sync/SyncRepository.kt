package mg.bazary.budget.data.sync

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import mg.bazary.budget.data.db.BazaryDatabase
import mg.bazary.budget.data.db.BudgetEntity
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.ChatAttachmentEntity
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.db.GroceryItemEntity
import mg.bazary.budget.data.db.MealPlanEntity
import mg.bazary.budget.data.db.MemoryEntryEntity
import mg.bazary.budget.data.db.RecurringEntity
import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.data.prefs.SettingsRepository
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Synchronise le compte du foyer entre les téléphones via Firestore.
 *
 * Chaque table locale est mise en miroir dans une collection :
 * `households/{householdId}/{collection}/{id}`.
 * - Les modifications distantes sont recopiées dans Room en temps réel.
 * - Les modifications locales sont envoyées périodiquement (diff local/distant).
 */
class SyncRepository(
    private val db: BazaryDatabase,
    private val settingsRepository: SettingsRepository? = null,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var started = false
    private var pushJob: Job? = null
    private val listeners = mutableListOf<ListenerRegistration>()

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val firestore: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val household: String get() = DEFAULT_HOUSEHOLD

    private val mirrors = mutableListOf<Mirror<*>>()
    private val remoteState = mutableMapOf<String, MutableMap<String, Map<String, Any?>>>()
    private val firstSnapshotDone = mutableSetOf<String>()
    private val ready = mutableSetOf<String>()

    fun isSignedIn(): Boolean = auth.currentUser != null

    /** Démarre la synchronisation (sans effet si déjà démarrée ou non connecté). */
    fun start() {
        if (started || !isSignedIn()) return
        started = true
        registerMirrors()
        mirrors.forEach { it.listen() }
        listenHouseholdMeta()
        pushJob = scope.launch {
            delay(PUSH_START_DELAY_MS)
            while (isActive && isSignedIn()) {
                mirrors.forEach { mirror ->
                    if (!isActive || !isSignedIn()) return@forEach
                    try {
                        mirror.push()
                    } catch (e: Exception) {
                        Log.w(TAG, "Échec push ${mirror.name} : ${e.message}")
                    }
                }
                if (isActive && isSignedIn()) {
                    try {
                        pushHouseholdMeta()
                    } catch (e: Exception) {
                        Log.w(TAG, "Échec push meta/settings : ${e.message}")
                    }
                }
                delay(PUSH_INTERVAL_MS)
            }
        }
    }

    private var remoteMeta: Map<String, Any?>? = null
    private var metaReady = false

    private fun householdMetaDoc() =
        firestore.collection("households").document(household).collection("meta").document("settings")

    private fun listenHouseholdMeta() {
        val repo = settingsRepository ?: return
        listeners += householdMetaDoc().addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                val data = snapshot.data
                mutex.withLock {
                    remoteMeta = data ?: emptyMap()
                    metaReady = true
                }
                if (data != null) {
                    val members = (data["members"] as? List<*>)?.mapNotNull { it as? String }
                    val updatedAt = data.number("householdSettingsUpdatedAt") ?: 0L
                    repo.applySyncedHouseholdSettings(
                        householdName = data.string("householdName"),
                        currencyCode = data.string("currencyCode"),
                        members = members,
                        updatedAt = updatedAt,
                    )
                    val summary = data.string("chatSummary").orEmpty()
                    val summaryUpTo = data.number("chatSummaryUpTo") ?: 0L
                    if (summary.isNotBlank() && summaryUpTo > 0L) {
                        repo.applySyncedChatSummary(summary, summaryUpTo)
                    }
                }
            }
        }
    }

    private suspend fun pushHouseholdMeta() {
        val repo = settingsRepository ?: return
        val current = repo.current()
        val (shouldPush, payload) = mutex.withLock {
            if (!metaReady) return@withLock false to emptyMap<String, Any?>()
            val remote = remoteMeta ?: emptyMap()
            val remoteUpdated = remote.number("householdSettingsUpdatedAt") ?: 0L
            val remoteSummaryUpTo = remote.number("chatSummaryUpTo") ?: 0L

            val nextSettingsNewer = current.householdSettingsUpdatedAt > remoteUpdated
            val nextSummaryNewer = current.chatSummaryUpTo > remoteSummaryUpTo && current.chatSummary.isNotBlank()
            if (!nextSettingsNewer && !nextSummaryNewer) {
                return@withLock false to emptyMap<String, Any?>()
            }

            val merged: MutableMap<String, Any?> = remote.toMutableMap()
            if (nextSettingsNewer) {
                merged["householdName"] = current.householdName
                merged["currencyCode"] = current.currencyCode
                merged["members"] = current.members
                merged["householdSettingsUpdatedAt"] = current.householdSettingsUpdatedAt
            }
            if (nextSummaryNewer) {
                merged["chatSummary"] = current.chatSummary
                merged["chatSummaryUpTo"] = current.chatSummaryUpTo
            }
            true to merged.toMap()
        }
        if (!shouldPush || !started || !isSignedIn()) return
        householdMetaDoc().set(payload).await()
        mutex.withLock {
            if (started) remoteMeta = payload
        }
    }

    /**
     * Arrête la synchronisation (déconnexion) pour pouvoir la relancer
     * proprement à la reconnexion : retire les écouteurs et repart de zéro.
     */
    fun stop() {
        listeners.forEach { it.remove() }
        listeners.clear()
        pushJob?.cancel()
        pushJob = null
        mirrors.clear()
        remoteState.clear()
        firstSnapshotDone.clear()
        ready.clear()
        remoteMeta = null
        metaReady = false
        started = false
    }

    // ---------------------------------------------------------------- miroirs

    private fun registerMirrors() {
        mirrors += Mirror(
            name = "categories",
            localList = { db.categoryDao().getAll() },
            keyOf = { it.id },
            toFields = { c ->
                mapOf(
                    "name" to c.name,
                    "emoji" to c.emoji,
                    "colorArgb" to c.colorArgb,
                    "type" to c.type,
                    "sortOrder" to c.sortOrder.toLong(),
                    "archived" to c.archived,
                )
            },
            fromFields = fields@{ id, m ->
                val name = m.string("name") ?: return@fields null
                CategoryEntity(
                    id = id,
                    name = name,
                    emoji = m.string("emoji").orEmpty(),
                    colorArgb = m.number("colorArgb") ?: 0L,
                    type = m.string("type") ?: TxType.EXPENSE.name,
                    sortOrder = (m.number("sortOrder") ?: 0L).toInt(),
                    archived = m.bool("archived") ?: false,
                )
            },
            upsertLocal = { db.categoryDao().upsert(it) },
            deleteLocal = { id ->
                db.categoryDao().getAll().find { it.id == id }?.let { db.categoryDao().delete(it) }
            },
            beforeFirstApply = { remoteIds -> adoptCategories(remoteIds) },
        )

        mirrors += Mirror(
            name = "transactions",
            localList = { db.transactionDao().getAll() },
            keyOf = { it.id },
            toFields = { t ->
                buildMap {
                    put("amountMinor", t.amountMinor)
                    put("type", t.type)
                    put("categoryId", t.categoryId)
                    put("note", t.note)
                    put("dateEpochDay", t.dateEpochDay)
                    put("createdAt", t.createdAt)
                    put("updatedAt", t.updatedAt)
                    t.recurringId?.let { put("recurringId", it) }
                    if (t.contributor.isNotBlank()) put("contributor", t.contributor)
                }
            },
            fromFields = fields@{ id, m ->
                TransactionEntity(
                    id = id,
                    amountMinor = m.number("amountMinor") ?: return@fields null,
                    type = m.string("type") ?: TxType.EXPENSE.name,
                    categoryId = m.string("categoryId").orEmpty(),
                    note = m.string("note").orEmpty(),
                    dateEpochDay = m.number("dateEpochDay") ?: return@fields null,
                    createdAt = m.number("createdAt") ?: 0L,
                    updatedAt = m.number("updatedAt") ?: 0L,
                    recurringId = m.string("recurringId"),
                    contributor = m.string("contributor").orEmpty(),
                )
            },
            upsertLocal = { db.transactionDao().upsert(it) },
            deleteLocal = { db.transactionDao().deleteById(it) },
        )

        mirrors += Mirror(
            name = "budgets",
            localList = { db.budgetDao().getAll() },
            keyOf = { "${it.categoryId}|${it.monthKey}" },
            toFields = { b ->
                mapOf(
                    "categoryId" to b.categoryId,
                    "monthKey" to b.monthKey,
                    "limitMinor" to b.limitMinor,
                )
            },
            fromFields = fields@{ id, m ->
                val categoryId = m.string("categoryId") ?: id.substringBefore('|')
                val monthKey = m.string("monthKey") ?: id.substringAfter('|')
                BudgetEntity(
                    categoryId = categoryId,
                    monthKey = monthKey,
                    limitMinor = m.number("limitMinor") ?: return@fields null,
                )
            },
            upsertLocal = { db.budgetDao().upsert(it) },
            deleteLocal = { id ->
                db.budgetDao().delete(id.substringBefore('|'), id.substringAfter('|'))
            },
        )

        mirrors += Mirror(
            name = "recurring",
            localList = { db.recurringDao().getAll() },
            keyOf = { it.id },
            toFields = { r ->
                buildMap {
                    put("amountMinor", r.amountMinor)
                    put("type", r.type)
                    put("categoryId", r.categoryId)
                    put("note", r.note)
                    put("dayOfMonth", r.dayOfMonth.toLong())
                    put("startEpochDay", r.startEpochDay)
                    put("active", r.active)
                    r.lastGeneratedMonthKey?.let { put("lastGeneratedMonthKey", it) }
                    if (r.contributor.isNotBlank()) put("contributor", r.contributor)
                }
            },
            fromFields = fields@{ id, m ->
                RecurringEntity(
                    id = id,
                    amountMinor = m.number("amountMinor") ?: return@fields null,
                    type = m.string("type") ?: TxType.EXPENSE.name,
                    categoryId = m.string("categoryId").orEmpty(),
                    note = m.string("note").orEmpty(),
                    dayOfMonth = (m.number("dayOfMonth") ?: 1L).toInt(),
                    startEpochDay = m.number("startEpochDay") ?: 0L,
                    lastGeneratedMonthKey = m.string("lastGeneratedMonthKey"),
                    active = m.bool("active") ?: true,
                    contributor = m.string("contributor").orEmpty(),
                )
            },
            upsertLocal = { db.recurringDao().upsert(it) },
            deleteLocal = { db.recurringDao().deleteById(it) },
        )

        mirrors += Mirror(
            name = "chat_messages",
            localList = { db.chatDao().getAll() },
            keyOf = { it.id },
            toFields = { c ->
                mapOf(
                    "author" to c.author,
                    "text" to c.text,
                    "createdAt" to c.createdAt,
                )
            },
            fromFields = fields@{ id, m ->
                ChatMessageEntity(
                    id = id,
                    author = m.string("author") ?: return@fields null,
                    text = m.string("text") ?: return@fields null,
                    createdAt = m.number("createdAt") ?: 0L,
                )
            },
            upsertLocal = { db.chatDao().upsert(it) },
            deleteLocal = { db.chatDao().deleteById(it) },
        )

        mirrors += Mirror(
            name = "chat_attachments",
            localList = { db.chatAttachmentDao().getAll() },
            keyOf = { it.id },
            toFields = { a ->
                buildMap {
                    put("messageId", a.messageId)
                    put("kind", a.kind)
                    put("name", a.name)
                    put("mime", a.mime)
                    put("sizeBytes", a.sizeBytes)
                    a.remoteUrl?.let { put("remoteUrl", it) }
                    put("descriptionMarkdown", a.descriptionMarkdown)
                    put("createdAt", a.createdAt)
                    put("expiresAt", a.expiresAt)
                    put("expired", a.expired)
                    if (a.uploadedBy.isNotBlank()) put("uploadedBy", a.uploadedBy)
                }
            },
            fromFields = fields@{ id, m ->
                ChatAttachmentEntity(
                    id = id,
                    messageId = m.string("messageId") ?: return@fields null,
                    kind = m.string("kind") ?: "FILE",
                    name = m.string("name") ?: return@fields null,
                    mime = m.string("mime").orEmpty(),
                    sizeBytes = m.number("sizeBytes") ?: 0L,
                    localPath = null,
                    remoteUrl = m.string("remoteUrl"),
                    descriptionMarkdown = m.string("descriptionMarkdown").orEmpty(),
                    extractedText = "",
                    createdAt = m.number("createdAt") ?: 0L,
                    expiresAt = m.number("expiresAt") ?: 0L,
                    expired = m.bool("expired") ?: false,
                    uploadedBy = m.string("uploadedBy").orEmpty(),
                )
            },
            upsertLocal = { incoming ->
                val existing = db.chatAttachmentDao().getById(incoming.id)
                db.chatAttachmentDao().upsert(
                    incoming.copy(
                        localPath = existing?.localPath ?: incoming.localPath,
                        extractedText = existing?.extractedText?.ifBlank { incoming.extractedText }
                            ?: incoming.extractedText,
                    ),
                )
            },
            deleteLocal = { id -> db.chatAttachmentDao().deleteById(id) },
        )

        mirrors += Mirror(
            name = "shared_memories",
            localList = { db.memoryEntryDao().getShared() },
            keyOf = { it.id },
            toFields = { memoryFields(it) },
            fromFields = fields@{ id, m ->
                memoryFromFields(id, m, scope = "PARTAGEE", ownerUid = "")
            },
            upsertLocal = { db.memoryEntryDao().upsert(it) },
            deleteLocal = { id ->
                db.memoryEntryDao().getById(id)?.let { db.memoryEntryDao().deleteById(it.id) }
            },
        )

        // Mémoire personnelle : collection privée users/{uid}/assistant_memories.
        val uid = auth.currentUser?.uid
        if (!uid.isNullOrBlank()) {
            mirrors += Mirror(
                name = "assistant_memories_private",
                localList = { db.memoryEntryDao().getPrivate(uid) },
                keyOf = { it.id },
                toFields = { memoryFields(it) },
                fromFields = fields@{ id, m ->
                    memoryFromFields(id, m, scope = "PRIVEE", ownerUid = uid)
                },
                upsertLocal = { db.memoryEntryDao().upsert(it) },
                deleteLocal = { id ->
                    db.memoryEntryDao().getById(id)?.let { db.memoryEntryDao().deleteById(it.id) }
                },
                collectionPath = firestore.collection("users").document(uid).collection("assistant_memories"),
            )
        }

        mirrors += Mirror(
            name = "meal_plans",
            localList = { db.mealPlanDao().getAll() },
            keyOf = { it.id },
            toFields = { m ->
                mapOf(
                    "dayOfWeek" to m.dayOfWeek.toLong(),
                    "slot" to m.slot,
                    "title" to m.title,
                    "note" to m.note,
                )
            },
            fromFields = fields@{ id, m ->
                MealPlanEntity(
                    id = id,
                    dayOfWeek = (m.number("dayOfWeek") ?: 1L).toInt(),
                    slot = m.string("slot") ?: return@fields null,
                    title = m.string("title") ?: return@fields null,
                    note = m.string("note").orEmpty(),
                )
            },
            upsertLocal = { db.mealPlanDao().upsert(it) },
            deleteLocal = { db.mealPlanDao().deleteById(it) },
        )

        mirrors += Mirror(
            name = "grocery_items",
            localList = { db.groceryDao().getAll() },
            keyOf = { it.id },
            toFields = { g ->
                mapOf(
                    "aisle" to g.aisle,
                    "name" to g.name,
                    "quantityLabel" to g.quantityLabel,
                    "perMealLabel" to g.perMealLabel,
                    "unitPriceMinor" to g.unitPriceMinor,
                    "estimatedTotalMinor" to g.estimatedTotalMinor,
                    "actualTotalMinor" to g.actualTotalMinor,
                    "checked" to g.checked,
                    "note" to g.note,
                    "sortOrder" to g.sortOrder.toLong(),
                )
            },
            fromFields = fields@{ id, m ->
                GroceryItemEntity(
                    id = id,
                    aisle = m.string("aisle") ?: "Produits divers",
                    name = m.string("name") ?: return@fields null,
                    quantityLabel = m.string("quantityLabel").orEmpty(),
                    perMealLabel = m.string("perMealLabel").orEmpty(),
                    unitPriceMinor = m.number("unitPriceMinor") ?: 0L,
                    estimatedTotalMinor = m.number("estimatedTotalMinor") ?: 0L,
                    actualTotalMinor = m.number("actualTotalMinor") ?: 0L,
                    checked = m.bool("checked") ?: false,
                    note = m.string("note").orEmpty(),
                    sortOrder = (m.number("sortOrder") ?: 0L).toInt(),
                )
            },
            upsertLocal = { db.groceryDao().upsert(it) },
            deleteLocal = { db.groceryDao().deleteById(it) },
        )
    }

    private fun memoryFields(entry: MemoryEntryEntity): Map<String, Any?> = buildMap {
        put("category", entry.category)
        put("title", entry.title)
        put("summary", entry.summary)
        put("detailsMarkdown", entry.detailsMarkdown)
        put("source", entry.source)
        put("createdBy", entry.createdBy)
        put("updatedBy", entry.updatedBy)
        put("createdAt", entry.createdAt)
        put("updatedAt", entry.updatedAt)
        put("pinned", entry.pinned)
    }

    private fun memoryFromFields(
        id: String,
        m: Map<String, Any?>,
        scope: String,
        ownerUid: String,
    ): MemoryEntryEntity? {
        val title = m.string("title") ?: return null
        return MemoryEntryEntity(
            id = id,
            scope = scope,
            ownerUid = ownerUid,
            createdBy = m.string("createdBy").orEmpty(),
            updatedBy = m.string("updatedBy").orEmpty(),
            category = m.string("category") ?: "Autres",
            title = title,
            summary = m.string("summary").orEmpty(),
            detailsMarkdown = m.string("detailsMarkdown").orEmpty(),
            source = m.string("source") ?: "manual",
            createdAt = m.number("createdAt") ?: 0L,
            updatedAt = m.number("updatedAt") ?: 0L,
            pinned = m.bool("pinned") ?: false,
        )
    }

    /**
     * À la première connexion, si le compte distant contient déjà des catégories,
     * on abandonne les catégories par défaut créées localement (celles qui ne
     * sont utilisées par aucune transaction) pour éviter les doublons.
     */
    private suspend fun adoptCategories(remoteIds: Set<String>) {
        if (remoteIds.isEmpty()) return
        val used = db.transactionDao().getAll().map { it.categoryId }.toSet() +
            db.recurringDao().getAll().map { it.categoryId }
        db.categoryDao().getAll()
            .filter { it.id !in remoteIds && it.id !in used }
            .forEach { db.categoryDao().delete(it) }
    }

    // -------------------------------------------------------------- un miroir

    private inner class Mirror<E>(
        val name: String,
        val localList: suspend () -> List<E>,
        val keyOf: (E) -> String,
        val toFields: (E) -> Map<String, Any?>,
        val fromFields: (String, Map<String, Any?>) -> E?,
        val upsertLocal: suspend (E) -> Unit,
        val deleteLocal: suspend (String) -> Unit,
        val beforeFirstApply: suspend (Set<String>) -> Unit = {},
        val collectionPath: CollectionReference? = null,
    ) {

        val collection: CollectionReference
            get() = collectionPath
                ?: firestore.collection("households").document(household).collection(name)

        fun listen() {
            listeners += collection.addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                scope.launch {
                    mutex.withLock {
                        if (name !in firstSnapshotDone) {
                            beforeFirstApply(snapshot.documents.map { it.id }.toSet())
                        }
                        val previous = remoteState.getOrPut(name) { mutableMapOf() }
                        val current = mutableMapOf<String, Map<String, Any?>>()
                        snapshot.documents.forEach { doc ->
                            val fields = doc.data ?: emptyMap()
                            current[doc.id] = fields
                            fromFields(doc.id, fields)?.let { upsertLocal(it) }
                        }
                        (previous.keys - current.keys).forEach { deleteLocal(it) }
                        previous.clear()
                        previous.putAll(current)
                        firstSnapshotDone += name
                        ready += name
                    }
                }
            }
        }

        suspend fun push() {
            val (toUpsert, toDelete) = mutex.withLock {
                if (name !in ready) return
                val remote = remoteState[name] ?: return
                val local = localList().associateBy { keyOf(it) }
                val upserts = local.mapNotNull { (id, entity) ->
                    val fields = toFields(entity)
                    if (remote[id] != fields) id to fields else null
                }
                val deletes = (remote.keys - local.keys).toList()
                upserts to deletes
            }

            if (toUpsert.isEmpty() && toDelete.isEmpty()) return

            val succeededUpserts = mutableListOf<Pair<String, Map<String, Any?>>>()
            for ((id, fields) in toUpsert) {
                if (!started || !isSignedIn()) break
                try {
                    collection.document(id).set(fields).await()
                    succeededUpserts += id to fields
                } catch (e: Exception) {
                    Log.w(TAG, "Échec envoi $name/$id : ${e.message}")
                }
            }

            val succeededDeletes = mutableListOf<String>()
            for (id in toDelete) {
                if (!started || !isSignedIn()) break
                try {
                    collection.document(id).delete().await()
                    succeededDeletes += id
                } catch (e: Exception) {
                    Log.w(TAG, "Échec suppression $name/$id : ${e.message}")
                }
            }

            if (succeededUpserts.isEmpty() && succeededDeletes.isEmpty()) return
            mutex.withLock {
                if (!started) return
                val remote = remoteState[name] ?: return
                succeededUpserts.forEach { (id, fields) -> remote[id] = fields }
                succeededDeletes.forEach { id -> remote.remove(id) }
            }
        }
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(
                    task.exception ?: IllegalStateException("Échec de la synchronisation Firebase"),
                )
            }
        }
    }

    private fun Map<String, Any?>.string(key: String): String? = this[key] as? String

    private fun Map<String, Any?>.number(key: String): Long? = (this[key] as? Number)?.toLong()

    private fun Map<String, Any?>.bool(key: String): Boolean? = this[key] as? Boolean

    companion object {
        const val DEFAULT_HOUSEHOLD = "main"
        private const val TAG = "SyncRepository"
        private const val PUSH_START_DELAY_MS = 2_500L
        private const val PUSH_INTERVAL_MS = 4_000L
    }
}

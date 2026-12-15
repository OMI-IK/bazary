package mg.bazary.budget.data.sync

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
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.db.RecurringEntity
import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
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
class SyncRepository(private val db: BazaryDatabase) {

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
        pushJob = scope.launch {
            delay(PUSH_START_DELAY_MS)
            while (isActive && isSignedIn()) {
                mutex.withLock {
                    mirrors.forEach { it.push() }
                }
                delay(PUSH_INTERVAL_MS)
            }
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
    ) {

        val collection: CollectionReference
            get() = firestore.collection("households").document(household).collection(name)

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
            if (name !in ready) return
            val remote = remoteState[name] ?: return
            val local = localList().associateBy { keyOf(it) }
            local.forEach { (id, entity) ->
                val fields = toFields(entity)
                if (remote[id] != fields) {
                    collection.document(id).set(fields).await()
                    remote[id] = fields
                }
            }
            (remote.keys - local.keys).toList().forEach { id ->
                collection.document(id).delete().await()
                remote.remove(id)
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
        private const val PUSH_START_DELAY_MS = 2_500L
        private const val PUSH_INTERVAL_MS = 4_000L
    }
}

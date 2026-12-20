package mg.bazary.budget.data.repo

import kotlinx.coroutines.flow.Flow
import mg.bazary.budget.data.db.MemoryEntryDao
import mg.bazary.budget.data.db.MemoryEntryEntity
import java.util.UUID

object MemoryScope {
    const val PRIVATE = "PRIVEE"
    const val SHARED = "PARTAGEE"
}

val MemoryCategories = listOf(
    "Profil",
    "Préférences",
    "Foyer",
    "Finances",
    "Projets",
    "Documents",
    "Autres",
)

/** Brouillon de souvenir proposé par l'extraction automatique ou l'import. */
data class MemoryDraft(
    val category: String = "Autres",
    val title: String,
    val summary: String = "",
    val detailsMarkdown: String = "",
    val scope: String = MemoryScope.PRIVATE,
    val pinned: Boolean = false,
)

/**
 * Mémoire durable de l'assistant :
 * - PRIVEE : propre à un compte (UID), synchronisée sur ses appareils ;
 * - PARTAGEE : mémoire du foyer, visible et modifiable par tous les membres.
 */
class MemoryRepository(private val dao: MemoryEntryDao) {

    fun observePrivate(ownerUid: String): Flow<List<MemoryEntryEntity>> = dao.observePrivate(ownerUid)

    fun observeShared(): Flow<List<MemoryEntryEntity>> = dao.observeShared()

    suspend fun getPrivate(ownerUid: String): List<MemoryEntryEntity> = dao.getPrivate(ownerUid)

    suspend fun getShared(): List<MemoryEntryEntity> = dao.getShared()

    suspend fun getAll(): List<MemoryEntryEntity> = dao.getAll()

    suspend fun get(id: String): MemoryEntryEntity? = dao.getById(id)

    suspend fun save(
        id: String? = null,
        scope: String,
        ownerUid: String,
        category: String,
        title: String,
        summary: String,
        detailsMarkdown: String,
        source: String = "manual",
        actor: String = "",
        pinned: Boolean = false,
    ): MemoryEntryEntity {
        val now = System.currentTimeMillis()
        val existing = id?.let { dao.getById(it) }
        val normalizedScope = if (scope == MemoryScope.SHARED) MemoryScope.SHARED else MemoryScope.PRIVATE
        val normalizedCategory = MemoryCategories.firstOrNull { it.equals(category.trim(), ignoreCase = true) }
            ?: "Autres"
        val entry = MemoryEntryEntity(
            id = existing?.id ?: id ?: UUID.randomUUID().toString(),
            scope = normalizedScope,
            ownerUid = if (normalizedScope == MemoryScope.PRIVATE) ownerUid else "",
            createdBy = existing?.createdBy?.ifBlank { actor } ?: actor,
            updatedBy = actor.ifBlank { existing?.updatedBy.orEmpty() },
            category = normalizedCategory,
            title = title.trim().take(120).ifBlank { "Sans titre" },
            summary = summary.trim().take(400),
            detailsMarkdown = detailsMarkdown.trim().take(12_000),
            source = existing?.source ?: source,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            pinned = pinned,
        )
        dao.upsert(entry)
        return entry
    }

    suspend fun delete(id: String) = dao.deleteById(id)

    suspend fun clearPrivate(ownerUid: String) = dao.clearPrivate(ownerUid)

    /**
     * Fusionne des souvenirs proposés par l'IA : si un souvenir du même titre
     * existe déjà (même portée et même propriétaire), il est mis à jour.
     */
    suspend fun mergeDrafts(
        drafts: List<MemoryDraft>,
        ownerUid: String,
        actor: String,
        allowShared: Boolean,
        source: String,
    ): Int {
        var changed = 0
        for (draft in drafts) {
            val title = draft.title.trim()
            if (title.isEmpty()) continue
            val scope = if (allowShared && draft.scope == MemoryScope.SHARED) {
                MemoryScope.SHARED
            } else {
                MemoryScope.PRIVATE
            }
            val existingList = if (scope == MemoryScope.SHARED) dao.getShared() else dao.getPrivate(ownerUid)
            val existing = existingList.firstOrNull { it.title.equals(title, ignoreCase = true) }
            save(
                id = existing?.id,
                scope = scope,
                ownerUid = ownerUid,
                category = draft.category,
                title = title,
                summary = draft.summary,
                detailsMarkdown = draft.detailsMarkdown,
                source = source,
                actor = actor,
                pinned = draft.pinned || (existing?.pinned ?: false),
            )
            changed++
        }
        return changed
    }

    /** Bloc injecté dans le prompt système de l'assistant. */
    fun promptBlock(entries: List<MemoryEntryEntity>): String {
        if (entries.isEmpty()) return ""
        val grouped = entries.groupBy { it.category }
        return buildString {
            MemoryCategories.forEach { category ->
                val list = grouped[category].orEmpty()
                if (list.isNotEmpty()) {
                    appendLine("### $category")
                    list.forEach { entry ->
                        append("- ${entry.title}")
                        if (entry.summary.isNotBlank()) append(" : ${entry.summary}")
                        if (entry.detailsMarkdown.isNotBlank()) {
                            append("\n  ${entry.detailsMarkdown.replace("\n", "\n  ")}")
                        }
                        appendLine()
                    }
                }
            }
        }.trim()
    }

    /** Export Markdown lisible (une section par catégorie, un titre par souvenir). */
    suspend fun exportMarkdown(scope: String, ownerUid: String, householdName: String): String {
        val entries = if (scope == MemoryScope.SHARED) dao.getShared() else dao.getPrivate(ownerUid)
        val label = if (scope == MemoryScope.SHARED) "Foyer — $householdName" else "Mémoire personnelle"
        val builder = StringBuilder()
        builder.appendLine("# Mémoire de Bazary — $label")
        builder.appendLine()
        MemoryCategories.forEach { category ->
            val list = entries.filter { it.category == category }
            if (list.isEmpty()) return@forEach
            builder.appendLine("## $category")
            builder.appendLine()
            list.forEach { entry ->
                builder.appendLine("### ${entry.title}")
                if (entry.pinned) builder.appendLine("<!-- épinglé -->")
                builder.appendLine("<!-- résumé -->")
                builder.appendLine(entry.summary.replace("\n", " "))
                builder.appendLine("<!-- détails -->")
                if (entry.detailsMarkdown.isNotBlank()) {
                    builder.appendLine(entry.detailsMarkdown)
                }
                builder.appendLine()
            }
        }
        return builder.toString()
    }

    /**
     * Importe un Markdown exporté par Bazary (ou écrit à la main :
     * `## Catégorie`, `### Titre`, puis résumé et détails).
     */
    suspend fun importMarkdown(
        markdown: String,
        scope: String,
        ownerUid: String,
        actor: String,
        replace: Boolean = false,
    ): Int {
        val drafts = parseMarkdown(markdown)
        if (drafts.isEmpty()) return 0
        val existingList = if (scope == MemoryScope.SHARED) dao.getShared() else dao.getPrivate(ownerUid)
        if (replace) {
            existingList.forEach { dao.deleteById(it.id) }
        }
        var imported = 0
        for (draft in drafts) {
            val existing = if (replace) null else existingList.firstOrNull {
                it.title.equals(draft.title, ignoreCase = true) && it.category == draft.category
            }
            save(
                id = existing?.id,
                scope = scope,
                ownerUid = ownerUid,
                category = draft.category,
                title = draft.title,
                summary = draft.summary,
                detailsMarkdown = draft.detailsMarkdown,
                source = "import",
                actor = actor,
                pinned = draft.pinned,
            )
            imported++
        }
        return imported
    }

    /** Octets UTF-8 du Markdown exporté (pour partage via FileProvider). */
    fun parseMarkdown(markdown: String): List<MemoryDraft> {
        val drafts = mutableListOf<MemoryDraft>()
        var category = "Autres"
        var title: String? = null
        var pinned = false
        var hasMarkers = false
        var mode = "summary"
        val summaryLines = mutableListOf<String>()
        val detailsLines = mutableListOf<String>()
        val body = mutableListOf<String>()

        fun flush() {
            val currentTitle = title?.trim().orEmpty()
            if (currentTitle.isNotEmpty()) {
                val summary: String
                val details: String
                if (hasMarkers) {
                    summary = summaryLines.joinToString(" ").trim()
                    details = detailsLines.joinToString("\n").trim()
                } else {
                    val content = body.dropWhile { it.isBlank() }
                    summary = content.firstOrNull()?.trim().orEmpty()
                    details = content.drop(1).joinToString("\n").trim()
                }
                drafts += MemoryDraft(
                    category = MemoryCategories.firstOrNull { it.equals(category, true) } ?: "Autres",
                    title = currentTitle,
                    summary = summary,
                    detailsMarkdown = details,
                    pinned = pinned,
                )
            }
            title = null
            pinned = false
            hasMarkers = false
            mode = "summary"
            summaryLines.clear()
            detailsLines.clear()
            body.clear()
        }

        markdown.lineSequence().forEach { line ->
            when {
                line.startsWith("### ") -> {
                    flush()
                    title = line.removePrefix("### ").trim()
                }
                line.startsWith("## ") -> {
                    flush()
                    category = line.removePrefix("## ").trim()
                }
                line.trim() == "<!-- épinglé -->" -> pinned = true
                line.trim() == "<!-- résumé -->" -> {
                    hasMarkers = true
                    mode = "summary"
                }
                line.trim() == "<!-- détails -->" -> {
                    hasMarkers = true
                    mode = "details"
                }
                title != null -> {
                    if (!hasMarkers) {
                        body += line
                    } else if (mode == "summary") {
                        summaryLines += line
                    } else {
                        detailsLines += line
                    }
                }
            }
        }
        flush()
        return drafts
    }
}

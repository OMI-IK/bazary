package mg.bazary.budget.data.attachments

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mg.bazary.budget.ai.MediaDescriber
import mg.bazary.budget.data.prefs.AssistantHistoryRepository
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.data.prefs.SettingsRepository
import mg.bazary.budget.data.repo.ChatAttachmentRepository
import mg.bazary.budget.data.repo.MemoryRepository
import mg.bazary.budget.data.repo.MemoryScope
import java.io.File

/**
 * Traite les pièces jointes éphémères (description Markdown, rangement en
 * mémoire) et nettoie les binaires expirés. Les binaires restent locaux au
 * téléphone émetteur ; seuls les métadonnées et descriptions Markdown sont
 * synchronisés via Firestore.
 */
class AttachmentManager(
    context: Context,
    private val chatAttachmentRepository: ChatAttachmentRepository,
    private val memoryRepository: MemoryRepository,
    private val assistantHistoryRepository: AssistantHistoryRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaDescriber: MediaDescriber = MediaDescriber(),
) {
    private val appContext = context.applicationContext

    private fun currentUid(): String = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

    /**
     * Analyse une pièce jointe du chat en arrière-plan : extraction de texte,
     * description Markdown par le modèle vision et mémorisation éventuelle.
     * Le binaire reste local au téléphone émetteur (forfait Firebase Spark).
     */
    suspend fun processChatAttachment(id: String): Unit = withContext(Dispatchers.IO) {
        val entity = chatAttachmentRepository.get(id) ?: return@withContext
        val settings = settingsRepository.current()
        val file = entity.localPath?.let { File(it) }?.takeIf { it.exists() }
        var extractedText = entity.extractedText
        var description = entity.descriptionMarkdown

        if (file != null && description.isBlank()) {
            val extracted = if (extractedText.isBlank()) {
                AttachmentStore.extractText(appContext, file, entity.mime, entity.name)
            } else {
                extractedText
            }
            extractedText = extracted
            val visionImages = AttachmentStore.visionSources(
                appContext,
                file,
                entity.mime,
                entity.name,
                extracted,
            )
            var handledByVision = false
            if (visionImages.isNotEmpty() && settings.groqApiKey.isNotBlank()) {
                val insight = runCatching {
                    mediaDescriber.describe(
                        apiKey = settings.groqApiKey,
                        visionModel = settings.visionModel,
                        images = visionImages,
                        fileName = entity.name,
                        mime = entity.mime,
                        extractedText = extracted,
                        defaultScope = if (settings.shareHouseholdInfo) MemoryScope.SHARED else MemoryScope.PRIVATE,
                    )
                }.getOrNull()
                if (insight != null) {
                    handledByVision = true
                    description = insight.descriptionMarkdown
                    if (insight.extractedText.isNotBlank()) extractedText = insight.extractedText
                    if (settings.rememberPhotoInfo && insight.memoryWorthy) {
                        rememberMediaInsight(
                            insight = insight,
                            settings = settings,
                            fallbackTitle = entity.name,
                        )
                    }
                }
            }

            if (!handledByVision) {
                description = when {
                    extractedText.isNotBlank() -> "**${entity.name}**\n\n${extractedText.take(1800)}"
                    else -> "Pièce jointe : **${entity.name}** (${entity.mime.ifBlank { entity.kind.lowercase() }})"
                }
                if (extractedText.length > 20 && settings.rememberPhotoInfo) {
                    val scope = if (settings.shareHouseholdInfo) MemoryScope.SHARED else MemoryScope.PRIVATE
                    val insight = MediaInsight(
                        descriptionMarkdown = description,
                        extractedText = extractedText,
                        memoryWorthy = true,
                        category = "Documents",
                        title = entity.name.substringBeforeLast('.').take(60),
                        summary = extractedText.lineSequence().firstOrNull().orEmpty().trim().take(180),
                        scope = scope,
                    )
                    rememberMediaInsight(insight, settings, fallbackTitle = entity.name)
                }
            }
        }

        if (description.isBlank() && extractedText.isNotBlank()) {
            description = "**${entity.name}**\n\n${extractedText.take(1800)}"
        }
        val latest = chatAttachmentRepository.get(id) ?: entity
        chatAttachmentRepository.upsert(
            latest.copy(
                descriptionMarkdown = description,
                extractedText = extractedText,
            ),
        )
    }

    /** Taille des binaires du chat encore présents sur ce téléphone, et part de plus de 7 jours. */
    suspend fun localMediaUsage(now: Long = System.currentTimeMillis()): MediaUsage {
        var total = 0L
        var old = 0L
        var totalCount = 0
        var oldCount = 0
        chatAttachmentRepository.getAll().forEach { attachment ->
            val file = attachment.localPath?.let { File(it) }?.takeIf { it.exists() } ?: return@forEach
            val size = file.length()
            total += size
            totalCount++
            if (attachment.createdAt <= now - AttachmentPolicy.CHAT_TTL_MS) {
                old += size
                oldCount++
            }
        }
        return MediaUsage(
            totalBytes = total,
            oldBytes = old,
            totalCount = totalCount,
            oldCount = oldCount,
        )
    }

    /**
     * Supprime les binaires du chat conservés sur ce téléphone (tous si
     * [olderThanMs] vaut 0, sinon ceux de plus de [olderThanMs]) ; les messages,
     * descriptions Markdown et textes extraits sont conservés.
     */
    suspend fun cleanLocalMedia(
        olderThanMs: Long = AttachmentPolicy.CHAT_TTL_MS,
        now: Long = System.currentTimeMillis(),
    ): Int {
        var removed = 0
        chatAttachmentRepository.getAll().forEach { attachment ->
            val path = attachment.localPath ?: return@forEach
            if (olderThanMs > 0 && attachment.createdAt > now - olderThanMs) return@forEach
            AttachmentStore.deleteFile(path)
            chatAttachmentRepository.upsert(attachment.copy(localPath = null))
            removed++
        }
        return removed
    }

    /** Fichiers audio temporaires de la dictée Whisper (jamais conservés). */
    private fun cleanupVoiceCache(now: Long) {
        File(appContext.cacheDir, "voice").listFiles().orEmpty().forEach { file ->
            if (now - file.lastModified() > 60L * 60L * 1000L) file.delete()
        }
    }

    suspend fun rememberMediaInsight(
        insight: MediaInsight,
        settings: AppSettings,
        fallbackTitle: String,
    ) {
        val scope = if (settings.shareHouseholdInfo && insight.scope == MemoryScope.SHARED) {
            MemoryScope.SHARED
        } else {
            MemoryScope.PRIVATE
        }
        val user = FirebaseAuth.getInstance().currentUser
        val actor = settings.myName.ifBlank {
            user?.displayName?.takeIf { it.isNotBlank() }
                ?: user?.email?.takeIf { it.isNotBlank() }
                ?: "Moi"
        }
        val summary = insight.summary.ifBlank {
            insight.descriptionMarkdown.lineSequence().firstOrNull().orEmpty().take(180)
        }
        memoryRepository.save(
            scope = scope,
            ownerUid = currentUid(),
            category = insight.category,
            title = insight.title.ifBlank { fallbackTitle.substringBeforeLast('.').take(60) },
            summary = summary,
            detailsMarkdown = insight.descriptionMarkdown.take(6000),
            source = "media",
            actor = actor,
        )
    }

    /**
     * Nettoie les pièces jointes expirées (assistant : 24 h, métadonnées du chat :
     * 7 jours) et les orphelins. Le binaire du chat conservé sur le téléphone de
     * l'émetteur n'est jamais supprimé automatiquement : à l'échéance des 7 jours,
     * seules les copies partagées/cloud et le drapeau `expired` le sont ; la
     * description Markdown reste disponible pour tous.
     */
    suspend fun purgeExpired(now: Long = System.currentTimeMillis()) {
        val attachments = chatAttachmentRepository.getAll()
        for (attachment in attachments) {
            val localExists = attachment.localPath?.let { File(it).exists() } == true
            val reachedTtl = attachment.expiresAt <= now
            if (localExists) {
                // Média de l'émetteur : conservé sans date de suppression.
                if (reachedTtl && (!attachment.expired || attachment.remoteUrl != null)) {
                    chatAttachmentRepository.upsert(
                        attachment.copy(expired = true, remoteUrl = null),
                    )
                }
            } else {
                // Pas de binaire local (autre téléphone ou fichier disparu).
                val shouldExpire = reachedTtl && !attachment.expired
                if (shouldExpire || attachment.localPath != null) {
                    chatAttachmentRepository.upsert(
                        attachment.copy(
                            expired = attachment.expired || reachedTtl,
                            localPath = null,
                            remoteUrl = if (attachment.expired || reachedTtl) null else attachment.remoteUrl,
                        ),
                    )
                }
            }
        }

        assistantHistoryRepository.expireAttachments(now)

        val nowPaths = chatAttachmentRepository.getAll().mapNotNull { it.localPath }.toSet()
        AttachmentStore.chatDir(appContext).listFiles().orEmpty().forEach { file ->
            if (file.absolutePath !in nowPaths && now - file.lastModified() > AttachmentPolicy.ASSISTANT_TTL_MS) {
                file.delete()
            }
        }

        val assistantPaths = assistantHistoryRepository.load()
            .flatMap { it.attachments }
            .filter { !it.expired }
            .mapNotNull { it.localPath }
            .toSet()
        AttachmentStore.assistantDir(appContext).listFiles().orEmpty().forEach { file ->
            if (file.absolutePath !in assistantPaths && now - file.lastModified() > AttachmentPolicy.ASSISTANT_TTL_MS) {
                file.delete()
            }
        }

        AttachmentStore.pendingDir(appContext).listFiles().orEmpty().forEach { file ->
            if (now - file.lastModified() > 60L * 60L * 1000L) file.delete()
        }
        File(appContext.cacheDir, "pdf_pages").listFiles().orEmpty().forEach { file ->
            if (now - file.lastModified() > 60L * 60L * 1000L) file.delete()
        }
        cleanupVoiceCache(now)
    }
}

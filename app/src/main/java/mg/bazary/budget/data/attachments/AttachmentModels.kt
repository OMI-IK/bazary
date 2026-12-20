package mg.bazary.budget.data.attachments

import java.util.UUID

object AttachmentPolicy {
    const val KIND_IMAGE = "IMAGE"
    const val KIND_FILE = "FILE"

    /**
     * Règle des 7 jours du chat : à l'échéance, les copies partagées/cloud et le
     * drapeau `expired` sont retirés, mais le binaire local conservé sur le
     * téléphone de l'émetteur reste disponible.
     */
    const val CHAT_TTL_MS = 7L * 24L * 60L * 60L * 1000L

    /** Durée de vie des binaires : 24 h pour l'assistant (stockage local uniquement). */
    const val ASSISTANT_TTL_MS = 24L * 60L * 60L * 1000L

    const val MAX_BYTES = 5L * 1024L * 1024L
    const val MAX_FILES_PER_MESSAGE = 3
    const val IMAGE_MAX_DIMENSION = 1280
    const val IMAGE_QUALITY = 82
}

/** Espace occupé par les binaires locaux des pièces jointes du chat. */
data class MediaUsage(
    val totalBytes: Long = 0L,
    val oldBytes: Long = 0L,
    val totalCount: Int = 0,
    val oldCount: Int = 0,
)

/** Pièce jointe en cours de rédaction dans un composer. */
data class PendingAttachment(
    val id: String = UUID.randomUUID().toString(),
    val kind: String,
    val name: String,
    val mime: String,
    val sizeBytes: Long,
    val localPath: String,
)

/** Pièce jointe d'un message de l'assistant (24 h, local uniquement). */
data class AssistantAttachment(
    val id: String,
    val kind: String,
    val name: String,
    val mime: String,
    val sizeBytes: Long = 0L,
    val localPath: String? = null,
    val extractedText: String = "",
    val descriptionMarkdown: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = createdAt + AttachmentPolicy.ASSISTANT_TTL_MS,
    val expired: Boolean = false,
)

/** Résultat de la description d'un média par le modèle vision. */
data class MediaInsight(
    val descriptionMarkdown: String,
    val extractedText: String = "",
    val memoryWorthy: Boolean = false,
    val category: String = "Autres",
    val title: String = "",
    val summary: String = "",
    val scope: String = "PRIVEE",
)

class AttachmentTooLargeException(limitMb: Int) :
    Exception("Fichier trop volumineux (maximum $limitMb Mo).")

class UnsupportedAttachmentException(message: String) : Exception(message)

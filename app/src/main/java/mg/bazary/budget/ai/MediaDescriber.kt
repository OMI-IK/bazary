package mg.bazary.budget.ai

import mg.bazary.budget.data.attachments.AttachmentStore
import mg.bazary.budget.data.attachments.MediaInsight
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Demande au modèle vision une description Markdown du média, ainsi que les
 * informations utiles à retenir en mémoire (portée privée ou partagée).
 */
class MediaDescriber(
    private val client: GroqClient = GroqClient(),
) {
    suspend fun describe(
        apiKey: String,
        visionModel: String,
        images: List<File>,
        fileName: String,
        mime: String,
        extractedText: String = "",
        defaultScope: String = "PRIVEE",
        userQuestion: String? = null,
    ): MediaInsight {
        val prompt = buildString {
            appendLine("Tu analyses une pièce jointe envoyée dans l'application familiale Bazary.")
            appendLine("Nom du fichier : $fileName (type $mime).")
            if (extractedText.isNotBlank()) {
                appendLine("Texte déjà extrait du fichier :")
                appendLine(extractedText.take(6000))
            }
            if (!userQuestion.isNullOrBlank()) {
                appendLine("Question de l'utilisateur : $userQuestion")
            }
            appendLine()
            appendLine("Réponds STRICTEMENT en JSON valide, sans texte autour, avec ces clés :")
            appendLine("- description_markdown : description factuelle et complète en français au format Markdown (ce que montre l'image/le document, textes lisibles, montants, dates, personnes, lieux, objets ; pour un reçu : commerçant, articles, total, date).")
            appendLine("- extracted_text : texte important recopié tel quel (ou chaîne vide).")
            appendLine("- memory_worthy : true si le contenu contient une information durable utile au foyer ou à l'utilisateur (préférences, projet, document important, dépense, santé, école, voyage, etc.).")
            appendLine("- scope : \"PARTAGEE\" si l'information concerne le foyer et peut être vue par tous ses membres, sinon \"PRIVEE\".")
            appendLine("- category : une seule valeur parmi Profil, Préférences, Foyer, Finances, Projets, Documents, Autres.")
            appendLine("- title : titre court (max 8 mots) si memory_worthy, sinon chaîne vide.")
            appendLine("- summary : résumé en une phrase (max 200 caractères) si memory_worthy, sinon chaîne vide.")
        }

        val content = JSONArray()
        content.put(JSONObject().put("type", "text").put("text", prompt))
        images.take(3).forEach { image ->
            runCatching {
                val extension = image.extension.lowercase()
                val imageMime = when (extension) {
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                val dataUrl = "data:$imageMime;base64,${AttachmentStore.encodeBase64(image)}"
                content.put(
                    JSONObject()
                        .put("type", "image_url")
                        .put("image_url", JSONObject().put("url", dataUrl)),
                )
            }
        }

        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", "Tu es un assistant d'analyse de médias. Tu réponds uniquement en JSON valide."),
            )
            .put(JSONObject().put("role", "user").put("content", content))

        val response = client.complete(apiKey, visionModel, messages, null)
        val raw = response.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?.optString("content")
            .orEmpty()
            .trim()

        return parseInsight(raw, fileName, mime, extractedText, defaultScope)
    }

    fun parseInsight(
        raw: String,
        fileName: String,
        mime: String,
        extractedText: String,
        defaultScope: String,
    ): MediaInsight {
        val json = extractJsonObject(raw)
        if (json != null) {
            val description = json.optString("description_markdown").trim()
            val text = json.optString("extracted_text").trim()
            val descriptionFinal = description.ifBlank { raw.trim() }
            val category = json.optString("category").trim().ifBlank { "Autres" }
            val title = json.optString("title").trim()
            val summary = json.optString("summary").trim()
            val scope = json.optString("scope").trim().uppercase()
                .let { if (it == "PARTAGEE") "PARTAGEE" else "PRIVEE" }
            val worthy = json.optBoolean("memory_worthy", false) ||
                title.isNotBlank() || summary.isNotBlank()
            return MediaInsight(
                descriptionMarkdown = descriptionFinal,
                extractedText = text.ifBlank { extractedText },
                memoryWorthy = worthy && descriptionFinal.length > 30,
                category = category,
                title = title,
                summary = summary,
                scope = scope.ifBlank { defaultScope },
            )
        }
        val fallbackDescription = raw.trim().ifBlank {
            when {
                extractedText.isNotBlank() -> extractedText.take(1500)
                else -> "**$fileName** ($mime)"
            }
        }
        val summary = fallbackDescription.lineSequence().firstOrNull().orEmpty().take(180)
        return MediaInsight(
            descriptionMarkdown = fallbackDescription,
            extractedText = extractedText,
            memoryWorthy = fallbackDescription.length > 40,
            category = when {
                mime.startsWith("image/") -> "Autres"
                else -> "Documents"
            },
            title = fileName.substringBeforeLast('.').take(60),
            summary = summary,
            scope = defaultScope,
        )
    }

    private fun extractJsonObject(raw: String): JSONObject? {
        if (raw.isBlank()) return null
        val cleaned = raw.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        runCatching { return JSONObject(cleaned) }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            runCatching { return JSONObject(cleaned.substring(start, end + 1)) }
        }
        return null
    }
}

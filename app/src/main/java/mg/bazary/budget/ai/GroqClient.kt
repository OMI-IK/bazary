package mg.bazary.budget.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import mg.bazary.budget.BuildConfig

class GroqException(val code: Int, body: String) :
    IOException("Groq a répondu $code : ${body.take(400)}")

/** Fournisseur du jeton Firebase ID, initialisé au démarrage de l'application. */
object GroqAuthBridge {
    var idTokenProvider: (suspend () -> String?)? = null
}

/**
 * Client Groq compatible OpenAI.
 *
 * Par défaut, les requêtes passent par le proxy Cloudflare
 * (`BuildConfig.GROQ_PROXY_URL`) authentifié avec le jeton Firebase du compte
 * Google connecté : l'APK ne contient aucune clé API. Si l'utilisateur a saisi
 * sa propre clé dans les Réglages, les appels restent directs vers Groq.
 */
class GroqClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val mediaType = "application/json; charset=utf-8".toMediaType()

    private suspend fun authorization(apiKey: String): Pair<String, Boolean> {
        val personalKey = apiKey.trim()
        if (personalKey.isNotBlank()) return "Bearer $personalKey" to false
        val proxy = BuildConfig.GROQ_PROXY_URL.trim().trimEnd('/')
        if (proxy.isBlank()) {
            throw IOException("L'assistant nécessite une connexion Google ou une clé Groq personnelle.")
        }
        val token = GroqAuthBridge.idTokenProvider?.invoke()?.trim()
            ?: throw IOException("Connecte-toi avec Google pour utiliser l'assistant.")
        return "Bearer $token" to true
    }

    private fun urlFor(path: String, viaProxy: Boolean): String =
        if (viaProxy) "${BuildConfig.GROQ_PROXY_URL.trim().trimEnd('/')}$path"
        else "https://api.groq.com/openai/v1$path"

    suspend fun complete(
        apiKey: String,
        model: String,
        messages: JSONArray,
        tools: JSONArray?,
    ): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.2)
            .put("max_completion_tokens", 2048)
        if (tools != null) {
            payload.put("tools", tools)
            payload.put("tool_choice", "auto")
        }

        val (auth, viaProxy) = authorization(apiKey)
        val builder = Request.Builder()
            .url(urlFor("/chat/completions", viaProxy))
            .addHeader("Authorization", auth)
            .addHeader("Content-Type", "application/json")
        if (viaProxy) builder.addHeader("X-Bazary-Version", BuildConfig.VERSION_CODE.toString())
        val request = builder.post(payload.toString().toRequestBody(mediaType)).build()

        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GroqException(response.code, body)
            }
            try {
                JSONObject(body)
            } catch (e: Exception) {
                throw IOException("Réponse Groq illisible", e)
            }
        }
    }

    /**
     * Transcrit un fichier audio avec Whisper (whisper-large-v3-turbo).
     */
    suspend fun transcribe(
        apiKey: String,
        file: File,
        mime: String = "audio/mp4",
        model: String = "whisper-large-v3-turbo",
        language: String = "fr",
    ): String = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) {
            throw IOException("Enregistrement audio vide.")
        }
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("model", model)
            .addFormDataPart("language", language)
            .addFormDataPart("response_format", "json")
            .addFormDataPart(
                "file",
                file.name,
                file.asRequestBody(mime.toMediaType()),
            )
            .build()
        val (auth, viaProxy) = authorization(apiKey)
        val builder = Request.Builder()
            .url(urlFor("/audio/transcriptions", viaProxy))
            .addHeader("Authorization", auth)
        if (viaProxy) builder.addHeader("X-Bazary-Version", BuildConfig.VERSION_CODE.toString())
        val request = builder.post(body).build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw GroqException(response.code, raw)
            }
            runCatching { JSONObject(raw).optString("text").trim() }
                .getOrDefault("")
        }
    }
}

package mg.bazary.budget.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GroqException(val code: Int, body: String) :
    IOException("Groq a répondu $code : ${body.take(400)}")

/**
 * Client minimal pour l'API Groq (compatible OpenAI).
 * Endpoint : https://api.groq.com/openai/v1/chat/completions
 */
class GroqClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(120, TimeUnit.SECONDS)
        .build()

    private val mediaType = "application/json; charset=utf-8".toMediaType()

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

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer ${apiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(mediaType))
            .build()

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
}

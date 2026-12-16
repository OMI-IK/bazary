package mg.bazary.budget.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import mg.bazary.budget.BuildConfig
import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.currencyFor

private val Context.bazaryDataStore by preferencesDataStore(name = "bazary_settings")

private const val MEMBER_SEPARATOR = "\u001F"

data class AppSettings(
    val currencyCode: String = "MGA",
    val householdName: String = "Ny tranoko",
    val assistantEnabled: Boolean = true,
    val groqApiKey: String = BuildConfig.GROQ_API_KEY,
    val groqModel: String = "openai/gpt-oss-120b",
    val members: List<String> = emptyList(),
    val myName: String = "",
    val chatSummary: String = "",
    val chatSummaryUpTo: Long = 0L,
    val webSearchEnabled: Boolean = true,
    val chatLastReadAt: Long = 0L,
    val chatLastNotifiedAt: Long = 0L,
    val rateEurMga: Double = 0.0,
    val rateUsdMga: Double = 0.0,
    val ratesUpdatedAt: Long = 0L,
) {
    val currency: CurrencyInfo get() = currencyFor(currencyCode)
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CURRENCY = stringPreferencesKey("currency_code")
        val HOUSEHOLD = stringPreferencesKey("household_name")
        val ASSISTANT = booleanPreferencesKey("assistant_enabled")
        val GROQ_KEY = stringPreferencesKey("groq_api_key")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val MEMBERS = stringPreferencesKey("household_members")
        val MY_NAME = stringPreferencesKey("my_member_name")
        val CHAT_SUMMARY = stringPreferencesKey("chat_summary")
        val CHAT_SUMMARY_UPTO = longPreferencesKey("chat_summary_upto")
        val WEB_SEARCH = booleanPreferencesKey("web_search_enabled")
        val CHAT_LAST_READ = longPreferencesKey("chat_last_read_at")
        val CHAT_LAST_NOTIFIED = longPreferencesKey("chat_last_notified_at")
        val CHAT_CURSORS_READY = booleanPreferencesKey("chat_cursors_ready")
        val RATE_EUR_MGA = stringPreferencesKey("rate_eur_mga")
        val RATE_USD_MGA = stringPreferencesKey("rate_usd_mga")
        val RATES_UPDATED_AT = longPreferencesKey("rates_updated_at")
    }

    val settings: Flow<AppSettings> = context.bazaryDataStore.data.map { prefs ->
        AppSettings(
            currencyCode = prefs[Keys.CURRENCY] ?: "MGA",
            householdName = prefs[Keys.HOUSEHOLD] ?: "Ny tranoko",
            assistantEnabled = prefs[Keys.ASSISTANT] ?: true,
            groqApiKey = prefs[Keys.GROQ_KEY] ?: BuildConfig.GROQ_API_KEY,
            groqModel = prefs[Keys.GROQ_MODEL] ?: "openai/gpt-oss-120b",
            members = prefs[Keys.MEMBERS].orEmpty()
                .split(MEMBER_SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            myName = prefs[Keys.MY_NAME].orEmpty(),
            chatSummary = prefs[Keys.CHAT_SUMMARY].orEmpty(),
            chatSummaryUpTo = prefs[Keys.CHAT_SUMMARY_UPTO] ?: 0L,
            webSearchEnabled = prefs[Keys.WEB_SEARCH] ?: true,
            chatLastReadAt = prefs[Keys.CHAT_LAST_READ] ?: 0L,
            chatLastNotifiedAt = prefs[Keys.CHAT_LAST_NOTIFIED] ?: 0L,
            rateEurMga = prefs[Keys.RATE_EUR_MGA]?.toDoubleOrNull() ?: 0.0,
            rateUsdMga = prefs[Keys.RATE_USD_MGA]?.toDoubleOrNull() ?: 0.0,
            ratesUpdatedAt = prefs[Keys.RATES_UPDATED_AT] ?: 0L,
        )
    }

    suspend fun setCurrency(code: String) = context.bazaryDataStore.edit { it[Keys.CURRENCY] = code }

    suspend fun setHouseholdName(name: String) = context.bazaryDataStore.edit { it[Keys.HOUSEHOLD] = name }

    suspend fun setAssistantEnabled(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.ASSISTANT] = enabled }

    suspend fun setGroqApiKey(key: String) =
        context.bazaryDataStore.edit { it[Keys.GROQ_KEY] = key.trim() }

    suspend fun setGroqModel(model: String) =
        context.bazaryDataStore.edit { it[Keys.GROQ_MODEL] = model.trim() }

    suspend fun setMembers(names: List<String>) = context.bazaryDataStore.edit {
        it[Keys.MEMBERS] = names
            .map { name -> name.trim() }
            .filter { name -> name.isNotEmpty() }
            .distinct()
            .joinToString(MEMBER_SEPARATOR)
    }

    suspend fun setMyName(name: String) = context.bazaryDataStore.edit {
        it[Keys.MY_NAME] = name.trim()
    }

    suspend fun setChatSummary(text: String, upTo: Long) = context.bazaryDataStore.edit {
        it[Keys.CHAT_SUMMARY] = text
        it[Keys.CHAT_SUMMARY_UPTO] = upTo
    }

    suspend fun clearChatSummary() = context.bazaryDataStore.edit {
        it[Keys.CHAT_SUMMARY] = ""
        it[Keys.CHAT_SUMMARY_UPTO] = 0L
    }

    suspend fun setWebSearchEnabled(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.WEB_SEARCH] = enabled }

    suspend fun setChatLastReadAt(at: Long) = context.bazaryDataStore.edit {
        if (at > (it[Keys.CHAT_LAST_READ] ?: 0L)) it[Keys.CHAT_LAST_READ] = at
    }

    suspend fun setChatLastNotifiedAt(at: Long) = context.bazaryDataStore.edit {
        if (at > (it[Keys.CHAT_LAST_NOTIFIED] ?: 0L)) it[Keys.CHAT_LAST_NOTIFIED] = at
    }

    suspend fun chatCursors(): Pair<Long, Long> {
        val prefs = context.bazaryDataStore.data.first()
        return (prefs[Keys.CHAT_LAST_READ] ?: 0L) to (prefs[Keys.CHAT_LAST_NOTIFIED] ?: 0L)
    }

    /**
     * Au premier lancement, cale les curseurs sur l'instant présent :
     * l'historique déjà présent ne déclenche ni notification ni badge.
     */
    suspend fun initChatCursorsIfNeeded() = context.bazaryDataStore.edit { prefs ->
        if (prefs[Keys.CHAT_CURSORS_READY] != true) {
            val now = System.currentTimeMillis()
            prefs[Keys.CHAT_LAST_READ] = now
            prefs[Keys.CHAT_LAST_NOTIFIED] = now
            prefs[Keys.CHAT_CURSORS_READY] = true
        }
    }

    suspend fun setRates(eurMga: Double, usdMga: Double, at: Long) =
        context.bazaryDataStore.edit { prefs ->
            prefs[Keys.RATE_EUR_MGA] = eurMga.toString()
            prefs[Keys.RATE_USD_MGA] = usdMga.toString()
            prefs[Keys.RATES_UPDATED_AT] = at
        }

    suspend fun current(): AppSettings = settings.first()
}

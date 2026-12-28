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
    val groqApiKey: String = "",
    val groqModel: String = "openai/gpt-oss-120b",
    val visionModel: String = "qwen/qwen3.8-27b",
    val voiceInputMode: String = "AUTO",
    val learnFromConversations: Boolean = true,
    val shareHouseholdInfo: Boolean = true,
    val rememberPhotoInfo: Boolean = true,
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
    val language: String = "fr",
    val biometricLockEnabled: Boolean = false,
    val bankNotifImportEnabled: Boolean = false,
    val householdSettingsUpdatedAt: Long = 0L,
) {
    val currency: CurrencyInfo get() = currencyFor(currencyCode)
    /** Accès à l'IA : proxy signé (compte Google) ou clé personnelle saisie. */
    val hasGroqAccess: Boolean
        get() = groqApiKey.isNotBlank() || BuildConfig.GROQ_PROXY_URL.isNotBlank()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CURRENCY = stringPreferencesKey("currency_code")
        val HOUSEHOLD = stringPreferencesKey("household_name")
        val ASSISTANT = booleanPreferencesKey("assistant_enabled")
        val GROQ_KEY = stringPreferencesKey("groq_api_key")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val VISION_MODEL = stringPreferencesKey("vision_model")
        val VOICE_MODE = stringPreferencesKey("voice_input_mode")
        val LEARN_FROM_CONVERSATIONS = booleanPreferencesKey("learn_from_conversations")
        val SHARE_HOUSEHOLD_INFO = booleanPreferencesKey("share_household_info")
        val REMEMBER_PHOTO_INFO = booleanPreferencesKey("remember_photo_info")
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
        val LANGUAGE = stringPreferencesKey("app_language")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val BANK_NOTIF_IMPORT = booleanPreferencesKey("bank_notif_import_enabled")
        val HOUSEHOLD_UPDATED_AT = longPreferencesKey("household_settings_updated_at")
    }

    val settings: Flow<AppSettings> = context.bazaryDataStore.data.map { prefs ->
        AppSettings(
            currencyCode = prefs[Keys.CURRENCY] ?: "MGA",
            householdName = prefs[Keys.HOUSEHOLD] ?: "Ny tranoko",
            assistantEnabled = prefs[Keys.ASSISTANT] ?: true,
            groqApiKey = prefs[Keys.GROQ_KEY].orEmpty(),
            groqModel = prefs[Keys.GROQ_MODEL] ?: "openai/gpt-oss-120b",
            visionModel = prefs[Keys.VISION_MODEL] ?: "qwen/qwen3.8-27b",
            voiceInputMode = prefs[Keys.VOICE_MODE] ?: "AUTO",
            learnFromConversations = prefs[Keys.LEARN_FROM_CONVERSATIONS] ?: true,
            shareHouseholdInfo = prefs[Keys.SHARE_HOUSEHOLD_INFO] ?: true,
            rememberPhotoInfo = prefs[Keys.REMEMBER_PHOTO_INFO] ?: true,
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
            language = prefs[Keys.LANGUAGE] ?: "fr",
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            bankNotifImportEnabled = prefs[Keys.BANK_NOTIF_IMPORT] ?: false,
            householdSettingsUpdatedAt = prefs[Keys.HOUSEHOLD_UPDATED_AT] ?: 0L,
        )
    }

    suspend fun setCurrency(code: String) = context.bazaryDataStore.edit {
        it[Keys.CURRENCY] = code
        it[Keys.HOUSEHOLD_UPDATED_AT] = System.currentTimeMillis()
    }

    suspend fun setHouseholdName(name: String) = context.bazaryDataStore.edit {
        it[Keys.HOUSEHOLD] = name
        it[Keys.HOUSEHOLD_UPDATED_AT] = System.currentTimeMillis()
    }

    suspend fun setAssistantEnabled(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.ASSISTANT] = enabled }

    suspend fun setGroqApiKey(key: String) =
        context.bazaryDataStore.edit { it[Keys.GROQ_KEY] = key.trim() }

    suspend fun setGroqModel(model: String) =
        context.bazaryDataStore.edit { it[Keys.GROQ_MODEL] = model.trim() }

    suspend fun setVisionModel(model: String) =
        context.bazaryDataStore.edit { it[Keys.VISION_MODEL] = model.trim() }

    suspend fun setVoiceInputMode(mode: String) =
        context.bazaryDataStore.edit { it[Keys.VOICE_MODE] = mode }

    suspend fun setLearnFromConversations(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.LEARN_FROM_CONVERSATIONS] = enabled }

    suspend fun setShareHouseholdInfo(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.SHARE_HOUSEHOLD_INFO] = enabled }

    suspend fun setRememberPhotoInfo(enabled: Boolean) =
        context.bazaryDataStore.edit { it[Keys.REMEMBER_PHOTO_INFO] = enabled }

    suspend fun setMembers(names: List<String>) = context.bazaryDataStore.edit {
        it[Keys.MEMBERS] = names
            .map { name -> name.trim() }
            .filter { name -> name.isNotEmpty() }
            .distinct()
            .joinToString(MEMBER_SEPARATOR)
        it[Keys.HOUSEHOLD_UPDATED_AT] = System.currentTimeMillis()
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

    suspend fun setLanguage(language: String) = context.bazaryDataStore.edit {
        it[Keys.LANGUAGE] = if (language == "mg") "mg" else "fr"
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) = context.bazaryDataStore.edit {
        it[Keys.BIOMETRIC_LOCK] = enabled
    }

    suspend fun setBankNotifImportEnabled(enabled: Boolean) = context.bazaryDataStore.edit {
        it[Keys.BANK_NOTIF_IMPORT] = enabled
    }

    /** Applique les réglages du foyer synchronisés depuis Firestore si plus récents. */
    suspend fun applySyncedHouseholdSettings(
        householdName: String?,
        currencyCode: String?,
        members: List<String>?,
        updatedAt: Long,
    ) = context.bazaryDataStore.edit { prefs ->
        val localUpdated = prefs[Keys.HOUSEHOLD_UPDATED_AT] ?: 0L
        if (updatedAt > localUpdated) {
            householdName?.takeIf { it.isNotBlank() }?.let { prefs[Keys.HOUSEHOLD] = it }
            currencyCode?.takeIf { it in setOf("MGA", "EUR", "USD") }?.let { prefs[Keys.CURRENCY] = it }
            if (members != null) {
                prefs[Keys.MEMBERS] = members
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .joinToString(MEMBER_SEPARATOR)
            }
            prefs[Keys.HOUSEHOLD_UPDATED_AT] = updatedAt
        }
    }

    /** Applique le résumé IA partagé depuis Firestore s'il est plus récent. */
    suspend fun applySyncedChatSummary(summary: String, upTo: Long) =
        context.bazaryDataStore.edit { prefs ->
            val localUpTo = prefs[Keys.CHAT_SUMMARY_UPTO] ?: 0L
            if (upTo > localUpTo && summary.isNotBlank()) {
                prefs[Keys.CHAT_SUMMARY] = summary
                prefs[Keys.CHAT_SUMMARY_UPTO] = upTo
            }
        }

    suspend fun current(): AppSettings = settings.first()
}

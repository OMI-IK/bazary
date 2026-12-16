package mg.bazary.budget.data.rates

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mg.bazary.budget.data.prefs.SettingsRepository
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Taux de change quotidiens entre l'ariary (MGA), l'euro (EUR) et le dollar (USD).
 *
 * Source gratuite, sans clé ni compte : open.er-api.com, mise à jour journalière.
 * Les taux sont conservés localement pour rester disponibles hors ligne ;
 * l'assistant peut les lire via l'outil get_exchange_rates.
 */
class ExchangeRateService(private val settings: SettingsRepository) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** Actualise les taux seulement s'ils datent de plus de [maxAgeMs]. */
    suspend fun refreshIfStale(maxAgeMs: Long = DAY_MS): Boolean {
        val current = settings.current()
        val fresh = current.rateEurMga > 0 &&
            System.currentTimeMillis() - current.ratesUpdatedAt < maxAgeMs
        if (fresh) return false
        return refresh()
    }

    /** Récupère les taux et les enregistre. Retourne false si le réseau échoue. */
    suspend fun refresh(): Boolean = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder().url(URL).get().build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext false
                val json = JSONObject(response.body?.string().orEmpty())
                val rates = json.optJSONObject("rates") ?: return@withContext false
                val eurMga = rates.optDouble("MGA", 0.0)
                val eurUsd = rates.optDouble("USD", 0.0)
                if (eurMga <= 0 || eurUsd <= 0) return@withContext false
                settings.setRates(
                    eurMga = eurMga,
                    usdMga = eurMga / eurUsd,
                    at = System.currentTimeMillis(),
                )
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val DAY_MS = 24L * 60 * 60 * 1000
        private const val URL = "https://open.er-api.com/v6/latest/EUR"
    }
}

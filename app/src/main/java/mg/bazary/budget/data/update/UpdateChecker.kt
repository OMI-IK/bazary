package mg.bazary.budget.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mg.bazary.budget.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Une nouvelle version publiée sur GitHub. */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
)

/**
 * Vérifie les nouvelles versions sur GitHub Releases, télécharge l'APK
 * et prépare l'installation via l'installeur Android.
 */
class UpdateChecker(private val context: Context) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val prefs = context.getSharedPreferences("bazary_update", Context.MODE_PRIVATE)

    /**
     * Retourne la dernière version si elle est plus récente que l'application
     * installée, sinon null. La vérification est limitée à une fois par
     * [CHECK_INTERVAL_MS] pour ménager la limite de requêtes GitHub.
     */
    suspend fun check(force: Boolean = false): UpdateInfo? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) {
            return@withContext null
        }
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "GitHub a répondu ${response.code}")
                    return@withContext null
                }
                val json = JSONObject(response.body?.string().orEmpty())
                prefs.edit().putLong(KEY_LAST_CHECK, now).apply()
                val tag = json.optString("tag_name").removePrefix("v")
                val code = versionCodeOf(tag)
                Log.i(TAG, "dernière version GitHub : $tag ($code), installée : ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                if (code <= BuildConfig.VERSION_CODE) return@withContext null
                val assets = json.optJSONArray("assets") ?: return@withContext null
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                        return@withContext UpdateInfo(
                            versionName = tag,
                            versionCode = code,
                            apkUrl = asset.optString("browser_download_url"),
                        )
                    }
                }
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "vérification impossible : ${e.message}")
            null
        }
    }

    /** Télécharge l'APK dans le cache et retourne le fichier. */
    suspend fun download(
        info: UpdateInfo,
        onProgress: (Int) -> Unit = {},
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "Bazary-${info.versionName}.apk")
        if (file.exists() && file.length() > 0L) {
            onProgress(100)
            return@withContext file
        }
        val tempFile = File(dir, "Bazary-${info.versionName}.apk.tmp")
        if (tempFile.exists()) tempFile.delete()
        val request = Request.Builder().url(info.apkUrl).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("téléchargement impossible (${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("téléchargement impossible")
            val total = body.contentLength()
            body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) onProgress((done * 100 / total).toInt())
                    }
                }
            }
        }
        if (file.exists()) file.delete()
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
        file
    }

    /** Vrai si Android autorise déjà Bazary à installer des APK. */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /** Ouvre l'écran système où autoriser Bazary à installer des applications. */
    fun openInstallSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Intent qui lance l'installeur Android sur l'APK téléchargée. */
    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /** Vrai si la boîte « mise à jour » doit être affichée pour cette version. */
    fun shouldPrompt(info: UpdateInfo): Boolean {
        val shownFor = prefs.getInt(KEY_PROMPTED_VERSION, 0)
        val shownAt = prefs.getLong(KEY_PROMPTED_AT, 0L)
        val recent = System.currentTimeMillis() - shownAt < PROMPT_INTERVAL_MS
        return info.versionCode != shownFor || !recent
    }

    fun markPrompted(info: UpdateInfo) {
        prefs.edit()
            .putInt(KEY_PROMPTED_VERSION, info.versionCode)
            .putLong(KEY_PROMPTED_AT, System.currentTimeMillis())
            .apply()
    }

    /** Vrai si une notification doit être affichée pour cette version. */
    fun shouldNotify(info: UpdateInfo): Boolean {
        if (info.versionCode <= prefs.getInt(KEY_NOTIFIED_VERSION, 0)) return false
        val promptedFor = prefs.getInt(KEY_PROMPTED_VERSION, 0)
        val promptedAt = prefs.getLong(KEY_PROMPTED_AT, 0L)
        val recentlyPrompted = promptedFor == info.versionCode &&
            System.currentTimeMillis() - promptedAt < PROMPT_INTERVAL_MS
        return !recentlyPrompted
    }

    fun markNotified(info: UpdateInfo) {
        prefs.edit().putInt(KEY_NOTIFIED_VERSION, info.versionCode).apply()
    }

    companion object {
        const val LATEST_RELEASE_URL = "https://api.github.com/repos/OMI-IK/bazary/releases/latest"
        private const val CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000 // 12 h
        private const val PROMPT_INTERVAL_MS = 24L * 60 * 60 * 1000 // 24 h
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_PROMPTED_VERSION = "prompted_version"
        private const val KEY_PROMPTED_AT = "prompted_at"
        private const val KEY_NOTIFIED_VERSION = "notified_version"
        private const val TAG = "UpdateChecker"

        /** « 0.3.5 » → 305 (même schéma que la CI : major×10000 + minor×100 + patch). */
        fun versionCodeOf(versionName: String): Int {
            val parts = versionName.trim().removePrefix("v").split(".")
            if (parts.isEmpty()) return 0
            val major = parts.getOrNull(0)?.toIntOrNull() ?: return 0
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
            return major * 10000 + minor * 100 + patch
        }
    }
}

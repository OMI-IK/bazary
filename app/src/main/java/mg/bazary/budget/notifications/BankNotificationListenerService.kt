package mg.bazary.budget.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mg.bazary.budget.BazaryApp
import mg.bazary.budget.data.ingest.BankMessageParser
import java.time.LocalDate

/**
 * Écoute (si l'utilisateur l'active explicitement dans Réglages) les notifications
 * bancaires / Mobile Money et crée une transaction annotée `[Auto]` à vérifier.
 */
class BankNotificationListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn ?: return
        if (notification.packageName == packageName) return

        val extras = notification.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString()
            .orEmpty()
        if (text.isBlank()) return

        val parsed = BankMessageParser.parse(title, text) ?: return
        if (parsed.provider == "Banque / SMS") return // Évite les faux positifs hors banques / Mobile Money.

        val app = applicationContext as? BazaryApp ?: return
        val container = app.container
        scope.launch {
            val settings = container.settingsRepository.current()
            if (!settings.bankNotifImportEnabled) return@launch
            if (isDuplicate(parsed.fingerprint)) return@launch

            val categories = container.categoryRepository.getAll()
                .filter { it.type == parsed.type.name }
            val category = categories.firstOrNull() ?: return@launch

            container.transactionRepository.save(
                id = null,
                amountMinor = parsed.amountMinor,
                type = parsed.type,
                categoryId = category.id,
                note = "[Auto] ${parsed.note}",
                date = LocalDate.now(),
            )
            rememberFingerprint(parsed.fingerprint)
        }
    }

    private fun isDuplicate(fingerprint: String): Boolean {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty()
        return fingerprint in seen
    }

    private fun rememberFingerprint(fingerprint: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val seen = prefs.getStringSet(KEY_SEEN, emptySet()).orEmpty().toMutableList()
        seen.add(0, fingerprint)
        prefs.edit().putStringSet(KEY_SEEN, seen.take(100).toSet()).apply()
    }

    companion object {
        private const val PREFS_NAME = "bazary_bank_ingest"
        private const val KEY_SEEN = "seen_fingerprints"

        fun isEnabled(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ).orEmpty()
            val expected = ComponentName(context, BankNotificationListenerService::class.java)
            return flat.split(':').any { entry ->
                ComponentName.unflattenFromString(entry) == expected
            }
        }
    }
}

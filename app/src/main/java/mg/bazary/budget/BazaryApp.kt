package mg.bazary.budget

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import mg.bazary.budget.data.attachments.AttachmentCleanupWorker
import mg.bazary.budget.data.rates.RatesRefreshWorker
import mg.bazary.budget.data.update.UpdateCheckWorker
import mg.bazary.budget.data.update.UpdateNotifier
import mg.bazary.budget.ai.GroqAuthBridge
import mg.bazary.budget.core.CrashLog
import mg.bazary.budget.notifications.ChatNotifier
import mg.bazary.budget.notifications.ChatSyncWorker

open class BazaryApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        container = AppContainer(this)
        GroqAuthBridge.idTokenProvider = container.authRepository::getIdToken
        ChatNotifier.createChannel(this)
        UpdateNotifier.createChannel(this)
        ChatSyncWorker.schedule(this)
        RatesRefreshWorker.schedule(this)
        UpdateCheckWorker.schedule(this)
        AttachmentCleanupWorker.schedule(this)
        appScope.launch { runCatching { container.attachmentManager.purgeExpired() } }
        if (container.authRepository.isSignedIn()) {
            container.syncRepository.start()
        }
        appScope.launch {
            container.seedIfNeeded()
            container.generateRecurring()
            container.settingsRepository.initChatCursorsIfNeeded()
            // Taux du jour (ariary / euro / dollar) : silencieux hors ligne.
            launch { container.exchangeRateService.refreshIfStale() }
            // Notification en temps réel tant que l'application tourne ;
            // le worker prend le relais une fois le processus tué.
            container.chatRepository.observeAll().collect { messages ->
                ChatNotifier.sync(this@BazaryApp, container.settingsRepository, messages)
            }
        }
    }
}

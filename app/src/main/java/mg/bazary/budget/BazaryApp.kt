package mg.bazary.budget

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BazaryApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (container.authRepository.isSignedIn()) {
            container.syncRepository.start()
        }
        appScope.launch {
            container.seedIfNeeded()
            container.generateRecurring()
        }
    }
}

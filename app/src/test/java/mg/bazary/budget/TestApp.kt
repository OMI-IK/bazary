package mg.bazary.budget

import androidx.work.Configuration
import androidx.work.WorkManager
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

/**
 * Application de test : Robolectric ne lance ni FirebaseInitProvider ni
 * l'initialiseur WorkManager, donc les deux sont initialisés à la main avant
 * la création du graphe réel. WorkManager est un singleton statique qui
 * survit d'un test à l'autre : on ne l'initialise qu'une fois.
 */
class TestApp : BazaryApp() {
    override fun onCreate() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setApplicationId("1:1234567890:android:test")
                    .setProjectId("bazary-mg")
                    .setApiKey("test-api-key")
                    .build(),
            )
        }
        try {
            WorkManager.getInstance(this)
        } catch (e: IllegalStateException) {
            WorkManager.initialize(this, Configuration.Builder().build())
        }
        super.onCreate()
    }
}

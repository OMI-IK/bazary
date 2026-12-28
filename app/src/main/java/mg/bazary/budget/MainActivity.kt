package mg.bazary.budget

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mg.bazary.budget.core.LocalAppStrings
import mg.bazary.budget.core.stringsFor
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.ui.BazaryRoot
import mg.bazary.budget.ui.auth.BiometricLockGate
import mg.bazary.budget.ui.auth.SignInGate
import mg.bazary.budget.ui.splash.SplashVideo
import mg.bazary.budget.ui.theme.BazaryTheme
import mg.bazary.budget.ui.update.UpdatePrompt

class MainActivity : ComponentActivity() {

    /** Vrai quand l'utilisateur a tapé une notification de chat. */
    private var openChat by mutableStateOf(false)

    /** Incrémenté à chaque notification de mise à jour tapée : force la vérification. */
    private var updateRequest by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openChat = intent?.getBooleanExtra(EXTRA_OPEN_CHAT, false) == true
        if (intent?.getBooleanExtra(EXTRA_CHECK_UPDATE, false) == true) updateRequest++
        askNotificationPermission()
        val coldStart = savedInstanceState == null
        enableEdgeToEdge()
        setContent {
            val container = remember { (applicationContext as BazaryApp).container }
            val appSettings by container.settingsRepository.settings
                .collectAsStateWithLifecycle(initialValue = AppSettings())
            val strings = remember(appSettings.language) { stringsFor(appSettings.language) }
            CompositionLocalProvider(LocalAppStrings provides strings) {
                BazaryTheme {
                    // Le splash ne s'affiche qu'au démarrage à froid.
                    var splashDone by rememberSaveable { mutableStateOf(!coldStart) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFECC641)),
                    ) {
                        if (splashDone) {
                            SignInGate {
                                BiometricLockGate {
                                    BazaryRoot(
                                        openChatSignal = openChat,
                                        onOpenChatHandled = { openChat = false },
                                        onCheckUpdate = { updateRequest++ },
                                    )
                                    mg.bazary.budget.ui.whatsnew.WhatsNewAutoPopup()
                                }
                            }
                            UpdatePrompt(
                                updateRequest = updateRequest,
                                forcePrompt = true,
                                onResult = { latest ->
                                    if (latest == null && updateRequest > 0) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Bazary ${BuildConfig.VERSION_NAME} est à jour.",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                },
                            )
                        } else {
                            SplashVideo(onFinished = { splashDone = true })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_CHAT, false)) {
            openChat = true
        }
        if (intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            updateRequest++
        }
    }

    private fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            // API classique volontairement : inutile de tirer androidx.fragment
            // pour une app 100 % Compose (lintVital le refuse en release).
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    companion object {
        const val EXTRA_OPEN_CHAT = "open_chat"
        const val EXTRA_CHECK_UPDATE = "check_update"
    }
}

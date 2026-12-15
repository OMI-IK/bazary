package mg.bazary.budget

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import mg.bazary.budget.ui.BazaryRoot
import mg.bazary.budget.ui.auth.SignInGate
import mg.bazary.budget.ui.splash.SplashVideo
import mg.bazary.budget.ui.theme.BazaryTheme
import mg.bazary.budget.ui.update.UpdatePrompt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val coldStart = savedInstanceState == null
        enableEdgeToEdge()
        setContent {
            BazaryTheme {
                // Le splash ne s'affiche qu'au démarrage à froid.
                var splashDone by rememberSaveable { mutableStateOf(!coldStart) }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFECC641)),
                ) {
                    if (splashDone) {
                        SignInGate { BazaryRoot() }
                        UpdatePrompt()
                    } else {
                        SplashVideo(onFinished = { splashDone = true })
                    }
                }
            }
        }
    }
}

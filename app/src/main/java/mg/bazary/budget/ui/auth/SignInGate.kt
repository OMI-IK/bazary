package mg.bazary.budget.ui.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import mg.bazary.budget.BazaryApp
import mg.bazary.budget.R
import mg.bazary.budget.data.auth.GoogleSignInDiagnostics

/**
 * Écran de connexion obligatoire, affiché juste après le splash tant
 * qu'aucun compte Google n'est connecté. Une fois connecté, le contenu de
 * l'application est affiché et reste utilisable hors ligne (données locales).
 * La déconnexion depuis les réglages ramène ici automatiquement.
 */
@Composable
fun SignInGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as BazaryApp
    val container = remember { app.container }
    val user by container.authRepository.user.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var lastFailure by remember { mutableStateOf<Throwable?>(null) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (user != null) {
        content()
        return
    }

    fun signIn() {
        if (busy) return
        scope.launch {
            busy = true
            error = null
            copied = false
            try {
                val name = container.authRepository.signInWithGoogle(context)
                if (name != null) {
                    val settings = container.settingsRepository.current()
                    if (settings.myName.isBlank()) {
                        container.settingsRepository.setMembers(settings.members + name)
                        container.settingsRepository.setMyName(name)
                    }
                }
                container.syncRepository.start()
            } catch (e: Exception) {
                lastFailure = e
                error = GoogleSignInDiagnostics.friendlyMessage(context, e)
            } finally {
                busy = false
            }
        }
    }

    fun copyDiagnostic() {
        val failure = lastFailure ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                "Bazary — diagnostic Google",
                GoogleSignInDiagnostics.report(context, failure),
            ),
        )
        copied = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_bazary_logo),
            contentDescription = "Logo Bazary",
            modifier = Modifier.size(96.dp),
        )
        Spacer(modifier = Modifier.height(26.dp))
        Text(
            "Bienvenue dans Bazary",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            "Connecte-toi avec ton compte Google pour utiliser Bazary : le budget et la discussion du foyer restent accessibles hors ligne et se synchronisent entre tes téléphones.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(32.dp))
        GoogleSignInButton(
            onClick = ::signIn,
            modifier = Modifier.fillMaxWidth(),
            enabled = !busy,
            loading = busy,
        )
        error?.let {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = ::copyDiagnostic) {
                Text(if (copied) "Diagnostic copié" else "Copier le diagnostic")
            }
        }
    }
}

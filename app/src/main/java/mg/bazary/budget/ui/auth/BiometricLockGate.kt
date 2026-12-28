package mg.bazary.budget.ui.auth

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mg.bazary.budget.BazaryApp
import mg.bazary.budget.core.LocalAppStrings
import mg.bazary.budget.data.prefs.AppSettings

/**
 * Verrouillage biométrique (empreinte, visage ou code du téléphone) sans dépendance
 * externe (`android.hardware.biometrics.BiometricPrompt`, API 28+).
 * Si l'appareil n'a aucun verrou sécurisé configuré, l'accès reste ouvert.
 */
@Composable
fun BiometricLockGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as BazaryApp).container }
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val strings = LocalAppStrings.current

    var unlocked by rememberSaveable { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val canAuthenticate = remember(context) { canUseDeviceLock(context) }

    fun triggerAuth() {
        errorText = null
        if (!canAuthenticate) {
            unlocked = true
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val cancellation = CancellationSignal()
            val builder = BiometricPrompt.Builder(context)
                .setTitle(strings.biometricTitle)
                .setSubtitle(strings.biometricSubtitle)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            }
            val prompt = builder.build()
            val executor = ContextCompat.getMainExecutor(context)
            prompt.authenticate(
                cancellation,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        unlocked = true
                        errorText = null
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        errorText = errString?.toString()
                    }

                    override fun onAuthenticationFailed() {
                        errorText = strings.biometricFailed
                    }
                },
            )
        } else {
            // API 26-27 : aucun BiometricPrompt natif, on laisse l'accès ouvert.
            unlocked = true
        }
    }

    LaunchedEffect(settings.biometricLockEnabled) {
        if (settings.biometricLockEnabled && !unlocked) {
            triggerAuth()
        }
    }

    if (!settings.biometricLockEnabled || unlocked) {
        content()
        return
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Filled.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = strings.biometricTitle,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = strings.biometricSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (!errorText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorText.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = ::triggerAuth) {
                Text(strings.biometricUnlock)
            }
        }
    }
}

fun canUseDeviceLock(context: Context): Boolean {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        km?.isDeviceSecure == true
    } else {
        km?.isKeyguardSecure == true
    }
}

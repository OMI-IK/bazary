package mg.bazary.budget.data.auth

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import java.security.MessageDigest
import java.util.Locale

/**
 * Aide au diagnostic de la connexion Google.
 *
 * L'erreur `[28444] Developer console is not set up correctly` vient d'une
 * configuration côté Firebase / Google Cloud (empreinte SHA-1, client OAuth
 * Android ou écran de consentement), pas du code de l'application. Pour la
 * corriger, il faut comparer l'empreinte du certificat de l'APK installée
 * avec celle enregistrée dans Firebase : cette classe calcule l'empreinte
 * réelle et traduit les codes d'erreur en explications actionnables.
 */
object GoogleSignInDiagnostics {

    /** Empreinte SHA-1 du certificat de signature de l'APK installée. */
    fun sha1Fingerprint(context: Context): String? = try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
            )
            info.signingInfo?.apkContentsSigners
                ?: info.signingInfo?.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val signature = signatures?.firstOrNull() ?: return null
        val digest = MessageDigest.getInstance("SHA-1").digest(signature.toByteArray())
        digest.joinToString(":") { String.format(Locale.US, "%02X", it) }.lowercase(Locale.US)
    } catch (e: Exception) {
        null
    }

    /** Diagnostic complet (erreur + empreinte) à copier ou afficher. */
    fun report(context: Context, error: Throwable): String {
        val fingerprint = sha1Fingerprint(context)
        val version = try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty()
        } catch (e: Exception) {
            "?"
        }
        return buildString {
            appendLine("Bazary — diagnostic connexion Google")
            appendLine("Version : $version")
            appendLine("Empreinte SHA-1 de l'APK installée :")
            appendLine(fingerprint ?: "indisponible")
            appendLine("Message : ${error.message ?: error::class.java.simpleName}")
        }.trim()
    }

    /**
     * Message en français pour l'utilisateur, ou null si l'erreur est un simple
     * abandon du sélecteur de compte (à ignorer silencieusement).
     */
    fun friendlyMessage(context: Context, error: Throwable): String? {
        if (error is GetCredentialCancellationException) return null
        val raw = (error.message ?: "").lowercase(Locale.US)
        val fingerprint = sha1Fingerprint(context)

        return when {
            error is NoCredentialException ->
                "Aucun compte Google trouvé sur ce téléphone. Ajoute un compte dans " +
                    "les réglages Android, ou continue sans compte."

            "28444" in raw || "developer console" in raw || "developer_error" in raw ->
                buildString {
                    append(
                        "Configuration Google incomplète (erreur 28444).\n" +
                            "Vérifie dans Firebase → Authentification → Google que " +
                            "l'empreinte SHA-1 de cette APK est enregistrée, puis " +
                            "retélécharge google-services.json.",
                    )
                    if (fingerprint != null) {
                        append("\nEmpreinte de cette APK :\n$fingerprint")
                    }
                }

            "12500" in raw ->
                "Google Play Services est trop ancien ou désactivé. " +
                    "Mets-le à jour puis réessaie."

            "network" in raw || "timeout" in raw || "unable to resolve host" in raw ->
                "Pas de connexion internet : vérifie le réseau puis réessaie."

            else ->
                "Connexion Google impossible : ${error.message ?: "erreur inconnue"}"
        }
    }
}

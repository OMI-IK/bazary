package mg.bazary.budget.data.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import mg.bazary.budget.R
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Connexion Google du foyer via Firebase Auth et Credential Manager.
 * L'identité du membre est le compte Google choisi sur le téléphone.
 */
class AuthRepository(private val context: Context) {

    private val _user = MutableStateFlow(FirebaseAuth.getInstance().currentUser)

    /** Compte connecté, observable : l'écran de connexion réagit à la déconnexion. */
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    val currentUser: FirebaseUser? get() = _user.value

    fun isSignedIn(): Boolean = _user.value != null

    /**
     * Ouvre le sélecteur de compte Google et connecte l'utilisateur à Firebase.
     * [activityContext] doit être un contexte d'activité (Credential Manager ouvre une UI).
     * Retourne le nom affiché du compte, ou null si Firebase n'en renvoie pas.
     */
    suspend fun signInWithGoogle(activityContext: Context): String? {
        val credentialManager = CredentialManager.create(activityContext)
        val serverClientId = context.getString(R.string.default_web_client_id)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = credentialManager.getCredential(activityContext, request)
        val credential = result.credential
        if (credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Type de justificatif inattendu : ${credential.type}")
        }
        val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken.idToken, null)
        val authResult = FirebaseAuth.getInstance()
            .signInWithCredential(firebaseCredential)
            .await()
        _user.value = authResult.user
        return authResult.user?.displayName
            ?: authResult.user?.email
            ?: googleIdToken.displayName
    }

    fun signOut() {
        FirebaseAuth.getInstance().signOut()
        _user.value = null
    }

    /** Jeton Firebase ID frais, utilisé pour authentifier les appels au proxy Groq. */
    suspend fun getIdToken(): String? =
        FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(
                    task.exception ?: IllegalStateException("Échec de la connexion Firebase"),
                )
            }
        }
    }
}

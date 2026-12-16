package mg.bazary.budget.notifications

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import mg.bazary.budget.BazaryApp
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.sync.SyncRepository
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Vérifie toutes les 15 minutes s'il y a de nouveaux messages à notifier,
 * même quand l'application est fermée (100 % local, sans serveur).
 *
 * Lit directement Firestore : quand le processus est tué, Room n'a pas encore
 * reçu les derniers messages. Repli sur Room si Firestore est indisponible.
 */
class ChatSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? BazaryApp ?: return Result.success()
        val container = app.container
        val prefs = container.settingsRepository.current()
        val cursor = maxOf(prefs.chatLastReadAt, prefs.chatLastNotifiedAt)
        if (cursor == 0L) return Result.success()

        val messages = remoteMessagesAfter(cursor)
            ?: container.chatRepository.getAfter(cursor)
        ChatNotifier.sync(applicationContext, container.settingsRepository, messages)
        return Result.success()
    }

    private suspend fun remoteMessagesAfter(cursor: Long): List<ChatMessageEntity>? = try {
        val snapshot = FirebaseFirestore.getInstance()
            .collection("households")
            .document(SyncRepository.DEFAULT_HOUSEHOLD)
            .collection("chat_messages")
            .whereGreaterThan("createdAt", cursor)
            .orderBy("createdAt")
            .get()
            .await()
        snapshot.documents.mapNotNull { doc ->
            val author = doc.getString("author") ?: return@mapNotNull null
            val text = doc.getString("text") ?: return@mapNotNull null
            ChatMessageEntity(
                id = doc.id,
                author = author,
                text = text,
                createdAt = doc.getLong("createdAt") ?: 0L,
            )
        }
    } catch (e: Exception) {
        null
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(
                    task.exception ?: IllegalStateException("Échec Firestore"),
                )
            }
        }
    }

    companion object {
        private const val WORK_NAME = "chat_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ChatSyncWorker>(15, TimeUnit.MINUTES)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}

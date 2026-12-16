package mg.bazary.budget.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import mg.bazary.budget.MainActivity
import mg.bazary.budget.R
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.prefs.SettingsRepository

/**
 * Notifications des nouveaux messages du chat familial, façon Messenger :
 * aperçu des messages, tap pour ouvrir le chat, badge de non-lus.
 */
object ChatNotifier {

    const val CHANNEL_ID = "chat_messages"
    private const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Messages du foyer",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Nouveaux messages du chat familial"
        }
        manager.createNotificationChannel(channel)
    }

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    /**
     * Compare les messages aux curseurs « lu » et « notifié » :
     * notifie une seule fois les nouveaux messages des autres membres.
     */
    suspend fun sync(
        context: Context,
        settings: SettingsRepository,
        messages: List<ChatMessageEntity>,
    ) {
        if (messages.isEmpty()) return
        val prefs = settings.current()
        val cursor = maxOf(prefs.chatLastReadAt, prefs.chatLastNotifiedAt)
        // Curseurs pas encore initialisés : on ne notifie pas l'historique.
        if (cursor == 0L) return
        val fresh = messages.filter { it.createdAt > cursor }
        if (fresh.isEmpty()) return

        val newest = fresh.maxOf { it.createdAt }
        val fromOthers = fresh.filter { !it.author.equals(prefs.myName, ignoreCase = true) }
        if (fromOthers.isNotEmpty() && hasPermission(context)) {
            post(context, prefs.myName, fromOthers)
        }
        settings.setChatLastNotifiedAt(newest)
    }

    private fun post(context: Context, myName: String, fresh: List<ChatMessageEntity>) {
        val style = NotificationCompat.MessagingStyle(
            Person.Builder().setName(myName.ifBlank { "Moi" }).build(),
        )
        fresh.takeLast(8).forEach { message ->
            style.addMessage(
                message.text,
                message.createdAt,
                Person.Builder().setName(message.author).build(),
            )
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_CHAT, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val last = fresh.last()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_chat)
            .setLargeIcon(largeIcon(context))
            .setStyle(style)
            .setContentTitle("Chat du foyer")
            .setContentText("${last.author} : ${last.text}")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setNumber(fresh.size)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission retirée entre-temps : rien à faire.
        }
    }

    private fun largeIcon(context: Context): Bitmap? =
        BitmapFactory.decodeResource(context.resources, R.drawable.logo_bazary)
}

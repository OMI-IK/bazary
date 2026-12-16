package mg.bazary.budget.data.update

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
import androidx.core.content.ContextCompat
import mg.bazary.budget.MainActivity
import mg.bazary.budget.R

/** Notification « nouvelle version disponible », même quand l'app est fermée. */
object UpdateNotifier {

    const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 1002

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Mises à jour de l'application",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Nouvelle version de Bazary disponible"
            },
        )
    }

    fun notify(context: Context, info: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            // Force la vérification à l'ouverture : le worker vient de la faire,
            // donc la limite des 12 h la bloquerait sinon.
            putExtra(MainActivity.EXTRA_CHECK_UPDATE, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.drawable.logo_bazary))
            .setContentTitle("Mise à jour disponible")
            .setContentText("Bazary ${info.versionName} est disponible. Appuie pour l'installer.")
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission retirée entre-temps.
        }
    }
}

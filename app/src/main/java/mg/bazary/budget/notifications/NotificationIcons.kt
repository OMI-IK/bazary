package mg.bazary.budget.notifications

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat

/**
 * Dessine une icône vectorielle dans un bitmap carré : les grandes icônes de
 * notification n'acceptent pas un VectorDrawable directement.
 */
fun notificationLargeIcon(
    context: Context,
    @DrawableRes id: Int,
    sizeDp: Int = 64,
): Bitmap? {
    val drawable = ContextCompat.getDrawable(context, id) ?: return null
    val size = (sizeDp * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap
}

package mg.bazary.budget.core

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Conserve la dernière stack trace non gérée dans les fichiers privés de
 * l'application, afin de pouvoir la copier depuis Réglages → Diagnostic sans
 * câble USB ni accès à `adb logcat`.
 */
object CrashLog {

    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val text = buildString {
                    appendLine("Bazary — crash non géré")
                    appendLine("Thread : ${thread.name}")
                    appendLine(Log.getStackTraceString(error))
                }
                File(appContext.filesDir, FILE_NAME).writeText(text)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.applicationContext.filesDir, FILE_NAME)
            .takeIf { it.exists() }
            ?.readText()
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE_NAME).delete() }
    }
}

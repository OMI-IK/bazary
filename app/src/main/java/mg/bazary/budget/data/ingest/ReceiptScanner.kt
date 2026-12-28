package mg.bazary.budget.data.ingest

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Exécute la reconnaissance de texte hors ligne (ML Kit) sur une image de reçu.
 */
object ReceiptScanner {

    suspend fun scanUri(
        context: Context,
        uri: Uri,
        defaultCurrencyCode: String = "MGA",
    ): ParsedReceipt {
        val image = InputImage.fromFilePath(context, uri)
        val text = recognizeText(image)
        return ReceiptParser.parse(text, defaultCurrencyCode)
    }

    private suspend fun recognizeText(image: InputImage): String =
        suspendCancellableCoroutine { continuation ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    continuation.resume(result.text)
                }
                .addOnFailureListener { error ->
                    continuation.resumeWithException(error)
                }
        }
}

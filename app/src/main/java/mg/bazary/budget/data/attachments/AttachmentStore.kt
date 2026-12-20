package mg.bazary.budget.data.attachments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Copie, compression, extraction de texte et stockage éphémère des pièces jointes.
 * Les binaires sont toujours supprimés à l'expiration ; seule la description
 * Markdown (et le texte extrait) est conservée.
 */
object AttachmentStore {

    private const val TAG = "AttachmentStore"
    private const val MAX_TEXT_CHARS = 20_000
    @Volatile
    private var pdfBoxReady = false

    fun pendingDir(context: Context): File =
        File(context.cacheDir, "attachments_pending").apply { mkdirs() }

    fun chatDir(context: Context): File =
        File(context.filesDir, "chat_attachments").apply { mkdirs() }

    fun assistantDir(context: Context): File =
        File(context.filesDir, "assistant_attachments").apply { mkdirs() }

    fun displayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) return cursor.getString(index)
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "piece_jointe"
    }

    private fun mimeOf(context: Context, uri: Uri, name: String): String {
        val fromResolver = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        if (!fromResolver.isNullOrBlank()) return fromResolver
        return when (name.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "pdf" -> "application/pdf"
            "txt", "log" -> "text/plain"
            "md" -> "text/markdown"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "xml" -> "application/xml"
            else -> "application/octet-stream"
        }
    }

    fun isImageMime(mime: String): Boolean = mime.lowercase().startsWith("image/")

    fun isPdfMime(mime: String): Boolean = mime.equals("application/pdf", ignoreCase = true)

    fun isTextMime(mime: String, name: String): Boolean {
        val lower = mime.lowercase()
        if (lower.startsWith("text/") || lower == "application/json" || lower == "application/xml") return true
        if (lower == "application/pdf") return false
        return when (name.substringAfterLast('.', "").lowercase()) {
            "txt", "md", "markdown", "csv", "json", "xml", "log", "yaml", "yml" -> true
            else -> false
        }
    }

    /**
     * Importe un fichier choisi par l'utilisateur dans le dossier temporaire
     * des pièces jointes en attente (compression des images, limite 5 Mo).
     */
    suspend fun importPending(context: Context, uri: Uri): PendingAttachment {
        val name = displayName(context, uri)
        val mime = mimeOf(context, uri, name)
        val id = UUID.randomUUID().toString()
        return if (isImageMime(mime)) {
            val file = compressImageToPending(context, uri, id)
            PendingAttachment(
                id = id,
                kind = AttachmentPolicy.KIND_IMAGE,
                name = name.substringBeforeLast('.') + ".jpg",
                mime = "image/jpeg",
                sizeBytes = file.length(),
                localPath = file.absolutePath,
            )
        } else {
            val extension = name.substringAfterLast('.', "").takeIf { it.length in 1..8 } ?: "bin"
            val file = File(pendingDir(context), "$id.$extension")
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > AttachmentPolicy.MAX_BYTES) {
                            file.delete()
                            throw AttachmentTooLargeException(5)
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw UnsupportedAttachmentException("Impossible de lire le fichier choisi.")
            PendingAttachment(
                id = id,
                kind = if (isImageMime(mime)) AttachmentPolicy.KIND_IMAGE else AttachmentPolicy.KIND_FILE,
                name = name,
                mime = mime,
                sizeBytes = file.length(),
                localPath = file.absolutePath,
            )
        }
    }

    private fun compressImageToPending(context: Context, uri: Uri, id: String): File {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw UnsupportedAttachmentException("Image illisible ou format non pris en charge.")
        }
        var sample = 1
        val maxSource = maxOf(bounds.outWidth, bounds.outHeight)
        while (maxSource / (sample * 2) >= AttachmentPolicy.IMAGE_MAX_DIMENSION) sample *= 2

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        } ?: throw UnsupportedAttachmentException("Image illisible.")

        val longest = maxOf(decoded.width, decoded.height)
        val scaled = if (longest > AttachmentPolicy.IMAGE_MAX_DIMENSION) {
            val ratio = AttachmentPolicy.IMAGE_MAX_DIMENSION.toFloat() / longest.toFloat()
            val width = (decoded.width * ratio).toInt().coerceAtLeast(1)
            val height = (decoded.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, width, height, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val file = File(pendingDir(context), "$id.jpg")
        FileOutputStream(file).use { output ->
            scaled.compress(Bitmap.CompressFormat.JPEG, AttachmentPolicy.IMAGE_QUALITY, output)
        }
        scaled.recycle()
        if (file.length() > AttachmentPolicy.MAX_BYTES) {
            file.delete()
            throw AttachmentTooLargeException(5)
        }
        return file
    }

    /** Déplace un fichier en attente vers le dossier définitif (chat ou assistant). */
    fun promote(context: Context, pending: PendingAttachment, assistant: Boolean): File {
        val dir = if (assistant) assistantDir(context) else chatDir(context)
        val source = File(pending.localPath)
        val extension = source.extension.ifBlank { "bin" }
        val target = File(dir, "${pending.id}.$extension")
        if (target.exists()) target.delete()
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
        return target
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    fun encodeBase64(file: File): String =
        Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)

    /** Texte lisible extrait localement (txt, csv, json, md, pdf avec couche texte). */
    fun extractText(context: Context, file: File, mime: String, name: String): String {
        if (!file.exists()) return ""
        return runCatching {
            when {
                isTextMime(mime, name) -> file.readText(Charsets.UTF_8).take(MAX_TEXT_CHARS)
                isPdfMime(mime) -> extractPdfText(context, file).take(MAX_TEXT_CHARS)
                else -> ""
            }
        }.getOrDefault("")
    }

    private fun extractPdfText(context: Context, file: File): String {
        if (!pdfBoxReady) {
            synchronized(this) {
                if (!pdfBoxReady) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    pdfBoxReady = true
                }
            }
        }
        return PDDocument.load(file).use { document ->
            PDFTextStripper().getText(document).trim()
        }
    }

    /**
     * Images à envoyer au modèle vision : l'image elle-même, ou les premières
     * pages d'un PDF scanné (sans couche texte).
     */
    fun visionSources(context: Context, file: File, mime: String, name: String, extractedText: String): List<File> {
        if (!file.exists()) return emptyList()
        return when {
            isImageMime(mime) -> listOf(file)
            isPdfMime(mime) && extractedText.length < 25 -> renderPdfPages(context, file, maxPages = 3)
            else -> emptyList()
        }
    }

    fun renderPdfPages(context: Context, file: File, maxPages: Int = 3): List<File> {
        val pages = mutableListOf<File>()
        val dir = File(context.cacheDir, "pdf_pages").apply { mkdirs() }
        var descriptor: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(descriptor)
            val count = minOf(renderer.pageCount, maxPages)
            for (index in 0 until count) {
                renderer.openPage(index).use { page ->
                    val maxSide = AttachmentPolicy.IMAGE_MAX_DIMENSION
                    val longest = maxOf(page.width, page.height).coerceAtLeast(1)
                    val ratio = minOf(1f, maxSide.toFloat() / longest.toFloat())
                    val width = (page.width * ratio).toInt().coerceAtLeast(1)
                    val height = (page.height * ratio).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val out = File(dir, "${file.nameWithoutExtension}_p${index + 1}_${System.nanoTime()}.jpg")
                    FileOutputStream(out).use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, stream)
                    }
                    bitmap.recycle()
                    pages += out
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Rendu PDF impossible : ${e.message}")
        } finally {
            runCatching { renderer?.close() }
            runCatching { descriptor?.close() }
        }
        return pages
    }
}

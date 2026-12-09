package cl.acis.app.data.local

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PhotoCapture(val path: String, val uri: Uri)

/** Copia las imágenes elegidas a almacenamiento privado para conservarlas sin conexión. */
class EvidenceStore(context: Context) {
    private val appContext = context.applicationContext

    internal fun prepareCapture(orderId: Long): PhotoCapture {
        val directory = File(appContext.filesDir, "evidencias").apply { mkdirs() }
        val file = File.createTempFile("ot_${orderId}_", ".jpg", directory)
        return try {
            val uri = FileProvider.getUriForFile(appContext, appContext.packageName + ".files", file)
            PhotoCapture(file.absolutePath, uri)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    suspend fun importPhotos(uris: List<Uri>): List<String> = withContext(Dispatchers.IO) {
        val directory = File(appContext.filesDir, "evidencias")
        if (!directory.exists() && !directory.mkdirs()) return@withContext emptyList()
        uris.mapNotNull { uri ->
            var target: File? = null
            try {
                val file = File.createTempFile("evidencia_", ".img", directory)
                target = file
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IOException("Imagen no disponible")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Imagen no válida")
                file.absolutePath
            } catch (_: IOException) {
                target?.delete()
                null
            } catch (_: SecurityException) {
                target?.delete()
                null
            }
        }
    }

    suspend fun discard(paths: List<String>) = withContext(Dispatchers.IO) {
        val directory = File(appContext.filesDir, "evidencias").canonicalFile
        paths.forEach { path ->
            val file = File(path).canonicalFile
            if (file.parentFile == directory) file.delete()
        }
    }
}

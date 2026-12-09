package cl.acis.app.data.local

import android.content.Context
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest

private val digestFormat = Regex("[a-f0-9]{64}")

internal fun photoDigest(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(65536)
        var read = input.read(buffer)
        while (read >= 0) {
            digest.update(buffer, 0, read)
            read = input.read(buffer)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

internal class FieldPhotoFiles(context: Context, partition: String) {
    private val directory = File(context.filesDir, "cuentas/$partition").also { it.mkdirs() }

    fun file(digest: String): File {
        require(digest.matches(digestFormat)) { "Identificador de foto inválido" }
        return File(directory, digest)
    }

    fun keep(path: String): String {
        val source = File(path)
        require(source.length() in 1L..16L * 1024 * 1024)
        val digest = photoDigest(source)
        val target = file(digest)
        if (!target.exists()) {
            val tmp = File.createTempFile("photo-", null, directory)
            try {
                source.copyTo(tmp, overwrite = true)
                check(tmp.renameTo(target))
            } finally {
                tmp.delete()
            }
        }
        return digest
    }

    suspend fun cache(digest: String, downloadTo: suspend (OutputStream) -> Unit): File {
        val target = file(digest)
        if (!target.exists()) {
            val tmp = File.createTempFile("download-", null, directory)
            try {
                tmp.outputStream().use { downloadTo(it) }
                check(photoDigest(tmp) == digest && tmp.renameTo(target))
            } finally {
                tmp.delete()
            }
        }
        return target
    }

    fun discardUnused(referenced: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (file.name.matches(digestFormat) && file.name !in referenced) file.delete()
        }
    }
}

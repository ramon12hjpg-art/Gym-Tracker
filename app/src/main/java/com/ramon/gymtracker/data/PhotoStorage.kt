package com.ramon.gymtracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * Guarda las fotos en el almacenamiento interno de la app (filesDir/photos), reducidas y en JPEG.
 * Así no dependen de la galería y no ocupan espacio de más.
 */
class PhotoStorage(private val context: Context) {

    val photosDir: File get() = File(context.filesDir, "photos").apply { mkdirs() }

    fun fileFor(fileName: String): File = File(photosDir, fileName)

    /** Copia y comprime la imagen elegida. Devuelve el nombre del archivo guardado. */
    suspend fun importFromUri(uri: Uri): String = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_DIMENSION) {
                val scale = MAX_DIMENSION.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val fileName = "${UUID.randomUUID()}.jpg"
        fileFor(fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        bitmap.recycle()
        fileName
    }

    fun delete(fileName: String) {
        fileFor(fileName).delete()
    }

    private companion object {
        const val MAX_DIMENSION = 2048
        const val JPEG_QUALITY = 88
    }
}

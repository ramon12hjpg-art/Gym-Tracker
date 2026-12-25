package com.ramon.gymtracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ramon.gymtracker.domain.PhotoCompare
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlin.math.max

/**
 * Guarda las fotos en el almacenamiento interno de la app (filesDir/photos), reducidas y en JPEG.
 * Así no dependen de la galería y no ocupan espacio de más.
 */
class PhotoStorage(private val context: Context) {

    val photosDir: File get() = File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }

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

    /**
     * Día en que se tomó la foto según sus datos EXIF (`android.media.ExifInterface`, sin
     * dependencias). null si no los trae.
     */
    suspend fun takenEpochDay(uri: Uri): Long? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val exif = ExifInterface(input)
                val raw = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                PhotoCompare.exifDay(raw, LocalDate.now())
            }
        }.getOrNull()
    }

    fun delete(fileName: String) {
        fileFor(fileName).delete()
    }

    /** Carpeta temporal, en el mismo almacenamiento que photos/, para preparar una restauración. */
    fun newStagingDir(): File = File(context.filesDir, STAGING_DIR).apply { deleteRecursively(); mkdirs() }

    /**
     * Reemplaza todas las fotos por las de [stagingDir] (que debe venir de [newStagingDir]).
     * Usa renombres dentro del mismo almacenamiento: las fotos actuales solo se borran cuando las
     * nuevas ya están en su lugar, y si algo falla se regresan las anteriores.
     */
    fun replaceAllWith(stagingDir: File) {
        val current = File(context.filesDir, PHOTOS_DIR)
        val previous = File(context.filesDir, PREVIOUS_DIR).apply { deleteRecursively() }
        if (current.exists() && !current.renameTo(previous)) error("No se pudieron reemplazar las fotos")
        if (!stagingDir.renameTo(current)) {
            previous.renameTo(current)
            error("No se pudieron reemplazar las fotos")
        }
        previous.deleteRecursively()
    }

    private companion object {
        const val PHOTOS_DIR = "photos"
        const val STAGING_DIR = "photos_restore"
        const val PREVIOUS_DIR = "photos_previous"
        const val MAX_DIMENSION = 2048
        const val JPEG_QUALITY = 88
    }
}

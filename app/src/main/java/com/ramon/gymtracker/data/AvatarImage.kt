package com.ramon.gymtracker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.math.min

/** Prepara la foto de perfil: recorte cuadrado al centro, 512 px y JPEG de menos de 300 KB. */
object AvatarImage {
    const val SIZE = 512
    private const val MAX_BYTES = 280 * 1024

    suspend fun fromUri(context: Context, uri: Uri): ByteArray = squareJpeg(context, uri)

    private suspend fun squareJpeg(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Se decodifica ya reducida (el lado corto queda en ~SIZE) para no gastar memoria.
            val shortest = min(info.size.width, info.size.height)
            if (shortest > SIZE * 2) {
                val scale = SIZE * 2f / shortest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val side = min(decoded.width, decoded.height)
        val square = Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, SIZE, SIZE, true)
        var quality = 88
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            quality -= 12
        } while (bytes.size > MAX_BYTES && quality > 30)
        listOf(decoded, square, scaled).distinct().forEach { it.recycle() }
        bytes
    }
}

/** Foto de una publicación: lado mayor de 1280 px, JPEG de menos de 400 KB (límite del servidor). */
object PostImage {
    const val MAX_SIDE = 1280
    private const val MAX_BYTES = 380 * 1024

    suspend fun fromUri(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        var quality = 85
        var bytes: ByteArray
        do {
            bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            quality -= 10
        } while (bytes.size > MAX_BYTES && quality > 25)
        bitmap.recycle()
        if (bytes.size > MAX_BYTES) throw IllegalStateException("La foto es demasiado pesada; prueba con otra")
        bytes
    }
}

/**
 * Caché en disco de imágenes del servidor (fotos de perfil). Vive en cacheDir: Android la puede
 * limpiar y no forma parte de los datos del usuario ni del respaldo. Los nombres de archivo de
 * PocketBase cambian con cada subida, así que una dirección nunca cambia de contenido.
 */
class RemoteImageCache(context: Context) {
    private val dir = File(context.cacheDir, "remote_images")

    suspend fun file(url: String): File? = withContext(Dispatchers.IO) {
        val name = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val target = File(dir.apply { mkdirs() }, name)
        if (target.length() > 0) return@withContext target
        runCatching {
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
            }
            try {
                if (connection.responseCode !in 200..299) return@runCatching null
                val temp = File(dir, "$name.tmp")
                connection.inputStream.use { input -> temp.outputStream().use { input.copyTo(it) } }
                if (temp.renameTo(target)) target else null
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    /** Borra lo más viejo si la caché pasa de [maxBytes]. */
    fun trim(maxBytes: Long = 30L * 1024 * 1024) {
        val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) break
            total -= f.length()
            f.delete()
        }
    }
}

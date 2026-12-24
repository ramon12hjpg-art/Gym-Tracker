package com.ramon.gymtracker.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.data.db.WorkoutEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Comprueba que exportar e importar conserva datos y fotos, y que un respaldo inválido no borra nada. */
@RunWith(AndroidJUnit4::class)
class BackupManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: GymDatabase
    private lateinit var photos: PhotoStorage
    private lateinit var backup: BackupManager

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).build()
        photos = PhotoStorage(context)
        photos.photosDir.deleteRecursively()
        backup = BackupManager(context, db, SettingsRepository(context), photos, com.ramon.gymtracker.data.catalog.ExerciseCatalog(context))
    }

    @After
    fun tearDown() {
        db.close()
        photos.photosDir.deleteRecursively()
    }

    private suspend fun addPhoto(name: String, bytes: ByteArray) {
        photos.fileFor(name).writeBytes(bytes)
        db.photoDao().insert(PhotoEntity(fileName = name, date = 1L))
    }

    @Test
    fun exportThenImport_restoresDataAndPhotos() = runBlocking {
        val original = byteArrayOf(1, 2, 3, 4)
        addPhoto("a.jpg", original)
        db.workoutDao().insertWorkout(WorkoutEntity(startedAt = 10L, finishedAt = 20L))
        val zip = File(context.cacheDir, "test-backup.zip")
        backup.export(Uri.fromFile(zip))

        // Cambios posteriores al respaldo
        db.photoDao().delete(db.backupDao().photos().single())
        photos.delete("a.jpg")
        addPhoto("b.jpg", byteArrayOf(9))

        backup.import(Uri.fromFile(zip))

        assertEquals(listOf("a.jpg"), db.backupDao().photos().map { it.fileName })
        assertEquals(listOf("a.jpg"), photos.photosDir.list()!!.toList())
        assertArrayEquals(original, photos.fileFor("a.jpg").readBytes())
        assertEquals(1, db.backupDao().workouts().size)
        assertFalse(File(context.filesDir, "photos_restore").exists())
        assertFalse(File(context.filesDir, "photos_previous").exists())
    }

    @Test
    fun invalidBackup_keepsCurrentDataAndPhotos() = runBlocking {
        addPhoto("b.jpg", byteArrayOf(9))
        val notABackup = File(context.cacheDir, "invalid.zip").apply { writeText("no es un zip") }

        val result = runCatching { backup.import(Uri.fromFile(notABackup)) }

        assertTrue(result.isFailure)
        assertEquals(listOf("b.jpg"), db.backupDao().photos().map { it.fileName })
        assertTrue(photos.fileFor("b.jpg").exists())
    }
}

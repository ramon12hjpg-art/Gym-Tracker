package com.ramon.gymtracker.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GoalEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.PersonalRecordEntity
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.data.db.RoutineDayMuscleEntity
import com.ramon.gymtracker.data.db.RoutineExerciseEntity
import com.ramon.gymtracker.data.db.SetSegmentEntity
import com.ramon.gymtracker.data.catalog.ExerciseCatalog
import com.ramon.gymtracker.data.db.WorkoutEntity
import com.ramon.gymtracker.data.db.WorkoutExerciseEntity
import com.ramon.gymtracker.data.db.WorkoutPostEntity
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupData(
    val formatVersion: Int,
    val createdAt: Long,
    val userName: String? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val exercises: List<ExerciseEntity>,
    val routineDayMuscles: List<RoutineDayMuscleEntity>,
    val routineExercises: List<RoutineExerciseEntity>,
    val workouts: List<WorkoutEntity>,
    val workoutExercises: List<WorkoutExerciseEntity>,
    val workoutSets: List<WorkoutSetEntity>,
    val bodyEntries: List<BodyEntryEntity>,
    val goals: List<GoalEntity>,
    val photos: List<PhotoEntity>,
    // Desde formatVersion 2. Con valor por defecto para seguir importando respaldos de la 1.
    val setSegments: List<SetSegmentEntity> = emptyList(),
    val personalRecords: List<PersonalRecordEntity> = emptyList(),
    // Desde la base versión 5 (1.10.0); vacío en respaldos anteriores.
    val workoutPosts: List<WorkoutPostEntity> = emptyList(),
    val restSeconds: Int? = null,
)

/** Respaldo en un ZIP con data.json y la carpeta photos/. */
class BackupManager(
    private val context: Context,
    private val db: GymDatabase,
    private val settings: SettingsRepository,
    private val photoStorage: PhotoStorage,
    private val catalog: ExerciseCatalog,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val dao = db.backupDao()

    suspend fun export(destination: Uri): Unit = withContext(Dispatchers.IO) {
        val userSettings = settings.current()
        val data = BackupData(
            formatVersion = FORMAT_VERSION,
            createdAt = System.currentTimeMillis(),
            userName = userSettings.userName,
            weightUnit = userSettings.weightUnit,
            exercises = dao.exercises(),
            routineDayMuscles = dao.routineDayMuscles(),
            routineExercises = dao.routineExercises(),
            workouts = dao.workouts(),
            workoutExercises = dao.workoutExercises(),
            workoutSets = dao.workoutSets(),
            bodyEntries = dao.bodyEntries(),
            goals = dao.goals(),
            photos = dao.photos(),
            setSegments = dao.setSegments(),
            personalRecords = dao.personalRecords(),
            workoutPosts = dao.workoutPosts(),
            restSeconds = userSettings.restSeconds,
        )
        val output = context.contentResolver.openOutputStream(destination) ?: error("No se pudo abrir el archivo")
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(DATA_ENTRY))
            zip.write(json.encodeToString(BackupData.serializer(), data).toByteArray())
            zip.closeEntry()
            // Fotos de progreso y fotos propias de ejercicios (ambas viven en filesDir/photos).
            val fileNames = data.photos.map { it.fileName } + data.exercises.mapNotNull { it.photoFileName }
            fileNames.distinct().forEach { fileName ->
                val file = photoStorage.fileFor(fileName)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry(PHOTOS_PREFIX + fileName))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /**
     * Reemplaza todos los datos actuales con los del respaldo.
     * Orden seguro: primero se extrae todo (si falla, no se tocó nada), luego se reemplaza la base en
     * una transacción y al final se intercambian las fotos sin borrar las actuales antes de tiempo.
     */
    suspend fun import(source: Uri): Unit = withContext(Dispatchers.IO) {
        val tempDir = photoStorage.newStagingDir()
        try {
            var data: BackupData? = null
            val input = context.contentResolver.openInputStream(source) ?: error("No se pudo abrir el archivo")
            ZipInputStream(input.buffered()).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    when {
                        entry.name == DATA_ENTRY ->
                            data = json.decodeFromString(BackupData.serializer(), zip.readBytes().decodeToString())
                        entry.name.startsWith(PHOTOS_PREFIX) && !entry.isDirectory -> {
                            // Evita rutas maliciosas: solo se usa el nombre del archivo.
                            val name = File(entry.name).name
                            File(tempDir, name).outputStream().use { zip.copyTo(it) }
                        }
                    }
                }
            }
            val backup = data ?: error("El archivo no es un respaldo de Gym Tracker")
            require(backup.formatVersion <= FORMAT_VERSION) { "El respaldo es de una versión más nueva de la app" }

            db.withTransaction {
                val sql = db.openHelper.writableDatabase
                TABLES_CHILD_FIRST.forEach { sql.execSQL("DELETE FROM $it") }
                dao.insertExercises(backup.exercises)
                dao.insertRoutineDayMuscles(backup.routineDayMuscles)
                dao.insertRoutineExercises(backup.routineExercises)
                dao.insertWorkouts(backup.workouts)
                dao.insertWorkoutExercises(backup.workoutExercises)
                dao.insertWorkoutSets(backup.workoutSets)
                dao.insertBodyEntries(backup.bodyEntries)
                dao.insertGoals(backup.goals)
                dao.insertPhotos(backup.photos)
                dao.insertSetSegments(backup.setSegments)
                dao.insertPersonalRecords(backup.personalRecords)
                dao.insertWorkoutPosts(backup.workoutPosts)
            }
            photoStorage.replaceAllWith(tempDir)
            backup.userName?.let { settings.setUserName(it) }
            settings.setWeightUnit(backup.weightUnit)
            backup.restSeconds?.let { settings.setRestSeconds(it) }
            // Los ejercicios importados pueden venir sin enlace al catálogo: volver a sincronizar.
            settings.setCatalogVersion(0)
            catalog.syncInto(db, settings)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private companion object {
        const val FORMAT_VERSION = 2
        const val DATA_ENTRY = "data.json"
        const val PHOTOS_PREFIX = "photos/"
        val TABLES_CHILD_FIRST = listOf(
            "set_segments", "workout_sets", "workout_exercises", "workouts", "routine_exercises",
            "routine_day_muscles", "goals", "body_entries", "photos", "personal_records", "workout_posts", "exercises",
        )
    }
}

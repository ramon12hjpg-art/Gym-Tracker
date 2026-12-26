package com.ramon.gymtracker.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Historial de versiones (ver docs/DATABASE.md):
 * - 1: versión inicial.
 * - 2: catálogo (exercises.catalogKey/equipment), tipos de serie (workout_sets.type), etapas de
 *   drop set / rest-pause (set_segments), superseries (workout_exercises.supersetGroup) y récords
 *   manuales (personal_records). Solo agrega columnas con valor por defecto y tablas nuevas.
 * - 3: body_entries.heightCm, leanMassPercent y muscleMassPercent (columnas opcionales nuevas).
 * - 4: exercises.baseWeightKg, note y photoFileName (calculadora de discos, nota fija y foto propia).
 * - 5: tabla nueva workout_posts (entrenamientos compartidos en el Feed y su cola de envío).
 */
@Database(
    entities = [
        ExerciseEntity::class,
        RoutineDayMuscleEntity::class,
        RoutineExerciseEntity::class,
        WorkoutEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        SetSegmentEntity::class,
        BodyEntryEntity::class,
        GoalEntity::class,
        PhotoEntity::class,
        PersonalRecordEntity::class,
        WorkoutPostEntity::class,
    ],
    version = 5,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
    ],
)
abstract class GymDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun routineDao(): RoutineDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun bodyDao(): BodyDao
    abstract fun goalDao(): GoalDao
    abstract fun photoDao(): PhotoDao
    abstract fun personalRecordDao(): PersonalRecordDao
    abstract fun backupDao(): BackupDao
    abstract fun workoutPostDao(): WorkoutPostDao

    companion object {
        const val NAME = "gym_tracker.db"

        // Nunca agregar fallbackToDestructiveMigration: un error de migración debe detener la app,
        // no borrar los datos del usuario.
        fun create(context: Context): GymDatabase =
            Room.databaseBuilder(context, GymDatabase::class.java, NAME).build()
    }
}

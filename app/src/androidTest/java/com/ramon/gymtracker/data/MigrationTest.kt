package com.ramon.gymtracker.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.SetType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La migración 1 → 2 debe conservar todos los datos de la versión 1. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), GymDatabase::class.java)

    @Test
    fun migra1a2ConservandoDatos() {
        helper.createDatabase(dbName, 1).apply {
            execSQL("INSERT INTO exercises (id, name, muscleGroup, type, isCustom, isArchived) VALUES (1, 'Press de banca', 'PECHO', 'REPS', 0, 0)")
            execSQL("INSERT INTO exercises (id, name, muscleGroup, type, isCustom, isArchived) VALUES (2, 'Mi ejercicio', 'ESPALDA', 'REPS', 1, 0)")
            execSQL("INSERT INTO routine_day_muscles (dayOfWeek, muscleGroup) VALUES (1, 'PECHO')")
            execSQL("INSERT INTO routine_exercises (dayOfWeek, exerciseId, position) VALUES (1, 1, 0)")
            execSQL("INSERT INTO workouts (id, startedAt, finishedAt, routineDayOfWeek) VALUES (1, 1000, 5000, 1)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, exerciseName, muscleGroup, exerciseType, position) VALUES (1, 1, 1, 'Press de banca', 'PECHO', 'REPS', 0)")
            execSQL("INSERT INTO workout_sets (id, workoutExerciseId, position, weightKg, reps, isCompleted) VALUES (1, 1, 0, 80.0, 8, 1)")
            execSQL("INSERT INTO workout_sets (id, workoutExerciseId, position, weightKg, reps, isCompleted) VALUES (2, 1, 1, 80.0, 7, 1)")
            execSQL("INSERT INTO body_entries (id, date, weightKg) VALUES (1, 20000, 80.5)")
            execSQL("INSERT INTO goals (id, type, title, startValue, targetValue, createdAt) VALUES (1, 'BODY_WEIGHT', 'Meta', 85.0, 78.0, 1000)")
            execSQL("INSERT INTO photos (id, fileName, date, note) VALUES (1, 'a.jpg', 1000, 'nota')")
            close()
        }

        helper.runMigrationsAndValidate(dbName, 2, true).apply {
            query("SELECT COUNT(*) FROM routine_exercises").use { it.moveToFirst(); assertEquals(1, it.getInt(0)) }
            query("SELECT COUNT(*) FROM exercises").use { it.moveToFirst(); assertEquals(2, it.getInt(0)) }
            query("SELECT type FROM workout_sets ORDER BY id").use {
                while (it.moveToNext()) assertEquals("NORMAL", it.getString(0))
            }
            close()
        }

        // Abrir con Room (como la app) y leer con los DAOs.
        val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java, dbName).build()
        try {
            runBlocking {
                val workout = db.workoutDao().getWorkout(1)!!
                val exercise = workout.exercises.single()
                assertNull(exercise.exercise.supersetGroup)
                assertEquals(listOf(SetType.NORMAL, SetType.NORMAL), exercise.sortedSets.map { it.type })
                assertEquals(listOf(8, 7), exercise.sortedSets.map { it.reps })
                assertEquals(1, db.routineDao().getRoutineExercisesForDay(1).size)
                assertEquals(80.5, db.bodyDao().getLatestWeight()!!.weightKg!!, 0.001)
                assertEquals(1, db.backupDao().goals().size)
                assertEquals(1, db.backupDao().photos().size)
                assertEquals(0, db.backupDao().personalRecords().size)
                val custom = db.exerciseDao().getById(2)!!
                assertEquals(true, custom.isCustom)
                assertNull(custom.catalogKey)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun migra2a3ConservandoMedidas() {
        helper.createDatabase(dbName, 2).apply {
            execSQL("INSERT INTO body_entries (id, date, weightKg, bodyFatPercent, waistCm) VALUES (1, 20000, 63.0, 18.0, 80.0)")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 3, true).apply {
            query("SELECT weightKg, bodyFatPercent, waistCm, heightCm, leanMassPercent, muscleMassPercent FROM body_entries").use {
                it.moveToFirst()
                assertEquals(63.0, it.getDouble(0), 0.001)
                assertEquals(18.0, it.getDouble(1), 0.001)
                assertEquals(80.0, it.getDouble(2), 0.001)
                assertEquals(true, it.isNull(3) && it.isNull(4) && it.isNull(5))
            }
            close()
        }
    }

    @Test
    fun migra3a4ConservandoEjercicios() {
        helper.createDatabase(dbName, 3).apply {
            execSQL("INSERT INTO exercises (id, name, muscleGroup, type, isCustom, isArchived, catalogKey, equipment) VALUES (7, 'Press banca', 'PECHO', 'REPS', 0, 0, 'Barbell_Bench_Press', 'BARRA')")
            execSQL("INSERT INTO workouts (id, startedAt, finishedAt) VALUES (1, 1000, 2000)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, exerciseName, muscleGroup, exerciseType, position) VALUES (1, 1, 7, 'Press banca', 'PECHO', 'REPS', 0)")
            execSQL("INSERT INTO workout_sets (id, workoutExerciseId, position, weightKg, reps, isCompleted, type) VALUES (1, 1, 0, 60.0, 8, 1, 'NORMAL')")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 4, true).apply {
            query("SELECT name, equipment, baseWeightKg, note, photoFileName FROM exercises WHERE id = 7").use {
                it.moveToFirst()
                assertEquals("Press banca", it.getString(0))
                assertEquals("BARRA", it.getString(1))
                assertEquals(true, it.isNull(2))
                assertEquals("", it.getString(3))
                assertEquals(true, it.isNull(4))
            }
            query("SELECT weightKg, reps FROM workout_sets").use {
                it.moveToFirst()
                assertEquals(60.0, it.getDouble(0), 0.001)
                assertEquals(8, it.getInt(1))
            }
            close()
        }
    }

    @Test
    fun migra4a5AgregaPublicacionesSinTocarDatos() {
        helper.createDatabase(dbName, 4).apply {
            execSQL("INSERT INTO exercises (id, name, muscleGroup, type, isCustom, isArchived, note) VALUES (7, 'Sentadilla', 'CUADRICEPS', 'REPS', 0, 0, 'Bajar lento')")
            execSQL("INSERT INTO workouts (id, startedAt, finishedAt) VALUES (1, 1000, 2000)")
            execSQL("INSERT INTO workout_exercises (id, workoutId, exerciseId, exerciseName, muscleGroup, exerciseType, position) VALUES (1, 1, 7, 'Sentadilla', 'CUADRICEPS', 'REPS', 0)")
            execSQL("INSERT INTO workout_sets (id, workoutExerciseId, position, weightKg, reps, isCompleted, type) VALUES (1, 1, 0, 80.0, 5, 1, 'NORMAL')")
            close()
        }
        helper.runMigrationsAndValidate(dbName, 5, true).apply {
            query("SELECT COUNT(*) FROM workout_posts").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
            execSQL("INSERT INTO workout_posts (workoutId, accountId, note, summaryJson, createdAt, remoteId) VALUES (1, 'abc', '', '{}', 3000, NULL)")
            query("SELECT note FROM exercises WHERE id = 7").use { it.moveToFirst(); assertEquals("Bajar lento", it.getString(0)) }
            query("SELECT weightKg, reps FROM workout_sets").use {
                it.moveToFirst()
                assertEquals(80.0, it.getDouble(0), 0.001)
                assertEquals(5, it.getInt(1))
            }
            close()
        }
    }
}

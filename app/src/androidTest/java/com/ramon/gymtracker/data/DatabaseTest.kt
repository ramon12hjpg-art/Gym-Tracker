package com.ramon.gymtracker.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.NewRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Comprueba que los datos se guardan y recuperan con Room y que el historial es independiente de la rutina. */
@RunWith(AndroidJUnit4::class)
class DatabaseTest {
    private lateinit var db: GymDatabase
    private lateinit var repository: WorkoutRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GymDatabase::class.java).build()
        repository = WorkoutRepository(db)
    }

    @After
    fun tearDown() = db.close()

    private suspend fun completeAllSets(workoutId: Long, kg: Double, reps: Int) {
        db.workoutDao().getWorkout(workoutId)!!.exercises.flatMap { it.sets }.forEach {
            db.workoutDao().updateSetWeight(it.id, kg)
            db.workoutDao().updateSetReps(it.id, reps)
            db.workoutDao().updateSetCompleted(it.id, true)
        }
    }

    @Test
    fun entrenamientoCompletoConRecordYRutinaIndependiente() = runBlocking {
        val benchId = db.exerciseDao().insert(ExerciseEntity(name = "Press de banca", muscleGroup = MuscleGroup.PECHO))
        db.routineDao().setDayMuscles(1, setOf(MuscleGroup.PECHO))
        db.routineDao().setDayGroupExercises(1, MuscleGroup.PECHO, listOf(benchId))

        // Primer entrenamiento.
        val first = repository.startWorkout(1)
        assertEquals(first, repository.startWorkout(1)) // no se duplica el entrenamiento en curso
        completeAllSets(first, kg = 50.0, reps = 8)
        assertTrue(repository.finishWorkout(first)!!.isEmpty()) // primera vez: sin récord
        assertNull(db.workoutDao().getActiveWorkout())

        // Segundo entrenamiento: series prellenadas con la última vez y nuevo récord.
        val second = repository.startWorkout(1)
        val prefilled = db.workoutDao().getWorkout(second)!!.exercises.single().sets.single()
        assertEquals(50.0, prefilled.weightKg, 0.001)
        assertEquals(8, prefilled.reps)
        completeAllSets(second, kg = 55.0, reps = 6)
        assertEquals(listOf(NewRecord.Weight("Press de banca", 55.0, 6)), repository.finishWorkout(second))

        // Cambiar la rutina no altera el historial.
        db.routineDao().setDayMuscles(1, emptySet())
        db.exerciseDao().update(db.exerciseDao().getById(benchId)!!.copy(name = "Otro nombre", isArchived = true))
        val history = db.workoutDao().observeFinishedSummaries().first()
        assertEquals(2, history.size)
        assertEquals("Press de banca", db.workoutDao().getWorkout(first)!!.exercises.single().exercise.exerciseName)
        assertTrue(db.routineDao().getRoutineExercisesForDay(1).isEmpty())
    }

    @Test
    fun finalizarSinSeriesMarcadasDescarta() = runBlocking {
        val id = db.exerciseDao().insert(ExerciseEntity(name = "Sentadilla", muscleGroup = MuscleGroup.CUADRICEPS))
        val workoutId = repository.startWorkout(null)
        repository.addExercise(workoutId, db.exerciseDao().getById(id)!!)
        assertNotNull(db.workoutDao().getActiveWorkout())
        assertNull(repository.finishWorkout(workoutId))
        assertNull(db.workoutDao().getWorkout(workoutId))
    }
}

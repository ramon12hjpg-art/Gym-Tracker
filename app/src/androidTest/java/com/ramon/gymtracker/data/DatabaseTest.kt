package com.ramon.gymtracker.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.MuscleGroup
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
    fun entrenamientoCompletoYRutinaIndependiente() = runBlocking {
        val benchId = db.exerciseDao().insert(ExerciseEntity(name = "Press de banca", muscleGroup = MuscleGroup.PECHO))
        db.routineDao().setDayMuscles(1, setOf(MuscleGroup.PECHO))
        db.routineDao().setDayGroupExercises(1, MuscleGroup.PECHO, listOf(benchId))

        // Primer entrenamiento.
        val first = repository.startWorkout(1)
        assertEquals(first, repository.startWorkout(1)) // no se duplica el entrenamiento en curso
        completeAllSets(first, kg = 50.0, reps = 8)
        assertEquals(first, repository.finishWorkout(first))
        assertNull(db.workoutDao().getActiveWorkout())

        // Segundo entrenamiento: series prellenadas con la última vez.
        val second = repository.startWorkout(1)
        val prefilled = db.workoutDao().getWorkout(second)!!.exercises.single().sets.single()
        assertEquals(50.0, prefilled.weightKg, 0.001)
        assertEquals(8, prefilled.reps)
        completeAllSets(second, kg = 55.0, reps = 6)
        assertEquals(second, repository.finishWorkout(second))

        // Cambiar la rutina no altera el historial.
        db.routineDao().setDayMuscles(1, emptySet())
        db.exerciseDao().update(db.exerciseDao().getById(benchId)!!.copy(name = "Otro nombre", isArchived = true))
        val history = db.workoutDao().observeFinishedSummaries().first()
        assertEquals(2, history.size)
        assertEquals("Press de banca", db.workoutDao().getWorkout(first)!!.exercises.single().exercise.exerciseName)
        assertTrue(db.routineDao().getRoutineExercisesForDay(1).isEmpty())
    }

    @Test
    fun dropSetSuperserieYTipos() = runBlocking {
        val a = db.exerciseDao().insert(ExerciseEntity(name = "Curl", muscleGroup = MuscleGroup.BICEPS))
        val b = db.exerciseDao().insert(ExerciseEntity(name = "Extensión", muscleGroup = MuscleGroup.TRICEPS))
        val workoutId = repository.startWorkout(null)
        val weA = repository.addExercise(workoutId, db.exerciseDao().getById(a)!!)
        val weB = repository.addExercise(workoutId, db.exerciseDao().getById(b)!!)

        // Superserie entre ambos ejercicios; al quitar uno, la superserie desaparece.
        repository.linkSuperset(workoutId, listOf(weA, weB))
        val linked = db.workoutDao().getWorkout(workoutId)!!.exercises
        assertEquals(1, linked.map { it.exercise.supersetGroup }.distinct().size)
        assertNotNull(linked.first().exercise.supersetGroup)

        // Drop set con dos etapas; la etapa vacía se elimina al finalizar.
        val set = db.workoutDao().getSets(weA).single()
        db.workoutDao().updateSetWeight(set.id, 20.0)
        db.workoutDao().updateSetReps(set.id, 10)
        repository.setSetType(set.id, SetType.DROP)
        val firstDrop = db.workoutDao().getSegments(set.id).single()
        assertEquals(16.0, firstDrop.weightKg, 0.001) // ~20 % menos, redondeado a 0.5
        repository.updateSegmentReps(firstDrop.id, 8)
        repository.addSegment(set.id)
        assertEquals(2, db.workoutDao().getSegments(set.id).size)
        db.workoutDao().updateSetCompleted(set.id, true)

        // Serie de calentamiento en el otro ejercicio.
        val setB = db.workoutDao().getSets(weB).single()
        repository.setSetType(setB.id, SetType.WARMUP)
        db.workoutDao().updateSetReps(setB.id, 12)
        db.workoutDao().updateSetCompleted(setB.id, true)

        assertEquals(workoutId, repository.finishWorkout(workoutId))
        val saved = db.workoutDao().getWorkout(workoutId)!!
        val drop = saved.exercises.first { it.exercise.id == weA }
        assertEquals(SetType.DROP, drop.sets.single().type)
        assertEquals(listOf(8), drop.segments.map { it.reps }) // la etapa sin reps se quitó
        val summary = db.workoutDao().observeFinishedSummaries().first().single()
        assertEquals(2, summary.setCount)
        assertEquals(1, summary.workingSetCount) // el calentamiento no cuenta

        // Cambiar el tipo de vuelta a normal borra las etapas.
        repository.setSetType(drop.sets.single().id, SetType.NORMAL)
        assertTrue(db.workoutDao().getSegments(drop.sets.single().id).isEmpty())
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

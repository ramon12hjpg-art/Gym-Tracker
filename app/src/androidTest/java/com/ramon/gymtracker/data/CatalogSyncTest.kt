package com.ramon.gymtracker.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ramon.gymtracker.data.catalog.ExerciseCatalog
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.RoutineDayMuscleEntity
import com.ramon.gymtracker.data.db.RoutineExerciseEntity
import com.ramon.gymtracker.data.db.WorkoutEntity
import com.ramon.gymtracker.data.db.WorkoutExerciseEntity
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Los ejercicios propios con el mismo nombre que uno del catálogo se enlazan o se unen sin perder datos. */
@RunWith(AndroidJUnit4::class)
class CatalogSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var db: GymDatabase
    private val settings = SettingsRepository(context)
    private val catalog = ExerciseCatalog(context)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, GymDatabase::class.java).build()
        runBlocking { settings.setCatalogVersion(0) }
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun unePersonalizadosConElCatalogo() = runBlocking {
        val dao = db.exerciseDao()
        // Gemelo ya enlazado por una sincronización anterior + uno propio escrito distinto.
        val twin = dao.insert(ExerciseEntity(name = "Press inclinado en máquina", muscleGroup = MuscleGroup.PECHO, catalogKey = "leverage_incline_chest_press"))
        val customPress = dao.insert(ExerciseEntity(name = "press inclinado en maquina", muscleGroup = MuscleGroup.PECHO, isCustom = true))
        // Propio que solo coincide por el nombre anterior (legacyName) del catálogo.
        val rearDelt = dao.insert(ExerciseEntity(name = "Hombro posterior en máquina", muscleGroup = MuscleGroup.HOMBROS, isCustom = true))
        // Propio en otro grupo que el del catálogo, puesto en un día de femoral.
        val squat = dao.insert(ExerciseEntity(name = "sentadilla", muscleGroup = MuscleGroup.FEMORAL, isCustom = true))
        db.routineDao().insertDayMuscles(listOf(RoutineDayMuscleEntity(6, MuscleGroup.FEMORAL), RoutineDayMuscleEntity(1, MuscleGroup.PECHO)))
        db.routineDao().insertRoutineExercises(
            listOf(RoutineExerciseEntity(1, customPress, 0), RoutineExerciseEntity(6, squat, 0), RoutineExerciseEntity(2, rearDelt, 0))
        )
        val workoutId = db.workoutDao().insertWorkout(WorkoutEntity(startedAt = 1000, finishedAt = 2000))
        db.workoutDao().insertExercise(
            WorkoutExerciseEntity(workoutId = workoutId, exerciseId = customPress, exerciseName = "press inclinado en maquina",
                muscleGroup = MuscleGroup.PECHO, exerciseType = com.ramon.gymtracker.data.model.ExerciseType.REPS, position = 0)
        )

        catalog.syncInto(db, settings)

        // El repetido se archiva y su rutina e historial pasan al del catálogo.
        assertTrue(dao.getById(customPress)!!.isArchived)
        assertEquals(listOf(twin), db.routineDao().getRoutineExercisesForDay(1).map { it.exercise.id })
        assertEquals(twin, db.workoutDao().getWorkout(workoutId)!!.exercises.single().exercise.exerciseId)
        // El de nombre anterior se enlaza y toma el nombre nuevo.
        val delt = dao.getById(rearDelt)!!
        assertEquals("reverse_machine_flyes", delt.catalogKey)
        assertEquals("Pájaros en pec deck", delt.name)
        assertFalse(delt.isCustom)
        // La sentadilla se enlaza y sigue apareciendo el sábado (se agrega su grupo a ese día).
        assertEquals("barbell_squat", dao.getById(squat)!!.catalogKey)
        assertTrue(db.routineDao().getDayMuscles().any { it.dayOfWeek == 6 && it.muscleGroup == MuscleGroup.CUADRICEPS })
        // No quedan dos activos con el mismo nombre.
        val active = dao.getAll().filter { !it.isArchived }
        assertEquals(active.size, active.map { com.ramon.gymtracker.domain.ExerciseNames.normalize(it.name) }.toSet().size)
    }
}

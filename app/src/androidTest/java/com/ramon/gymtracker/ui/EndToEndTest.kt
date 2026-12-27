package com.ramon.gymtracker.ui

import android.Manifest
import android.database.Cursor
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ramon.gymtracker.GymTrackerApp
import com.ramon.gymtracker.MainActivity
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.domain.Sex
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * Pruebas de punta a punta (E2E): abren la app real y la usan como una persona, tocando la pantalla.
 * Comprueban lo que se ve y lo que quedó guardado en la base.
 *
 * CUIDADO: usan la base real de la app del dispositivo y borran entrenamientos, rutina, registros
 * corporales, objetivos y récords antes de cada prueba. Corren en el emulador de GitHub Actions;
 * nunca las corras en el teléfono del usuario (ver CLAUDE.md).
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<GymTrackerApp>()
    private val container get() = app.container
    private val sql get() = container.database.openHelper.writableDatabase
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() = runBlocking {
        for (table in listOf(
            "set_segments", "workout_sets", "workout_exercises", "workouts", "routine_exercises",
            "routine_day_muscles", "body_entries", "goals", "personal_records",
        )) {
            sql.execSQL("DELETE FROM $table")
        }
        // Sin avisos de primera vez que tapen la pantalla (cuenta, permiso de notificaciones, bloqueo).
        val settings = container.settingsRepository
        settings.setAccountOfferShown()
        settings.setNotificationsAsked()
        settings.setAppLockEnabled(false)
        settings.setWeightUnit(WeightUnit.KG)
        settings.setPersonalData("Prueba", Sex.MALE, 1995)
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        scenario?.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    /** Peso y estatura de ayer: así "Tus datos" ya está completo y no aparece. */
    private fun seedBody() = runBlocking {
        container.database.bodyDao().insert(
            BodyEntryEntity(date = LocalDate.now().minusDays(1).toEpochDay(), weightKg = 80.0, heightCm = 178.0)
        )
    }

    /** Espera la condición; si no se cumple, falla con el árbol de la pantalla para saber qué se veía. */
    private fun waitOrDump(what: () -> String, timeoutMs: Long, condition: () -> Boolean) {
        try {
            compose.waitUntil(timeoutMs, condition)
        } catch (e: ComposeTimeoutException) {
            val tree = runCatching { compose.onAllNodes(isRoot()).printToString(maxDepth = 30) }.getOrElse { "(sin árbol: $it)" }
            throw AssertionError("No se cumplió: ${what()}\n$tree", e)
        }
    }

    private fun waitForText(text: String, timeoutMs: Long = 20_000) =
        waitOrDump({ "texto \"$text\"" }, timeoutMs) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForDescription(text: String, timeoutMs: Long = 20_000) =
        waitOrDump({ "descripción \"$text\"" }, timeoutMs) { compose.onAllNodes(hasContentDescription(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForQuery(query: String, expected: String, timeoutMs: Long = 10_000) =
        waitOrDump({ "$query = $expected (hay: ${queryRows(query)})" }, timeoutMs) { queryRows(query) == expected }

    /** Resultado de una consulta como texto: filas con "|" y columnas con ",". */
    private fun queryRows(query: String): String = sql.query(query).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add((0 until cursor.columnCount).joinToString(",") { i ->
                    when (cursor.getType(i)) {
                        Cursor.FIELD_TYPE_NULL -> "null"
                        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(i).toString()
                        else -> cursor.getString(i)
                    }
                })
            }
        }.joinToString("|")
    }

    private fun clickText(text: String): SemanticsNodeInteraction =
        compose.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()

    @Test
    fun primeraVez_pideTusDatosYGuardaPesoYEstatura() {
        // Sin registros corporales, "Tus datos" es obligatoria al abrir.
        launch()
        waitForText("Tus datos")
        compose.onNode(hasSetTextAction() and hasText("Estatura (cm)")).performScrollTo().performTextInput("180")
        compose.onNode(hasSetTextAction() and hasText("Peso (kg)")).performScrollTo().performTextInput("82")
        compose.onNode(hasText("Continuar") and hasClickAction()).performScrollTo().performClick()

        waitForQuery("SELECT weightKg, heightCm FROM body_entries", "82.0,180.0")
        waitForText("Hola, Prueba")
    }

    @Test
    fun entrenamientoLibre_marcarSerieYFinalizar_quedaEnElHistorial() {
        seedBody()
        launch()
        waitForText("Entrenamiento libre")
        clickText("Entrenamiento libre")

        waitForText("Agregar ejercicio")
        clickText("Agregar ejercicio")
        compose.onNode(hasSetTextAction()).performTextInput("Press de banca")
        // El campo de búsqueda también dice "Press de banca": se elige la fila de la lista, no el campo.
        val result = hasText("Press de banca") and hasClickAction() and !hasSetTextAction()
        waitOrDump({ "resultado Press de banca" }, 20_000) { compose.onAllNodes(result).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(result).onFirst().performClick()

        // Abre el ejercicio (ya en la lista del entrenamiento) y llena la primera serie.
        waitForText("0 de 1 ejercicio completados")
        compose.onAllNodes(result).onFirst().performClick()
        waitForDescription("Peso de la serie 1")
        compose.onNode(hasContentDescription("Peso de la serie 1")).performTextInput("60")
        compose.onNode(hasContentDescription("Repeticiones de la serie 1")).performTextInput("8")
        waitForQuery("SELECT weightKg, reps FROM workout_sets", "60.0,8")
        compose.onAllNodes(hasContentDescription("Marcar serie como hecha")).onFirst().performClick()
        waitForQuery("SELECT isCompleted FROM workout_sets", "1")

        compose.onNode(hasContentDescription("Volver")).performClick()
        waitForText("Finalizar entrenamiento")
        compose.onNode(hasText("Finalizar entrenamiento") and hasClickAction()).performScrollTo().performClick()
        compose.onNode(hasText("Finalizar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()

        waitForQuery("SELECT COUNT(*) FROM workouts WHERE finishedAt IS NOT NULL", "1")
        assertEquals("60.0,8", queryRows("SELECT weightKg, reps FROM workout_sets WHERE isCompleted = 1"))
        // Al finalizar se abre el detalle del entrenamiento con el ejercicio.
        waitForText("Press de banca")
    }

    @Test
    fun cuerpo_nuevoRegistroDePeso_seGuardaYSeMuestra() {
        seedBody()
        launch()
        waitForText("Entreno")
        clickText("Entreno")
        waitForText("Progreso")
        clickText("Progreso")
        waitForDescription("Agregar registro corporal")
        compose.onNode(hasContentDescription("Agregar registro corporal")).performClick()

        waitForText("Nuevo registro")
        compose.onNode(hasSetTextAction() and hasText("Peso corporal")).performTextInput("79.5")
        compose.onNode(hasText("Guardar") and hasClickAction() and hasAnyAncestor(isDialog())).performClick()

        val today = LocalDate.now().toEpochDay()
        waitForQuery("SELECT weightKg FROM body_entries WHERE date = $today", "79.5")
        waitForText("Peso actual")
    }
}

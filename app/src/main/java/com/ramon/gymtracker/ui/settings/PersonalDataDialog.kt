package com.ramon.gymtracker.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.domain.ProfileData
import com.ramon.gymtracker.domain.Sex
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatNumber
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.social.ChoiceChips
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Lo que ya hay guardado; null mientras carga. */
data class PersonalData(
    val name: String,
    val sex: Sex?,
    val birthYear: Int?,
    val weightKg: Double?,
    val heightCm: Double?,
    val unit: WeightUnit,
) {
    val complete: Boolean get() = ProfileData.isComplete(sex, birthYear, weightKg, heightCm, LocalDate.now().year)
}

class PersonalDataViewModel(private val settings: SettingsRepository, private val database: GymDatabase) : ViewModel() {
    val data: StateFlow<PersonalData?> = combine(
        settings.settings,
        database.bodyDao().observeLatestWeight(),
        database.bodyDao().observeLatestHeight(),
    ) { s, weight, height ->
        PersonalData(s.userName.orEmpty(), s.sex, s.birthYear, weight?.weightKg, height?.heightCm, s.weightUnit)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Guarda sexo, año y nombre en Ajustes. Si el peso o la estatura cambiaron (o faltaban), agrega un
     * registro corporal de hoy con los dos; si no cambiaron, no toca el historial.
     */
    fun save(name: String, sex: Sex, birthYear: Int, weightKg: Double, heightCm: Double, onDone: () -> Unit) {
        viewModelScope.launch {
            val current = data.first { it != null }!!
            settings.setPersonalData(name, sex, birthYear)
            if (current.weightKg != weightKg || current.heightCm != heightCm) {
                database.bodyDao().insert(
                    BodyEntryEntity(date = LocalDate.now().toEpochDay(), weightKg = weightKg, heightCm = heightCm),
                )
            }
            onDone()
        }
    }
}

/**
 * Pantalla "Tus datos". Con [required] no se puede cerrar sin guardar (bienvenida o datos faltantes);
 * desde Ajustes se puede cancelar.
 */
@Composable
fun PersonalDataDialog(required: Boolean, onDone: () -> Unit) {
    val viewModel = appViewModel { c, _ -> PersonalDataViewModel(c.settingsRepository, c.database) }
    val data by viewModel.data.collectAsStateWithLifecycle()
    val current = data ?: return
    PersonalDataForm(current, required, onCancel = onDone) { name, sex, year, kg, cm ->
        viewModel.save(name, sex, year, kg, cm, onDone)
    }
}

@Composable
private fun PersonalDataForm(
    initial: PersonalData,
    required: Boolean,
    onCancel: () -> Unit,
    onSave: (String, Sex, Int, Double, Double) -> Unit,
) {
    val unit = initial.unit
    val year = LocalDate.now().year
    var name by rememberSaveable { mutableStateOf(initial.name) }
    var sex by rememberSaveable { mutableStateOf(initial.sex?.takeIf { it in ProfileData.sexOptions }) }
    var birth by rememberSaveable { mutableStateOf(initial.birthYear?.toString().orEmpty()) }
    var weight by rememberSaveable { mutableStateOf(initial.weightKg?.let { formatNumber(unit.fromKg(it), 1) }.orEmpty()) }
    var height by rememberSaveable { mutableStateOf(initial.heightCm?.let { formatNumber(it, 1) }.orEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var saving by rememberSaveable { mutableStateOf(false) }

    val birthYear = birth.toIntOrNull()
    val weightKg = parseDecimal(weight)?.let(unit::toKg)
    val heightCm = parseDecimal(height)
    val birthError = ProfileData.birthYearError(birthYear, year)
    val weightError = ProfileData.weightError(weightKg, unit)
    val heightError = ProfileData.heightError(heightCm)
    val valid = sex != null && birthError == null && weightError == null && heightError == null

    Dialog(
        onDismissRequest = { if (!required) onCancel() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !required, dismissOnClickOutside = false),
    ) {
        Scaffold(
            topBar = { GymTopBar("Tus datos", onBack = if (required) null else onCancel) },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    if (required) "Para calcular tu IMC, tus rutinas recomendadas y tu rango en cada músculo necesitamos " +
                        "estos datos. Se guardan solo en este teléfono."
                    else "Se guardan solo en este teléfono. Si cambias tu peso o estatura se agrega un registro corporal de hoy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Nombre (opcional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth(),
                )
                ChoiceChips("Sexo", ProfileData.sexOptions, sex, { it.label }) { sex = it }
                if (tried && sex == null) Text("Elige una opción", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                NumberField(birth, { birth = it.filter(Char::isDigit).take(4) }, "Año de nacimiento", if (tried || birth.length == 4) birthError else null, decimal = false)
                NumberField(height, { height = it.take(6) }, "Estatura (cm)", if (tried || height.isNotEmpty()) heightError else null)
                NumberField(weight, { weight = it.take(6) }, "Peso (${unit.label})", if (tried || weight.isNotEmpty()) weightError else null)
                Button(
                    onClick = {
                        tried = true
                        val s = sex
                        if (valid && s != null && !saving) {
                            saving = true
                            onSave(name, s, birthYear!!, weightKg!!, heightCm!!)
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (required) "Continuar" else "Guardar") }
                if (!required) TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Cancelar") }
            }
        }
    }
    LaunchedEffect(Unit) { if (!required) tried = true }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, error: String?, decimal: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

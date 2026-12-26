package com.ramon.gymtracker.ui.training

import com.ramon.gymtracker.ui.components.exercisePhoto
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.ui.components.ListRow
import com.ramon.gymtracker.ui.components.ExerciseThumb
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.data.catalog.Equipment
import java.text.Normalizer

private fun String.normalized(): String =
    Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

/** Hoja inferior para buscar y elegir un ejercicio de toda la biblioteca. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseSearchSheet(
    exercises: List<ExerciseEntity>,
    onSelect: (ExerciseEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var groupFilter by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var equipmentFilter by rememberSaveable { mutableStateOf<Equipment?>(null) }
    val catalog = appContainer().catalog
    val filtered = remember(exercises, query, groupFilter, equipmentFilter) {
        val q = query.normalized()
        exercises.filter {
            (groupFilter == null || it.muscleGroup == groupFilter) &&
                (equipmentFilter == null || it.equipment == equipmentFilter?.name) &&
                it.name.normalized().contains(q)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar ejercicio") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            item { FilterChip(selected = groupFilter == null, onClick = { groupFilter = null }, label = { Text("Todos") }) }
            items(MuscleGroup.entries, key = { it.name }) { group ->
                FilterChip(
                    selected = groupFilter == group,
                    onClick = { groupFilter = if (groupFilter == group) null else group },
                    label = { Text(group.displayName) },
                )
            }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(bottom = 8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        ) {
            items(Equipment.entries, key = { it.name }) { equipment ->
                FilterChip(
                    selected = equipmentFilter == equipment,
                    onClick = { equipmentFilter = if (equipmentFilter == equipment) null else equipment },
                    label = { Text(equipment.label) },
                )
            }
        }
        LazyColumn(Modifier.fillMaxHeight(0.85f)) {
            items(filtered, key = { it.id }) { exercise ->
                ListRow(
                    title = exercise.name,
                    subtitle = listOfNotNull(exercise.muscleGroup.displayName, Equipment.fromNameOrNull(exercise.equipment)?.label).joinToString(" · "),
                    leading = { ExerciseThumb(catalog.get(exercise.catalogKey), exercise.muscleGroup, 44.dp, photo = exercisePhoto(exercise)) },
                    onClick = { onSelect(exercise); onDismiss() },
                )
            }
        }
    }
}

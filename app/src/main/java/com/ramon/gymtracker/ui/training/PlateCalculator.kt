package com.ramon.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.domain.PlateCalculator
import com.ramon.gymtracker.domain.PlateLoad
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatNumber
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.theme.Green

/**
 * Panel para capturar una serie con discos. [storedBaseKg] es el peso vacío guardado del ejercicio
 * (completo o por lado según [load]); [currentTotalKg] es el peso actual de la serie.
 * [onApply] recibe el total en kg y el peso vacío que hay que guardar (null si no cambió).
 */
@Composable
fun PlateCalculatorDialog(
    load: PlateLoad,
    storedBaseKg: Double?,
    currentTotalKg: Double,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onApply: (totalKg: Double, newBaseKg: Double?) -> Unit,
) {
    val initialBase = storedBaseKg ?: load.defaultBaseKg
    var baseText by remember { mutableStateOf(if (initialBase > 0) unit.format(initialBase, withUnit = false) else "") }
    val baseKg = unit.toKg(parseDecimal(baseText) ?: 0.0)
    val baseTotal = PlateCalculator.baseTotalKg(load, baseKg)
    val counts = remember {
        mutableStateMapOf<Double, Int>().apply {
            putAll(PlateCalculator.breakdown(currentTotalKg, PlateCalculator.baseTotalKg(load, initialBase)).platesPerSide)
        }
    }
    val total = PlateCalculator.totalKg(baseTotal, counts)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Discos por lado") },
        text = {
            Column {
                OutlinedTextField(
                    value = baseText,
                    onValueChange = { if (it.matches(Regex("^\\d{0,3}([.,]\\d{0,2})?$"))) baseText = it },
                    label = { Text("${load.baseLabel} (${unit.label})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                PlateCalculator.PLATES.forEach { plate ->
                    val n = counts[plate] ?: 0
                    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${formatNumber(plate, 1)} kg", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { if (n > 0) counts[plate] = n - 1 }, enabled = n > 0) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Quitar disco de ${formatNumber(plate, 1)} kg")
                        }
                        Text(
                            n.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (n > 0) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(28.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        IconButton(onClick = { counts[plate] = n + 1 }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Agregar disco de ${formatNumber(plate, 1)} kg")
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Total", style = MaterialTheme.typography.titleMedium)
                    Text(unit.format(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Green)
                }
                Text(
                    if (load.basePerSide) "(${unit.format(baseKg, withUnit = false)} de la máquina + discos) × 2 lados"
                    else "Barra + discos de los dos lados",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val changed = kotlin.math.abs(baseKg - initialBase) > 0.001
                onApply(total, if (changed) baseKg else null)
            }) { Text("Usar ${unit.format(total)}") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

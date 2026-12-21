@file:OptIn(ExperimentalMaterial3Api::class)

package com.bluefirebeetle.transportplanner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.bluefirebeetle.transportplanner.AppState
import com.bluefirebeetle.transportplanner.data.CONTAINER_PRESETS
import com.bluefirebeetle.transportplanner.data.ContainerPreset
import com.bluefirebeetle.transportplanner.data.VehicleSpec
import com.bluefirebeetle.transportplanner.fmt

fun vehicleMeta(v: VehicleSpec): String {
    val size = "Deck ${fmt(v.L, 2)} × ${fmt(v.W, 2)} m · up to ${fmt(v.H, 2)} m high"
    val load = "${fmt(v.kg)} kg payload" + if (v.cost > 0) " · AED ${fmt(v.cost)} per trip" else ""
    return "$size\n$load"
}

@Composable
fun VehiclesScreen(
    state: AppState,
    padding: PaddingValues,
    onEdit: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onPreset: (ContainerPreset) -> Unit,
    onReset: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            val inUse = state.vehicles.count { it.on }
            SectionTitle("Vehicles") {
                Text("$inUse of ${state.vehicles.size} in use", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "Switch on the vehicles you can use. The plan only picks from these.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(state.vehicles) { i, v ->
            VehicleRow(v, onToggle = { state.updateVehicle(i, v.copy(on = it)) }, onClick = { onEdit(i) }, onDelete = { onDelete(i) })
        }
        item {
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    OutlinedButton(onClick = { menu = true }) { Text("Add container preset") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        CONTAINER_PRESETS.forEach { p ->
                            DropdownMenuItem(
                                text = { Column { Text(p.name); Text("${fmt(p.L, 3)} × ${fmt(p.W, 3)} × ${fmt(p.H, 3)} m · ${fmt(p.kg)} kg", style = MaterialTheme.typography.bodySmall) } },
                                onClick = { menu = false; onPreset(p) },
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onReset) { Text("Reset to defaults") }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                Note("Start values are typical UAE vehicles. Change them to your own deck sizes and payloads. Max cargo height is measured from the deck.")
                Note("Cost per trip is optional. Add it to see what each plan costs and to rank plans by lowest cost.")
                Note("Container presets use the inside sizes and max payload Hapag-Lloyd publishes for its standard containers. They are typical values: check your container's data plate, and road weight limits can be lower.")
            }
        }
    }
}

@Composable
private fun VehicleRow(v: VehicleSpec, onToggle: (Boolean) -> Unit, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (v.on) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(v.name.ifBlank { "Vehicle" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(8.dp))
                    Pill(if (v.own) (if (v.count > 0) "Own ×${fmt(v.count)}" else "Own") else "Hired", if (v.own) "ok" else "info")
                }
                Spacer(Modifier.height(2.dp))
                Text(vehicleMeta(v), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (v.preset != null) {
                    Text("Typical values, check your container's plate", style = MaterialTheme.typography.labelSmall, color = Color(0xFFB06000))
                }
            }
            IconButton(onClick = onClick) { Icon(Icons.Filled.Edit, contentDescription = "Edit ${v.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            Switch(checked = v.on, onCheckedChange = onToggle, modifier = Modifier.padding(end = 12.dp))
        }
    }
}

@Composable
fun VehicleEditorSheet(v: VehicleSpec, onChange: (VehicleSpec) -> Unit, onDismiss: () -> Unit, onRemove: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Vehicle", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("Done") }
            }
            OutlinedTextField(v.name, { onChange(v.copy(name = it)) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (v.preset != null) Note("Typical values, check your container's plate.", edge = Color(0xFFB06000))
            SwitchRow("Use in plans", v.on, { onChange(v.copy(on = it)) })
            SwitchRow("We own this vehicle", v.own, { onChange(v.copy(own = it)) }, subtitle = "Own vehicles are preferred when plans are equal")
            if (v.own) NumField("How many we own", v.count, { x -> onChange(v.copy(count = x)) }, Modifier.fillMaxWidth(), supporting = "Used to show trips per vehicle")
            HorizontalDivider()
            Text("Deck and payload", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Length", v.L, { x -> onChange(v.copy(L = x)) }, Modifier.weight(1f), suffix = "m")
                NumField("Width", v.W, { x -> onChange(v.copy(W = x)) }, Modifier.weight(1f), suffix = "m")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Max cargo height", v.H, { x -> onChange(v.copy(H = x)) }, Modifier.weight(1f), suffix = "m")
                NumField("Payload", v.kg, { x -> onChange(v.copy(kg = x)) }, Modifier.weight(1f), suffix = "kg")
            }
            NumField(
                "Cost per trip (optional)", v.cost, { x -> onChange(v.copy(cost = x)) }, Modifier.fillMaxWidth(),
                suffix = "AED", placeholder = "Leave empty if not known", showZeroAsEmpty = true,
            )
            HorizontalDivider()
            TextButton(onClick = onRemove) { Text("Remove this vehicle", color = MaterialTheme.colorScheme.error) }
        }
    }
}

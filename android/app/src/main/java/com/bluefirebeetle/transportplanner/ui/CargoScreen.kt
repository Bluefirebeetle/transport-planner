@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.bluefirebeetle.transportplanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bluefirebeetle.transportplanner.AppState
import com.bluefirebeetle.transportplanner.data.CargoItem
import com.bluefirebeetle.transportplanner.fmt
import com.bluefirebeetle.transportplanner.render.pieceColor

/** One-line description of a cargo item, as shown in the list. */
fun itemMeta(c: CargoItem): String {
    val m = mutableListOf("${fmt(c.q)} × ${fmt(c.l)}×${fmt(c.w)}×${fmt(c.h)} cm", "${fmt(c.kg)} kg")
    m.add(if (c.st) (if (Math.floor(c.ms) > 0) "stack ${Math.floor(c.ms).toInt()} high" else "stackable") else "no stack")
    if (c.cap > 0) m.add("carries ${fmt(c.cap)} kg")
    if (c.pv) m.add("vertical ok")
    if (c.pi) m.add("inclined " + if (c.aa) "auto" else "${fmt(c.ang)}°")
    if (!c.pf) m.add("not flat")
    if (!c.rot) m.add("fixed direction")
    return m.joinToString(" · ")
}

@Composable
fun CargoScreen(
    state: AppState,
    padding: PaddingValues,
    onEdit: (Int) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Int) -> Unit,
    onPaste: () -> Unit,
    onExample: () -> Unit,
    onClear: () -> Unit,
    onSaveJob: () -> Unit,
) {
    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 96.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { JobCard(state, onSaveJob) }
        item {
            var menu by remember { mutableStateOf(false) }
            SectionTitle("Cargo", Modifier.padding(top = 8.dp)) {
                Text(
                    if (state.cargo.isEmpty()) "Sizes in cm · kg per piece" else "${state.cargo.size} item${if (state.cargo.size > 1) "s" else ""}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More cargo actions") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Import from Excel, picture or file") }, leadingIcon = { Icon(AppIcons.Paste, null) }, onClick = { menu = false; onPaste() })
                        DropdownMenuItem(text = { Text("Load example job") }, leadingIcon = { Icon(AppIcons.Cargo, null) }, onClick = { menu = false; onExample() })
                        if (state.cargo.isNotEmpty()) DropdownMenuItem(text = { Text("Clear list") }, leadingIcon = { Icon(Icons.Filled.Close, null) }, onClick = { menu = false; onClear() })
                    }
                }
            }
        }
        if (state.cargo.isEmpty()) {
            item { EmptyCargo(onAdd, onPaste, onExample) }
        }
        itemsIndexed(state.cargo) { i, c -> CargoRow(i, c, onClick = { onEdit(i) }, onDelete = { onDelete(i) }) }
    }
}

@Composable
private fun JobCard(state: AppState, onSave: () -> Unit) {
    var more by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = state.job.name, onValueChange = { state.job = state.job.copy(name = it) },
                label = { Text("Job name") }, placeholder = { Text("e.g. Pump skids to Jebel Ali") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = onSave) { Text("Save job") }
                Spacer(Modifier.width(12.dp))
                val (txt, col) = when (state.saveStatus) {
                    "saved" -> "✓ Saved" to MaterialTheme.colorScheme.tertiary
                    "changed" -> "● Unsaved changes" to Color(0xFFB06000)
                    else -> (if (state.cargo.isEmpty()) "" else "Not saved yet") to MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(txt, color = col, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { more = !more }) {
                    Text("Details")
                    Icon(if (more) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
                }
            }
            if (more) {
                OutlinedTextField(state.job.client, { state.job = state.job.copy(client = it) }, label = { Text("Client") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.job.date, { state.job = state.job.copy(date = it) }, label = { Text("Date") }, placeholder = { Text("YYYY-MM-DD") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state.job.notes, { state.job = state.job.copy(notes = it) }, label = { Text("Notes") }, placeholder = { Text("Site, contact, special instructions") }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun EmptyCargo(onAdd: () -> Unit, onPaste: () -> Unit, onExample: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(AppIcons.Cargo, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("No cargo yet", style = MaterialTheme.typography.titleMedium)
            Text(
                "Add each kind of piece once, with its quantity, size and weight.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add first item") }
            OutlinedButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) { Icon(AppIcons.Paste, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Import from Excel or a picture") }
            TextButton(onClick = onExample) { Text("Load example job") }
        }
    }
}

@Composable
private fun CargoRow(i: Int, c: CargoItem, onClick: () -> Unit, onDelete: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 72.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).fillMaxHeight().background(Color(pieceColor(i))))
            Text(
                "${i + 1}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 10.dp).width(24.dp),
            )
            Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
                Text(c.d.ifBlank { "Untitled item" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(itemMeta(c), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Close, contentDescription = "Remove item ${i + 1}") }
        }
    }
}

/** Bottom sheet to edit one cargo item. Changes apply as you type. */
@Composable
fun ItemEditorSheet(
    index: Int,
    item: CargoItem,
    onChange: (CargoItem) -> Unit,
    onDismiss: () -> Unit,
    onSuggestAngle: () -> Unit,
    onRemove: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).background(Color(pieceColor(index)), RoundedCornerShape(3.dp)))
                Spacer(Modifier.width(10.dp))
                Text("Item ${index + 1}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(onClick = onDismiss) { Text("Done") }
            }
            OutlinedTextField(item.d, { onChange(item.copy(d = it)) }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TwoCol(
                left = { NumField("Quantity", item.q, { v -> onChange(item.copy(q = v)) }, it, suffix = "pcs") },
                right = { NumField("Weight per piece", item.kg, { v -> onChange(item.copy(kg = v)) }, it, suffix = "kg") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumField("Length", item.l, { v -> onChange(item.copy(l = v)) }, Modifier.weight(1f), suffix = "cm")
                NumField("Width", item.w, { v -> onChange(item.copy(w = v)) }, Modifier.weight(1f), suffix = "cm")
                NumField("Height", item.h, { v -> onChange(item.copy(h = v)) }, Modifier.weight(1f), suffix = "cm")
            }

            HorizontalDivider(Modifier.padding(top = 6.dp))
            Text("Stacking", style = MaterialTheme.typography.titleMedium)
            SwitchRow("Can stack on itself", item.st, { onChange(item.copy(st = it)) }, subtitle = "Pieces of this item can sit on each other")
            if (item.st) {
                NumField(
                    "Max stack height", item.ms, { v -> onChange(item.copy(ms = v)) }, Modifier.fillMaxWidth(), suffix = "pieces",
                    supporting = "Counting the bottom piece. 0 = as high as the vehicle allows.",
                )
            }
            NumField(
                "Other cargo allowed on top", item.cap, { v -> onChange(item.copy(cap = v)) }, Modifier.fillMaxWidth(), suffix = "kg",
                supporting = "One layer of other items may sit on this. 0 = nothing on top.",
            )

            HorizontalDivider(Modifier.padding(top = 6.dp))
            Text("Position on the deck", style = MaterialTheme.typography.titleMedium)
            Text("Tick every position this item may travel in. The planner picks the best one.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SwitchRow("Can turn on the deck", item.rot, { onChange(item.copy(rot = it)) }, subtitle = "Length may run across the deck")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tick: @Composable () -> Unit = { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }
                FilterChip(selected = item.pf, onClick = { onChange(item.copy(pf = !item.pf)) }, label = { Text("Flat") }, leadingIcon = if (item.pf) tick else null)
                FilterChip(selected = item.pv, onClick = { onChange(item.copy(pv = !item.pv)) }, label = { Text("Standing vertical") }, leadingIcon = if (item.pv) tick else null)
                FilterChip(selected = item.pi, onClick = { onChange(item.copy(pi = !item.pi)) }, label = { Text("Inclined") }, leadingIcon = if (item.pi) tick else null)
            }
            if (item.pi) {
                SwitchRow("Choose the angle automatically", item.aa, { onChange(item.copy(aa = it)) }, subtitle = "Smallest angle that fits each vehicle, plus 5°")
                if (!item.aa) NumField("Incline angle", item.ang, { v -> onChange(item.copy(ang = v)) }, Modifier.fillMaxWidth(), suffix = "°")
                OutlinedButton(onClick = onSuggestAngle) { Text("Suggest an angle") }
                Note("Inclined pieces need an A-frame or support, which is not included in the space used.")
            }
            HorizontalDivider(Modifier.padding(top = 6.dp))
            TextButton(onClick = onRemove) { Text("Remove this item", color = MaterialTheme.colorScheme.error) }
        }
    }
}

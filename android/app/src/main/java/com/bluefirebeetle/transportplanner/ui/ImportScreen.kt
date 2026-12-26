@file:OptIn(ExperimentalMaterial3Api::class)

package com.bluefirebeetle.transportplanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bluefirebeetle.transportplanner.AppState
import com.bluefirebeetle.transportplanner.ImportSession
import com.bluefirebeetle.transportplanner.InputFormat
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import com.bluefirebeetle.transportplanner.engine.TableImport
import com.bluefirebeetle.transportplanner.fmt

/** Things the import screen asks the activity to do. */
interface ImportSources {
    fun pasteFromClipboard()
    fun useText(text: String)
}

/**
 * Full-screen import: choose where the table comes from, then check what was read before adding it.
 */
@Composable
fun ImportScreen(state: AppState, sources: ImportSources, onAdd: (replace: Boolean) -> Unit, onClose: () -> Unit) {
    BackHandler {
        if (state.importSession != null) state.importSession = null else onClose()
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Close import") }
                Text(if (state.importSession == null) "Import cargo" else "Check the pasted rows", style = MaterialTheme.typography.titleLarge)
            }
            val session = state.importSession
            when {
                state.importBusy -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text(state.importBusyText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                session == null -> SourcePicker(state, sources)
                else -> Review(session, onAdd, onBack = { state.importSession = null }, onFormat = { state.importFormat = it })
            }
        }
    }
}

@Composable
private fun SourcePicker(state: AppState, sources: ImportSources) {
    var text by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(
                "Copy the cells in Excel or Google Sheets, then paste them here. You can check everything before it is added.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.importError?.let { err ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Row(Modifier.padding(14.dp)) {
                        Icon(Icons.Filled.Warning, null); Spacer(Modifier.width(10.dp)); Text(err, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Button(onClick = sources::pasteFromClipboard, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(AppIcons.Paste, null); Spacer(Modifier.width(10.dp)); Text("Paste copied cells")
            }
        }
        item {
            Text("Input format (column order)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    InputFormat.values().forEachIndexed { i, f ->
                        if (i > 0) HorizontalDivider()
                        FormatRow(f, state.importFormat == f) { state.importFormat = f }
                    }
                }
            }
            Text(
                "Weight: choose per piece or line total, kg or tonnes, on the next screen.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        item {
            Text("Or type rows here", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                placeholder = { Text("120  100  90  4\n240  150  160  2") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(top = 6.dp),
            )
            OutlinedButton(onClick = { sources.useText(text) }, enabled = text.isNotBlank(), modifier = Modifier.padding(top = 8.dp)) { Text("Read these rows") }
        }
    }
}

@Composable
private fun FormatRow(f: InputFormat, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
        Column(Modifier.weight(1f)) {
            Text(f.label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
            if (f.hint.isNotEmpty()) Text(f.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FormatPicker(s: ImportSession, onPicked: (InputFormat) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Input format: ${s.format.label}", maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            InputFormat.values().forEach { f ->
                DropdownMenuItem(text = { Text(f.label) }, onClick = { open = false; onPicked(f) })
            }
        }
    }
}

@Composable
private fun Review(s: ImportSession, onAdd: (Boolean) -> Unit, onBack: () -> Unit, onFormat: (InputFormat) -> Unit) {
    val rows = s.converted
    val chosen = rows.indices.count { it !in s.excluded }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FormatPicker(s) { f -> s.chooseFormat(f); onFormat(f) }
                        Text("Columns read as", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                        Text(s.orderText.ifBlank { "Nothing recognised" }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Weight", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                        val modes = ImportSession.Weight.values()
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { i, m ->
                                SegmentedButton(selected = s.weight == m, onClick = { s.chooseWeight(m) }, shape = SegmentedButtonDefaults.itemShape(i, modes.size)) { Text(m.label, maxLines = 1) }
                            }
                        }
                        if (!s.weightColumnFound) Text("No weight column found in the pasted cells. Add weights to the items after adding.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        if (s.weight != ImportSession.Weight.NONE) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            SegmentedButton(selected = !s.tonnes, onClick = { s.tonnes = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("kg") }
                            SegmentedButton(selected = s.tonnes, onClick = { s.tonnes = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("tonnes") }
                        }
                        if (s.weight == ImportSession.Weight.NONE) Text("Items are added without weight; you can add it per item.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item { SectionTitle("Rows found") { Text("$chosen of ${rows.size} selected", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
            if (rows.isEmpty()) item {
                Text("No cargo rows found. Check the column choices above, or go back and try another source.", style = MaterialTheme.typography.bodyMedium)
            }
            itemsIndexed(rows) { i, r ->
                val on = i !in s.excluded
                Card(
                    onClick = { s.excluded = if (on) s.excluded + i else s.excluded - i },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                ) {
                    Row(Modifier.padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = on, onCheckedChange = { c -> s.excluded = if (c) s.excluded - i else s.excluded + i })
                        Column(Modifier.weight(1f)) {
                            Text(r.d, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${fmt(r.q)} × ${fmt(r.l, 1)}×${fmt(r.w, 1)}×${fmt(r.h, 1)} cm" + (if (s.weight != ImportSession.Weight.NONE) " · ${fmt(r.kg, 1)} kg" else "") + if (r.st || !r.hasStack) " · stackable" else " · no stack",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (r.problems.isNotEmpty()) Text(r.problems.joinToString(", ").replaceFirstChar { it.uppercase() } + " — you can fix it after adding", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
            item { SectionTitle("If something looks wrong") }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(
                            "First row is headings", s.headerRow >= 0,
                            { on -> s.headerRow = if (on) 0.coerceAtLeast(s.headerRow) else -1 },
                            subtitle = if (s.headerRow > 0) "Headings found on row ${s.headerRow + 1}; rows above are skipped" else null,
                        )
                        Text("Sizes are in", style = MaterialTheme.typography.labelLarge)
                        val units = TableImport.SizeUnit.values()
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            units.forEachIndexed { i, u ->
                                SegmentedButton(selected = s.unit == u, onClick = { s.unit = u }, shape = SegmentedButtonDefaults.itemShape(i, units.size)) { Text(u.label) }
                            }
                        }
                        if (s.unitReason.isNotEmpty()) Text("Guessed: ${s.unitReason}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                SectionTitle("Columns") { Text("Tap to change", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        for (k in 0 until s.columns) {
                            if (k > 0) HorizontalDivider()
                            ColumnRow(k, s.sample(k), s.fields[k]) { s.setField(k, it) }
                        }
                    }
                }
            }
            item { TextButton(onClick = onBack) { Text("Use a different source") } }
        }
        Surface(tonalElevation = 3.dp, shadowElevation = 6.dp) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { onAdd(true) }, enabled = chosen > 0, modifier = Modifier.weight(1f)) { Text("Replace list") }
                Button(onClick = { onAdd(false) }, enabled = chosen > 0, modifier = Modifier.weight(1f)) { Text("Add $chosen item${if (chosen == 1) "" else "s"}") }
            }
        }
    }
}

@Composable
private fun ColumnRow(k: Int, sample: String, field: TableImport.Field, onPick: (TableImport.Field) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Column ${k + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(sample.ifBlank { "(empty)" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = { open = true }) {
                Text(field.label, fontWeight = if (field == TableImport.Field.IGNORE) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (field == TableImport.Field.IGNORE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                Icon(Icons.Filled.ArrowDropDown, null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TableImport.Field.values().forEach { f ->
                DropdownMenuItem(text = { Text(f.label) }, onClick = { open = false; onPick(f) })
            }
        }
    }
}

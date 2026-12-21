@file:OptIn(ExperimentalMaterial3Api::class)

package com.bluefirebeetle.transportplanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.bluefirebeetle.transportplanner.data.SavedJob
import com.bluefirebeetle.transportplanner.engine.Planner

/** First-run guide: three steps, the same as the three screens. */
@Composable
fun GuideDialog(onStart: () -> Unit, onExample: () -> Unit) {
    Dialog(onDismissRequest = onStart) {
        androidx.compose.material3.Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.padding(24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Plan a load in 3 steps", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Find out how many vehicles your cargo needs and how to load each one.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                GuideStep(1, "Cargo", "Add each kind of piece with its quantity, size and weight, or paste rows from Excel.")
                GuideStep(2, "Vehicles", "Switch on the trucks you can use and check their deck sizes and payloads. Costs are optional.")
                GuideStep(3, "Plan", "See every load drawn from above and in 3D, then the vehicles needed. Share it or save a PDF.")
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text("Start planning") }
                OutlinedButton(onClick = onExample, modifier = Modifier.fillMaxWidth()) { Text("Try the example job") }
                Text(
                    "You can open this guide again with the ? button at the top.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun GuideStep(n: Int, title: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        StepNumber(n)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Paste rows copied from Excel or Google Sheets. */
@Composable
fun PasteDialog(onAdd: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val clip = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste from Excel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Copy rows in Excel, then paste them here. Columns: Description, Qty, Length, Width, Height (cm), Weight per piece (kg), Stackable (Y/N), Max stack, Can turn (Y/N). Optional: Positions (F, V, I), Angle, Carry on top (kg). A header row is skipped.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = text, onValueChange = { text = it }, label = { Text("Rows") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                )
                TextButton(onClick = { clip.getText()?.let { text = it.text } }) { Text("Paste from clipboard") }
            }
        },
        confirmButton = { Button(onClick = { onAdd(text, false) }, enabled = text.isNotBlank()) { Text("Add rows") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onAdd(text, true) }, enabled = text.isNotBlank()) { Text("Replace list") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

/** Angle advice per vehicle, with one tap to use it. */
@Composable
fun AngleDialog(itemName: String, advice: List<Planner.AngleAdvice>, onUse: (Int) -> Unit, onAuto: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Incline angle") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "$itemName, tilted across the deck. A steeper angle takes less width but more height. The smallest angle that fits keeps the load lowest and most stable.",
                    style = MaterialTheme.typography.bodySmall,
                )
                advice.forEach { a ->
                    HorizontalDivider()
                    Text(a.v.name, style = MaterialTheme.typography.titleSmall)
                    val txt = when {
                        a.tooHeavy -> "Too heavy for this vehicle"
                        !a.fitsInclined -> if (a.fitsFlat) "Fits flat; no incline needed" else "Does not fit at any angle"
                        else -> (if (a.fitsFlat) "Fits flat, or inclined " else "Fits inclined ") + "from ${a.lo}° to ${a.hi}° (suggested ${a.suggested}°)"
                    }
                    Text(txt, style = MaterialTheme.typography.bodyMedium)
                    if (a.fitsInclined && !a.tooHeavy) OutlinedButton(onClick = { onUse(a.suggested) }) { Text("Use ${a.suggested}°") }
                }
            }
        },
        confirmButton = { Button(onClick = onAuto) { Text("Use automatic angle") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** Saved jobs, new job, export and import. */
@Composable
fun JobsSheet(
    jobs: List<SavedJob>,
    currentId: String,
    onOpen: (SavedJob) -> Unit,
    onDelete: (SavedJob) -> Unit,
    onNew: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp).navigationBarsPadding()) {
            Text("Saved jobs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            Text(
                "Jobs are kept on this phone. Use Export to move them to another phone or computer.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
            if (jobs.isEmpty()) {
                Text(
                    "No saved jobs yet. Type a job name on the Cargo screen and tap Save job.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(20.dp),
                )
            }
            jobs.sortedByDescending { it.saved }.forEach { j ->
                ListItem(
                    headlineContent = { Text(j.info.name.ifBlank { "Untitled" } + if (j.info.id == currentId) "  (open)" else "") },
                    supportingContent = { Text(listOf(j.info.client, j.info.date, "${j.cargo.size} items").filter { it.isNotBlank() }.joinToString(" · ")) },
                    trailingContent = {
                        Row {
                            TextButton(onClick = { onOpen(j) }) { Text("Open") }
                            IconButton(onClick = { onDelete(j) }) { Icon(Icons.Filled.Delete, contentDescription = "Delete ${j.info.name}") }
                        }
                    },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onNew, modifier = Modifier.fillMaxWidth()) { Text("Start a new job") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), enabled = jobs.isNotEmpty()) { Text("Export to file") }
                    OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Text("Import from file") }
                }
            }
        }
    }
}

/** Company name and logo shown at the top of the PDF. */
@Composable
fun CompanyDialog(
    name: String,
    logo: Bitmap?,
    onName: (String) -> Unit,
    onPickLogo: () -> Unit,
    onRemoveLogo: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Company details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Shown at the top of the printed plan and PDF. Kept only on this phone.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(name, onName, label = { Text("Company name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (logo != null) {
                    Image(
                        bitmap = logo.asImageBitmap(), contentDescription = "Company logo",
                        modifier = Modifier.heightIn(max = 64.dp).background(Color.White, RoundedCornerShape(6.dp)).padding(6.dp),
                    )
                } else Text("No logo chosen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPickLogo) { Text(if (logo == null) "Choose logo" else "Change logo") }
                    if (logo != null) TextButton(onClick = onRemoveLogo) { Text("Remove logo") }
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text("Done") } },
        dismissButton = { if (name.isNotEmpty() || logo != null) TextButton(onClick = { onName(""); onRemoveLogo() }) { Text("Remove all") } },
    )
}

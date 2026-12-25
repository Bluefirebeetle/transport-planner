@file:OptIn(ExperimentalMaterial3Api::class)

package com.bluefirebeetle.transportplanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bluefirebeetle.transportplanner.AppState
import com.bluefirebeetle.transportplanner.computePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Things only the Android activity can do (files, sharing, printing). */
interface Platform : ImportSources {
    fun openAdPrivacy() {}
    fun copyText(text: String)
    fun shareText(text: String)
    fun printPdf()
    fun sharePdf()
    fun exportJobs()
    fun importJobs()
    fun pickLogo()
}

private val PAGES = listOf("Cargo", "Vehicles", "Plan")

@Composable
fun TransportApp(state: AppState, platform: Platform, snack: SnackbarHostState, banner: (@Composable () -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var editItem by remember { mutableStateOf<Int?>(null) }
    var editVehicle by remember { mutableStateOf<Int?>(null) }
    var angleFor by remember { mutableStateOf<Int?>(null) }
    var showJobs by remember { mutableStateOf(false) }
    var showCompany by remember { mutableStateOf(false) }
    var show3D by remember { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf(false) }

    // Recalculate the plan in the background whenever the inputs change.
    LaunchedEffect(state.cargo, state.vehicles, state.centre, state.rankCost) {
        busy = true
        delay(250)
        val c = state.cargo; val v = state.vehicles; val ce = state.centre; val rc = state.rankCost
        state.plan = withContext(Dispatchers.Default) { computePlan(c, v, ce, rc) }
        busy = false
    }
    // Save to the phone shortly after any change.
    LaunchedEffect(state.cargo, state.vehicles, state.job, state.centre, state.rankCost, state.page, state.guideSeen) {
        delay(400)
        withContext(Dispatchers.IO) { state.persist() }
    }
    BackHandler(enabled = state.page > 0) { state.page -= 1 }

    fun undoable(message: String, change: () -> Unit) {
        val before = state.snapshot()
        change()
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r = snack.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long)
            if (r == SnackbarResult.ActionPerformed) state.restore(before)
        }
    }

    fun tell(message: String) {
        scope.launch { snack.currentSnackbarData?.dismiss(); snack.showSnackbar(message, duration = SnackbarDuration.Short) }
    }

    fun loadExample() {
        if (state.cargo.isNotEmpty()) undoable("Cargo list replaced with the example") { state.loadExample() } else state.loadExample()
        state.page = 0
    }

    Scaffold(
        topBar = {
          Column {
            TopAppBar(
                title = {
                    Column {
                        Text("Transport Planner", maxLines = 1)
                        val sub = state.job.name.ifBlank { "Step ${state.page + 1} of 3 · ${PAGES[state.page]}" }
                        Text(sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    IconButton(onClick = { state.guideSeen = false }) { Icon(AppIcons.Help, contentDescription = "How to use the planner") }
                    IconButton(onClick = { showJobs = true }) { Icon(AppIcons.Folder, contentDescription = "Saved jobs") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("Company name and logo") }, onClick = { menu = false; showCompany = true })
                            DropdownMenuItem(text = { Text("Start a new job") }, onClick = { menu = false; undoable("New job started") { state.newJob() }; state.page = 0 })
                            DropdownMenuItem(text = { Text("Load example job") }, onClick = { menu = false; loadExample() })
                            DropdownMenuItem(text = { Text("Import cargo (Excel, picture, file)") }, onClick = { menu = false; state.importError = null; state.showImport = true })
                            if (state.adPrivacyRequired) DropdownMenuItem(text = { Text("Privacy and ad choices") }, onClick = { menu = false; platform.openAdPrivacy() })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
            if (banner != null && state.adsReady) banner()
          }
        },
        bottomBar = {
            Column {
                if (state.page < 2) PlanStrip(state, busy) { state.page = 2 }
                NavigationBar {
                    PAGES.forEachIndexed { i, name ->
                        val icon = when (i) { 0 -> AppIcons.Cargo; 1 -> AppIcons.Truck; else -> AppIcons.Plan }
                        NavigationBarItem(
                            selected = state.page == i,
                            onClick = { state.page = i },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text("${i + 1} $name") },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            when (state.page) {
                0 -> if (state.cargo.isNotEmpty()) ExtendedFloatingActionButton(
                    onClick = { editItem = state.addItem() },
                    icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add item") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                )
                1 -> ExtendedFloatingActionButton(
                    onClick = {
                        state.vehicles = state.vehicles + com.bluefirebeetle.transportplanner.data.VehicleSpec("New vehicle", L = 6.0, W = 2.4, H = 2.4, kg = 7000.0)
                        editVehicle = state.vehicles.size - 1
                    },
                    icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add vehicle") },
                    containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                )
                else -> {}
            }
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { padding ->
        when (state.page) {
            0 -> CargoScreen(
                state, padding,
                onEdit = { editItem = it },
                onAdd = { editItem = state.addItem() },
                onDelete = { i -> undoable("Removed \"${state.cargo[i].d}\"") { state.removeItem(i) } },
                onPaste = { state.importError = null; state.showImport = true },
                onExample = { loadExample() },
                onClear = { undoable("Cleared ${state.cargo.size} items") { state.cargo = emptyList() } },
                onSaveJob = {
                    if (state.saveJob()) tell("Saved \"${state.job.name}\" on this phone") else tell("Type a job name first, then tap Save job")
                },
            )
            1 -> VehiclesScreen(
                state, padding,
                onEdit = { editVehicle = it },
                onDelete = { i -> undoable("Removed \"${state.vehicles[i].name}\"") { state.removeVehicle(i) } },
                onPreset = { p -> state.vehicles = state.vehicles + p.toVehicle(); tell("${p.name} added") },
                onReset = { undoable("Vehicles reset to the start values") { state.vehicles = com.bluefirebeetle.transportplanner.data.DEFAULT_VEHICLES } },
            )
            else -> PlanScreen(
                state, padding, busy,
                onGoCargo = { state.page = 0 },
                onShow3D = { show3D = it },
                onCopy = { platform.copyText(state.summaryText()); tell("Summary copied") },
                onShare = { platform.shareText(state.summaryText()) },
                onPdf = { platform.printPdf() },
                onSharePdf = { platform.sharePdf() },
            )
        }
    }

    // ---------- sheets and dialogs ----------
    editItem?.let { i ->
        val it = state.cargo.getOrNull(i)
        if (it == null) editItem = null
        else ItemEditorSheet(
            i, it, onChange = { n -> state.updateItem(i, n) }, onDismiss = { editItem = null }, onSuggestAngle = { angleFor = i },
            onRemove = { editItem = null; undoable("Removed \"${it.d}\"") { state.removeItem(i) } },
        )
    }
    angleFor?.let { i ->
        val it = state.cargo.getOrNull(i)
        if (it == null) angleFor = null
        else {
            val advice = remember(it, state.vehicles) { com.bluefirebeetle.transportplanner.engine.Planner(state.cargo.map { c -> c.toEngine() }, state.centre).angleAdvice(i, state.vehicles.map { v -> v.toEngine() }) }
            AngleDialog(
                it.d, advice,
                onUse = { deg -> state.updateItem(i, it.copy(pi = true, aa = false, ang = deg.toDouble())); angleFor = null; tell("Angle set to $deg°") },
                onAuto = { state.updateItem(i, it.copy(pi = true, aa = true)); angleFor = null; tell("Angle chosen automatically for each vehicle") },
                onDismiss = { angleFor = null },
            )
        }
    }
    editVehicle?.let { i ->
        val v = state.vehicles.getOrNull(i)
        if (v == null) editVehicle = null
        else VehicleEditorSheet(
            v, onChange = { n -> state.updateVehicle(i, n) }, onDismiss = { editVehicle = null },
            onRemove = { editVehicle = null; undoable("Removed \"${v.name}\"") { state.removeVehicle(i) } },
        )
    }
    if (state.showImport) ImportScreen(
        state, platform,
        onAdd = { replace ->
            val items = state.importSession?.items() ?: emptyList()
            undoable("${if (replace) "Replaced the list with" else "Added"} ${items.size} item${if (items.size == 1) "" else "s"}") {
                state.cargo = if (replace) items else state.cargo + items
            }
            state.importSession = null; state.showImport = false; state.page = 0
        },
        onClose = { state.importSession = null; state.showImport = false },
    )
    if (showJobs) JobsSheet(
        state.jobs, state.job.id,
        onOpen = { j -> undoable("Opened \"${j.info.name}\"") { state.openJob(j) }; showJobs = false; state.page = 0 },
        onDelete = { j -> state.deleteJob(j); tell("Deleted \"${j.info.name}\"") },
        onNew = { undoable("New job started") { state.newJob() }; showJobs = false; state.page = 0 },
        onExport = { platform.exportJobs() },
        onImport = { platform.importJobs() },
        onDismiss = { showJobs = false },
    )
    if (showCompany) CompanyDialog(
        state.brandName, state.logo,
        onName = { state.setBrand(it) },
        onPickLogo = { platform.pickLogo() },
        onRemoveLogo = { state.setLogoBitmap(null) },
        onDismiss = { showCompany = false },
    )
    show3D?.let { n -> state.plan?.let { p -> View3DScreen(p, n) { show3D = null } } }
    if (!state.guideSeen) GuideDialog(
        onStart = { state.guideSeen = true },
        onExample = { state.guideSeen = true; loadExample() },
    )
}

/** Live result above the navigation bar on the Cargo and Vehicles screens. */
@Composable
private fun PlanStrip(state: AppState, busy: Boolean, onOpen: () -> Unit) {
    val r = state.plan?.result
    Surface(color = Color(0xFF0D0F11), contentColor = Color(0xFFEEF1F3)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                if (r == null) {
                    Text(if (busy) "Working out the plan…" else "No plan yet", style = MaterialTheme.typography.titleSmall)
                    Text(if (state.cargo.isEmpty()) "Add cargo to see the vehicles needed" else "Check cargo sizes and vehicles", style = MaterialTheme.typography.bodySmall, color = Color(0xFFAAB3BB))
                } else {
                    val trips = r.best.loads.size
                    Text("$trips trip${if (trips > 1) "s" else ""}" + if (r.withCost) " · AED ${com.bluefirebeetle.transportplanner.fmt(r.cost)}" else "", style = MaterialTheme.typography.titleSmall)
                    Text(
                        r.mix.joinToString(", ") { "${it.n} × ${it.v.name}" } + if (r.best.nofit.isNotEmpty() || state.plan?.balanceWarnings?.isNotEmpty() == true) " · check warnings" else "",
                        style = MaterialTheme.typography.bodySmall, color = Color(0xFFAAB3BB), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onOpen) { Text("See plan", color = Color.White) }
        }
    }
}

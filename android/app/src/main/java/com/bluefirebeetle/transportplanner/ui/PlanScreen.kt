@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.bluefirebeetle.transportplanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bluefirebeetle.transportplanner.AppState
import com.bluefirebeetle.transportplanner.LoadView
import com.bluefirebeetle.transportplanner.PlanView
import com.bluefirebeetle.transportplanner.engine.Planner
import com.bluefirebeetle.transportplanner.fmt
import com.bluefirebeetle.transportplanner.render.DeckRenderer
import com.bluefirebeetle.transportplanner.render.Scene3D
import com.bluefirebeetle.transportplanner.render.pieceColor

@Composable
fun PlanScreen(
    state: AppState,
    padding: PaddingValues,
    busy: Boolean,
    onGoCargo: () -> Unit,
    onShow3D: (Int) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onPdf: () -> Unit,
    onSharePdf: () -> Unit,
) {
    val plan = state.plan
    val r = plan?.result
    if (plan == null || r == null) {
        Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator()
                plan != null && plan.tooMany -> EmptyPlan(
                    "Too many pieces",
                    "That is ${fmt(plan.pieces.toDouble())} pieces. The planner handles up to 20,000 at a time; split the list into smaller shipments.",
                    "Back to cargo", onGoCargo,
                )
                state.cargo.isEmpty() -> EmptyPlan("No plan yet", "Add your cargo first. The plan appears here as soon as there is something to load.", "Add cargo", onGoCargo)
                else -> EmptyPlan("No vehicle to plan with", "Switch on at least one vehicle with a deck size and payload, and check each cargo item has a quantity, size and weight.", "Back to cargo", onGoCargo)
            }
        }
        return
    }
    val maxL = plan.loads.maxOfOrNull { it.load.v.L } ?: 1.0
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionTitle("Load plans") {
                Text("${r.best.loads.size} trip${if (r.best.loads.size > 1) "s" else ""}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Part loads go", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(selected = !state.centre, onClick = { state.centre = false }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Against the front") }
                SegmentedButton(selected = state.centre, onClick = { state.centre = true }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("In the middle") }
            }
        }
        val warnings = buildWarnings(plan)
        if (warnings.isNotEmpty()) item { WarningCard(warnings) }
        items(plan.loads.size) { n -> LoadCard(plan, plan.loads[n], maxL, onShow3D = { onShow3D(n) }) }
        item { PlanSummary(state, plan, onCopy, onShare, onPdf, onSharePdf) }
        item {
            Note("Axle loads are not calculated; check them against each vehicle's limits for heavy loads. Inclined pieces need an A-frame or support, not included in the space used.")
        }
    }
}

@Composable
private fun EmptyPlan(title: String, text: String, action: String, onAction: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(AppIcons.Plan, null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onAction) { Text(action) }
    }
}

fun buildWarnings(plan: PlanView): List<String> {
    val r = plan.result ?: return emptyList()
    val out = mutableListOf<String>()
    if (r.best.nofit.isNotEmpty()) {
        val parts = r.best.nofit.map { i ->
            val tip = plan.planner.inclineTip(i, r.vehicles)
            "#${i + 1} ${plan.items[i].d}" + if (tip != null) " (would fit inclined at ${tip.lo}°–${tip.hi}° on ${tip.v.name}; open the item and use Suggest an angle)" else ""
        }
        out.add("Does not fit any vehicle as set up: ${parts.joinToString(", ")}. Otherwise it needs abnormal-load transport or a bigger trailer.")
    }
    val unbal = plan.balanceWarnings
    if (unbal.isNotEmpty()) out.add("Check weight balance: " + unbal.joinToString("; ") { "${it.label} is ${it.balance!!.warnings.joinToString(" and ")}" } + ".")
    return out
}

@Composable
private fun WarningCard(lines: List<String>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer)) {
        Row(Modifier.padding(16.dp)) {
            Icon(Icons.Filled.Warning, null)
            Spacer(Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) } }
        }
    }
}

private fun tagsFor(plan: PlanView, lv: LoadView): List<Pair<String, String>> {
    val b = lv.load
    val out = mutableListOf<Pair<String, String>>()
    for ((i, q) in Planner.counts(b)) {
        val item = plan.items[i]
        val mine = b.all().filter { it.i == i }
        val hi = mine.maxOf { it.n }
        out.add("$q × #${i + 1} ${item.d}" to "info")
        if (mine.any { it.o.m == "vert" }) out.add("#${i + 1} standing vertical" to "info")
        val degs = mine.filter { it.o.m == "incl" }.map { it.o.deg }.distinct()
        if (degs.isNotEmpty()) out.add("#${i + 1} inclined ${degs.joinToString("/")}°" to "info")
        val ups = b.up.filter { it.i == i }
        if (ups.isNotEmpty()) out.add("${ups.sumOf { it.n }} on top of ${ups.map { "#${it.on + 1}" }.distinct().joinToString(", ")}" to "info")
        if (item.st && mine.none { it.o.m == "incl" }) out.add((if (hi > 1) "#${i + 1} stacked $hi high" else "#${i + 1} stackable") to "ok")
        else out.add("#${i + 1} do not stack" to "warn")
    }
    return out
}

@Composable
private fun LoadCard(plan: PlanView, lv: LoadView, maxL: Double, onShow3D: () -> Unit) {
    val v = lv.load.v
    var selected by remember(lv) { mutableStateOf<Planner.Place?>(null) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(lv.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(v.name, style = MaterialTheme.typography.titleMedium)
                    if (lv.group.count > 1) Text("${lv.group.count} identical loads", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onShow3D) { Icon(AppIcons.Cube3D, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("3D") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tagsFor(plan, lv).forEach { (t, tone) -> Pill(t, tone) }
            }
            Meter("Weight", "${fmt(lv.load.kg)} of ${fmt(v.kg)} kg", lv.stats.kgp, hot = lv.limit == "weight")
            Meter("Floor used", "${fmt(lv.stats.ap)}%", lv.stats.ap, hot = lv.limit == "floor space")
            Meter("Deck length used", "${fmt(lv.stats.len, 2)} of ${fmt(v.L, 2)} m", lv.stats.len / v.L * 100, hot = false)
            lv.balance?.let { BalanceRow(it) }
            DeckView(plan, lv, maxL, selected) { selected = it }
            Text(
                selected?.let { p ->
                    "#${p.i + 1} ${plan.items[p.i].d}: ${p.n} piece${if (p.n > 1) "s stacked" else ""}" +
                            (when (p.o.m) { "vert" -> ", standing vertical"; "incl" -> ", inclined ${p.o.deg}°"; else -> "" }) +
                            (if (p.z > 0) ", on top of #${p.on + 1}" else "")
                } ?: "Tap a piece to see what it is.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                if (lv.limit == "part") "Part load: room to spare, but no smaller vehicle can carry this cargo in the same number of trips." else "Full by ${lv.limit}.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Meter(label: String, value: String, pct: Double, hot: Boolean) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (pct / 100).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            color = if (hot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun BalanceRow(b: Planner.Balance) {
    val warn = b.warnings.isNotEmpty()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.width(4.dp).heightIn(min = 52.dp).background(if (warn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary))
            Column(Modifier.padding(10.dp)) {
                Text(
                    "Balance  front ${fmt(b.front)}% / rear ${fmt(b.rear)}%  ·  left ${fmt(b.left)}% / right ${fmt(b.right)}%",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("Centre of weight ${fmt(b.x, 2)} m from the front", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (warn) Text(
                    b.warnings.joinToString(", ").replaceFirstChar { it.uppercase() } + ": move heavy items or check axle loads",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DeckView(plan: PlanView, lv: LoadView, maxL: Double, selected: Planner.Place?, onSelect: (Planner.Place?) -> Unit) {
    val density = LocalDensity.current
    val dp = density.density
    val cs = MaterialTheme.colorScheme
    val colors = DeckRenderer.Colors(cs.onSurface.toArgb(), cs.surfaceContainer.toArgb(), cs.outline.toArgb())
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wPx = with(density) { maxWidth.toPx() }
        val pad = 3 * dp
        val hPx = DeckRenderer.height(wPx, lv.load.v, maxL, pad)
        val hits = remember(lv, wPx) { ArrayList<DeckRenderer.Hit>() }
        Canvas(
            Modifier.fillMaxWidth().height(with(density) { hPx.toDp() }).clipToBounds()
                .semantics { contentDescription = "Top view of ${lv.label}, front on the left" }
                .pointerInput(lv, wPx) {
                    detectTapGestures { pos ->
                        val h = hits.lastOrNull { it.rect.contains(pos.x, pos.y) }
                        onSelect(h?.place)
                    }
                },
        ) {
            drawIntoCanvas {
                val drawn = DeckRenderer.draw(
                    it.nativeCanvas, lv.load, lv.balance, maxL, size.width, pad,
                    minFont = 13 * density.fontScale * dp, maxFont = 18 * density.fontScale * dp, dp = dp, colors = colors, selected = selected,
                )
                hits.clear(); hits.addAll(drawn)
            }
        }
    }
}

@Composable
private fun PlanSummary(state: AppState, plan: PlanView, onCopy: () -> Unit, onShare: () -> Unit, onPdf: () -> Unit, onSharePdf: () -> Unit) {
    val r = plan.result ?: return
    val onDark = Color(0xFFEEF1F3)
    val muted = Color(0xFFAAB3BB)
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF0D0F11), contentColor = onDark)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Plan", style = MaterialTheme.typography.headlineSmall)
            if (r.withCost) {
                Text("Rank plans by", style = MaterialTheme.typography.labelLarge, color = muted)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val segColors = SegmentedButtonDefaults.colors(
                        activeContainerColor = Color(0xFFEEF1F3), activeContentColor = Color(0xFF0D0F11),
                        inactiveContainerColor = Color(0xFF22272B), inactiveContentColor = onDark,
                    )
                    SegmentedButton(selected = !state.rankCost, onClick = { state.rankCost = false }, shape = SegmentedButtonDefaults.itemShape(0, 2), colors = segColors) { Text("Fewest trips") }
                    SegmentedButton(selected = state.rankCost, onClick = { state.rankCost = true }, shape = SegmentedButtonDefaults.itemShape(1, 2), colors = segColors) { Text("Lowest cost") }
                }
            }
            Text("Vehicles needed · ${if (r.costMode) "lowest cost" else "fewest trips"}", style = MaterialTheme.typography.labelLarge, color = muted)
            r.mix.forEach { m ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${m.n}", style = BigNumber, modifier = Modifier.width(72.dp))
                    Column {
                        Text(m.v.name, style = MaterialTheme.typography.titleMedium)
                        val trips = if (m.v.own && m.v.count > 0) {
                            val t = Math.ceil(m.n / m.v.count).toInt()
                            "Own, ${fmt(m.v.count)} vehicle${if (m.v.count > 1) "s" else ""}: $t trip${if (t > 1) "s" else ""} each"
                        } else if (m.v.own) "Own" else "Hired"
                        Text(trips, style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
            }
            HorizontalDivider(color = Color(0xFF2E353B))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Kpi("Total trips", "${r.best.loads.size}", muted)
                if (r.withCost) Kpi("Total cost", "AED ${fmt(r.cost)}${if (r.noCost.isNotEmpty()) "+" else ""}", muted)
                Kpi("Cargo weight", "${fmt(r.totalKg / 1000, 2)} t", muted)
                Kpi("Pieces", fmt(r.totalPieces.toDouble()), muted)
            }
            if (r.noCost.isNotEmpty()) Text("No cost entered for ${r.noCost.joinToString(", ") { it.name }}; counted as AED 0.", style = MaterialTheme.typography.bodySmall, color = muted)
            if (r.alts.size > 1) {
                Text("Other mixes compared", style = MaterialTheme.typography.labelLarge, color = muted, modifier = Modifier.padding(top = 6.dp))
                r.alts.take(5).forEachIndexed { j, a ->
                    HorizontalDivider(color = Color(0xFF2E353B))
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text(a.key, style = MaterialTheme.typography.bodyMedium, fontWeight = if (j == 0) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f), color = if (j == 0) onDark else muted)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${a.p.loads.size} trip${if (a.p.loads.size > 1) "s" else ""}" + if (r.withCost) " · AED ${fmt(Planner.planCost(a.p))}" else "",
                            style = MaterialTheme.typography.bodyMedium, fontWeight = if (j == 0) FontWeight.SemiBold else FontWeight.Normal, color = if (j == 0) onDark else muted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            val btn = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF0D0F11))
            Button(onClick = onPdf, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary), modifier = Modifier.fillMaxWidth()) {
                Icon(AppIcons.Pdf, null); Spacer(Modifier.width(8.dp)); Text("Print or save PDF")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSharePdf, colors = btn, modifier = Modifier.weight(1f)) { Text("Share PDF") }
                Button(onClick = onShare, colors = btn, modifier = Modifier.weight(1f)) { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share") }
                Button(onClick = onCopy, colors = btn, modifier = Modifier.weight(1f)) { Icon(AppIcons.Copy, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Copy") }
            }
        }
    }
}

@Composable
private fun Kpi(label: String, value: String, muted: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = muted)
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

/** Full-screen 3D view of the loads. Drag to turn, pinch to zoom, double-tap to fit. */
@Composable
fun View3DScreen(plan: PlanView, start: Int, onDismiss: () -> Unit) {
    var sel by remember { mutableIntStateOf(start.coerceIn(0, (plan.loads.size - 1).coerceAtLeast(0))) }
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    run {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close 3D view") }
                    Text("3D view", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
                }
                if (plan.loads.size > 1) {
                    ScrollableTabRow(selectedTabIndex = sel, edgePadding = 12.dp) {
                        plan.loads.forEachIndexed { i, lv -> Tab(selected = i == sel, onClick = { sel = i }, text = { Text("${lv.label}: ${lv.load.v.name}") }) }
                    }
                }
                val lv = plan.loads.getOrNull(sel) ?: return@Column
                val scene = remember(lv) { Scene3D(lv.load, plan.items) }
                var tick by remember { mutableIntStateOf(0) }
                var fitted by remember(lv) { mutableStateOf(false) }
                // fewer pixels while turning keeps it smooth; full detail a moment after the finger stops
                var moving by remember { mutableStateOf(false) }
                androidx.compose.runtime.LaunchedEffect(tick) { kotlinx.coroutines.delay(180); moving = false }
                val bg = MaterialTheme.colorScheme.surfaceContainer.toArgb()
                val frame = MaterialTheme.colorScheme.outline.toArgb()
                val dp = LocalDensity.current.density
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Canvas(
                        Modifier.fillMaxSize().clipToBounds()
                            .semantics { contentDescription = "3D view of ${lv.label}. Drag to turn, pinch to zoom, double-tap to fit." }
                            .pointerInput(lv) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scene.rotate(-pan.x * 0.008, pan.y * 0.008)
                                    if (zoom != 1f) scene.zoom(zoom.toDouble())
                                    moving = true
                                    tick++
                                }
                            }
                            .pointerInput(lv) {
                                detectTapGestures(onDoubleTap = { scene.fit(size.width.toDouble() / size.height); tick++ })
                            },
                    ) {
                        if (tick < 0) return@Canvas
                        if (!fitted) { scene.fit(size.width.toDouble() / size.height); fitted = true }
                        val q = if (moving) 0.5f else 1f
                        drawIntoCanvas { scene.draw(it.nativeCanvas, size.width, size.height, dp, bg, frame, q) }
                    }
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Drag to turn · pinch to zoom", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { fitted = false; tick++ }) { Text("Fit to screen") }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Planner.counts(lv.load).keys.forEach { i ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).background(Color(pieceColor(i)), RoundedCornerShape(2.dp)))
                                Spacer(Modifier.width(6.dp))
                                Text("#${i + 1} ${plan.items[i].d}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("A red plate marks a piece that must not have anything on top. The grey frame is the max cargo height.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

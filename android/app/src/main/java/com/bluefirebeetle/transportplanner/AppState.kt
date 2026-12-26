package com.bluefirebeetle.transportplanner

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluefirebeetle.transportplanner.data.CargoItem
import com.bluefirebeetle.transportplanner.data.DEFAULT_VEHICLES
import com.bluefirebeetle.transportplanner.data.EXAMPLE_CARGO
import com.bluefirebeetle.transportplanner.data.JobInfo
import com.bluefirebeetle.transportplanner.data.SavedJob
import com.bluefirebeetle.transportplanner.data.Store
import com.bluefirebeetle.transportplanner.data.VehicleSpec
import com.bluefirebeetle.transportplanner.data.newId
import com.bluefirebeetle.transportplanner.data.nowIso
import com.bluefirebeetle.transportplanner.engine.Planner
import java.util.Locale

const val MAX_PIECES = 20000

/** A computed plan, ready for the Plan screen, the summary text and the PDF. */
class PlanView(
    val planner: Planner,
    val result: Planner.Result?,
    val items: List<Planner.Item>,
    val pieces: Int,
) {
    val tooMany get() = pieces > MAX_PIECES
    val loads: List<LoadView> = result?.groups?.map { g ->
        LoadView(
            group = g,
            label = if (g.count > 1) "Loads ${g.from}–${g.from + g.count - 1}" else "Load ${g.from}",
            stats = Planner.stats(g.b),
            balance = planner.balStats(g.b),
        )
    } ?: emptyList()
    val balanceWarnings get() = loads.filter { (it.balance?.warnings?.size ?: 0) > 0 }
}

class LoadView(
    val group: Planner.Group,
    val label: String,
    val stats: Planner.Stats,
    val balance: Planner.Balance?,
) {
    val load: Planner.Load get() = group.b
    /** Which limit filled this load: weight, floor space, or neither (part load). */
    val limit: String
        get() = if (maxOf(stats.kgp, stats.ap) < 70) "part" else if (stats.kgp >= stats.ap) "weight" else "floor space"
}

fun computePlan(cargo: List<CargoItem>, vehicles: List<VehicleSpec>, centre: Boolean, rankCost: Boolean): PlanView {
    val items = cargo.map { it.toEngine() }
    val planner = Planner(items, centre)
    val pieces = planner.pieceCount()
    if (pieces > MAX_PIECES) return PlanView(planner, null, items, pieces)
    val result = planner.compute(vehicles.map { it.toEngine() }, rankCost)
    return PlanView(planner, result, items, pieces)
}

/** All app data. Changes are saved to the device and the plan is recomputed in the background. */
class AppState(private val store: Store?) {
    var cargo by mutableStateOf(listOf<CargoItem>())
    var vehicles by mutableStateOf(DEFAULT_VEHICLES)
    var job by mutableStateOf(JobInfo())
    var centre by mutableStateOf(false)
    var rankCost by mutableStateOf(false)
    var guideSeen by mutableStateOf(false)
    var page by mutableStateOf(0)
    var jobs by mutableStateOf(listOf<SavedJob>())
    var brandName by mutableStateOf("")
    var logo by mutableStateOf<Bitmap?>(null)
    var plan by mutableStateOf<PlanView?>(null)

    /* ads */
    var adsReady by mutableStateOf(false)
    var adPrivacyRequired by mutableStateOf(false)

    /* import screen */
    var showImport by mutableStateOf(false)
    var importSession by mutableStateOf<ImportSession?>(null)
    var importBusy by mutableStateOf(false)
    var importBusyText by mutableStateOf("")
    var importError by mutableStateOf<String?>(null)
    var importFormat by mutableStateOf(InputFormat.AUTO)

    init {
        store?.loadState()?.let {
            cargo = it.cargo; vehicles = it.vehicles; job = it.job; centre = it.centre; rankCost = it.rankCost
            guideSeen = it.guideSeen; page = if (it.cargo.isEmpty()) 0 else it.page.coerceIn(0, 2)
            importFormat = InputFormat.values().firstOrNull { f -> f.name == it.importFormat } ?: InputFormat.AUTO
        }
        jobs = store?.loadJobs() ?: emptyList()
        brandName = store?.loadBrandName() ?: ""
        logo = store?.loadLogo()
    }

    fun persist() {
        store?.saveState(Store.State(cargo, vehicles, job, centre, rankCost, guideSeen, page, importFormat.name))
    }

    /* ---------- cargo ---------- */
    fun addItem(): Int {
        cargo = cargo + CargoItem(); return cargo.size - 1
    }

    fun updateItem(i: Int, item: CargoItem) {
        if (i in cargo.indices) cargo = cargo.toMutableList().also { it[i] = item }
    }

    fun removeItem(i: Int) {
        if (i in cargo.indices) cargo = cargo.toMutableList().also { it.removeAt(i) }
    }

    fun loadExample() {
        cargo = EXAMPLE_CARGO; job = JobInfo(name = "Example job")
    }

    /* ---------- vehicles ---------- */
    fun updateVehicle(i: Int, v: VehicleSpec) {
        if (i in vehicles.indices) vehicles = vehicles.toMutableList().also { it[i] = v }
    }

    fun removeVehicle(i: Int) {
        if (i in vehicles.indices) vehicles = vehicles.toMutableList().also { it.removeAt(i) }
    }

    /* ---------- saved jobs ---------- */
    val currentSaved: SavedJob? get() = jobs.firstOrNull { it.info.id == job.id && job.id.isNotEmpty() }

    /** "saved", "changed" or "new" */
    val saveStatus: String
        get() {
            val s = currentSaved ?: return "new"
            return if (s.cargo == cargo && s.vehicles == vehicles && s.centre == centre && s.rankCost == rankCost &&
                s.info.name == job.name && s.info.client == job.client && s.info.date == job.date && s.info.notes == job.notes
            ) "saved" else "changed"
        }

    fun saveJob(): Boolean {
        if (job.name.isBlank()) return false
        if (job.id.isEmpty()) job = job.copy(id = newId())
        val entry = SavedJob(job, cargo, vehicles, centre, rankCost, nowIso())
        val list = jobs.toMutableList()
        val k = list.indexOfFirst { it.info.id == job.id }
        if (k >= 0) list[k] = entry else list.add(entry)
        jobs = list
        store?.saveJobs(list)
        return true
    }

    fun openJob(j: SavedJob) {
        cargo = j.cargo
        if (j.vehicles.isNotEmpty()) vehicles = j.vehicles
        centre = j.centre; rankCost = j.rankCost; job = j.info
    }

    fun deleteJob(j: SavedJob) {
        jobs = jobs.filter { it.info.id != j.info.id }
        store?.saveJobs(jobs)
        if (job.id == j.info.id) job = job.copy(id = "")
    }

    fun newJob() {
        cargo = emptyList(); job = JobInfo()
    }

    fun importJobs(list: List<SavedJob>) {
        val m = jobs.toMutableList()
        for (j in list) {
            val k = m.indexOfFirst { it.info.id == j.info.id }
            if (k >= 0) m[k] = j else m.add(j)
        }
        jobs = m
        store?.saveJobs(m)
    }

    /* ---------- company details ---------- */
    fun setBrand(name: String) {
        brandName = name; store?.saveBrandName(name)
    }

    fun setLogoBitmap(b: Bitmap?) {
        logo = b; store?.saveLogo(b)
    }

    /* ---------- undo ---------- */
    data class Snapshot(val cargo: List<CargoItem>, val vehicles: List<VehicleSpec>, val job: JobInfo)

    fun snapshot() = Snapshot(cargo, vehicles, job)
    fun restore(s: Snapshot) {
        cargo = s.cargo; vehicles = s.vehicles; job = s.job
    }

    /** Plain-text summary for Copy and Share. */
    fun summaryText(): String {
        val p = plan?.result ?: return ""
        val sb = StringBuilder()
        val head = listOfNotNull(
            job.name.takeIf { it.isNotBlank() }?.let { "Job: $it" },
            job.client.takeIf { it.isNotBlank() }?.let { "Client: $it" },
            job.date.takeIf { it.isNotBlank() }?.let { "Date: $it" },
        )
        if (head.isNotEmpty()) sb.append(head.joinToString("\n")).append("\n\n")
        sb.append("Transport plan\n")
        p.mix.forEach { sb.append("${it.n} x ${it.v.name}\n") }
        sb.append("Total trips: ${p.best.loads.size}\n")
        if (p.withCost) sb.append("Total cost: AED ${fmt(p.cost)}${if (p.noCost.isNotEmpty()) " (some vehicles have no cost)" else ""}\n")
        sb.append("Cargo: ${fmt(p.totalPieces.toDouble())} pcs, ${fmt(p.totalKg / 1000, 2)} t\n\n")
        plan?.loads?.forEach { lv ->
            val g = lv.group
            sb.append("${lv.label} (${g.b.v.name}${if (g.count > 1) ", ${g.count} identical loads, each" else ""}): ")
            sb.append(Planner.counts(g.b).entries.joinToString(", ") { "${it.value} x ${cargo.getOrNull(it.key)?.d ?: ""}" })
            sb.append(" — ${fmt(g.b.kg)} kg\n")
        }
        if (p.best.nofit.isNotEmpty()) sb.append("\nNot fitting any vehicle: ").append(p.best.nofit.joinToString(", ") { cargo.getOrNull(it)?.d ?: "" })
        return sb.toString().trimEnd()
    }
}

fun fmt(v: Double, decimals: Int = 0): String = String.format(Locale.US, "%,.${decimals}f", v)

/** Number as typed: no trailing ".0" for whole numbers. */
fun plain(v: Double): String =
    if (v == Math.floor(v) && !v.isInfinite() && kotlin.math.abs(v) < 1e12) v.toLong().toString() else v.toString()

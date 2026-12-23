package com.bluefirebeetle.transportplanner.data

import com.bluefirebeetle.transportplanner.engine.Planner
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One cargo line. Sizes in cm, weight per piece in kg. Field names match the web app's export files. */
data class CargoItem(
    val d: String = "New item",
    val q: Double = 1.0,
    val l: Double = 120.0,
    val w: Double = 100.0,
    val h: Double = 100.0,
    val kg: Double = 500.0,
    // New items start stackable as high as the vehicle allows (ms 0), and other cargo up to their own weight may go on top.
    val st: Boolean = true,
    val ms: Double = 0.0,
    val rot: Boolean = true,
    val cap: Double = 500.0,
    val pf: Boolean = true,
    val pv: Boolean = false,
    val pi: Boolean = false,
    val ang: Double = 30.0,
    val aa: Boolean = false,
) {
    fun toEngine(): Planner.Item = Planner.Item().also {
        it.d = d; it.q = q; it.l = l; it.w = w; it.h = h; it.kg = kg; it.st = st; it.ms = ms; it.rot = rot
        it.cap = cap; it.pf = pf; it.pv = pv; it.pi = pi; it.ang = ang; it.aa = aa
    }

    fun toJson(): JSONObject = JSONObject()
        .put("d", d).put("q", q).put("l", l).put("w", w).put("h", h).put("kg", kg).put("st", st).put("ms", ms)
        .put("rot", rot).put("cap", cap).put("pf", pf).put("pv", pv).put("pi", pi).put("ang", ang).put("aa", aa)

    companion object {
        fun fromJson(o: JSONObject) = CargoItem(
            d = o.optString("d", "Item"),
            q = o.optDouble("q", 1.0).orZero(), l = o.optDouble("l", 0.0).orZero(), w = o.optDouble("w", 0.0).orZero(),
            h = o.optDouble("h", 0.0).orZero(), kg = o.optDouble("kg", 0.0).orZero(),
            st = o.optBoolean("st", false), ms = o.optDouble("ms", 0.0).orZero(), rot = o.optBoolean("rot", true),
            cap = o.optDouble("cap", 0.0).orZero(), pf = o.optBoolean("pf", true), pv = o.optBoolean("pv", false),
            pi = o.optBoolean("pi", false), ang = o.optDouble("ang", 30.0).orZero(), aa = o.optBoolean("aa", false),
        )
    }
}

/** One vehicle type. Deck sizes in metres, payload in kg, optional cost per trip in AED. */
data class VehicleSpec(
    val name: String,
    val own: Boolean = false,
    val count: Double = 0.0,
    val L: Double,
    val W: Double,
    val H: Double,
    val kg: Double,
    val cost: Double = 0.0,
    val on: Boolean = true,
    val preset: String? = null,
) {
    fun toEngine(): Planner.Vehicle = Planner.Vehicle().also {
        it.name = name; it.own = own; it.count = count; it.L = L; it.W = W; it.H = H; it.kg = kg; it.cost = cost; it.on = on; it.preset = preset
    }

    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("own", own).put("count", count).put("L", L).put("W", W).put("H", H)
        .put("kg", kg).put("cost", cost).put("on", on).also { if (preset != null) it.put("preset", preset) }

    companion object {
        fun fromJson(o: JSONObject) = VehicleSpec(
            name = o.optString("name", "Vehicle"), own = o.optBoolean("own", false), count = o.optDouble("count", 0.0).orZero(),
            L = o.optDouble("L", 0.0).orZero(), W = o.optDouble("W", 0.0).orZero(), H = o.optDouble("H", 0.0).orZero(),
            kg = o.optDouble("kg", 0.0).orZero(), cost = o.optDouble("cost", 0.0).orZero(), on = o.optBoolean("on", true),
            preset = if (o.has("preset")) o.optString("preset") else null,
        )
    }
}

data class JobInfo(
    val id: String = "",
    val name: String = "",
    val client: String = "",
    val date: String = today(),
    val notes: String = "",
)

data class SavedJob(
    val info: JobInfo,
    val cargo: List<CargoItem>,
    val vehicles: List<VehicleSpec>,
    val centre: Boolean,
    val rankCost: Boolean,
    val saved: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", info.id).put("name", info.name).put("client", info.client).put("date", info.date).put("notes", info.notes)
        .put("C", JSONArray().also { a -> cargo.forEach { a.put(it.toJson()) } })
        .put("V", JSONArray().also { a -> vehicles.forEach { a.put(it.toJson()) } })
        .put("O", JSONObject().put("place", if (centre) "centre" else "front").put("rank", if (rankCost) "cost" else "trips"))
        .put("saved", saved)

    companion object {
        fun fromJson(o: JSONObject): SavedJob? {
            val c = o.optJSONArray("C") ?: return null
            val v = o.optJSONArray("V")
            val opt = o.optJSONObject("O")
            return SavedJob(
                info = JobInfo(
                    id = o.optString("id", "").ifEmpty { newId() }, name = o.optString("name", ""),
                    client = o.optString("client", ""), date = o.optString("date", ""), notes = o.optString("notes", ""),
                ),
                cargo = (0 until c.length()).mapNotNull { c.optJSONObject(it)?.let(CargoItem::fromJson) },
                vehicles = if (v == null) emptyList() else (0 until v.length()).mapNotNull { v.optJSONObject(it)?.let(VehicleSpec::fromJson) },
                centre = opt?.optString("place") == "centre",
                rankCost = opt?.optString("rank") == "cost",
                saved = o.optString("saved", ""),
            )
        }
    }
}

private fun Double.orZero() = if (isNaN() || isInfinite()) 0.0 else this

fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
fun nowIso(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())
fun newId(): String = "j" + System.currentTimeMillis().toString(36) + (Math.random() * 1e6).toLong().toString(36)

val DEFAULT_VEHICLES = listOf(
    VehicleSpec("1-ton pickup", own = true, count = 1.0, L = 2.4, W = 1.6, H = 1.5, kg = 1000.0),
    VehicleSpec("3-ton pickup", own = true, count = 1.0, L = 4.3, W = 2.0, H = 2.0, kg = 3000.0),
    VehicleSpec("Flatbed trailer 12 m", L = 12.0, W = 2.45, H = 2.8, kg = 25000.0),
    VehicleSpec("Lowbed trailer", L = 12.5, W = 2.5, H = 3.6, kg = 40000.0),
)

val EXAMPLE_CARGO = listOf(
    CargoItem("Wooden box, pump skid", 4.0, 220.0, 120.0, 140.0, 1800.0, st = false, ms = 1.0, rot = true, cap = 900.0),
    CargoItem("Wooden pallet, spares", 12.0, 120.0, 100.0, 100.0, 450.0, st = true, ms = 2.0, rot = true, cap = 0.0),
    CargoItem("Crate, control panel", 1.0, 600.0, 180.0, 200.0, 5200.0, st = false, ms = 1.0, rot = false, cap = 0.0),
    CargoItem("Cable drum", 2.0, 150.0, 150.0, 120.0, 2500.0, st = false, ms = 1.0, rot = true, cap = 0.0),
    CargoItem("Steel plate, 3.2 m wide", 2.0, 600.0, 320.0, 3.0, 4500.0, st = false, ms = 1.0, rot = false, pf = true, pi = true, ang = 45.0, cap = 0.0),
)

/** Inside dimensions and max payload published by Hapag-Lloyd for its standard containers (typical values). */
data class ContainerPreset(val key: String, val name: String, val L: Double, val W: Double, val H: Double, val kg: Double) {
    fun toVehicle() = VehicleSpec(name, own = false, count = 0.0, L = L, W = W, H = H, kg = kg, on = true, preset = "container")
}

val CONTAINER_PRESETS = listOf(
    ContainerPreset("20", "20 ft container", 5.9, 2.352, 2.395, 28130.0),
    ContainerPreset("40", "40 ft container", 12.032, 2.352, 2.395, 28750.0),
    ContainerPreset("40hc", "40 ft High Cube container", 12.032, 2.35, 2.7, 28600.0),
)

/** Rows pasted from Excel: Description, Qty, L, W, H, kg, Stackable, Max stack, Turn, Positions (F/V/I), Angle, Carry on top. */
fun parsePaste(txt: String): List<CargoItem> {
    fun yes(s: String?) = s != null && Regex("^(y|yes|true|1)$", RegexOption.IGNORE_CASE).matches(s.trim())
    fun num(s: String?) = s?.trim()?.toDoubleOrNull() ?: 0.0
    return txt.split(Regex("\r?\n")).mapNotNull { line ->
        val a = line.split(if (line.contains('\t')) "\t" else ",")
        if (a.size < 6 || num(a[1]) <= 0) return@mapNotNull null
        val pos = a.getOrNull(9)
        CargoItem(
            d = a[0].trim().ifEmpty { "Item" }, q = num(a[1]), l = num(a[2]), w = num(a[3]), h = num(a[4]), kg = num(a[5]),
            st = yes(a.getOrNull(6)), ms = num(a.getOrNull(7)), rot = if (a.size <= 8) true else yes(a[8]),
            pf = pos == null || pos.isBlank() || pos.contains('f', true), pv = pos?.contains('v', true) == true,
            pi = pos?.contains('i', true) == true, ang = num(a.getOrNull(10)).let { if (it == 0.0) 30.0 else it },
            cap = num(a.getOrNull(11)),
        )
    }
}

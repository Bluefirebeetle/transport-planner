package com.bluefirebeetle.transportplanner.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Everything is kept in the app's private storage on this device. Nothing is uploaded. */
class Store(context: Context) {
    private val dir: File = context.filesDir
    private val stateFile = File(dir, "state.json")
    private val jobsFile = File(dir, "jobs.json")
    private val brandFile = File(dir, "brand.json")
    private val logoFile = File(dir, "logo.png")

    data class State(
        val cargo: List<CargoItem>,
        val vehicles: List<VehicleSpec>,
        val job: JobInfo,
        val centre: Boolean,
        val rankCost: Boolean,
        val guideSeen: Boolean,
        val page: Int,
        val importFormat: String = "AUTO",
    )

    fun loadState(): State? = try {
        if (!stateFile.exists()) null else {
            val o = JSONObject(stateFile.readText())
            val c = o.optJSONArray("C") ?: JSONArray()
            val v = o.optJSONArray("V") ?: JSONArray()
            val j = o.optJSONObject("J") ?: JSONObject()
            State(
                cargo = (0 until c.length()).mapNotNull { c.optJSONObject(it)?.let(CargoItem::fromJson) },
                vehicles = (0 until v.length()).mapNotNull { v.optJSONObject(it)?.let(VehicleSpec::fromJson) }.ifEmpty { DEFAULT_VEHICLES },
                job = JobInfo(j.optString("id"), j.optString("name"), j.optString("client"), j.optString("date", today()), j.optString("notes")),
                centre = o.optString("place") == "centre",
                rankCost = o.optString("rank") == "cost",
                guideSeen = o.optBoolean("guideSeen", false),
                importFormat = o.optString("importFormat", "AUTO"),
                page = o.optInt("page", 0),
            )
        }
    } catch (e: Exception) {
        null
    }

    fun saveState(s: State) {
        val o = JSONObject()
            .put("C", JSONArray().also { a -> s.cargo.forEach { a.put(it.toJson()) } })
            .put("V", JSONArray().also { a -> s.vehicles.forEach { a.put(it.toJson()) } })
            .put("J", JSONObject().put("id", s.job.id).put("name", s.job.name).put("client", s.job.client).put("date", s.job.date).put("notes", s.job.notes))
            .put("place", if (s.centre) "centre" else "front")
            .put("rank", if (s.rankCost) "cost" else "trips")
            .put("guideSeen", s.guideSeen)
            .put("page", s.page)
            .put("importFormat", s.importFormat)
        writeSafely(stateFile, o.toString())
    }

    fun loadJobs(): List<SavedJob> = try {
        if (!jobsFile.exists()) emptyList() else {
            val a = JSONArray(jobsFile.readText())
            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(SavedJob::fromJson) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun saveJobs(jobs: List<SavedJob>) {
        writeSafely(jobsFile, JSONArray().also { a -> jobs.forEach { a.put(it.toJson()) } }.toString())
    }

    fun loadBrandName(): String = try {
        if (brandFile.exists()) JSONObject(brandFile.readText()).optString("name", "") else ""
    } catch (e: Exception) {
        ""
    }

    fun saveBrandName(name: String) = writeSafely(brandFile, JSONObject().put("name", name).toString())

    fun loadLogo(): Bitmap? = try {
        if (logoFile.exists()) BitmapFactory.decodeFile(logoFile.absolutePath) else null
    } catch (e: Exception) {
        null
    }

    fun saveLogo(bmp: Bitmap?) {
        if (bmp == null) {
            logoFile.delete(); return
        }
        val tmp = File(dir, "logo.tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(logoFile)
    }

    private fun writeSafely(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) {
            f.writeText(text); tmp.delete()
        }
    }

    companion object {
        /** Export file format, shared with the web version: {app, version, exported, jobs:[...]}. */
        fun exportJson(jobs: List<SavedJob>): String = JSONObject()
            .put("app", "transport-planner").put("version", 1).put("exported", nowIso())
            .put("jobs", JSONArray().also { a -> jobs.forEach { a.put(it.toJson()) } })
            .toString(1)

        fun importJson(text: String): List<SavedJob> {
            val trimmed = text.trim()
            val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONObject(trimmed).optJSONArray("jobs") ?: JSONArray()
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(SavedJob::fromJson) }
        }
    }
}

package com.bluefirebeetle.transportplanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluefirebeetle.transportplanner.data.CargoItem
import com.bluefirebeetle.transportplanner.engine.TableImport

/** Column layouts the user can pick for pasted tables. AUTO uses headings, or Length · Width · Height · Qty (· Weight). */
enum class InputFormat(val label: String, val columns: List<TableImport.Field>?) {
    AUTO("Automatic", null),
    LWHQ("Length · Width · Height · Qty", listOf(TableImport.Field.L, TableImport.Field.W, TableImport.Field.H, TableImport.Field.QTY)),
    LWHQW("Length · Width · Height · Qty · Weight", listOf(TableImport.Field.L, TableImport.Field.W, TableImport.Field.H, TableImport.Field.QTY, TableImport.Field.KG)),
    DLWHQW("Description · Length · Width · Height · Qty · Weight", listOf(TableImport.Field.DESC, TableImport.Field.L, TableImport.Field.W, TableImport.Field.H, TableImport.Field.QTY, TableImport.Field.KG)),
    DQLWHW("Description · Qty · Length · Width · Height · Weight", listOf(TableImport.Field.DESC, TableImport.Field.QTY, TableImport.Field.L, TableImport.Field.W, TableImport.Field.H, TableImport.Field.KG)),
    QLWHW("Qty · Length · Width · Height · Weight", listOf(TableImport.Field.QTY, TableImport.Field.L, TableImport.Field.W, TableImport.Field.H, TableImport.Field.KG)),
    DIMS("Description · L×W×H · Qty · Weight", listOf(TableImport.Field.DESC, TableImport.Field.DIMS, TableImport.Field.QTY, TableImport.Field.KG));

    val hint: String get() = when (this) {
        AUTO -> "Uses your table's headings (Qty, L×W×H, Weight…). Without headings: Length · Width · Height · Qty, then Weight if there is a 5th number."
        DIMS -> "Sizes in one cell, like 120x100x90."
        else -> ""
    }
}

/** A table being imported: the raw rows plus the user's choices (headings, column meanings, units). */
class ImportSession(val rows: List<List<String>>, val source: String, startFormat: InputFormat = InputFormat.AUTO) {
    private val first = TableImport.guess(rows)
    var headerRow by mutableStateOf(first.headerRow)
    var format by mutableStateOf(startFormat)
        private set
    var fields by mutableStateOf(fieldsFor(startFormat))

    private fun fieldsFor(f: InputFormat): List<TableImport.Field> {
        val cols = f.columns ?: return first.fields.toList()
        val n = maxOf(first.fields.size, 1)
        return List(n) { cols.getOrElse(it) { TableImport.Field.IGNORE } }
    }

    /** Pick a column layout; columns are then read by position (a heading row, if found, is still skipped). */
    fun chooseFormat(f: InputFormat) {
        format = f
        fields = fieldsFor(f)
        weight = weightFromFields()
        val g = guess()
        TableImport.guessUnits(rows, g)
        unit = g.sizeUnit; tonnes = g.tonnes; unitReason = g.sizeReason
        excluded = converted.withIndex().filter { !it.value.usable() }.map { it.index }.toSet()
    }

    private fun weightFromFields() = when {
        TableImport.Field.KG_TOTAL in fields -> Weight.TOTAL
        TableImport.Field.KG in fields -> Weight.PIECE
        else -> Weight.NONE
    }
    var unit by mutableStateOf(first.sizeUnit)
    var tonnes by mutableStateOf(first.tonnes)
    var unitReason by mutableStateOf(first.sizeReason)
        private set
    /** Rows left out; rows with no usable size start unticked. */
    /** How the weight is given: no weight column, weight per piece, or total weight of the line. */
    enum class Weight(val label: String) { NONE("No weight"), PIECE("Per piece"), TOTAL("Line total") }

    var weight by mutableStateOf(weightFromFields())
        private set

    /** The column holding weights (remembered so it can be switched off and on again). */
    private var weightCol: Int = fields.indexOfFirst { it == TableImport.Field.KG || it == TableImport.Field.KG_TOTAL }

    /** False when "Per piece"/"Line total" was chosen but the table has no column left for it. */
    val weightColumnFound: Boolean get() = weight == Weight.NONE || fields.any { it == TableImport.Field.KG || it == TableImport.Field.KG_TOTAL }

    fun chooseWeight(w: Weight) {
        weight = w
        val list = fields.toMutableList()
        val cur = list.indexOfFirst { it == TableImport.Field.KG || it == TableImport.Field.KG_TOTAL }
        if (cur >= 0) weightCol = cur
        if (w == Weight.NONE) { if (cur >= 0) list[cur] = TableImport.Field.IGNORE }
        else {
            if (weightCol < 0 || weightCol >= list.size || (list[weightCol] != TableImport.Field.IGNORE && cur < 0)) {
                // first unused column after the size and quantity columns that holds numbers
                weightCol = (0 until list.size).firstOrNull { list[it] == TableImport.Field.IGNORE && numeric(it) } ?: -1
            }
            if (weightCol >= 0) list[weightCol] = if (w == Weight.TOTAL) TableImport.Field.KG_TOTAL else TableImport.Field.KG
        }
        fields = list
    }

    private fun numeric(k: Int): Boolean {
        val from = if (headerRow >= 0) headerRow + 1 else 0
        var n = 0; var num = 0
        for (i in from until rows.size) {
            val c = rows[i].getOrNull(k)?.trim() ?: continue
            if (c.isEmpty()) continue
            n++; if (TableImport.number(c).isFinite()) num++
        }
        return n > 0 && num * 2 >= n
    }

    /** The column order in words, e.g. "Length · Width · Height · Qty · Weight". */
    val orderText: String get() = fields.filter { it != TableImport.Field.IGNORE }.joinToString(" · ") { it.label }

    var excluded by mutableStateOf(
        TableImport.convert(rows, guess()).withIndex().filter { !it.value.usable() }.map { it.index }.toSet()
    )

    val columns: Int get() = fields.size

    fun guess(): TableImport.Guess = TableImport.Guess().also {
        it.header = headerRow >= 0
        it.headerRow = headerRow
        it.fields = fields.toTypedArray()
        it.sizeUnit = unit
        it.tonnes = tonnes
    }

    val converted: List<TableImport.Row> get() = TableImport.convert(rows, guess()).onEach {
        if (weight == Weight.NONE) it.problems.remove("weight missing")
    }

    /** Heading text (or first value) of a column, to help the user recognise it. */
    fun sample(k: Int): String {
        if (headerRow >= 0) rows.getOrNull(headerRow)?.getOrNull(k)?.takeIf { it.isNotBlank() }?.let { return it }
        val from = if (headerRow >= 0) headerRow + 1 else 0
        for (i in from until rows.size) rows[i].getOrNull(k)?.takeIf { it.isNotBlank() }?.let { return it }
        return ""
    }

    fun setField(k: Int, f: TableImport.Field) {
        fields = fields.toMutableList().also { list ->
            // one column per meaning (except Ignore)
            if (f != TableImport.Field.IGNORE) for (i in list.indices) if (i != k && list[i] == f) list[i] = TableImport.Field.IGNORE
            list[k] = f
        }
        weight = weightFromFields()
    }

    fun items(): List<CargoItem> {
        val hasCap = TableImport.Field.CAP in fields
        return converted.filterIndexed { i, _ -> i !in excluded }.map {
            // No stacking column: use the app default (stackable as high as the vehicle allows, other cargo on top up to its own weight).
            val st = if (it.hasStack) it.st else true
            val ms = if (it.ms > 0) it.ms else if (st) 0.0 else 1.0
            val cap = if (hasCap) it.cap else if (st) it.kg else 0.0
            if (weight == Weight.NONE) it.problems.remove("weight missing")
            CargoItem(d = it.d, q = it.q, l = it.l, w = it.w, h = it.h, kg = it.kg, st = st, ms = ms, rot = it.rot, cap = cap)
        }
    }

    init {
        if (startFormat != InputFormat.AUTO) chooseFormat(startFormat)
    }
}

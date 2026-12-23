package com.bluefirebeetle.transportplanner

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bluefirebeetle.transportplanner.data.CargoItem
import com.bluefirebeetle.transportplanner.engine.TableImport

/** A table being imported: the raw rows plus the user's choices (headings, column meanings, units). */
class ImportSession(val rows: List<List<String>>, val source: String) {
    private val first = TableImport.guess(rows)
    var headerRow by mutableStateOf(first.headerRow)
    var fields by mutableStateOf(first.fields.toList())
    var unit by mutableStateOf(first.sizeUnit)
    var tonnes by mutableStateOf(first.tonnes)
    val unitReason: String = first.sizeReason
    /** Rows left out; rows with no usable size start unticked. */
    var excluded by mutableStateOf(
        TableImport.convert(rows, first).withIndex().filter { !it.value.usable() }.map { it.index }.toSet()
    )

    val columns: Int get() = fields.size

    fun guess(): TableImport.Guess = TableImport.Guess().also {
        it.header = headerRow >= 0
        it.headerRow = headerRow
        it.fields = fields.toTypedArray()
        it.sizeUnit = unit
        it.tonnes = tonnes
    }

    val converted: List<TableImport.Row> get() = TableImport.convert(rows, guess())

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
    }

    fun items(): List<CargoItem> {
        val hasCap = TableImport.Field.CAP in fields
        return converted.filterIndexed { i, _ -> i !in excluded }.map {
            // No stacking column: use the app default (stackable as high as the vehicle allows, other cargo on top up to its own weight).
            val st = if (it.hasStack) it.st else true
            val ms = if (it.ms > 0) it.ms else if (st) 0.0 else 1.0
            val cap = if (hasCap) it.cap else if (st) it.kg else 0.0
            CargoItem(d = it.d, q = it.q, l = it.l, w = it.w, h = it.h, kg = it.kg, st = st, ms = ms, rot = it.rot, cap = cap)
        }
    }
}

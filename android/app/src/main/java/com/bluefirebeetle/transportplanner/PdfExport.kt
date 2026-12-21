package com.bluefirebeetle.transportplanner

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.bluefirebeetle.transportplanner.engine.Planner
import com.bluefirebeetle.transportplanner.render.DeckRenderer
import java.io.ByteArrayOutputStream

/**
 * A4 transport plan: company header, job details, cargo list, every load drawn from above,
 * then the plan (vehicles needed, totals, other mixes) at the end.
 */
object PdfExport {
    private const val PW = 595
    private const val PH = 842
    private const val M = 40f
    private val INK = 0xFF0D0F11.toInt()
    private val MUTE = 0xFF555E66.toInt()
    private val LINE = 0xFFB9C1C8.toInt()
    private val RED = 0xFFC8261B.toInt()

    /** Where pages go: a PDF file, or images for previews. */
    interface PageSink {
        fun start(number: Int, width: Int, height: Int): Canvas
        fun finish()
    }

    fun build(state: AppState): ByteArray {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        render(state, object : PageSink {
            override fun start(number: Int, width: Int, height: Int): Canvas =
                doc.startPage(PdfDocument.PageInfo.Builder(width, height, number).create()).also { page = it }.canvas
            override fun finish() { page?.let { doc.finishPage(it) } }
        })
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }

    /** Pages as images (for checking the layout). */
    fun renderImages(state: AppState, scale: Float = 1.5f): List<Bitmap> {
        val pages = ArrayList<Bitmap>()
        render(state, object : PageSink {
            override fun start(number: Int, width: Int, height: Int): Canvas {
                val b = Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
                pages.add(b)
                return Canvas(b).also { it.drawColor(0xFFFFFFFF.toInt()); it.scale(scale, scale) }
            }
            override fun finish() {}
        })
        return pages
    }

    fun render(state: AppState, sink: PageSink) {
        val plan = state.plan
        val r = plan?.result
        var pageNo = 0
        var started = false
        lateinit var c: Canvas
        var y = 0f

        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 20f; typeface = Typeface.DEFAULT_BOLD }
        val h2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 13f; typeface = Typeface.DEFAULT_BOLD }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 9.5f }
        val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MUTE; textSize = 8.5f }
        val rule = Paint().apply { color = LINE; strokeWidth = 0.6f }

        fun newPage() {
            if (started) { finishFooter(c, pageNo, small); sink.finish() }
            pageNo++
            c = sink.start(pageNo, PW, PH)
            started = true
            y = M
        }

        fun need(h: Float) {
            if (y + h > PH - M - 14) newPage()
        }

        fun wrap(text: String, p: Paint, width: Float): List<String> {
            val out = ArrayList<String>()
            for (para in text.split("\n")) {
                var rest = para
                if (rest.isEmpty()) { out.add(""); continue }
                while (rest.isNotEmpty()) {
                    var n = p.breakText(rest, true, width, null)
                    if (n < rest.length) {
                        val sp = rest.lastIndexOf(' ', n)
                        if (sp > 0) n = sp
                    }
                    out.add(rest.substring(0, n).trimEnd())
                    rest = rest.substring(n).trimStart()
                }
            }
            return out
        }

        fun para(text: String, p: Paint = body, width: Float = PW - 2 * M, x: Float = M, gap: Float = 3f) {
            for (line in wrap(text, p, width)) {
                need(p.textSize + gap)
                y += p.textSize
                c.drawText(line, x, y, p)
                y += gap
            }
        }

        newPage()

        // company header
        val logo: Bitmap? = state.logo
        if (logo != null || state.brandName.isNotBlank()) {
            var x = M
            if (logo != null) {
                val hh = 44f
                val ww = hh * logo.width / logo.height
                c.drawBitmap(logo, null, RectF(M, y, M + ww, y + hh), Paint(Paint.FILTER_BITMAP_FLAG))
                x = M + ww + 14
            }
            if (state.brandName.isNotBlank()) {
                val bp = Paint(title).apply { textSize = 16f }
                c.drawText(state.brandName, x, y + 28, bp)
            }
            y += 54
            c.drawLine(M, y, PW - M, y, rule); y += 14
        }
        y += 4
        c.drawText("Transport plan", M, y + 18, title); y += 30
        val info = listOf(
            "Job" to state.job.name.ifBlank { "—" }, "Client" to state.job.client.ifBlank { "—" }, "Date" to state.job.date.ifBlank { "—" },
        )
        var ix = M
        for ((k, v) in info) {
            c.drawText(k, ix, y + 10, small); c.drawText(v, ix, y + 23, bold); ix += (PW - 2 * M) / 3
        }
        y += 32
        if (state.job.notes.isNotBlank()) { para("Notes: ${state.job.notes}", body) }
        y += 8

        // cargo list
        need(40f)
        c.drawText("Cargo list", M, y + 13, h2); y += 22
        val cols = floatArrayOf(M, M + 20, M + 200, M + 240, M + 340, M + 400)
        val heads = listOf("#", "Description", "Qty", "L × W × H cm", "kg / pc", "Stacking")
        heads.forEachIndexed { i, s -> c.drawText(s, cols[i], y + 9, bold) }
        y += 13; c.drawLine(M, y, PW - M, y, rule); y += 2
        state.cargo.forEachIndexed { i, it ->
            need(16f)
            val stack = (if (it.st) (if (Math.floor(it.ms) > 0) "Yes, max ${Math.floor(it.ms).toInt()} high" else "Yes") else "No") +
                    if (it.cap > 0) "; carries ${fmt(it.cap)} kg" else ""
            val row = listOf("${i + 1}", it.d, fmt(it.q), "${fmt(it.l)} × ${fmt(it.w)} × ${fmt(it.h)}", fmt(it.kg), stack)
            row.forEachIndexed { k, s ->
                val w = (if (k < cols.size - 1) cols[k + 1] - cols[k] else PW - M - cols[k]) - 6
                c.drawText(ellipsize(s, body, w), cols[k], y + 10, body)
            }
            y += 14; c.drawLine(M, y, PW - M, y, rule); y += 1
        }
        y += 14

        if (plan == null || r == null) {
            para("No plan: add cargo and switch on at least one vehicle.", body)
        } else {
            // loads
            need(30f)
            c.drawText("Load plans", M, y + 13, h2); y += 20
            para("Top view of each deck, front (cab end) on the left, all at one scale. ↑ marks cargo on top of another item; the red ring is the centre of weight.", small)
            y += 4
            val maxL = plan.loads.maxOf { it.load.v.L }
            val w = PW - 2 * M
            for (lv in plan.loads) {
                val deckH = DeckRenderer.height(w, lv.load.v, maxL, 2f)
                need(deckH + 78)
                c.drawText("${lv.label}: ${lv.load.v.name}" + if (lv.group.count > 1) "  (${lv.group.count} identical loads)" else "", M, y + 11, bold)
                y += 16
                val parts = Planner.counts(lv.load).entries.joinToString(",  ") { "${it.value} × #${it.key + 1} ${plan.items[it.key].d}" }
                para(parts, body)
                val s = lv.stats
                para("Weight ${fmt(lv.load.kg)} of ${fmt(lv.load.v.kg)} kg  ·  Floor used ${fmt(s.ap)}%  ·  Deck length used ${fmt(s.len, 2)} of ${fmt(lv.load.v.L, 2)} m", small)
                lv.balance?.let { b ->
                    para(
                        "Balance: front ${fmt(b.front)}% / rear ${fmt(b.rear)}%, left ${fmt(b.left)}% / right ${fmt(b.right)}%, centre of weight ${fmt(b.x, 2)} m from the front" +
                                if (b.warnings.isNotEmpty()) "  —  ${b.warnings.joinToString(", ")}" else "",
                        if (b.warnings.isNotEmpty()) Paint(small).apply { color = RED } else small,
                    )
                }
                y += 4
                c.save(); c.translate(M, y)
                DeckRenderer.draw(c, lv.load, lv.balance, maxL, w, 2f, 7f, 10f, 0.75f, DeckRenderer.Colors(INK, 0xFFF1F3F5.toInt(), 0xFF8D969E.toInt()), null)
                c.restore()
                y += deckH + 14
            }

            // plan summary at the end
            need(120f)
            c.drawLine(M, y, PW - M, y, Paint(rule).apply { color = INK; strokeWidth = 1.2f }); y += 16
            c.drawText("Plan", M, y + 14, Paint(title).apply { textSize = 17f }); y += 24
            para("Vehicles needed (${if (r.costMode) "lowest cost" else "fewest trips"}):", small)
            for (m in r.mix) {
                need(20f)
                c.drawText("${m.n}", M, y + 16, Paint(title).apply { textSize = 18f })
                c.drawText(m.v.name + if (m.v.own) "  (own)" else "  (hired)", M + 34, y + 15, body)
                y += 22
            }
            y += 4
            val kp = mutableListOf("Total trips ${r.best.loads.size}")
            if (r.withCost) kp.add("Total cost AED ${fmt(r.cost)}" + if (r.noCost.isNotEmpty()) "+" else "")
            kp.add("Cargo ${fmt(r.totalKg / 1000, 2)} t"); kp.add("${fmt(r.totalPieces.toDouble())} pieces")
            para(kp.joinToString("   ·   "), bold)
            if (r.noCost.isNotEmpty()) para("No cost entered for ${r.noCost.joinToString(", ") { it.name }}; counted as AED 0.", small)
            if (r.best.nofit.isNotEmpty()) para("Does not fit any vehicle: " + r.best.nofit.joinToString(", ") { plan.items[it].d }, Paint(body).apply { color = RED })
            if (r.alts.size > 1) {
                y += 6
                para("Other mixes compared", bold)
                r.alts.take(5).forEach { a ->
                    para("${a.key}  —  ${a.p.loads.size} trip${if (a.p.loads.size > 1) "s" else ""}" + if (r.withCost) ", AED ${fmt(Planner.planCost(a.p))}" else "", body)
                }
            }
            y += 8
            para("Axle loads are not calculated; check them against each vehicle's limits for heavy loads. Inclined pieces need an A-frame or support, not included in the space used.", small)
        }

        if (started) { finishFooter(c, pageNo, small); sink.finish() }
    }

    private fun finishFooter(c: Canvas, n: Int, p: Paint) {
        c.drawText("Transport Planner  ·  page $n", M, PH - 22f, p)
    }

    private fun ellipsize(s: String, p: Paint, w: Float): String {
        if (p.measureText(s) <= w) return s
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > w) t = t.dropLast(1)
        return "$t…"
    }
}

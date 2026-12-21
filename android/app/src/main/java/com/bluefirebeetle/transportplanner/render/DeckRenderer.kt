package com.bluefirebeetle.transportplanner.render

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.bluefirebeetle.transportplanner.engine.Planner

/** Piece colours, one per cargo line (repeats after ten). */
val PIECE_COLORS = intArrayOf(
    0xFFE0731A.toInt(), 0xFF2F6FDF.toInt(), 0xFF1D9A6C.toInt(), 0xFFD99A00.toInt(), 0xFF8A4FD6.toInt(),
    0xFFD1497A.toInt(), 0xFF0E93A8.toInt(), 0xFF8A7350.toInt(), 0xFF5F6B2E.toInt(), 0xFFC2571A.toInt(),
)

fun pieceColor(i: Int) = PIECE_COLORS[((i % PIECE_COLORS.size) + PIECE_COLORS.size) % PIECE_COLORS.size]

/**
 * Top view of one deck, front (cab end) on the left. Every deck is drawn at the same scale (set by the
 * longest vehicle in the plan) so loads can be compared by eye.
 */
object DeckRenderer {
    class Colors(val ink: Int, val deck: Int, val mute: Int, val select: Int = 0xFFE8251A.toInt())

    class Hit(val rect: RectF, val place: Planner.Place, val up: Boolean)

    private fun cabLen(maxL: Double) = maxL * 0.024 * 1.6

    /** Pixels per metre when the longest deck plus its cab fills [width]. */
    fun scale(width: Float, maxL: Double) = (width / (maxL + cabLen(maxL))).toFloat()

    fun height(width: Float, v: Planner.Vehicle, maxL: Double, pad: Float) = (v.W * scale(width, maxL)).toFloat() + pad * 2

    /**
     * @param minFont smallest label size in px; labels that do not fit even at this size are shortened or left out
     * @param maxFont largest label size in px
     */
    fun draw(
        c: Canvas, load: Planner.Load, bal: Planner.Balance?, maxL: Double, width: Float, pad: Float,
        minFont: Float, maxFont: Float, dp: Float, colors: Colors, selected: Planner.Place?,
    ): List<Hit> {
        val v = load.v
        val s = scale(width, maxL)
        val cab = (cabLen(maxL) * s).toFloat()
        val x0 = cab
        val y0 = pad
        val L = (v.L * s).toFloat()
        val W = (v.W * s).toFloat()
        val hits = ArrayList<Hit>()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        // cab and deck
        fill.color = colors.ink; fill.alpha = 190
        c.drawRoundRect(RectF(0f, y0 + W * 0.15f, cab - 3 * dp, y0 + W * 0.85f), 3 * dp, 3 * dp, fill)
        fill.color = colors.deck; fill.alpha = 255
        c.drawRect(x0, y0, x0 + L, y0 + W, fill)
        stroke.color = colors.ink; stroke.strokeWidth = 1.5f * dp
        c.drawRect(x0, y0, x0 + L, y0 + W, stroke)
        // middle of the deck
        val mid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = colors.mute; strokeWidth = 1f * dp
            pathEffect = DashPathEffect(floatArrayOf(5 * dp, 5 * dp), 0f)
        }
        c.drawLine(x0 + L / 2, y0, x0 + L / 2, y0 + W, mid)
        c.drawLine(x0, y0 + W / 2, x0 + L, y0 + W / 2, mid)

        val fontPx = (0.024 * maxL * s).toFloat().coerceIn(minFont, maxFont)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt(); textSize = fontPx; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER
        }
        fun label(p: Planner.Place) = "${p.i + 1}" + (if (p.n > 1) "×${p.n}" else "") +
                (when (p.o.m) { "vert" -> " V"; "incl" -> " I"; else -> "" })

        fun piece(p: Planner.Place, up: Boolean) {
            val ins = (if (up) 0.08 else 0.02) * s
            val r = RectF(
                (x0 + p.x * s + ins).toFloat(), (y0 + p.y * s + ins).toFloat(),
                (x0 + (p.x + p.w) * s - ins).toFloat(), (y0 + (p.y + p.h) * s - ins).toFloat(),
            )
            if (r.width() < 1f) r.right = r.left + 1f
            if (r.height() < 1f) r.bottom = r.top + 1f
            fill.color = pieceColor(p.i); fill.alpha = if (up) 255 else 222
            c.drawRoundRect(r, 2 * dp, 2 * dp, fill)
            val sel = selected != null && selected === p
            stroke.pathEffect = if (up && !sel) DashPathEffect(floatArrayOf(6 * dp, 4 * dp), 0f) else null
            stroke.color = when { sel -> colors.select; up -> 0xFFFFFFFF.toInt(); else -> colors.ink }
            stroke.strokeWidth = when { sel -> 3.5f * dp; up -> 2f * dp; else -> 1f * dp }
            c.drawRoundRect(r, 2 * dp, 2 * dp, stroke)
            stroke.pathEffect = null
            var t = (if (up) "↑" else "") + label(p)
            fun fits(str: String) = r.width() > text.measureText(str) + 6 * dp && r.height() > fontPx * 1.25f
            var show = fits(t)
            if (!show) { t = (if (up) "↑" else "") + (p.i + 1); show = fits(t) }
            if (show) c.drawText(t, r.centerX(), r.centerY() - (text.descent() + text.ascent()) / 2, text)
            hits.add(Hit(r, p, up))
        }
        load.pl.forEach { piece(it, false) }
        load.up.forEach { piece(it, true) }

        // centre of weight
        if (bal != null) {
            val cx = (x0 + bal.x * s).toFloat()
            val cy = (y0 + bal.y * s).toFloat()
            val rr = maxOf(fontPx * 0.55f, 6 * dp)
            fill.color = 0xFFFFFFFF.toInt(); fill.alpha = 255
            c.drawCircle(cx, cy, rr, fill)
            stroke.color = colors.select; stroke.strokeWidth = rr * 0.45f
            c.drawCircle(cx, cy, rr, stroke)
            fill.color = colors.select
            c.drawCircle(cx, cy, rr * 0.28f, fill)
        }
        return hits
    }
}

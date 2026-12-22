package com.bluefirebeetle.transportplanner.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.bluefirebeetle.transportplanner.engine.Planner
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A small software 3D view of one load: deck, cab, max-height frame and every piece, drawn with
 * flat-shaded faces sorted back to front. x = along the deck, y = up, z = across.
 */
class Scene3D(private val load: Planner.Load, items: List<Planner.Item>) {
    private class Box(
        val cx: Double, val cy: Double, val cz: Double,
        val sx: Double, val sy: Double, val sz: Double,
        val tilt: Double, val aroundZ: Boolean, val color: Int, val outline: Boolean = true,
    ) {
        val corners: Array<DoubleArray> = Array(8) { c ->
            var x = (if (c and 1 != 0) 0.5 else -0.5) * sx
            var y = (if (c and 2 != 0) 0.5 else -0.5) * sy
            var z = (if (c and 4 != 0) 0.5 else -0.5) * sz
            val t = if (aroundZ) -tilt else tilt
            if (t != 0.0) {
                val co = cos(t); val si = sin(t)
                if (aroundZ) { val nx = x * co - y * si; y = x * si + y * co; x = nx } else { val ny = y * co - z * si; z = y * si + z * co; y = ny }
            }
            doubleArrayOf(cx + x, cy + y, cz + z)
        }
    }

    private val boxes = ArrayList<Box>()
    private val v = load.v
    private val cabL = min(1.8, max(0.9, v.L * 0.18))
    private val cabH = min(2.6, max(1.4, v.H * 0.9))

    // camera
    var yaw = 0.5
    var pitch = 0.5
    var dist = 20.0
    private var tx = 0.0
    private var ty = 0.0
    private var tz = 0.0
    private val fov = Math.toRadians(38.0)

    init {
        val dh = 0.12
        boxes.add(Box(v.L / 2, -dh / 2, v.W / 2, v.L, dh, v.W, 0.0, false, 0xFF7D878F.toInt()))
        boxes.add(Box(-cabL / 2 - 0.15, cabH / 2 - dh, v.W / 2, cabL, cabH, v.W * 0.94, 0.0, false, 0xFF465059.toInt()))
        boxes.add(Box(-0.13, cabH * 0.72 - dh, v.W / 2, 0.05, cabH * 0.45, v.W * 0.8, 0.0, false, 0xFF9FC3D9.toInt(), false))
        for (p in load.all()) {
            val it = items[p.i]
            val o = p.o
            val hh = o.h
            val sx = if (p.r) o.bd[1] else o.bd[0]
            val sz = if (p.r) o.bd[0] else o.bd[1]
            for (k in 0 until p.n) {
                boxes.add(
                    Box(
                        p.x + p.w / 2, p.z + k * hh + hh / 2, p.y + p.h / 2,
                        max(sx - 0.03, 0.01), max(o.bd[2] - 0.012, 0.005), max(sz - 0.03, 0.01),
                        o.t, p.r, pieceColor(p.i),
                    )
                )
            }
            if (p.z == 0.0 && !it.st && !(it.cap > 0) && o.m != "incl") {
                val q = min(p.w, p.h) * 0.4
                boxes.add(Box(p.x + p.w / 2, hh + 0.01, p.y + p.h / 2, q, 0.02, q, 0.0, false, 0xFFE8251A.toInt(), false))
            }
        }
    }

    /** Place the camera so the whole vehicle and load fill the view. Tall screens look along the deck. */
    fun fit(aspect: Double) {
        val x0 = -cabL - 0.15
        val x1 = v.L
        val y1 = max(v.H, cabH)
        tx = (x0 + x1) / 2; ty = y1 * 0.35; tz = v.W / 2
        val dir = if (aspect < 0.9) doubleArrayOf(0.95, 0.9, 0.7) else doubleArrayOf(0.55, 0.62, 0.95)
        val n = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2])
        yaw = atan2(dir[0], dir[2])
        pitch = asin(dir[1] / n)
        val pts = ArrayList<DoubleArray>()
        for (x in listOf(x0, x1)) for (y in listOf(-0.12, y1)) for (z in listOf(0.0, v.W)) pts.add(doubleArrayOf(x, y, z))
        dist = max(v.L, 3.0) * 1.6
        repeat(12) {
            val cam = camera()
            var m = 0.0
            val f = 1 / tan(fov / 2)
            for (p in pts) {
                val q = toCam(cam, p)
                if (q[2] <= 0.01) { m = 10.0; continue }
                m = max(m, max(abs(q[0] / q[2] * f / aspect), abs(q[1] / q[2] * f)))
            }
            if (m <= 0 || m.isNaN()) return
            dist *= m / 0.86
        }
    }

    fun rotate(dYaw: Double, dPitch: Double) {
        yaw += dYaw
        pitch = (pitch + dPitch).coerceIn(0.05, 1.52)
    }

    fun zoom(factor: Double) {
        dist = (dist / factor).coerceIn(1.0, 400.0)
    }

    /** Camera basis: position, right, up, forward. */
    private fun camera(): Array<DoubleArray> {
        val px = tx + dist * cos(pitch) * sin(yaw)
        val py = ty + dist * sin(pitch)
        val pz = tz + dist * cos(pitch) * cos(yaw)
        val f = norm(doubleArrayOf(tx - px, ty - py, tz - pz))
        val r = norm(cross(f, doubleArrayOf(0.0, 1.0, 0.0)))
        val u = cross(r, f)
        return arrayOf(doubleArrayOf(px, py, pz), r, u, f)
    }

    private fun toCam(cam: Array<DoubleArray>, p: DoubleArray): DoubleArray {
        val d = doubleArrayOf(p[0] - cam[0][0], p[1] - cam[0][1], p[2] - cam[0][2])
        return doubleArrayOf(dot(d, cam[1]), dot(d, cam[2]), dot(d, cam[3]))
    }

    /* ---------- depth-buffer renderer: every pixel keeps the nearest surface ---------- */
    private var bmp: Bitmap? = null
    private var color = IntArray(0)
    private var depth = FloatArray(0)
    private var bw = 0
    private var bh = 0

    /**
     * Draw the scene. [quality] below 1 renders fewer pixels (used while the user is turning the model)
     * and is scaled up smoothly.
     */
    fun draw(c: Canvas, w: Float, h: Float, dp: Float, background: Int, frameColor: Int, quality: Float = 1f) {
        val W = max(1, (w * quality).toInt())
        val H = max(1, (h * quality).toInt())
        if (W != bw || H != bh || bmp == null) {
            bw = W; bh = H
            bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            color = IntArray(W * H); depth = FloatArray(W * H)
        }
        java.util.Arrays.fill(color, background or 0xFF000000.toInt())
        java.util.Arrays.fill(depth, 0f) // depth holds 1/z: 0 = infinitely far
        val cam = camera()
        val focal = (H / 2.0) / tan(fov / 2)
        val cxs = W / 2.0
        val cys = H / 2.0
        val near = 0.05
        val light = norm(doubleArrayOf(-0.35, 0.85, 0.45))
        val quads = arrayOf(intArrayOf(0, 2, 6, 4), intArrayOf(1, 5, 7, 3), intArrayOf(0, 4, 5, 1), intArrayOf(2, 3, 7, 6), intArrayOf(0, 1, 3, 2), intArrayOf(4, 6, 7, 5))
        val edges = arrayOf(intArrayOf(0, 1), intArrayOf(2, 3), intArrayOf(4, 5), intArrayOf(6, 7), intArrayOf(0, 2), intArrayOf(1, 3), intArrayOf(4, 6), intArrayOf(5, 7), intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7))
        val px = DoubleArray(8); val py = DoubleArray(8); val pz = DoubleArray(8); val ok = BooleanArray(8)
        val edgeColor = 0xFF15181B.toInt()
        val thick = quality >= 0.99f && dp >= 2f

        fun project(p: DoubleArray, i: Int) {
            val q = toCam(cam, p)
            ok[i] = q[2] > near
            if (ok[i]) { px[i] = cxs + q[0] / q[2] * focal; py[i] = cys - q[1] / q[2] * focal; pz[i] = 1.0 / q[2] }
        }

        // solid faces
        for (b in boxes) {
            for (k in 0 until 8) project(b.corners[k], k)
            for (q in quads) {
                if (!ok[q[0]] || !ok[q[1]] || !ok[q[2]] || !ok[q[3]]) continue
                var fx = 0.0; var fy = 0.0; var fz = 0.0
                for (k in q) { fx += b.corners[k][0]; fy += b.corners[k][1]; fz += b.corners[k][2] }
                fx /= 4; fy /= 4; fz /= 4
                val nrm = norm(doubleArrayOf(fx - b.cx, fy - b.cy, fz - b.cz))
                if (dot(nrm, doubleArrayOf(cam[0][0] - fx, cam[0][1] - fy, cam[0][2] - fz)) <= 0) continue
                val col = shadeColor(b.color, 0.6 + 0.4 * max(0.0, dot(nrm, light)))
                tri(px[q[0]], py[q[0]], pz[q[0]], px[q[1]], py[q[1]], pz[q[1]], px[q[2]], py[q[2]], pz[q[2]], col)
                tri(px[q[0]], py[q[0]], pz[q[0]], px[q[2]], py[q[2]], pz[q[2]], px[q[3]], py[q[3]], pz[q[3]], col)
            }
        }
        // box edges, hidden where something is in front
        for (b in boxes) {
            if (!b.outline) continue
            for (k in 0 until 8) project(b.corners[k], k)
            for (e in edges) {
                if (ok[e[0]] && ok[e[1]]) line(px[e[0]], py[e[0]], pz[e[0]], px[e[1]], py[e[1]], pz[e[1]], edgeColor, 1f, thick)
            }
        }
        // max cargo height frame, hidden behind solid things
        val fc = Array(8) { c8 -> doubleArrayOf(if (c8 and 1 != 0) v.L else 0.0, if (c8 and 2 != 0) v.H else 0.0, if (c8 and 4 != 0) v.W else 0.0) }
        for (k in 0 until 8) project(fc[k], k)
        for (e in edges) {
            if (ok[e[0]] && ok[e[1]]) line(px[e[0]], py[e[0]], pz[e[0]], px[e[1]], py[e[1]], pz[e[1]], frameColor, 0.65f, false)
        }
        val out = bmp!!
        out.setPixels(color, 0, W, 0, 0, W, H)
        c.drawBitmap(out, null, android.graphics.RectF(0f, 0f, w, h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }

    /** Filled triangle with depth test (z values are 1/distance, so bigger = nearer). */
    private fun tri(x0: Double, y0: Double, z0: Double, x1: Double, y1: Double, z1: Double, x2: Double, y2: Double, z2: Double, col: Int) {
        val area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
        if (abs(area) < 1e-9) return
        val minX = max(0, kotlin.math.floor(min(x0, min(x1, x2))).toInt())
        val maxX = min(bw - 1, kotlin.math.ceil(max(x0, max(x1, x2))).toInt())
        val minY = max(0, kotlin.math.floor(min(y0, min(y1, y2))).toInt())
        val maxY = min(bh - 1, kotlin.math.ceil(max(y0, max(y1, y2))).toInt())
        if (minX > maxX || minY > maxY) return
        val inv = 1.0 / area
        for (yy in minY..maxY) {
            val sy = yy + 0.5
            var idx = yy * bw + minX
            for (xx in minX..maxX) {
                val sx = xx + 0.5
                val w0 = ((x1 - sx) * (y2 - sy) - (x2 - sx) * (y1 - sy)) * inv
                val w1 = ((x2 - sx) * (y0 - sy) - (x0 - sx) * (y2 - sy)) * inv
                val w2 = 1.0 - w0 - w1
                if (w0 >= -1e-7 && w1 >= -1e-7 && w2 >= -1e-7) {
                    val z = (w0 * z0 + w1 * z1 + w2 * z2).toFloat()
                    if (z > depth[idx]) { depth[idx] = z; color[idx] = col }
                }
                idx++
            }
        }
    }

    /** Line with depth test; [mix] = how strongly the line colour covers what is below. */
    private fun line(x0: Double, y0: Double, z0: Double, x1: Double, y1: Double, z1: Double, col: Int, mix: Float, thick: Boolean) {
        val steps = max(1, kotlin.math.ceil(max(abs(x1 - x0), abs(y1 - y0))).toInt())
        for (s in 0..steps) {
            val t = s.toDouble() / steps
            val x = (x0 + (x1 - x0) * t).toInt()
            val y = (y0 + (y1 - y0) * t).toInt()
            val z = (z0 + (z1 - z0) * t).toFloat()
            plot(x, y, z, col, mix)
            if (thick) { plot(x + 1, y, z, col, mix); plot(x, y + 1, z, col, mix) }
        }
    }

    private fun plot(x: Int, y: Int, z: Float, col: Int, mix: Float) {
        if (x < 0 || y < 0 || x >= bw || y >= bh) return
        val i = y * bw + x
        // small allowance so an edge is not hidden by the face it belongs to
        if (z * 1.004f < depth[i]) return
        color[i] = if (mix >= 1f) col else blend(color[i], col, mix)
    }

    private fun blend(a: Int, b: Int, k: Float): Int {
        val r = (Color.red(a) * (1 - k) + Color.red(b) * k).toInt()
        val g = (Color.green(a) * (1 - k) + Color.green(b) * k).toInt()
        val bl = (Color.blue(a) * (1 - k) + Color.blue(b) * k).toInt()
        return Color.argb(255, r, g, bl)
    }

    private fun shadeColor(c: Int, k: Double): Int {
        val r = (Color.red(c) * k).toInt().coerceIn(0, 255)
        val g = (Color.green(c) * k).toInt().coerceIn(0, 255)
        val b = (Color.blue(c) * k).toInt().coerceIn(0, 255)
        return Color.argb(255, r, g, b)
    }

    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    private fun norm(a: DoubleArray): DoubleArray {
        val l = sqrt(dot(a, a)); return if (l == 0.0) a else doubleArrayOf(a[0] / l, a[1] / l, a[2] / l)
    }
}

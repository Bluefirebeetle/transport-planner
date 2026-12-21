package com.bluefirebeetle.transportplanner.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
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
        boxes.add(Box(-cabL / 2 - 0.15, cabH / 2 - dh, v.W / 2, cabL, cabH, v.W * 0.94, 0.0, false, 0xFF2B3238.toInt()))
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

    private class Face(val pts: FloatArray, val depth: Double, val color: Int, val outline: Boolean)

    fun draw(c: Canvas, w: Float, h: Float, dp: Float, background: Int, frameColor: Int) {
        c.drawRect(0f, 0f, w, h, Paint().apply { color = background })
        val cam = camera()
        val focal = (h / 2) / tan(fov / 2)
        val cxs = w / 2
        val cys = h / 2
        val light = norm(doubleArrayOf(-0.35, 0.85, 0.45))
        val faces = ArrayList<Face>()
        val quads = arrayOf(intArrayOf(0, 2, 6, 4), intArrayOf(1, 5, 7, 3), intArrayOf(0, 4, 5, 1), intArrayOf(2, 3, 7, 6), intArrayOf(0, 1, 3, 2), intArrayOf(4, 6, 7, 5))
        for (b in boxes) {
            val proj = Array(8) { toCam(cam, b.corners[it]) }
            for (q in quads) {
                var fx = 0.0; var fy = 0.0; var fz = 0.0
                for (k in q) { fx += b.corners[k][0]; fy += b.corners[k][1]; fz += b.corners[k][2] }
                fx /= 4; fy /= 4; fz /= 4
                val nrm = norm(doubleArrayOf(fx - b.cx, fy - b.cy, fz - b.cz))
                val tc = doubleArrayOf(cam[0][0] - fx, cam[0][1] - fy, cam[0][2] - fz)
                if (dot(nrm, tc) <= 0) continue
                if (q.any { proj[it][2] <= 0.05 }) continue
                val pts = FloatArray(8)
                for ((j, k) in q.withIndex()) {
                    pts[j * 2] = (cxs + proj[k][0] / proj[k][2] * focal).toFloat()
                    pts[j * 2 + 1] = (cys - proj[k][1] / proj[k][2] * focal).toFloat()
                }
                val shade = 0.6 + 0.4 * max(0.0, dot(nrm, light))
                faces.add(Face(pts, sqrt(dot(tc, tc)), shadeColor(b.color, shade), b.outline))
            }
        }
        faces.sortByDescending { it.depth }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; color = 0xFF111111.toInt(); strokeWidth = 0.8f * dp; alpha = 200
        }
        val path = Path()
        for (f in faces) {
            path.reset()
            path.moveTo(f.pts[0], f.pts[1]); path.lineTo(f.pts[2], f.pts[3]); path.lineTo(f.pts[4], f.pts[5]); path.lineTo(f.pts[6], f.pts[7]); path.close()
            fill.color = f.color
            c.drawPath(path, fill)
            if (f.outline) c.drawPath(path, edge)
        }
        // max cargo height frame
        val fr = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = frameColor; strokeWidth = 1f * dp; alpha = 150 }
        val corners = ArrayList<DoubleArray>()
        for (c8 in 0 until 8) corners.add(doubleArrayOf(if (c8 and 1 != 0) v.L else 0.0, if (c8 and 2 != 0) v.H else 0.0, if (c8 and 4 != 0) v.W else 0.0))
        val edges = arrayOf(intArrayOf(0, 1), intArrayOf(2, 3), intArrayOf(4, 5), intArrayOf(6, 7), intArrayOf(0, 2), intArrayOf(1, 3), intArrayOf(4, 6), intArrayOf(5, 7), intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7))
        val pc = corners.map { toCam(cam, it) }
        for (e in edges) {
            val a = pc[e[0]]; val b = pc[e[1]]
            if (a[2] <= 0.05 || b[2] <= 0.05) continue
            c.drawLine(
                (cxs + a[0] / a[2] * focal).toFloat(), (cys - a[1] / a[2] * focal).toFloat(),
                (cxs + b[0] / b[2] * focal).toFloat(), (cys - b[1] / b[2] * focal).toFloat(), fr,
            )
        }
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

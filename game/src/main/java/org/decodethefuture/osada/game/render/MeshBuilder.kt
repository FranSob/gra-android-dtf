package org.decodethefuture.osada.game.render

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Material ids, carried in the vertex colour's alpha. */
object Mat {
    const val SOLID = 1f
    const val WATER = 0.5f
    const val GLOW = 0.2f
}

/**
 * Builds flat-shaded low-poly geometry: position, normal and colour per vertex. Every closed shape
 * sets a pivot inside itself and each triangle's normal is turned to face away from it, so the
 * winding of the helpers below never has to be thought about.
 */
class MeshBuilder {
    var data = FloatArray(8192)
        private set
    var size = 0
        private set

    private var m = identity()
    private val stack = ArrayDeque<FloatArray>()
    private var pivot: FloatArray? = null

    val vertexCount get() = size / STRIDE

    companion object {
        const val STRIDE = 10
        fun identity() = FloatArray(16).also { it[0] = 1f; it[5] = 1f; it[10] = 1f; it[15] = 1f }

        fun rgb(c: Int, mat: Float = Mat.SOLID) = floatArrayOf(
            ((c shr 16) and 0xFF) / 255f, ((c shr 8) and 0xFF) / 255f, (c and 0xFF) / 255f, mat,
        )

        /** Lightens (>0) or darkens (<0) a colour by a fraction. */
        fun shade(c: Int, f: Float): Int {
            fun ch(v: Int) = if (f >= 0) (v + (255 - v) * f).toInt().coerceIn(0, 255) else (v * (1 + f)).toInt().coerceIn(0, 255)
            return (ch((c shr 16) and 0xFF) shl 16) or (ch((c shr 8) and 0xFF) shl 8) or ch(c and 0xFF)
        }
    }

    // ---- transform ----

    fun push() { stack.addLast(m.copyOf()) }
    fun pop() { m = stack.removeLast() }

    fun translate(x: Float, y: Float, z: Float) {
        val t = identity(); t[12] = x; t[13] = y; t[14] = z
        m = mul(m, t)
    }

    fun rotateY(rad: Float) {
        val c = cos(rad); val s = sin(rad)
        val r = identity(); r[0] = c; r[2] = -s; r[8] = s; r[10] = c
        m = mul(m, r)
    }

    fun rotateX(rad: Float) {
        val c = cos(rad); val s = sin(rad)
        val r = identity(); r[5] = c; r[6] = s; r[9] = -s; r[10] = c
        m = mul(m, r)
    }

    fun rotateZ(rad: Float) {
        val c = cos(rad); val s = sin(rad)
        val r = identity(); r[0] = c; r[1] = s; r[4] = -s; r[5] = c
        m = mul(m, r)
    }

    fun scale(x: Float, y: Float = x, z: Float = x) {
        val t = identity(); t[0] = x; t[5] = y; t[10] = z
        m = mul(m, t)
    }

    private fun mul(a: FloatArray, b: FloatArray): FloatArray {
        val r = FloatArray(16)
        for (c in 0 until 4) for (row in 0 until 4) {
            var s = 0f
            for (k in 0 until 4) s += a[k * 4 + row] * b[c * 4 + k]
            r[c * 4 + row] = s
        }
        return r
    }

    private fun tx(x: Float, y: Float, z: Float) = floatArrayOf(
        m[0] * x + m[4] * y + m[8] * z + m[12],
        m[1] * x + m[5] * y + m[9] * z + m[13],
        m[2] * x + m[6] * y + m[10] * z + m[14],
    )

    private inline fun withPivot(x: Float, y: Float, z: Float, block: () -> Unit) {
        val old = pivot
        pivot = tx(x, y, z)
        block()
        pivot = old
    }

    // ---- triangles ----

    private fun ensure(extra: Int) {
        if (size + extra > data.size) data = data.copyOf(maxOf(data.size * 2, size + extra))
    }

    /** A triangle in local coordinates. [up] orients it when no pivot is set (default: facing +y). */
    fun tri(a: FloatArray, b: FloatArray, c: FloatArray, col: FloatArray, up: FloatArray? = null) {
        val pa = tx(a[0], a[1], a[2]); var pb = tx(b[0], b[1], b[2]); var pc = tx(c[0], c[1], c[2])
        val ux = pb[0] - pa[0]; val uy = pb[1] - pa[1]; val uz = pb[2] - pa[2]
        val vx = pc[0] - pa[0]; val vy = pc[1] - pa[1]; val vz = pc[2] - pa[2]
        var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-9f) return
        nx /= len; ny /= len; nz /= len
        val p = pivot
        val flip = if (up != null) {
            nx * up[0] + ny * up[1] + nz * up[2] < 0
        } else if (p != null) {
            val cx = (pa[0] + pb[0] + pc[0]) / 3 - p[0]
            val cy = (pa[1] + pb[1] + pc[1]) / 3 - p[1]
            val cz = (pa[2] + pb[2] + pc[2]) / 3 - p[2]
            nx * cx + ny * cy + nz * cz < 0
        } else {
            ny < 0
        }
        if (flip) {
            val t = pb; pb = pc; pc = t
            nx = -nx; ny = -ny; nz = -nz
        }
        ensure(3 * STRIDE)
        for (v in arrayOf(pa, pb, pc)) {
            data[size++] = v[0]; data[size++] = v[1]; data[size++] = v[2]
            data[size++] = nx; data[size++] = ny; data[size++] = nz
            data[size++] = col[0]; data[size++] = col[1]; data[size++] = col[2]; data[size++] = col[3]
        }
    }

    fun quad(a: FloatArray, b: FloatArray, c: FloatArray, d: FloatArray, col: FloatArray, up: FloatArray? = null) {
        tri(a, b, c, col, up)
        tri(a, c, d, col, up)
    }

    private fun v(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)

    // ---- shapes ----

    /** An axis-aligned box from (x0,y0,z0) to (x1,y1,z1). The top may have its own colour. */
    fun box(
        x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, z1: Float,
        side: Int, top: Int = side, mat: Float = Mat.SOLID, bottom: Boolean = false,
    ) {
        val s = rgb(side, mat)
        val t = rgb(top, mat)
        withPivot((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2) {
            quad(v(x0, y1, z0), v(x1, y1, z0), v(x1, y1, z1), v(x0, y1, z1), t)
            if (bottom) quad(v(x0, y0, z0), v(x1, y0, z0), v(x1, y0, z1), v(x0, y0, z1), s)
            quad(v(x0, y0, z1), v(x1, y0, z1), v(x1, y1, z1), v(x0, y1, z1), s)
            quad(v(x0, y0, z0), v(x1, y0, z0), v(x1, y1, z0), v(x0, y1, z0), s)
            quad(v(x1, y0, z0), v(x1, y0, z1), v(x1, y1, z1), v(x1, y1, z0), s)
            quad(v(x0, y0, z0), v(x0, y0, z1), v(x0, y1, z1), v(x0, y1, z0), s)
        }
    }

    /** A box centred on (cx, cz) standing on y0. */
    fun boxC(cx: Float, y0: Float, cz: Float, w: Float, h: Float, d: Float, side: Int, top: Int = side, mat: Float = Mat.SOLID) =
        box(cx - w / 2, y0, cz - d / 2, cx + w / 2, y0 + h, cz + d / 2, side, top, mat)

    /**
     * A gable roof whose ridge runs along x. Base rectangle x0..x1, z0..z1 at height y, ridge [h]
     * above. The triangular ends get [gable], usually the wall colour.
     */
    fun gableRoof(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, h: Float, roof: Int, gable: Int, overhang: Float = 0.08f) {
        val r = rgb(roof)
        val rd = rgb(shade(roof, -0.12f))
        val g = rgb(gable)
        val zc = (z0 + z1) / 2
        val ox0 = x0 - overhang; val ox1 = x1 + overhang
        val oz0 = z0 - overhang; val oz1 = z1 + overhang
        val eave = y - h * overhang / ((z1 - z0) / 2)
        withPivot((x0 + x1) / 2, y + h * 0.3f, zc) {
            quad(v(ox0, eave, oz1), v(ox1, eave, oz1), v(ox1, y + h, zc), v(ox0, y + h, zc), r)
            quad(v(ox0, eave, oz0), v(ox1, eave, oz0), v(ox1, y + h, zc), v(ox0, y + h, zc), rd)
            tri(v(x0, y, z0), v(x0, y, z1), v(x0, y + h, zc), g)
            tri(v(x1, y, z0), v(x1, y, z1), v(x1, y + h, zc), g)
            // Roof thickness at the eaves, so it does not read as paper.
            val th = 0.05f
            quad(v(ox0, eave, oz1), v(ox1, eave, oz1), v(ox1, eave - th, oz1), v(ox0, eave - th, oz1), rgb(shade(roof, -0.3f)))
            quad(v(ox0, eave, oz0), v(ox1, eave, oz0), v(ox1, eave - th, oz0), v(ox0, eave - th, oz0), rgb(shade(roof, -0.3f)))
        }
    }

    /** A hip roof: a ridge of length [ridge] along x (0 makes a pyramid). */
    fun hipRoof(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, h: Float, ridge: Float, roof: Int, overhang: Float = 0.08f) {
        val cx = (x0 + x1) / 2; val cz = (z0 + z1) / 2
        val a = v(x0 - overhang, y, z0 - overhang)
        val b = v(x1 + overhang, y, z0 - overhang)
        val c = v(x1 + overhang, y, z1 + overhang)
        val d = v(x0 - overhang, y, z1 + overhang)
        val r0 = v(cx - ridge / 2, y + h, cz)
        val r1 = v(cx + ridge / 2, y + h, cz)
        val col = rgb(roof)
        val dark = rgb(shade(roof, -0.14f))
        val under = rgb(shade(roof, -0.35f))
        withPivot(cx, y + h * 0.3f, cz) {
            quad(d, c, r1, r0, col)
            quad(a, b, r1, r0, dark)
            tri(b, c, r1, col)
            tri(a, d, r0, dark)
        }
        // Underside rim.
        val th = 0.05f
        withPivot(cx, y + 0.5f, cz) {
            quad(a, b, v(b[0], y - th, b[2]), v(a[0], y - th, a[2]), under)
            quad(b, c, v(c[0], y - th, c[2]), v(b[0], y - th, b[2]), under)
            quad(c, d, v(d[0], y - th, d[2]), v(c[0], y - th, c[2]), under)
            quad(d, a, v(a[0], y - th, a[2]), v(d[0], y - th, d[2]), under)
        }
    }

    fun cylinder(cx: Float, y0: Float, cz: Float, r: Float, h: Float, segs: Int, side: Int, top: Int = side, mat: Float = Mat.SOLID) {
        val s = rgb(side, mat); val t = rgb(top, mat)
        withPivot(cx, y0 + h / 2, cz) {
            for (k in 0 until segs) {
                val a0 = k * TAU / segs; val a1 = (k + 1) * TAU / segs
                val p0 = v(cx + cos(a0) * r, y0, cz + sin(a0) * r)
                val p1 = v(cx + cos(a1) * r, y0, cz + sin(a1) * r)
                quad(p0, p1, v(p1[0], y0 + h, p1[2]), v(p0[0], y0 + h, p0[2]), s)
                tri(v(cx, y0 + h, cz), v(p0[0], y0 + h, p0[2]), v(p1[0], y0 + h, p1[2]), t)
            }
        }
    }

    fun cone(cx: Float, y0: Float, cz: Float, r: Float, h: Float, segs: Int, color: Int, rot: Float = 0f, mat: Float = Mat.SOLID, underside: Int? = null) {
        withPivot(cx, y0 + h / 3, cz) {
            for (k in 0 until segs) {
                val a0 = rot + k * TAU / segs; val a1 = rot + (k + 1) * TAU / segs
                // Alternate faces a touch so the cone shows its facets.
                val col = rgb(if (k % 2 == 0) color else shade(color, -0.05f), mat)
                val p0 = v(cx + cos(a0) * r, y0, cz + sin(a0) * r)
                val p1 = v(cx + cos(a1) * r, y0, cz + sin(a1) * r)
                tri(p0, p1, v(cx, y0 + h, cz), col)
                if (underside != null) tri(p0, p1, v(cx, y0, cz), rgb(underside, mat))
            }
        }
    }

    /** An ellipsoid with [segs] around and [rings] from pole to pole. */
    fun sphere(cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, segs: Int, rings: Int, color: Int, mat: Float = Mat.SOLID, maxRing: Int = rings) {
        val col = rgb(color, mat)
        withPivot(cx, cy, cz) {
            for (ri in 0 until maxRing) {
                val t0 = ri * PI_F / rings; val t1 = (ri + 1) * PI_F / rings
                for (k in 0 until segs) {
                    val a0 = k * TAU / segs; val a1 = (k + 1) * TAU / segs
                    fun p(t: Float, a: Float) = v(cx + sin(t) * cos(a) * rx, cy + cos(t) * ry, cz + sin(t) * sin(a) * rz)
                    val c = if ((ri + k) % 2 == 0) col else rgb(shade(color, -0.04f), mat)
                    quad(p(t0, a0), p(t0, a1), p(t1, a1), p(t1, a0), c)
                }
            }
        }
    }

    /** A pointed crystal: a hexagonal bipyramid. */
    fun gem(cx: Float, y0: Float, cz: Float, r: Float, h: Float, color: Int, mat: Float = Mat.GLOW, segs: Int = 6) {
        val mid = y0 + h * 0.3f
        withPivot(cx, mid, cz) {
            for (k in 0 until segs) {
                val a0 = k * TAU / segs; val a1 = (k + 1) * TAU / segs
                val p0 = v(cx + cos(a0) * r, mid, cz + sin(a0) * r)
                val p1 = v(cx + cos(a1) * r, mid, cz + sin(a1) * r)
                val light = rgb(shade(color, if (k % 2 == 0) 0.25f else 0f), mat)
                val dark = rgb(shade(color, if (k % 2 == 0) -0.1f else -0.22f), mat)
                tri(p0, p1, v(cx, y0 + h, cz), light)
                tri(p0, p1, v(cx, y0, cz), dark)
            }
        }
    }

    /** A flat quad lying on the ground at height y, facing up. */
    fun flat(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, color: Int, mat: Float = Mat.SOLID) {
        quad(v(x0, y, z0), v(x1, y, z0), v(x1, y, z1), v(x0, y, z1), rgb(color, mat), UP)
    }

    /** A vertical wall between two ground points, facing [out]. */
    fun wall(x0: Float, z0: Float, x1: Float, z1: Float, yBottom: Float, yTop: Float, color: Int, out: FloatArray) {
        quad(v(x0, yBottom, z0), v(x1, yBottom, z1), v(x1, yTop, z1), v(x0, yTop, z0), rgb(color), out)
    }

    fun toArray() = data.copyOf(size)
}

val UP = floatArrayOf(0f, 1f, 0f)
const val PI_F = Math.PI.toFloat()
const val TAU = (2 * Math.PI).toFloat()

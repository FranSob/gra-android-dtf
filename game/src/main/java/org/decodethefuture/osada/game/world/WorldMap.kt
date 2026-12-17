package org.decodethefuture.osada.game.world

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

enum class Ground { VOID, GRASS, WATER, BRIDGE }

/** kind 0 = pine, 1 = round leafy tree. */
class Tree(val x: Float, val z: Float, val kind: Int, val scale: Float, val shade: Float, val rot: Float)

enum class PropKind { ROCK, BUSH, FLOWERS }

class Prop(val x: Float, val z: Float, val kind: PropKind, val scale: Float, val rot: Float, val variant: Int)

/** A cluster of crystals lying on the ground: walk up to it and it is yours. */
class CrystalSpot(val id: Int, val i: Int, val j: Int, val amount: Int) {
    val x get() = i - WorldMap.HALF + 0.5f
    val z get() = j - WorldMap.HALF + 0.5f
}

/**
 * The island: a square grid of N×N one-metre tiles centred on the origin. Tile (i, j) spans
 * x ∈ [i-HALF, i-HALF+1), z ∈ [j-HALF, j-HALF+1). The layout is generated from a fixed seed, so it
 * never has to be saved; only what the player changes (buildings, collected crystals) is.
 */
class WorldMap(seed: Int = 7) {
    companion object {
        const val N = 48
        const val HALF = N / 2
        fun tileOf(v: Float) = floor(v + HALF).toInt()
        fun center(i: Int) = i - HALF + 0.5f
    }

    val ground = Array(N * N) { Ground.VOID }
    /** Tiles a tree or rock stands on: nobody walks or builds there. */
    val blockedByNature = BooleanArray(N * N)
    val trees = ArrayList<Tree>()
    val props = ArrayList<Prop>()
    val crystals = ArrayList<CrystalSpot>()
    /** 1 where the island is uncovered at the start of a new game. */
    val startDiscovered = FloatArray(N * N)

    fun idx(i: Int, j: Int) = j * N + i
    fun inside(i: Int, j: Int) = i in 0 until N && j in 0 until N
    fun groundAt(i: Int, j: Int) = if (inside(i, j)) ground[idx(i, j)] else Ground.VOID

    private val noise = Noise(seed)

    fun islandRadius(angle: Float) =
        19.2f + 1.6f * sin(3 * angle + 1f) + 1.1f * sin(5 * angle + 2.3f) + 0.7f * sin(7 * angle + 0.4f)

    fun riverX(z: Float) = 10.2f + 2.0f * sin(z * 0.21f + 0.6f) + 0.7f * sin(z * 0.53f)

    fun startRadius(angle: Float) = 11.5f + 1.0f * sin(3 * angle + 0.7f) + 0.6f * sin(5 * angle)

    /** The row of the river that has a bridge over it. */
    val bridgeRow = tileOf(-3.5f)

    init {
        // Land and water.
        for (j in 0 until N) for (i in 0 until N) {
            val x = center(i)
            val z = center(j)
            val d = hypot(x, z)
            val a = atan2(z, x)
            if (d > islandRadius(a)) continue
            val river = abs(x - riverX(z)) < 1.15f
            ground[idx(i, j)] = when {
                river && j == bridgeRow -> Ground.BRIDGE
                river -> Ground.WATER
                else -> Ground.GRASS
            }
            if (d < startRadius(a)) startDiscovered[idx(i, j)] = 1f
        }

        // Forest: thick at the rim and in the north-west, a clearing in the middle for the settlement.
        for (j in 0 until N) for (i in 0 until N) {
            if (ground[idx(i, j)] != Ground.GRASS) continue
            val x = center(i)
            val z = center(j)
            val d = hypot(x, z)
            val a = atan2(z, x)
            val rim = islandRadius(a)
            val edge = smoothstep(rim - 11f, rim - 2.5f, d)
            val northWest = (-(x + z)) / 34f
            val f = noise.fbm(x * 0.14f + 3.1f, z * 0.14f - 1.7f)
            val nearRiver = abs(x - riverX(z)) < 2.2f
            val nearBridge = abs(z + 3.5f) < 1.6f && x > 4f
            val density = f * 0.95f + edge * 0.6f + northWest * 0.28f - 0.46f
            val clearing = d < 7.6f
            val r = noise.rand(i, j)
            val forest = !clearing && !nearBridge && density > 0.22f && !(nearRiver && density < 0.42f)
            val lone = !clearing && !nearBridge && !forest && d > 5.5f && r < 0.035f
            if (forest || lone) {
                blockedByNature[idx(i, j)] = true
                val count = if (lone) 1 else if (noise.rand(i, j, 5) < 0.55f) 2 else 1
                for (k in 0 until count) {
                    val jx = (noise.rand(i, j, 11 + k) - 0.5f) * (if (count == 1) 0.45f else 0.8f)
                    val jz = (noise.rand(i, j, 23 + k) - 0.5f) * (if (count == 1) 0.45f else 0.8f)
                    val kind = if (noise.rand(i, j, 37 + k) < 0.68f) 0 else 1
                    val s = 0.78f + noise.rand(i, j, 41 + k) * 0.45f
                    trees += Tree(x + jx, z + jz, kind, s, noise.rand(i, j, 53 + k), noise.rand(i, j, 61 + k) * 6.28f)
                }
                continue
            }
            // Small things in the grass.
            if (d > 4.5f && r > 0.965f) {
                blockedByNature[idx(i, j)] = true
                props += Prop(x, z, PropKind.ROCK, 0.7f + noise.rand(i, j, 3) * 0.5f, noise.rand(i, j, 4) * 6.28f, 0)
            } else if (d > 3.5f && r > 0.90f) {
                props += Prop(
                    x + (noise.rand(i, j, 6) - 0.5f) * 0.5f, z + (noise.rand(i, j, 7) - 0.5f) * 0.5f,
                    if (noise.rand(i, j, 8) < 0.55f) PropKind.BUSH else PropKind.FLOWERS,
                    0.8f + noise.rand(i, j, 9) * 0.4f, noise.rand(i, j, 10) * 6.28f, (noise.rand(i, j, 12) * 3).toInt(),
                )
            }
        }

        // Crystals: one close by to show how it works, the rest out in the clouds to be discovered.
        val wanted = listOf(
            Triple(0.35f, 8.5f, 2), Triple(1.4f, 15f, 3), Triple(2.6f, 15.5f, 3),
            Triple(3.7f, 16f, 4), Triple(4.8f, 15f, 3), Triple(5.7f, 14.5f, 4),
        )
        wanted.forEachIndexed { id, (angle, radius, amount) ->
            val cx = cos(angle) * radius
            val cz = sin(angle) * radius
            var best: Pair<Int, Int>? = null
            var bestD = Float.MAX_VALUE
            for (j in 0 until N) for (i in 0 until N) {
                if (ground[idx(i, j)] != Ground.GRASS) continue
                val dd = hypot(center(i) - cx, center(j) - cz)
                if (dd < bestD) { bestD = dd; best = i to j }
            }
            val (bi, bj) = best ?: return@forEachIndexed
            clearAround(bi, bj)
            crystals += CrystalSpot(id, bi, bj, amount)
        }
    }

    /** Makes a crystal spot reachable: no trees on it or next to it. */
    private fun clearAround(ci: Int, cj: Int) {
        for (j in cj - 1..cj + 1) for (i in ci - 1..ci + 1) {
            if (!inside(i, j)) continue
            blockedByNature[idx(i, j)] = false
        }
        trees.removeAll { abs(it.x - center(ci)) < 1.6f && abs(it.z - center(cj)) < 1.6f }
        props.removeAll { abs(it.x - center(ci)) < 1.6f && abs(it.z - center(cj)) < 1.6f }
    }

    /** Ground anyone could ever stand on, ignoring buildings and fog. */
    fun walkableGround(i: Int, j: Int): Boolean {
        if (!inside(i, j)) return false
        val g = ground[idx(i, j)]
        return (g == Ground.GRASS || g == Ground.BRIDGE) && !blockedByNature[idx(i, j)]
    }

    fun buildableGround(i: Int, j: Int): Boolean {
        if (!inside(i, j)) return false
        return ground[idx(i, j)] == Ground.GRASS && !blockedByNature[idx(i, j)] && crystals.none { it.i == i && it.j == j }
    }
}

fun smoothstep(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

const val TAU = (2 * PI).toFloat()

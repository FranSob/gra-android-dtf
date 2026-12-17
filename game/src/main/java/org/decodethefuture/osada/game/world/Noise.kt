package org.decodethefuture.osada.game.world

import kotlin.math.floor

/** Small deterministic value noise: the same seed always grows the same island. */
class Noise(private val seed: Int) {
    private fun hash(x: Int, y: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)

    fun value(x: Float, y: Float): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val tx = smooth(x - xi)
        val ty = smooth(y - yi)
        val a = hash(xi, yi)
        val b = hash(xi + 1, yi)
        val c = hash(xi, yi + 1)
        val d = hash(xi + 1, yi + 1)
        return (a + (b - a) * tx) + ((c + (d - c) * tx) - (a + (b - a) * tx)) * ty
    }

    fun fbm(x: Float, y: Float, octaves: Int = 4): Float {
        var sum = 0f
        var amp = 0.5f
        var f = 1f
        var norm = 0f
        repeat(octaves) {
            sum += value(x * f, y * f) * amp
            norm += amp
            amp *= 0.5f
            f *= 2.03f
        }
        return sum / norm
    }

    /** A random number in [0,1) for a tile, stable between runs. */
    fun rand(i: Int, j: Int, salt: Int = 0) = hash(i * 31 + salt * 977, j * 17 - salt * 131)
}

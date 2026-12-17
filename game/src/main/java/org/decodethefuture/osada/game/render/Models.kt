package org.decodethefuture.osada.game.render

import org.decodethefuture.osada.game.render.MeshBuilder.Companion.shade
import org.decodethefuture.osada.game.state.BuildingType
import org.decodethefuture.osada.game.world.Ground
import org.decodethefuture.osada.game.world.Noise
import org.decodethefuture.osada.game.world.PropKind
import org.decodethefuture.osada.game.world.WorldMap

/** Palette shared by the models, picked to sit next to the mockup. */
object Pal {
    const val GRASS = 0x74B347
    const val GRASS_DARK = 0x5E9A3A
    const val DIRT = 0x8A6440
    const val DIRT_DARK = 0x6A4A2F
    const val ROCK = 0x9AA0A8
    const val WATER = 0x3F8FD8
    const val PINE = 0x2C7A3C
    const val PINE_DARK = 0x1F6332
    const val LEAF = 0x47A040
    const val TRUNK = 0x6B4A2E
    const val CREAM = 0xF3ECDC
    const val CREAM_SHADE = 0xE4D9C2
    const val ROOF_BLUE = 0x6F70EC
    const val ROOF_GOLD = 0xF2B33C
    const val ROOF_RED = 0xD8493C
    const val ROOF_BROWN = 0x9A5330
    const val ROOF_GRAY = 0x7D838F
    const val WOOD = 0xB9773F
    const val WOOD_DARK = 0x8E5A2E
    const val STONE_WALL = 0xA3A8B2
    const val WINDOW = 0x3A4763
    const val DOOR = 0x75512F
    const val GEM = 0x55DDF2
    const val LAVENDER = 0x8E8CF5
    const val FOUNDATION = 0xB8B2A6
}

object Models {

    // ---------------------------------------------------------------- terrain

    fun terrain(w: WorldMap): MeshBuilder {
        val b = MeshBuilder()
        val noise = Noise(99)
        val waterY = -0.17f
        val N = WorldMap.N
        for (j in 0 until N) for (i in 0 until N) {
            val g = w.ground[w.idx(i, j)]
            if (g == Ground.VOID) continue
            val x0 = i - WorldMap.HALF.toFloat(); val z0 = j - WorldMap.HALF.toFloat()
            val x1 = x0 + 1; val z1 = z0 + 1
            if (g == Ground.GRASS) {
                // Gentle patches so the meadow is not a flat sheet of one green.
                val n = noise.fbm(x0 * 0.18f, z0 * 0.18f)
                val c = shade(Pal.GRASS, (n - 0.5f) * 0.16f)
                b.flat(x0, z0, x1, z1, 0f, c)
            } else {
                b.flat(x0, z0, x1, z1, waterY, Pal.WATER, Mat.WATER)
                // River bed walls where water meets land.
                fun bank(ni: Int, nj: Int, ax: Float, az: Float, bx: Float, bz: Float, out: FloatArray) {
                    val ng = w.groundAt(ni, nj)
                    if (ng == Ground.GRASS) {
                        b.wall(ax, az, bx, bz, waterY - 0.02f, 0f, Pal.DIRT, out)
                    }
                }
                bank(i - 1, j, x0, z0, x0, z1, floatArrayOf(1f, 0f, 0f))
                bank(i + 1, j, x1, z0, x1, z1, floatArrayOf(-1f, 0f, 0f))
                bank(i, j - 1, x0, z0, x1, z0, floatArrayOf(0f, 0f, 1f))
                bank(i, j + 1, x0, z1, x1, z1, floatArrayOf(0f, 0f, -1f))
            }
            // Cliffs where the island ends; mostly lost in the clouds but they give the edge a body.
            fun cliff(ni: Int, nj: Int, ax: Float, az: Float, bx: Float, bz: Float, out: FloatArray) {
                if (w.groundAt(ni, nj) != Ground.VOID) return
                val top = if (g == Ground.GRASS) 0f else waterY
                b.wall(ax, az, bx, bz, top - 0.35f, top, Pal.GRASS_DARK, out)
                b.wall(ax, az, bx, bz, -3.5f, top - 0.35f, Pal.DIRT_DARK, out)
            }
            cliff(i - 1, j, x0, z0, x0, z1, floatArrayOf(-1f, 0f, 0f))
            cliff(i + 1, j, x1, z0, x1, z1, floatArrayOf(1f, 0f, 0f))
            cliff(i, j - 1, x0, z0, x1, z0, floatArrayOf(0f, 0f, -1f))
            cliff(i, j + 1, x0, z1, x1, z1, floatArrayOf(0f, 0f, 1f))
        }
        return b
    }

    fun bridge(w: WorldMap): MeshBuilder {
        val b = MeshBuilder()
        val tiles = (0 until WorldMap.N).filter { w.ground[w.idx(it, w.bridgeRow)] == Ground.BRIDGE }
        if (tiles.isEmpty()) return b
        val x0 = tiles.first() - WorldMap.HALF - 0.35f
        val x1 = tiles.last() - WorldMap.HALF + 1.35f
        val z0 = w.bridgeRow - WorldMap.HALF.toFloat() + 0.12f
        val z1 = z0 + 0.76f
        var x = x0
        var k = 0
        while (x < x1) {
            val c = if (k % 2 == 0) Pal.WOOD else shade(Pal.WOOD, -0.08f)
            b.box(x, 0.0f, z0, minOf(x + 0.2f, x1), 0.07f, z1, shade(c, -0.15f), c)
            x += 0.22f; k++
        }
        for (zz in listOf(z0 + 0.02f, z1 - 0.08f)) {
            b.box(x0, 0.28f, zz, x1, 0.34f, zz + 0.06f, Pal.WOOD_DARK, Pal.WOOD)
            var px = x0
            while (px <= x1) {
                b.box(px, -0.2f, zz, px + 0.07f, 0.34f, zz + 0.06f, Pal.WOOD_DARK)
                px += 0.8f
            }
        }
        // Beams under the deck down into the water.
        b.box(x0, -0.25f, z0 + 0.1f, x1, 0.0f, z0 + 0.2f, Pal.WOOD_DARK)
        b.box(x0, -0.25f, z1 - 0.2f, x1, 0.0f, z1 - 0.1f, Pal.WOOD_DARK)
        return b
    }

    // ---------------------------------------------------------------- nature

    fun trees(w: WorldMap): MeshBuilder {
        val b = MeshBuilder()
        for (t in w.trees) {
            b.push()
            b.translate(t.x, 0f, t.z)
            b.rotateY(t.rot)
            b.scale(t.scale)
            if (t.kind == 0) pine(b, t.shade) else roundTree(b, t.shade)
            b.pop()
        }
        return b
    }

    fun pine(b: MeshBuilder, shadeVar: Float) {
        val base = shade(if (shadeVar > 0.5f) Pal.PINE else Pal.PINE_DARK, (shadeVar - 0.5f) * 0.18f)
        b.cylinder(0f, 0f, 0f, 0.07f, 0.35f, 5, Pal.TRUNK)
        b.cone(0f, 0.25f, 0f, 0.42f, 0.75f, 7, shade(base, -0.06f), underside = shade(base, -0.3f))
        b.cone(0f, 0.65f, 0f, 0.34f, 0.7f, 7, base, rot = 0.4f, underside = shade(base, -0.3f))
        b.cone(0f, 1.05f, 0f, 0.25f, 0.75f, 7, shade(base, 0.08f), rot = 0.8f, underside = shade(base, -0.3f))
    }

    fun roundTree(b: MeshBuilder, shadeVar: Float) {
        val c = shade(Pal.LEAF, (shadeVar - 0.5f) * 0.2f)
        b.cylinder(0f, 0f, 0f, 0.07f, 0.45f, 5, Pal.TRUNK)
        b.sphere(0f, 1.0f, 0f, 0.36f, 0.62f, 0.36f, 8, 6, c)
    }

    fun props(w: WorldMap): MeshBuilder {
        val b = MeshBuilder()
        for (p in w.props) {
            b.push()
            b.translate(p.x, 0f, p.z)
            b.rotateY(p.rot)
            b.scale(p.scale)
            when (p.kind) {
                PropKind.ROCK -> {
                    b.sphere(0f, 0.1f, 0f, 0.32f, 0.22f, 0.26f, 6, 4, Pal.ROCK)
                    b.sphere(0.25f, 0.05f, 0.12f, 0.16f, 0.13f, 0.15f, 5, 3, shade(Pal.ROCK, 0.08f))
                }
                PropKind.BUSH -> {
                    val c = shade(Pal.LEAF, -0.08f)
                    b.sphere(0f, 0.16f, 0f, 0.24f, 0.2f, 0.24f, 7, 5, c)
                    b.sphere(0.18f, 0.12f, 0.1f, 0.16f, 0.14f, 0.16f, 6, 4, shade(c, 0.07f))
                }
                PropKind.FLOWERS -> {
                    val colors = intArrayOf(0xF5D547, 0xF4F1F7, 0xE9789B)
                    val c = colors[p.variant % colors.size]
                    for (k in 0 until 5) {
                        val a = k * 1.3f
                        val r = 0.12f + (k % 3) * 0.07f
                        val fx = kotlin.math.cos(a) * r; val fz = kotlin.math.sin(a) * r
                        b.cylinder(fx, 0f, fz, 0.012f, 0.12f, 3, Pal.GRASS_DARK)
                        b.boxC(fx, 0.12f, fz, 0.06f, 0.04f, 0.06f, c, shade(c, 0.2f))
                    }
                }
            }
            b.pop()
        }
        return b
    }

    fun crystalCluster(): MeshBuilder {
        val b = MeshBuilder()
        b.sphere(0f, 0.02f, 0f, 0.3f, 0.12f, 0.26f, 6, 4, Pal.ROCK)
        b.gem(0f, 0.05f, 0f, 0.12f, 0.55f, Pal.GEM)
        b.push(); b.translate(0.14f, 0.02f, 0.06f); b.rotateZ(-0.35f); b.gem(0f, 0f, 0f, 0.08f, 0.36f, shade(Pal.GEM, 0.1f)); b.pop()
        b.push(); b.translate(-0.12f, 0.02f, -0.04f); b.rotateX(0.3f); b.rotateZ(0.4f); b.gem(0f, 0f, 0f, 0.07f, 0.3f, shade(Pal.GEM, -0.05f)); b.pop()
        return b
    }

    // ---------------------------------------------------------------- buildings

    /** A building centred on the origin, door facing +z, at [level]. */
    fun building(type: BuildingType, level: Int): MeshBuilder {
        val b = MeshBuilder()
        b.push()
        val grow = 1f + 0.08f * (level - 1)
        b.scale(grow)
        when (type) {
            BuildingType.TOWN_HALL -> townHall(b)
            BuildingType.HUT -> hut(b, level)
            BuildingType.SAWMILL -> sawmill(b)
            BuildingType.QUARRY -> quarry(b)
            BuildingType.TOWER -> tower(b, level)
            BuildingType.LIBRARY -> library(b)
            BuildingType.WORKSHOP -> workshop(b)
        }
        b.pop()
        if (level >= 2 && type != BuildingType.TOWER) pennant(b, -0.78f, 0.62f, if (level >= 3) Pal.ROOF_GOLD else Pal.LAVENDER)
        return b
    }

    private fun foundation(b: MeshBuilder, w: Float, d: Float) {
        b.boxC(0f, 0f, 0f, w + 0.1f, 0.07f, d + 0.1f, shade(Pal.FOUNDATION, -0.1f), Pal.FOUNDATION)
    }

    /** Windows on the front (+z) wall at the given x positions. */
    private fun frontWindows(b: MeshBuilder, z: Float, y: Float, xs: List<Float>, w: Float = 0.15f, h: Float = 0.2f) {
        for (x in xs) {
            b.box(x - w / 2 - 0.025f, y - 0.025f, z - 0.005f, x + w / 2 + 0.025f, y + h + 0.025f, z + 0.02f, Pal.CREAM_SHADE)
            b.box(x - w / 2, y, z, x + w / 2, y + h, z + 0.035f, Pal.WINDOW)
        }
    }

    /** Windows on the side (+x) wall at the given z positions. */
    private fun sideWindows(b: MeshBuilder, x: Float, y: Float, zs: List<Float>, w: Float = 0.15f, h: Float = 0.2f) {
        for (z in zs) {
            b.box(x - 0.005f, y - 0.025f, z - w / 2 - 0.025f, x + 0.02f, y + h + 0.025f, z + w / 2 + 0.025f, Pal.CREAM_SHADE)
            b.box(x, y, z - w / 2, x + 0.035f, y + h, z + w / 2, Pal.WINDOW)
        }
    }

    private fun door(b: MeshBuilder, z: Float, x: Float = 0f, w: Float = 0.22f, h: Float = 0.36f, color: Int = Pal.DOOR) {
        b.box(x - w / 2 - 0.03f, 0.06f, z - 0.005f, x + w / 2 + 0.03f, 0.06f + h + 0.03f, z + 0.02f, shade(color, -0.25f))
        b.box(x - w / 2, 0.06f, z, x + w / 2, 0.06f + h, z + 0.04f, color)
        // A step.
        b.box(x - w / 2 - 0.05f, 0f, z, x + w / 2 + 0.05f, 0.06f, z + 0.12f, Pal.FOUNDATION)
    }

    private fun gemSpire(b: MeshBuilder, x: Float, y: Float, z: Float, scale: Float = 1f) {
        b.cylinder(x, y, z, 0.022f * scale, 0.16f * scale, 4, 0xD9D3C4)
        b.gem(x, y + 0.12f * scale, z, 0.07f * scale, 0.26f * scale, Pal.GEM)
    }

    private fun townHall(b: MeshBuilder) {
        val w = 1.6f; val d = 1.15f; val h = 0.78f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, Pal.CREAM)
        // A darker band under the roof.
        b.box(-w / 2 - 0.01f, h - 0.08f, -d / 2 - 0.01f, w / 2 + 0.01f, h, d / 2 + 0.01f, Pal.CREAM_SHADE)
        b.hipRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.58f, 0.5f, Pal.ROOF_BLUE, 0.12f)
        gemSpire(b, 0f, h + 0.55f, 0f)
        door(b, d / 2, 0f, 0.24f, 0.4f)
        frontWindows(b, d / 2, 0.36f, listOf(-0.5f, 0.5f))
        sideWindows(b, w / 2, 0.36f, listOf(-0.25f, 0.25f))
        sideWindows(b, -w / 2 - 0.035f, 0.36f, listOf(-0.25f, 0.25f))
    }

    private fun hut(b: MeshBuilder, level: Int) {
        val w = 0.92f; val d = 0.82f; val h = 0.56f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, 0xEBD7AE)
        b.hipRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.48f, 0f, Pal.ROOF_GOLD, 0.1f)
        door(b, d / 2, -0.12f, 0.2f, 0.32f)
        frontWindows(b, d / 2, 0.3f, listOf(0.22f), 0.13f, 0.15f)
        sideWindows(b, w / 2, 0.3f, listOf(0f), 0.13f, 0.15f)
        if (level >= 2) {
            // A little garden fence.
            for (k in 0..6) b.boxC(-0.6f + k * 0.2f, 0f, d / 2 + 0.36f, 0.04f, 0.18f, 0.04f, Pal.WOOD)
            b.boxC(0f, 0.11f, d / 2 + 0.36f, 1.24f, 0.035f, 0.025f, Pal.WOOD)
        }
    }

    private fun sawmill(b: MeshBuilder) {
        val w = 1.2f; val d = 0.9f; val h = 0.56f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, Pal.WOOD)
        // Plank lines.
        for (k in 1..3) b.box(-w / 2 - 0.006f, 0.07f + k * 0.12f, -d / 2 - 0.006f, w / 2 + 0.006f, 0.08f + k * 0.12f, d / 2 + 0.006f, Pal.WOOD_DARK)
        b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.42f, Pal.ROOF_BROWN, Pal.WOOD)
        door(b, d / 2, -0.25f, 0.26f, 0.34f, Pal.WOOD_DARK)
        frontWindows(b, d / 2, 0.3f, listOf(0.28f), 0.15f, 0.15f)
        // A log pile by the wall.
        b.push()
        b.translate(w / 2 + 0.22f, 0f, 0.15f)
        for ((k, pos) in listOf(-0.13f to 0.075f, 0f to 0.075f, 0.13f to 0.075f, -0.065f to 0.2f, 0.065f to 0.2f, 0f to 0.32f).withIndex()) {
            b.push()
            b.translate(pos.first, pos.second, 0f)
            b.rotateX(PI_F / 2)
            b.cylinder(0f, -0.28f, 0f, 0.065f, 0.56f, 7, if (k % 2 == 0) 0xA8693A else 0x9A5E33, 0xE6BE85)
            b.pop()
        }
        b.pop()
    }

    private fun quarry(b: MeshBuilder) {
        val w = 1.35f; val d = 0.85f; val h = 0.42f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, Pal.STONE_WALL)
        // Stone courses.
        b.box(-w / 2 - 0.006f, 0.22f, -d / 2 - 0.006f, w / 2 + 0.006f, 0.235f, d / 2 + 0.006f, shade(Pal.STONE_WALL, -0.15f))
        b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.24f, Pal.ROOF_GRAY, Pal.STONE_WALL)
        door(b, d / 2, 0.3f, 0.3f, 0.3f, 0x5E636E)
        // Cut blocks waiting outside.
        b.boxC(-0.85f, 0f, 0.35f, 0.24f, 0.18f, 0.2f, 0xC6CAD2, 0xD5D9E0)
        b.boxC(-0.85f, 0.18f, 0.33f, 0.2f, 0.15f, 0.18f, 0xB9BEC7, 0xCED2D9)
        b.boxC(-0.82f, 0f, 0.0f, 0.2f, 0.16f, 0.22f, 0xBEC2CA, 0xD1D5DC)
        b.sphere(-0.5f, 0.06f, 0.6f, 0.14f, 0.1f, 0.12f, 5, 3, Pal.ROCK)
    }

    private fun tower(b: MeshBuilder, level: Int) {
        val w = 0.58f; val h = 1.55f + 0.3f * (level - 1)
        foundation(b, w + 0.08f, w + 0.08f)
        b.box(-w / 2, 0.07f, -w / 2, w / 2, h, w / 2, 0xF1EDE4)
        // A ledge at the top.
        b.box(-w / 2 - 0.04f, h - 0.1f, -w / 2 - 0.04f, w / 2 + 0.04f, h, w / 2 + 0.04f, Pal.CREAM_SHADE)
        b.hipRoof(-w / 2, -w / 2, w / 2, w / 2, h, 0.62f, 0f, Pal.ROOF_BLUE, 0.08f)
        gemSpire(b, 0f, h + 0.6f, 0f, 0.9f)
        door(b, w / 2, 0f, 0.18f, 0.3f)
        var y = 0.62f
        while (y < h - 0.3f) {
            frontWindows(b, w / 2, y, listOf(0f), 0.1f, 0.15f)
            sideWindows(b, w / 2, y + 0.1f, listOf(0f), 0.1f, 0.15f)
            y += 0.42f
        }
        if (level >= 2) pennantPole(b, 0f, h + 0.95f, if (level >= 3) Pal.ROOF_GOLD else Pal.LAVENDER)
    }

    private fun library(b: MeshBuilder) {
        val w = 1.45f; val d = 1.0f; val h = 0.68f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, 0xE6E7EE)
        b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.44f, Pal.ROOF_GRAY, 0xE6E7EE)
        // Columns at the front.
        for (x in listOf(-0.55f, -0.3f, 0.3f, 0.55f)) b.cylinder(x, 0.07f, d / 2 + 0.08f, 0.045f, h - 0.07f, 6, 0xF6F6FA)
        b.box(-0.68f, h - 0.06f, d / 2 - 0.02f, 0.68f, h, d / 2 + 0.16f, 0xD5D6DE)
        door(b, d / 2, 0f, 0.24f, 0.38f, 0x6A5FD8)
        sideWindows(b, w / 2, 0.34f, listOf(-0.22f, 0.22f), 0.13f, 0.22f)
        sideWindows(b, -w / 2 - 0.035f, 0.34f, listOf(-0.22f, 0.22f), 0.13f, 0.22f)
        // A round window in the gable, like a reading lamp.
        b.push(); b.translate(w / 2 - 0.02f, h + 0.18f, 0f); b.rotateZ(-PI_F / 2)
        b.cylinder(0f, 0f, 0f, 0.08f, 0.03f, 8, Pal.GEM, Pal.GEM, Mat.GLOW)
        b.pop()
    }

    private fun workshop(b: MeshBuilder) {
        val w = 1.25f; val d = 0.9f; val h = 0.58f
        foundation(b, w, d)
        b.box(-w / 2, 0.07f, -d / 2, w / 2, h, d / 2, 0xEFE2CA)
        b.gableRoof(-w / 2, -d / 2, w / 2, d / 2, h, 0.42f, Pal.ROOF_RED, 0xEFE2CA)
        // Chimney through the roof.
        b.box(0.22f, h + 0.05f, -0.22f, 0.38f, h + 0.66f, -0.06f, 0xA6452F, 0x6E2D20)
        b.box(0.2f, h + 0.62f, -0.24f, 0.4f, h + 0.7f, -0.04f, 0x8E3B28)
        door(b, d / 2, -0.22f, 0.3f, 0.36f)
        frontWindows(b, d / 2, 0.3f, listOf(0.3f), 0.17f, 0.17f)
        sideWindows(b, w / 2, 0.3f, listOf(0f), 0.15f, 0.17f)
        // An anvil.
        b.boxC(0.75f, 0f, 0.3f, 0.12f, 0.12f, 0.12f, 0x5A5F6A)
        b.boxC(0.75f, 0.12f, 0.3f, 0.22f, 0.07f, 0.12f, 0x6E7480)
    }

    private fun pennant(b: MeshBuilder, x: Float, z: Float, color: Int) {
        b.cylinder(x, 0f, z, 0.02f, 1.0f, 4, 0xD9D3C4)
        pennantFlag(b, x, 1.0f, z, color)
    }

    private fun pennantPole(b: MeshBuilder, x: Float, y: Float, color: Int) {
        b.cylinder(x, y - 0.3f, 0f, 0.015f, 0.35f, 4, 0xD9D3C4)
        pennantFlag(b, x, y + 0.05f, 0f, color)
    }

    private fun pennantFlag(b: MeshBuilder, x: Float, top: Float, z: Float, color: Int) {
        val c = MeshBuilder.rgb(color)
        val a = floatArrayOf(x, top, z); val bb = floatArrayOf(x, top - 0.18f, z); val t = floatArrayOf(x + 0.3f, top - 0.09f, z)
        b.tri(a, bb, t, c, floatArrayOf(0f, 0f, 1f))
        b.tri(a, bb, t, c, floatArrayOf(0f, 0f, -1f))
    }

    // ---------------------------------------------------------------- footprint marker

    fun footprint(): MeshBuilder {
        val b = MeshBuilder()
        // A 2×2 frame with a soft fill; tinted green or red by the shader.
        b.flat(-1f, -1f, 1f, 1f, 0.025f, 0xFFFFFF)
        return b
    }

    // ---------------------------------------------------------------- the player

    class Character(val body: MeshBuilder, val legL: MeshBuilder, val legR: MeshBuilder, val armL: MeshBuilder, val armR: MeshBuilder)

    const val HIP_Y = 0.3f
    const val SHOULDER_Y = 0.56f

    fun character(): Character {
        val skin = 0xF1C29A
        val hair = 0x5B3620
        val shirt = Pal.LAVENDER
        val pants = 0x2F3B5E
        val shoes = 0x2A2B33

        val body = MeshBuilder()
        // Torso with a belt and backpack straps.
        body.box(-0.17f, 0.27f, -0.1f, 0.17f, 0.6f, 0.1f, shirt, shade(shirt, 0.08f))
        body.box(-0.175f, 0.27f, -0.105f, 0.175f, 0.31f, 0.105f, pants)
        body.box(-0.13f, 0.32f, 0.1f, -0.09f, 0.6f, 0.115f, 0xE8E6F2)
        body.box(0.09f, 0.32f, 0.1f, 0.13f, 0.6f, 0.115f, 0xE8E6F2)
        body.box(-0.14f, 0.34f, -0.2f, 0.14f, 0.58f, -0.1f, 0x5E5CC9, 0x6F6DDB)
        // Neck and head.
        body.cylinder(0f, 0.58f, 0f, 0.06f, 0.06f, 6, skin)
        body.sphere(0f, 0.81f, 0f, 0.215f, 0.205f, 0.2f, 12, 8, skin)
        // Hair: a cap tilted back, plus a fringe.
        body.push()
        body.translate(0f, 0.83f, -0.015f)
        body.rotateX(-0.42f)
        body.sphere(0f, 0f, 0f, 0.232f, 0.225f, 0.225f, 12, 8, hair, maxRing = 4)
        body.pop()
        body.box(-0.17f, 0.9f, 0.13f, 0.17f, 0.97f, 0.19f, hair)
        // Eyes and ears.
        body.box(-0.1f, 0.79f, 0.185f, -0.055f, 0.85f, 0.222f, 0x2A2A33)
        body.box(0.055f, 0.79f, 0.185f, 0.1f, 0.85f, 0.222f, 0x2A2A33)
        body.box(-0.06f, 0.72f, 0.18f, 0.06f, 0.735f, 0.212f, 0xC98A6E)
        body.sphere(-0.215f, 0.8f, 0f, 0.035f, 0.05f, 0.04f, 5, 3, shade(skin, -0.05f))
        body.sphere(0.215f, 0.8f, 0f, 0.035f, 0.05f, 0.04f, 5, 3, shade(skin, -0.05f))

        fun leg(x: Float) = MeshBuilder().apply {
            box(x - 0.065f, 0.06f, -0.065f, x + 0.065f, HIP_Y, 0.065f, pants)
            box(x - 0.07f, 0f, -0.07f, x + 0.07f, 0.07f, 0.1f, shoes)
        }

        fun arm(x: Float) = MeshBuilder().apply {
            box(x - 0.05f, 0.36f, -0.055f, x + 0.05f, SHOULDER_Y + 0.03f, 0.055f, shirt)
            box(x - 0.045f, 0.29f, -0.045f, x + 0.045f, 0.36f, 0.045f, skin)
        }

        return Character(body, leg(-0.085f), leg(0.085f), arm(-0.22f), arm(0.22f))
    }
}

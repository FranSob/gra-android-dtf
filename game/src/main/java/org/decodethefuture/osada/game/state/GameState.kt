package org.decodethefuture.osada.game.state

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import org.decodethefuture.osada.game.world.WorldMap
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The settlement's economy, on the main thread: what the player owns, what stands where, and the
 * slow trickle of production. Compose reads it directly; the renderer gets copies pushed to it.
 */
class GameState(private val prefs: SharedPreferences?, val world: WorldMap) {
    var points by mutableIntStateOf(18)
    var wood by mutableIntStateOf(12)
    var stone by mutableIntStateOf(7)
    var crystal by mutableIntStateOf(3)

    /** Progress towards the next movement point, 0..1. */
    var pointProgress by mutableFloatStateOf(0.62f)

    val buildings = mutableStateListOf<Placed>()
    val collected = mutableStateListOf<Int>()

    var playerX = 0.5f
    var playerZ = 1.5f

    // Fractions of a resource produced but not yet whole.
    private var woodAcc = 0.0
    private var stoneAcc = 0.0
    private var crystalAcc = 0.0

    init {
        if (!load()) newGame()
    }

    private fun newGame() {
        buildings.clear()
        buildings += Placed(BuildingType.TOWN_HALL, WorldMap.HALF - 3, WorldMap.HALF - 4, 1)
        buildings += Placed(BuildingType.HUT, WorldMap.HALF + 2, WorldMap.HALF - 2, 1)
        collected.clear()
        points = 18; wood = 12; stone = 7; crystal = 3
        pointProgress = 0.62f
        playerX = 0.5f; playerZ = 1.5f
    }

    fun level(type: BuildingType) = buildings.firstOrNull { it.type == type }?.level ?: 0

    /** The price of the next step for [type], or null once it is at its top level. */
    fun nextCost(type: BuildingType): Cost? {
        val lvl = level(type)
        return if (lvl < type.maxLevel) type.costs[lvl] else null
    }

    fun missing(cost: Cost): List<Pair<Resource, Int>> = buildList {
        if (points < cost.points) add(Resource.POINTS to cost.points - points)
        if (wood < cost.wood) add(Resource.WOOD to cost.wood - wood)
        if (stone < cost.stone) add(Resource.STONE to cost.stone - stone)
        if (crystal < cost.crystal) add(Resource.CRYSTAL to cost.crystal - crystal)
    }

    fun canAfford(cost: Cost) = missing(cost).isEmpty()

    private fun pay(cost: Cost) {
        points -= cost.points; wood -= cost.wood; stone -= cost.stone; crystal -= cost.crystal
    }

    fun occupiedBy(i: Int, j: Int) = buildings.firstOrNull { it.covers(i, j) }

    /** Whether a [type] could stand with its corner tile at (i, j) on the given fog mask. */
    fun canPlace(type: BuildingType, i: Int, j: Int, discovered: FloatArray): Boolean {
        for (tj in j until j + type.size) for (ti in i until i + type.size) {
            if (!world.buildableGround(ti, tj)) return false
            if (discovered[world.idx(ti, tj)] < 0.5f) return false
            if (occupiedBy(ti, tj) != null) return false
        }
        // Not on top of the player.
        val cx = i - WorldMap.HALF + type.size / 2f
        val cz = j - WorldMap.HALF + type.size / 2f
        if (kotlin.math.abs(playerX - cx) < type.size / 2f + 0.3f && kotlin.math.abs(playerZ - cz) < type.size / 2f + 0.3f) return false
        return true
    }

    fun build(type: BuildingType, i: Int, j: Int): Boolean {
        val cost = nextCost(type) ?: return false
        if (level(type) != 0 || !canAfford(cost)) return false
        pay(cost)
        buildings += Placed(type, i, j, 1)
        save()
        return true
    }

    fun upgrade(type: BuildingType): Boolean {
        val cost = nextCost(type) ?: return false
        val idx = buildings.indexOfFirst { it.type == type }
        if (idx < 0 || !canAfford(cost)) return false
        pay(cost)
        buildings[idx] = buildings[idx].copy(level = buildings[idx].level + 1)
        save()
        return true
    }

    fun collectCrystal(id: Int): Int {
        if (id in collected) return 0
        val spot = world.crystals.firstOrNull { it.id == id } ?: return 0
        collected += id
        crystal += spot.amount
        save()
        return spot.amount
    }

    /** The fog mask that follows from the start area and the towers standing now. */
    fun discoveredMask(): FloatArray {
        val m = world.startDiscovered.copyOf()
        for (b in buildings) if (b.type == BuildingType.TOWER) reveal(m, b.centerX, b.centerZ, towerRadius(b.level))
        return m
    }

    fun reveal(mask: FloatArray, cx: Float, cz: Float, r: Float) {
        for (j in 0 until WorldMap.N) for (i in 0 until WorldMap.N) {
            if (world.ground[world.idx(i, j)] == org.decodethefuture.osada.game.world.Ground.VOID) continue
            if (hypot(WorldMap.center(i) - cx, WorldMap.center(j) - cz) < r) mask[world.idx(i, j)] = 1f
        }
    }

    // ---- production ----

    private val boost get() = 1.0 + 0.2 * level(BuildingType.WORKSHOP)
    val woodPerMinute get() = (0.6 + 2.0 * level(BuildingType.SAWMILL)) * boost
    val stonePerMinute get() = (0.4 + 1.5 * level(BuildingType.QUARRY)) * boost
    val crystalPerMinute get() = 0.4 * level(BuildingType.LIBRARY) * boost
    val pointsPerMinute get() = 1.0 + 0.35 * max(0, level(BuildingType.HUT) - 1)

    /** Advances production by [seconds]; returns what came in, for the little "+1" pops. */
    fun tick(seconds: Double): Gain {
        val m = seconds / 60.0
        woodAcc += woodPerMinute * m
        stoneAcc += stonePerMinute * m
        crystalAcc += crystalPerMinute * m
        val pAcc = pointProgress + pointsPerMinute * m
        val gW = woodAcc.toInt(); woodAcc -= gW
        val gS = stoneAcc.toInt(); stoneAcc -= gS
        val gC = crystalAcc.toInt(); crystalAcc -= gC
        val gP = pAcc.toInt()
        pointProgress = (pAcc - gP).toFloat()
        wood += gW; stone += gS; crystal += gC; points += gP
        return Gain(gP, gW, gS, gC)
    }

    data class Gain(val points: Int, val wood: Int, val stone: Int, val crystal: Int) {
        val any get() = points + wood + stone + crystal > 0
    }

    /** A testing shortcut: a long press on the avatar. */
    fun cheat() {
        points += 20; wood += 30; stone += 30; crystal += 10
        save()
    }

    fun reset() {
        newGame()
        save()
    }

    // ---- saving ----

    fun save() {
        prefs ?: return
        val o = JSONObject()
        o.put("v", 1)
        o.put("points", points); o.put("wood", wood); o.put("stone", stone); o.put("crystal", crystal)
        o.put("pp", pointProgress.toDouble())
        o.put("wa", woodAcc); o.put("sa", stoneAcc); o.put("ca", crystalAcc)
        o.put("px", playerX.toDouble()); o.put("pz", playerZ.toDouble())
        o.put("t", System.currentTimeMillis())
        o.put("b", JSONArray().apply {
            buildings.forEach { put(JSONObject().put("t", it.type.name).put("i", it.i).put("j", it.j).put("l", it.level)) }
        })
        o.put("c", JSONArray().apply { collected.forEach { put(it) } })
        prefs.edit().putString("save", o.toString()).apply()
    }

    private fun load(): Boolean {
        val s = prefs?.getString("save", null) ?: return false
        return try {
            val o = JSONObject(s)
            points = o.getInt("points"); wood = o.getInt("wood"); stone = o.getInt("stone"); crystal = o.getInt("crystal")
            pointProgress = o.optDouble("pp", 0.0).toFloat()
            woodAcc = o.optDouble("wa", 0.0); stoneAcc = o.optDouble("sa", 0.0); crystalAcc = o.optDouble("ca", 0.0)
            playerX = o.optDouble("px", 0.5).toFloat(); playerZ = o.optDouble("pz", 1.5).toFloat()
            buildings.clear()
            val b = o.getJSONArray("b")
            for (k in 0 until b.length()) {
                val e = b.getJSONObject(k)
                val type = runCatching { BuildingType.valueOf(e.getString("t")) }.getOrNull() ?: continue
                buildings += Placed(type, e.getInt("i"), e.getInt("j"), min(e.getInt("l"), type.maxLevel))
            }
            collected.clear()
            val c = o.getJSONArray("c")
            for (k in 0 until c.length()) collected += c.getInt(k)
            // What the settlement made while the game was closed, up to eight hours of it.
            val away = (System.currentTimeMillis() - o.optLong("t", System.currentTimeMillis())) / 1000.0
            if (away > 1) tick(min(away, 8 * 3600.0))
            true
        } catch (e: Exception) {
            false
        }
    }
}

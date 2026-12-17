package org.decodethefuture.osada.game

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.decodethefuture.osada.game.render.GameRenderer
import org.decodethefuture.osada.game.render.GameView
import org.decodethefuture.osada.game.state.BuildingType
import org.decodethefuture.osada.game.state.GameState
import org.decodethefuture.osada.game.state.Placed
import org.decodethefuture.osada.game.state.towerRadius
import org.decodethefuture.osada.game.world.WorldMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

enum class ToastKind { INFO, GOOD, WARN }

data class Toast(val id: Int, val text: String, val kind: ToastKind)

/** Ties the economy (main thread) to the renderer (GL thread) and holds the UI's transient state. */
class GameController(context: Context) {
    val world = WorldMap()
    val state = GameState(context.getSharedPreferences("osada", Context.MODE_PRIVATE), world)

    var thumbs by mutableStateOf<Map<BuildingType, ImageBitmap>>(emptyMap())
        private set
    var placing by mutableStateOf<BuildingType?>(null)
        private set
    var placeI by mutableIntStateOf(0)
        private set
    var placeJ by mutableIntStateOf(0)
        private set
    var placeValid by mutableStateOf(false)
        private set
    var selected by mutableStateOf<Placed?>(null)
    var toast by mutableStateOf<Toast?>(null)
        private set
    private var toastSeq = 0

    private var mask = state.discoveredMask()

    private val listener = object : GameRenderer.Listener {
        override fun onGroundTapped(x: Float, z: Float) = groundTapped(x, z)
        override fun onCrystalReached(id: Int) {
            val got = state.collectCrystal(id)
            pushCollected()
            if (got > 0) toast("Znalazłeś kryształy! +$got", ToastKind.GOOD)
        }
        override fun onPlayerMoved(x: Float, z: Float) {
            state.playerX = x; state.playerZ = z
            placing?.let { revalidate() }
        }
        override fun onThumbnails(thumbs: Map<BuildingType, Bitmap>) {
            this@GameController.thumbs = thumbs.mapValues { it.value.asImageBitmap() }
        }
    }

    val renderer = GameRenderer(world, state.playerX, state.playerZ, listener)
    private var view: GameView? = null

    fun createView(context: Context): GameView {
        val v = GameView(context, renderer)
        view = v
        val list = state.buildings.toList()
        val m = mask.copyOf()
        val got = state.collected.toSet()
        v.queueEvent {
            renderer.applyBuildings(list, animate = false)
            renderer.applyMask(m, null)
            renderer.applyCollected(got)
        }
        return v
    }

    private fun gl(block: () -> Unit) { view?.queueEvent(block) }

    private fun pushBuildings(animate: Boolean) {
        val list = state.buildings.toList()
        gl { renderer.applyBuildings(list, animate) }
    }

    private fun pushCollected() {
        val got = state.collected.toSet()
        gl { renderer.applyCollected(got) }
    }

    private fun pushGhost() {
        val t = placing
        val i = placeI; val j = placeJ; val ok = placeValid
        val radius = if (t == BuildingType.TOWER) towerRadius(1) else 0f
        gl { renderer.applyGhost(t, 1, i, j, ok, radius) }
    }

    fun toast(text: String, kind: ToastKind = ToastKind.INFO) {
        toast = Toast(++toastSeq, text, kind)
    }

    fun clearToast(id: Int) {
        if (toast?.id == id) toast = null
    }

    // ---------------------------------------------------------------- placing

    fun startPlacing(type: BuildingType) {
        selected = null
        placing = type
        // The nearest free spot to the player, a step or two away.
        var best: Pair<Int, Int>? = null
        var bestD = Float.MAX_VALUE
        val pi = WorldMap.tileOf(state.playerX)
        val pj = WorldMap.tileOf(state.playerZ)
        for (j in pj - 9..pj + 9) for (i in pi - 9..pi + 9) {
            if (!state.canPlace(type, i, j, mask)) continue
            val cx = i - WorldMap.HALF + 1f
            val cz = j - WorldMap.HALF + 1f
            val d = hypot(cx - state.playerX, cz - state.playerZ)
            val score = abs(d - 2.6f)
            if (score < bestD) { bestD = score; best = i to j }
        }
        val (i, j) = best ?: (pi to pj)
        placeI = i; placeJ = j
        revalidate()
        if (!placeValid) toast("Dotknij wolnego miejsca na mapie", ToastKind.WARN)
    }

    private fun revalidate() {
        val t = placing ?: return
        placeValid = state.canPlace(t, placeI, placeJ, mask)
        pushGhost()
    }

    private fun groundTapped(x: Float, z: Float) {
        val t = placing
        if (t != null) {
            // Centre the 2×2 footprint on the tapped point.
            placeI = floor(x + WorldMap.HALF - t.size / 2f + 0.5f).toInt()
            placeJ = floor(z + WorldMap.HALF - t.size / 2f + 0.5f).toInt()
            revalidate()
            return
        }
        val b = state.occupiedBy(WorldMap.tileOf(x), WorldMap.tileOf(z))
        selected = if (b != null && b != selected) b else null
    }

    /** A tap on the map, as fractions of the view. */
    fun tap(fx: Float, fy: Float) {
        gl { renderer.applyTap(fx, fy) }
    }

    fun cancelPlacing() {
        placing = null
        placeValid = false
        pushGhost()
    }

    fun confirmPlacing() {
        val t = placing ?: return
        if (!state.canPlace(t, placeI, placeJ, mask)) {
            toast("Tu nie da się postawić", ToastKind.WARN)
            return
        }
        if (!state.build(t, placeI, placeJ)) {
            toast(missingText(t) ?: "Nie stać cię na to", ToastKind.WARN)
            return
        }
        placing = null
        placeValid = false
        pushGhost()
        pushBuildings(animate = true)
        if (t == BuildingType.TOWER) revealFromTower()
        toast("Postawiono: ${t.title}", ToastKind.GOOD)
    }

    fun upgrade(type: BuildingType) {
        if (!state.upgrade(type)) {
            toast(missingText(type) ?: "Nie da się ulepszyć", ToastKind.WARN)
            return
        }
        pushBuildings(animate = true)
        if (type == BuildingType.TOWER) revealFromTower()
        selected = state.buildings.firstOrNull { it.type == type }?.takeIf { selected != null }
        toast("${type.title}: poziom ${state.level(type)}", ToastKind.GOOD)
    }

    private fun revealFromTower() {
        val tower = state.buildings.firstOrNull { it.type == BuildingType.TOWER } ?: return
        val newMask = state.discoveredMask()
        mask = newMask
        val m = newMask.copyOf()
        val from = Triple(tower.centerX, tower.centerZ, towerRadius(tower.level))
        gl { renderer.applyMask(m, from) }
    }

    fun missingText(type: BuildingType): String? {
        val cost = state.nextCost(type) ?: return null
        val miss = state.missing(cost)
        if (miss.isEmpty()) return null
        return "Brakuje: " + miss.joinToString(", ") { (r, n) -> "${r.label} $n" }
    }

    fun cheat() {
        state.cheat()
        toast("Tryb testowy: +20 pkt, +30 drewna, +30 kamienia, +10 kryształów", ToastKind.INFO)
    }

    fun resetGame() {
        state.reset()
        placing = null
        selected = null
        mask = state.discoveredMask()
        val list = state.buildings.toList()
        val m = mask.copyOf()
        gl {
            renderer.applyGhost(null, 1, 0, 0, false, 0f)
            renderer.applyBuildings(list, animate = false)
            renderer.applyMask(m, null)
            renderer.applyCollected(emptySet())
            renderer.resetPlayer(0.5f, 1.5f)
        }
        toast("Nowa gra", ToastKind.INFO)
    }

    fun onPause() {
        view?.onPause()
        state.save()
    }

    fun onResume() {
        view?.onResume()
    }
}

package org.decodethefuture.osada.game.render

import android.graphics.Bitmap
import android.opengl.GLES30.*
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import org.decodethefuture.osada.game.state.BuildingType
import org.decodethefuture.osada.game.state.Placed
import org.decodethefuture.osada.game.world.WorldMap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws the island and runs everything that moves every frame: the walk, the camera, the clouds
 * rolling back. The economy lives in GameState on the main thread; it pushes copies here through
 * the apply* methods (always called on the GL thread via queueEvent), and hears back through
 * [Listener] on the main thread.
 */
class GameRenderer(
    private val world: WorldMap,
    startX: Float,
    startZ: Float,
    private val listener: Listener,
) : GLSurfaceView.Renderer {

    interface Listener {
        fun onGroundTapped(x: Float, z: Float)
        fun onCrystalReached(id: Int)
        fun onPlayerMoved(x: Float, z: Float)
        fun onThumbnails(thumbs: Map<BuildingType, Bitmap>)
    }

    private val main = Handler(Looper.getMainLooper())

    // ---- input, written from the UI thread ----
    @Volatile var moveX = 0f
    @Volatile var moveY = 0f
    @Volatile var camX = 0f
    @Volatile var camY = 0f

    // ---- GL resources ----
    private lateinit var world3d: Program
    private lateinit var depth: Program
    private lateinit var clouds: Program
    private lateinit var terrain: Mesh
    private lateinit var trees: Mesh
    private lateinit var props: Mesh
    private lateinit var bridge: Mesh
    private lateinit var crystalMesh: Mesh
    private lateinit var footprint: Mesh
    private lateinit var cloudQuad: Mesh
    private lateinit var hero: Array<Mesh>
    private val buildingMeshes = HashMap<Pair<BuildingType, Int>, Mesh>()

    private var shadowFbo = 0
    private var shadowTex = 0
    private var maskTex = 0
    private val shadowSize = 2048

    // ---- state on the GL thread ----
    private var buildings: List<Placed> = emptyList()
    private val occupied = BooleanArray(WorldMap.N * WorldMap.N)
    private val spawnTime = HashMap<BuildingType, Float>()
    private var collected: Set<Int> = emptySet()
    private val pickedAt = HashMap<Int, Float>()
    private val reported = HashSet<Int>()

    private val mask = FloatArray(WorldMap.N * WorldMap.N)
    private val maskTarget = FloatArray(WorldMap.N * WorldMap.N)
    private var maskDirty = true
    private val maskBytes = ByteBuffer.allocateDirect(WorldMap.N * WorldMap.N)

    private class Reveal(val x: Float, val z: Float, val r: Float, val start: Float)
    private val reveals = ArrayList<Reveal>()

    private var ghostType: BuildingType? = null
    private var ghostLevel = 1
    private var ghostI = 0
    private var ghostJ = 0
    private var ghostValid = false
    private var previewX = 0f
    private var previewZ = 0f
    private var previewR = 0f

    private var px = startX
    private var pz = startZ
    private var facing = 0.6f
    private var walk = 0f
    private var walkAmount = 0f
    private var lastReport = 0f

    private var yaw = 0.785f
    private val pitch = 0.62f
    /** Half the visible width, in tiles: the camera is orthographic, for the isometric look. */
    private var zoom = 8.5f
    private var tx = startX
    private var tz = startZ
    @Volatile private var pendingYaw = 0f
    @Volatile private var pendingZoom = 1f

    private var time = 0f
    private var frames = 0
    private var fpsMark = 0f
    private var lastNanos = 0L
    private var width = 1
    private var height = 1

    private val view = FloatArray(16)
    private val proj = FloatArray(16)
    private val vp = FloatArray(16)
    private val invVp = FloatArray(16)
    private val lightView = FloatArray(16)
    private val lightProj = FloatArray(16)
    private val lightVp = FloatArray(16)
    private val model = FloatArray(16)
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }

    private val sun = normalize(0.34f, 0.66f, 0.68f)

    // ================================================================ setup

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // A fresh context: everything from a lost one is gone.
        buildingMeshes.clear()
        world3d = Program(Shaders.WORLD_VS, Shaders.WORLD_FS)
        depth = Program(Shaders.DEPTH_VS, Shaders.DEPTH_FS)
        clouds = Program(Shaders.CLOUD_VS, Shaders.CLOUD_FS)

        terrain = Mesh(Models.terrain(world))
        trees = Mesh(Models.trees(world))
        props = Mesh(Models.props(world))
        bridge = Mesh(Models.bridge(world))
        crystalMesh = Mesh(Models.crystalCluster())
        footprint = Mesh(Models.footprint())
        cloudQuad = Mesh(MeshBuilder().apply { flat(-90f, -90f, 90f, 90f, 0f, 0xFFFFFF) })
        val c = Models.character()
        hero = arrayOf(Mesh(c.body), Mesh(c.legL), Mesh(c.legR), Mesh(c.armL), Mesh(c.armR))

        // Shadow map.
        val ids = IntArray(1)
        glGenTextures(1, ids, 0); shadowTex = ids[0]
        glBindTexture(GL_TEXTURE_2D, shadowTex)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, shadowSize, shadowSize, 0, GL_DEPTH_COMPONENT, GL_UNSIGNED_INT, null)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE, GL_COMPARE_REF_TO_TEXTURE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_FUNC, GL_LEQUAL)
        glGenFramebuffers(1, ids, 0); shadowFbo = ids[0]
        glBindFramebuffer(GL_FRAMEBUFFER, shadowFbo)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, shadowTex, 0)
        glDrawBuffers(1, intArrayOf(GL_NONE), 0)
        glReadBuffer(GL_NONE)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)

        // Fog-of-war mask: one byte per tile, smoothed by linear filtering.
        glGenTextures(1, ids, 0); maskTex = ids[0]
        glBindTexture(GL_TEXTURE_2D, maskTex)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        maskDirty = true

        renderThumbnails()
        lastNanos = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = max(1, w); height = max(1, h)
        glViewport(0, 0, width, height)
    }

    private fun buildingMesh(type: BuildingType, level: Int) =
        buildingMeshes.getOrPut(type to level) { Mesh(Models.building(type, level)) }

    // ================================================================ from the UI

    fun applyBuildings(list: List<Placed>, animate: Boolean) {
        val before = buildings.associate { it.type to it.level }
        buildings = list
        occupied.fill(false)
        for (b in list) for (j in b.j until b.j + b.type.size) for (i in b.i until b.i + b.type.size) {
            if (world.inside(i, j)) occupied[world.idx(i, j)] = true
        }
        if (animate) for (b in list) if (before[b.type] != b.level) spawnTime[b.type] = time
    }

    fun applyCollected(ids: Set<Int>) {
        for (id in ids) if (id !in collected && id !in pickedAt) pickedAt[id] = time
        collected = ids
    }

    /** Sets the fog; with [revealFrom] the clouds roll back in a ring from that point instead of jumping. */
    fun applyMask(target: FloatArray, revealFrom: Triple<Float, Float, Float>?) {
        target.copyInto(maskTarget)
        if (revealFrom == null) {
            target.copyInto(mask)
            maskDirty = true
        } else {
            reveals += Reveal(revealFrom.first, revealFrom.second, revealFrom.third, time)
        }
    }

    fun applyGhost(type: BuildingType?, level: Int, i: Int, j: Int, valid: Boolean, previewRadius: Float) {
        ghostType = type; ghostLevel = level; ghostI = i; ghostJ = j; ghostValid = valid
        if (type != null) {
            previewX = i - WorldMap.HALF + type.size / 2f
            previewZ = j - WorldMap.HALF + type.size / 2f
        }
        previewR = if (type != null) previewRadius else 0f
    }

    /** A tap at ([fx], [fy]) as fractions of the view, 0..1 from the top left. */
    fun applyTap(fx: Float, fy: Float) {
        val nx = 2f * fx - 1f
        val ny = 1f - 2f * fy
        val near = floatArrayOf(nx, ny, -1f, 1f)
        val far = floatArrayOf(nx, ny, 1f, 1f)
        val a = FloatArray(4); val b = FloatArray(4)
        Matrix.multiplyMV(a, 0, invVp, 0, near, 0)
        Matrix.multiplyMV(b, 0, invVp, 0, far, 0)
        for (k in 0..2) { a[k] /= a[3]; b[k] /= b[3] }
        val dy = b[1] - a[1]
        if (abs(dy) < 1e-6f) return
        val t = -a[1] / dy
        if (t < 0) return
        val x = a[0] + (b[0] - a[0]) * t
        val z = a[2] + (b[2] - a[2]) * t
        main.post { listener.onGroundTapped(x, z) }
    }

    fun resetPlayer(x: Float, z: Float) {
        px = x; pz = z; tx = x; tz = z
        reported.clear(); pickedAt.clear()
    }

    fun rotateBy(radians: Float) { pendingYaw += radians }
    fun zoomBy(factor: Float) { pendingZoom *= factor }

    // ================================================================ per frame

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0.016f else min(0.05f, (now - lastNanos) / 1e9f)
        lastNanos = now
        time += dt
        frames++
        if (time - fpsMark > 3f) {
            android.util.Log.i("Osada", "fps ${"%.1f".format(frames / (time - fpsMark))} ${width}x$height")
            frames = 0; fpsMark = time
        }
        update(dt)
        setupCamera()
        shadowPass()
        mainPass()
    }

    private fun update(dt: Float) {
        // Camera: the right stick turns and zooms, gestures do the same.
        yaw += camX * 2.0f * dt + pendingYaw
        pendingYaw = 0f
        zoom = (zoom * exp(-camY * 1.3f * dt) / pendingZoom).coerceIn(6f, 24f)
        pendingZoom = 1f

        // Walking relative to where the camera looks.
        var jx = moveX; var jy = moveY
        val m = hypot(jx, jy)
        if (m > 1f) { jx /= m; jy /= m }
        if (m > 0.12f) {
            val fx = -sin(yaw); val fz = -cos(yaw)
            val rx = cos(yaw); val rz = -sin(yaw)
            val dx = rx * jx + fx * jy
            val dz = rz * jx + fz * jy
            val speed = 3.4f * min(1f, m)
            val nx = px + dx * speed * dt
            val nz = pz + dz * speed * dt
            if (!blocked(nx, pz)) px = nx
            if (!blocked(px, nz)) pz = nz
            facing = turnTowards(facing, atan2(dx, dz), dt * 12f)
            walk += dt * (6f + 5f * min(1f, m))
            walkAmount = min(1f, walkAmount + dt * 6f)
        } else {
            walkAmount = max(0f, walkAmount - dt * 5f)
        }

        // Crystals within reach.
        for (c in world.crystals) {
            if (c.id in collected || c.id in reported) continue
            if (hypot(c.x - px, c.z - pz) < 1.15f && mask[world.idx(c.i, c.j)] > 0.5f) {
                reported += c.id
                main.post { listener.onCrystalReached(c.id) }
            }
        }

        if (time - lastReport > 0.5f) {
            lastReport = time
            val x = px; val z = pz
            main.post { listener.onPlayerMoved(x, z) }
        }

        // Clouds rolling back: a ring grows from each new tower, tiles inside it clear.
        if (reveals.isNotEmpty()) {
            val it = reveals.iterator()
            while (it.hasNext()) {
                val r = it.next()
                val radius = (time - r.start) * 7f
                for (j in 0 until WorldMap.N) for (i in 0 until WorldMap.N) {
                    val k = world.idx(i, j)
                    if (mask[k] < maskTarget[k] && hypot(WorldMap.center(i) - r.x, WorldMap.center(j) - r.z) < radius) {
                        mask[k] = min(maskTarget[k], mask[k] + dt * 2.2f)
                        maskDirty = true
                    }
                }
                if (radius > r.r + 12f) {
                    // Settle anything left.
                    maskTarget.copyInto(mask); maskDirty = true
                    it.remove()
                }
            }
        }

        // Camera follows the player softly.
        val follow = min(1f, dt * 5f)
        tx += (px - tx) * follow
        tz += (pz - tz) * follow
    }

    private fun turnTowards(a: Float, b: Float, k: Float): Float {
        var d = b - a
        while (d > PI_F) d -= TAU
        while (d < -PI_F) d += TAU
        return a + d * min(1f, k)
    }

    private fun blockedTile(i: Int, j: Int): Boolean {
        if (!world.walkableGround(i, j)) return true
        val k = world.idx(i, j)
        return occupied[k] || mask[k] < 0.5f
    }

    private fun blocked(x: Float, z: Float): Boolean {
        val r = 0.24f
        return blockedTile(WorldMap.tileOf(x - r), WorldMap.tileOf(z - r)) ||
            blockedTile(WorldMap.tileOf(x + r), WorldMap.tileOf(z - r)) ||
            blockedTile(WorldMap.tileOf(x - r), WorldMap.tileOf(z + r)) ||
            blockedTile(WorldMap.tileOf(x + r), WorldMap.tileOf(z + r))
    }

    private fun setupCamera() {
        val d = 60f
        val ex = tx + d * cos(pitch) * sin(yaw)
        val ey = d * sin(pitch)
        val ez = tz + d * cos(pitch) * cos(yaw)
        Matrix.setLookAtM(view, 0, ex, ey, ez, tx, 0.4f, tz, 0f, 1f, 0f)
        val halfH = zoom * height / width
        Matrix.orthoM(proj, 0, -zoom, zoom, -halfH, halfH, 1f, 160f)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        Matrix.invertM(invVp, 0, vp, 0)

        // The sun's view covers what the camera sees around the player.
        val s = 4f + max(zoom, zoom * height / width * 0.75f)
        val lx = tx + sun[0] * 40f; val ly = sun[1] * 40f; val lz = tz + sun[2] * 40f
        Matrix.setLookAtM(lightView, 0, lx, ly, lz, tx, 0f, tz, 0f, 1f, 0f)
        Matrix.orthoM(lightProj, 0, -s, s, -s, s, 5f, 85f)
        Matrix.multiplyMM(lightVp, 0, lightProj, 0, lightView, 0)
    }

    // ---- drawing helpers: [prog] is whichever program is bound ----

    private fun draw(prog: Program, mesh: Mesh, m: FloatArray = identity) {
        prog.mat("uModel", m)
        mesh.draw()
    }

    private fun buildingModel(b: Placed): FloatArray {
        val start = spawnTime[b.type]
        var s = 1f
        if (start != null) {
            val t = (time - start) / 0.6f
            s = if (t >= 1f) 1f else easeOutBack(t)
        }
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, b.centerX, 0f, b.centerZ)
        Matrix.scaleM(model, 0, max(0.01f, s), max(0.01f, s), max(0.01f, s))
        return model
    }

    private fun easeOutBack(t: Float): Float {
        val c1 = 1.70158f; val c3 = c1 + 1f
        val u = t - 1f
        return 1f + c3 * u * u * u + c1 * u * u
    }

    private fun crystalModel(id: Int, x: Float, z: Float): FloatArray? {
        val picked = pickedAt[id]
        var y = 0.04f * sin(time * 2f + id)
        var s = 1f
        if (picked != null) {
            val t = (time - picked) / 0.7f
            if (t >= 1f) return null
            y += t * 1.4f
            s = 1f - t * t
        } else if (id in collected) return null
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, x, y, z)
        Matrix.rotateM(model, 0, time * 35f + id * 50f, 0f, 1f, 0f)
        Matrix.scaleM(model, 0, s, s, s)
        return model
    }

    private fun drawHero(prog: Program) {
        val swing = sin(walk) * 0.65f * walkAmount
        val bob = abs(sin(walk)) * 0.04f * walkAmount
        val base = FloatArray(16)
        Matrix.setIdentityM(base, 0)
        Matrix.translateM(base, 0, px, bob, pz)
        Matrix.rotateM(base, 0, Math.toDegrees(facing.toDouble()).toFloat(), 0f, 1f, 0f)
        draw(prog, hero[0], base)
        fun limb(mesh: Mesh, pivotY: Float, angle: Float) {
            val m = base.copyOf()
            Matrix.translateM(m, 0, 0f, pivotY, 0f)
            Matrix.rotateM(m, 0, Math.toDegrees(angle.toDouble()).toFloat(), 1f, 0f, 0f)
            Matrix.translateM(m, 0, 0f, -pivotY, 0f)
            draw(prog, mesh, m)
        }
        limb(hero[1], Models.HIP_Y, swing)
        limb(hero[2], Models.HIP_Y, -swing)
        limb(hero[3], Models.SHOULDER_Y, -swing * 0.8f)
        limb(hero[4], Models.SHOULDER_Y, swing * 0.8f)
    }

    private fun drawCasters(prog: Program) {
        draw(prog, trees)
        draw(prog, props)
        draw(prog, bridge)
        for (b in buildings) draw(prog, buildingMesh(b.type, b.level), buildingModel(b))
        for (c in world.crystals) crystalModel(c.id, c.x, c.z)?.let { draw(prog, crystalMesh, it) }
        drawHero(prog)
    }

    private fun shadowPass() {
        glBindFramebuffer(GL_FRAMEBUFFER, shadowFbo)
        glViewport(0, 0, shadowSize, shadowSize)
        glClear(GL_DEPTH_BUFFER_BIT)
        glEnable(GL_DEPTH_TEST)
        glDisable(GL_BLEND)
        glEnable(GL_POLYGON_OFFSET_FILL)
        glPolygonOffset(2f, 4f)
        depth.use()
        depth.mat("uLightVP", lightVp)
        drawCasters(depth)
        glDisable(GL_POLYGON_OFFSET_FILL)
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
    }

    private fun uploadMask() {
        if (!maskDirty) return
        maskDirty = false
        maskBytes.position(0)
        for (v in mask) maskBytes.put((v.coerceIn(0f, 1f) * 255f).toInt().toByte())
        maskBytes.position(0)
        glBindTexture(GL_TEXTURE_2D, maskTex)
        glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, WorldMap.N, WorldMap.N, 0, GL_RED, GL_UNSIGNED_BYTE, maskBytes)
    }

    private fun mainPass() {
        uploadMask()
        glViewport(0, 0, width, height)
        glClearColor(0.83f, 0.86f, 0.93f, 1f)
        glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
        glEnable(GL_DEPTH_TEST)
        glDepthMask(true)
        glDisable(GL_BLEND)
        glDisable(GL_CULL_FACE)

        val p = world3d
        p.use()
        p.mat("uVP", vp)
        p.mat("uLightVP", lightVp)
        p.v3("uSunDir", sun[0], sun[1], sun[2])
        glActiveTexture(GL_TEXTURE1)
        glBindTexture(GL_TEXTURE_2D, shadowTex)
        p.i("uShadow", 1)
        p.f("uShadowOn", 1f)
        p.f("uTexel", 1f / shadowSize)
        p.v4("uTint", 0f, 0f, 0f, 0f)
        p.f("uAlpha", 1f)
        p.f("uTime", time)

        p.f("uGrid", 1f)
        draw(p, terrain)
        p.f("uGrid", 0f)
        drawCasters(p)

        // The building being placed: tinted, gently pulsing, with its footprint underneath.
        val g = ghostType
        if (g != null) {
            val cx = ghostI - WorldMap.HALF + g.size / 2f
            val cz = ghostJ - WorldMap.HALF + g.size / 2f
            val pulse = 0.5f + 0.5f * sin(time * 5f)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, cx, 0.04f + 0.04f * pulse, cz)
            if (ghostValid) p.v4("uTint", 0.55f, 1f, 0.6f, 0.22f + 0.1f * pulse)
            else p.v4("uTint", 1f, 0.35f, 0.3f, 0.4f)
            draw(p, buildingMesh(g, ghostLevel), model)

            glEnable(GL_BLEND)
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
            glDepthMask(false)
            p.f("uShadowOn", 0f)
            if (ghostValid) p.v4("uTint", 0.45f, 1f, 0.55f, 1f) else p.v4("uTint", 1f, 0.3f, 0.28f, 1f)
            p.f("uAlpha", 0.38f + 0.12f * pulse)
            Matrix.setIdentityM(model, 0)
            Matrix.translateM(model, 0, cx, 0f, cz)
            draw(p, footprint, model)
            p.f("uAlpha", 1f)
            p.f("uShadowOn", 1f)
            p.v4("uTint", 0f, 0f, 0f, 0f)
            glDepthMask(true)
            glDisable(GL_BLEND)
        }

        // The sea of clouds, in layers from the bottom up.
        glEnable(GL_BLEND)
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA)
        glDepthMask(false)
        clouds.use()
        clouds.mat("uVP", vp)
        glActiveTexture(GL_TEXTURE0)
        glBindTexture(GL_TEXTURE_2D, maskTex)
        clouds.i("uMask", 0)
        clouds.f("uTime", time)
        clouds.f("uHalf", WorldMap.HALF.toFloat())
        clouds.f("uN", WorldMap.N.toFloat())
        clouds.v3("uPreview", previewX, previewZ, previewR)
        val heights = floatArrayOf(0.1f, 0.8f, 1.6f, 2.5f)
        for ((k, h) in heights.withIndex()) {
            clouds.f("uHeight", h)
            clouds.f("uLayer", k.toFloat())
            cloudQuad.draw()
        }
        glDepthMask(true)
        glDisable(GL_BLEND)
    }

    // ================================================================ card pictures

    private fun renderThumbnails() {
        val w = 512; val h = 400
        val ids = IntArray(1)
        glGenFramebuffers(1, ids, 0); val fbo = ids[0]
        glGenTextures(1, ids, 0); val color = ids[0]
        glBindTexture(GL_TEXTURE_2D, color)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
        glGenRenderbuffers(1, ids, 0); val rb = ids[0]
        glBindRenderbuffer(GL_RENDERBUFFER, rb)
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, w, h)
        glBindFramebuffer(GL_FRAMEBUFFER, fbo)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0)
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, rb)
        glViewport(0, 0, w, h)

        val v = FloatArray(16); val pr = FloatArray(16); val tvp = FloatArray(16)
        val out = HashMap<BuildingType, Bitmap>()
        val pixels = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        val p = world3d
        for (type in BuildingType.entries) {
            val tall = type == BuildingType.TOWER
            val ty = if (tall) 1.0f else 0.5f
            val half = if (tall) 1.45f else 1.05f
            Matrix.setLookAtM(v, 0, 6f * 0.62f, ty + 6f * 0.5f, 6f * 0.62f, 0f, ty, 0f, 0f, 1f, 0f)
            Matrix.orthoM(pr, 0, -half * w / h, half * w / h, -half, half, 0.1f, 30f)
            Matrix.multiplyMM(tvp, 0, pr, 0, v, 0)
            glClearColor(0f, 0f, 0f, 0f)
            glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT)
            glEnable(GL_DEPTH_TEST)
            glDisable(GL_BLEND)
            p.use()
            p.mat("uVP", tvp)
            p.mat("uLightVP", identity)
            p.v3("uSunDir", sun[0], sun[1], sun[2])
            // The shadow sampler must point at a depth texture even when shadows are off.
            glActiveTexture(GL_TEXTURE1)
            glBindTexture(GL_TEXTURE_2D, shadowTex)
            p.i("uShadow", 1)
            p.f("uShadowOn", 0f)
            p.v4("uTint", 0f, 0f, 0f, 0f)
            p.f("uAlpha", 1f)
            p.f("uGrid", 0f)
            p.f("uTime", 0f)
            draw(p, buildingMesh(type, 1))
            pixels.position(0)
            glReadPixels(0, 0, w, h, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
            pixels.position(0)
            val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            raw.copyPixelsFromBuffer(pixels)
            val flip = android.graphics.Matrix().apply { preScale(0.5f, -0.5f) }
            out[type] = Bitmap.createBitmap(raw, 0, 0, w, h, flip, true)
            raw.recycle()
        }
        glBindFramebuffer(GL_FRAMEBUFFER, 0)
        glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        glDeleteTextures(1, intArrayOf(color), 0)
        glDeleteRenderbuffers(1, intArrayOf(rb), 0)
        glViewport(0, 0, width, height)
        main.post { listener.onThumbnails(out) }
    }

    private fun normalize(x: Float, y: Float, z: Float): FloatArray {
        val l = sqrt(x * x + y * y + z * z)
        return floatArrayOf(x / l, y / l, z / l)
    }
}

package com.arsniper.ui.hunt

import android.content.Context
import android.opengl.Matrix
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.arsniper.game.hunt.BotAct
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Crystal Hunt opponents as real-time 3D (Filament + glTF) instead of sprite sheets.
 * The models are Dean's Meshy characters, rigged and animated in Blender (assets/hunt3d: titan.glb, behemoth.glb,
 * made by snapboo_rig_crystal_hunt.py): idle, run, strafe_L/R, jump, dodge_L/R, fire, hit, death.
 *
 * Bots still live in screen space 0..1 (HuntBots.kt); this class only draws them. An orthographic
 * camera maps the screen 1:1, so x / feetY / height / lift mean exactly what they mean for the sprites.
 * If Filament can't start on a device, [ok] stays false and the screen falls back to the sprite sheets.
 */
class HuntBots3D(private val context: Context) {

    /** what a bot is doing this frame (copied from Bot, so the renderer never touches game state) */
    class Pose(
        val id: Int, val sheet: String, val x: Float, val feetY: Float, val height: Float, val lift: Float,
        val act: BotAct, val age: Float, val facingLeft: Boolean,
        /** where it aims on screen (a crystal), -1 = at the player */
        val aimX: Float = -1f
    )

    @Volatile var poses: List<Pose> = emptyList()
    var ok = false
        private set

    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var cameraEntity = 0
    private var sun = 0
    private var ibl: IndirectLight? = null
    private var materials: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var uiHelper: UiHelper? = null
    private var swapChain: SwapChain? = null
    private var aspect = 16.0 / 9.0
    private val models = HashMap<String, Model>()
    private val byBot = HashMap<Int, Model>()
    private var lastNanos = 0L

    private class Model(
        val asset: FilamentAsset, val animator: Animator, val anims: Map<String, Int>,
        val bottom: Float, val heightUnits: Float
    ) {
        var inScene = false
        var cur = -1
        var curTime = 0f
        var prev = -1
        var prevTime = 0f
        var fadeStart = 0L
        var lastAct: BotAct? = null
        var dodgeFromX = 0f
        var dodgeRight = true
        var yaw = 0f
    }

    fun init() {
        if (ok || engine != null) return
        try {
            Gltfio.init()
            val e = Engine.create()
            engine = e
            renderer = e.createRenderer().apply {
                clearOptions = Renderer.ClearOptions().apply {
                    clear = true
                    clearColor = floatArrayOf(0f, 0f, 0f, 0f)
                }
            }
            val sc = e.createScene()
            scene = sc
            cameraEntity = EntityManager.get().create()
            val cam = e.createCamera(cameraEntity)
            cam.setExposure(16f, 1f / 125f, 100f)
            cam.lookAt(0.0, 0.0, 5.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0)
            camera = cam
            view = e.createView().apply {
                scene = sc
                camera = cam
                blendMode = View.BlendMode.TRANSLUCENT
                colorGrading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(e)
            }
            // soft key light from the upper left front + flat ambient, so the painted textures read as painted
            sun = EntityManager.get().create()
            LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1f, 0.97f, 0.92f).intensity(65000f)
                .direction(0.45f, -0.65f, -0.6f).castShadows(false)
                .build(e, sun)
            sc.addEntity(sun)
            ibl = IndirectLight.Builder().irradiance(1, floatArrayOf(1f, 1f, 1.05f)).intensity(38000f).build(e)
            sc.indirectLight = ibl

            val provider = UbershaderProvider(e)
            materials = provider
            val loader = AssetLoader(e, provider, EntityManager.get())
            assetLoader = loader
            val resources = ResourceLoader(e)
            resourceLoader = resources
            for ((sheet, file) in FILES) {
                val m = loadModel(e, loader, resources, file)
                if (m != null) models[sheet] = m
            }
            ok = models.isNotEmpty()
            if (!ok) destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "3D opponents unavailable, using sprites", t)
            ok = false
            destroy()
        }
    }

    private fun loadModel(e: Engine, loader: AssetLoader, resources: ResourceLoader, file: String): Model? {
        val bytes = try { context.assets.open(file).use { it.readBytes() } } catch (t: Throwable) { return null }
        val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buf.put(bytes).flip()
        val asset = loader.createAsset(buf) ?: return null
        resources.loadResources(asset)
        asset.releaseSourceData()
        // no reflection map in this scene: metal would render black, so everything is lit as painted (non-metal)
        val rm = e.renderableManager
        for (ent in asset.entities) {
            if (!rm.hasComponent(ent)) continue
            val ri = rm.getInstance(ent)
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                val mi = rm.getMaterialInstanceAt(ri, p)
                if (mi.material.hasParameter("metallicFactor")) mi.setParameter("metallicFactor", 0f)
            }
        }
        val animator = asset.instance.animator
        val anims = HashMap<String, Int>()
        for (i in 0 until animator.animationCount) {
            val name = animator.getAnimationName(i)
            ANIM_KEYS.firstOrNull { name.endsWith("_$it") }?.let { anims[it] = i }
        }
        val box = asset.boundingBox
        val bottom = box.center[1] - box.halfExtent[1]
        val height = box.halfExtent[1] * 2f
        return Model(asset, animator, anims, bottom, height)
    }

    fun attach(tv: TextureView) {
        if (!ok) return
        val e = engine ?: return
        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        helper.isOpaque = false
        helper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { e.destroySwapChain(it) }
                swapChain = e.createSwapChain(surface, helper.swapChainFlags)
            }

            override fun onDetachedFromSurface() {
                swapChain?.let {
                    e.destroySwapChain(it)
                    e.flushAndWait()
                }
                swapChain = null
            }

            override fun onResized(width: Int, height: Int) {
                aspect = width.toDouble() / height.coerceAtLeast(1)
                view?.viewport = Viewport(0, 0, width, height)
                camera?.setProjection(Camera.Projection.ORTHO, 0.0, aspect, 0.0, 1.0, 0.1, 20.0)
            }
        }
        helper.attachTo(tv)
        uiHelper = helper
        lastNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    fun detach() {
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        uiHelper?.detach()
        uiHelper = null
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (uiHelper == null) return
            Choreographer.getInstance().postFrameCallback(this)
            try {
                render(frameTimeNanos)
            } catch (t: Throwable) {
                Log.w(TAG, "3D frame failed", t)
            }
        }
    }

    private fun render(frameTimeNanos: Long) {
        val e = engine ?: return
        val sc = scene ?: return
        val r = renderer ?: return
        val v = view ?: return
        val chain = swapChain ?: return
        if (!uiHelper!!.isReadyToRender) return
        val dt = if (lastNanos == 0L) 0f else ((frameTimeNanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = frameTimeNanos

        val seen = HashSet<Int>()
        for (p in poses) {
            val m = byBot[p.id] ?: models[p.sheet]?.also { byBot[p.id] = it } ?: continue
            seen += p.id
            val visible = p.act != BotAct.Dead || p.age < 2.4f
            if (visible != m.inScene) {
                if (visible) sc.addEntities(m.asset.entities) else sc.removeEntities(m.asset.entities)
                m.inScene = visible
            }
            if (!visible) { m.lastAct = p.act; continue }
            animate(m, p, frameTimeNanos)
            place(e, m, p, dt)
        }
        for ((id, m) in byBot) if (id !in seen && m.inScene) { sc.removeEntities(m.asset.entities); m.inScene = false }

        if (r.beginFrame(chain, frameTimeNanos)) {
            r.render(v)
            r.endFrame()
        }
    }

    /** picks the clip for what the bot is doing and plays it, cross-fading 0.15 s from the previous clip */
    private fun animate(m: Model, p: Pose, now: Long) {
        if (p.act != m.lastAct && p.act == BotAct.Dodge) m.dodgeFromX = p.x
        if (p.act == BotAct.Dodge && kotlin.math.abs(p.x - m.dodgeFromX) > 0.002f) m.dodgeRight = p.x > m.dodgeFromX
        m.lastAct = p.act
        // the character faces the camera, so moving to screen-right is moving to its own left
        val key = when (p.act) {
            BotAct.Idle -> "idle"
            BotAct.Walk -> if (p.facingLeft) "strafe_R" else "strafe_L"
            BotAct.Jump -> "jump"
            BotAct.Dodge -> if (m.dodgeRight) "dodge_L" else "dodge_R"
            BotAct.Fire -> "fire"
            BotAct.Hit -> "hit"
            BotAct.Dead -> "death"
        }
        val idx = m.anims[key] ?: m.anims["idle"] ?: return
        val dur = m.animator.getAnimationDuration(idx).coerceAtLeast(0.01f)
        val time = when (p.act) {
            BotAct.Idle, BotAct.Walk, BotAct.Fire -> p.age % dur
            BotAct.Jump, BotAct.Dodge, BotAct.Hit -> (p.age / p.act.seconds).coerceIn(0f, 1f) * dur
            BotAct.Dead -> (p.age * 1.1f).coerceAtMost(dur - 0.001f)
        }
        if (idx != m.cur) {
            if (m.cur >= 0) {
                m.prev = m.cur
                m.prevTime = m.curTime
                m.fadeStart = now
            }
            m.cur = idx
        }
        m.curTime = time
        m.animator.applyAnimation(idx, time)
        val fade = (now - m.fadeStart) / 1e9f / FADE_SECONDS
        if (m.prev >= 0 && fade < 1f) m.animator.applyCrossFade(m.prev, m.prevTime, fade.coerceIn(0f, 1f))
        m.animator.updateBoneMatrices()
    }

    /** stands the model on the bot's floor line, at the bot's on-screen height, turned a little toward the player */
    private fun place(e: Engine, m: Model, p: Pose, dt: Float) {
        val s = p.height / m.heightUnits * HEIGHT_FIT
        val wx = p.x * aspect.toFloat()
        val wy = 1f - p.feetY + p.lift
        val wz = p.feetY * 2f // lower on screen = nearer, so the front bot covers the back one
        var target = (p.x - 0.5f) * -28f
        if (p.act == BotAct.Walk) target += if (p.facingLeft) -18f else 18f
        // turned toward the crystal it is shooting, like a player on the other team
        if (p.aimX >= 0f) target = ((p.aimX - p.x) * aspect.toFloat() * 85f).coerceIn(-72f, 72f)
        if (p.act == BotAct.Dead) target = 0f
        m.yaw += (target - m.yaw) * (dt * 7f).coerceAtMost(1f)
        val mat = FloatArray(16)
        Matrix.setIdentityM(mat, 0)
        Matrix.translateM(mat, 0, wx, wy, wz)
        Matrix.rotateM(mat, 0, m.yaw, 0f, 1f, 0f)
        Matrix.scaleM(mat, 0, s, s, s)
        Matrix.translateM(mat, 0, 0f, -m.bottom, 0f)
        val tm = e.transformManager
        tm.setTransform(tm.getInstance(m.asset.root), mat)
    }

    fun destroy() {
        detach()
        val e = engine ?: return
        try {
            for (m in models.values) {
                scene?.removeEntities(m.asset.entities)
                assetLoader?.destroyAsset(m.asset)
            }
            models.clear()
            byBot.clear()
            resourceLoader?.destroy()
            assetLoader?.destroy()
            materials?.destroyMaterials()
            materials?.destroy()
            ibl?.let { e.destroyIndirectLight(it) }
            if (sun != 0) { e.destroyEntity(sun); EntityManager.get().destroy(sun) }
            view?.let { e.destroyView(it) }
            scene?.let { e.destroyScene(it) }
            renderer?.let { e.destroyRenderer(it) }
            if (cameraEntity != 0) { e.destroyCameraComponent(cameraEntity); EntityManager.get().destroy(cameraEntity) }
            e.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "3D cleanup", t)
        }
        engine = null; renderer = null; scene = null; view = null; camera = null
        resourceLoader = null; assetLoader = null; materials = null; ibl = null
        sun = 0; cameraEntity = 0
        ok = false
    }

    companion object {
        private const val TAG = "HuntBots3D"
        private const val FADE_SECONDS = 0.15f
        /** the sprite height was measured top-of-horns to feet, like the model's box */
        private const val HEIGHT_FIT = 1.0f
        private val FILES = mapOf("hunt_titan" to "hunt3d/titan.glb", "hunt_behemoth" to "hunt3d/behemoth.glb")
        private val ANIM_KEYS = listOf("idle", "run", "strafe_L", "strafe_R", "jump", "dodge_L", "dodge_R", "fire", "hit", "death")
    }
}

/** transparent 3D layer over the arena; everything under it (arena, shadows) and over it (crystals, HUD) stays Compose */
@Composable
fun HuntBots3DLayer(bots: HuntBots3D, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx -> TextureView(ctx).also { it.isOpaque = false; bots.attach(it) } },
        modifier = modifier,
        onRelease = { bots.detach() }
    )
}

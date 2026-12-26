package com.most.youblock.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Cubemap
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.BlendingAttribute
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.FloatAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.decals.CameraGroupStrategy
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.graphics.g3d.decals.DecalBatch
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.loader.G3dModelLoader
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.math.collision.BoundingBox
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.UBJsonReader
import com.badlogic.gdx.utils.viewport.FitViewport
import net.mgsx.gltf.loaders.glb.GLBLoader
import net.mgsx.gltf.loaders.gltf.GLTFLoader
import net.mgsx.gltf.scene3d.attributes.PBRColorAttribute
import net.mgsx.gltf.scene3d.attributes.PBRCubemapAttribute
import net.mgsx.gltf.scene3d.attributes.PBRTextureAttribute
import net.mgsx.gltf.scene3d.lights.DirectionalLightEx
import net.mgsx.gltf.scene3d.scene.Scene
import net.mgsx.gltf.scene3d.scene.SceneAsset
import net.mgsx.gltf.scene3d.scene.SceneManager
import net.mgsx.gltf.scene3d.utils.IBLBuilder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Показ сцен (2D + 3D).
 * Поддерживаемые 3D форматы: .obj (с .mtl и текстурами), .glb, .gltf (PBR + IBL + анимации),
 * а также .g3db и .g3dj.
 * Загрузка файлов, разбор OBJ/MTL и декодирование изображений выполняются в фоновом потоке,
 * чтобы запуск игры и интерфейс никогда не зависали.
 */
class YouBlockGame(
    private val scenes: List<LoadedScene>,
    private val onExit: () -> Unit = { Gdx.app.exit() },
    private val externalMenu: Boolean = false,
    private val onReady: () -> Unit = {},
    private val asyncSceneSupplier: (() -> LoadedScene?)? = null,
    private val asyncScenesSupplier: (() -> List<LoadedScene>)? = null,
    private val showLoadingText: Boolean = true,
    private val waitForLoadBeforeReady: Boolean = false,
    private val editorMode: Boolean = false
) : ApplicationAdapter() {

    companion object {
        private const val LANDSCAPE_W = 1280f
        private const val LANDSCAPE_H = 720f
        private const val MODEL_SIZE = 300f
        private const val FOV_DEG = 53.1301f
        private const val BASE_OBJECT_SIZE = 300f
        private const val CYRILLIC =
            "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"

        private val DEFAULT_BACKGROUND = Color(0f, 0f, 0f, 1f)
        private val BUTTON = Color(0.196f, 0.227f, 0.286f, 1f)
        private val PANEL = Color(0.145f, 0.176f, 0.231f, 1f)
        private val RING = Color(0.30f, 0.34f, 0.42f, 1f)
        private val RED = Color(0.62f, 0.16f, 0.18f, 1f)
        private val ICON = Color(0.93f, 0.94f, 0.91f, 1f)
        private val SHADOW = Color(0f, 0f, 0f, 0.45f)
        private val GLOSS = Color(1f, 1f, 1f, 0.07f)

        private const val MENU_R = 44f
        private const val SUB_R = 36f
        private const val GAP = 92f
        private const val MARGIN = 64f
        private const val ANIM_SPEED = 12f
    }

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var layout: GlyphLayout
    private lateinit var camera: PerspectiveCamera
    private lateinit var decalBatch: DecalBatch
    private lateinit var modelBatch: ModelBatch
    private lateinit var environment: Environment
    private lateinit var viewport: FitViewport
    private lateinit var uiCamera: OrthographicCamera
    private lateinit var uiViewport: FitViewport
    private val touch = Vector3()

    // PBR + IBL ресурсы для .glb / .gltf (создаются лениво при первой PBR-модели)
    private var pbrManager: SceneManager? = null
    private var iblEnvCubemap: Cubemap? = null
    private var iblDiffuseCubemap: Cubemap? = null
    private var iblSpecularCubemap: Cubemap? = null
    private var brdfLut: Texture? = null

    private var worldW = LANDSCAPE_W
    private var worldH = LANDSCAPE_H
    private var index = 0
    @Volatile
    private var sceneList: List<LoadedScene> = scenes
    private var current: SceneRender? = null
    private var menuOpen = false
    private var menuAnim = 0f
    private var showCoords = false
    private var freeCamera = false
    private var prevFreeCamera = false
    private var camYaw = 0f
    private var camPitch = 0f
    private var camDist = LANDSCAPE_H
    private val camTarget = Vector3()
    private val camForward = Vector3()
    private val camRight = Vector3(1f, 0f, 0f)
    private val camUp = Vector3(0f, 1f, 0f)
    private var scriptCamActive = false
    private val scriptCamPos = Vector3(0f, 0f, LANDSCAPE_H)
    private val scriptCamTarget = Vector3(0f, 0f, 0f)
    private var scriptCamFov = FOV_DEG
    private var cameraFollowTarget: String? = null
    private val cameraFollowOffset = Vector3(0f, 150f, 600f)
    private var cameraFollowMode = "third"
    private var touchRotateCamera = false
    private var touchRotateSpeed = 0.35f
    private var touchCamYaw = 0f
    private var touchCamPitch = 0f
    private var touchCamAnglesActive = false
    private var touchCamPointerId = -1
    private var touchCamPrevX = 0f
    private var touchCamPrevY = 0f
    private var prevTouch0X = 0f
    private var prevTouch0Y = 0f
    private var prevTouch1X = 0f
    private var prevTouch1Y = 0f
    private var prevPinchDist = -1f
    private var wasTouching0 = false
    private var wasTouching1 = false
    private var lastError: String? = null
    private var failedCount = 0
    private var readyNotified = false
    private var debugOn = false
    private var debugLines: List<String> = emptyList()
    private var isLoading = false
    private var emptyMessage = "Сцены не найдены"

    // Состояние визуального редактора (используется только при editorMode = true)
    private var editorIs3d = false
    private var editorCam = SceneCameraData(isCustom = true)
    private var editorSelectedId: String? = null
    private var editorTool = EditorToolMode.MOVE
    private var editorAxis = EditorAxisMode.ALL
    private var editorOrbitMode = false
    private var edTouching0 = false
    private var edTouching1 = false
    private var edDownX = 0f
    private var edDownY = 0f
    private var edPrevX = 0f
    private var edPrevY = 0f
    private var edPrev1X = 0f
    private var edPrev1Y = 0f
    private var edPrevPinch = -1f
    private var edMoved = false
    private var edLastHudNotifyMs = 0L

    private data class SpawnModelRequest(val name: String, val x: Float, val y: Float, val z: Float)
    private data class CreatePrimitiveRequest(
        val shape: String,
        val name: String,
        val x: Float,
        val y: Float,
        val z: Float,
        val sx: Float,
        val sy: Float,
        val sz: Float
    )
    private data class ColorObjectRequest(val target: String, val color: String)
    private data class SwapModelLookRequest(
        val state: ObjectRuntimeState,
        val lookName: String?,
        val next: Boolean
    )

    private val stagedResult = AtomicReference<StagedScene?>(null)
    @Volatile
    private var loadGeneration = 0
    @Volatile
    private var disposed = false

    private class Staged2d(
        val obj: SceneObject,
        val pixmapKey: String
    )

    private class Staged3d(
        val obj: SceneObject,
        val parsed: ParsedObjModel?,
        val loadOnGl: Boolean,
        val error: String?
    )

    private class StagedScene(
        val generation: Int,
        val scene: LoadedScene?,
        val background: Color,
        val title: String,
        val decals: List<Staged2d>,
        val models: List<Staged3d>,
        val pixmaps: MutableMap<String, PreparedPixmap>,
        val loadMs: Long,
        val failedCount: Int,
        val lastError: String?
    ) {
        fun disposePixmaps() {
            for (p in pixmaps.values) {
                try {
                    p.pixmap.dispose()
                } catch (_: Exception) {
                }
            }
            pixmaps.clear()
        }
    }

    private class SceneRender(
        val scene: LoadedScene,
        val textures: MutableList<Texture>,
        val allStates: MutableList<ObjectRuntimeState>,
        val decals: List<Pair<ObjectRuntimeState, Decal>>,
        val models: MutableList<Pair<ObjectRuntimeState, ModelInstance>>,
        val loadedModels: MutableList<Model>,
        val pbrScenes: MutableList<Pair<ObjectRuntimeState, Scene>>,
        val sceneAssets: MutableList<SceneAsset>,
        var pbrManager: SceneManager?,
        val scriptEngine: ScriptEngine,
        val background: Color,
        val title: String,
        val pendingSpawns: ArrayDeque<SpawnModelRequest> = ArrayDeque(),
        val pendingRemoves: ArrayDeque<String> = ArrayDeque(),
        val pendingPrimitives: ArrayDeque<CreatePrimitiveRequest> = ArrayDeque(),
        val pendingColors: ArrayDeque<ColorObjectRequest> = ArrayDeque(),
        val pendingModelSwaps: ArrayDeque<SwapModelLookRequest> = ArrayDeque(),
        val texturesByName: Map<String, Texture> = emptyMap(),
        val customFonts: MutableMap<String, BitmapFont> = HashMap(),
        val failedFonts: MutableSet<String> = HashSet()
    ) {
        fun dispose() {
            scriptEngine.dispose()
            for (f in customFonts.values) {
                try { f.dispose() } catch (_: Exception) {}
            }
            customFonts.clear()
            pbrManager?.let { mgr ->
                for ((state, s) in pbrScenes) {
                    if (state.pbrInManager) {
                        try { mgr.removeScene(s) } catch (_: Exception) {}
                        state.pbrInManager = false
                    }
                }
            }
            for (a in sceneAssets) {
                try { a.dispose() } catch (_: Exception) {}
            }
            for (t in textures) {
                try { t.dispose() } catch (_: Exception) {}
            }
            for (m in loadedModels) {
                try { m.dispose() } catch (_: Exception) {}
            }
        }
    }

    override fun create() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        layout = GlyphLayout()
        font = createFont()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        modelBatch = ModelBatch()
        environment = Environment().apply {
            set(ColorAttribute(ColorAttribute.AmbientLight, 0.58f, 0.58f, 0.60f, 1f))
            add(DirectionalLight().set(0.85f, 0.84f, 0.80f, -0.4f, -0.8f, -0.7f))
            add(DirectionalLight().set(0.35f, 0.37f, 0.42f, 0.5f, 0.4f, 0.8f))
        }
        camera = PerspectiveCamera(FOV_DEG, LANDSCAPE_W, LANDSCAPE_H)
        decalBatch = DecalBatch(CameraGroupStrategy(camera))
        viewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, camera)
        uiCamera = OrthographicCamera()
        uiViewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, uiCamera)

        when {
            asyncScenesSupplier != null -> startAsyncLoad(scene = null, supplier = null, listSupplier = asyncScenesSupplier)
            asyncSceneSupplier != null -> startAsyncLoad(scene = null, supplier = asyncSceneSupplier, listSupplier = null)
            sceneList.isNotEmpty() -> startAsyncLoad(scene = sceneList[index], supplier = null, listSupplier = null)
            else -> isLoading = false
        }
    }

    override fun resize(width: Int, height: Int) {
        resizeViews(width, height)
    }

    override fun render() {
        val ready = stagedResult.getAndSet(null)
        if (ready != null) {
            if (ready.generation == loadGeneration && !disposed) {
                GameMenuBridge.clearOverlays()
                scriptCamActive = false
                scriptCamFov = FOV_DEG
                cameraFollowTarget = null
                cameraFollowMode = "third"
                touchRotateCamera = false
                touchCamAnglesActive = false
                touchCamPointerId = -1
                current?.dispose()
                current = uploadStagedScene(ready)
                current?.let { loaded ->
                    if (editorMode) initEditorSession(loaded)
                    else applySavedSceneCamera(loaded)
                }
                isLoading = false
            } else {
                ready.disposePixmaps()
            }
        }

        if (editorMode) {
            val r = current
            if (r != null && !isLoading) {
                processEditorCommands(r)
                updateEditorInput(r)
                applyCameraTransform()
                syncPbrVisibility(r)
            }
            val bg = r?.background ?: DEFAULT_BACKGROUND
            Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
            Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
            Gdx.gl.glEnable(GL20.GL_BLEND)
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            if (r != null && !isLoading) {
                viewport.apply()
                drawWorld(r)
                SceneEditorRenderer.renderOverlay(
                    shapes = shapes,
                    editorViewCam = camera,
                    states = r.allStates,
                    sceneCam = editorCam,
                    is3d = editorIs3d,
                    isVertical = r.scene.isVertical,
                    selectedId = editorSelectedId,
                    tool = editorTool,
                    axis = editorAxis
                )
            }
            if (!readyNotified && (!waitForLoadBeforeReady || !isLoading)) {
                readyNotified = true
                onReady()
            }
            return
        }

        val uiHandled: Boolean
        if (externalMenu) {
            showCoords = GameMenuBridge.showCoords
            debugOn = GameMenuBridge.showDebug
            freeCamera = GameMenuBridge.freeCamera
            uiHandled = false
        } else {
            updateMenuAnimation()
            uiHandled = handleUi()
        }
        updateFreeCamera(Gdx.graphics.deltaTime)
        if (!uiHandled && !isLoading && !freeCamera) handleSceneSwitch()

        val r = current
        if (r != null && !isLoading) {
            val joystickConsumed = if (!uiHandled && !freeCamera && !menuOpen) {
                updateJoysticks(r)
            } else {
                false
            }
            val camRotatedByTouch = if (!uiHandled && !freeCamera && !menuOpen && touchRotateCamera) {
                updateTouchCameraRotation(r)
            } else {
                touchCamPointerId = -1
                false
            }
            if (!uiHandled && !freeCamera && !menuOpen && !joystickConsumed && !camRotatedByTouch && Gdx.input.justTouched()) {
                handleScriptTap(r, Gdx.input.x.toFloat(), Gdx.input.y.toFloat())
            }
            r.scriptEngine.update(Gdx.graphics.deltaTime, worldW, worldH)
            processPendingModelOps(r)
            syncPbrVisibility(r)
            if (!freeCamera) {
                val followName = cameraFollowTarget
                val followObj = if (followName != null) {
                    r.allStates.firstOrNull { it.name.equals(followName, ignoreCase = true) }
                } else {
                    null
                }
                if (followObj != null) {
                    camera.fieldOfView = scriptCamFov
                    val yawDeg = if (followObj.customRotation) followObj.rotY else (90f - followObj.directionDeg)
                    val objYawRad = yawDeg * MathUtils.degreesToRadians
                    val fwdX = MathUtils.sin(objYawRad)
                    val fwdZ = MathUtils.cos(objYawRad)
                    val rightX = MathUtils.cos(objYawRad)
                    val rightZ = -MathUtils.sin(objYawRad)
                    val ox = cameraFollowOffset.x
                    val oy = cameraFollowOffset.y
                    val oz = cameraFollowOffset.z
                    when (cameraFollowMode) {
                        "first" -> {
                            val eyeY = if (abs(oy) > 0.01f) oy else 60f
                            camera.position.set(
                                followObj.x + rightX * ox,
                                followObj.y + eyeY,
                                followObj.z + rightZ * ox
                            )
                            if (touchCamAnglesActive) {
                                applyTouchLookDirection()
                            } else {
                                camera.direction.set(fwdX, 0f, fwdZ).nor()
                                camera.up.set(0f, 1f, 0f)
                            }
                        }
                        "second" -> {
                            val dist = cameraFollowOffset.len().coerceAtLeast(120f)
                            if (touchCamAnglesActive) {
                                val yawRad = touchCamYaw * MathUtils.degreesToRadians
                                val pitchRad = touchCamPitch * MathUtils.degreesToRadians
                                val sinP = MathUtils.sin(pitchRad)
                                val cosP = MathUtils.cos(pitchRad)
                                val sinY = MathUtils.sin(yawRad)
                                val cosY = MathUtils.cos(yawRad)
                                camera.position.set(
                                    followObj.x + dist * cosP * sinY,
                                    followObj.y + dist * sinP,
                                    followObj.z + dist * cosP * cosY
                                )
                                camera.up.set(-sinP * sinY, cosP, -sinP * cosY).nor()
                                camera.lookAt(followObj.x, followObj.y, followObj.z)
                            } else {
                                val frontDist = abs(oz).coerceAtLeast(120f)
                                camera.position.set(
                                    followObj.x + fwdX * frontDist + rightX * ox,
                                    followObj.y + oy,
                                    followObj.z + fwdZ * frontDist + rightZ * ox
                                )
                                camera.up.set(0f, 1f, 0f)
                                camera.lookAt(followObj.x, followObj.y, followObj.z)
                            }
                        }
                        else -> {
                            if (touchCamAnglesActive) {
                                val dist = cameraFollowOffset.len().coerceAtLeast(10f)
                                val yawRad = touchCamYaw * MathUtils.degreesToRadians
                                val pitchRad = touchCamPitch * MathUtils.degreesToRadians
                                val sinP = MathUtils.sin(pitchRad)
                                val cosP = MathUtils.cos(pitchRad)
                                val sinY = MathUtils.sin(yawRad)
                                val cosY = MathUtils.cos(yawRad)
                                camera.position.set(
                                    followObj.x + dist * cosP * sinY,
                                    followObj.y + dist * sinP,
                                    followObj.z + dist * cosP * cosY
                                )
                                camera.up.set(-sinP * sinY, cosP, -sinP * cosY).nor()
                                camera.lookAt(followObj.x, followObj.y, followObj.z)
                            } else {
                                val backDist = abs(oz)
                                camera.position.set(
                                    followObj.x - fwdX * backDist + rightX * ox,
                                    followObj.y + oy,
                                    followObj.z - fwdZ * backDist + rightZ * ox
                                )
                                camera.up.set(0f, 1f, 0f)
                                if (ox * ox + oy * oy + oz * oz > 0.01f) {
                                    camera.lookAt(followObj.x, followObj.y, followObj.z)
                                } else {
                                    camera.direction.set(fwdX, 0f, fwdZ).nor()
                                }
                            }
                        }
                    }
                    camera.update()
                } else if (scriptCamActive) {
                    camera.fieldOfView = scriptCamFov
                    camera.position.set(scriptCamPos)
                    if (touchCamAnglesActive) {
                        applyTouchLookDirection()
                    } else {
                        camera.up.set(0f, 1f, 0f)
                        camera.lookAt(scriptCamTarget)
                    }
                    camera.update()
                } else if (touchCamAnglesActive) {
                    camera.fieldOfView = scriptCamFov
                    applyTouchLookDirection()
                    camera.update()
                }
            }
        }

        val bg = r?.background ?: DEFAULT_BACKGROUND
        Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        if (r != null) {
            viewport.apply()
            drawWorld(r)
            if (showCoords) {
                Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
                Gdx.gl.glDepthMask(false)
                Gdx.gl.glEnable(GL20.GL_BLEND)
                Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
                drawCoords()
                Gdx.gl.glDepthMask(true)
            }
        }

        uiViewport.apply()
        val overlayTitle = when {
            isLoading -> if (showLoadingText) "Загрузка проекта" else ""
            r != null -> r.title
            else -> emptyMessage
        }
        drawUi(overlayTitle)
        if (!readyNotified && (!waitForLoadBeforeReady || !isLoading)) {
            readyNotified = true
            onReady()
        }
    }

    // ---------- Ленивая инициализация PBR + IBL для .glb / .gltf ----------

    private fun ensurePbrManager(): SceneManager {
        pbrManager?.let { return it }

        val manager = SceneManager()
        manager.setCamera(camera)

        val keyLight = DirectionalLightEx().apply {
            direction.set(-0.4f, -0.8f, -0.7f).nor()
            color.set(Color.WHITE)
            intensity = 3.2f
        }
        val fillLight = DirectionalLightEx().apply {
            direction.set(0.5f, 0.4f, 0.8f).nor()
            color.set(0.85f, 0.9f, 1f, 1f)
            intensity = 1.1f
        }
        manager.environment.add(keyLight)
        manager.environment.add(fillLight)

        try {
            val iblBuilder = IBLBuilder.createOutdoor(keyLight)
            val envMap = iblBuilder.buildEnvMap(256)
            val diffuseMap = iblBuilder.buildIrradianceMap(128)
            val specularMap = iblBuilder.buildRadianceMap(6)
            iblBuilder.dispose()

            val lut = Texture(Gdx.files.classpath("net/mgsx/gltf/shaders/brdfLUT.png"))
            lut.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)

            iblEnvCubemap = envMap
            iblDiffuseCubemap = diffuseMap
            iblSpecularCubemap = specularMap
            brdfLut = lut

            manager.environment.set(PBRTextureAttribute(PBRTextureAttribute.BRDFLUTTexture, lut))
            manager.environment.set(PBRCubemapAttribute.createSpecularEnv(specularMap))
            manager.environment.set(PBRCubemapAttribute.createDiffuseEnv(diffuseMap))
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "IBL setup fallback", e)
        }

        // Фон остаётся чисто чёрным (#000000) — skybox не добавляем
        pbrManager = manager
        return manager
    }

    private fun isGlNativeFormat(file: FileHandle): Boolean {
        val lower = file.name().lowercase()
        return lower.endsWith(".glb") ||
            lower.endsWith(".gltf") ||
            lower.endsWith(".g3db") ||
            lower.endsWith(".g3dj")
    }

    // ---------- Фоновая загрузка сцены ----------

    private fun startAsyncLoad(
        scene: LoadedScene?,
        supplier: (() -> LoadedScene?)?,
        listSupplier: (() -> List<LoadedScene>)? = null
    ) {
        val gen = ++loadGeneration
        isLoading = true
        lastError = null
        failedCount = 0

        Thread({
            val t0 = System.nanoTime()
            val targetScene = try {
                when {
                    listSupplier != null -> {
                        val loaded = listSupplier.invoke()
                        sceneList = loaded
                        index = 0
                        loaded.firstOrNull()
                    }
                    scene != null -> scene
                    else -> supplier?.invoke()
                }
            } catch (e: Exception) {
                Gdx.app?.error("YouBlock", "Scene load failed", e)
                null
            }

            if (gen != loadGeneration || disposed) return@Thread

            if (targetScene == null) {
                stagedResult.set(
                    StagedScene(
                        gen, null, DEFAULT_BACKGROUND, "Сцены не найдены",
                        emptyList(), emptyList(), HashMap(), 0L, 0, null
                    )
                )
                return@Thread
            }

            val background = parseColor(targetScene.background) ?: DEFAULT_BACKGROUND
            val title = "${targetScene.projectName} / ${targetScene.sceneName}"
            val pixmaps = HashMap<String, PreparedPixmap>()
            val staged2d = ArrayList<Staged2d>()
            val staged3d = ArrayList<Staged3d>()
            var errs = 0
            var firstErr: String? = null

            fun ensurePixmap(file: FileHandle): String? {
                val key = file.file().absolutePath
                if (pixmaps.containsKey(key)) return key
                val decoded = ObjModelLoader.decodePixmap(file) ?: return null
                pixmaps[key] = decoded
                return key
            }

            for (obj in targetScene.objects) {
                if (gen != loadGeneration || disposed) {
                    for (p in pixmaps.values) {
                        try { p.pixmap.dispose() } catch (_: Exception) {}
                    }
                    return@Thread
                }

                // 2D объект
                val img = obj.image
                if (img != null && obj.modelFile == null) {
                    val key = ensurePixmap(img)
                    if (key != null) {
                        staged2d.add(Staged2d(obj, key))
                    } else {
                        errs++
                        if (firstErr == null) firstErr = "${obj.name}: ошибка картинки"
                    }
                }

                // 3D объект
                val modelFile = obj.modelFile
                if (modelFile != null) {
                    if (isGlNativeFormat(modelFile)) {
                        // GLB/GLTF/G3DB/G3DJ создают GL-ресурсы напрямую, поэтому грузятся на GL-потоке
                        obj.modelTexture?.let { ensurePixmap(it) }
                        staged3d.add(Staged3d(obj, parsed = null, loadOnGl = true, error = null))
                    } else {
                        try {
                            val parsed = ObjModelLoader.parse(modelFile, obj.modelDir, obj.modelTexture)
                            if (parsed.explicitTexture != null) {
                                ensurePixmap(parsed.explicitTexture)
                            } else {
                                for (m in parsed.materials.values) {
                                    m.textureFile?.let { ensurePixmap(it) }
                                }
                                parsed.fallbackTexture?.let { ensurePixmap(it) }
                            }
                            staged3d.add(Staged3d(obj, parsed = parsed, loadOnGl = false, error = null))
                        } catch (e: Exception) {
                            Gdx.app?.error("YouBlock", "3D model failed: ${obj.name}", e)
                            errs++
                            val msg = "${obj.name}: ${e.message ?: "ошибка OBJ"}"
                            if (firstErr == null) firstErr = msg
                            staged3d.add(Staged3d(obj, parsed = null, loadOnGl = false, error = msg))
                        }
                    }
                }
            }

            // Если в скриптах есть смена образов (set_look / next_look) или текстуры джойстика, заранее декодируем образы и спрайты
            val needsJoystickTex = targetScene.objects.any { obj ->
                obj.scripts.any { it.typeId == "set_joystick_texture" }
            }
            val needsLooks = needsJoystickTex || targetScene.objects.any { obj ->
                obj.scripts.any { it.typeId == "set_look" || it.typeId == "next_look" }
            }
            if (needsLooks) {
                for (obj in targetScene.objects) {
                    if (needsJoystickTex || obj.scripts.any { it.typeId == "set_look" || it.typeId == "next_look" }) {
                        for ((_, lookFile) in obj.looks) {
                            if (gen != loadGeneration || disposed) {
                                for (p in pixmaps.values) {
                                    try { p.pixmap.dispose() } catch (_: Exception) {}
                                }
                                return@Thread
                            }
                            ensurePixmap(lookFile)
                        }
                    }
                }
                for (spriteFile in targetScene.spritesByName.values) {
                    if (gen != loadGeneration || disposed) {
                        for (p in pixmaps.values) {
                            try { p.pixmap.dispose() } catch (_: Exception) {}
                        }
                        return@Thread
                    }
                    ensurePixmap(spriteFile)
                }
            }

            val ms = (System.nanoTime() - t0) / 1_000_000L
            val result = StagedScene(
                gen, targetScene, background, title,
                staged2d, staged3d, pixmaps, ms, errs, firstErr
            )

            if (gen != loadGeneration || disposed) {
                result.disposePixmaps()
            } else {
                val previous = stagedResult.getAndSet(result)
                previous?.disposePixmaps()
            }
        }, "YouBlock-SceneLoader").apply {
            isDaemon = true
            start()
        }
    }

    /** Переносит декодированные Pixmap, OBJ, GLB/GLTF и G3D в OpenGL ресурсы. */
    private fun uploadStagedScene(staged: StagedScene): SceneRender? {
        val scene = staged.scene
        if (scene == null) {
            staged.disposePixmaps()
            emptyMessage = staged.title
            return null
        }

        val uploadStart = System.nanoTime()
        val gpuCache = HashMap<String, Pair<Texture, Boolean>>()
        val allTextures = ArrayList<Texture>()

        fun getOrUploadTexture(file: FileHandle, for3d: Boolean): Pair<Texture, Boolean>? {
            val key = file.file().absolutePath
            gpuCache[key]?.let { return it }
            val prepared = staged.pixmaps[key] ?: return null
            return try {
                val tex = createGpuTexture(prepared.pixmap, for3d)
                allTextures.add(tex)
                val pair = tex to prepared.hasAlpha
                gpuCache[key] = pair
                pair
            } catch (e: Exception) {
                Gdx.app?.error("YouBlock", "Texture upload failed: ${file.name()}", e)
                null
            }
        }

        val allStates = ArrayList<ObjectRuntimeState>()
        val decals = ArrayList<Pair<Float, Pair<ObjectRuntimeState, Decal>>>()
        for (item in staged.decals) {
            val img = item.obj.image ?: continue
            val pair = getOrUploadTexture(img, for3d = false) ?: continue
            val tex = pair.first
            val k = BASE_OBJECT_SIZE / maxOf(tex.width, tex.height)
            val w = tex.width * k * item.obj.scale
            val h = tex.height * k * item.obj.scale
            val decal = Decal.newDecal(w, h, TextureRegion(tex), GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            decal.setPosition(item.obj.x, item.obj.y, item.obj.z)
            val state = ObjectRuntimeState(
                sceneObject = item.obj,
                baseWidth = w,
                baseHeight = h,
                decal = decal
            )
            state.applyTransform()
            allStates.add(state)
            decals.add(item.obj.z to (state to decal))
        }

        val models = ArrayList<Pair<ObjectRuntimeState, ModelInstance>>()
        val loadedModels = ArrayList<Model>()
        val pbrScenes = ArrayList<Pair<ObjectRuntimeState, Scene>>()
        val sceneAssets = ArrayList<SceneAsset>()
        var errs = staged.failedCount
        var firstErr = staged.lastError
        val bb = BoundingBox()
        val dim = Vector3()
        val center = Vector3()

        fun fitTransform(inst: ModelInstance, obj: SceneObject): Pair<Float, Vector3> {
            inst.calculateBoundingBox(bb)
            if (bb.isValid) {
                bb.getDimensions(dim)
                bb.getCenter(center)
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                val k = MODEL_SIZE / maxDim * obj.scale
                val fitCenter = Vector3(center)
                inst.transform.idt()
                    .translate(obj.x, obj.y, obj.z)
                    .scale(k, k, k)
                    .translate(-fitCenter.x, -fitCenter.y, -fitCenter.z)
                return k to fitCenter
            } else {
                inst.transform.idt().translate(obj.x, obj.y, obj.z).scale(obj.scale, obj.scale, obj.scale)
                return obj.scale to Vector3()
            }
        }

        for (item in staged.models) {
            val obj = item.obj
            val parsed = item.parsed
            val modelFile = obj.modelFile
            when {
                item.loadOnGl && modelFile != null -> {
                    val lower = modelFile.name().lowercase()
                    try {
                        if (lower.endsWith(".glb") || lower.endsWith(".gltf")) {
                            val asset = if (lower.endsWith(".glb")) {
                                GLBLoader().load(modelFile)
                            } else {
                                GLTFLoader().load(modelFile)
                            }
                            sceneAssets.add(asset)
                            val pbrScene = Scene(asset.scene)

                            // Если пользователь вручную назначил текстуру — подменяем baseColor текстуру
                            obj.modelTexture?.let { tf ->
                                getOrUploadTexture(tf, for3d = true)?.let { (tex, hasAlpha) ->
                                    for (m in pbrScene.modelInstance.materials) {
                                        m.set(PBRTextureAttribute.createBaseColorTexture(tex))
                                        m.set(PBRColorAttribute.createBaseColorFactor(Color.WHITE))
                                        if (hasAlpha) {
                                            m.set(BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA))
                                            m.set(FloatAttribute.createAlphaTest(0.05f))
                                        }
                                    }
                                }
                            }

                            val (fitK, fitCenter) = fitTransform(pbrScene.modelInstance, obj)

                            // Автоматически запускаем первую встроенную анимацию, если она есть
                            val firstAnim = asset.scene.model.animations.firstOrNull()
                            if (firstAnim != null) {
                                pbrScene.animationController.setAnimation(firstAnim.id, -1)
                            }

                            val mgr = ensurePbrManager()
                            mgr.addScene(pbrScene)
                            val state = ObjectRuntimeState(
                                sceneObject = obj,
                                baseWidth = MODEL_SIZE * obj.scale,
                                baseHeight = MODEL_SIZE * obj.scale,
                                pbrScene = pbrScene,
                                pbrInManager = true,
                                modelFitScale = fitK,
                                modelCenter = fitCenter
                            )
                            state.applyTransform()
                            allStates.add(state)
                            pbrScenes.add(state to pbrScene)
                        } else {
                            // .g3db / .g3dj
                            val loader = if (lower.endsWith(".g3db")) {
                                G3dModelLoader(UBJsonReader())
                            } else {
                                G3dModelLoader(JsonReader())
                            }
                            val model = loader.loadModel(modelFile)
                            loadedModels.add(model)

                            obj.modelTexture?.let { tf ->
                                getOrUploadTexture(tf, for3d = true)?.let { (tex, hasAlpha) ->
                                    for (m in model.materials) {
                                        m.set(TextureAttribute.createDiffuse(tex))
                                        m.set(ColorAttribute.createDiffuse(Color.WHITE))
                                        if (hasAlpha) {
                                            m.set(BlendingAttribute(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA))
                                            m.set(FloatAttribute.createAlphaTest(0.05f))
                                        }
                                    }
                                }
                            }

                            val inst = ModelInstance(model)
                            val (fitK, fitCenter) = fitTransform(inst, obj)
                            val state = ObjectRuntimeState(
                                sceneObject = obj,
                                baseWidth = MODEL_SIZE * obj.scale,
                                baseHeight = MODEL_SIZE * obj.scale,
                                modelInstance = inst,
                                modelFitScale = fitK,
                                modelCenter = fitCenter
                            )
                            state.applyTransform()
                            allStates.add(state)
                            models.add(state to inst)
                        }
                    } catch (e: Exception) {
                        Gdx.app?.error("YouBlock", "3D model failed: ${obj.name}", e)
                        errs++
                        if (firstErr == null) firstErr = "${obj.name}: ${e.message ?: "ошибка модели"}"
                        addErrorCube(obj, loadedModels, models, allStates)
                    }
                }
                parsed != null -> {
                    try {
                        val model = ObjModelLoader.buildModel(parsed) { tf -> getOrUploadTexture(tf, for3d = true) }
                        loadedModels.add(model)

                        val dimX = parsed.maxX - parsed.minX
                        val dimY = parsed.maxY - parsed.minY
                        val dimZ = parsed.maxZ - parsed.minZ
                        val cx = (parsed.minX + parsed.maxX) * 0.5f
                        val cy = (parsed.minY + parsed.maxY) * 0.5f
                        val cz = (parsed.minZ + parsed.maxZ) * 0.5f
                        val maxDim = maxOf(dimX, maxOf(dimY, dimZ)).coerceAtLeast(0.0001f)
                        val k = MODEL_SIZE / maxDim * obj.scale
                        val fitCenter = Vector3(cx, cy, cz)

                        val inst = ModelInstance(model)
                        inst.transform.idt()
                            .translate(obj.x, obj.y, obj.z)
                            .scale(k, k, k)
                            .translate(-cx, -cy, -cz)
                        val state = ObjectRuntimeState(
                            sceneObject = obj,
                            baseWidth = MODEL_SIZE * obj.scale,
                            baseHeight = MODEL_SIZE * obj.scale,
                            modelInstance = inst,
                            modelFitScale = k,
                            modelCenter = fitCenter
                        )
                        state.applyTransform()
                        allStates.add(state)
                        models.add(state to inst)
                    } catch (e: Exception) {
                        Gdx.app?.error("YouBlock", "3D GPU build failed: ${obj.name}", e)
                        errs++
                        if (firstErr == null) firstErr = "${obj.name}: ${e.message}"
                        addErrorCube(obj, loadedModels, models, allStates)
                    }
                }
                else -> addErrorCube(obj, loadedModels, models, allStates)
            }
        }

        // Текстуры образов (спрайтов сцены и личных образов объектов) для блоков set_look / next_look
        val lookTextures = ArrayList<Pair<String, Texture>>()
        for ((spriteName, spriteFile) in scene.spritesByName) {
            getOrUploadTexture(spriteFile, for3d = false)?.let { (tex, _) ->
                lookTextures.add(spriteName to tex)
            }
        }
        val objectLooksMap = HashMap<ObjectRuntimeState, List<Pair<String, Texture>>>()
        for (state in allStates) {
            val ownLooks = state.sceneObject.looks
            if (ownLooks.isNotEmpty()) {
                val list = ArrayList<Pair<String, Texture>>(ownLooks.size)
                for ((lookName, lookFile) in ownLooks) {
                    getOrUploadTexture(lookFile, for3d = false)?.let { (tex, _) ->
                        list.add(lookName to tex)
                    }
                }
                if (list.isNotEmpty()) {
                    objectLooksMap[state] = list
                }
            }
        }

        val texturesByName = HashMap<String, Texture>()
        for ((name, tex) in lookTextures) {
            texturesByName.putIfAbsent(name.lowercase(), tex)
        }
        for (list in objectLooksMap.values) {
            for ((name, tex) in list) {
                texturesByName.putIfAbsent(name.lowercase(), tex)
            }
        }

        val pendingSpawns = ArrayDeque<SpawnModelRequest>()
        val pendingRemoves = ArrayDeque<String>()
        val pendingPrimitives = ArrayDeque<CreatePrimitiveRequest>()
        val pendingColors = ArrayDeque<ColorObjectRequest>()
        val pendingModelSwaps = ArrayDeque<SwapModelLookRequest>()
        val is3dScene = scene.mode.equals("3d", ignoreCase = true) || models.isNotEmpty() || pbrScenes.isNotEmpty()

        val scriptEngine = ScriptEngine(
            objects = allStates,
            lookTextures = lookTextures,
            soundFiles = scene.soundsByName,
            baseObjectSize = BASE_OBJECT_SIZE,
            onSwitchScene = { targetName -> switchSceneByName(targetName) },
            objectLooks = objectLooksMap,
            onSpawnModel = { modelName, mx, my, mz ->
                pendingSpawns.addLast(SpawnModelRequest(modelName, mx, my, mz))
            },
            onCreatePrimitive = { shape, primName, px, py, pz, sx, sy, sz ->
                pendingPrimitives.addLast(CreatePrimitiveRequest(shape, primName, px, py, pz, sx, sy, sz))
            },
            onSetObjectColor = { targetName, colorName ->
                pendingColors.addLast(ColorObjectRequest(targetName, colorName))
            },
            onRemoveModel = { modelName ->
                pendingRemoves.addLast(modelName)
            },
            onSetCameraPos = { cx, cy, cz ->
                if (!scriptCamActive) {
                    scriptCamTarget.set(camTarget)
                    scriptCamFov = camera.fieldOfView
                }
                scriptCamActive = true
                scriptCamPos.set(cx, cy, cz)
            },
            onMoveCamera = { dx, dy, dz ->
                if (!scriptCamActive) {
                    scriptCamPos.set(camera.position)
                    scriptCamTarget.set(camTarget)
                    scriptCamFov = camera.fieldOfView
                    scriptCamActive = true
                }
                scriptCamPos.add(dx, dy, dz)
                scriptCamTarget.add(dx, dy, dz)
            },
            onCameraLookAt = { tx, ty, tz ->
                if (!scriptCamActive) {
                    scriptCamPos.set(camera.position)
                    scriptCamFov = camera.fieldOfView
                    scriptCamActive = true
                }
                touchCamAnglesActive = false
                scriptCamTarget.set(tx, ty, tz)
            },
            onSetCameraFov = { fov ->
                if (!scriptCamActive && cameraFollowTarget == null) {
                    scriptCamPos.set(camera.position)
                    scriptCamTarget.set(camTarget)
                    scriptCamActive = true
                }
                scriptCamFov = fov
            },
            onCameraFollow = { targetName, ox, oy, oz, viewMode ->
                cameraFollowTarget = targetName
                cameraFollowMode = viewMode
                cameraFollowOffset.set(ox, oy, oz)
                scriptCamActive = true
                if (touchCamAnglesActive) {
                    val d = cameraFollowOffset.len().coerceAtLeast(1f)
                    touchCamPitch = MathUtils.asin((oy / d).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
                    touchCamYaw = if (viewMode == "second") {
                        MathUtils.atan2(ox, oz) * MathUtils.radiansToDegrees
                    } else {
                        MathUtils.atan2(-ox, -oz) * MathUtils.radiansToDegrees
                    }
                }
            },
            onCameraUnfollow = {
                if (cameraFollowTarget != null) {
                    scriptCamPos.set(camera.position)
                    scriptCamTarget.set(camera.position).add(camera.direction.x * 100f, camera.direction.y * 100f, camera.direction.z * 100f)
                    cameraFollowTarget = null
                    cameraFollowMode = "third"
                    scriptCamActive = true
                }
            },
            onResetCamera = {
                cameraFollowTarget = null
                cameraFollowMode = "third"
                scriptCamActive = false
                touchRotateCamera = false
                touchCamAnglesActive = false
                touchCamPointerId = -1
                scriptCamFov = FOV_DEG
                camera.fieldOfView = FOV_DEG
                resetCamera()
            },
            onSetTouchRotateCamera = { enabled, speed ->
                touchRotateSpeed = speed
                if (enabled && !touchRotateCamera) {
                    syncTouchAnglesFromCurrentCamera()
                    touchCamAnglesActive = true
                    if (cameraFollowTarget == null && !scriptCamActive) {
                        scriptCamPos.set(camera.position)
                        scriptCamActive = true
                    }
                }
                touchRotateCamera = enabled
                if (!enabled) {
                    touchCamPointerId = -1
                }
            },
            onRotateCamera = { pitchDelta, yawDelta ->
                if (!touchCamAnglesActive) {
                    syncTouchAnglesFromCurrentCamera()
                    touchCamAnglesActive = true
                    if (cameraFollowTarget == null && !scriptCamActive) {
                        scriptCamPos.set(camera.position)
                        scriptCamActive = true
                    }
                }
                touchCamYaw += yawDelta
                touchCamPitch = (touchCamPitch + pitchDelta).coerceIn(-85f, 85f)
            },
            onSwitchModelLook = { state, lookName ->
                pendingModelSwaps.addLast(SwapModelLookRequest(state, lookName, next = false))
            },
            onNextModelLook = { state ->
                pendingModelSwaps.addLast(SwapModelLookRequest(state, null, next = true))
            },
            onPlayVideo = { videoName ->
                val videoFile = scene.videosByName.entries
                    .firstOrNull { it.key.equals(videoName, ignoreCase = true) }?.value
                    ?: scene.videosByName.values.firstOrNull()
                if (videoFile != null) {
                    GameMenuBridge.updateVideo { prev ->
                        prev.copy(
                            filePath = videoFile.file().absolutePath,
                            playing = true,
                            version = prev.version + 1
                        )
                    }
                }
            },
            onStopVideo = {
                GameMenuBridge.updateVideo { prev ->
                    prev.copy(playing = false, version = prev.version + 1)
                }
            },
            onSetVideoRect = { vx, vy, vw, vh ->
                GameMenuBridge.updateVideo { prev ->
                    prev.copy(x = vx, y = vy, w = vw, h = vh, fullscreen = false)
                }
            },
            onSetVideoFullscreen = { full ->
                GameMenuBridge.updateVideo { prev ->
                    prev.copy(fullscreen = full)
                }
            },
            is3dMode = is3dScene,
            cameraForwardXZ = {
                camera.direction.x to camera.direction.z
            },
            sceneScripts = scene.sceneScripts
        )

        staged.disposePixmaps()

        val uploadMs = (System.nanoTime() - uploadStart) / 1_000_000L
        failedCount = errs
        lastError = firstErr
        debugLines = listOf(
            "сцена: ${staged.title}",
            "режим: ${scene.mode}",
            "объекты: ${scene.objects.size}  текстуры: ${allTextures.size}",
            "спрайты: ${decals.size}  модели: ${models.size + pbrScenes.size} (PBR: ${pbrScenes.size})",
            "загрузка: ${staged.loadMs} мс (+GPU ${uploadMs} мс)  ошибки: $failedCount"
        )

        return SceneRender(
            scene,
            allTextures,
            allStates,
            decals.sortedBy { it.first }.map { it.second },
            models,
            loadedModels,
            pbrScenes,
            sceneAssets,
            if (pbrScenes.isNotEmpty()) pbrManager else null,
            scriptEngine,
            staged.background,
            staged.title,
            pendingSpawns,
            pendingRemoves,
            pendingPrimitives,
            pendingColors,
            pendingModelSwaps,
            texturesByName
        )
    }

    private fun createGpuTexture(pixmap: Pixmap, for3d: Boolean): Texture {
        val tex = try {
            Texture(pixmap, for3d)
        } catch (_: Exception) {
            Texture(pixmap, false)
        }
        if (for3d) {
            tex.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear)
            tex.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
        } else {
            tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            tex.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
        }
        return tex
    }

    private fun addErrorCube(
        obj: SceneObject,
        loaded: MutableList<Model>,
        instances: MutableList<Pair<ObjectRuntimeState, ModelInstance>>,
        allStates: MutableList<ObjectRuntimeState>
    ) {
        val box = ModelBuilder().createBox(
            MODEL_SIZE * 0.5f, MODEL_SIZE * 0.5f, MODEL_SIZE * 0.5f,
            Material(ColorAttribute.createDiffuse(Color.RED)),
            (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
        )
        loaded.add(box)
        val inst = ModelInstance(box)
        inst.transform.idt().translate(obj.x, obj.y, obj.z)
        val state = ObjectRuntimeState(
            sceneObject = obj,
            baseWidth = MODEL_SIZE * 0.5f,
            baseHeight = MODEL_SIZE * 0.5f,
            modelInstance = inst,
            modelFitScale = 1f
        )
        allStates.add(state)
        instances.add(state to inst)
    }

    // ---------- Анимация меню ----------

    private fun updateMenuAnimation() {
        val target = if (menuOpen) 1f else 0f
        menuAnim += (target - menuAnim) * MathUtils.clamp(Gdx.graphics.deltaTime * ANIM_SPEED, 0f, 1f)
        if (abs(target - menuAnim) < 0.002f) menuAnim = target
    }

    private fun ease(t: Float): Float {
        val c = MathUtils.clamp(t, 0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private fun itemScale(i: Int): Float {
        val raw = (menuAnim - 0.25f - (i - 1) * 0.2f) / 0.6f
        return ease(raw)
    }

    // ---------- Размер мира и вьюпорты ----------

    private fun resizeViews(width: Int, height: Int) {
        val density = Gdx.graphics.density.takeIf { it > 0f } ?: 1f
        worldW = width / density
        worldH = height / density
        GameMenuBridge.worldWidth = worldW
        GameMenuBridge.worldHeight = worldH
        viewport.setWorldSize(worldW, worldH)
        uiViewport.setWorldSize(worldW, worldH)
        viewport.update(width, height, true)
        val dist = worldH
        val customCam = scriptCamActive || cameraFollowTarget != null
        camera.fieldOfView = if (customCam) scriptCamFov else FOV_DEG
        // Узкий диапазон near/far даёт точную глубину: меньше мерцания и «артефактов» на дальних объектах
        camera.near = dist * 0.05f
        camera.far = dist * 4f
        if (editorMode) {
            camera.fieldOfView = FOV_DEG
            applyCameraTransform()
        } else if (!freeCamera && !customCam) {
            camDist = dist
            resetCamera()
        } else if (!customCam) {
            applyCameraTransform()
        }
        uiViewport.update(width, height, true)
        pbrManager?.setCamera(camera)
    }

    // ---------- Свободная камера ----------

    private fun initEditorSession(r: SceneRender) {
        editorIs3d = r.scene.mode.equals("3d", ignoreCase = true) ||
            r.models.isNotEmpty() ||
            r.pbrScenes.isNotEmpty()
        editorCam = r.scene.camera?.copy(isCustom = true) ?: if (editorIs3d) {
            SceneCameraData(x = 0f, y = 180f, z = 720f, rotX = -12f, rotY = 0f, rotZ = 0f, fov = FOV_DEG, zoom = 1f, isCustom = true)
        } else {
            SceneCameraData(x = 0f, y = 0f, z = worldH, rotX = 0f, rotY = 0f, rotZ = 0f, fov = FOV_DEG, zoom = 1f, isCustom = true)
        }
        editorSelectedId = null
        editorTool = EditorToolMode.MOVE
        editorAxis = EditorAxisMode.ALL
        editorOrbitMode = false
        resetEditorViewCamera()

        SceneEditorBridge.is3d = editorIs3d
        SceneEditorBridge.isVertical = r.scene.isVertical
        SceneEditorBridge.sceneName = r.scene.sceneName
        SceneEditorBridge.cameraSnapshot = editorCam
        SceneEditorBridge.selectedId = editorSelectedId
        SceneEditorBridge.tool = editorTool
        SceneEditorBridge.axis = editorAxis
        SceneEditorBridge.orbitMode = editorOrbitMode
        SceneEditorBridge.objectItems = r.allStates.map { it.sceneObject.id to it.name }
        SceneEditorBridge.transformSnapshots.clear()
        for (st in r.allStates) {
            SceneEditorBridge.transformSnapshots[st.sceneObject.id] = stateToSnapshot(st)
        }
        SceneEditorBridge.notifyHud()
    }

    private fun resetEditorViewCamera() {
        camTarget.set(0f, 0f, 0f)
        if (editorIs3d) {
            camYaw = 32f
            camPitch = 24f
            camDist = maxOf(worldH * 2.0f, 1250f)
        } else {
            camYaw = 0f
            camPitch = 0f
            camDist = maxOf(worldH * 1.65f, 1100f)
        }
        applyCameraTransform()
    }

    private fun stateToSnapshot(st: ObjectRuntimeState) = EditorTransformSnapshot(
        x = st.x,
        y = st.y,
        z = st.z,
        rotX = st.rotX,
        rotY = if (st.customRotation) st.rotY else 0f,
        rotZ = st.rotZ,
        scaleX = (st.scaleXPercent / 100f).coerceIn(0.05f, 20f),
        scaleY = (st.scaleYPercent / 100f).coerceIn(0.05f, 20f),
        scaleZ = (st.scaleZPercent / 100f).coerceIn(0.05f, 20f),
        rotation2d = 90f - st.directionDeg
    )

    private fun applySnapshotToState(st: ObjectRuntimeState, t: EditorTransformSnapshot) {
        st.x = t.x
        st.y = t.y
        st.z = t.z
        st.rotX = t.rotX
        st.rotY = t.rotY
        st.rotZ = t.rotZ
        st.scaleXPercent = t.scaleX.coerceIn(0.05f, 20f) * 100f
        st.scaleYPercent = t.scaleY.coerceIn(0.05f, 20f) * 100f
        st.scaleZPercent = t.scaleZ.coerceIn(0.05f, 20f) * 100f
        if (editorIs3d) {
            st.customRotation = true
        } else {
            st.customRotation = false
            st.directionDeg = 90f - t.rotation2d
        }
        st.applyTransform()
    }

    private fun processEditorCommands(r: SceneRender) {
        var changed = false
        while (true) {
            val cmd = SceneEditorBridge.commands.poll() ?: break
            when (cmd) {
                is SceneEditorBridge.Command.Select -> {
                    editorSelectedId = cmd.id
                    SceneEditorBridge.selectedId = cmd.id
                    if (cmd.id != null) {
                        editorOrbitMode = false
                        SceneEditorBridge.orbitMode = false
                    }
                    changed = true
                }
                is SceneEditorBridge.Command.SetTool -> {
                    editorTool = cmd.tool
                    SceneEditorBridge.tool = cmd.tool
                    changed = true
                }
                is SceneEditorBridge.Command.SetAxis -> {
                    editorAxis = cmd.axis
                    SceneEditorBridge.axis = cmd.axis
                    changed = true
                }
                is SceneEditorBridge.Command.SetOrbitMode -> {
                    editorOrbitMode = cmd.enabled
                    SceneEditorBridge.orbitMode = cmd.enabled
                    changed = true
                }
                is SceneEditorBridge.Command.UpdateCamera -> {
                    editorCam = cmd.cam.copy(isCustom = true)
                    SceneEditorBridge.cameraSnapshot = editorCam
                }
                is SceneEditorBridge.Command.UpdateObject -> {
                    val st = r.allStates.firstOrNull { it.sceneObject.id == cmd.id }
                    if (st != null) {
                        applySnapshotToState(st, cmd.transform)
                        SceneEditorBridge.transformSnapshots[cmd.id] = stateToSnapshot(st)
                    }
                }
                is SceneEditorBridge.Command.ResetView -> resetEditorViewCamera()
            }
        }
        if (changed) SceneEditorBridge.notifyHud()
    }

    private fun updateEditorInput(r: SceneRender) {
        val density = Gdx.graphics.density.takeIf { it > 0f } ?: 1f
        val t0 = Gdx.input.isTouched(0)
        val t1 = Gdx.input.isTouched(1)

        if (t0 && t1) {
            val x0 = Gdx.input.getX(0).toFloat()
            val y0 = Gdx.input.getY(0).toFloat()
            val x1 = Gdx.input.getX(1).toFloat()
            val y1 = Gdx.input.getY(1).toFloat()
            val dx = x1 - x0
            val dy = y1 - y0
            val pinch = kotlin.math.sqrt(dx * dx + dy * dy)
            if (edTouching0 && edTouching1 && edPrevPinch > 1f && pinch > 1f) {
                val ratio = edPrevPinch / pinch
                camDist = (camDist * ratio).coerceIn(120f, 9000f)
                val prevMidX = (edPrevX + edPrev1X) * 0.5f
                val prevMidY = (edPrevY + edPrev1Y) * 0.5f
                val midX = (x0 + x1) * 0.5f
                val midY = (y0 + y1) * 0.5f
                val panFactor = (camDist / maxOf(worldH, 1f)) / density * 1.15f
                camTarget.mulAdd(camRight, -(midX - prevMidX) * panFactor)
                camTarget.mulAdd(camUp, (midY - prevMidY) * panFactor)
            }
            edPrevX = x0; edPrevY = y0
            edPrev1X = x1; edPrev1Y = y1
            edPrevPinch = pinch
            edMoved = true
        } else if (t0) {
            val x0 = Gdx.input.getX(0).toFloat()
            val y0 = Gdx.input.getY(0).toFloat()
            if (!edTouching0) {
                edDownX = x0; edDownY = y0
                edPrevX = x0; edPrevY = y0
                edMoved = false
            } else if (!edTouching1) {
                val moveFromStart = kotlin.math.sqrt((x0 - edDownX) * (x0 - edDownX) + (y0 - edDownY) * (y0 - edDownY))
                if (moveFromStart > 14f * density) edMoved = true
                val dx = x0 - edPrevX
                val dy = y0 - edPrevY
                if (edMoved && (abs(dx) > 0.05f || abs(dy) > 0.05f)) {
                    val selId = editorSelectedId
                    if (editorOrbitMode || selId == null) {
                        if (editorIs3d) {
                            val rotSpeed = 0.35f / density
                            camYaw -= dx * rotSpeed
                            camPitch = (camPitch + dy * rotSpeed).coerceIn(-85f, 85f)
                        } else {
                            val panFactor = (camDist / maxOf(worldH, 1f)) / density
                            camTarget.x -= dx * panFactor
                            camTarget.y += dy * panFactor
                        }
                    } else {
                        applyEditorDrag(r, selId, dx / density, dy / density)
                    }
                }
                edPrevX = x0; edPrevY = y0
            }
            edPrevPinch = -1f
        } else {
            if (edTouching0 && !edTouching1 && !edMoved) {
                // Короткий тап: выбираем объект/камеру или снимаем выделение по клику в пустое место
                val picked = if (editorIs3d) {
                    val ray = camera.getPickRay(edDownX, edDownY)
                    SceneEditorRenderer.pick3d(ray, r.allStates, editorCam)
                } else {
                    val ray = camera.getPickRay(edDownX, edDownY)
                    if (abs(ray.direction.z) > 0.0001f) {
                        val t = -ray.origin.z / ray.direction.z
                        val wx = ray.origin.x + ray.direction.x * t
                        val wy = ray.origin.y + ray.direction.y * t
                        SceneEditorRenderer.pick2d(wx, wy, r.allStates, editorCam, r.scene.isVertical, camDist, worldH)
                    } else null
                }
                editorSelectedId = picked
                SceneEditorBridge.selectedId = picked
                if (picked != null) {
                    editorOrbitMode = false
                    SceneEditorBridge.orbitMode = false
                }
                SceneEditorBridge.notifyHud()
            }
            edPrevPinch = -1f
        }
        edTouching0 = t0
        edTouching1 = t1
    }

    private fun applyEditorDrag(r: SceneRender, selId: String, dxDp: Float, dyDp: Float) {
        val worldPerDp = (camDist / maxOf(worldH, 1f)).coerceAtLeast(0.25f)
        if (selId == SceneEditorBridge.CAMERA_ID) {
            val c = editorCam
            editorCam = when (editorTool) {
                EditorToolMode.MOVE -> if (editorIs3d) {
                    val moveX = dxDp * worldPerDp
                    val moveY = -dyDp * worldPerDp
                    when (editorAxis) {
                        EditorAxisMode.X -> c.copy(x = c.x + camRight.x * moveX, z = c.z + camRight.z * moveX)
                        EditorAxisMode.Y -> c.copy(y = c.y + moveY)
                        EditorAxisMode.Z -> c.copy(z = c.z - moveY)
                        EditorAxisMode.ALL -> c.copy(
                            x = c.x + camRight.x * moveX,
                            y = c.y + moveY,
                            z = c.z + camRight.z * moveX
                        )
                    }
                } else {
                    when (editorAxis) {
                        EditorAxisMode.X -> c.copy(x = c.x + dxDp * worldPerDp)
                        EditorAxisMode.Y -> c.copy(y = c.y - dyDp * worldPerDp)
                        else -> c.copy(x = c.x + dxDp * worldPerDp, y = c.y - dyDp * worldPerDp)
                    }
                }
                EditorToolMode.ROTATE -> if (editorIs3d) {
                    when (editorAxis) {
                        EditorAxisMode.X -> c.copy(rotX = (c.rotX + dyDp * 0.45f).coerceIn(-85f, 85f))
                        EditorAxisMode.Z -> c.copy(rotZ = c.rotZ + dxDp * 0.45f)
                        else -> c.copy(rotY = c.rotY - dxDp * 0.45f, rotX = (c.rotX + dyDp * 0.35f).coerceIn(-85f, 85f))
                    }
                } else {
                    c.copy(rotZ = c.rotZ + dxDp * 0.5f)
                }
                EditorToolMode.SCALE -> if (editorIs3d) {
                    c.copy(fov = (c.fov + dyDp * 0.2f).coerceIn(15f, 120f))
                } else {
                    c.copy(zoom = (c.zoom * (1f - dyDp * 0.005f)).coerceIn(0.15f, 5f))
                }
            }.copy(isCustom = true)
            SceneEditorBridge.cameraSnapshot = editorCam
        } else {
            val st = r.allStates.firstOrNull { it.sceneObject.id == selId } ?: return
            when (editorTool) {
                EditorToolMode.MOVE -> if (editorIs3d) {
                    val moveX = dxDp * worldPerDp
                    val moveY = -dyDp * worldPerDp
                    when (editorAxis) {
                        EditorAxisMode.X -> { st.x += camRight.x * moveX; st.z += camRight.z * moveX }
                        EditorAxisMode.Y -> { st.y += moveY }
                        EditorAxisMode.Z -> { st.z -= moveY }
                        EditorAxisMode.ALL -> {
                            st.x += camRight.x * moveX
                            st.y += moveY
                            st.z += camRight.z * moveX
                        }
                    }
                } else {
                    when (editorAxis) {
                        EditorAxisMode.X -> st.x += dxDp * worldPerDp
                        EditorAxisMode.Y -> st.y -= dyDp * worldPerDp
                        else -> { st.x += dxDp * worldPerDp; st.y -= dyDp * worldPerDp }
                    }
                }
                EditorToolMode.ROTATE -> if (editorIs3d) {
                    st.customRotation = true
                    when (editorAxis) {
                        EditorAxisMode.X -> st.rotX += dyDp * 0.55f
                        EditorAxisMode.Y -> st.rotY += dxDp * 0.55f
                        EditorAxisMode.Z -> st.rotZ += dxDp * 0.55f
                        EditorAxisMode.ALL -> { st.rotY += dxDp * 0.55f; st.rotX += dyDp * 0.4f }
                    }
                } else {
                    st.customRotation = false
                    st.directionDeg -= dxDp * 0.55f
                }
                EditorToolMode.SCALE -> {
                    val mult = (1f - dyDp * 0.006f + dxDp * 0.006f).coerceIn(0.85f, 1.15f)
                    when (editorAxis) {
                        EditorAxisMode.X -> st.scaleXPercent = (st.scaleXPercent * mult).coerceIn(5f, 1500f)
                        EditorAxisMode.Y -> st.scaleYPercent = (st.scaleYPercent * mult).coerceIn(5f, 1500f)
                        EditorAxisMode.Z -> st.scaleZPercent = (st.scaleZPercent * mult).coerceIn(5f, 1500f)
                        EditorAxisMode.ALL -> {
                            st.scaleXPercent = (st.scaleXPercent * mult).coerceIn(5f, 1500f)
                            st.scaleYPercent = (st.scaleYPercent * mult).coerceIn(5f, 1500f)
                            st.scaleZPercent = (st.scaleZPercent * mult).coerceIn(5f, 1500f)
                        }
                    }
                }
            }
            st.applyTransform()
            SceneEditorBridge.transformSnapshots[selId] = stateToSnapshot(st)
        }
        val now = System.currentTimeMillis()
        if (now - edLastHudNotifyMs >= 32L) {
            edLastHudNotifyMs = now
            SceneEditorBridge.notifyHud()
        }
    }

    private fun applySavedSceneCamera(r: SceneRender) {
        val cam = r.scene.camera ?: return
        if (!cam.isCustom) return
        val is3d = r.scene.mode.equals("3d", ignoreCase = true) ||
            r.models.isNotEmpty() ||
            r.pbrScenes.isNotEmpty()
        if (is3d) {
            scriptCamPos.set(cam.x, cam.y, cam.z)
            scriptCamFov = cam.fov.coerceIn(15f, 120f)
            camera.fieldOfView = scriptCamFov
            camera.position.set(scriptCamPos)
            touchCamYaw = cam.rotY
            touchCamPitch = cam.rotX.coerceIn(-85f, 85f)
            touchCamAnglesActive = true
            applyTouchLookDirection()
            scriptCamTarget.set(camera.position).mulAdd(camera.direction, 400f)
            scriptCamActive = true
            camera.update()
        } else {
            val zDist = worldH / cam.zoom.coerceIn(0.1f, 10f)
            scriptCamPos.set(cam.x, cam.y, zDist)
            scriptCamTarget.set(cam.x, cam.y, 0f)
            scriptCamFov = FOV_DEG
            camera.fieldOfView = FOV_DEG
            camera.position.set(scriptCamPos)
            val rad = cam.rotZ * MathUtils.degreesToRadians
            camera.up.set(-MathUtils.sin(rad), MathUtils.cos(rad), 0f)
            camera.lookAt(scriptCamTarget)
            scriptCamActive = true
            camera.update()
        }
    }

    private fun resetCamera() {
        camTarget.set(0f, 0f, 0f)
        camYaw = 0f
        camPitch = 0f
        camDist = worldH
        prevPinchDist = -1f
        wasTouching0 = false
        wasTouching1 = false
        applyCameraTransform()
    }

    private fun applyCameraTransform() {
        val yawRad = camYaw * MathUtils.degreesToRadians
        val pitchRad = camPitch * MathUtils.degreesToRadians
        val sinP = MathUtils.sin(pitchRad)
        val cosP = MathUtils.cos(pitchRad)
        val sinY = MathUtils.sin(yawRad)
        val cosY = MathUtils.cos(yawRad)
        val ox = camDist * cosP * sinY
        val oy = camDist * sinP
        val oz = camDist * cosP * cosY

        camera.near = minOf(1f, camDist * 0.01f).coerceAtLeast(0.05f)
        camera.far = maxOf(worldH * 25f, camDist * 20f)
        camera.position.set(camTarget.x + ox, camTarget.y + oy, camTarget.z + oz)
        camera.up.set(-sinP * sinY, cosP, -sinP * cosY).nor()
        camera.lookAt(camTarget.x, camTarget.y, camTarget.z)
        camera.update()

        camForward.set(camera.direction).nor()
        camRight.set(camForward).crs(camera.up).nor()
        camUp.set(camRight).crs(camForward).nor()
    }

    private fun syncTouchAnglesFromCurrentCamera() {
        val followName = cameraFollowTarget
        val followObj = if (followName != null) {
            current?.allStates?.firstOrNull { it.name.equals(followName, ignoreCase = true) }
        } else null
        if (followObj != null) {
            val ox = camera.position.x - followObj.x
            val oy = camera.position.y - followObj.y
            val oz = camera.position.z - followObj.z
            val d = kotlin.math.sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1f)
            touchCamPitch = MathUtils.asin((oy / d).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
            touchCamYaw = MathUtils.atan2(ox, oz) * MathUtils.radiansToDegrees
        } else {
            val dir = Vector3(camera.direction).nor()
            if (dir.len2() < 0.0001f) dir.set(0f, 0f, -1f)
            touchCamPitch = MathUtils.asin((-dir.y).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
            touchCamYaw = MathUtils.atan2(-dir.x, -dir.z) * MathUtils.radiansToDegrees
        }
    }

    private fun applyTouchLookDirection() {
        val yawRad = touchCamYaw * MathUtils.degreesToRadians
        val pitchRad = touchCamPitch * MathUtils.degreesToRadians
        val sinP = MathUtils.sin(pitchRad)
        val cosP = MathUtils.cos(pitchRad)
        val sinY = MathUtils.sin(yawRad)
        val cosY = MathUtils.cos(yawRad)
        camera.direction.set(-cosP * sinY, -sinP, -cosP * cosY).nor()
        camera.up.set(-sinP * sinY, cosP, -sinP * cosY).nor()
    }

    private fun updateTouchCameraRotation(r: SceneRender): Boolean {
        val joysticks = r.scriptEngine.getVisibleJoysticks()
        val density = Gdx.graphics.density.takeIf { it > 0f } ?: 1f
        val pCount = 5
        var consumed = false

        if (touchCamPointerId >= 0) {
            if (Gdx.input.isTouched(touchCamPointerId) && joysticks.none { it.pointerId == touchCamPointerId }) {
                val x = Gdx.input.getX(touchCamPointerId).toFloat()
                val y = Gdx.input.getY(touchCamPointerId).toFloat()
                val dx = x - touchCamPrevX
                val dy = y - touchCamPrevY
                if (abs(dx) > 0.1f || abs(dy) > 0.1f) {
                    val speed = touchRotateSpeed / density
                    touchCamYaw -= dx * speed
                    touchCamPitch = (touchCamPitch + dy * speed).coerceIn(-85f, 85f)
                    touchCamAnglesActive = true
                    consumed = true
                }
                touchCamPrevX = x
                touchCamPrevY = y
                return consumed
            } else {
                touchCamPointerId = -1
            }
        }

        for (p in 0 until pCount) {
            if (!Gdx.input.isTouched(p)) continue
            if (joysticks.any { it.pointerId == p }) continue
            touchCamPointerId = p
            touchCamPrevX = Gdx.input.getX(p).toFloat()
            touchCamPrevY = Gdx.input.getY(p).toFloat()
            if (!touchCamAnglesActive) {
                syncTouchAnglesFromCurrentCamera()
                touchCamAnglesActive = true
            }
            consumed = true
            break
        }
        return consumed
    }

    private fun syncOrbitFromCurrentCamera() {
        val dir = Vector3(camera.direction).nor()
        if (dir.len2() < 0.0001f) dir.set(0f, 0f, -1f)
        val followName = cameraFollowTarget
        val followObj = if (followName != null) {
            current?.allStates?.firstOrNull { it.name.equals(followName, ignoreCase = true) }
        } else null
        if (followObj != null) {
            camTarget.set(followObj.x, followObj.y, followObj.z)
            val ox = camera.position.x - camTarget.x
            val oy = camera.position.y - camTarget.y
            val oz = camera.position.z - camTarget.z
            val d = kotlin.math.sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(10f)
            camDist = d
            camPitch = MathUtils.asin((oy / d).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
            camYaw = MathUtils.atan2(ox, oz) * MathUtils.radiansToDegrees
        } else {
            val d = if (camDist > 10f) camDist else worldH.coerceAtLeast(300f)
            camDist = d
            camTarget.set(camera.position).mulAdd(dir, d)
            camPitch = MathUtils.asin((-dir.y).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
            camYaw = MathUtils.atan2(-dir.x, -dir.z) * MathUtils.radiansToDegrees
        }
        camForward.set(camera.direction).nor()
        camRight.set(camForward).crs(camera.up).nor()
        camUp.set(camRight).crs(camForward).nor()
    }

    private fun updateFreeCamera(delta: Float) {
        if (!freeCamera) {
            if (prevFreeCamera) {
                // Оставляем камеру на том месте, куда её перевёл пользователь (никуда не телепортируем)
                if (cameraFollowTarget == null) {
                    scriptCamPos.set(camera.position)
                    scriptCamTarget.set(camTarget)
                    scriptCamActive = true
                    touchCamAnglesActive = false
                } else if (touchCamAnglesActive) {
                    syncTouchAnglesFromCurrentCamera()
                }
            }
            prevFreeCamera = false
            return
        }
        if (!prevFreeCamera) {
            prevFreeCamera = true
            // Синхронизируем орбиту с текущей позицией камеры, чтобы при включении не было скачка
            syncOrbitFromCurrentCamera()
            wasTouching0 = false
            wasTouching1 = false
            prevPinchDist = -1f
        }

        val is3d = current?.let {
            it.scene.mode.equals("3d", ignoreCase = true) ||
                it.models.isNotEmpty() ||
                it.pbrScenes.isNotEmpty()
        } ?: false
        val density = Gdx.graphics.density.takeIf { it > 0f } ?: 1f

        val t0 = Gdx.input.isTouched(0)
        val t1 = Gdx.input.isTouched(1)

        if (t0 && t1) {
            val x0 = Gdx.input.getX(0).toFloat()
            val y0 = Gdx.input.getY(0).toFloat()
            val x1 = Gdx.input.getX(1).toFloat()
            val y1 = Gdx.input.getY(1).toFloat()
            val dx = x1 - x0
            val dy = y1 - y0
            val pinchDist = kotlin.math.sqrt(dx * dx + dy * dy)

            if (wasTouching0 && wasTouching1 && prevPinchDist > 1f && pinchDist > 1f) {
                // Масштабирование щипком (pinch) без ограничений дальности
                val ratio = prevPinchDist / pinchDist
                camDist = (camDist * ratio).coerceAtLeast(1f)

                // Свободное перемещение двумя пальцами
                val prevMidX = (prevTouch0X + prevTouch1X) * 0.5f
                val prevMidY = (prevTouch0Y + prevTouch1Y) * 0.5f
                val midX = (x0 + x1) * 0.5f
                val midY = (y0 + y1) * 0.5f
                val panFactor = (camDist / maxOf(worldH, 1f)) / density * 1.15f
                camTarget.mulAdd(camRight, -(midX - prevMidX) * panFactor)
                camTarget.mulAdd(camUp, (midY - prevMidY) * panFactor)
            }

            prevTouch0X = x0
            prevTouch0Y = y0
            prevTouch1X = x1
            prevTouch1Y = y1
            prevPinchDist = pinchDist
        } else if (t0) {
            val x0 = Gdx.input.getX(0).toFloat()
            val y0 = Gdx.input.getY(0).toFloat()
            if (wasTouching0 && !wasTouching1) {
                val dx = x0 - prevTouch0X
                val dy = y0 - prevTouch0Y
                if (is3d) {
                    // В 3D: 1 палец вращает обзор вокруг сцены без ограничений угла
                    val rotSpeed = 0.35f / density
                    camYaw -= dx * rotSpeed
                    camPitch += dy * rotSpeed
                } else {
                    // В 2D: 1 палец свободно двигает камеру по карте
                    val panFactor = (camDist / maxOf(worldH, 1f)) / density
                    camTarget.x -= dx * panFactor
                    camTarget.y += dy * panFactor
                }
            }
            prevTouch0X = x0
            prevTouch0Y = y0
            prevPinchDist = -1f
        } else {
            prevPinchDist = -1f
        }

        wasTouching0 = t0
        wasTouching1 = t1

        // Клавиатура (для тестирования на ПК)
        val moveSpeed = camDist * 0.9f * delta
        if (Gdx.input.isKeyPressed(Input.Keys.A)) camTarget.mulAdd(camRight, -moveSpeed)
        if (Gdx.input.isKeyPressed(Input.Keys.D)) camTarget.mulAdd(camRight, moveSpeed)
        if (Gdx.input.isKeyPressed(Input.Keys.W)) camTarget.mulAdd(camForward, moveSpeed)
        if (Gdx.input.isKeyPressed(Input.Keys.S)) camTarget.mulAdd(camForward, -moveSpeed)
        if (Gdx.input.isKeyPressed(Input.Keys.Q)) camDist *= (1f + delta)
        if (Gdx.input.isKeyPressed(Input.Keys.E)) camDist = (camDist * (1f - delta).coerceAtLeast(0.01f)).coerceAtLeast(1f)

        applyCameraTransform()
    }

    // ---------- Ввод ----------

    private fun menuCenterX() = worldW - MARGIN
    private fun menuCenterY() = worldH - MARGIN
    private fun panelY(i: Int) = menuCenterY() - i * GAP

    private fun handleUi(): Boolean {
        if (!Gdx.input.justTouched()) return false
        touch.set(Gdx.input.x.toFloat(), Gdx.input.y.toFloat(), 0f)
        uiViewport.unproject(touch)
        val tx = touch.x
        val ty = touch.y
        val cx = menuCenterX()

        if (inCircle(tx, ty, cx, menuCenterY(), MENU_R + 8f)) {
            menuOpen = !menuOpen
            return true
        }
        if (!menuOpen) return false

        if (itemScale(1) > 0.8f && inCircle(tx, ty, cx, panelY(1), SUB_R + 8f)) {
            showCoords = !showCoords
            return true
        }
        if (itemScale(2) > 0.8f && inCircle(tx, ty, cx, panelY(2), SUB_R + 8f)) {
            onExit()
            return true
        }
        menuOpen = false
        return true
    }

    private fun inCircle(px: Float, py: Float, cx: Float, cy: Float, r: Float): Boolean {
        val dx = px - cx
        val dy = py - cy
        return dx * dx + dy * dy <= r * r
    }

    private fun handleSceneSwitch() {
        val list = sceneList
        if (list.size < 2) return
        when {
            Gdx.input.isKeyJustPressed(Input.Keys.RIGHT) -> step(1)
            Gdx.input.isKeyJustPressed(Input.Keys.LEFT) -> step(-1)
        }
    }

    private fun step(direction: Int) {
        val list = sceneList
        if (list.isEmpty()) return
        index = (index + direction + list.size) % list.size
        startAsyncLoad(list[index], null, null)
    }

    private fun switchSceneByName(name: String) {
        val list = sceneList
        val targetIdx = list.indexOfFirst { it.sceneName.equals(name, ignoreCase = true) }
        if (targetIdx >= 0) {
            index = targetIdx
            startAsyncLoad(list[index], null, null)
        }
    }

    private fun handleScriptTap(r: SceneRender, screenX: Float, screenY: Float) {
        if (!r.scriptEngine.hasAnyScripts) return
        val ray = camera.getPickRay(screenX, screenY)
        if (abs(ray.direction.z) > 0.0001f) {
            val t = -ray.origin.z / ray.direction.z
            if (t > 0f) {
                val wx = ray.origin.x + ray.direction.x * t
                val wy = ray.origin.y + ray.direction.y * t
                r.scriptEngine.handleTap(wx, wy)
            }
        }
    }

    private fun syncPbrVisibility(r: SceneRender) {
        val mgr = r.pbrManager ?: return
        for ((state, pbrScene) in r.pbrScenes) {
            if (state.visible && !state.pbrInManager) {
                mgr.addScene(pbrScene)
                state.pbrInManager = true
            } else if (!state.visible && state.pbrInManager) {
                try { mgr.removeScene(pbrScene) } catch (_: Exception) {}
                state.pbrInManager = false
            }
        }
    }

    private fun updateJoysticks(r: SceneRender): Boolean {
        val visible = r.scriptEngine.getVisibleJoysticks()
        if (visible.isEmpty()) return false
        var touchedAny = false
        val pCount = 5

        for (j in visible) {
            val jCx = worldW * 0.5f + j.x
            val jCy = worldH * 0.5f + j.y
            val rad = j.radius

            // Проверяем, держит ли ещё назначенный палец этот джойстик
            if (j.pointerId >= 0) {
                if (Gdx.input.isTouched(j.pointerId)) {
                    touch.set(Gdx.input.getX(j.pointerId).toFloat(), Gdx.input.getY(j.pointerId).toFloat(), 0f)
                    uiViewport.unproject(touch)
                    var dx = touch.x - jCx
                    var dy = touch.y - jCy
                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (dist > rad) {
                        val k = rad / dist
                        dx *= k
                        dy *= k
                    }
                    j.knobX = dx
                    j.knobY = dy
                    touchedAny = true
                    continue
                } else {
                    j.pointerId = -1
                    j.knobX = 0f
                    j.knobY = 0f
                }
            }

            // Ищем новое касание внутри радиуса джойстика
            for (p in 0 until pCount) {
                if (!Gdx.input.isTouched(p)) continue
                if (visible.any { it.pointerId == p }) continue
                touch.set(Gdx.input.getX(p).toFloat(), Gdx.input.getY(p).toFloat(), 0f)
                uiViewport.unproject(touch)
                val dx = touch.x - jCx
                val dy = touch.y - jCy
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                if (dist <= rad * 1.25f) {
                    j.pointerId = p
                    val scale = if (dist > rad) rad / dist else 1f
                    j.knobX = dx * scale
                    j.knobY = dy * scale
                    touchedAny = true
                    break
                }
            }
        }
        return touchedAny
    }

    private fun processPendingModelOps(r: SceneRender) {
        while (r.pendingRemoves.isNotEmpty()) {
            val targetName = r.pendingRemoves.removeFirst()
            val statesToRemove = r.allStates.filter { it.name.equals(targetName, ignoreCase = true) }
            for (st in statesToRemove) {
                st.visible = false
                st.pbrScene?.let { ps ->
                    if (st.pbrInManager) {
                        try { r.pbrManager?.removeScene(ps) } catch (_: Exception) {}
                        st.pbrInManager = false
                    }
                }
                r.models.removeAll { it.first === st }
                r.pbrScenes.removeAll { it.first === st }
                r.allStates.remove(st)
            }
        }

        while (r.pendingSpawns.isNotEmpty()) {
            val req = r.pendingSpawns.removeFirst()
            val template = r.scene.modelsByName.entries
                .firstOrNull { it.key.equals(req.name, ignoreCase = true) }?.value
                ?: r.scene.objects.firstOrNull { it.modelFile != null && it.name.equals(req.name, ignoreCase = true) }
                ?: continue
            val modelFile = template.modelFile ?: continue
            val spawnedObj = template.copy(x = req.x, y = req.y, z = req.z)
            spawnModelRuntime(r, spawnedObj, modelFile)
        }

        while (r.pendingPrimitives.isNotEmpty()) {
            val req = r.pendingPrimitives.removeFirst()
            spawnPrimitiveRuntime(r, req)
        }

        while (r.pendingColors.isNotEmpty()) {
            val req = r.pendingColors.removeFirst()
            val col = resolveScriptColor(req.color) ?: continue
            for (st in r.allStates) {
                if (st.name.equals(req.target, ignoreCase = true)) {
                    st.decal?.setColor(col.r, col.g, col.b, st.alpha())
                    st.modelInstance?.materials?.forEach { m ->
                        m.set(ColorAttribute.createDiffuse(col))
                    }
                    st.pbrScene?.modelInstance?.materials?.forEach { m ->
                        m.set(PBRColorAttribute.createBaseColorFactor(col))
                    }
                }
            }
        }

        while (r.pendingModelSwaps.isNotEmpty()) {
            val req = r.pendingModelSwaps.removeFirst()
            val st = req.state
            val ownLooks = st.sceneObject.modelLooks
            val resolvedFile: FileHandle? = if (req.next) {
                val pool = if (ownLooks.isNotEmpty()) ownLooks else r.scene.modelsByName.entries.map { it.key to (it.value.modelFile ?: return@map null) }.filterNotNull()
                if (pool.isNotEmpty()) {
                    st.modelLookIndex = (st.modelLookIndex + 1) % pool.size
                    pool[st.modelLookIndex].second
                } else null
            } else {
                val target = req.lookName?.trim().orEmpty()
                val idxOwn = ownLooks.indexOfFirst { it.first.equals(target, ignoreCase = true) }
                if (idxOwn >= 0) {
                    st.modelLookIndex = idxOwn
                    ownLooks[idxOwn].second
                } else {
                    r.scene.modelsByName.entries
                        .firstOrNull { it.key.equals(target, ignoreCase = true) }?.value?.modelFile
                }
            }
            if (resolvedFile != null && resolvedFile.exists()) {
                replaceObjectModelRuntime(r, st, resolvedFile)
            }
        }
    }

    private fun replaceObjectModelRuntime(r: SceneRender, st: ObjectRuntimeState, modelFile: FileHandle) {
        val oldPbr = st.pbrScene
        if (oldPbr != null) {
            if (st.pbrInManager) {
                try { r.pbrManager?.removeScene(oldPbr) } catch (_: Exception) {}
                st.pbrInManager = false
            }
            r.pbrScenes.removeAll { it.first === st }
            st.pbrScene = null
        }
        r.models.removeAll { it.first === st }
        st.modelInstance = null

        val lower = modelFile.name().lowercase()
        val bb = BoundingBox()
        val dim = Vector3()
        val center = Vector3()
        val obj = st.sceneObject
        fun fit(inst: ModelInstance): Pair<Float, Vector3> {
            inst.calculateBoundingBox(bb)
            return if (bb.isValid) {
                bb.getDimensions(dim)
                bb.getCenter(center)
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                (MODEL_SIZE / maxDim * st.baseScale) to Vector3(center)
            } else {
                st.baseScale to Vector3()
            }
        }
        try {
            when {
                lower.endsWith(".glb") || lower.endsWith(".gltf") -> {
                    val asset = if (lower.endsWith(".glb")) GLBLoader().load(modelFile) else GLTFLoader().load(modelFile)
                    r.sceneAssets.add(asset)
                    val pbrScene = Scene(asset.scene)
                    val (fitK, fitCenter) = fit(pbrScene.modelInstance)
                    val firstAnim = asset.scene.model.animations.firstOrNull()
                    if (firstAnim != null) {
                        pbrScene.animationController.setAnimation(firstAnim.id, -1)
                    }
                    val mgr = ensurePbrManager()
                    r.pbrManager = mgr
                    mgr.addScene(pbrScene)
                    st.pbrScene = pbrScene
                    st.pbrInManager = true
                    st.modelFitScale = fitK
                    st.modelCenter.set(fitCenter)
                    r.pbrScenes.add(st to pbrScene)
                }
                lower.endsWith(".g3db") || lower.endsWith(".g3dj") -> {
                    val loader = if (lower.endsWith(".g3db")) G3dModelLoader(UBJsonReader()) else G3dModelLoader(JsonReader())
                    val model = loader.loadModel(modelFile)
                    r.loadedModels.add(model)
                    val inst = ModelInstance(model)
                    val (fitK, fitCenter) = fit(inst)
                    st.modelInstance = inst
                    st.modelFitScale = fitK
                    st.modelCenter.set(fitCenter)
                    r.models.add(st to inst)
                }
                else -> {
                    val parsed = ObjModelLoader.parse(modelFile, modelFile.parent(), obj.modelTexture)
                    val localTex = HashMap<String, Texture>()
                    val model = ObjModelLoader.buildModel(parsed) { tf ->
                        val k = tf.file().absolutePath
                        val existing = localTex[k]
                        if (existing != null) {
                            existing to false
                        } else {
                            val dec = ObjModelLoader.decodePixmap(tf) ?: return@buildModel null
                            val tex = createGpuTexture(dec.pixmap, for3d = true)
                            dec.pixmap.dispose()
                            r.textures.add(tex)
                            localTex[k] = tex
                            tex to dec.hasAlpha
                        }
                    }
                    r.loadedModels.add(model)
                    val dimX = parsed.maxX - parsed.minX
                    val dimY = parsed.maxY - parsed.minY
                    val dimZ = parsed.maxZ - parsed.minZ
                    val cx = (parsed.minX + parsed.maxX) * 0.5f
                    val cy = (parsed.minY + parsed.maxY) * 0.5f
                    val cz = (parsed.minZ + parsed.maxZ) * 0.5f
                    val maxDim = maxOf(dimX, maxOf(dimY, dimZ)).coerceAtLeast(0.0001f)
                    val k = MODEL_SIZE / maxDim * st.baseScale
                    val inst = ModelInstance(model)
                    st.modelInstance = inst
                    st.modelFitScale = k
                    st.modelCenter.set(cx, cy, cz)
                    r.models.add(st to inst)
                }
            }
            st.applyTransform()
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Model look swap failed: ${obj.name}", e)
        }
    }

    private fun spawnPrimitiveRuntime(r: SceneRender, req: CreatePrimitiveRequest) {
        val mat = Material(ColorAttribute.createDiffuse(Color(0.88f, 0.90f, 0.93f, 1f)))
        val attrs = (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
        val key = req.shape.trim().lowercase()
        val model = try {
            when {
                key.contains("круг") || key.contains("circle") || key.contains("disc") -> buildDiscModel(mat, attrs)
                key.contains("треуг") || key.contains("triangle") -> buildTrianglePrismModel(mat, attrs)
                key.contains("цилиндр") || key.contains("cylinder") -> ModelBuilder().createCylinder(1f, 1f, 1f, 28, mat, attrs)
                else -> ModelBuilder().createBox(1f, 1f, 1f, mat, attrs)
            }
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Primitive build failed: ${req.shape}", e)
            return
        }
        r.loadedModels.add(model)
        val obj = SceneObject(
            name = req.name,
            image = null,
            x = req.x,
            y = req.y,
            scale = 1f,
            z = req.z
        )
        val inst = ModelInstance(model)
        val st = ObjectRuntimeState(
            sceneObject = obj,
            baseWidth = 100f,
            baseHeight = 100f,
            baseDepth = 100f,
            modelInstance = inst,
            modelFitScale = 100f,
            scaleXPercent = req.sx.coerceIn(1f, 5000f),
            scaleYPercent = req.sy.coerceIn(1f, 5000f),
            scaleZPercent = req.sz.coerceIn(1f, 5000f)
        )
        st.applyTransform()
        r.allStates.add(st)
        r.models.add(st to inst)
    }

    private fun buildDiscModel(mat: Material, attrs: Long): Model {
        val mb = ModelBuilder()
        mb.begin()
        val part = mb.part("disc", GL20.GL_TRIANGLES, attrs, mat)
        val segments = 32
        val r = 0.5f
        val zF = 0.5f
        val zB = -0.5f
        val cF = MeshPartBuilder.VertexInfo().setPos(0f, 0f, zF).setNor(0f, 0f, 1f)
        val cB = MeshPartBuilder.VertexInfo().setPos(0f, 0f, zB).setNor(0f, 0f, -1f)
        for (i in 0 until segments) {
            val a0 = (i * MathUtils.PI2) / segments
            val a1 = ((i + 1) * MathUtils.PI2) / segments
            val x0 = MathUtils.cos(a0) * r
            val y0 = MathUtils.sin(a0) * r
            val x1 = MathUtils.cos(a1) * r
            val y1 = MathUtils.sin(a1) * r
            val f0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zF).setNor(0f, 0f, 1f)
            val f1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zF).setNor(0f, 0f, 1f)
            part.triangle(cF, f0, f1)
            val b0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zB).setNor(0f, 0f, -1f)
            val b1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zB).setNor(0f, 0f, -1f)
            part.triangle(cB, b1, b0)
            val nx0 = MathUtils.cos(a0)
            val ny0 = MathUtils.sin(a0)
            val nx1 = MathUtils.cos(a1)
            val ny1 = MathUtils.sin(a1)
            val sf0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zF).setNor(nx0, ny0, 0f)
            val sf1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zF).setNor(nx1, ny1, 0f)
            val sb0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zB).setNor(nx0, ny0, 0f)
            val sb1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zB).setNor(nx1, ny1, 0f)
            part.triangle(sf0, sb0, sb1)
            part.triangle(sf0, sb1, sf1)
        }
        return mb.end()
    }

    private fun buildTrianglePrismModel(mat: Material, attrs: Long): Model {
        val mb = ModelBuilder()
        mb.begin()
        val part = mb.part("triangle", GL20.GL_TRIANGLES, attrs, mat)
        val zF = 0.5f
        val zB = -0.5f
        val pts = arrayOf(
            -0.5f to -0.5f,
            0.5f to -0.5f,
            0f to 0.5f
        )
        val f0 = MeshPartBuilder.VertexInfo().setPos(pts[0].first, pts[0].second, zF).setNor(0f, 0f, 1f)
        val f1 = MeshPartBuilder.VertexInfo().setPos(pts[1].first, pts[1].second, zF).setNor(0f, 0f, 1f)
        val f2 = MeshPartBuilder.VertexInfo().setPos(pts[2].first, pts[2].second, zF).setNor(0f, 0f, 1f)
        part.triangle(f0, f1, f2)
        val b0 = MeshPartBuilder.VertexInfo().setPos(pts[0].first, pts[0].second, zB).setNor(0f, 0f, -1f)
        val b1 = MeshPartBuilder.VertexInfo().setPos(pts[1].first, pts[1].second, zB).setNor(0f, 0f, -1f)
        val b2 = MeshPartBuilder.VertexInfo().setPos(pts[2].first, pts[2].second, zB).setNor(0f, 0f, -1f)
        part.triangle(b0, b2, b1)
        for (i in 0 until 3) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 3]
            val ex = p1.first - p0.first
            val ey = p1.second - p0.second
            val len = kotlin.math.sqrt(ex * ex + ey * ey).coerceAtLeast(0.0001f)
            val nx = ey / len
            val ny = -ex / len
            val sf0 = MeshPartBuilder.VertexInfo().setPos(p0.first, p0.second, zF).setNor(nx, ny, 0f)
            val sf1 = MeshPartBuilder.VertexInfo().setPos(p1.first, p1.second, zF).setNor(nx, ny, 0f)
            val sb0 = MeshPartBuilder.VertexInfo().setPos(p0.first, p0.second, zB).setNor(nx, ny, 0f)
            val sb1 = MeshPartBuilder.VertexInfo().setPos(p1.first, p1.second, zB).setNor(nx, ny, 0f)
            part.triangle(sf0, sb0, sb1)
            part.triangle(sf0, sb1, sf1)
        }
        return mb.end()
    }

    private fun resolveScriptColor(raw: String): Color? {
        val k = raw.trim().lowercase()
        if (k.startsWith("#")) return parseColor(k)
        return when (k) {
            "белый", "white" -> Color.WHITE
            "красный", "red" -> Color(0.92f, 0.24f, 0.24f, 1f)
            "синий", "blue" -> Color(0.22f, 0.48f, 0.94f, 1f)
            "зелёный", "зеленый", "green" -> Color(0.24f, 0.78f, 0.42f, 1f)
            "жёлтый", "желтый", "yellow" -> Color(0.96f, 0.84f, 0.20f, 1f)
            "оранжевый", "orange" -> Color(0.96f, 0.56f, 0.18f, 1f)
            "фиолетовый", "purple" -> Color(0.64f, 0.34f, 0.90f, 1f)
            "розовый", "pink" -> Color(0.94f, 0.42f, 0.68f, 1f)
            "голубой", "cyan" -> Color(0.22f, 0.82f, 0.90f, 1f)
            "серый", "gray", "grey" -> Color(0.56f, 0.58f, 0.62f, 1f)
            "чёрный", "черный", "black" -> Color(0.08f, 0.08f, 0.10f, 1f)
            else -> parseColor(raw)
        }
    }

    private fun spawnModelRuntime(r: SceneRender, obj: SceneObject, modelFile: FileHandle) {
        val lower = modelFile.name().lowercase()
        val bb = BoundingBox()
        val dim = Vector3()
        val center = Vector3()
        fun fit(inst: ModelInstance): Pair<Float, Vector3> {
            inst.calculateBoundingBox(bb)
            return if (bb.isValid) {
                bb.getDimensions(dim)
                bb.getCenter(center)
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                (MODEL_SIZE / maxDim * obj.scale) to Vector3(center)
            } else {
                obj.scale to Vector3()
            }
        }
        try {
            when {
                lower.endsWith(".glb") || lower.endsWith(".gltf") -> {
                    val asset = if (lower.endsWith(".glb")) GLBLoader().load(modelFile) else GLTFLoader().load(modelFile)
                    r.sceneAssets.add(asset)
                    val pbrScene = Scene(asset.scene)
                    val (fitK, fitCenter) = fit(pbrScene.modelInstance)
                    val mgr = ensurePbrManager()
                    r.pbrManager = mgr
                    mgr.addScene(pbrScene)
                    val st = ObjectRuntimeState(
                        sceneObject = obj,
                        baseWidth = MODEL_SIZE * obj.scale,
                        baseHeight = MODEL_SIZE * obj.scale,
                        pbrScene = pbrScene,
                        pbrInManager = true,
                        modelFitScale = fitK,
                        modelCenter = fitCenter
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.pbrScenes.add(st to pbrScene)
                }
                lower.endsWith(".g3db") || lower.endsWith(".g3dj") -> {
                    val loader = if (lower.endsWith(".g3db")) G3dModelLoader(UBJsonReader()) else G3dModelLoader(JsonReader())
                    val model = loader.loadModel(modelFile)
                    r.loadedModels.add(model)
                    val inst = ModelInstance(model)
                    val (fitK, fitCenter) = fit(inst)
                    val st = ObjectRuntimeState(
                        sceneObject = obj,
                        baseWidth = MODEL_SIZE * obj.scale,
                        baseHeight = MODEL_SIZE * obj.scale,
                        modelInstance = inst,
                        modelFitScale = fitK,
                        modelCenter = fitCenter
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.models.add(st to inst)
                }
                else -> {
                    val parsed = ObjModelLoader.parse(modelFile, obj.modelDir, obj.modelTexture)
                    val localTex = HashMap<String, Texture>()
                    val model = ObjModelLoader.buildModel(parsed) { tf ->
                        val k = tf.file().absolutePath
                        val existing = localTex[k]
                        if (existing != null) {
                            existing to false
                        } else {
                            val dec = ObjModelLoader.decodePixmap(tf) ?: return@buildModel null
                            val tex = createGpuTexture(dec.pixmap, for3d = true)
                            dec.pixmap.dispose()
                            r.textures.add(tex)
                            localTex[k] = tex
                            tex to dec.hasAlpha
                        }
                    }
                    r.loadedModels.add(model)
                    val dimX = parsed.maxX - parsed.minX
                    val dimY = parsed.maxY - parsed.minY
                    val dimZ = parsed.maxZ - parsed.minZ
                    val cx = (parsed.minX + parsed.maxX) * 0.5f
                    val cy = (parsed.minY + parsed.maxY) * 0.5f
                    val cz = (parsed.minZ + parsed.maxZ) * 0.5f
                    val maxDim = maxOf(dimX, maxOf(dimY, dimZ)).coerceAtLeast(0.0001f)
                    val k = MODEL_SIZE / maxDim * obj.scale
                    val inst = ModelInstance(model)
                    val st = ObjectRuntimeState(
                        sceneObject = obj,
                        baseWidth = MODEL_SIZE * obj.scale,
                        baseHeight = MODEL_SIZE * obj.scale,
                        modelInstance = inst,
                        modelFitScale = k,
                        modelCenter = Vector3(cx, cy, cz)
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.models.add(st to inst)
                }
            }
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Runtime model spawn failed: ${obj.name}", e)
            addErrorCube(obj, r.loadedModels, r.models, r.allStates)
        }
    }

    // ---------- Отрисовка мира ----------

    private fun drawWorld(r: SceneRender) {
        camera.update()
        if (r.pbrScenes.isNotEmpty()) {
            r.pbrManager?.let { mgr ->
                mgr.setCamera(camera)
                Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
                mgr.update(Gdx.graphics.deltaTime)
                mgr.render()
                Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
            }
        }
        if (r.models.isNotEmpty()) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
            modelBatch.begin(camera)
            for ((state, m) in r.models) {
                if (state.visible) modelBatch.render(m, environment)
            }
            modelBatch.end()
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        }
        for ((state, d) in r.decals) {
            if (state.visible && state.alpha() > 0.01f) decalBatch.add(d)
        }
        decalBatch.flush()
    }

    private fun drawDebug() {
        val lines = listOf("FPS ${Gdx.graphics.framesPerSecond}") + debugLines
        var y = worldH - 24f
        font.data.setScale(0.6f)
        for (line in lines) {
            font.draw(batch, line, 24f, y)
            y -= 26f
        }
        font.data.setScale(1f)
    }

    private fun drawCoords() {
        val hw = worldW / 2f
        val hh = worldH / 2f
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color(1f, 1f, 1f, 0.6f)
        shapes.line(-hw, 0f, hw, 0f)
        shapes.line(0f, -hh, 0f, hh)
        var x = 100f
        while (x <= hw) {
            shapes.line(x, -6f, x, 6f)
            shapes.line(-x, -6f, -x, 6f)
            x += 100f
        }
        var y = 100f
        while (y <= hh) {
            shapes.line(-6f, y, 6f, y)
            shapes.line(-6f, -y, 6f, -y)
            y += 100f
        }
        shapes.end()

        batch.projectionMatrix = camera.combined
        batch.begin()
        font.data.setScale(0.5f)
        x = 100f
        while (x <= hw) {
            font.draw(batch, "${x.toInt()}", x - 10f, -10f)
            font.draw(batch, "${-x.toInt()}", -x - 10f, -10f)
            x += 100f
        }
        y = 100f
        while (y <= hh) {
            font.draw(batch, "${y.toInt()}", 8f, y + 6f)
            font.draw(batch, "${-y.toInt()}", 8f, -y + 6f)
            y += 100f
        }
        font.data.setScale(1f)
        batch.end()
    }

    // ---------- Отрисовка меню ----------

    private fun getFontFor(render: SceneRender, fontName: String): BitmapFont {
        if (fontName.isBlank()) return font
        val key = fontName.lowercase()
        render.customFonts[key]?.let { return it }
        if (render.failedFonts.contains(key)) return font
        val file = render.scene.fontsByName.entries
            .firstOrNull { it.key.equals(fontName, ignoreCase = true) }?.value
            ?: run {
                render.failedFonts.add(key)
                return font
            }
        return try {
            val generator = FreeTypeFontGenerator(file)
            val param = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                size = 26
                characters = FreeTypeFontGenerator.DEFAULT_CHARS + CYRILLIC
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
            }
            val generated = generator.generateFont(param)
            generator.dispose()
            render.customFonts[key] = generated
            generated
        } catch (_: Exception) {
            render.failedFonts.add(key)
            font
        }
    }

    private fun drawUi(title: String) {
        val activeRender = current
        val visibleVars = if (!isLoading && activeRender != null) {
            activeRender.scriptEngine.getVisibleVariableDisplays()
        } else {
            emptyList()
        }
        val speechBubbles = if (!isLoading && activeRender != null) {
            activeRender.scriptEngine.objects.mapNotNull { obj ->
                val text = obj.speechText
                if (obj.visible && !text.isNullOrBlank()) {
                    val proj = Vector3(obj.x, obj.y + obj.currentHeight() * 0.55f, obj.z)
                    viewport.project(proj)
                    proj.y = Gdx.graphics.height - proj.y
                    uiViewport.unproject(proj)
                    Triple(proj.x, proj.y, text)
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }
        val objectTexts = if (!isLoading && activeRender != null) {
            activeRender.scriptEngine.objects.mapNotNull { obj ->
                val text = obj.overlayText
                if (obj.visible && !text.isNullOrBlank()) {
                    val proj = Vector3(obj.x, obj.y, obj.z)
                    viewport.project(proj)
                    proj.y = Gdx.graphics.height - proj.y
                    uiViewport.unproject(proj)
                    Triple(proj.x, proj.y, text)
                } else {
                    null
                }
            }
        } else {
            emptyList()
        }

        shapes.projectionMatrix = uiCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        // Пузыри речи (блок «Сказать»)
        font.data.setScale(0.68f)
        for ((bx, by, txt) in speechBubbles) {
            layout.setText(font, txt)
            val padX = 14f
            val padY = 8f
            val bw = layout.width + padX * 2f
            val bh = layout.height + padY * 2f
            val rx = (bx - bw * 0.5f).coerceIn(12f, (worldW - bw - 12f).coerceAtLeast(12f))
            val ry = (by + 10f).coerceIn(12f, (worldH - bh - 12f).coerceAtLeast(12f))
            shapes.color = Color(0f, 0f, 0f, 0.35f)
            shapes.rect(rx + 2f, ry - 2f, bw, bh)
            shapes.color = Color(0.96f, 0.96f, 0.93f, 0.96f)
            shapes.rect(rx, ry, bw, bh)
        }
        font.data.setScale(1f)

        // Экранные виртуальные джойстики (блок «Джойстик»)
        val joysticks = if (!isLoading && activeRender != null) {
            activeRender.scriptEngine.getVisibleJoysticks()
        } else {
            emptyList()
        }
        for (j in joysticks) {
            val jCx = worldW * 0.5f + j.x
            val jCy = worldH * 0.5f + j.y
            val rad = j.radius
            val hasBaseTex = j.baseTextureName.isNotEmpty() &&
                activeRender?.texturesByName?.containsKey(j.baseTextureName.lowercase()) == true
            val hasKnobTex = j.knobTextureName.isNotEmpty() &&
                activeRender?.texturesByName?.containsKey(j.knobTextureName.lowercase()) == true
            if (!hasBaseTex) {
                shapes.color = Color(1f, 1f, 1f, 0.22f)
                shapes.circle(jCx, jCy, rad, 36)
                shapes.color = Color(0.08f, 0.08f, 0.09f, 0.24f)
                shapes.circle(jCx, jCy, rad * 0.90f, 36)
            }
            if (!hasKnobTex) {
                shapes.color = Color(0f, 0f, 0f, 0.22f)
                shapes.circle(jCx + j.knobX, jCy + j.knobY - 1.5f, rad * 0.40f, 28)
                shapes.color = Color(0.94f, 0.95f, 0.93f, 0.80f)
                shapes.circle(jCx + j.knobX, jCy + j.knobY, rad * 0.38f, 28)
            }
        }

        if (!externalMenu) {
            if (menuAnim > 0.001f) drawPanel()
            for (i in 1..2) {
                val s = itemScale(i)
                if (s > 0.001f) drawSubItem(i, s)
            }
            drawMainButton()
        }

        shapes.end()

        batch.projectionMatrix = uiCamera.combined
        batch.begin()
        if (activeRender != null && joysticks.isNotEmpty()) {
            batch.color = Color.WHITE
            for (j in joysticks) {
                val jCx = worldW * 0.5f + j.x
                val jCy = worldH * 0.5f + j.y
                val rad = j.radius
                if (j.baseTextureName.isNotEmpty()) {
                    activeRender.texturesByName[j.baseTextureName.lowercase()]?.let { tex ->
                        batch.draw(tex, jCx - rad, jCy - rad, rad * 2f, rad * 2f)
                    }
                }
                if (j.knobTextureName.isNotEmpty()) {
                    activeRender.texturesByName[j.knobTextureName.lowercase()]?.let { tex ->
                        val kr = rad * 0.38f
                        batch.draw(tex, jCx + j.knobX - kr, jCy + j.knobY - kr, kr * 2f, kr * 2f)
                    }
                }
            }
        }
        font.data.setScale(0.68f)
        for ((bx, by, txt) in speechBubbles) {
            layout.setText(font, txt)
            val padX = 14f
            val padY = 8f
            val bw = layout.width + padX * 2f
            val bh = layout.height + padY * 2f
            val rx = (bx - bw * 0.5f).coerceIn(12f, (worldW - bw - 12f).coerceAtLeast(12f))
            val ry = (by + 10f).coerceIn(12f, (worldH - bh - 12f).coerceAtLeast(12f))
            font.color = Color(0.14f, 0.14f, 0.14f, 1f)
            font.draw(batch, txt, rx + padX, ry + bh - padY)
        }

        // Обычный текст объекта (блок «Задать текст»)
        font.color = ICON
        font.data.setScale(0.9f)
        for ((tx, ty, txt) in objectTexts) {
            layout.setText(font, txt)
            font.draw(batch, txt, tx - layout.width * 0.5f, ty + layout.height * 0.5f)
        }
        font.data.setScale(1f)

        // Видимые переменные как простой текст с позицией, шрифтом, размером и подписью
        if (activeRender != null) {
            for (v in visibleVars) {
                val text = v.displayText()
                if (text.isEmpty()) continue
                val proj = Vector3(v.x, v.y, 0f)
                viewport.project(proj)
                proj.y = Gdx.graphics.height - proj.y
                uiViewport.unproject(proj)

                val vf = getFontFor(activeRender, v.fontName)
                val prevScaleX = vf.data.scaleX
                val prevScaleY = vf.data.scaleY
                val scale = (v.size / 26f).coerceIn(0.25f, 6f)
                vf.data.setScale(scale)
                vf.color = ICON
                layout.setText(vf, text)
                vf.draw(batch, text, proj.x - layout.width * 0.5f, proj.y + layout.height * 0.5f)
                vf.data.setScale(prevScaleX, prevScaleY)
                vf.color = Color.WHITE
            }
        }
        font.color = Color.WHITE
        font.data.setScale(1f)

        if (isLoading) {
            if (showLoadingText) {
                layout.setText(font, title)
                font.draw(batch, title, (worldW - layout.width) * 0.5f, (worldH + layout.height) * 0.5f)
            }
        } else if (current == null) {
            font.draw(batch, title, 24f, worldH - 24f)
        }
        font.data.setScale(0.6f)
        if (debugOn) drawDebug()
        lastError?.let { font.draw(batch, "3D: $it", 24f, 60f) }
        font.data.setScale(1f)
        batch.end()
    }

    private fun drawPanel() {
        val cx = menuCenterX()
        val cy = menuCenterY()
        val r = MENU_R
        val fullBottom = panelY(2) - SUB_R - 22f
        val curBottom = cy - (cy - fullBottom) * ease(menuAnim)
        val cBottom = curBottom + r

        drawCapsule(cx + 3f, cy - 6f, cBottom - 6f, r + 4f, SHADOW)
        drawCapsule(cx, cy, cBottom, r + 3f, RING)
        drawCapsule(cx, cy, cBottom, r, PANEL)
    }

    private fun drawCapsule(cx: Float, cyTop: Float, cyBottom: Float, r: Float, color: Color) {
        shapes.color = color
        shapes.circle(cx, cyTop, r)
        shapes.circle(cx, cyBottom, r)
        shapes.rect(cx - r, cyBottom, r * 2f, cyTop - cyBottom)
    }

    private fun drawSubItem(i: Int, s: Float) {
        val cx = menuCenterX()
        val cy = panelY(i)
        val r = SUB_R * s
        val fill = if (i == 2) RED else BUTTON

        drawRound(cx, cy, r, fill)

        if (i == 1) {
            val half = 13f * s
            shapes.color = ICON
            shapes.rect(cx - half, cy - half, half * 2f, half * 2f)
            shapes.color = if (showCoords) ICON else fill
            val inner = 8f * s
            shapes.rect(cx - inner, cy - inner, inner * 2f, inner * 2f)
        } else {
            drawX(cx, cy, 11f * s, ICON)
        }
    }

    private fun drawMainButton() {
        val cx = menuCenterX()
        val cy = menuCenterY()
        drawRound(cx, cy, MENU_R, BUTTON)

        val e = ease(menuAnim)
        val gap = 10f * (1f - e)
        shapes.color = ICON
        drawBar(cx, cy + gap, 26f, 45f * e, 4.5f)
        drawBar(cx, cy, 26f * (1f - e), 0f, 4.5f)
        drawBar(cx, cy - gap, 26f, -45f * e, 4.5f)
    }

    private fun drawRound(cx: Float, cy: Float, r: Float, fill: Color) {
        shapes.color = SHADOW
        shapes.circle(cx + 1.5f, cy - 3f, r + 3f)
        shapes.color = RING
        shapes.circle(cx, cy, r + 2f)
        shapes.color = fill
        shapes.circle(cx, cy, r)
        shapes.color = GLOSS
        shapes.circle(cx, cy + r * 0.38f, r * 0.55f)
    }

    private fun drawBar(x: Float, y: Float, len: Float, angleDeg: Float, thick: Float) {
        if (len <= 0.5f) return
        val dx = MathUtils.cosDeg(angleDeg) * len / 2f
        val dy = MathUtils.sinDeg(angleDeg) * len / 2f
        shapes.rectLine(x - dx, y - dy, x + dx, y + dy, thick)
    }

    private fun drawX(cx: Float, cy: Float, half: Float, c: Color) {
        shapes.color = c
        shapes.rectLine(cx - half, cy - half, cx + half, cy + half, 5f)
        shapes.rectLine(cx - half, cy + half, cx + half, cy - half, 5f)
    }

    private fun parseColor(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        return try {
            Color.valueOf(hex.removePrefix("#"))
        } catch (_: Exception) {
            null
        }
    }

    private fun createFont(): BitmapFont {
        return try {
            val internal = Gdx.files.internal("fonts/ui.ttf")
            val handle = if (internal.exists()) internal else Gdx.files.classpath("fonts/ui.ttf")
            val generator = FreeTypeFontGenerator(handle)
            val param = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                size = 26
                characters = FreeTypeFontGenerator.DEFAULT_CHARS + CYRILLIC
                minFilter = Texture.TextureFilter.Linear
                magFilter = Texture.TextureFilter.Linear
            }
            val f = generator.generateFont(param)
            generator.dispose()
            f
        } catch (_: Exception) {
            BitmapFont()
        }
    }

    override fun dispose() {
        disposed = true
        loadGeneration++
        GameMenuBridge.freeCamera = false
        GameMenuBridge.clearOverlays()
        stagedResult.getAndSet(null)?.disposePixmaps()
        current?.dispose()
        pbrManager?.dispose()
        iblEnvCubemap?.dispose()
        iblDiffuseCubemap?.dispose()
        iblSpecularCubemap?.dispose()
        brdfLut?.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::decalBatch.isInitialized) decalBatch.dispose()
        if (::modelBatch.isInitialized) modelBatch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}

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
import com.badlogic.gdx.graphics.g3d.attributes.IntAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.decals.CameraGroupStrategy
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.graphics.g3d.decals.DecalBatch
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.environment.PointLight
import com.badlogic.gdx.graphics.g3d.loader.G3dModelLoader
import com.badlogic.gdx.graphics.g3d.shaders.DefaultShader
import com.badlogic.gdx.graphics.g3d.utils.DefaultShaderProvider
import com.badlogic.gdx.graphics.g3d.utils.DepthShaderProvider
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
import net.mgsx.gltf.scene3d.lights.PointLightEx
import net.mgsx.gltf.scene3d.scene.Scene
import net.mgsx.gltf.scene3d.scene.SceneAsset
import net.mgsx.gltf.scene3d.scene.SceneManager
import net.mgsx.gltf.scene3d.shaders.PBRShaderConfig
import net.mgsx.gltf.scene3d.shaders.PBRShaderProvider
import net.mgsx.gltf.scene3d.utils.IBLBuilder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.roundToInt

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
    private var scriptCamRotZ = 0f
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
    private var isSceneSwitching = false
    private var scriptTouchDown = false
    private var lastScriptTouchX = 0f
    private var lastScriptTouchY = 0f
    private var emptyMessage = "Сцены не найдены"

    // Состояние визуального редактора (используется только при editorMode = true)
    private var editorIs3d = false
    private var editorCam = SceneCameraData(isCustom = true)
    private var editorSelectedId: String? = null
    private var editorTool = EditorToolMode.MOVE
    private var editorAxis = EditorAxisMode.ALL
    private var editorOrbitMode = false
    private var editorCameraPreview = false
    private var editorSimulating = false
    private var editorSavedBaseEngine: ScriptEngine? = null
    private var editorPreSimCam = SceneCameraData(isCustom = true)
    private var editorPreSimSnapshots: List<EditorPreSimObject> = emptyList()
    private var editorPreSimSkyTex: Texture? = null
    private val editorPreSimBg = Color(Color(DEFAULT_BACKGROUND))
    private var editorUiMode = false
    private var editorSelectedUiId: String? = null
    private val editorUiElements = LinkedHashMap<String, EditorUiElement>()
    private var runtimeAmbientColor = Color(1f, 1f, 1f, 1f)
    private var runtimeAmbientIntensity = 0.58f
    private val defaultStdDirLights = ArrayList<DirectionalLight>()
    private val defaultPbrDirLights = ArrayList<DirectionalLightEx>()
    private data class RuntimeLightState(
        val name: String,
        val isDir: Boolean,
        var x: Float,
        var y: Float,
        var z: Float,
        var rotX: Float,
        var rotY: Float,
        var r: Float,
        var g: Float,
        var b: Float,
        var intensity: Float,
        var range: Float,
        var enabled: Boolean,
        var stdPoint: PointLight? = null,
        var stdDir: DirectionalLight? = null,
        var pbrPoint: PointLightEx? = null,
        var pbrDir: DirectionalLightEx? = null
    )
    private val runtimeLights = LinkedHashMap<String, RuntimeLightState>()
    private var editorPreSimLights: List<RuntimeLightState> = emptyList()
    private var editorPreSimAmbientColor = Color(1f, 1f, 1f, 1f)
    private var editorPreSimAmbientIntensity = 0.58f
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

    private class EditorPreSimObject(
        val state: ObjectRuntimeState,
        val x: Float,
        val y: Float,
        val z: Float,
        val rotX: Float,
        val rotY: Float,
        val rotZ: Float,
        val scalePercent: Float,
        val scaleXPercent: Float,
        val scaleYPercent: Float,
        val scaleZPercent: Float,
        val directionDeg: Float,
        val customRotation: Boolean,
        val visible: Boolean,
        val transparencyPercent: Float,
        val brightnessPercent: Float,
        val layer: Int,
        val physicsEnabled: Boolean,
        val isStaticBody: Boolean,
        val speechText: String?,
        val overlayText: String?,
        val overlayTextVisible: Boolean,
        val overlayTextUseCustomPos: Boolean,
        val overlayTextX: Float,
        val overlayTextY: Float,
        val overlayTextSize: Float,
        val overlayTextFont: String,
        val modelPair: Pair<ObjectRuntimeState, ModelInstance>?,
        val pbrPair: Pair<ObjectRuntimeState, Scene>?
    )

    private data class SpawnModelRequest(
        val name: String,
        val x: Float,
        val y: Float,
        val z: Float,
        val rx: Float = 0f,
        val ry: Float = 0f,
        val rz: Float = 0f,
        val sx: Float = 100f,
        val sy: Float = 100f,
        val sz: Float = 100f
    )
    private data class CreatePrimitiveRequest(
        val shape: String,
        val name: String,
        val x: Float,
        val y: Float,
        val z: Float,
        val sx: Float,
        val sy: Float,
        val sz: Float,
        val rx: Float = 0f,
        val ry: Float = 0f,
        val rz: Float = 0f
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
        val decals: MutableList<Pair<ObjectRuntimeState, Decal>>,
        val models: MutableList<Pair<ObjectRuntimeState, ModelInstance>>,
        val loadedModels: MutableList<Model>,
        val pbrScenes: MutableList<Pair<ObjectRuntimeState, Scene>>,
        val sceneAssets: MutableList<SceneAsset>,
        var pbrManager: SceneManager?,
        var scriptEngine: ScriptEngine,
        val background: Color,
        val title: String,
        val pendingSpawns: ArrayDeque<SpawnModelRequest> = ArrayDeque(),
        val pendingRemoves: ArrayDeque<String> = ArrayDeque(),
        val pendingPrimitives: ArrayDeque<CreatePrimitiveRequest> = ArrayDeque(),
        val pendingColors: ArrayDeque<ColorObjectRequest> = ArrayDeque(),
        val pendingModelSwaps: ArrayDeque<SwapModelLookRequest> = ArrayDeque(),
        val texturesByName: Map<String, Texture> = emptyMap(),
        val customFonts: MutableMap<String, BitmapFont> = HashMap(),
        val failedFonts: MutableSet<String> = HashSet(),
        val scriptEngineFactory: ((List<ObjectRuntimeState>) -> ScriptEngine)? = null,
        var skyTexture: Texture? = null,
        var skySphereModel: Model? = null,
        var skySphereInstance: ModelInstance? = null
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
            try { skySphereModel?.dispose() } catch (_: Exception) {}
            skySphereModel = null
            skySphereInstance = null
            for (m in loadedModels) {
                try { m.dispose() } catch (_: Exception) {}
            }
        }
    }

    override fun pause() {
        current?.scriptEngine?.onAppPaused()
    }

    override fun create() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        layout = GlyphLayout()
        font = createFont()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        val shaderConfig = DefaultShader.Config().apply {
            numDirectionalLights = 4
            numPointLights = 8
            numSpotLights = 2
        }
        modelBatch = ModelBatch(DefaultShaderProvider(shaderConfig))
        val d1 = DirectionalLight().set(0.85f, 0.84f, 0.80f, -0.4f, -0.8f, -0.7f)
        val d2 = DirectionalLight().set(0.35f, 0.37f, 0.42f, 0.5f, 0.4f, 0.8f)
        defaultStdDirLights.clear()
        defaultStdDirLights.add(d1)
        defaultStdDirLights.add(d2)
        environment = Environment().apply {
            set(ColorAttribute(ColorAttribute.AmbientLight, 0.58f, 0.58f, 0.60f, 1f))
            add(d1)
            add(d2)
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
                scriptCamRotZ = 0f
                cameraFollowTarget = null
                cameraFollowMode = "third"
                touchRotateCamera = false
                touchCamAnglesActive = false
                touchCamPointerId = -1
                scriptTouchDown = false
                current?.dispose()
                current = uploadStagedScene(ready)
                current?.let { loaded ->
                    if (editorMode) initEditorSession(loaded)
                    else applySavedSceneCamera(loaded)
                }
                isLoading = false
                isSceneSwitching = false
            } else {
                ready.disposePixmaps()
            }
        }

        if (editorMode) {
            val r = current
            if (r != null && !isLoading) {
                processEditorCommands(r)
                if (editorSimulating) {
                    val dt = Gdx.graphics.deltaTime
                    val joystickConsumed = updateJoysticks(r)
                    val camRotatedByTouch = if (touchRotateCamera) updateTouchCameraRotation(r) else {
                        touchCamPointerId = -1
                        false
                    }
                    if (!joystickConsumed && !camRotatedByTouch && Gdx.input.justTouched()) {
                        scriptTouchDown = true
                        lastScriptTouchX = Gdx.input.x.toFloat()
                        lastScriptTouchY = Gdx.input.y.toFloat()
                        handleScriptTap(r, lastScriptTouchX, lastScriptTouchY)
                    } else if (scriptTouchDown && Gdx.input.isTouched) {
                        lastScriptTouchX = Gdx.input.x.toFloat()
                        lastScriptTouchY = Gdx.input.y.toFloat()
                    }
                    if (scriptTouchDown && !Gdx.input.isTouched) {
                        scriptTouchDown = false
                        handleScriptRelease(r, lastScriptTouchX, lastScriptTouchY)
                    }
                    pushTouchWorld(r)
                    r.scriptEngine.update(dt, worldW, worldH)
                    processPendingModelOps(r)
                    syncPbrVisibility(r)
                    applyRuntimeCamera(r)
                } else {
                    updateEditorInput(r)
                    if (editorCameraPreview) {
                        applyEditorPreviewCamera()
                    } else {
                        applyCameraTransform()
                    }
                    syncPbrVisibility(r)
                }
            }
            val bg = r?.background ?: Color(DEFAULT_BACKGROUND)
            Gdx.gl.glDepthMask(true)
            if (r != null && !isLoading && !editorSimulating && editorUiMode) {
                val frame = computeEditorUiFrame(r.scene.isVertical)
                // Тёмный фон вокруг превью-экрана (как у видеоплеера)
                Gdx.gl.glClearColor(0.07f, 0.075f, 0.09f, 1f)
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
                Gdx.gl.glEnable(GL20.GL_BLEND)
                Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

                val bbScaleX = Gdx.graphics.backBufferWidth.toFloat() / maxOf(worldW, 1f)
                val bbScaleY = Gdx.graphics.backBufferHeight.toFloat() / maxOf(worldH, 1f)
                val px = (frame.x * bbScaleX).roundToInt()
                val py = (frame.y * bbScaleY).roundToInt()
                val pw = (frame.w * bbScaleX).roundToInt().coerceAtLeast(1)
                val ph = (frame.h * bbScaleY).roundToInt().coerceAtLeast(1)

                Gdx.gl.glViewport(px, py, pw, ph)
                Gdx.gl.glScissor(px, py, pw, ph)
                Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST)
                Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)

                val savedVw = camera.viewportWidth
                val savedVh = camera.viewportHeight
                val savedFov = camera.fieldOfView
                val savedPosX = camera.position.x
                val savedPosY = camera.position.y
                val savedPosZ = camera.position.z
                val savedDirX = camera.direction.x
                val savedDirY = camera.direction.y
                val savedDirZ = camera.direction.z
                val savedUpX = camera.up.x
                val savedUpY = camera.up.y
                val savedUpZ = camera.up.z

                applyEditorUiPreviewCamera(frame.refW, frame.refH)
                drawWorld(r)
                if (GameMenuBridge.showHitboxes) {
                    SceneEditorRenderer.renderHitboxes(shapes, camera, r.allStates, editorIs3d)
                }

                camera.viewportWidth = savedVw
                camera.viewportHeight = savedVh
                camera.fieldOfView = savedFov
                camera.position.set(savedPosX, savedPosY, savedPosZ)
                camera.direction.set(savedDirX, savedDirY, savedDirZ)
                camera.up.set(savedUpX, savedUpY, savedUpZ)
                camera.update()

                Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST)
                uiViewport.apply()
                renderEditorUiOverlay(frame, r.scene.isVertical)
            } else {
                Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
                Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
                Gdx.gl.glEnable(GL20.GL_BLEND)
                Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
                if (r != null && (!isLoading || isSceneSwitching)) {
                    viewport.apply()
                    drawWorld(r)
                    if (GameMenuBridge.showHitboxes) {
                        SceneEditorRenderer.renderHitboxes(shapes, camera, r.allStates, editorIs3d)
                    }
                    if (!editorSimulating) {
                        SceneEditorRenderer.renderOverlay(
                            shapes = shapes,
                            editorViewCam = camera,
                            states = r.allStates,
                            sceneCam = editorCam,
                            is3d = editorIs3d,
                            isVertical = r.scene.isVertical,
                            selectedId = editorSelectedId,
                            tool = editorTool,
                            axis = editorAxis,
                            hideCamera = editorCameraPreview,
                            frameWorldW = worldW,
                            frameWorldH = worldH
                        )
                    } else {
                        uiViewport.apply()
                        drawUi(r.title)
                    }
                }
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
                scriptTouchDown = true
                lastScriptTouchX = Gdx.input.x.toFloat()
                lastScriptTouchY = Gdx.input.y.toFloat()
                handleScriptTap(r, lastScriptTouchX, lastScriptTouchY)
            } else if (scriptTouchDown && Gdx.input.isTouched) {
                lastScriptTouchX = Gdx.input.x.toFloat()
                lastScriptTouchY = Gdx.input.y.toFloat()
            }
            if (scriptTouchDown && !Gdx.input.isTouched) {
                scriptTouchDown = false
                if (!uiHandled && !freeCamera && !menuOpen) {
                    handleScriptRelease(r, lastScriptTouchX, lastScriptTouchY)
                }
            }
            pushTouchWorld(r)
            r.scriptEngine.update(Gdx.graphics.deltaTime, worldW, worldH)
            processPendingModelOps(r)
            syncPbrVisibility(r)
            if (!freeCamera) {
                applyRuntimeCamera(r)
            }
        }

        val bg = r?.background ?: Color(DEFAULT_BACKGROUND)
        Gdx.gl.glDepthMask(true)
        Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        if (r != null) {
            viewport.apply()
            drawWorld(r)
            if (GameMenuBridge.showHitboxes) {
                val is3dScene = r.scene.mode.equals("3d", ignoreCase = true) || r.models.isNotEmpty() || r.pbrScenes.isNotEmpty()
                SceneEditorRenderer.renderHitboxes(shapes, camera, r.allStates, is3dScene)
            }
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
            isLoading -> if (showLoadingText && !isSceneSwitching) "Загрузка проекта" else ""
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

        val pbrConfig = PBRShaderConfig().apply {
            numDirectionalLights = 4
            numPointLights = 8
            numSpotLights = 2
        }
        val manager = SceneManager(PBRShaderProvider(pbrConfig), DepthShaderProvider())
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
        defaultPbrDirLights.clear()
        defaultPbrDirLights.add(keyLight)
        defaultPbrDirLights.add(fillLight)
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
        listSupplier: (() -> List<LoadedScene>)? = null,
        isSceneSwitch: Boolean = false
    ) {
        val gen = ++loadGeneration
        isLoading = true
        isSceneSwitching = isSceneSwitch && current != null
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
                        gen, null, Color(DEFAULT_BACKGROUND), "Сцены не найдены",
                        emptyList(), emptyList(), HashMap(), 0L, 0, null
                    )
                )
                return@Thread
            }

            val background = parseColor(targetScene.background) ?: Color(DEFAULT_BACKGROUND)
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
                } else if (img == null && obj.modelFile == null && obj.primitive.isNotEmpty()) {
                    if (targetScene.mode.equals("3d", ignoreCase = true)) {
                        obj.modelTexture?.let { ensurePixmap(it) }
                        staged3d.add(Staged3d(obj, parsed = null, loadOnGl = true, error = null))
                    } else {
                        val pKey = "__prim__:${obj.primitive.lowercase()}"
                        if (!pixmaps.containsKey(pKey)) {
                            pixmaps[pKey] = createPrimitivePixmap(obj.primitive)
                        }
                        staged2d.add(Staged2d(obj, pKey))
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

        fun getOrUploadByKey(key: String, for3d: Boolean): Pair<Texture, Boolean>? {
            gpuCache[key]?.let { return it }
            val prepared = staged.pixmaps[key] ?: return null
            return try {
                val tex = createGpuTexture(prepared.pixmap, for3d)
                allTextures.add(tex)
                val pair = tex to prepared.hasAlpha
                gpuCache[key] = pair
                pair
            } catch (e: Exception) {
                Gdx.app?.error("YouBlock", "Texture upload failed: $key", e)
                null
            }
        }

        fun getOrUploadTexture(file: FileHandle, for3d: Boolean): Pair<Texture, Boolean>? =
            getOrUploadByKey(file.file().absolutePath, for3d)

        val allStates = ArrayList<ObjectRuntimeState>()
        val decals = ArrayList<Pair<Float, Pair<ObjectRuntimeState, Decal>>>()
        for ((idx, item) in staged.decals.withIndex()) {
            val pair = item.obj.image?.let { getOrUploadTexture(it, for3d = false) }
                ?: getOrUploadByKey(item.pixmapKey, for3d = false)
                ?: continue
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
                decal = decal,
                layerOrder = idx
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

        fun fitTransform(inst: ModelInstance, obj: SceneObject): Triple<Float, Vector3, Vector3> {
            inst.calculateBoundingBox(bb)
            if (bb.isValid) {
                bb.getDimensions(dim)
                bb.getCenter(center)
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                val k = MODEL_SIZE / maxDim * obj.scale
                val fitCenter = Vector3(center)
                val fitSize = Vector3(
                    (dim.x * k).coerceAtLeast(1f),
                    (dim.y * k).coerceAtLeast(1f),
                    (dim.z * k).coerceAtLeast(1f)
                )
                inst.transform.idt()
                    .translate(obj.x, obj.y, obj.z)
                    .scale(k, k, k)
                    .translate(-fitCenter.x, -fitCenter.y, -fitCenter.z)
                return Triple(k, fitCenter, fitSize)
            } else {
                inst.transform.idt().translate(obj.x, obj.y, obj.z).scale(obj.scale, obj.scale, obj.scale)
                val fallbackSize = MODEL_SIZE * obj.scale
                return Triple(obj.scale, Vector3(), Vector3(fallbackSize, fallbackSize, fallbackSize))
            }
        }

        for (item in staged.models) {
            val obj = item.obj
            val parsed = item.parsed
            val modelFile = obj.modelFile
            when {
                item.loadOnGl && modelFile == null && obj.primitive.isNotEmpty() -> {
                    val texPair = obj.modelTexture?.let { getOrUploadTexture(it, for3d = true) }
                    val model = buildPrimitiveModel(obj.primitive, texPair?.first, texPair?.second == true)
                    if (model != null) {
                        loadedModels.add(model)
                        val inst = ModelInstance(model)
                        val fitScale = 100f * obj.scale
                        val state = ObjectRuntimeState(
                            sceneObject = obj,
                            baseWidth = fitScale,
                            baseHeight = fitScale,
                            baseDepth = fitScale,
                            modelInstance = inst,
                            modelFitScale = fitScale
                        )
                        state.applyTransform()
                        allStates.add(state)
                        models.add(state to inst)
                    } else {
                        addErrorCube(obj, loadedModels, models, allStates)
                    }
                }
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
                                            m.set(FloatAttribute.createAlphaTest(0.45f))
                                        }
                                    }
                                }
                            }

                            val (fitK, fitCenter, fitSize) = fitTransform(pbrScene.modelInstance, obj)

                            // Автоматически запускаем первую встроенную анимацию, если она есть
                            val firstAnim = asset.scene.model.animations.firstOrNull()
                            if (firstAnim != null) {
                                pbrScene.animationController.setAnimation(firstAnim.id, -1)
                            }

                            val mgr = ensurePbrManager()
                            mgr.addScene(pbrScene)
                            val state = ObjectRuntimeState(
                                sceneObject = obj,
                                baseWidth = fitSize.x,
                                baseHeight = fitSize.y,
                                baseDepth = fitSize.z,
                                pbrScene = pbrScene,
                                pbrInManager = true,
                                modelFitScale = fitK,
                                modelCenter = fitCenter,
                                meshCollider = StaticMeshCollider.fromModelInstance(pbrScene.modelInstance)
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
                                            m.set(FloatAttribute.createAlphaTest(0.45f))
                                        }
                                    }
                                }
                            }

                            val inst = ModelInstance(model)
                            val (fitK, fitCenter, fitSize) = fitTransform(inst, obj)
                            val state = ObjectRuntimeState(
                                sceneObject = obj,
                                baseWidth = fitSize.x,
                                baseHeight = fitSize.y,
                                baseDepth = fitSize.z,
                                modelInstance = inst,
                                modelFitScale = fitK,
                                modelCenter = fitCenter,
                                meshCollider = StaticMeshCollider.fromModelInstance(inst)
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
                            baseWidth = (dimX * k).coerceAtLeast(1f),
                            baseHeight = (dimY * k).coerceAtLeast(1f),
                            baseDepth = (dimZ * k).coerceAtLeast(1f),
                            modelInstance = inst,
                            modelFitScale = k,
                            modelCenter = fitCenter,
                            meshCollider = StaticMeshCollider.fromParsedObj(parsed)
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

        var activeRenderRef: SceneRender? = null
        val scriptEngineFactory: (List<ObjectRuntimeState>) -> ScriptEngine = { engineObjects ->
            ScriptEngine(
            objects = engineObjects,
            lookTextures = lookTextures,
            soundFiles = scene.soundsByName,
            baseObjectSize = BASE_OBJECT_SIZE,
            onSwitchScene = { targetName -> switchSceneByName(targetName) },
            objectLooks = objectLooksMap,
            onSpawnModel = { modelName, mx, my, mz, rx, ry, rz, sx, sy, sz ->
                val render = activeRenderRef
                if (render != null) {
                    val template = render.scene.modelsByName.entries
                        .firstOrNull { it.key.equals(modelName, ignoreCase = true) }?.value
                        ?: render.scene.objects.firstOrNull { it.modelFile != null && it.name.equals(modelName, ignoreCase = true) }
                    val modelFile = template?.modelFile
                    if (template != null && modelFile != null) {
                        val spawnedObj = template.copy(
                            name = modelName,
                            x = mx,
                            y = my,
                            z = mz,
                            rotX = rx,
                            rotY = ry,
                            rotZ = rz,
                            scaleX = sx / 100f,
                            scaleY = sy / 100f,
                            scaleZ = sz / 100f
                        )
                        spawnModelRuntime(render, spawnedObj, modelFile)?.let { st ->
                            render.scriptEngine.onObjectSpawned(st)
                        }
                    }
                } else {
                    pendingSpawns.addLast(SpawnModelRequest(modelName, mx, my, mz, rx, ry, rz, sx, sy, sz))
                }
            },
            onCreatePrimitive = { shape, primName, px, py, pz, sx, sy, sz, rx, ry, rz ->
                val req = CreatePrimitiveRequest(shape, primName, px, py, pz, sx, sy, sz, rx, ry, rz)
                val render = activeRenderRef
                if (render != null) {
                    spawnPrimitiveRuntime(render, req)?.let { st ->
                        render.scriptEngine.onObjectSpawned(st)
                    }
                } else {
                    pendingPrimitives.addLast(req)
                }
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
                scriptCamRotZ = 0f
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
                if (touchRotateCamera) {
                    val followObj = activeRenderRef?.allStates?.firstOrNull {
                        it.name.equals(targetName, ignoreCase = true)
                    }
                    val yawDeg = if (followObj != null) {
                        if (followObj.customRotation) followObj.rotY else (90f - followObj.directionDeg)
                    } else 0f
                    if (viewMode == "first") {
                        touchCamYaw = yawDeg + 180f
                        touchCamPitch = 0f
                    } else {
                        val objYawRad = yawDeg * MathUtils.degreesToRadians
                        val fwdX = MathUtils.sin(objYawRad)
                        val fwdZ = MathUtils.cos(objYawRad)
                        val rightX = MathUtils.cos(objYawRad)
                        val rightZ = -MathUtils.sin(objYawRad)
                        val relX = if (viewMode == "second") {
                            fwdX * abs(oz) + rightX * ox
                        } else {
                            -fwdX * abs(oz) + rightX * ox
                        }
                        val relZ = if (viewMode == "second") {
                            fwdZ * abs(oz) + rightZ * ox
                        } else {
                            -fwdZ * abs(oz) + rightZ * ox
                        }
                        val d = kotlin.math.sqrt(relX * relX + oy * oy + relZ * relZ).coerceAtLeast(1f)
                        touchCamPitch = MathUtils.asin((oy / d).coerceIn(-1f, 1f)) * MathUtils.radiansToDegrees
                        touchCamYaw = MathUtils.atan2(relX, relZ) * MathUtils.radiansToDegrees
                    }
                    touchCamAnglesActive = true
                } else {
                    touchCamAnglesActive = false
                }
            },
            onCameraUnfollow = {
                if (cameraFollowTarget != null) {
                    scriptCamPos.set(camera.position)
                    scriptCamTarget.set(camera.position).add(camera.direction.x * 100f, camera.direction.y * 100f, camera.direction.z * 100f)
                    cameraFollowTarget = null
                    cameraFollowMode = "third"
                    touchCamAnglesActive = false
                    scriptCamRotZ = 0f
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
                scriptCamRotZ = 0f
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
            onSetSky = { mode, color, image ->
                activeRenderRef?.let { applySkySetting(it, mode, color, image) }
            },
            onCreatePointLight = { name, x, y, z, color, intensity, range ->
                val c = resolveScriptColor(color) ?: Color.WHITE
                upsertRuntimeLight(name, isDir = false, x = x, y = y, z = z, rotX = 0f, rotY = 0f, r = c.r, g = c.g, b = c.b, intensity = intensity, range = range, enabled = true)
            },
            onCreateDirLight = { name, x, y, z, rotX, rotY, color, intensity ->
                val c = resolveScriptColor(color) ?: Color.WHITE
                upsertRuntimeLight(name, isDir = true, x = x, y = y, z = z, rotX = rotX, rotY = rotY, r = c.r, g = c.g, b = c.b, intensity = intensity, range = 600f, enabled = true)
            },
            onSetAmbientLight = { color, intensity ->
                val c = resolveScriptColor(color) ?: Color.WHITE
                runtimeAmbientColor.set(c)
                runtimeAmbientIntensity = intensity.coerceIn(0f, 5f)
                applyAmbientToEnvironment()
            },
            onSetLightPos = { name, x, y, z ->
                runtimeLights[name.lowercase()]?.let { l ->
                    l.x = x; l.y = y; l.z = z
                    syncSingleLight(l)
                }
            },
            onSetLightColor = { name, color ->
                val c = resolveScriptColor(color) ?: return@ScriptEngine
                runtimeLights[name.lowercase()]?.let { l ->
                    l.r = c.r; l.g = c.g; l.b = c.b
                    syncSingleLight(l)
                }
            },
            onSetLightIntensity = { name, intensity, range ->
                runtimeLights[name.lowercase()]?.let { l ->
                    l.intensity = intensity.coerceIn(0f, 50f)
                    l.range = range.coerceIn(10f, 10000f)
                    syncSingleLight(l)
                }
            },
            onToggleLight = { name, enabled ->
                runtimeLights[name.lowercase()]?.let { l ->
                    l.enabled = enabled
                    syncSingleLight(l)
                }
            },
            onCloneObject = { source, cloneName ->
                activeRenderRef?.let { render -> cloneObjectRuntime(render, source, cloneName) }
            },
            sceneScripts = scene.sceneScripts
            )
        }
        val scriptEngine = scriptEngineFactory(allStates)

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

        val render = SceneRender(
            scene,
            allTextures,
            allStates,
            decals.sortedBy { it.first }.map { it.second }.toMutableList(),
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
            texturesByName,
            scriptEngineFactory = scriptEngineFactory
        )
        activeRenderRef = render
        return render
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
        camera.near = 2f
        camera.far = maxOf(dist * 15f, 9000f).coerceAtMost(12000f)
        if (editorMode) {
            if (editorCameraPreview) {
                applyEditorPreviewCamera()
            } else {
                camera.fieldOfView = FOV_DEG
                applyCameraTransform()
            }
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
        clearRuntimeLights()
        SceneEditorBridge.scriptBlockRefs.clear()
        populateEditorScriptObjects(r)
        populateEditorUiElements(r)

        editorIs3d = r.scene.mode.equals("3d", ignoreCase = true) ||
            r.models.isNotEmpty() ||
            r.pbrScenes.isNotEmpty()
        editorCam = r.scene.camera?.copy(isCustom = true) ?: if (editorIs3d) {
            SceneCameraData(x = 0f, y = 180f, z = 720f, rotX = -12f, rotY = 0f, rotZ = 0f, fov = FOV_DEG, zoom = 1f, isCustom = true)
        } else {
            SceneCameraData(x = 0f, y = 0f, z = worldH, rotX = 0f, rotY = 0f, rotZ = 0f, fov = FOV_DEG, zoom = 1f, isCustom = true)
        }
        applyEditorScriptTransforms(r)
        editorSelectedId = null
        editorTool = EditorToolMode.MOVE
        editorAxis = EditorAxisMode.ALL
        editorOrbitMode = false
        editorCameraPreview = false
        editorSimulating = false
        editorUiMode = false
        editorSelectedUiId = null
        resetEditorViewCamera()

        SceneEditorBridge.is3d = editorIs3d
        SceneEditorBridge.isVertical = r.scene.isVertical
        SceneEditorBridge.sceneName = r.scene.sceneName
        SceneEditorBridge.cameraSnapshot = editorCam
        SceneEditorBridge.selectedId = editorSelectedId
        SceneEditorBridge.tool = editorTool
        SceneEditorBridge.axis = editorAxis
        SceneEditorBridge.orbitMode = editorOrbitMode
        SceneEditorBridge.cameraPreview = editorCameraPreview
        SceneEditorBridge.simulating = editorSimulating
        SceneEditorBridge.uiEditMode = false
        SceneEditorBridge.selectedUiId = null
        SceneEditorBridge.uiElements = editorUiElements.values.toList()
        SceneEditorBridge.uiSnapshots.clear()
        for ((k, v) in editorUiElements) {
            SceneEditorBridge.uiSnapshots[k] = v
        }
        SceneEditorBridge.objectItems = r.allStates.map { st ->
            val label = if (st.isLightMarker) "💡 ${st.name}" else st.name
            st.sceneObject.id to label
        }
        SceneEditorBridge.transformSnapshots.clear()
        SceneEditorBridge.initialObjectSnapshots.clear()
        for (st in r.allStates) {
            val snap = stateToSnapshot(st)
            SceneEditorBridge.transformSnapshots[st.sceneObject.id] = snap
            if (!st.sceneObject.id.startsWith("__block__:")) {
                SceneEditorBridge.initialObjectSnapshots[st.sceneObject.id] = snap
            }
        }
        SceneEditorBridge.notifyHud()
    }

    /** Применяет стартовые блоки (when_started) всех объектов и скриптов сцены прямо в редакторе (2D и 3D). */
    private fun applyEditorScriptTransforms(r: SceneRender) {
        fun plainNum(raw: String?): Float? = raw?.trim()?.replace(',', '.')?.toFloatOrNull()
        val hatTypes = setOf(
            "when_started", "when_tapped", "when_released", "when_screen_tapped", "when_screen_released",
            "when_screen_held", "when_object_tapped", "when_object_released",
            "when_broadcast", "when_clone_started", "when_condition", "when_collides"
        )

        fun resolveTargets(owner: ObjectRuntimeState?, rawTarget: String): List<ObjectRuntimeState> {
            val t = rawTarget.trim()
            if (t.isEmpty() ||
                t.equals("себя", ignoreCase = true) ||
                t.equals("self", ignoreCase = true) ||
                t.equals("this", ignoreCase = true) ||
                t.equals("этот объект", ignoreCase = true)
            ) {
                return if (owner != null) listOf(owner) else emptyList()
            }
            return r.allStates.filter { it.name.equals(t, ignoreCase = true) }
        }

        fun runStartStack(owner: ObjectRuntimeState?, bricks: List<RuntimeBrick>) {
            var inStart = false
            var depth = 0
            for (brick in bricks) {
                if (brick.typeId in hatTypes) {
                    inStart = brick.typeId == "when_started" && !brick.frozen
                    depth = 0
                    continue
                }
                if (!inStart || brick.frozen) continue
                when (brick.typeId) {
                    "repeat", "forever", "if_cond", "if_else" -> {
                        depth++
                        continue
                    }
                    "end_loop", "end_if" -> {
                        if (depth > 0) depth--
                        continue
                    }
                }
                if (depth > 0) continue

                val targets = resolveTargets(owner, brick.str("target"))
                when (brick.typeId) {
                    "place_at" -> {
                        val x = plainNum(brick.params["x"])
                        val y = plainNum(brick.params["y"])
                        for (t in targets) {
                            if (x != null) t.x = x
                            if (y != null) t.y = y
                        }
                    }
                    "set_x" -> plainNum(brick.params["x"])?.let { v -> targets.forEach { it.x = v } }
                    "set_y" -> plainNum(brick.params["y"])?.let { v -> targets.forEach { it.y = v } }
                    "change_x" -> plainNum(brick.params["dx"])?.let { v -> targets.forEach { it.x += v } }
                    "change_y" -> plainNum(brick.params["dy"])?.let { v -> targets.forEach { it.y += v } }
                    "set_pos_3d" -> {
                        val x = plainNum(brick.params["x"])
                        val y = plainNum(brick.params["y"])
                        val z = plainNum(brick.params["z"])
                        for (t in targets) {
                            if (x != null) t.x = x
                            if (y != null) t.y = y
                            if (z != null) t.z = z
                        }
                    }
                    "change_pos_3d" -> {
                        val dx = plainNum(brick.params["dx"]) ?: 0f
                        val dy = plainNum(brick.params["dy"]) ?: 0f
                        val dz = plainNum(brick.params["dz"]) ?: 0f
                        targets.forEach { it.x += dx; it.y += dy; it.z += dz }
                    }
                    "point_direction" -> plainNum(brick.params["deg"])?.let { deg ->
                        targets.forEach { it.directionDeg = deg }
                    }
                    "turn_right" -> plainNum(brick.params["deg"])?.let { deg ->
                        targets.forEach { it.directionDeg += deg }
                    }
                    "turn_left" -> plainNum(brick.params["deg"])?.let { deg ->
                        targets.forEach { it.directionDeg -= deg }
                    }
                    "set_rotation_3d" -> {
                        val rx = plainNum(brick.params["rx"])
                        val ry = plainNum(brick.params["ry"])
                        val rz = plainNum(brick.params["rz"])
                        if (rx != null || ry != null || rz != null) {
                            for (t in targets) {
                                t.customRotation = true
                                if (rx != null) t.rotX = rx
                                if (ry != null) t.rotY = ry
                                if (rz != null) t.rotZ = rz
                            }
                        }
                    }
                    "rotate_3d" -> {
                        val rx = plainNum(brick.params["rx"]) ?: 0f
                        val ry = plainNum(brick.params["ry"]) ?: 0f
                        val rz = plainNum(brick.params["rz"]) ?: 0f
                        targets.forEach {
                            it.customRotation = true
                            it.rotX += rx; it.rotY += ry; it.rotZ += rz
                        }
                    }
                    "rotate_x" -> plainNum(brick.params["deg"])?.let { d -> targets.forEach { it.customRotation = true; it.rotX += d } }
                    "rotate_y" -> plainNum(brick.params["deg"])?.let { d -> targets.forEach { it.customRotation = true; it.rotY += d } }
                    "rotate_z" -> plainNum(brick.params["deg"])?.let { d -> targets.forEach { it.customRotation = true; it.rotZ += d } }
                    "set_size" -> plainNum(brick.params["size"])?.let { s ->
                        val clamped = s.coerceIn(1f, 2000f)
                        targets.forEach { it.scalePercent = clamped }
                    }
                    "change_size" -> plainNum(brick.params["delta"])?.let { d ->
                        targets.forEach { it.scalePercent = (it.scalePercent + d).coerceIn(1f, 2000f) }
                    }
                    "set_scale_xyz", "set_object_size" -> {
                        val sx = plainNum(brick.params["sx"])?.coerceIn(1f, 5000f)
                        val sy = plainNum(brick.params["sy"])?.coerceIn(1f, 5000f)
                        val sz = plainNum(brick.params["sz"])?.coerceIn(1f, 5000f)
                        for (t in targets) {
                            if (sx != null) t.scaleXPercent = sx
                            if (sy != null) t.scaleYPercent = sy
                            if (sz != null) t.scaleZPercent = sz
                        }
                    }
                    "change_scale_xyz" -> {
                        val dx = plainNum(brick.params["dx"]) ?: 0f
                        val dy = plainNum(brick.params["dy"]) ?: 0f
                        val dz = plainNum(brick.params["dz"]) ?: 0f
                        for (t in targets) {
                            t.scaleXPercent = (t.scaleXPercent + dx).coerceIn(1f, 5000f)
                            t.scaleYPercent = (t.scaleYPercent + dy).coerceIn(1f, 5000f)
                            t.scaleZPercent = (t.scaleZPercent + dz).coerceIn(1f, 5000f)
                        }
                    }
                    "set_layer" -> plainNum(brick.params["layer"])?.toInt()?.let { lv ->
                        targets.forEach { it.layer = lv }
                    }
                    "change_layer" -> plainNum(brick.params["delta"])?.toInt()?.let { dv ->
                        targets.forEach { it.layer += dv }
                    }
                    "go_to_front_layer" -> {
                        val maxL = r.allStates.maxOfOrNull { it.layer } ?: 0
                        targets.forEach { it.layer = maxL + 1 }
                    }
                    "go_to_back_layer" -> {
                        val minL = r.allStates.minOfOrNull { it.layer } ?: 0
                        targets.forEach { it.layer = minL - 1 }
                    }
                    "show" -> targets.forEach { it.visible = true }
                    "hide" -> targets.forEach { it.visible = false }
                    "set_transparency" -> plainNum(brick.params["alpha"])?.let { a ->
                        val clamped = a.coerceIn(0f, 100f)
                        targets.forEach { it.transparencyPercent = clamped }
                    }
                    "change_transparency" -> plainNum(brick.params["delta"])?.let { d ->
                        targets.forEach { it.transparencyPercent = (it.transparencyPercent + d).coerceIn(0f, 100f) }
                    }
                    "set_brightness" -> plainNum(brick.params["brightness"])?.let { br ->
                        val clamped = br.coerceIn(0f, 200f)
                        targets.forEach { it.brightnessPercent = clamped }
                    }
                    "change_brightness" -> plainNum(brick.params["delta"])?.let { d ->
                        targets.forEach { it.brightnessPercent = (it.brightnessPercent + d).coerceIn(0f, 200f) }
                    }
                    "enable_physics" -> {
                        val mode = brick.str("type").trim().lowercase()
                        val isStatic = mode.contains("стат") || mode.contains("static")
                        targets.forEach {
                            it.physicsEnabled = true
                            it.isStaticBody = isStatic
                        }
                    }
                    "disable_physics" -> targets.forEach { it.physicsEnabled = false }
                    "set_object_color" -> {
                        val col = resolveScriptColor(brick.str("color"))
                        if (col != null) {
                            for (t in targets) {
                                t.setBaseColor(col.r, col.g, col.b)
                            }
                        }
                    }
                    "set_camera_pos" -> if (editorIs3d) {
                        val cx = plainNum(brick.params["x"])
                        val cy = plainNum(brick.params["y"])
                        val cz = plainNum(brick.params["z"])
                        if (cx != null || cy != null || cz != null) {
                            editorCam = editorCam.copy(
                                x = cx ?: editorCam.x,
                                y = cy ?: editorCam.y,
                                z = cz ?: editorCam.z,
                                isCustom = true
                            )
                        }
                    }
                    "set_camera_fov" -> plainNum(brick.params["fov"])?.let { fov ->
                        editorCam = editorCam.copy(fov = fov.coerceIn(15f, 120f), isCustom = true)
                    }
                    "set_sky" -> {
                        applySkySetting(
                            r,
                            brick.str("mode", "цвет"),
                            brick.str("color", "небо"),
                            brick.str("image")
                        )
                    }
                    "set_ambient_light" -> {
                        val c = resolveScriptColor(brick.str("color", "белый")) ?: Color.WHITE
                        runtimeAmbientColor.set(c)
                        runtimeAmbientIntensity = (plainNum(brick.params["intensity"]) ?: 0.55f).coerceIn(0f, 5f)
                        applyAmbientToEnvironment()
                    }
                }
            }
        }

        for (st in r.allStates) {
            if (!st.sceneObject.id.startsWith("__block__:") && st.sceneObject.scripts.isNotEmpty()) {
                runStartStack(st, st.sceneObject.scripts)
            }
        }
        for (sf in r.scene.sceneScripts) {
            if (sf.bricks.isNotEmpty()) {
                runStartStack(null, sf.bricks)
            }
        }
        for (st in r.allStates) {
            st.applyTransform()
        }
    }

    private fun startEditorSimulation(r: SceneRender) {
        if (editorSimulating) return
        editorPreSimCam = editorCam
        editorPreSimSkyTex = r.skyTexture
        editorPreSimBg.set(r.background)
        editorPreSimSnapshots = r.allStates.map { st ->
            EditorPreSimObject(
                state = st,
                x = st.x, y = st.y, z = st.z,
                rotX = st.rotX, rotY = st.rotY, rotZ = st.rotZ,
                scalePercent = st.scalePercent,
                scaleXPercent = st.scaleXPercent,
                scaleYPercent = st.scaleYPercent,
                scaleZPercent = st.scaleZPercent,
                directionDeg = st.directionDeg,
                customRotation = st.customRotation,
                visible = st.visible,
                transparencyPercent = st.transparencyPercent,
                brightnessPercent = st.brightnessPercent,
                layer = st.layer,
                physicsEnabled = st.physicsEnabled,
                isStaticBody = st.isStaticBody,
                speechText = st.speechText,
                overlayText = st.overlayText,
                overlayTextVisible = st.overlayTextVisible,
                overlayTextUseCustomPos = st.overlayTextUseCustomPos,
                overlayTextX = st.overlayTextX,
                overlayTextY = st.overlayTextY,
                overlayTextSize = st.overlayTextSize,
                overlayTextFont = st.overlayTextFont,
                modelPair = r.models.firstOrNull { it.first === st },
                pbrPair = r.pbrScenes.firstOrNull { it.first === st }
            )
        }
        // Скрываем синтетические превью-объекты, чтобы блоки create_primitive/spawn_model не создали дубликаты
        val realStates = ArrayList<ObjectRuntimeState>()
        for (st in r.allStates) {
            if (st.sceneObject.id.startsWith("__block__:")) {
                st.visible = false
            } else {
                st.physicsEnabled = false
                st.vx = 0f; st.vy = 0f; st.vz = 0f
                realStates.add(st)
            }
        }
        syncPbrVisibility(r)

        r.pendingSpawns.clear()
        r.pendingRemoves.clear()
        r.pendingPrimitives.clear()
        r.pendingColors.clear()
        r.pendingModelSwaps.clear()

        scriptCamActive = false
        scriptCamFov = FOV_DEG
        scriptCamRotZ = 0f
        cameraFollowTarget = null
        cameraFollowMode = "third"
        touchRotateCamera = false
        touchCamAnglesActive = false
        touchCamPointerId = -1

        editorPreSimLights = runtimeLights.values.map { it.copy(stdPoint = null, stdDir = null, pbrPoint = null, pbrDir = null) }
        editorPreSimAmbientColor = Color(runtimeAmbientColor)
        editorPreSimAmbientIntensity = runtimeAmbientIntensity
        clearRuntimeLights()

        if (editorUiMode) {
            editorUiMode = false
            SceneEditorBridge.uiEditMode = false
        }

        // Применяем текущую камеру редактора как стартовую камеру теста
        editorSavedBaseEngine = r.scriptEngine
        val simEngine = r.scriptEngineFactory?.invoke(realStates)
        if (simEngine != null) {
            r.scriptEngine = simEngine
            simEngine.start()
        }
        applyEditorPreviewCamera()
        scriptCamPos.set(camera.position)
        scriptCamTarget.set(camera.position).mulAdd(camera.direction, 400f)
        scriptCamFov = camera.fieldOfView
        scriptCamRotZ = editorCam.rotZ
        scriptCamActive = true
        touchCamYaw = editorCam.rotY
        touchCamPitch = (-editorCam.rotX).coerceIn(-85f, 85f)
        touchCamAnglesActive = editorIs3d

        editorSimulating = true
        SceneEditorBridge.simulating = true
        SceneEditorBridge.notifyHud()
    }

    private fun stopEditorSimulation(r: SceneRender) {
        if (!editorSimulating) return
        editorSimulating = false
        SceneEditorBridge.simulating = false

        val simEngine = r.scriptEngine
        if (simEngine !== editorSavedBaseEngine) {
            simEngine.dispose()
        }
        editorSavedBaseEngine?.let { r.scriptEngine = it }
        editorSavedBaseEngine = null

        GameMenuBridge.clearOverlays()
        r.pendingSpawns.clear()
        r.pendingRemoves.clear()
        r.pendingPrimitives.clear()
        r.pendingColors.clear()
        r.pendingModelSwaps.clear()

        // Удаляем динамически созданные во время теста объекты
        val kept = editorPreSimSnapshots.map { it.state }.toHashSet()
        for (st in r.allStates) {
            if (st !in kept) {
                st.pbrScene?.let { ps ->
                    if (st.pbrInManager) {
                        try { r.pbrManager?.removeScene(ps) } catch (_: Exception) {}
                        st.pbrInManager = false
                    }
                }
            }
        }
        r.allStates.clear()
        r.models.clear()
        r.pbrScenes.clear()
        for (snap in editorPreSimSnapshots) {
            val st = snap.state
            st.x = snap.x; st.y = snap.y; st.z = snap.z
            st.rotX = snap.rotX; st.rotY = snap.rotY; st.rotZ = snap.rotZ
            st.scalePercent = snap.scalePercent
            st.scaleXPercent = snap.scaleXPercent
            st.scaleYPercent = snap.scaleYPercent
            st.scaleZPercent = snap.scaleZPercent
            st.directionDeg = snap.directionDeg
            st.customRotation = snap.customRotation
            st.visible = snap.visible
            st.transparencyPercent = snap.transparencyPercent
            st.brightnessPercent = snap.brightnessPercent
            st.layer = snap.layer
            st.physicsEnabled = snap.physicsEnabled
            st.isStaticBody = snap.isStaticBody
            st.vx = 0f; st.vy = 0f; st.vz = 0f
            st.speechText = snap.speechText
            st.overlayText = snap.overlayText
            st.overlayTextVisible = snap.overlayTextVisible
            st.overlayTextUseCustomPos = snap.overlayTextUseCustomPos
            st.overlayTextX = snap.overlayTextX
            st.overlayTextY = snap.overlayTextY
            st.overlayTextSize = snap.overlayTextSize
            st.overlayTextFont = snap.overlayTextFont
            st.applyTransform()
            r.allStates.add(st)
            snap.modelPair?.let { r.models.add(it) }
            snap.pbrPair?.let { r.pbrScenes.add(it) }
        }
        editorPreSimSnapshots = emptyList()
        r.skyTexture = editorPreSimSkyTex
        r.background.set(editorPreSimBg)
        clearRuntimeLights()
        runtimeAmbientColor.set(editorPreSimAmbientColor)
        runtimeAmbientIntensity = editorPreSimAmbientIntensity
        applyAmbientToEnvironment()
        for (l in editorPreSimLights) {
            upsertRuntimeLight(l.name, l.isDir, l.x, l.y, l.z, l.rotX, l.rotY, l.r, l.g, l.b, l.intensity, l.range, l.enabled)
        }
        editorPreSimLights = emptyList()
        syncPbrVisibility(r)

        editorCam = editorPreSimCam
        SceneEditorBridge.cameraSnapshot = editorCam
        scriptCamActive = false
        cameraFollowTarget = null
        touchRotateCamera = false
        touchCamAnglesActive = false
        touchCamPointerId = -1
        if (editorCameraPreview) {
            applyEditorPreviewCamera()
        } else {
            camera.fieldOfView = FOV_DEG
            applyCameraTransform()
        }
        SceneEditorBridge.notifyHud()
    }

    private fun populateEditorScriptObjects(r: SceneRender) {
        fun plainNum(raw: String?): Float? = raw?.trim()?.replace(',', '.')?.toFloatOrNull()

        val sources = ArrayList<Pair<String, List<RuntimeBrick>>>()
        for (obj in r.scene.objects) {
            if (obj.scriptsFilePath.isNotEmpty() && obj.scripts.isNotEmpty()) {
                sources.add(obj.scriptsFilePath to obj.scripts)
            }
        }
        for (sf in r.scene.sceneScripts) {
            if (sf.scriptsFilePath.isNotEmpty() && sf.bricks.isNotEmpty()) {
                sources.add(sf.scriptsFilePath to sf.bricks)
            }
        }

        for ((scriptsPath, bricks) in sources) {
            for ((idx, brick) in bricks.withIndex()) {
                if (brick.frozen) continue
                val synthId = "__block__:${scriptsPath}:${brick.id.ifEmpty { idx.toString() }}"
                if (r.allStates.any { it.sceneObject.id == synthId }) continue

                val spawned: Pair<ObjectRuntimeState, String>? = when (brick.typeId) {
                    "create_primitive" -> {
                        val shape = brick.str("shape", "квадрат").trim()
                        val primName = brick.str("name", "фигура1").trim().ifEmpty { "фигура1" }
                        val req = CreatePrimitiveRequest(
                            shape = shape,
                            name = primName,
                            x = plainNum(brick.params["x"]) ?: 0f,
                            y = plainNum(brick.params["y"]) ?: 0f,
                            z = plainNum(brick.params["z"]) ?: 0f,
                            sx = (plainNum(brick.params["sx"]) ?: 100f).coerceIn(1f, 5000f),
                            sy = (plainNum(brick.params["sy"]) ?: 100f).coerceIn(1f, 5000f),
                            sz = (plainNum(brick.params["sz"]) ?: 100f).coerceIn(1f, 5000f),
                            rx = plainNum(brick.params["rotX"]) ?: 0f,
                            ry = plainNum(brick.params["rotY"]) ?: 0f,
                            rz = plainNum(brick.params["rotZ"]) ?: 0f
                        )
                        spawnPrimitiveRuntime(r, req, customId = synthId)?.let { it to primName }
                    }
                    "spawn_model" -> {
                        val modelName = brick.str("model").trim()
                        if (modelName.isEmpty()) continue
                        val template = r.scene.modelsByName.entries
                            .firstOrNull { it.key.equals(modelName, ignoreCase = true) }?.value
                            ?: r.scene.objects.firstOrNull { it.modelFile != null && it.name.equals(modelName, ignoreCase = true) }
                        val modelFile = template?.modelFile ?: continue
                        val spawnedObj = template.copy(
                            id = synthId,
                            name = modelName,
                            x = plainNum(brick.params["x"]) ?: 0f,
                            y = plainNum(brick.params["y"]) ?: 0f,
                            z = plainNum(brick.params["z"]) ?: 0f,
                            rotX = plainNum(brick.params["rotX"]) ?: 0f,
                            rotY = plainNum(brick.params["rotY"]) ?: 0f,
                            rotZ = plainNum(brick.params["rotZ"]) ?: 0f,
                            scaleX = (plainNum(brick.params["sx"]) ?: 100f).coerceIn(1f, 5000f) / 100f,
                            scaleY = (plainNum(brick.params["sy"]) ?: 100f).coerceIn(1f, 5000f) / 100f,
                            scaleZ = (plainNum(brick.params["sz"]) ?: 100f).coerceIn(1f, 5000f) / 100f
                        )
                        spawnModelRuntime(r, spawnedObj, modelFile)?.let { it to modelName }
                    }
                    "create_point_light", "create_dir_light" -> {
                        val isDir = brick.typeId == "create_dir_light"
                        val lName = brick.str("name", if (isDir) "солнце1" else "свет1").trim()
                            .ifEmpty { if (isDir) "солнце1" else "свет1" }
                        var lx = plainNum(brick.params["x"]) ?: 0f
                        var ly = plainNum(brick.params["y"]) ?: if (isDir) 320f else 220f
                        var lz = plainNum(brick.params["z"]) ?: if (isDir) 0f else 180f
                        var lrx = plainNum(brick.params["rotX"]) ?: -45f
                        var lry = plainNum(brick.params["rotY"]) ?: -30f
                        var lCol = resolveScriptColor(brick.str("color", "белый")) ?: Color.WHITE
                        var lInt = (plainNum(brick.params["intensity"]) ?: if (isDir) 1.2f else 1.5f).coerceIn(0f, 50f)
                        var lRange = (plainNum(brick.params["range"]) ?: 600f).coerceIn(10f, 10000f)
                        var lEnabled = true
                        for (other in bricks) {
                            if (other.frozen) continue
                            if (!other.str("name").trim().equals(lName, ignoreCase = true)) continue
                            when (other.typeId) {
                                "set_light_pos" -> {
                                    plainNum(other.params["x"])?.let { lx = it }
                                    plainNum(other.params["y"])?.let { ly = it }
                                    plainNum(other.params["z"])?.let { lz = it }
                                }
                                "set_light_color" -> resolveScriptColor(other.str("color"))?.let { lCol = it }
                                "set_light_intensity" -> {
                                    plainNum(other.params["intensity"])?.let { lInt = it.coerceIn(0f, 50f) }
                                    plainNum(other.params["range"])?.let { lRange = it.coerceIn(10f, 10000f) }
                                }
                                "toggle_light" -> {
                                    val mode = other.str("mode").trim().lowercase()
                                    lEnabled = !(mode.contains("выкл") || mode == "off" || mode == "false" || mode == "0")
                                }
                            }
                        }
                        val lightObj = SceneObject(
                            name = lName,
                            image = null,
                            x = lx, y = ly, z = lz,
                            id = synthId,
                            rotX = lrx, rotY = lry, rotZ = 0f,
                            scaleX = 1f, scaleY = 1f, scaleZ = 1f
                        )
                        val st = ObjectRuntimeState(
                            sceneObject = lightObj,
                            baseWidth = 60f,
                            baseHeight = 60f,
                            baseDepth = 60f,
                            isLightMarker = true,
                            lightType = if (isDir) "dir" else "point",
                            lightColorR = lCol.r,
                            lightColorG = lCol.g,
                            lightColorB = lCol.b,
                            lightIntensity = lInt,
                            lightRange = lRange,
                            lightEnabled = lEnabled,
                            customRotation = true
                        )
                        r.allStates.add(st)
                        upsertRuntimeLight(lName, isDir, lx, ly, lz, lrx, lry, lCol.r, lCol.g, lCol.b, lInt, lRange, lEnabled)
                        SceneEditorBridge.scriptBlockRefs[synthId] = ScriptBlockRef(
                            scriptsFilePath = scriptsPath,
                            blockId = brick.id,
                            blockIndex = idx,
                            blockType = brick.typeId,
                            targetName = lName,
                            initialTransform = stateToSnapshot(st)
                        )
                        null
                    }
                    else -> null
                }

                if (spawned != null) {
                    val (st, targetName) = spawned
                    // Применяем сопутствующие блоки размера, поворота и цвета из того же файла для точного превью
                    for (other in bricks) {
                        if (other.frozen) continue
                        val otherTarget = other.str("target").trim()
                        if (!otherTarget.equals(targetName, ignoreCase = true)) continue
                        when (other.typeId) {
                            "set_object_size" -> {
                                plainNum(other.params["sx"])?.let { st.scaleXPercent = it.coerceIn(1f, 5000f) }
                                plainNum(other.params["sy"])?.let { st.scaleYPercent = it.coerceIn(1f, 5000f) }
                                plainNum(other.params["sz"])?.let { st.scaleZPercent = it.coerceIn(1f, 5000f) }
                            }
                            "set_rotation_3d" -> {
                                val rx = plainNum(other.params["rx"])
                                val ry = plainNum(other.params["ry"])
                                val rz = plainNum(other.params["rz"])
                                if (rx != null || ry != null || rz != null) {
                                    st.customRotation = true
                                    if (rx != null) st.rotX = rx
                                    if (ry != null) st.rotY = ry
                                    if (rz != null) st.rotZ = rz
                                }
                            }
                            "set_object_color" -> {
                                val col = resolveScriptColor(other.str("color"))
                                if (col != null) {
                                    st.modelInstance?.materials?.forEach { m ->
                                        m.set(ColorAttribute.createDiffuse(col))
                                    }
                                    st.pbrScene?.modelInstance?.materials?.forEach { m ->
                                        m.set(PBRColorAttribute.createBaseColorFactor(col))
                                    }
                                }
                            }
                        }
                    }
                    st.applyTransform()
                    SceneEditorBridge.scriptBlockRefs[synthId] = ScriptBlockRef(
                        scriptsFilePath = scriptsPath,
                        blockId = brick.id,
                        blockIndex = idx,
                        blockType = brick.typeId,
                        targetName = targetName,
                        initialTransform = stateToSnapshot(st)
                    )
                }
            }
        }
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

    private fun stateToSnapshot(st: ObjectRuntimeState): EditorTransformSnapshot {
        val uniform = (st.scalePercent / 100f).coerceAtLeast(0.01f)
        return EditorTransformSnapshot(
            x = st.x,
            y = st.y,
            z = st.z,
            rotX = st.rotX,
            rotY = if (st.customRotation) st.rotY else 0f,
            rotZ = st.rotZ,
            scaleX = ((st.scaleXPercent / 100f) * uniform).coerceAtLeast(0.01f),
            scaleY = ((st.scaleYPercent / 100f) * uniform).coerceAtLeast(0.01f),
            scaleZ = ((st.scaleZPercent / 100f) * uniform).coerceAtLeast(0.01f),
            rotation2d = 90f - st.directionDeg,
            layer = st.layer
        )
    }

    private fun applySnapshotToState(st: ObjectRuntimeState, t: EditorTransformSnapshot) {
        st.x = t.x
        st.y = t.y
        st.z = t.z
        st.rotX = t.rotX
        st.rotY = t.rotY
        st.rotZ = t.rotZ
        st.scalePercent = 100f
        st.scaleXPercent = t.scaleX.coerceAtLeast(0.01f) * 100f
        st.scaleYPercent = t.scaleY.coerceAtLeast(0.01f) * 100f
        st.scaleZPercent = t.scaleZ.coerceAtLeast(0.01f) * 100f
        st.layer = t.layer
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
                is SceneEditorBridge.Command.SetCameraPreview -> {
                    editorCameraPreview = cmd.enabled
                    SceneEditorBridge.cameraPreview = cmd.enabled
                    if (cmd.enabled) {
                        applyEditorPreviewCamera()
                    } else {
                        camera.fieldOfView = FOV_DEG
                        applyCameraTransform()
                    }
                    changed = true
                }
                is SceneEditorBridge.Command.SetSimulating -> {
                    if (cmd.enabled) startEditorSimulation(r) else stopEditorSimulation(r)
                    changed = true
                }
                is SceneEditorBridge.Command.AimCameraAtCenter -> {
                    val target = if (r.allStates.isNotEmpty()) {
                        var sx = 0f; var sy = 0f; var sz = 0f
                        for (st in r.allStates) { sx += st.x; sy += st.y; sz += st.z }
                        val inv = 1f / r.allStates.size
                        Vector3(sx * inv, sy * inv, sz * inv)
                    } else {
                        Vector3.Zero
                    }
                    val dx = target.x - editorCam.x
                    val dy = target.y - editorCam.y
                    val dz = target.z - editorCam.z
                    val horiz = kotlin.math.sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                    val newPitch = (MathUtils.atan2(dy, horiz) * MathUtils.radiansToDegrees).coerceIn(-85f, 85f)
                    val newYaw = MathUtils.atan2(-dx, -dz) * MathUtils.radiansToDegrees
                    editorCam = editorCam.copy(rotX = newPitch, rotY = newYaw, rotZ = 0f, isCustom = true)
                    SceneEditorBridge.cameraSnapshot = editorCam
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
                        if (st.isLightMarker) syncLightMarkerToRuntime(st)
                        SceneEditorBridge.transformSnapshots[cmd.id] = stateToSnapshot(st)
                    }
                }
                is SceneEditorBridge.Command.SetUiEditMode -> {
                    editorUiMode = cmd.enabled
                    SceneEditorBridge.uiEditMode = cmd.enabled
                    if (cmd.enabled) {
                        editorSelectedId = null
                        SceneEditorBridge.selectedId = null
                        editorCameraPreview = false
                        SceneEditorBridge.cameraPreview = false
                        if (editorSelectedUiId == null) {
                            editorSelectedUiId = editorUiElements.keys.firstOrNull()
                            SceneEditorBridge.selectedUiId = editorSelectedUiId
                        }
                    }
                    changed = true
                }
                is SceneEditorBridge.Command.SelectUi -> {
                    editorSelectedUiId = cmd.id
                    SceneEditorBridge.selectedUiId = cmd.id
                    changed = true
                }
                is SceneEditorBridge.Command.UpdateUiElement -> {
                    editorUiElements[cmd.id]?.let { prev ->
                        val updated = prev.copy(
                            x = cmd.x,
                            y = cmd.y,
                            w = cmd.w.coerceIn(40f, 1600f),
                            h = cmd.h.coerceIn(30f, 1200f),
                            size = cmd.size.coerceIn(8f, 500f)
                        )
                        editorUiElements[cmd.id] = updated
                        SceneEditorBridge.uiSnapshots[cmd.id] = updated
                        SceneEditorBridge.uiElements = editorUiElements.values.toList()
                    }
                }
                is SceneEditorBridge.Command.ResetView -> {
                    editorCameraPreview = false
                    SceneEditorBridge.cameraPreview = false
                    camera.fieldOfView = FOV_DEG
                    resetEditorViewCamera()
                    changed = true
                }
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
                    if (editorUiMode) {
                        val selUi = editorSelectedUiId
                        if (selUi != null) {
                            val frame = computeEditorUiFrame(r.scene.isVertical)
                            val invScale = 1f / (density * frame.scale.coerceAtLeast(0.05f))
                            editorUiElements[selUi]?.let { prev ->
                                val updated = prev.copy(
                                    x = prev.x + dx * invScale,
                                    y = prev.y - dy * invScale
                                )
                                editorUiElements[selUi] = updated
                                SceneEditorBridge.uiSnapshots[selUi] = updated
                                SceneEditorBridge.uiElements = editorUiElements.values.toList()
                                val now = System.currentTimeMillis()
                                if (now - edLastHudNotifyMs >= 32L) {
                                    edLastHudNotifyMs = now
                                    SceneEditorBridge.notifyHud()
                                }
                            }
                        }
                    } else {
                        val selId = editorSelectedId
                        if (editorCameraPreview && (editorOrbitMode || selId == null || selId == SceneEditorBridge.CAMERA_ID)) {
                            if (editorIs3d) {
                                val rotSpeed = 0.28f / density
                                editorCam = editorCam.copy(
                                    rotY = editorCam.rotY - dx * rotSpeed,
                                    rotX = (editorCam.rotX - dy * rotSpeed).coerceIn(-85f, 85f),
                                    isCustom = true
                                )
                            } else {
                                val z = editorCam.zoom.coerceIn(0.1f, 10f)
                                val panFactor = (1f / z) / density
                                editorCam = editorCam.copy(
                                    x = editorCam.x - dx * panFactor,
                                    y = editorCam.y + dy * panFactor,
                                    isCustom = true
                                )
                            }
                            SceneEditorBridge.cameraSnapshot = editorCam
                            val now = System.currentTimeMillis()
                            if (now - edLastHudNotifyMs >= 32L) {
                                edLastHudNotifyMs = now
                                SceneEditorBridge.notifyHud()
                            }
                        } else if (editorOrbitMode || selId == null) {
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
                }
                edPrevX = x0; edPrevY = y0
            }
            edPrevPinch = -1f
        } else {
            if (edTouching0 && !edTouching1 && !edMoved) {
                if (editorUiMode) {
                    touch.set(edDownX, edDownY, 0f)
                    uiViewport.unproject(touch)
                    val frame = computeEditorUiFrame(r.scene.isVertical)
                    val fx = (touch.x - (frame.x + frame.w * 0.5f)) / frame.scale.coerceAtLeast(0.05f)
                    val fy = (touch.y - (frame.y + frame.h * 0.5f)) / frame.scale.coerceAtLeast(0.05f)
                    val pickedUi = pickEditorUi(fx, fy)
                    editorSelectedUiId = pickedUi
                    SceneEditorBridge.selectedUiId = pickedUi
                    SceneEditorBridge.notifyHud()
                } else {
                    // Короткий тап: выбираем объект/свет/камеру или снимаем выделение по клику в пустое место
                    val picked = if (editorIs3d) {
                        val ray = camera.getPickRay(edDownX, edDownY)
                        SceneEditorRenderer.pick3d(ray, r.allStates, editorCam)
                    } else {
                        val ray = camera.getPickRay(edDownX, edDownY)
                        if (abs(ray.direction.z) > 0.0001f) {
                            val t = -ray.origin.z / ray.direction.z
                            val wx = ray.origin.x + ray.direction.x * t
                            val wy = ray.origin.y + ray.direction.y * t
                            SceneEditorRenderer.pick2d(wx, wy, r.allStates, editorCam, r.scene.isVertical, camDist, worldH, frameWorldW = worldW, frameWorldH = worldH)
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
                        EditorAxisMode.X -> c.copy(rotX = (c.rotX - dyDp * 0.45f).coerceIn(-85f, 85f))
                        EditorAxisMode.Z -> c.copy(rotZ = c.rotZ + dxDp * 0.45f)
                        else -> c.copy(rotY = c.rotY - dxDp * 0.45f, rotX = (c.rotX - dyDp * 0.35f).coerceIn(-85f, 85f))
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
                    val deltaDp = when (editorAxis) {
                        EditorAxisMode.X -> dxDp
                        EditorAxisMode.Y, EditorAxisMode.Z -> -dyDp
                        EditorAxisMode.ALL -> if (abs(dxDp) >= abs(dyDp)) dxDp else -dyDp
                    }
                    val mult = (1f + deltaDp * 0.006f).coerceIn(0.85f, 1.15f)
                    val uniform = (st.scalePercent / 100f).coerceAtLeast(0.01f)
                    val minPct = 5f / uniform
                    val maxPct = 2000f / uniform
                    when (editorAxis) {
                        EditorAxisMode.X -> st.scaleXPercent = (st.scaleXPercent * mult).coerceIn(minPct, maxPct)
                        EditorAxisMode.Y -> st.scaleYPercent = (st.scaleYPercent * mult).coerceIn(minPct, maxPct)
                        EditorAxisMode.Z -> st.scaleZPercent = (st.scaleZPercent * mult).coerceIn(minPct, maxPct)
                        EditorAxisMode.ALL -> {
                            st.scaleXPercent = (st.scaleXPercent * mult).coerceIn(minPct, maxPct)
                            st.scaleYPercent = (st.scaleYPercent * mult).coerceIn(minPct, maxPct)
                            st.scaleZPercent = (st.scaleZPercent * mult).coerceIn(minPct, maxPct)
                        }
                    }
                }
            }
            st.applyTransform()
            if (st.isLightMarker) syncLightMarkerToRuntime(st)
            SceneEditorBridge.transformSnapshots[selId] = stateToSnapshot(st)
        }
        val now = System.currentTimeMillis()
        if (now - edLastHudNotifyMs >= 32L) {
            edLastHudNotifyMs = now
            SceneEditorBridge.notifyHud()
        }
    }

    // ---------- Динамический свет и режим редактирования UI ----------

    private fun clearRuntimeLights() {
        for (l in runtimeLights.values) {
            l.stdPoint?.let { environment.remove(it) }
            l.stdDir?.let { environment.remove(it) }
            pbrManager?.environment?.let { pe ->
                l.pbrPoint?.let { pe.remove(it) }
                l.pbrDir?.let { pe.remove(it) }
            }
        }
        runtimeLights.clear()
        // Восстанавливаем базовый направленный свет
        for (d in defaultStdDirLights) {
            if (!environment.has(ColorAttribute.AmbientLight)) {
                environment.set(ColorAttribute(ColorAttribute.AmbientLight, 0.58f, 0.58f, 0.60f, 1f))
            }
            environment.remove(d)
            environment.add(d)
        }
        pbrManager?.environment?.let { pe ->
            for (d in defaultPbrDirLights) {
                pe.remove(d)
                pe.add(d)
            }
        }
        runtimeAmbientColor.set(1f, 1f, 1f, 1f)
        runtimeAmbientIntensity = 0.58f
        applyAmbientToEnvironment()
    }

    private fun applyAmbientToEnvironment() {
        val r = (runtimeAmbientColor.r * runtimeAmbientIntensity).coerceIn(0f, 2f)
        val g = (runtimeAmbientColor.g * runtimeAmbientIntensity).coerceIn(0f, 2f)
        val b = (runtimeAmbientColor.b * runtimeAmbientIntensity).coerceIn(0f, 2f)
        environment.set(ColorAttribute(ColorAttribute.AmbientLight, r, g, b, 1f))
    }

    private fun upsertRuntimeLight(
        name: String,
        isDir: Boolean,
        x: Float,
        y: Float,
        z: Float,
        rotX: Float,
        rotY: Float,
        r: Float,
        g: Float,
        b: Float,
        intensity: Float,
        range: Float,
        enabled: Boolean
    ) {
        val key = name.lowercase()
        val existing = runtimeLights[key]
        if (existing != null && existing.isDir == isDir) {
            existing.x = x; existing.y = y; existing.z = z
            existing.rotX = rotX; existing.rotY = rotY
            existing.r = r; existing.g = g; existing.b = b
            existing.intensity = intensity; existing.range = range
            existing.enabled = enabled
            syncSingleLight(existing)
            return
        }
        if (existing != null) {
            existing.stdPoint?.let { environment.remove(it) }
            existing.stdDir?.let { environment.remove(it) }
            pbrManager?.environment?.let { pe ->
                existing.pbrPoint?.let { pe.remove(it) }
                existing.pbrDir?.let { pe.remove(it) }
            }
        }
        val state = RuntimeLightState(
            name = name, isDir = isDir,
            x = x, y = y, z = z, rotX = rotX, rotY = rotY,
            r = r, g = g, b = b, intensity = intensity, range = range, enabled = enabled
        )
        runtimeLights[key] = state
        syncSingleLight(state)
    }

    private fun syncSingleLight(l: RuntimeLightState) {
        val effInt = if (l.enabled) l.intensity.coerceAtLeast(0f) else 0f
        if (l.isDir) {
            val dir = SceneEditorRenderer.rotateEuler(Vector3(0f, 0f, -1f), l.rotX, l.rotY, 0f).nor()
            val sd = l.stdDir ?: DirectionalLight().also { l.stdDir = it; environment.add(it) }
            sd.set(l.r * effInt, l.g * effInt, l.b * effInt, dir.x, dir.y, dir.z)
            pbrManager?.environment?.let { pe ->
                val pd = l.pbrDir ?: DirectionalLightEx().also { l.pbrDir = it; pe.add(it) }
                pd.color.set(l.r, l.g, l.b, 1f)
                pd.direction.set(dir)
                pd.intensity = effInt * 2.2f
            }
        } else {
            val scaledInt = effInt * (l.range * l.range * 0.25f)
            val sp = l.stdPoint ?: PointLight().also { l.stdPoint = it; environment.add(it) }
            sp.set(l.r, l.g, l.b, l.x, l.y, l.z, scaledInt)
            pbrManager?.environment?.let { pe ->
                val pp = l.pbrPoint ?: PointLightEx().also { l.pbrPoint = it; pe.add(it) }
                pp.color.set(l.r, l.g, l.b, 1f)
                pp.position.set(l.x, l.y, l.z)
                pp.intensity = scaledInt
                pp.range = l.range
            }
        }
    }

    private fun syncLightMarkerToRuntime(st: ObjectRuntimeState) {
        upsertRuntimeLight(
            name = st.name,
            isDir = st.lightType == "dir",
            x = st.x, y = st.y, z = st.z,
            rotX = st.rotX, rotY = st.rotY,
            r = st.lightColorR, g = st.lightColorG, b = st.lightColorB,
            intensity = st.lightIntensity, range = st.lightRange, enabled = st.lightEnabled
        )
    }

    private fun populateEditorUiElements(r: SceneRender) {
        editorUiElements.clear()
        fun plainNum(raw: String?): Float? = raw?.trim()?.replace(',', '.')?.toFloatOrNull()
        val sources = ArrayList<Pair<String, List<RuntimeBrick>>>()
        for (obj in r.scene.objects) {
            if (obj.scriptsFilePath.isNotEmpty() && obj.scripts.isNotEmpty()) {
                sources.add(obj.scriptsFilePath to obj.scripts)
            }
        }
        for (sf in r.scene.sceneScripts) {
            if (sf.scriptsFilePath.isNotEmpty() && sf.bricks.isNotEmpty()) {
                sources.add(sf.scriptsFilePath to sf.bricks)
            }
        }
        for ((scriptsPath, bricks) in sources) {
            for ((idx, brick) in bricks.withIndex()) {
                if (brick.frozen) continue
                val id = "__ui__:${scriptsPath}:${brick.id.ifEmpty { idx.toString() }}"
                when (brick.typeId) {
                    "show_joystick" -> {
                        val name = brick.str("name", "джойстик1").trim().ifEmpty { "джойстик1" }
                        val x = plainNum(brick.params["x"]) ?: -220f
                        val y = plainNum(brick.params["y"]) ?: -180f
                        val size = (plainNum(brick.params["size"]) ?: 130f).coerceIn(40f, 500f)
                        editorUiElements[id] = EditorUiElement(
                            id = id, kind = "joystick", name = name, label = name,
                            x = x, y = y, w = size, h = size, size = size,
                            scriptsFilePath = scriptsPath, blockId = brick.id, blockIndex = idx, blockType = brick.typeId,
                            initX = x, initY = y, initW = size, initH = size, initSize = size
                        )
                    }
                    "create_textfield" -> {
                        val name = brick.str("name", "поле1").trim().ifEmpty { "поле1" }
                        val x = plainNum(brick.params["x"]) ?: 0f
                        val y = plainNum(brick.params["y"]) ?: 0f
                        val w = (plainNum(brick.params["w"]) ?: 220f).coerceIn(40f, 1600f)
                        val h = (plainNum(brick.params["h"]) ?: 52f).coerceIn(30f, 1200f)
                        val placeholder = brick.str("placeholder").ifBlank { name }
                        editorUiElements[id] = EditorUiElement(
                            id = id, kind = "textfield", name = name, label = placeholder,
                            x = x, y = y, w = w, h = h, size = h,
                            scriptsFilePath = scriptsPath, blockId = brick.id, blockIndex = idx, blockType = brick.typeId,
                            initX = x, initY = y, initW = w, initH = h, initSize = h
                        )
                    }
                    "show_var" -> {
                        val name = brick.str("name", "переменная").trim().ifEmpty { "переменная" }
                        var x = plainNum(brick.params["x"]) ?: 0f
                        var y = plainNum(brick.params["y"]) ?: 180f
                        var size = 28f
                        for (other in bricks) {
                            if (other.frozen) continue
                            if (!other.str("name").trim().equals(name, ignoreCase = true)) continue
                            if (other.typeId == "set_var_pos") {
                                plainNum(other.params["x"])?.let { x = it }
                                plainNum(other.params["y"])?.let { y = it }
                            } else if (other.typeId == "set_var_size") {
                                plainNum(other.params["size"])?.let { size = it.coerceIn(8f, 120f) }
                            }
                        }
                        editorUiElements[id] = EditorUiElement(
                            id = id, kind = "variable", name = name, label = "$name: 0",
                            x = x, y = y, w = 180f, h = 44f, size = size,
                            scriptsFilePath = scriptsPath, blockId = brick.id, blockIndex = idx, blockType = brick.typeId,
                            initX = x, initY = y, initW = 180f, initH = 44f, initSize = size
                        )
                    }
                    "show_text" -> {
                        val target = brick.str("target").trim()
                        var x = plainNum(brick.params["x"]) ?: 0f
                        var y = plainNum(brick.params["y"]) ?: 200f
                        var size = 24f
                        var label = target.ifEmpty { "Текст" }
                        for (other in bricks) {
                            if (other.frozen) continue
                            val match = target.isEmpty() || other.str("target").trim().equals(target, ignoreCase = true)
                            if (!match) continue
                            when (other.typeId) {
                                "set_text_pos" -> {
                                    plainNum(other.params["x"])?.let { x = it }
                                    plainNum(other.params["y"])?.let { y = it }
                                }
                                "set_text_size" -> plainNum(other.params["size"])?.let { size = it.coerceIn(8f, 120f) }
                                "set_text" -> other.str("text").takeIf { it.isNotBlank() }?.let { label = it }
                            }
                        }
                        editorUiElements[id] = EditorUiElement(
                            id = id, kind = "text", name = target, label = label,
                            x = x, y = y, w = 200f, h = 44f, size = size,
                            scriptsFilePath = scriptsPath, blockId = brick.id, blockIndex = idx, blockType = brick.typeId,
                            initX = x, initY = y, initW = 200f, initH = 44f, initSize = size
                        )
                    }
                    "set_video_pos" -> {
                        val x = plainNum(brick.params["x"]) ?: 0f
                        val y = plainNum(brick.params["y"]) ?: 0f
                        val w = (plainNum(brick.params["w"]) ?: 320f).coerceIn(60f, 1600f)
                        val h = (plainNum(brick.params["h"]) ?: 180f).coerceIn(40f, 1200f)
                        editorUiElements[id] = EditorUiElement(
                            id = id, kind = "video", name = "Видео", label = "Видео",
                            x = x, y = y, w = w, h = h, size = h,
                            scriptsFilePath = scriptsPath, blockId = brick.id, blockIndex = idx, blockType = brick.typeId,
                            initX = x, initY = y, initW = w, initH = h, initSize = h
                        )
                    }
                }
            }
        }
    }

    private fun pickEditorUi(cx: Float, cy: Float): String? {
        for (el in editorUiElements.values.reversed()) {
            when (el.kind) {
                "joystick" -> {
                    val r = maxOf(el.size * 0.5f, 36f)
                    val dx = cx - el.x
                    val dy = cy - el.y
                    if (dx * dx + dy * dy <= r * r * 1.25f) return el.id
                }
                "textfield", "video" -> {
                    val hw = maxOf(el.w * 0.5f, 40f)
                    val hh = maxOf(el.h * 0.5f, 28f)
                    if (abs(cx - el.x) <= hw && abs(cy - el.y) <= hh) return el.id
                }
                else -> {
                    val hw = maxOf(el.label.length * el.size * 0.34f, 64f)
                    val hh = maxOf(el.size * 0.85f, 28f)
                    if (abs(cx - el.x) <= hw && abs(cy - el.y) <= hh) return el.id
                }
            }
        }
        return null
    }

    private data class EditorUiFrame(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val scale: Float,
        val refW: Float,
        val refH: Float
    )

    private fun computeEditorUiFrame(isVertical: Boolean): EditorUiFrame {
        val refW = if (isVertical) minOf(worldW, worldH) else maxOf(worldW, worldH)
        val refH = if (isVertical) maxOf(worldW, worldH) else minOf(worldW, worldH)
        val safeTop = 132f
        val safeBottom = 216f
        val sidePad = 14f
        val availW = (worldW - sidePad * 2f).coerceAtLeast(100f)
        val availH = (worldH - safeTop - safeBottom).coerceAtLeast(100f)
        val scale = minOf(availW / maxOf(refW, 1f), availH / maxOf(refH, 1f)).coerceIn(0.1f, 1.5f)
        val fw = refW * scale
        val fh = refH * scale
        val fx = (worldW - fw) * 0.5f
        val fy = safeBottom + (availH - fh) * 0.5f
        return EditorUiFrame(fx, fy, fw, fh, scale, refW, refH)
    }

    private fun applyEditorUiPreviewCamera(refW: Float, refH: Float) {
        val cam = editorCam
        camera.viewportWidth = refW
        camera.viewportHeight = refH
        if (editorIs3d) {
            camera.fieldOfView = cam.fov.coerceIn(15f, 120f)
            camera.position.set(cam.x, cam.y, cam.z)
            val fwd = SceneEditorRenderer.rotateEuler(Vector3(0f, 0f, -1f), cam.rotX, cam.rotY, cam.rotZ).nor()
            val up = SceneEditorRenderer.rotateEuler(Vector3(0f, 1f, 0f), cam.rotX, cam.rotY, cam.rotZ).nor()
            camera.direction.set(fwd)
            camera.up.set(up)
            updateClipPlanes(isFirstPerson = false, distHint = maxOf(camera.position.len(), 300f))
            camera.update()
        } else {
            val zDist = refH / cam.zoom.coerceIn(0.1f, 10f)
            camera.fieldOfView = FOV_DEG
            camera.position.set(cam.x, cam.y, zDist)
            val rad = cam.rotZ * MathUtils.degreesToRadians
            camera.up.set(-MathUtils.sin(rad), MathUtils.cos(rad), 0f)
            camera.lookAt(cam.x, cam.y, 0f)
            updateClipPlanes(isFirstPerson = false, distHint = zDist)
            camera.update()
        }
    }

    private fun renderEditorUiOverlay(frame: EditorUiFrame, isVertical: Boolean) {
        val midX = frame.x + frame.w * 0.5f
        val midY = frame.y + frame.h * 0.5f
        val s = frame.scale
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(false)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        shapes.projectionMatrix = uiCamera.combined

        val bbScaleX = Gdx.graphics.backBufferWidth.toFloat() / maxOf(worldW, 1f)
        val bbScaleY = Gdx.graphics.backBufferHeight.toFloat() / maxOf(worldH, 1f)
        val sx = (frame.x * bbScaleX).roundToInt()
        val sy = (frame.y * bbScaleY).roundToInt()
        val sw = (frame.w * bbScaleX).roundToInt().coerceAtLeast(1)
        val sh = (frame.h * bbScaleY).roundToInt().coerceAtLeast(1)

        // Рисуем элементы UI строго внутри границ целевого экрана (горизонтально или вертикально)
        Gdx.gl.glScissor(sx, sy, sw, sh)
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST)

        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = Color(0f, 0f, 0f, 0.18f)
        shapes.rect(frame.x, frame.y, frame.w, frame.h)
        for (el in editorUiElements.values) {
            val px = midX + el.x * s
            val py = midY + el.y * s
            val sel = el.id == editorSelectedUiId
            when (el.kind) {
                "joystick" -> {
                    val r = (el.size * 0.5f * s).coerceAtLeast(12f)
                    shapes.color = if (sel) Color(0.43f, 0.36f, 0.96f, 0.52f) else Color(0.22f, 0.22f, 0.26f, 0.50f)
                    shapes.circle(px, py, r, 32)
                    shapes.color = if (sel) Color(0.9f, 0.92f, 1f, 0.88f) else Color(0.75f, 0.78f, 0.84f, 0.70f)
                    shapes.circle(px, py, r * 0.38f, 24)
                }
                "textfield" -> {
                    val w = el.w * s
                    val h = el.h * s
                    shapes.color = if (sel) Color(0.12f, 0.62f, 0.55f, 0.48f) else Color(0.14f, 0.16f, 0.18f, 0.80f)
                    shapes.rect(px - w * 0.5f, py - h * 0.5f, w, h)
                }
                "video" -> {
                    val w = el.w * s
                    val h = el.h * s
                    shapes.color = if (sel) Color(0.69f, 0.23f, 0.49f, 0.48f) else Color(0.32f, 0.12f, 0.25f, 0.48f)
                    shapes.rect(px - w * 0.5f, py - h * 0.5f, w, h)
                }
                else -> {
                    val hw = maxOf(el.label.length * el.size * 0.32f, 56f) * s
                    val hh = maxOf(el.size * 0.75f, 24f) * s
                    shapes.color = if (sel) Color(0.85f, 0.31f, 0.34f, 0.40f) else Color(0.12f, 0.12f, 0.15f, 0.62f)
                    shapes.rect(px - hw, py - hh, hw * 2f, hh * 2f)
                }
            }
        }
        shapes.end()

        shapes.begin(ShapeRenderer.ShapeType.Line)
        // Центральные направляющие внутри превью-экрана
        shapes.color = Color(1f, 1f, 1f, 0.22f)
        shapes.line(midX, frame.y, midX, frame.y + frame.h)
        shapes.line(frame.x, midY, frame.x + frame.w, midY)
        for (el in editorUiElements.values) {
            val px = midX + el.x * s
            val py = midY + el.y * s
            val sel = el.id == editorSelectedUiId
            shapes.color = if (sel) Color(1f, 0.86f, 0.25f, 1f) else Color(1f, 1f, 1f, 0.65f)
            when (el.kind) {
                "joystick" -> {
                    val r = (el.size * 0.5f * s).coerceAtLeast(12f)
                    shapes.circle(px, py, r, 32)
                    if (sel) shapes.rect(px - r, py - r, r * 2f, r * 2f)
                }
                "textfield", "video" -> {
                    val w = el.w * s
                    val h = el.h * s
                    shapes.rect(px - w * 0.5f, py - h * 0.5f, w, h)
                }
                else -> {
                    val hw = maxOf(el.label.length * el.size * 0.32f, 56f) * s
                    val hh = maxOf(el.size * 0.75f, 24f) * s
                    shapes.rect(px - hw, py - hh, hw * 2f, hh * 2f)
                }
            }
        }
        shapes.end()

        batch.projectionMatrix = uiCamera.combined
        batch.begin()
        for (el in editorUiElements.values) {
            val px = midX + el.x * s
            val py = midY + el.y * s
            val baseScale = when (el.kind) {
                "variable", "text" -> (el.size / 36f).coerceIn(0.45f, 1.8f)
                else -> 0.55f
            }
            font.data.setScale((baseScale * s).coerceIn(0.24f, 1.4f))
            font.color = if (el.id == editorSelectedUiId) Color(1f, 0.94f, 0.55f, 1f) else Color.WHITE
            layout.setText(font, el.label)
            font.draw(batch, layout, px - layout.width * 0.5f, py + layout.height * 0.5f)
        }
        batch.end()

        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST)

        // Чёткая рамка вокруг экрана + подпись ориентации над ней
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color(1f, 0.84f, 0.31f, 0.85f)
        shapes.rect(frame.x, frame.y, frame.w, frame.h)
        shapes.end()

        batch.projectionMatrix = uiCamera.combined
        batch.begin()
        val orientLabel = if (SceneEditorBridge.isEn) {
            if (isVertical) "Vertical screen" else "Horizontal screen"
        } else {
            if (isVertical) "Вертикальный экран" else "Горизонтальный экран"
        }
        font.data.setScale(0.48f)
        font.color = Color(0.85f, 0.87f, 0.90f, 0.85f)
        layout.setText(font, orientLabel)
        font.draw(batch, layout, midX - layout.width * 0.5f, frame.y + frame.h + layout.height + 8f)
        font.data.setScale(1f)
        font.color = Color.WHITE
        batch.end()
        Gdx.gl.glDepthMask(true)
    }

    private fun applyRuntimeCamera(r: SceneRender) {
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
            updateClipPlanes(
                isFirstPerson = cameraFollowMode == "first",
                distHint = if (cameraFollowMode == "first") 100f else cameraFollowOffset.len().coerceAtLeast(camDist)
            )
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
            updateClipPlanes(
                isFirstPerson = false,
                distHint = maxOf(scriptCamPos.dst(scriptCamTarget), 200f)
            )
            camera.update()
        } else if (touchCamAnglesActive) {
            camera.fieldOfView = scriptCamFov
            applyTouchLookDirection()
            updateClipPlanes(isFirstPerson = false, distHint = camDist)
            camera.update()
        }
    }

    private fun applyEditorPreviewCamera() {
        val cam = editorCam
        if (editorIs3d) {
            camera.fieldOfView = cam.fov.coerceIn(15f, 120f)
            camera.position.set(cam.x, cam.y, cam.z)
            val fwd = SceneEditorRenderer.rotateEuler(Vector3(0f, 0f, -1f), cam.rotX, cam.rotY, cam.rotZ).nor()
            val up = SceneEditorRenderer.rotateEuler(Vector3(0f, 1f, 0f), cam.rotX, cam.rotY, cam.rotZ).nor()
            camera.direction.set(fwd)
            camera.up.set(up)
            updateClipPlanes(isFirstPerson = false, distHint = maxOf(camera.position.len(), 300f))
            camera.update()
        } else {
            val zDist = worldH / cam.zoom.coerceIn(0.1f, 10f)
            camera.fieldOfView = FOV_DEG
            camera.position.set(cam.x, cam.y, zDist)
            val rad = cam.rotZ * MathUtils.degreesToRadians
            camera.up.set(-MathUtils.sin(rad), MathUtils.cos(rad), 0f)
            camera.lookAt(cam.x, cam.y, 0f)
            updateClipPlanes(isFirstPerson = false, distHint = zDist)
            camera.update()
        }
        camForward.set(camera.direction).nor()
        camRight.set(camForward).crs(camera.up).nor()
        camUp.set(camRight).crs(camForward).nor()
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
            scriptCamRotZ = cam.rotZ
            camera.fieldOfView = scriptCamFov
            camera.position.set(scriptCamPos)
            touchCamYaw = cam.rotY
            // SceneEditorRenderer.rotateEuler uses +sin(rotX) for direction.y, while applyTouchLookDirection uses -sin(pitch)
            touchCamPitch = (-cam.rotX).coerceIn(-85f, 85f)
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
            scriptCamRotZ = cam.rotZ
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

    private fun updateClipPlanes(isFirstPerson: Boolean = false, distHint: Float = camDist) {
        val nearPlane = if (isFirstPerson) {
            1.5f
        } else {
            (distHint * 0.01f).coerceIn(2f, 40f)
        }
        val farPlane = maxOf(worldH * 15f, distHint * 12f, 9000f)
            .coerceAtMost(maxOf(nearPlane * 4000f, 12000f))
        camera.near = nearPlane
        camera.far = farPlane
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

        updateClipPlanes(isFirstPerson = false, distHint = camDist)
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
        if (followObj != null && cameraFollowMode != "first") {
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
        if (abs(scriptCamRotZ) > 0.001f) {
            camera.up.rotate(camera.direction, -scriptCamRotZ).nor()
        }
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
        if (followObj != null && cameraFollowMode != "first") {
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

    private fun isMenuHorizontal() = worldW > worldH
    private fun menuCenterX() = worldW - MARGIN
    private fun menuCenterY() = worldH - MARGIN
    private fun panelX(i: Int) = if (isMenuHorizontal()) menuCenterX() - i * GAP else menuCenterX()
    private fun panelY(i: Int) = if (isMenuHorizontal()) menuCenterY() else menuCenterY() - i * GAP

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

        if (itemScale(1) > 0.8f && inCircle(tx, ty, panelX(1), panelY(1), SUB_R + 8f)) {
            showCoords = !showCoords
            return true
        }
        if (itemScale(2) > 0.8f && inCircle(tx, ty, panelX(2), panelY(2), SUB_R + 8f)) {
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
        startAsyncLoad(list[index], null, null, isSceneSwitch = true)
    }

    private fun switchSceneByName(name: String) {
        val list = sceneList
        val targetIdx = list.indexOfFirst { it.sceneName.equals(name, ignoreCase = true) }
        if (targetIdx >= 0) {
            index = targetIdx
            lastError = null
            startAsyncLoad(list[index], null, null, isSceneSwitch = true)
        } else {
            // Сообщаем, что не нашли сцену, и какие сцены доступны: видно сразу на экране
            lastError = "нет сцены «${name.trim()}», доступны: " +
                (if (list.isEmpty()) "ни одной" else list.joinToString { it.sceneName })
        }
    }

    private fun pushTouchWorld(r: SceneRender) {
        if (!Gdx.input.isTouched) {
            r.scriptEngine.setTouchWorld(0f, 0f, false)
            return
        }
        val ray = camera.getPickRay(Gdx.input.x.toFloat(), Gdx.input.y.toFloat())
        if (abs(ray.direction.z) > 0.0001f) {
            val t = -ray.origin.z / ray.direction.z
            if (t > 0f) {
                r.scriptEngine.setTouchWorld(
                    ray.origin.x + ray.direction.x * t,
                    ray.origin.y + ray.direction.y * t,
                    true
                )
                return
            }
        }
        r.scriptEngine.setTouchWorld(0f, 0f, false)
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

    private fun handleScriptRelease(r: SceneRender, screenX: Float, screenY: Float) {
        if (!r.scriptEngine.hasAnyScripts) return
        val ray = camera.getPickRay(screenX, screenY)
        if (abs(ray.direction.z) > 0.0001f) {
            val t = -ray.origin.z / ray.direction.z
            if (t > 0f) {
                val wx = ray.origin.x + ray.direction.x * t
                val wy = ray.origin.y + ray.direction.y * t
                r.scriptEngine.handleRelease(wx, wy)
                return
            }
        }
        r.scriptEngine.handleRelease(0f, 0f)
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
                r.decals.removeAll { it.first === st }
                r.allStates.remove(st)
                r.scriptEngine.onObjectRemoved(st)
            }
        }

        while (r.pendingSpawns.isNotEmpty()) {
            val req = r.pendingSpawns.removeFirst()
            val template = r.scene.modelsByName.entries
                .firstOrNull { it.key.equals(req.name, ignoreCase = true) }?.value
                ?: r.scene.objects.firstOrNull { it.modelFile != null && it.name.equals(req.name, ignoreCase = true) }
                ?: continue
            val modelFile = template.modelFile ?: continue
            val spawnedObj = template.copy(
                name = req.name,
                x = req.x,
                y = req.y,
                z = req.z,
                rotX = req.rx,
                rotY = req.ry,
                rotZ = req.rz,
                scaleX = req.sx / 100f,
                scaleY = req.sy / 100f,
                scaleZ = req.sz / 100f
            )
            spawnModelRuntime(r, spawnedObj, modelFile)?.let { r.scriptEngine.onObjectSpawned(it) }
        }

        while (r.pendingPrimitives.isNotEmpty()) {
            val req = r.pendingPrimitives.removeFirst()
            spawnPrimitiveRuntime(r, req)?.let { r.scriptEngine.onObjectSpawned(it) }
        }

        while (r.pendingColors.isNotEmpty()) {
            val req = r.pendingColors.removeFirst()
            val col = resolveScriptColor(req.color) ?: continue
            for (st in r.allStates) {
                if (st.name.equals(req.target, ignoreCase = true)) {
                    st.setBaseColor(col.r, col.g, col.b)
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
        st.resetMaterialColorCache()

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
                    st.meshCollider = StaticMeshCollider.fromModelInstance(pbrScene.modelInstance)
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
                    st.meshCollider = StaticMeshCollider.fromModelInstance(inst)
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
                    st.meshCollider = StaticMeshCollider.fromParsedObj(parsed)
                    r.models.add(st to inst)
                }
            }
            st.applyTransform()
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Model look swap failed: ${obj.name}", e)
        }
    }

    private fun createPrimitivePixmap(shape: String): PreparedPixmap {
        val size = 256
        val pm = Pixmap(size, size, Pixmap.Format.RGBA8888)
        pm.setColor(0f, 0f, 0f, 0f)
        pm.fill()
        val key = shape.trim().lowercase()
        val hasAlpha: Boolean
        when {
            key.contains("круг") || key.contains("circle") || key.contains("disc") -> {
                pm.setColor(0.92f, 0.93f, 0.95f, 1f)
                pm.fillCircle(size / 2, size / 2, size / 2 - 6)
                hasAlpha = true
            }
            key.contains("треуг") || key.contains("triangle") -> {
                pm.setColor(0.92f, 0.93f, 0.95f, 1f)
                pm.fillTriangle(size / 2, 12, 12, size - 12, size - 12, size - 12)
                hasAlpha = true
            }
            key.contains("цилиндр") || key.contains("cylinder") -> {
                // Силуэт цилиндра: тело + округлые основания
                val bodyX = 40
                val bodyW = size - 80
                val topY = 42
                val botY = size - 42
                val capRx = bodyW / 2
                val capRy = 22
                pm.setColor(0.80f, 0.82f, 0.85f, 1f)
                pm.fillRectangle(bodyX, topY, bodyW, botY - topY)
                // Нижний эллипс
                for (dy in -capRy..capRy) {
                    val t = dy.toFloat() / capRy
                    val hw = (capRx * kotlin.math.sqrt((1f - t * t).coerceAtLeast(0f))).toInt()
                    pm.drawLine(size / 2 - hw, botY + dy, size / 2 + hw, botY + dy)
                }
                // Верхний эллипс (чуть светлее)
                pm.setColor(0.95f, 0.96f, 0.98f, 1f)
                for (dy in -capRy..capRy) {
                    val t = dy.toFloat() / capRy
                    val hw = (capRx * kotlin.math.sqrt((1f - t * t).coerceAtLeast(0f))).toInt()
                    pm.drawLine(size / 2 - hw, topY + dy, size / 2 + hw, topY + dy)
                }
                hasAlpha = true
            }
            else -> {
                pm.setColor(0.92f, 0.93f, 0.95f, 1f)
                pm.fillRectangle(0, 0, size, size)
                hasAlpha = false
            }
        }
        return PreparedPixmap(pixmap = pm, hasAlpha = hasAlpha, hasSemiTransparency = false)
    }

    private fun buildPrimitiveModel(shape: String, texture: Texture? = null, hasAlpha: Boolean = false): Model? {
        val mat = if (texture != null) {
            Material(
                TextureAttribute.createDiffuse(texture),
                ColorAttribute.createDiffuse(Color.WHITE)
            ).apply {
                if (hasAlpha) set(FloatAttribute.createAlphaTest(0.45f))
            }
        } else {
            Material(ColorAttribute.createDiffuse(Color(0.88f, 0.90f, 0.93f, 1f)))
        }
        val attrs = (VertexAttributes.Usage.Position or
            VertexAttributes.Usage.Normal or
            VertexAttributes.Usage.TextureCoordinates).toLong()
        val key = shape.trim().lowercase()
        return try {
            when {
                key.contains("круг") || key.contains("circle") || key.contains("disc") -> buildDiscModel(mat, attrs)
                key.contains("треуг") || key.contains("triangle") -> buildTrianglePrismModel(mat, attrs)
                key.contains("цилиндр") || key.contains("cylinder") -> ModelBuilder().createCylinder(1f, 1f, 1f, 28, mat, attrs)
                else -> ModelBuilder().createBox(1f, 1f, 1f, mat, attrs)
            }
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Primitive build failed: $shape", e)
            null
        }
    }

    private fun spawnPrimitiveRuntime(
        r: SceneRender,
        req: CreatePrimitiveRequest,
        customId: String = ""
    ): ObjectRuntimeState? {
        val model = buildPrimitiveModel(req.shape) ?: return null
        r.loadedModels.add(model)
        val obj = SceneObject(
            name = req.name,
            image = null,
            x = req.x,
            y = req.y,
            scale = 1f,
            id = customId,
            z = req.z,
            rotX = req.rx,
            rotY = req.ry,
            rotZ = req.rz,
            scaleX = req.sx.coerceIn(1f, 5000f) / 100f,
            scaleY = req.sy.coerceIn(1f, 5000f) / 100f,
            scaleZ = req.sz.coerceIn(1f, 5000f) / 100f
        )
        val inst = ModelInstance(model)
        val st = ObjectRuntimeState(
            sceneObject = obj,
            baseWidth = 100f,
            baseHeight = 100f,
            baseDepth = 100f,
            modelInstance = inst,
            modelFitScale = 100f,
            rotX = req.rx,
            rotY = req.ry,
            rotZ = req.rz,
            customRotation = req.rx != 0f || req.ry != 0f || req.rz != 0f,
            scaleXPercent = req.sx.coerceIn(1f, 5000f),
            scaleYPercent = req.sy.coerceIn(1f, 5000f),
            scaleZPercent = req.sz.coerceIn(1f, 5000f)
        )
        st.applyTransform()
        r.allStates.add(st)
        r.models.add(st to inst)
        return st
    }

    private fun buildDiscModel(mat: Material, attrs: Long): Model {
        val mb = ModelBuilder()
        mb.begin()
        val part = mb.part("disc", GL20.GL_TRIANGLES, attrs, mat)
        val segments = 32
        val r = 0.5f
        val zF = 0.5f
        val zB = -0.5f
        val cF = MeshPartBuilder.VertexInfo().setPos(0f, 0f, zF).setNor(0f, 0f, 1f).setUV(0.5f, 0.5f)
        val cB = MeshPartBuilder.VertexInfo().setPos(0f, 0f, zB).setNor(0f, 0f, -1f).setUV(0.5f, 0.5f)
        for (i in 0 until segments) {
            val a0 = (i * MathUtils.PI2) / segments
            val a1 = ((i + 1) * MathUtils.PI2) / segments
            val x0 = MathUtils.cos(a0) * r
            val y0 = MathUtils.sin(a0) * r
            val x1 = MathUtils.cos(a1) * r
            val y1 = MathUtils.sin(a1) * r
            val f0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zF).setNor(0f, 0f, 1f).setUV(x0 + 0.5f, 0.5f - y0)
            val f1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zF).setNor(0f, 0f, 1f).setUV(x1 + 0.5f, 0.5f - y1)
            part.triangle(cF, f0, f1)
            val b0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zB).setNor(0f, 0f, -1f).setUV(0.5f - x0, 0.5f - y0)
            val b1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zB).setNor(0f, 0f, -1f).setUV(0.5f - x1, 0.5f - y1)
            part.triangle(cB, b1, b0)
            val nx0 = MathUtils.cos(a0)
            val ny0 = MathUtils.sin(a0)
            val nx1 = MathUtils.cos(a1)
            val ny1 = MathUtils.sin(a1)
            val u0 = i.toFloat() / segments
            val u1 = (i + 1).toFloat() / segments
            val sf0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zF).setNor(nx0, ny0, 0f).setUV(u0, 0f)
            val sf1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zF).setNor(nx1, ny1, 0f).setUV(u1, 0f)
            val sb0 = MeshPartBuilder.VertexInfo().setPos(x0, y0, zB).setNor(nx0, ny0, 0f).setUV(u0, 1f)
            val sb1 = MeshPartBuilder.VertexInfo().setPos(x1, y1, zB).setNor(nx1, ny1, 0f).setUV(u1, 1f)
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
        val f0 = MeshPartBuilder.VertexInfo().setPos(pts[0].first, pts[0].second, zF).setNor(0f, 0f, 1f).setUV(0f, 1f)
        val f1 = MeshPartBuilder.VertexInfo().setPos(pts[1].first, pts[1].second, zF).setNor(0f, 0f, 1f).setUV(1f, 1f)
        val f2 = MeshPartBuilder.VertexInfo().setPos(pts[2].first, pts[2].second, zF).setNor(0f, 0f, 1f).setUV(0.5f, 0f)
        part.triangle(f0, f1, f2)
        val b0 = MeshPartBuilder.VertexInfo().setPos(pts[0].first, pts[0].second, zB).setNor(0f, 0f, -1f).setUV(1f, 1f)
        val b1 = MeshPartBuilder.VertexInfo().setPos(pts[1].first, pts[1].second, zB).setNor(0f, 0f, -1f).setUV(0f, 1f)
        val b2 = MeshPartBuilder.VertexInfo().setPos(pts[2].first, pts[2].second, zB).setNor(0f, 0f, -1f).setUV(0.5f, 0f)
        part.triangle(b0, b2, b1)
        for (i in 0 until 3) {
            val p0 = pts[i]
            val p1 = pts[(i + 1) % 3]
            val ex = p1.first - p0.first
            val ey = p1.second - p0.second
            val len = kotlin.math.sqrt(ex * ex + ey * ey).coerceAtLeast(0.0001f)
            val nx = ey / len
            val ny = -ex / len
            val sf0 = MeshPartBuilder.VertexInfo().setPos(p0.first, p0.second, zF).setNor(nx, ny, 0f).setUV(0f, 0f)
            val sf1 = MeshPartBuilder.VertexInfo().setPos(p1.first, p1.second, zF).setNor(nx, ny, 0f).setUV(1f, 0f)
            val sb0 = MeshPartBuilder.VertexInfo().setPos(p0.first, p0.second, zB).setNor(nx, ny, 0f).setUV(0f, 1f)
            val sb1 = MeshPartBuilder.VertexInfo().setPos(p1.first, p1.second, zB).setNor(nx, ny, 0f).setUV(1f, 1f)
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
            "небо", "sky" -> Color(0.44f, 0.70f, 0.95f, 1f)
            "закат", "sunset" -> Color(0.94f, 0.58f, 0.37f, 1f)
            "ночь", "night" -> Color(0.05f, 0.08f, 0.18f, 1f)
            "серый", "gray", "grey" -> Color(0.56f, 0.58f, 0.62f, 1f)
            "чёрный", "черный", "black" -> Color(0.08f, 0.08f, 0.10f, 1f)
            else -> parseColor(raw)
        }
    }

    private fun applySkySetting(r: SceneRender, modeRaw: String, colorRaw: String, imageRaw: String) {
        val m = modeRaw.trim().lowercase()
        val useImage = m.contains("изобр") || m.contains("картин") || m.contains("образ") ||
            m.contains("image") || m.contains("img") || m.contains("tex") || m.contains("фото")
        if (useImage) {
            val clean = imageRaw.trim().trim('"', '\'').lowercase()
            val cleanNoExt = clean.substringBeforeLast('.')
            val tex = r.texturesByName[clean]
                ?: r.texturesByName.entries.firstOrNull {
                    cleanNoExt.isNotEmpty() && it.key.substringBeforeLast('.') == cleanNoExt
                }?.value
                ?: r.texturesByName.entries.firstOrNull {
                    clean.isNotEmpty() && it.key.contains(clean)
                }?.value
            if (tex != null) {
                r.skyTexture = tex
                if (r.skySphereModel == null) {
                    val mat = Material(
                        TextureAttribute.createDiffuse(tex),
                        IntAttribute.createCullFace(GL20.GL_NONE)
                    )
                    val model = ModelBuilder().createSphere(
                        2f, 2f, 2f, 32, 24, mat,
                        (VertexAttributes.Usage.Position or VertexAttributes.Usage.TextureCoordinates).toLong()
                    )
                    r.skySphereModel = model
                    r.skySphereInstance = ModelInstance(model)
                } else {
                    r.skySphereInstance?.materials?.firstOrNull()?.let { mat ->
                        mat.set(TextureAttribute.createDiffuse(tex))
                        mat.set(IntAttribute.createCullFace(GL20.GL_NONE))
                    }
                }
                return
            }
        }
        r.skyTexture = null
        val skyCol = resolveScriptColor(colorRaw) ?: Color(0.44f, 0.70f, 0.95f, 1f)
        r.background.set(skyCol)
    }

    private fun drawSky(r: SceneRender, is3d: Boolean) {
        val tex = r.skyTexture ?: return
        if (is3d) {
            val inst = r.skySphereInstance ?: return
            val radius = (camera.far * 0.6f).coerceAtLeast(10f)
            inst.transform.idt()
                .translate(camera.position.x, camera.position.y, camera.position.z)
                .scale(-radius, radius, radius)
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
            Gdx.gl.glDepthMask(false)
            modelBatch.begin(camera)
            modelBatch.render(inst)
            modelBatch.end()
            Gdx.gl.glDepthMask(true)
        } else {
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
            Gdx.gl.glDepthMask(false)
            batch.projectionMatrix = uiViewport.camera.combined
            batch.begin()
            batch.setColor(1f, 1f, 1f, 1f)
            batch.draw(tex, 0f, 0f, worldW, worldH)
            batch.end()
            Gdx.gl.glDepthMask(true)
        }
    }

    private fun spawnModelRuntime(r: SceneRender, obj: SceneObject, modelFile: FileHandle): ObjectRuntimeState? {
        val lower = modelFile.name().lowercase()
        val bb = BoundingBox()
        val dim = Vector3()
        val center = Vector3()
        fun fit(inst: ModelInstance): Triple<Float, Vector3, Vector3> {
            inst.calculateBoundingBox(bb)
            return if (bb.isValid) {
                bb.getDimensions(dim)
                bb.getCenter(center)
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                val k = MODEL_SIZE / maxDim * obj.scale
                val fitSize = Vector3(
                    (dim.x * k).coerceAtLeast(1f),
                    (dim.y * k).coerceAtLeast(1f),
                    (dim.z * k).coerceAtLeast(1f)
                )
                Triple(k, Vector3(center), fitSize)
            } else {
                val fallbackSize = MODEL_SIZE * obj.scale
                Triple(obj.scale, Vector3(), Vector3(fallbackSize, fallbackSize, fallbackSize))
            }
        }
        return try {
            when {
                lower.endsWith(".glb") || lower.endsWith(".gltf") -> {
                    val asset = if (lower.endsWith(".glb")) GLBLoader().load(modelFile) else GLTFLoader().load(modelFile)
                    r.sceneAssets.add(asset)
                    val pbrScene = Scene(asset.scene)
                    val (fitK, fitCenter, fitSize) = fit(pbrScene.modelInstance)
                    val mgr = ensurePbrManager()
                    r.pbrManager = mgr
                    mgr.addScene(pbrScene)
                    val st = ObjectRuntimeState(
                        sceneObject = obj,
                        baseWidth = fitSize.x,
                        baseHeight = fitSize.y,
                        baseDepth = fitSize.z,
                        pbrScene = pbrScene,
                        pbrInManager = true,
                        modelFitScale = fitK,
                        modelCenter = fitCenter,
                        meshCollider = StaticMeshCollider.fromModelInstance(pbrScene.modelInstance)
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.pbrScenes.add(st to pbrScene)
                    st
                }
                lower.endsWith(".g3db") || lower.endsWith(".g3dj") -> {
                    val loader = if (lower.endsWith(".g3db")) G3dModelLoader(UBJsonReader()) else G3dModelLoader(JsonReader())
                    val model = loader.loadModel(modelFile)
                    r.loadedModels.add(model)
                    val inst = ModelInstance(model)
                    val (fitK, fitCenter, fitSize) = fit(inst)
                    val st = ObjectRuntimeState(
                        sceneObject = obj,
                        baseWidth = fitSize.x,
                        baseHeight = fitSize.y,
                        baseDepth = fitSize.z,
                        modelInstance = inst,
                        modelFitScale = fitK,
                        modelCenter = fitCenter,
                        meshCollider = StaticMeshCollider.fromModelInstance(inst)
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.models.add(st to inst)
                    st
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
                        baseWidth = (dimX * k).coerceAtLeast(1f),
                        baseHeight = (dimY * k).coerceAtLeast(1f),
                        baseDepth = (dimZ * k).coerceAtLeast(1f),
                        modelInstance = inst,
                        modelFitScale = k,
                        modelCenter = Vector3(cx, cy, cz),
                        meshCollider = StaticMeshCollider.fromParsedObj(parsed)
                    )
                    st.applyTransform()
                    r.allStates.add(st)
                    r.models.add(st to inst)
                    st
                }
            }
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Runtime model spawn failed: ${obj.name}", e)
            addErrorCube(obj, r.loadedModels, r.models, r.allStates)
            r.allStates.lastOrNull()
        }
    }

    private var cloneSeq = 0L

    private fun copyCloneState(
        clonedSceneObj: SceneObject,
        source: ObjectRuntimeState,
        decal: Decal? = null,
        modelInstance: ModelInstance? = null,
        pbrScene: Scene? = null,
        pbrInManager: Boolean = false,
        layerOrder: Int = source.layerOrder
    ): ObjectRuntimeState = ObjectRuntimeState(
        sceneObject = clonedSceneObj,
        baseScale = source.baseScale,
        baseWidth = source.baseWidth,
        baseHeight = source.baseHeight,
        baseDepth = source.baseDepth,
        decal = decal,
        modelInstance = modelInstance,
        pbrScene = pbrScene,
        pbrInManager = pbrInManager,
        modelFitScale = source.modelFitScale,
        modelCenter = Vector3(source.modelCenter),
        layerOrder = layerOrder,
        meshCollider = source.meshCollider
    )

    private fun cloneObjectRuntime(
        r: SceneRender,
        source: ObjectRuntimeState,
        cloneName: String
    ): ObjectRuntimeState? {
        if (!r.allStates.contains(source)) return null
        val resolvedName = cloneName.trim().ifBlank { source.name }
        val clonedSceneObj = source.sceneObject.copy(
            id = "__clone__:${source.sceneObject.id}:${++cloneSeq}",
            name = resolvedName
        )

        val srcDecal = source.decal
        if (srcDecal != null) {
            val reg = TextureRegion(srcDecal.textureRegion)
            val decal = Decal.newDecal(source.baseWidth, source.baseHeight, reg, GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            val st = copyCloneState(clonedSceneObj, source, decal = decal, layerOrder = r.decals.size)
            st.applyTransform()
            r.allStates.add(st)
            r.decals.add(st to decal)
            return st
        }
        val srcPbr = source.pbrScene
        if (srcPbr != null) {
            val mgr = ensurePbrManager()
            r.pbrManager = mgr
            val newScene = Scene(ModelInstance(srcPbr.modelInstance.model))
            mgr.addScene(newScene)
            val st = copyCloneState(clonedSceneObj, source, pbrScene = newScene, pbrInManager = true)
            st.applyTransform()
            r.allStates.add(st)
            r.pbrScenes.add(st to newScene)
            return st
        }
        val srcModel = source.modelInstance
        if (srcModel != null) {
            val inst = ModelInstance(srcModel.model)
            val st = copyCloneState(clonedSceneObj, source, modelInstance = inst)
            st.applyTransform()
            r.allStates.add(st)
            r.models.add(st to inst)
            return st
        }
        return null
    }

    // ---------- Отрисовка мира ----------

    private fun drawWorld(r: SceneRender) {
        camera.update()
        val is3d = r.models.isNotEmpty() || r.pbrScenes.isNotEmpty() ||
            r.scene.mode.equals("3d", ignoreCase = true)
        drawSky(r, is3d)
        if (r.pbrScenes.isNotEmpty()) {
            r.pbrManager?.let { mgr ->
                mgr.setCamera(camera)
                Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
                Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
                Gdx.gl.glDepthMask(true)
                mgr.update(Gdx.graphics.deltaTime)
                mgr.render()
                Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
            }
        }
        if (r.models.isNotEmpty()) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
            Gdx.gl.glDepthFunc(GL20.GL_LEQUAL)
            Gdx.gl.glDepthMask(true)
            modelBatch.begin(camera)
            for ((state, m) in r.models) {
                if (state.visible) modelBatch.render(m, environment)
            }
            modelBatch.end()
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        }
        if (r.decals.isNotEmpty()) {
            val is2dOnly = r.models.isEmpty() && r.pbrScenes.isEmpty()
            if (is2dOnly) {
                Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
                Gdx.gl.glDepthMask(false)
                val ordered = r.decals
                    .filter { (st, _) -> st.visible && st.alpha() > 0.01f }
                    .sortedWith(compareBy({ it.first.layer }, { it.first.layerOrder }))
                for ((_, d) in ordered) {
                    decalBatch.add(d)
                    decalBatch.flush()
                }
                Gdx.gl.glDepthMask(true)
            } else {
                for ((state, d) in r.decals) {
                    if (state.visible && state.alpha() > 0.01f) decalBatch.add(d)
                }
                decalBatch.flush()
            }
        }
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

    private data class ObjectTextEntry(
        val x: Float,
        val y: Float,
        val text: String,
        val size: Float,
        val fontName: String
    )

    private fun drawUi(title: String) {
        val activeRender = current
        val showSceneUi = (!isLoading || isSceneSwitching) && activeRender != null
        val visibleVars = if (showSceneUi && activeRender != null) {
            activeRender.scriptEngine.getVisibleVariableDisplays()
        } else {
            emptyList()
        }
        val speechBubbles = if (showSceneUi && activeRender != null) {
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
        val is3dScene = activeRender != null && (activeRender.models.isNotEmpty() || activeRender.pbrScenes.isNotEmpty())
        val visibleTexts = if (showSceneUi && activeRender != null) {
            activeRender.scriptEngine.getVisibleTextDisplays()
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
        val joysticks = if (showSceneUi && activeRender != null) {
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

        // Независимые экранные тексты (блоки «Задать текст», «Показать текст», «Цвет текста»)
        if (activeRender != null) {
            for (t in visibleTexts) {
                val px: Float
                val py: Float
                if (is3dScene) {
                    px = worldW * 0.5f + t.x
                    py = worldH * 0.5f + t.y
                } else {
                    val proj = Vector3(t.x, t.y, 0f)
                    viewport.project(proj)
                    proj.y = Gdx.graphics.height - proj.y
                    uiViewport.unproject(proj)
                    px = proj.x
                    py = proj.y
                }

                val tf = getFontFor(activeRender, t.fontName)
                val prevScaleX = tf.data.scaleX
                val prevScaleY = tf.data.scaleY
                val scale = (t.size / 26f).coerceIn(0.25f, 6f)
                tf.data.setScale(scale)
                val baseTxtColor = if (t.colorHex.isNotBlank()) {
                    resolveScriptColor(t.colorHex) ?: ICON
                } else {
                    ICON
                }
                tf.setColor(baseTxtColor.r, baseTxtColor.g, baseTxtColor.b, baseTxtColor.a * t.alpha.coerceIn(0f, 1f))
                layout.setText(tf, t.text)
                val drawX = when (t.align) {
                    "left" -> px
                    "right" -> px - layout.width
                    else -> px - layout.width * 0.5f
                }
                tf.draw(batch, t.text, drawX, py + layout.height * 0.5f)
                tf.data.setScale(prevScaleX, prevScaleY)
                tf.color = Color.WHITE
            }
        }
        font.data.setScale(1f)

        // Видимые переменные как независимый экранный текст с позицией, шрифтом, цветом, размером и подписью
        if (activeRender != null) {
            for (v in visibleVars) {
                val text = v.displayText()
                if (text.isEmpty()) continue
                val px: Float
                val py: Float
                if (is3dScene) {
                    px = worldW * 0.5f + v.x
                    py = worldH * 0.5f + v.y
                } else {
                    val proj = Vector3(v.x, v.y, 0f)
                    viewport.project(proj)
                    proj.y = Gdx.graphics.height - proj.y
                    uiViewport.unproject(proj)
                    px = proj.x
                    py = proj.y
                }

                val vf = getFontFor(activeRender, v.fontName)
                val prevScaleX = vf.data.scaleX
                val prevScaleY = vf.data.scaleY
                val scale = (v.size / 26f).coerceIn(0.25f, 6f)
                vf.data.setScale(scale)
                val baseVarColor = if (v.colorHex.isNotBlank()) {
                    resolveScriptColor(v.colorHex) ?: ICON
                } else {
                    ICON
                }
                vf.setColor(baseVarColor.r, baseVarColor.g, baseVarColor.b, baseVarColor.a * v.alpha.coerceIn(0f, 1f))
                layout.setText(vf, text)
                val drawX = when (v.align) {
                    "left" -> px
                    "right" -> px - layout.width
                    else -> px - layout.width * 0.5f
                }
                vf.draw(batch, text, drawX, py + layout.height * 0.5f)
                vf.data.setScale(prevScaleX, prevScaleY)
                vf.color = Color.WHITE
            }
        }
        font.color = Color.WHITE
        font.data.setScale(1f)

        if (isLoading) {
            if (showLoadingText && !isSceneSwitching) {
                layout.setText(font, title)
                font.draw(batch, title, (worldW - layout.width) * 0.5f, (worldH + layout.height) * 0.5f)
            }
        } else if (current == null) {
            font.draw(batch, title, 24f, worldH - 24f)
        }
        font.data.setScale(0.6f)
        if (debugOn) drawDebug()
        lastError?.let { font.draw(batch, "ошибка: $it", 24f, 60f) }
        GameMenuBridge.lastAudioError?.let { msg ->
            font.color = Color(0f, 0f, 0f, 0.85f)
            font.draw(batch, msg, 25f, 33f)
            font.color = Color(1f, 0.38f, 0.38f, 1f)
            font.draw(batch, msg, 24f, 34f)
            font.color = Color.WHITE
        }
        font.data.setScale(1f)
        batch.end()
    }

    private fun drawPanel() {
        val cx = menuCenterX()
        val cy = menuCenterY()
        val r = MENU_R
        if (isMenuHorizontal()) {
            val fullLeft = panelX(2) - SUB_R - 22f
            val curLeft = cx - (cx - fullLeft) * ease(menuAnim)
            val cLeft = curLeft + r
            drawCapsuleHorizontal(cLeft + 3f, cx + 3f, cy - 6f, r + 4f, SHADOW)
            drawCapsuleHorizontal(cLeft, cx, cy, r + 3f, RING)
            drawCapsuleHorizontal(cLeft, cx, cy, r, PANEL)
        } else {
            val fullBottom = panelY(2) - SUB_R - 22f
            val curBottom = cy - (cy - fullBottom) * ease(menuAnim)
            val cBottom = curBottom + r

            drawCapsule(cx + 3f, cy - 6f, cBottom - 6f, r + 4f, SHADOW)
            drawCapsule(cx, cy, cBottom, r + 3f, RING)
            drawCapsule(cx, cy, cBottom, r, PANEL)
        }
    }

    private fun drawCapsuleHorizontal(cxLeft: Float, cxRight: Float, cy: Float, r: Float, color: Color) {
        shapes.color = color
        shapes.circle(cxLeft, cy, r)
        shapes.circle(cxRight, cy, r)
        shapes.rect(cxLeft, cy - r, cxRight - cxLeft, r * 2f)
    }

    private fun drawCapsule(cx: Float, cyTop: Float, cyBottom: Float, r: Float, color: Color) {
        shapes.color = color
        shapes.circle(cx, cyTop, r)
        shapes.circle(cx, cyBottom, r)
        shapes.rect(cx - r, cyBottom, r * 2f, cyTop - cyBottom)
    }

    private fun drawSubItem(i: Int, s: Float) {
        val cx = panelX(i)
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

package com.most.youblock

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.SceneEditorBridge
import com.most.youblock.game.LoadedScene
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File
import java.util.concurrent.Executors

/**
 * Игра для одной сцены: libGDX рисует мир, Canvas рисует меню поверх.
 * Ориентация определяется мгновенно по project.json, а сама сцена, 3D-модели и текстуры
 * загружаются в фоновом потоке, чтобы запуск не зависал.
 */
class GameActivity : AndroidApplication() {

    private var forcedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    private var isVerticalProject = true
    private var loadingOverlay: View? = null
    private var overlaysController: GameOverlaysController? = null
    private var editorOverlay: SceneEditorOverlayView? = null
    private var editorMode = false
    private var sceneDirFile: File? = null
    private val saveExecutor = Executors.newSingleThreadExecutor()
    private var loadingShownAtMs = 0L
    private var dismissScheduled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        volumeControlStream = AudioManager.STREAM_MUSIC

        val scenePath = intent.getStringExtra(EXTRA_SCENE_DIR)
        editorMode = intent.getBooleanExtra(EXTRA_EDITOR_MODE, false)
        sceneDirFile = scenePath?.let { File(it) }
        val sceneHandle = sceneDirFile?.let { FileHandle(it) }

        isVerticalProject = sceneHandle?.let { SceneLoader.readIsVertical(it) } ?: false
        if (editorMode) {
            val isEn = AppSettings.getLanguage(this) == AppSettings.LANG_EN
            SceneEditorBridge.resetSession(
                sceneName = sceneDirFile?.name ?: "",
                isVertical = isVerticalProject,
                isEn = isEn
            )
        }
        updateOrientation(isSimulating = false)

        val config = AndroidApplicationConfiguration().apply {
            r = 8
            g = 8
            b = 8
            a = 0
            depth = 24
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        val root = FrameLayout(this)
        val glView = initializeForView(
            YouBlockGame(
                scenes = emptyList(),
                onExit = {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) finish()
                    }
                },
                externalMenu = true,
                showLoadingText = true,
                waitForLoadBeforeReady = true,
                onReady = {
                    runOnUiThread {
                        dismissLoadingOverlay(root)
                    }
                },
                asyncScenesSupplier = { loadProjectScenes(sceneDirFile) },
                editorMode = editorMode
            ),
            config
        )

        val loadingView = createLoadingOverlay()
        loadingOverlay = loadingView
        loadingShownAtMs = SystemClock.elapsedRealtime()

        window.setBackgroundDrawable(ColorDrawable(0xFF000000.toInt()))
        root.addView(
            glView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        if (editorMode) {
            val hud = SceneEditorOverlayView(
                context = this,
                onSave = { persistEditorChanges(showToast = true) },
                onBack = {
                    persistEditorChanges(showToast = false) {
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed) finish()
                        }
                    }
                },
                onSimulationChanged = { simulating ->
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            updateOrientation(simulating)
                        }
                    }
                }
            )
            editorOverlay = hud
            root.addView(
                hud,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        } else {
            val overlayLayer = FrameLayout(this)
            overlaysController = GameOverlaysController(this, overlayLayer)
            root.addView(
                overlayLayer,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            root.addView(
                MenuOverlayView(this),
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }

        root.addView(
            loadingView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)
    }

    private fun persistEditorChanges(showToast: Boolean, onDone: (() -> Unit)? = null) {
        val dir = sceneDirFile
        if (!editorMode || dir == null || !SceneEditorBridge.active) {
            onDone?.invoke()
            return
        }
        val camSnap = SceneEditorBridge.cameraSnapshot
        val objSnaps = SceneEditorBridge.transformSnapshots.toMap()
        val initSnaps = SceneEditorBridge.initialObjectSnapshots.toMap()
        val is3d = SceneEditorBridge.is3d
        val isSimulating = SceneEditorBridge.simulating
        saveExecutor.execute {
            var allOk = SceneAssetManager.saveSceneCamera(
                dir,
                SceneCameraConfig(
                    x = camSnap.x,
                    y = camSnap.y,
                    z = camSnap.z,
                    rotX = camSnap.rotX,
                    rotY = camSnap.rotY,
                    rotZ = camSnap.rotZ,
                    fov = camSnap.fov,
                    zoom = camSnap.zoom,
                    isCustom = true
                )
            )
            if (!isSimulating) {
                for ((id, t) in objSnaps) {
                    if (id.isNotEmpty()) {
                        val data = ObjectTransformData(
                            x = t.x,
                            y = t.y,
                            z = t.z,
                            rotX = t.rotX,
                            rotY = t.rotY,
                            rotZ = t.rotZ,
                            scaleX = t.scaleX,
                            scaleY = t.scaleY,
                            scaleZ = t.scaleZ,
                            rotation2d = t.rotation2d,
                            layer = t.layer
                        )
                        val blockRef = SceneEditorBridge.scriptBlockRefs[id]
                        val saved = if (blockRef != null) {
                            val initT = blockRef.initialTransform
                            val ok = SceneAssetManager.saveScriptBlockTransform(
                                ScriptBlockSaveSpec(
                                    scriptsFilePath = blockRef.scriptsFilePath,
                                    blockId = blockRef.blockId,
                                    blockIndex = blockRef.blockIndex,
                                    blockType = blockRef.blockType,
                                    targetName = blockRef.targetName,
                                    current = data,
                                    initial = ObjectTransformData(
                                        x = initT.x,
                                        y = initT.y,
                                        z = initT.z,
                                        rotX = initT.rotX,
                                        rotY = initT.rotY,
                                        rotZ = initT.rotZ,
                                        scaleX = initT.scaleX,
                                        scaleY = initT.scaleY,
                                        scaleZ = initT.scaleZ,
                                        rotation2d = initT.rotation2d,
                                        layer = initT.layer
                                    )
                                )
                            )
                            if (ok) {
                                SceneEditorBridge.scriptBlockRefs[id] = blockRef.copy(initialTransform = t)
                            }
                            ok
                        } else {
                            val initT = initSnaps[id] ?: t
                            val ok = SceneAssetManager.saveObjectTransformAsBlocks(
                                sceneDir = dir,
                                objectId = id,
                                is3d = is3d,
                                current = data,
                                initial = ObjectTransformData(
                                    x = initT.x,
                                    y = initT.y,
                                    z = initT.z,
                                    rotX = initT.rotX,
                                    rotY = initT.rotY,
                                    rotZ = initT.rotZ,
                                    scaleX = initT.scaleX,
                                    scaleY = initT.scaleY,
                                    scaleZ = initT.scaleZ,
                                    rotation2d = initT.rotation2d,
                                    layer = initT.layer
                                )
                            )
                            if (ok) {
                                SceneEditorBridge.initialObjectSnapshots[id] = t
                            }
                            ok
                        }
                        if (!saved) allOk = false
                    }
                }
                val uiSnaps = SceneEditorBridge.uiSnapshots.toMap()
                for ((uiId, ui) in uiSnaps) {
                    if (ui.scriptsFilePath.isEmpty()) continue
                    val ok = SceneAssetManager.saveUiBlockTransform(
                        UiBlockSaveSpec(
                            scriptsFilePath = ui.scriptsFilePath,
                            blockId = ui.blockId,
                            blockIndex = ui.blockIndex,
                            blockType = ui.blockType,
                            targetName = ui.name,
                            x = ui.x,
                            y = ui.y,
                            w = ui.w,
                            h = ui.h,
                            size = ui.size,
                            initX = ui.initX,
                            initY = ui.initY,
                            initW = ui.initW,
                            initH = ui.initH,
                            initSize = ui.initSize
                        )
                    )
                    if (ok) {
                        SceneEditorBridge.uiSnapshots[uiId] = ui.copy(
                            initX = ui.x,
                            initY = ui.y,
                            initW = ui.w,
                            initH = ui.h,
                            initSize = ui.size
                        )
                    } else {
                        allOk = false
                    }
                }
            }
            if (showToast) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(
                            this,
                            LanguageManager.get(if (allOk) "options_saved" else "error_action"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
            onDone?.invoke()
        }
    }

    private fun createLoadingOverlay(): View {
        val container = FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            isClickable = true
        }
        val label = TextView(this).apply {
            text = "Загрузка проекта"
            setTextColor(0xFFE4E6DE.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            gravity = Gravity.CENTER
            typeface = try {
                Typeface.createFromAsset(assets, "fonts/ui.ttf")
            } catch (_: Exception) {
                Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
        }
        container.addView(
            label,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return container
    }

    private fun dismissLoadingOverlay(root: FrameLayout) {
        val overlay = loadingOverlay ?: return
        if (dismissScheduled) return
        dismissScheduled = true
        val elapsed = SystemClock.elapsedRealtime() - loadingShownAtMs
        val remaining = (MIN_LOADING_MS - elapsed).coerceAtLeast(0L)
        overlay.postDelayed({
            if (isFinishing || isDestroyed || loadingOverlay !== overlay) return@postDelayed
            overlay.animate()
                .alpha(0f)
                .setDuration(180L)
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        if (loadingOverlay === overlay) {
                            overlay.visibility = View.GONE
                            root.removeView(overlay)
                            loadingOverlay = null
                        }
                    }
                })
                .start()
        }, remaining)
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (editorMode) {
            persistEditorChanges(showToast = false) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) finish()
                }
            }
        } else {
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        updateOrientation(if (editorMode) SceneEditorBridge.simulating else false)
        if (!editorMode) overlaysController?.start()
    }

    override fun onPause() {
        if (editorMode) {
            persistEditorChanges(showToast = false)
        } else {
            overlaysController?.stop()
        }
        super.onPause()
    }

    override fun onDestroy() {
        if (editorMode) {
            editorOverlay?.dispose()
            editorOverlay = null
            SceneEditorBridge.endSession()
        }
        overlaysController?.dispose()
        overlaysController = null
        saveExecutor.shutdown()
        super.onDestroy()
    }

    private fun updateOrientation(isSimulating: Boolean) {
        forcedOrientation = if (isVerticalProject || (editorMode && !isSimulating)) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        applyForcedOrientation()
    }

    private fun applyForcedOrientation() {
        if (requestedOrientation != forcedOrientation) {
            requestedOrientation = forcedOrientation
        }
    }

    /** Все сцены проекта: текущая первая, остальные — для блока «Перейти на сцену». */
    private fun loadProjectScenes(currentDir: File?): List<LoadedScene> {
        if (currentDir == null) return emptyList()
        val current = Gdx.files?.absolute(currentDir.absolutePath) ?: FileHandle(currentDir)
        val first = SceneLoader.loadScene(current) ?: return emptyList()
        val scenesDir = current.parent()
        if (!scenesDir.isDirectory) return listOf(first)
        val rest = scenesDir.list()
            .filter { it.isDirectory && it.path() != current.path() }
            .mapNotNull { SceneLoader.loadScene(it) }
        return listOf(first) + rest
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
        const val EXTRA_EDITOR_MODE = "editor_mode"
        private const val MIN_LOADING_MS = 500L
    }
}

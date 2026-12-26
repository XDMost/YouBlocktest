package com.most.youblock.game

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue

enum class EditorToolMode { MOVE, ROTATE, SCALE }
enum class EditorAxisMode { ALL, X, Y, Z }

/** Снимок трансформации объекта для сохранения в asset.json. */
data class EditorTransformSnapshot(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val scaleZ: Float = 1f,
    val rotation2d: Float = 0f,
    val layer: Int = 0
)

/** Ссылка на блок создания объекта или света в scripts.json. */
data class ScriptBlockRef(
    val scriptsFilePath: String,
    val blockId: String,
    val blockIndex: Int,
    val blockType: String,
    val targetName: String,
    val initialTransform: EditorTransformSnapshot
)

/** Снимок экранного 2D/UI элемента (джойстик, поле ввода, переменная, текст, видео) для режима редактирования UI. */
data class EditorUiElement(
    val id: String,
    val kind: String,
    val name: String,
    val label: String = "",
    val x: Float = 0f,
    val y: Float = 0f,
    val w: Float = 220f,
    val h: Float = 52f,
    val size: Float = 120f,
    val scriptsFilePath: String = "",
    val blockId: String = "",
    val blockIndex: Int = -1,
    val blockType: String = "",
    val initX: Float = 0f,
    val initY: Float = 0f,
    val initW: Float = 220f,
    val initH: Float = 52f,
    val initSize: Float = 120f
)

/**
 * Общее потокобезопасное состояние между реальным libGDX-рендером (YouBlockGame в editorMode)
 * и нативной Android-панелью редактора сцены в GameActivity (без Android-зависимостей).
 */
object SceneEditorBridge {
    const val CAMERA_ID = "__camera__"

    @Volatile var active: Boolean = false
    @Volatile var is3d: Boolean = false
    @Volatile var isVertical: Boolean = true
    @Volatile var sceneName: String = ""
    @Volatile var isEn: Boolean = false

    @Volatile var tool: EditorToolMode = EditorToolMode.MOVE
    @Volatile var axis: EditorAxisMode = EditorAxisMode.ALL
    @Volatile var selectedId: String? = null
    @Volatile var orbitMode: Boolean = false
    @Volatile var cameraPreview: Boolean = false
    @Volatile var simulating: Boolean = false
    @Volatile var objectItems: List<Pair<String, String>> = emptyList()

    @Volatile var uiEditMode: Boolean = false
    @Volatile var selectedUiId: String? = null
    @Volatile var uiElements: List<EditorUiElement> = emptyList()
    val uiSnapshots: ConcurrentHashMap<String, EditorUiElement> = ConcurrentHashMap()

    @Volatile var cameraSnapshot: SceneCameraData = SceneCameraData(isCustom = true)
    val transformSnapshots: ConcurrentHashMap<String, EditorTransformSnapshot> = ConcurrentHashMap()
    val initialObjectSnapshots: ConcurrentHashMap<String, EditorTransformSnapshot> = ConcurrentHashMap()
    val scriptBlockRefs: ConcurrentHashMap<String, ScriptBlockRef> = ConcurrentHashMap()

    @Volatile var stateVersion: Int = 0
    @Volatile var hudDirty: Boolean = false

    sealed class Command {
        data class Select(val id: String?) : Command()
        data class SetTool(val tool: EditorToolMode) : Command()
        data class SetAxis(val axis: EditorAxisMode) : Command()
        data class SetOrbitMode(val enabled: Boolean) : Command()
        data class SetCameraPreview(val enabled: Boolean) : Command()
        data class SetSimulating(val enabled: Boolean) : Command()
        data class UpdateCamera(val cam: SceneCameraData) : Command()
        data class UpdateObject(val id: String, val transform: EditorTransformSnapshot) : Command()
        data class SetUiEditMode(val enabled: Boolean) : Command()
        data class SelectUi(val id: String?) : Command()
        data class UpdateUiElement(
            val id: String,
            val x: Float,
            val y: Float,
            val w: Float,
            val h: Float,
            val size: Float
        ) : Command()
        data object AimCameraAtCenter : Command()
        data object ResetView : Command()
    }

    val commands: ConcurrentLinkedQueue<Command> = ConcurrentLinkedQueue()

    @Volatile var onStateChanged: (() -> Unit)? = null

    fun resetSession(sceneName: String, isVertical: Boolean, isEn: Boolean) {
        commands.clear()
        transformSnapshots.clear()
        initialObjectSnapshots.clear()
        scriptBlockRefs.clear()
        uiSnapshots.clear()
        uiElements = emptyList()
        uiEditMode = false
        selectedUiId = null
        objectItems = emptyList()
        selectedId = null
        tool = EditorToolMode.MOVE
        axis = EditorAxisMode.ALL
        orbitMode = false
        cameraPreview = false
        simulating = false
        is3d = false
        this.sceneName = sceneName
        this.isVertical = isVertical
        this.isEn = isEn
        cameraSnapshot = SceneCameraData(isCustom = true)
        stateVersion++
        hudDirty = true
        active = true
    }

    fun endSession() {
        active = false
        simulating = false
        uiEditMode = false
        commands.clear()
        onStateChanged = null
    }

    fun enqueue(cmd: Command) {
        commands.add(cmd)
    }

    fun notifyHud() {
        stateVersion++
        hudDirty = true
        onStateChanged?.invoke()
    }
}

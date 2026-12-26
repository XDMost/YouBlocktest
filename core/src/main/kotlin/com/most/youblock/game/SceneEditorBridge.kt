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
    val rotation2d: Float = 0f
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
    @Volatile var objectItems: List<Pair<String, String>> = emptyList()

    @Volatile var cameraSnapshot: SceneCameraData = SceneCameraData(isCustom = true)
    val transformSnapshots: ConcurrentHashMap<String, EditorTransformSnapshot> = ConcurrentHashMap()

    @Volatile var stateVersion: Int = 0
    @Volatile var hudDirty: Boolean = false

    sealed class Command {
        data class Select(val id: String?) : Command()
        data class SetTool(val tool: EditorToolMode) : Command()
        data class SetAxis(val axis: EditorAxisMode) : Command()
        data class SetOrbitMode(val enabled: Boolean) : Command()
        data class UpdateCamera(val cam: SceneCameraData) : Command()
        data class UpdateObject(val id: String, val transform: EditorTransformSnapshot) : Command()
        data object ResetView : Command()
    }

    val commands: ConcurrentLinkedQueue<Command> = ConcurrentLinkedQueue()

    @Volatile var onStateChanged: (() -> Unit)? = null

    fun resetSession(sceneName: String, isVertical: Boolean, isEn: Boolean) {
        commands.clear()
        transformSnapshots.clear()
        objectItems = emptyList()
        selectedId = null
        tool = EditorToolMode.MOVE
        axis = EditorAxisMode.ALL
        orbitMode = false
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

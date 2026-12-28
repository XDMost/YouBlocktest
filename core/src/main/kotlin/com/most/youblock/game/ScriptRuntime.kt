package com.most.youblock.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import net.mgsx.gltf.scene3d.attributes.PBRColorAttribute
import net.mgsx.gltf.scene3d.scene.Scene
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Один блок визуального скрипта, загруженный из scripts.json. */
data class RuntimeBrick(
    val typeId: String,
    val params: Map<String, String> = emptyMap(),
    val frozen: Boolean = false,
    val id: String = ""
) {
    fun str(key: String, fallback: String = ""): String = params[key] ?: fallback
    fun num(key: String, fallback: Float = 0f): Float {
        val raw = params[key]?.trim()?.replace(',', '.') ?: return fallback
        return raw.toFloatOrNull() ?: fallback
    }
}

/** Живое состояние объекта во время выполнения скриптов (2D или 3D). */
class ObjectRuntimeState(
    val sceneObject: SceneObject,
    var x: Float = sceneObject.x,
    var y: Float = sceneObject.y,
    var z: Float = sceneObject.z,
    val baseScale: Float = sceneObject.scale,
    var scalePercent: Float = 100f,
    /** Угол направления в стиле Pocket Code / Scratch: 0° — вверх, 90° — вправо, 180° — вниз, -90° — влево. */
    var directionDeg: Float = 90f - sceneObject.rotation2d,
    var visible: Boolean = true,
    var transparencyPercent: Float = 0f,
    var brightnessPercent: Float = 100f,
    var speechText: String? = null,
    var overlayText: String? = null,
    var overlayTextVisible: Boolean = true,
    var overlayTextUseCustomPos: Boolean = false,
    var overlayTextX: Float = 0f,
    var overlayTextY: Float = 200f,
    var overlayTextSize: Float = 24f,
    var overlayTextFont: String = "",
    var baseWidth: Float = 100f,
    var baseHeight: Float = 100f,
    var baseDepth: Float = 100f,
    var decal: Decal? = null,
    var modelInstance: ModelInstance? = null,
    var pbrScene: Scene? = null,
    var pbrInManager: Boolean = false,
    var modelFitScale: Float = 1f,
    val modelCenter: Vector3 = Vector3(),
    var lookIndex: Int = 0,
    var rotX: Float = sceneObject.rotX,
    var rotY: Float = sceneObject.rotY,
    var rotZ: Float = sceneObject.rotZ,
    var customRotation: Boolean = sceneObject.rotX != 0f || sceneObject.rotY != 0f || sceneObject.rotZ != 0f,
    var scaleXPercent: Float = sceneObject.scaleX * 100f,
    var scaleYPercent: Float = sceneObject.scaleY * 100f,
    var scaleZPercent: Float = sceneObject.scaleZ * 100f,
    var physicsEnabled: Boolean = false,
    var isStaticBody: Boolean = false,
    var vx: Float = 0f,
    var vy: Float = 0f,
    var moveVx: Float = 0f,
    var moveVy: Float = 0f,
    var vz: Float = 0f,
    var bounce: Float = 0f,
    var friction: Float = 0.15f,
    var modelLookIndex: Int = 0,
    var layer: Int = sceneObject.z.roundToInt(),
    var layerOrder: Int = 0,
    var meshCollider: StaticMeshCollider? = null,
    var prevX: Float = x,
    var prevY: Float = y,
    var prevZ: Float = z,
    var isLightMarker: Boolean = false,
    var lightType: String = "",
    var lightColorR: Float = 1f,
    var lightColorG: Float = 0.96f,
    var lightColorB: Float = 0.85f,
    var lightIntensity: Float = 1.5f,
    var lightRange: Float = 600f,
    var lightEnabled: Boolean = true
) {
    val name: String get() = sceneObject.name

    fun currentWidth(): Float = baseWidth * (scalePercent / 100f).coerceAtLeast(0.01f) * (scaleXPercent / 100f).coerceAtLeast(0.01f)
    fun currentHeight(): Float = baseHeight * (scalePercent / 100f).coerceAtLeast(0.01f) * (scaleYPercent / 100f).coerceAtLeast(0.01f)
    fun currentDepth(): Float = baseDepth * (scalePercent / 100f).coerceAtLeast(0.01f) * (scaleZPercent / 100f).coerceAtLeast(0.01f)
    fun alpha(): Float = (1f - transparencyPercent / 100f).coerceIn(0f, 1f)

    private var baseTintR: Float = 1f
    private var baseTintG: Float = 1f
    private var baseTintB: Float = 1f
    private var appliedBrightness: Float = 100f
    private var brightnessDirty: Boolean = false
    private val baseDiffuseColors = IdentityHashMap<Material, Color>()
    private val basePbrColors = IdentityHashMap<Material, Color>()
    private val baseEmissiveColors = IdentityHashMap<Material, Color?>()
    private val hasCapturedMaterials = IdentityHashMap<Material, Boolean>()

    fun resetMaterialColorCache() {
        baseDiffuseColors.clear()
        basePbrColors.clear()
        baseEmissiveColors.clear()
        hasCapturedMaterials.clear()
        appliedBrightness = 100f
        brightnessDirty = brightnessPercent != 100f
    }

    fun setBaseColor(r: Float, g: Float, b: Float) {
        baseTintR = r.coerceIn(0f, 1f)
        baseTintG = g.coerceIn(0f, 1f)
        baseTintB = b.coerceIn(0f, 1f)
        val col = Color(baseTintR, baseTintG, baseTintB, 1f)
        decal?.setColor(baseTintR, baseTintG, baseTintB, alpha())
        modelInstance?.materials?.forEach { m ->
            baseDiffuseColors[m] = Color(col)
            m.set(ColorAttribute.createDiffuse(col))
        }
        pbrScene?.modelInstance?.materials?.forEach { m ->
            basePbrColors[m] = Color(col)
            m.set(PBRColorAttribute.createBaseColorFactor(col))
        }
        brightnessDirty = true
        applyBrightnessIfNeeded()
    }

    private fun applyBrightnessIfNeeded() {
        if (!brightnessDirty && abs(appliedBrightness - brightnessPercent) < 0.001f) return
        val bp = brightnessPercent.coerceIn(0f, 200f)
        val mul = (bp / 100f).coerceIn(0f, 1f)
        val glow = ((bp - 100f) / 100f).coerceIn(0f, 1f)

        decal?.setColor(baseTintR * mul, baseTintG * mul, baseTintB * mul, alpha())

        modelInstance?.materials?.forEach { m ->
            if (!hasCapturedMaterials.containsKey(m)) {
                hasCapturedMaterials[m] = true
                val d = (m.get(ColorAttribute.Diffuse) as? ColorAttribute)?.color
                baseDiffuseColors[m] = if (d != null) Color(d) else Color(Color.WHITE)
                val em = (m.get(ColorAttribute.Emissive) as? ColorAttribute)?.color
                baseEmissiveColors[m] = em?.let { Color(it) }
            }
            val bd = baseDiffuseColors[m] ?: Color.WHITE
            m.set(ColorAttribute.createDiffuse(bd.r * mul, bd.g * mul, bd.b * mul, bd.a))
            val be = baseEmissiveColors[m]
            if (glow > 0.001f) {
                val er = ((be?.r ?: 0f) + glow).coerceIn(0f, 1f)
                val eg = ((be?.g ?: 0f) + glow).coerceIn(0f, 1f)
                val eb = ((be?.b ?: 0f) + glow).coerceIn(0f, 1f)
                m.set(ColorAttribute.createEmissive(er, eg, eb, 1f))
            } else if (be != null) {
                m.set(ColorAttribute.createEmissive(be.r, be.g, be.b, be.a))
            } else {
                m.remove(ColorAttribute.Emissive)
            }
        }

        pbrScene?.modelInstance?.materials?.forEach { m ->
            if (!hasCapturedMaterials.containsKey(m)) {
                hasCapturedMaterials[m] = true
                val p = (m.get(PBRColorAttribute.BaseColorFactor) as? PBRColorAttribute)?.color
                basePbrColors[m] = if (p != null) Color(p) else Color(Color.WHITE)
                val em = (m.get(ColorAttribute.Emissive) as? ColorAttribute)?.color
                baseEmissiveColors[m] = em?.let { Color(it) }
            }
            val bpCol = basePbrColors[m] ?: Color.WHITE
            m.set(PBRColorAttribute.createBaseColorFactor(Color(bpCol.r * mul, bpCol.g * mul, bpCol.b * mul, bpCol.a)))
            val be = baseEmissiveColors[m]
            if (glow > 0.001f) {
                val er = ((be?.r ?: 0f) + glow).coerceIn(0f, 1f)
                val eg = ((be?.g ?: 0f) + glow).coerceIn(0f, 1f)
                val eb = ((be?.b ?: 0f) + glow).coerceIn(0f, 1f)
                m.set(ColorAttribute.createEmissive(er, eg, eb, 1f))
            } else if (be != null) {
                m.set(ColorAttribute.createEmissive(be.r, be.g, be.b, be.a))
            } else {
                m.remove(ColorAttribute.Emissive)
            }
        }

        appliedBrightness = bp
        brightnessDirty = false
    }

    fun applyTransform() {
        val uniform = (scalePercent / 100f).coerceAtLeast(0.01f)
        val sx = uniform * (scaleXPercent / 100f).coerceAtLeast(0.01f)
        val sy = uniform * (scaleYPercent / 100f).coerceAtLeast(0.01f)
        val sz = uniform * (scaleZPercent / 100f).coerceAtLeast(0.01f)
        val a = alpha()

        decal?.let { d ->
            d.setDimensions(currentWidth(), currentHeight())
            d.setPosition(x, y, z)
            // При directionDeg = 90° объект стоит прямо (0° поворота вокруг Z)
            d.setRotationZ(90f - directionDeg)
            val mul = (brightnessPercent.coerceIn(0f, 200f) / 100f).coerceIn(0f, 1f)
            d.setColor(baseTintR * mul, baseTintG * mul, baseTintB * mul, a)
        }
        applyBrightnessIfNeeded()

        val yawDeg = if (customRotation) rotY else (90f - directionDeg)
        modelInstance?.let { inst ->
            inst.transform.idt()
                .translate(x, y, z)
                .rotate(Vector3.Y, yawDeg)
                .rotate(Vector3.X, rotX)
                .rotate(Vector3.Z, rotZ)
                .scale(modelFitScale * sx, modelFitScale * sy, modelFitScale * sz)
                .translate(-modelCenter.x, -modelCenter.y, -modelCenter.z)
        }

        pbrScene?.modelInstance?.let { inst ->
            inst.transform.idt()
                .translate(x, y, z)
                .rotate(Vector3.Y, yawDeg)
                .rotate(Vector3.X, rotX)
                .rotate(Vector3.Z, rotZ)
                .scale(modelFitScale * sx, modelFitScale * sy, modelFitScale * sz)
                .translate(-modelCenter.x, -modelCenter.y, -modelCenter.z)
        }
    }

    fun colliderTransform(out: Matrix4): Matrix4 {
        modelInstance?.let { return out.set(it.transform) }
        pbrScene?.modelInstance?.let { return out.set(it.transform) }
        val uniform = (scalePercent / 100f).coerceAtLeast(0.01f)
        val sx = uniform * (scaleXPercent / 100f).coerceAtLeast(0.01f)
        val sy = uniform * (scaleYPercent / 100f).coerceAtLeast(0.01f)
        val sz = uniform * (scaleZPercent / 100f).coerceAtLeast(0.01f)
        val yawDeg = if (customRotation) rotY else (90f - directionDeg)
        return out.idt()
            .translate(x, y, z)
            .rotate(Vector3.Y, yawDeg)
            .rotate(Vector3.X, rotX)
            .rotate(Vector3.Z, rotZ)
            .scale(modelFitScale * sx, modelFitScale * sy, modelFitScale * sz)
            .translate(-modelCenter.x, -modelCenter.y, -modelCenter.z)
    }

    fun setTexture(texture: Texture, baseObjectSize: Float) {
        val k = baseObjectSize / maxOf(texture.width, texture.height).coerceAtLeast(1)
        baseWidth = texture.width * k * baseScale
        baseHeight = texture.height * k * baseScale
        decal?.setTextureRegion(TextureRegion(texture))
        applyTransform()
    }

    fun containsPoint2d(wx: Float, wy: Float): Boolean {
        if (!visible) return false
        val hw = maxOf(currentWidth() * 0.5f, 28f)
        val hh = maxOf(currentHeight() * 0.5f, 28f)
        return abs(wx - x) <= hw && abs(wy - y) <= hh
    }
}

private class CompiledStack(
    val hat: RuntimeBrick,
    val bricks: List<RuntimeBrick>,
    /** Индекс перехода для CAP_START (если false -> else/end) и MID_BRANCH (пропуск else -> end). */
    val jumpForward: IntArray,
    /** Индекс начала цикла для CAP_END (только для repeat / forever). */
    val loopStart: IntArray
)

private class LoopFrame(
    val startIndex: Int,
    var remaining: Int,
    val isForever: Boolean
)

private class GlideState(
    val startX: Float,
    val startY: Float,
    val startZ: Float,
    val targetX: Float,
    val targetY: Float,
    val targetZ: Float,
    val duration: Float,
    val moveZ: Boolean = false,
    var elapsed: Float = 0f,
    val targetObj: ObjectRuntimeState? = null
)

private class ScriptFiber(
    val owner: ObjectRuntimeState,
    val stack: CompiledStack,
    var pc: Int = 0,
    var waitRemaining: Float = 0f,
    var glide: GlideState? = null,
    val loops: MutableList<LoopFrame> = mutableListOf(),
    val waitingFor: MutableList<ScriptFiber> = mutableListOf(),
    var finished: Boolean = false
)

/** Параметры отображения переменной как обычного текста на экране. */
data class VariableDisplay(
    val name: String,
    var value: String = "0",
    var label: String = "",
    var x: Float = 0f,
    var y: Float = 200f,
    var size: Float = 28f,
    var fontName: String = "",
    var align: String = "center",
    var colorHex: String = "",
    var alpha: Float = 1f,
    var visible: Boolean = false
) {
    fun displayText(): String = when {
        label.isEmpty() -> value
        label.contains("{v}") -> label.replace("{v}", value)
        else -> "$label $value"
    }
}

/** Параметры независимого экранного текста (не привязанного к видимоcти/координатам объекта). */
data class TextDisplay(
    val key: String,
    var text: String = "",
    var x: Float = 0f,
    var y: Float = 200f,
    var size: Float = 28f,
    var fontName: String = "",
    var align: String = "center",
    var colorHex: String = "",
    var alpha: Float = 1f,
    var visible: Boolean = false
)

/** Экранный виртуальный джойстик, управляемый касаниями. */
class JoystickState(
    val name: String,
    var x: Float = -110f,
    var y: Float = -200f,
    var size: Float = 120f,
    var knobX: Float = 0f,
    var knobY: Float = 0f,
    var pointerId: Int = -1,
    var visible: Boolean = true,
    var baseTextureName: String = "",
    var knobTextureName: String = "",
    var boundObjectName: String = "",
    var boundSpeed: Float = 220f
) {
    val radius: Float get() = (size * 0.5f).coerceAtLeast(24f)
    val axisX: Float get() = (knobX / radius).coerceIn(-1f, 1f)
    val axisY: Float get() = (knobY / radius).coerceIn(-1f, 1f)
    val power: Float get() = kotlin.math.sqrt(axisX * axisX + axisY * axisY).coerceIn(0f, 1f)
    val angleDeg: Float
        get() = if (power < 0.02f) 0f else MathUtils.atan2(axisX, axisY) * MathUtils.radiansToDegrees
}

/**
 * Кооперативный интерпретатор блоков Pocket Code для libGDX.
 * Работает внутри обычного цикла render() без дополнительных потоков.
 */
class ScriptEngine(
    val objects: List<ObjectRuntimeState>,
    private val lookTextures: List<Pair<String, Texture>>,
    private val soundFiles: Map<String, FileHandle>,
    private val baseObjectSize: Float,
    private val onSwitchScene: (String) -> Unit,
    private val objectLooks: Map<ObjectRuntimeState, List<Pair<String, Texture>>> = emptyMap(),
    private val onSpawnModel: (modelName: String, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, sx: Float, sy: Float, sz: Float) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    private val onCreatePrimitive: (shape: String, name: String, x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, rx: Float, ry: Float, rz: Float) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> },
    private val onSetObjectColor: (targetName: String, color: String) -> Unit = { _, _ -> },
    private val onRemoveModel: (modelName: String) -> Unit = {},
    private val onSetCameraPos: (x: Float, y: Float, z: Float) -> Unit = { _, _, _ -> },
    private val onMoveCamera: (dx: Float, dy: Float, dz: Float) -> Unit = { _, _, _ -> },
    private val onCameraLookAt: (x: Float, y: Float, z: Float) -> Unit = { _, _, _ -> },
    private val onSetCameraFov: (fov: Float) -> Unit = {},
    private val onCameraFollow: (targetName: String, ox: Float, oy: Float, oz: Float, viewMode: String) -> Unit = { _, _, _, _, _ -> },
    private val onCameraUnfollow: () -> Unit = {},
    private val onResetCamera: () -> Unit = {},
    private val onSetTouchRotateCamera: (enabled: Boolean, speed: Float) -> Unit = { _, _ -> },
    private val onRotateCamera: (pitchDelta: Float, yawDelta: Float) -> Unit = { _, _ -> },
    private val onSwitchModelLook: (obj: ObjectRuntimeState, lookName: String) -> Unit = { _, _ -> },
    private val onNextModelLook: (obj: ObjectRuntimeState) -> Unit = {},
    private val onPlayVideo: (videoName: String) -> Unit = {},
    private val onStopVideo: () -> Unit = {},
    private val onSetVideoRect: (x: Float, y: Float, w: Float, h: Float) -> Unit = { _, _, _, _ -> },
    private val onSetVideoFullscreen: (fullscreen: Boolean) -> Unit = {},
    private val is3dMode: Boolean = false,
    private val cameraForwardXZ: () -> Pair<Float, Float> = { 0f to -1f },
    private val onSetSky: (mode: String, color: String, image: String) -> Unit = { _, _, _ -> },
    private val onCreatePointLight: (name: String, x: Float, y: Float, z: Float, color: String, intensity: Float, range: Float) -> Unit = { _, _, _, _, _, _, _ -> },
    private val onCreateDirLight: (name: String, x: Float, y: Float, z: Float, rotX: Float, rotY: Float, color: String, intensity: Float) -> Unit = { _, _, _, _, _, _, _, _ -> },
    private val onSetAmbientLight: (color: String, intensity: Float) -> Unit = { _, _ -> },
    private val onSetLightPos: (name: String, x: Float, y: Float, z: Float) -> Unit = { _, _, _, _ -> },
    private val onSetLightColor: (name: String, color: String) -> Unit = { _, _ -> },
    private val onSetLightIntensity: (name: String, intensity: Float, range: Float) -> Unit = { _, _, _ -> },
    private val onToggleLight: (name: String, enabled: Boolean) -> Unit = { _, _ -> },
    private val onCloneObject: (source: ObjectRuntimeState, cloneName: String) -> ObjectRuntimeState? = { _, _ -> null },
    sceneScripts: List<SceneScriptFile> = emptyList()
) {
    companion object {
        private const val MAX_STEPS_PER_FRAME = 128
        private const val MAX_ACTIVE_MUSICS = 8
        private const val MAX_SAME_SOUND_CONCURRENT = 2
        private const val MUSIC_START_GRACE_MS = 180L
        private const val MAX_CLONES = 100
        private val HAT_TYPES = setOf(
            "when_started", "when_tapped", "when_released", "when_screen_tapped", "when_screen_released",
            "when_screen_held", "when_object_tapped", "when_object_released",
            "when_broadcast", "when_clone_started", "when_condition", "when_collides"
        )
    }

    private val stacksByObject = HashMap<ObjectRuntimeState, List<CompiledStack>>()
    private val globalOwners = HashSet<ObjectRuntimeState>()
    private val mutableObjectLooks = HashMap<ObjectRuntimeState, List<Pair<String, Texture>>>(objectLooks)
    private val spawnedClones = HashSet<ObjectRuntimeState>()
    private val activeFibers = ArrayList<ScriptFiber>()
    private val pendingSpawn = ArrayList<ScriptFiber>()
    private val conditionLatch = HashMap<Pair<ObjectRuntimeState, CompiledStack>, Boolean>()
    private val collisionLatch = HashMap<Pair<ObjectRuntimeState, CompiledStack>, Boolean>()
    private class PlayingMusic(
        val key: String,
        val music: Music,
        @Volatile var startedAtMs: Long = System.currentTimeMillis(),
        @Volatile var finished: Boolean = false
    )
    private val loadedSounds = HashMap<String, Sound>()
    private val activeMusics = ArrayList<PlayingMusic>()
    private val variables = LinkedHashMap<String, String>()
    private val variableDisplays = LinkedHashMap<String, VariableDisplay>()
    private val textDisplays = LinkedHashMap<String, TextDisplay>()
    private data class PendingPhysicsSpec(
        var physicsEnabled: Boolean? = null,
        var isStaticBody: Boolean? = null,
        var setVx: Float? = null,
        var setVy: Float? = null,
        var addVx: Float = 0f,
        var addVy: Float = 0f,
        var bounce: Float? = null,
        var friction: Float? = null
    )

    private val joysticks = LinkedHashMap<String, JoystickState>()
    private val pendingPhysicsByName = HashMap<String, PendingPhysicsSpec>()
    private val tmpColliderMat = Matrix4()
    private var gravityX = 0f
    // Физика работает с шагом не больше 1/30 с и ограниченной скоростью: иначе лаг кадра выбрасывает объекты
    private val maxPhysicsStep = 1f / 30f
    private val maxSpeed = 1500f
    private var gravityY = -500f
    private var lastDt = 0.016f
    private var globalVolume = 1f
    private var started = false
    private var disposed = false

    val hasAnyScripts: Boolean

    init {
        var totalStacks = 0
        for (obj in objects) {
            val compiled = compileObjectScripts(obj.sceneObject.scripts)
            if (compiled.isNotEmpty()) {
                stacksByObject[obj] = compiled
                totalStacks += compiled.size
            }
        }
        // Отдельные файлы скриптов сцены (выполняются независимо от конкретного объекта)
        for (sf in sceneScripts) {
            val compiled = compileObjectScripts(sf.bricks)
            if (compiled.isNotEmpty()) {
                val virtualOwner = ObjectRuntimeState(
                    sceneObject = SceneObject(name = sf.name, image = null, scripts = sf.bricks),
                    visible = false
                )
                stacksByObject[virtualOwner] = compiled
                globalOwners.add(virtualOwner)
                totalStacks += compiled.size
            }
        }
        hasAnyScripts = totalStacks > 0
    }

    fun start() {
        if (started || disposed) return
        started = true
        for ((owner, stacks) in stacksByObject) {
            for (stack in stacks) {
                if (stack.hat.typeId == "when_started") {
                    spawn(owner, stack)
                }
            }
        }
    }

    private val pressedObjects = HashSet<ObjectRuntimeState>()

    private fun isSelfTargetName(rawTarget: String): Boolean {
        val t = rawTarget.trim()
        return t.isEmpty() ||
            t.equals("себя", ignoreCase = true) ||
            t.equals("self", ignoreCase = true) ||
            t.equals("this", ignoreCase = true) ||
            t.equals("этот объект", ignoreCase = true)
    }

    private fun targetMatchesObject(owner: ObjectRuntimeState, rawTarget: String, obj: ObjectRuntimeState): Boolean {
        val t = rawTarget.trim()
        return if (isSelfTargetName(t)) {
            owner === obj
        } else {
            t.equals(obj.name, ignoreCase = true)
        }
    }

    private fun hasReleaseListenerFor(obj: ObjectRuntimeState): Boolean {
        for ((owner, allStacks) in stacksByObject) {
            for (stack in allStacks) {
                val tId = stack.hat.typeId
                if (tId == "when_released" || tId == "when_object_released") {
                    if (targetMatchesObject(owner, stack.hat.str("target"), obj)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    fun handleTap(worldX: Float, worldY: Float): Boolean {
        if (disposed || !hasAnyScripts) return false
        pressedObjects.clear()
        var hitAny = false
        var capturedRelease = false
        val topDown = objects.sortedWith(compareByDescending<ObjectRuntimeState> { it.layer }.thenByDescending { it.layerOrder })
        for (obj in topDown) {
            if (!obj.containsPoint2d(worldX, worldY)) continue
            if (!capturedRelease && hasReleaseListenerFor(obj)) {
                pressedObjects.add(obj)
                capturedRelease = true
            }
            for ((owner, allStacks) in stacksByObject) {
                for (stack in allStacks) {
                    val tId = stack.hat.typeId
                    if (tId == "when_object_tapped" || tId == "when_tapped") {
                        if (targetMatchesObject(owner, stack.hat.str("target"), obj)) {
                            spawn(owner, stack)
                            hitAny = true
                        }
                    }
                }
            }
            if (hitAny) break
        }
        return hitAny
    }

    fun handleRelease(worldX: Float, worldY: Float): Boolean {
        if (disposed || !hasAnyScripts) {
            pressedObjects.clear()
            return false
        }
        val releasedTargets = HashSet<ObjectRuntimeState>(pressedObjects)
        pressedObjects.clear()
        if (releasedTargets.isEmpty()) return false
        var firedAny = false
        for (obj in releasedTargets) {
            for ((owner, allStacks) in stacksByObject) {
                for (stack in allStacks) {
                    val tId = stack.hat.typeId
                    if (tId == "when_released" || tId == "when_object_released") {
                        if (targetMatchesObject(owner, stack.hat.str("target"), obj)) {
                            spawn(owner, stack)
                            firedAny = true
                        }
                    }
                }
            }
        }
        return firedAny
    }

    private fun getOrCreateDisplay(name: String): VariableDisplay =
        variableDisplays.getOrPut(name) {
            VariableDisplay(name = name, value = variables[name] ?: "0")
        }

    fun getVisibleVariableDisplays(): List<VariableDisplay> {
        if (variableDisplays.isEmpty()) return emptyList()
        return variableDisplays.values.filter { it.visible }
    }

    private fun resolveTextDisplayKey(owner: ObjectRuntimeState, brick: RuntimeBrick): String {
        val explicit = brick.str("target").trim()
        return if (explicit.isNotEmpty()) explicit.lowercase() else owner.name.ifBlank { "__text__" }.lowercase()
    }

    private fun getOrCreateTextDisplay(key: String): TextDisplay =
        textDisplays.getOrPut(key) { TextDisplay(key = key) }

    fun getVisibleTextDisplays(): List<TextDisplay> {
        if (textDisplays.isEmpty()) return emptyList()
        return textDisplays.values.filter { it.visible && it.text.isNotBlank() }
    }

    fun getVisibleJoysticks(): List<JoystickState> {
        if (joysticks.isEmpty()) return emptyList()
        return joysticks.values.filter { it.visible }
    }

    /** Применяет отложенные параметры физики, если блоки физики сработали раньше создания объекта. */
    fun onObjectSpawned(state: ObjectRuntimeState) {
        val spec = pendingPhysicsByName[state.name.lowercase()] ?: return
        spec.physicsEnabled?.let { state.physicsEnabled = it }
        spec.isStaticBody?.let { state.isStaticBody = it }
        spec.bounce?.let { state.bounce = it }
        spec.friction?.let { state.friction = it }
        if (state.isStaticBody) {
            state.vx = 0f
            state.vy = 0f
        } else {
            spec.setVx?.let { state.vx = it }
            spec.setVy?.let { state.vy = it }
            state.vx += spec.addVx
            state.vy += spec.addVy
        }
    }

    /** Очищает скрипты, образы и активные ветки удалённого объекта или клона. */
    fun onObjectRemoved(state: ObjectRuntimeState) {
        stacksByObject.remove(state)
        mutableObjectLooks.remove(state)
        spawnedClones.remove(state)
        pressedObjects.remove(state)
        for (f in activeFibers) {
            if (f.owner === state) f.finished = true
        }
        pendingSpawn.removeAll { it.owner === state }
        conditionLatch.keys.removeAll { it.first === state }
        collisionLatch.keys.removeAll { it.first === state }
    }

    private fun queuePendingPhysicsIfNamed(rawTarget: String, update: (PendingPhysicsSpec) -> Unit) {
        val t = rawTarget.trim()
        if (t.isEmpty() ||
            t.equals("себя", ignoreCase = true) ||
            t.equals("self", ignoreCase = true) ||
            t.equals("this", ignoreCase = true) ||
            t.equals("этот объект", ignoreCase = true)
        ) return
        val spec = pendingPhysicsByName.getOrPut(t.lowercase()) { PendingPhysicsSpec() }
        update(spec)
    }

    // Состояние касания экрана для блоков «При нажатии на экран» и «При зажатии»
    private var pressTime = 0f
    private var timerSec = 0f
    private var touchWorldX = 0f
    private var touchWorldY = 0f
    private var touchActive = false
    private var lastWorldW = 1f
    private var lastWorldH = 1f

    /** Точка касания в мировых координатах, выставляется игрой каждый кадр. */
    fun setTouchWorld(x: Float, y: Float, active: Boolean) {
        touchWorldX = x
        touchWorldY = y
        touchActive = active
    }

    private fun touchesObject(obj: ObjectRuntimeState): Boolean =
        touchActive && obj.visible && obj.containsPoint2d(touchWorldX, touchWorldY)

    private fun touchesEdge(obj: ObjectRuntimeState): Boolean {
        val halfW = obj.baseWidth * obj.scalePercent / 200f
        val halfH = obj.baseHeight * obj.scalePercent / 200f
        val left = -lastWorldW / 2f
        val right = lastWorldW / 2f
        val bottom = -lastWorldH / 2f
        val top = lastWorldH / 2f
        return obj.x - halfW <= left || obj.x + halfW >= right ||
            obj.y - halfH <= bottom || obj.y + halfH >= top
    }
    private val firedHolds = HashSet<Any>()
    private var wasScreenTouched = false

    private fun pollScreenInput(dt: Float) {
        val justTouched = Gdx.input.justTouched()
        if (justTouched) {
            for ((owner, allStacks) in stacksByObject) {
                for (stack in allStacks) {
                    if (stack.hat.typeId == "when_screen_tapped") spawn(owner, stack)
                }
            }
        }
        if (Gdx.input.isTouched) {
            wasScreenTouched = true
            pressTime += dt
            for ((owner, allStacks) in stacksByObject) {
                for (stack in allStacks) {
                    if (stack.hat.typeId != "when_screen_held" || firedHolds.contains(stack)) continue
                    val need = stack.hat.str("seconds", "1").replace(',', '.').toFloatOrNull() ?: 1f
                    if (pressTime >= need) {
                        firedHolds.add(stack)
                        spawn(owner, stack)
                    }
                }
            }
        } else {
            if (wasScreenTouched || justTouched) {
                wasScreenTouched = false
                for ((owner, allStacks) in stacksByObject) {
                    for (stack in allStacks) {
                        if (stack.hat.typeId == "when_screen_released") spawn(owner, stack)
                    }
                }
            }
            pressTime = 0f
            firedHolds.clear()
        }
    }

    fun update(delta: Float, worldW: Float, worldH: Float) {
        pollScreenInput(delta)
        timerSec += delta
        lastWorldW = worldW
        lastWorldH = worldH
        if (disposed) return
        if (!started) start()

        val dt = delta.coerceIn(0f, 0.05f)
        lastDt = dt
        val halfW = maxOf(worldW * 0.5f, 100f)
        val halfH = maxOf(worldH * 0.5f, 100f)

        // Запоминаем безопасную позицию до выполнения скриптов, джойстиков и физики
        for (obj in objects) {
            obj.prevX = obj.x
            obj.prevY = obj.y
            obj.prevZ = obj.z
        }

        if (hasAnyScripts) {
            evaluateEventTriggers()

            if (pendingSpawn.isNotEmpty()) {
                activeFibers.addAll(pendingSpawn)
                pendingSpawn.clear()
            }

            var i = 0
            while (i < activeFibers.size) {
                val fiber = activeFibers[i]
                if (!fiber.finished) {
                    stepFiber(fiber, dt, halfW, halfH)
                }
                i++
            }

            activeFibers.removeAll { it.finished }
            if (pendingSpawn.isNotEmpty()) {
                activeFibers.addAll(pendingSpawn)
                pendingSpawn.clear()
            }
        }

        // Автоматическое движение объектов, привязанных к джойстикам (в 3D по плоскости XZ относительно камеры)
        if (joysticks.isNotEmpty()) {
            for (j in joysticks.values) {
                if (!j.visible || j.boundObjectName.isEmpty() || j.power <= 0.02f) continue
                for (target in objects) {
                    if (target.name.equals(j.boundObjectName, ignoreCase = true)) {
                        moveByJoystick(target, j, j.boundSpeed, dt)
                    }
                }
            }
        }

        stepPhysics(dt, halfW, halfH)

        for (obj in objects) {
            obj.applyTransform()
        }
    }

    private fun moveByJoystick(target: ObjectRuntimeState, j: JoystickState, speed: Float, dt: Float) {
        if (is3dMode) {
            val (rawFx, rawFz) = cameraForwardXZ()
            val len = kotlin.math.sqrt(rawFx * rawFx + rawFz * rawFz)
            val fx = if (len > 0.001f) rawFx / len else 0f
            val fz = if (len > 0.001f) rawFz / len else -1f
            // right = forward × up(0,1,0) = (-fz, fx)
            val rx = -fz
            val rz = fx
            val moveX = fx * j.axisY + rx * j.axisX
            val moveZ = fz * j.axisY + rz * j.axisX
            target.x += moveX * speed * dt
            target.z += moveZ * speed * dt
            if (moveX * moveX + moveZ * moveZ > 0.0004f) {
                target.customRotation = true
                target.rotY = MathUtils.atan2(moveX, moveZ) * MathUtils.radiansToDegrees
            }
        } else {
            target.x += j.axisX * speed * dt
            target.y += j.axisY * speed * dt
            // Текущая скорость движения: отскок от края отражает именно её
            target.moveVx = j.axisX * speed
            target.moveVy = j.axisY * speed
            target.directionDeg = normalizeAngle(j.angleDeg)
        }
    }

    private fun stepPhysics(dtRaw: Float, halfW: Float, halfH: Float) {
        if (dtRaw <= 0f) return
        val dt = minOf(dtRaw, maxPhysicsStep)
        var anyDynamic = false
        for (obj in objects) {
            if (!obj.physicsEnabled || obj.isStaticBody || !obj.visible) continue
            anyDynamic = true
            obj.vx += gravityX * dt
            obj.vy += gravityY * dt
            obj.vx = obj.vx.coerceIn(-maxSpeed, maxSpeed)
            obj.vy = obj.vy.coerceIn(-maxSpeed, maxSpeed)
            obj.vz = obj.vz.coerceIn(-maxSpeed, maxSpeed)
            obj.x += obj.vx * dt
            obj.y += obj.vy * dt
            if (is3dMode) {
                obj.z += obj.vz * dt
            }
            obj.applyTransform()
        }
        if (!anyDynamic) return

        // Парное разрешение столкновений: треугольные меш-коллайдеры для 3D-карт + AABB для боксов
        val resolvedAgainstMesh = HashSet<ObjectRuntimeState>()
        for (i in objects.indices) {
            val a = objects[i]
            if (!a.physicsEnabled || !a.visible) continue
            for (j in i + 1 until objects.size) {
                val b = objects[j]
                if (!b.physicsEnabled || !b.visible) continue
                if (a.isStaticBody && b.isStaticBody) continue

                if (is3dMode) {
                    val staticMeshBody = when {
                        a.isStaticBody && a.meshCollider != null -> a
                        b.isStaticBody && b.meshCollider != null -> b
                        else -> null
                    }
                    if (staticMeshBody != null) {
                        val dynamicBody = if (staticMeshBody === a) b else a
                        val useCurrentAsPrev = !resolvedAgainstMesh.add(dynamicBody)
                        resolveDynamicVsStaticMesh(dynamicBody, staticMeshBody, dt, useCurrentAsPrev)
                        continue
                    }
                }

                val dx = b.x - a.x
                val dy = b.y - a.y
                val dz = b.z - a.z
                val overlapX = (a.currentWidth() + b.currentWidth()) * 0.5f - abs(dx)
                val overlapY = (a.currentHeight() + b.currentHeight()) * 0.5f - abs(dy)
                val overlapZ = if (is3dMode) {
                    (a.currentDepth() + b.currentDepth()) * 0.5f - abs(dz)
                } else {
                    Float.POSITIVE_INFINITY
                }
                if (overlapX <= 0f || overlapY <= 0f || overlapZ <= 0f) continue

                val e = maxOf(a.bounce, b.bounce).coerceIn(0f, 1f)
                val fr = (1f - maxOf(a.friction, b.friction).coerceIn(0f, 1f) * dt * 8f).coerceIn(0f, 1f)

                val landingOnStaticTop = is3dMode && (
                    (!a.isStaticBody && b.isStaticBody && a.vy <= 0f &&
                        a.prevY - a.currentHeight() * 0.5f >= b.y + b.currentHeight() * 0.5f - minOf(6f, b.currentHeight() * 0.25f)) ||
                        (!b.isStaticBody && a.isStaticBody && b.vy <= 0f &&
                            b.prevY - b.currentHeight() * 0.5f >= a.y + a.currentHeight() * 0.5f - minOf(6f, a.currentHeight() * 0.25f))
                    )

                if (!landingOnStaticTop && is3dMode && overlapZ < overlapX && overlapZ < overlapY) {
                    val sign = if (dz >= 0f) 1f else -1f
                    when {
                        !a.isStaticBody && !b.isStaticBody -> {
                            a.z -= sign * overlapZ * 0.5f
                            b.z += sign * overlapZ * 0.5f
                            val relVz = b.vz - a.vz
                            if (relVz * sign < 0f) {
                                val rest = if (e > 0.001f && abs(relVz) > 25f) e else 0f
                                val impulse = -(1f + rest) * relVz * 0.5f
                                a.vz -= impulse
                                b.vz += impulse
                            }
                            a.vx *= fr; b.vx *= fr
                        }
                        !a.isStaticBody -> {
                            a.z -= sign * overlapZ
                            if (a.vz * sign > 0f) {
                                a.vz = if (e > 0.001f && abs(a.vz) > 25f) -a.vz * e else 0f
                            }
                            a.vx *= fr
                            if (abs(a.vx) < 0.5f) a.vx = 0f
                        }
                        else -> {
                            b.z += sign * overlapZ
                            if (b.vz * sign < 0f) {
                                b.vz = if (e > 0.001f && abs(b.vz) > 25f) -b.vz * e else 0f
                            }
                            b.vx *= fr
                            if (abs(b.vx) < 0.5f) b.vx = 0f
                        }
                    }
                } else if (!landingOnStaticTop && overlapX < overlapY) {
                    val sign = if (dx >= 0f) 1f else -1f
                    when {
                        !a.isStaticBody && !b.isStaticBody -> {
                            a.x -= sign * overlapX * 0.5f
                            b.x += sign * overlapX * 0.5f
                            val relVx = b.vx - a.vx
                            if (relVx * sign < 0f) {
                                val rest = if (e > 0.001f && abs(relVx) > 25f) e else 0f
                                val impulse = -(1f + rest) * relVx * 0.5f
                                a.vx -= impulse
                                b.vx += impulse
                            }
                            if (is3dMode) { a.vz *= fr; b.vz *= fr }
                        }
                        !a.isStaticBody -> {
                            a.x -= sign * overlapX
                            if (a.vx * sign > 0f) {
                                a.vx = if (e > 0.001f && abs(a.vx) > 25f) -a.vx * e else 0f
                            }
                            if (is3dMode) {
                                a.vz *= fr
                                if (abs(a.vz) < 0.5f) a.vz = 0f
                            }
                        }
                        else -> {
                            b.x += sign * overlapX
                            if (b.vx * sign < 0f) {
                                b.vx = if (e > 0.001f && abs(b.vx) > 25f) -b.vx * e else 0f
                            }
                            if (is3dMode) {
                                b.vz *= fr
                                if (abs(b.vz) < 0.5f) b.vz = 0f
                            }
                        }
                    }
                } else {
                    val sign = if (dy >= 0f) 1f else -1f
                    when {
                        !a.isStaticBody && !b.isStaticBody -> {
                            a.y -= sign * overlapY * 0.5f
                            b.y += sign * overlapY * 0.5f
                            val relVy = b.vy - a.vy
                            if (relVy * sign < 0f) {
                                val rest = if (e > 0.001f && abs(relVy) > 25f) e else 0f
                                val impulse = -(1f + rest) * relVy * 0.5f
                                a.vy -= impulse
                                b.vy += impulse
                            }
                            a.vx *= fr; b.vx *= fr
                            if (is3dMode) { a.vz *= fr; b.vz *= fr }
                        }
                        !a.isStaticBody -> {
                            a.y -= sign * overlapY
                            if (a.vy * sign > 0f) a.vy = if (e > 0.001f && abs(a.vy) > 25f) -a.vy * e else 0f
                            a.vx *= fr
                            if (abs(a.vx) < 0.5f) a.vx = 0f
                            if (is3dMode) {
                                a.vz *= fr
                                if (abs(a.vz) < 0.5f) a.vz = 0f
                            }
                        }
                        else -> {
                            b.y += sign * overlapY
                            if (b.vy * sign < 0f) b.vy = if (e > 0.001f && abs(b.vy) > 25f) -b.vy * e else 0f
                            b.vx *= fr
                            if (abs(b.vx) < 0.5f) b.vx = 0f
                            if (is3dMode) {
                                b.vz *= fr
                                if (abs(b.vz) < 0.5f) b.vz = 0f
                            }
                        }
                    }
                }
            }
        }
    }

    private fun resolveDynamicVsStaticMesh(
        dyn: ObjectRuntimeState,
        stat: ObjectRuntimeState,
        dt: Float,
        useCurrentAsPrev: Boolean = false
    ) {
        val collider = stat.meshCollider ?: return
        stat.colliderTransform(tmpColliderMat)
        val hx = (dyn.currentWidth() * 0.5f).coerceAtLeast(1f)
        val hy = (dyn.currentHeight() * 0.5f).coerceAtLeast(1f)
        val hz = (dyn.currentDepth() * 0.5f).coerceAtLeast(1f)
        val e = maxOf(dyn.bounce, stat.bounce).coerceIn(0f, 1f)
        val f = maxOf(dyn.friction, stat.friction).coerceIn(0f, 1f)

        val resolved = collider.resolveDynamicBox(
            transform = tmpColliderMat,
            prevX = if (useCurrentAsPrev) dyn.x else dyn.prevX,
            prevY = if (useCurrentAsPrev) dyn.y else dyn.prevY,
            prevZ = if (useCurrentAsPrev) dyn.z else dyn.prevZ,
            curX = dyn.x,
            curY = dyn.y,
            curZ = dyn.z,
            hx = hx,
            hy = hy,
            hz = hz,
            vx = dyn.vx,
            vy = dyn.vy,
            vz = dyn.vz,
            bounce = e,
            friction = f,
            dt = dt
        )
        dyn.x = resolved.x
        dyn.y = resolved.y
        dyn.z = resolved.z
        dyn.vx = resolved.vx
        dyn.vy = resolved.vy
        dyn.vz = resolved.vz
    }

    private fun evaluateEventTriggers() {
        for ((owner, stacks) in stacksByObject) {
            for (stack in stacks) {
                when (stack.hat.typeId) {
                    "when_condition" -> {
                        val key = owner to stack
                        val result = evaluateCondition(owner, stack.hat.str("cond"))
                        val wasTrue = conditionLatch[key] ?: false
                        conditionLatch[key] = result
                        if (result && !wasTrue) {
                            spawn(owner, stack)
                        }
                    }
                    "when_collides" -> {
                        val key = owner to stack
                        val selfName = stack.hat.str("selfTarget").trim()
                        val targetName = stack.hat.str("target").trim()
                        val sources = if (!isSelfTargetName(selfName)) {
                            objects.filter { it.name.equals(selfName, ignoreCase = true) }
                        } else {
                            if (objects.contains(owner)) listOf(owner) else emptyList()
                        }
                        val hit = sources.any { src ->
                            src.visible && objects.any { other ->
                                other !== src &&
                                    other.visible &&
                                    (targetName.isEmpty() || other.name.equals(targetName, ignoreCase = true)) &&
                                    overlapsObjects(src, other)
                            }
                        }
                        val wasHit = collisionLatch[key] ?: false
                        collisionLatch[key] = hit
                        if (hit && !wasHit) {
                            spawn(owner, stack)
                        }
                    }
                }
            }
        }
    }

    private fun overlapsObjects(a: ObjectRuntimeState, b: ObjectRuntimeState): Boolean {
        if (!is3dMode) {
            val aw = a.currentWidth() * 0.5f
            val ah = a.currentHeight() * 0.5f
            val bw = b.currentWidth() * 0.5f
            val bh = b.currentHeight() * 0.5f
            return abs(a.x - b.x) < (aw + bw) && abs(a.y - b.y) < (ah + bh)
        }
        val aCol = if (a.isStaticBody) a.meshCollider else null
        val bCol = if (b.isStaticBody) b.meshCollider else null
        if (bCol != null && aCol == null) {
            b.colliderTransform(tmpColliderMat)
            return bCol.overlapsBox(tmpColliderMat, a.x, a.y, a.z, a.currentWidth() * 0.5f, a.currentHeight() * 0.5f, a.currentDepth() * 0.5f)
        }
        if (aCol != null && bCol == null) {
            a.colliderTransform(tmpColliderMat)
            return aCol.overlapsBox(tmpColliderMat, b.x, b.y, b.z, b.currentWidth() * 0.5f, b.currentHeight() * 0.5f, b.currentDepth() * 0.5f)
        }
        return abs(a.x - b.x) < (a.currentWidth() + b.currentWidth()) * 0.5f &&
            abs(a.y - b.y) < (a.currentHeight() + b.currentHeight()) * 0.5f &&
            abs(a.z - b.z) < (a.currentDepth() + b.currentDepth()) * 0.5f
    }

    private fun spawn(owner: ObjectRuntimeState, stack: CompiledStack): ScriptFiber {
        val fiber = ScriptFiber(owner, stack)
        pendingSpawn.add(fiber)
        return fiber
    }

    private fun stepFiber(fiber: ScriptFiber, dt: Float, halfW: Float, halfH: Float) {
        if (fiber.waitingFor.isNotEmpty()) {
            fiber.waitingFor.removeAll { it.finished }
            if (fiber.waitingFor.isNotEmpty()) return
        }

        if (fiber.waitRemaining > 0f) {
            fiber.waitRemaining -= dt
            if (fiber.waitRemaining > 0f) return
        }

        fiber.glide?.let { g ->
            g.elapsed += dt
            val t = if (g.duration <= 0.001f) 1f else (g.elapsed / g.duration).coerceIn(0f, 1f)
            val mover = g.targetObj ?: fiber.owner
            mover.x = MathUtils.lerp(g.startX, g.targetX, t)
            mover.y = MathUtils.lerp(g.startY, g.targetY, t)
            if (g.moveZ) {
                mover.z = MathUtils.lerp(g.startZ, g.targetZ, t)
            }
            if (t >= 1f) {
                fiber.glide = null
            } else {
                return
            }
        }

        var steps = 0
        val bricks = fiber.stack.bricks
        while (!fiber.finished && steps < MAX_STEPS_PER_FRAME) {
            if (fiber.pc >= bricks.size) {
                fiber.finished = true
                return
            }
            val brick = bricks[fiber.pc]
            steps++
            val yieldFrame = executeBrick(fiber, brick, halfW, halfH)
            if (yieldFrame || fiber.finished || fiber.waitRemaining > 0f || fiber.glide != null || fiber.waitingFor.isNotEmpty()) {
                return
            }
        }
    }

    private fun executeBrick(
        fiber: ScriptFiber,
        brick: RuntimeBrick,
        halfW: Float,
        halfH: Float
    ): Boolean {
        val obj = fiber.owner
        val idx = fiber.pc

        // Замороженный блок пропускается (если это начало цикла/условия — пропускаем весь блок, включая «Иначе»)
        if (brick.frozen) {
            var jump = fiber.stack.jumpForward.getOrElse(idx) { -1 }
            if (jump >= 0 && (brick.typeId == "repeat" || brick.typeId == "forever" || brick.typeId == "if_cond" || brick.typeId == "if_else")) {
                if ((brick.typeId == "if_cond" || brick.typeId == "if_else") &&
                    fiber.stack.bricks.getOrNull(jump)?.typeId == "else_branch"
                ) {
                    val endAfterElse = fiber.stack.jumpForward.getOrElse(jump) { -1 }
                    if (endAfterElse >= 0) jump = endAfterElse
                }
                fiber.pc = jump + 1
            } else {
                fiber.pc = idx + 1
            }
            return false
        }

        when (brick.typeId) {
            // ---------- События (отправка сообщений) ----------
            "broadcast" -> {
                triggerBroadcast(brick.str("msg"))
                fiber.pc++
            }
            "broadcast_wait" -> {
                val spawned = triggerBroadcast(brick.str("msg"))
                fiber.waitingFor.addAll(spawned)
                fiber.pc++
                return spawned.isNotEmpty()
            }

            // ---------- Управление ----------
            "wait" -> {
                val sec = evalNumber(obj, brick.str("sec", "1"), 1f).coerceAtLeast(0f)
                fiber.waitRemaining = sec
                fiber.pc++
                return true
            }
            "repeat" -> {
                val times = evalNumber(obj, brick.str("times", "10"), 10f).toInt().coerceAtLeast(0)
                if (times <= 0) {
                    val jump = fiber.stack.jumpForward[idx]
                    fiber.pc = if (jump >= 0) jump + 1 else idx + 1
                } else {
                    fiber.loops.add(LoopFrame(startIndex = idx, remaining = times, isForever = false))
                    fiber.pc++
                }
            }
            "forever" -> {
                val endIdx = fiber.stack.jumpForward.getOrElse(idx) { -1 }
                if (fiber.loops.isEmpty() && endIdx >= 0 && endIdx + 1 < fiber.stack.bricks.size) {
                    val nextType = fiber.stack.bricks[endIdx + 1].typeId
                    if (nextType != "end_loop" && nextType != "end_if" && nextType != "else_branch") {
                        pendingSpawn.add(ScriptFiber(owner = fiber.owner, stack = fiber.stack, pc = endIdx + 1))
                    }
                }
                fiber.loops.add(LoopFrame(startIndex = idx, remaining = 0, isForever = true))
                fiber.pc++
            }
            "if_cond", "if_else" -> {
                if (evaluateCondition(obj, brick.str("cond"))) {
                    fiber.pc++
                } else {
                    val jump = fiber.stack.jumpForward.getOrElse(idx) { -1 }
                    fiber.pc = if (jump >= 0) jump + 1 else idx + 1
                }
            }
            "else_branch" -> {
                val jump = fiber.stack.jumpForward.getOrElse(idx) { -1 }
                fiber.pc = if (jump >= 0) jump + 1 else idx + 1
            }
            "end_loop" -> {
                val loopStartIdx = fiber.stack.loopStart[idx]
                val frame = fiber.loops.lastOrNull { it.startIndex == loopStartIdx }
                if (frame == null) {
                    fiber.pc++
                } else if (frame.isForever) {
                    fiber.pc = frame.startIndex + 1
                    return true
                } else {
                    frame.remaining--
                    if (frame.remaining > 0) {
                        fiber.pc = frame.startIndex + 1
                        return true
                    } else {
                        fiber.loops.remove(frame)
                        fiber.pc++
                    }
                }
            }
            "end_if" -> {
                fiber.pc++
            }
            "start_scene" -> {
                val sceneName = brick.str("scene").trim()
                if (sceneName.isNotEmpty()) {
                    onSwitchScene(sceneName)
                }
                fiber.finished = true
                return true
            }
            "stop_script" -> {
                val mode = brick.str("mode").lowercase()
                when {
                    mode.contains("все") || mode.contains("all") -> {
                        for (f in activeFibers) f.finished = true
                        pendingSpawn.clear()
                    }
                    mode.contains("друг") || mode.contains("other") -> {
                        for (f in activeFibers) {
                            if (f !== fiber && f.owner === obj) f.finished = true
                        }
                    }
                    else -> fiber.finished = true
                }
                return true
            }
            "clone_self" -> {
                val rawName = brick.str("name").ifBlank { brick.str("target") }
                val cloneName = evalText(obj, rawName).trim()
                if (spawnedClones.size < MAX_CLONES) {
                    val created = onCloneObject(obj, cloneName)
                    if (created != null) {
                        spawnedClones.add(created)
                        val srcStacks = stacksByObject[obj]
                        if (!srcStacks.isNullOrEmpty()) {
                            for (stack in srcStacks) {
                                if (stack.hat.typeId == "when_clone_started") {
                                    val hatName = evalText(created, stack.hat.str("name")).trim()
                                    if (hatName.isEmpty() || hatName.equals(cloneName, ignoreCase = true)) {
                                        spawn(created, stack)
                                    }
                                }
                            }
                        }
                        for (gOwner in globalOwners) {
                            val gStacks = stacksByObject[gOwner] ?: continue
                            for (stack in gStacks) {
                                if (stack.hat.typeId == "when_clone_started") {
                                    val hatName = evalText(created, stack.hat.str("name")).trim()
                                    if (hatName.isEmpty() || hatName.equals(cloneName, ignoreCase = true)) {
                                        spawn(created, stack)
                                    }
                                }
                            }
                        }
                    }
                }
                fiber.pc++
            }

            // ---------- Движение ----------
            "place_at" -> {
                val x = evalNumber(obj, brick.str("x", "0"), obj.x)
                val y = evalNumber(obj, brick.str("y", "0"), obj.y)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.x = x; t.y = y
                }
                fiber.pc++
            }
            "set_x" -> {
                val x = evalNumber(obj, brick.str("x", "0"), obj.x)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.x = x
                fiber.pc++
            }
            "set_y" -> {
                val y = evalNumber(obj, brick.str("y", "0"), obj.y)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.y = y
                fiber.pc++
            }
            "change_x" -> {
                val dx = evalNumber(obj, brick.str("dx", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.x += dx
                fiber.pc++
            }
            "change_y" -> {
                val dy = evalNumber(obj, brick.str("dy", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.y += dy
                fiber.pc++
            }
            "move_steps" -> {
                val steps = evalNumber(obj, brick.str("steps", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    val rad = t.directionDeg * MathUtils.degreesToRadians
                    t.x += MathUtils.sin(rad) * steps
                    t.y += MathUtils.cos(rad) * steps
                }
                fiber.pc++
            }
            "turn_right" -> {
                val deg = evalNumber(obj, brick.str("deg", "15"), 15f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.directionDeg = normalizeAngle(t.directionDeg + deg)
                }
                fiber.pc++
            }
            "turn_left" -> {
                val deg = evalNumber(obj, brick.str("deg", "15"), 15f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.directionDeg = normalizeAngle(t.directionDeg - deg)
                }
                fiber.pc++
            }
            "point_direction" -> {
                val deg = evalNumber(obj, brick.str("deg", "90"), 90f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.directionDeg = normalizeAngle(deg)
                }
                fiber.pc++
            }
            "glide" -> {
                val mover = resolvePhysicsTargets(obj, brick.str("target")).firstOrNull() ?: obj
                val dur = evalNumber(obj, brick.str("sec", "1"), 1f).coerceAtLeast(0.01f)
                val tx = evalNumber(obj, brick.str("x", "0"), mover.x)
                val ty = evalNumber(obj, brick.str("y", "0"), mover.y)
                fiber.glide = GlideState(mover.x, mover.y, mover.z, tx, ty, mover.z, dur, moveZ = false, targetObj = mover)
                fiber.pc++
                return true
            }
            "glide_3d" -> {
                val mover = resolvePhysicsTargets(obj, brick.str("target")).firstOrNull() ?: obj
                val dur = evalNumber(obj, brick.str("sec", "1"), 1f).coerceAtLeast(0.01f)
                val tx = evalNumber(obj, brick.str("x", mover.x.toString()), mover.x)
                val ty = evalNumber(obj, brick.str("y", mover.y.toString()), mover.y)
                val tz = evalNumber(obj, brick.str("z", mover.z.toString()), mover.z)
                fiber.glide = GlideState(mover.x, mover.y, mover.z, tx, ty, tz, dur, moveZ = true, targetObj = mover)
                fiber.pc++
                return true
            }
            "bounce_edge" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    val hw = t.currentWidth() * 0.5f
                    val hh = t.currentHeight() * 0.5f
                    val rad = t.directionDeg * MathUtils.degreesToRadians
                    val moving = abs(t.moveVx) + abs(t.moveVy) > 0.01f
                    var vx = if (moving) t.moveVx else MathUtils.sin(rad)
                    var vy = if (moving) t.moveVy else MathUtils.cos(rad)
                    var bounced = false
                    if (t.x + hw > halfW) {
                        t.x = halfW - hw; vx = -abs(vx); bounced = true
                    } else if (t.x - hw < -halfW) {
                        t.x = -halfW + hw; vx = abs(vx); bounced = true
                    }
                    if (t.y + hh > halfH) {
                        t.y = halfH - hh; vy = -abs(vy); bounced = true
                    } else if (t.y - hh < -halfH) {
                        t.y = -halfH + hh; vy = abs(vy); bounced = true
                    }
                    if (bounced) {
                        t.directionDeg = normalizeAngle(MathUtils.atan2(vx, vy) * MathUtils.radiansToDegrees)
                    }
                }
                fiber.pc++
            }

            // ---------- Образы ----------
            "show" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.visible = true
                fiber.pc++
            }
            "hide" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.visible = false
                fiber.pc++
            }
            "set_size" -> {
                val sz = evalNumber(obj, brick.str("size", "100"), 100f).coerceIn(1f, 2000f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.scalePercent = sz
                fiber.pc++
            }
            "change_size" -> {
                val d = evalNumber(obj, brick.str("delta", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.scalePercent = (t.scalePercent + d).coerceIn(1f, 2000f)
                fiber.pc++
            }
            "set_transparency" -> {
                val a = evalNumber(obj, brick.str("alpha", "0"), 0f).coerceIn(0f, 100f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.transparencyPercent = a
                fiber.pc++
            }
            "change_transparency" -> {
                val d = evalNumber(obj, brick.str("delta", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.transparencyPercent = (t.transparencyPercent + d).coerceIn(0f, 100f)
                }
                fiber.pc++
            }
            "set_brightness" -> {
                val br = evalNumber(obj, brick.str("brightness", "100"), 100f).coerceIn(0f, 200f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.brightnessPercent = br
                fiber.pc++
            }
            "change_brightness" -> {
                val d = evalNumber(obj, brick.str("delta", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.brightnessPercent = (t.brightnessPercent + d).coerceIn(0f, 200f)
                }
                fiber.pc++
            }
            "say_text" -> {
                val txt = evalText(obj, brick.str("text")).trim().takeIf { it.isNotEmpty() }
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.speechText = txt
                fiber.pc++
            }
            "set_text" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val d = getOrCreateTextDisplay(key)
                d.text = evalText(obj, brick.str("text"))
                if (d.text.isNotBlank()) d.visible = true
                fiber.pc++
            }
            "change_text" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val d = getOrCreateTextDisplay(key)
                d.text += evalText(obj, brick.str("text"))
                if (d.text.isNotBlank()) d.visible = true
                fiber.pc++
            }
            "show_text" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val d = getOrCreateTextDisplay(key)
                brick.params["x"]?.let { rawX -> d.x = evalNumber(obj, rawX, d.x) }
                brick.params["y"]?.let { rawY -> d.y = evalNumber(obj, rawY, d.y) }
                brick.params["size"]?.takeIf { it.isNotBlank() }?.let { rawS ->
                    d.size = evalNumber(obj, rawS, d.size).coerceIn(6f, 200f)
                }
                brick.params["align"]?.takeIf { it.isNotBlank() }?.let { rawA ->
                    val norm = rawA.trim().lowercase()
                    if (norm in setOf("left", "center", "right")) d.align = norm
                }
                brick.params["color"]?.takeIf { it.isNotBlank() }?.let { rawC ->
                    d.colorHex = rawC.trim().trim('\'', '"')
                }
                brick.params["alpha"]?.takeIf { it.isNotBlank() }?.let { rawOp ->
                    val pct = evalNumber(obj, rawOp, 100f).coerceIn(0f, 100f)
                    d.alpha = (pct / 100f).coerceIn(0f, 1f)
                }
                d.visible = true
                fiber.pc++
            }
            "hide_text" -> {
                val key = resolveTextDisplayKey(obj, brick)
                textDisplays[key]?.visible = false
                fiber.pc++
            }
            "set_text_pos" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val d = getOrCreateTextDisplay(key)
                d.x = evalNumber(obj, brick.str("x", d.x.toString()), d.x)
                d.y = evalNumber(obj, brick.str("y", d.y.toString()), d.y)
                fiber.pc++
            }
            "set_text_size" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val d = getOrCreateTextDisplay(key)
                d.size = evalNumber(obj, brick.str("size", "28"), d.size).coerceIn(6f, 200f)
                fiber.pc++
            }
            "set_text_font" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val rawFont = brick.str("font").trim()
                val normalized = if (
                    rawFont.equals("По умолчанию", ignoreCase = true) ||
                    rawFont.equals("Default", ignoreCase = true)
                ) "" else rawFont
                getOrCreateTextDisplay(key).fontName = normalized
                fiber.pc++
            }
            "set_text_color" -> {
                val key = resolveTextDisplayKey(obj, brick)
                val rawColor = evalText(obj, brick.str("color", "#FFFFFF")).trim().trim('\'', '"')
                getOrCreateTextDisplay(key).colorHex = rawColor
                fiber.pc++
            }
            "set_look" -> {
                val targetLook = brick.str("look").trim()
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    if (t.modelInstance != null || t.pbrScene != null) {
                        if (targetLook.isNotEmpty()) onSwitchModelLook(t, targetLook)
                    } else {
                        val looks = mutableObjectLooks[t].orEmpty().ifEmpty { lookTextures }
                        val matchIdx = looks.indexOfFirst { it.first.equals(targetLook, ignoreCase = true) }
                            .takeIf { it >= 0 }
                            ?: lookTextures.indexOfFirst { it.first.equals(targetLook, ignoreCase = true) }
                                .takeIf { it >= 0 }
                                ?.let { spriteIdx ->
                                    t.setTexture(lookTextures[spriteIdx].second, baseObjectSize)
                                    t.lookIndex = spriteIdx
                                    -2
                                } ?: -1
                        if (matchIdx >= 0) {
                            t.lookIndex = matchIdx
                            t.setTexture(looks[matchIdx].second, baseObjectSize)
                        }
                    }
                }
                fiber.pc++
            }
            "next_look" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    if (t.modelInstance != null || t.pbrScene != null) {
                        onNextModelLook(t)
                    } else {
                        val looks = mutableObjectLooks[t].orEmpty().ifEmpty { lookTextures }
                        if (looks.isNotEmpty()) {
                            t.lookIndex = (t.lookIndex + 1) % looks.size
                            t.setTexture(looks[t.lookIndex].second, baseObjectSize)
                        }
                    }
                }
                fiber.pc++
            }
            "go_to_front_layer" -> {
                val maxLayer = objects.maxOfOrNull { it.layer } ?: 0
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.layer = maxLayer + 1
                }
                fiber.pc++
            }
            "go_to_back_layer" -> {
                val minLayer = objects.minOfOrNull { it.layer } ?: 0
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.layer = minLayer - 1
                }
                fiber.pc++
            }
            "change_layer" -> {
                val deltaLayer = evalNumber(obj, brick.str("delta", "1"), 1f).roundToInt()
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.layer += deltaLayer
                }
                fiber.pc++
            }
            "set_layer" -> {
                val targetLayer = evalNumber(obj, brick.str("layer", "0"), 0f).roundToInt()
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.layer = targetLayer
                }
                fiber.pc++
            }
            "set_background" -> {
                val color = evalText(obj, brick.str("color", "#000000"))
                onSetSky("цвет", color, "")
                fiber.pc++
            }
            "set_sky" -> {
                val mode = evalText(obj, brick.str("mode", "цвет"))
                val color = evalText(obj, brick.str("color", "небо"))
                val image = evalText(obj, brick.str("image"))
                onSetSky(mode, color, image)
                fiber.pc++
            }

            // ---------- Звуки ----------
            "play_sound" -> {
                val soundName = brick.str("sound").trim()
                playSound(soundName)
                fiber.pc++
            }
            "stop_sounds" -> {
                stopAllAudio()
                fiber.pc++
            }
            "set_volume" -> {
                globalVolume = (evalNumber(obj, brick.str("vol", "100"), 100f) / 100f).coerceIn(0f, 1f)
                updateActiveMusicVolume()
                fiber.pc++
            }
            "change_volume" -> {
                val deltaVol = evalNumber(obj, brick.str("delta", "-10"), -10f) / 100f
                globalVolume = (globalVolume + deltaVol).coerceIn(0f, 1f)
                updateActiveMusicVolume()
                fiber.pc++
            }

            // ---------- Данные ----------
            "set_var" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val raw = brick.str("value")
                    val evaluated = FormulaEngine.eval(raw) { key -> resolveFormulaValue(obj, key) }
                    val finalVal = evaluated?.asText()
                        ?: if (FormulaEngine.hasMarkedVar(raw)) {
                            FormulaEngine.replaceMarkedVars(raw) { key -> resolveFormulaValue(obj, key) }
                        } else raw
                    variables[name] = finalVal
                    getOrCreateDisplay(name).value = finalVal
                }
                fiber.pc++
            }
            "change_var" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val cur = variables[name]?.replace(',', '.')?.toFloatOrNull() ?: 0f
                    val delta = evalNumber(obj, brick.str("delta", "1"), 1f)
                    val finalVal = formatNumber(cur + delta)
                    variables[name] = finalVal
                    getOrCreateDisplay(name).value = finalVal
                }
                fiber.pc++
            }
            "show_var" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val d = getOrCreateDisplay(name)
                    d.value = variables[name] ?: d.value
                    brick.params["x"]?.let { rawX -> d.x = evalNumber(obj, rawX, d.x) }
                    brick.params["y"]?.let { rawY -> d.y = evalNumber(obj, rawY, d.y) }
                    brick.params["size"]?.takeIf { it.isNotBlank() }?.let { rawS ->
                        d.size = evalNumber(obj, rawS, d.size).coerceIn(6f, 200f)
                    }
                    brick.params["align"]?.takeIf { it.isNotBlank() }?.let { rawA ->
                        val norm = rawA.trim().lowercase()
                        if (norm in setOf("left", "center", "right")) d.align = norm
                    }
                    brick.params["color"]?.takeIf { it.isNotBlank() }?.let { rawC ->
                        d.colorHex = rawC.trim().trim('\'', '"')
                    }
                    brick.params["alpha"]?.takeIf { it.isNotBlank() }?.let { rawOp ->
                        val pct = evalNumber(obj, rawOp, 100f).coerceIn(0f, 100f)
                        d.alpha = (pct / 100f).coerceIn(0f, 1f)
                    }
                    d.visible = true
                }
                fiber.pc++
            }
            "hide_var" -> {
                val name = brick.str("name").trim()
                variableDisplays[name]?.visible = false
                fiber.pc++
            }
            "set_var_pos" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val d = getOrCreateDisplay(name)
                    d.x = evalNumber(obj, brick.str("x", d.x.toString()), d.x)
                    d.y = evalNumber(obj, brick.str("y", d.y.toString()), d.y)
                }
                fiber.pc++
            }
            "set_var_size" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val d = getOrCreateDisplay(name)
                    d.size = evalNumber(obj, brick.str("size", "28"), d.size).coerceIn(6f, 200f)
                }
                fiber.pc++
            }
            "set_var_font" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val rawFont = brick.str("font").trim()
                    val normalized = if (
                        rawFont.equals("По умолчанию", ignoreCase = true) ||
                        rawFont.equals("Default", ignoreCase = true)
                    ) "" else rawFont
                    getOrCreateDisplay(name).fontName = normalized
                }
                fiber.pc++
            }
            "set_var_color" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val rawColor = evalText(obj, brick.str("color", "#FFFFFF")).trim().trim('\'', '"')
                    getOrCreateDisplay(name).colorHex = rawColor
                }
                fiber.pc++
            }
            "set_var_text" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    getOrCreateDisplay(name).label = brick.str("text")
                }
                fiber.pc++
            }

            // ---------- 3D и Камера ----------
            "spawn_model" -> {
                val modelName = brick.str("model").trim()
                val mx = evalNumber(obj, brick.str("x", "0"), 0f)
                val my = evalNumber(obj, brick.str("y", "0"), 0f)
                val mz = evalNumber(obj, brick.str("z", "0"), 0f)
                val rx = evalNumber(obj, brick.str("rotX", "0"), 0f)
                val ry = evalNumber(obj, brick.str("rotY", "0"), 0f)
                val rz = evalNumber(obj, brick.str("rotZ", "0"), 0f)
                val sx = evalNumber(obj, brick.str("sx", "100"), 100f).coerceAtLeast(1f)
                val sy = evalNumber(obj, brick.str("sy", "100"), 100f).coerceAtLeast(1f)
                val sz = evalNumber(obj, brick.str("sz", "100"), 100f).coerceAtLeast(1f)
                if (modelName.isNotEmpty()) {
                    onSpawnModel(modelName, mx, my, mz, rx, ry, rz, sx, sy, sz)
                }
                fiber.pc++
            }
            "remove_model" -> {
                val modelName = brick.str("name").trim()
                if (modelName.isNotEmpty()) {
                    onRemoveModel(modelName)
                }
                fiber.pc++
            }
            "set_pos_3d" -> {
                val x = evalNumber(obj, brick.str("x", obj.x.toString()), obj.x)
                val y = evalNumber(obj, brick.str("y", obj.y.toString()), obj.y)
                val z = evalNumber(obj, brick.str("z", obj.z.toString()), obj.z)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.x = x; t.y = y; t.z = z
                }
                fiber.pc++
            }
            "change_pos_3d" -> {
                val dx = evalNumber(obj, brick.str("dx", "0"), 0f)
                val dy = evalNumber(obj, brick.str("dy", "0"), 0f)
                val dz = evalNumber(obj, brick.str("dz", "0"), 0f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.x += dx; t.y += dy; t.z += dz
                }
                fiber.pc++
            }
            "rotate_3d" -> {
                val rx = evalNumber(obj, brick.str("rx", "0"), 0f)
                val ry = evalNumber(obj, brick.str("ry", "0"), 0f)
                val rz = evalNumber(obj, brick.str("rz", "0"), 0f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.customRotation = true
                    t.rotX += rx; t.rotY += ry; t.rotZ += rz
                }
                fiber.pc++
            }
            "set_rotation_3d" -> {
                val rx = evalNumber(obj, brick.str("rx", obj.rotX.toString()), obj.rotX)
                val ry = evalNumber(obj, brick.str("ry", obj.rotY.toString()), obj.rotY)
                val rz = evalNumber(obj, brick.str("rz", obj.rotZ.toString()), obj.rotZ)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.customRotation = true
                    t.rotX = rx; t.rotY = ry; t.rotZ = rz
                }
                fiber.pc++
            }
            "rotate_x" -> {
                val deg = evalNumber(obj, brick.str("deg", "15"), 15f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.customRotation = true
                    t.rotX += deg
                }
                fiber.pc++
            }
            "rotate_y" -> {
                val deg = evalNumber(obj, brick.str("deg", "15"), 15f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.customRotation = true
                    t.rotY += deg
                }
                fiber.pc++
            }
            "rotate_z" -> {
                val deg = evalNumber(obj, brick.str("deg", "15"), 15f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.customRotation = true
                    t.rotZ += deg
                }
                fiber.pc++
            }
            "look_at_object" -> {
                val targetName = brick.str("target").trim()
                val sources = resolvePhysicsTargets(obj, brick.str("selfTarget"))
                val target = if (targetName.isNotEmpty()) {
                    objects.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                } else null
                if (target != null) {
                    for (src in sources) {
                        if (src === target) continue
                        val dx = target.x - src.x
                        val dy = target.y - src.y
                        val dz = target.z - src.z
                        if (is3dMode) {
                            if (dx * dx + dz * dz > 0.0001f) {
                                src.customRotation = true
                                src.rotY = MathUtils.atan2(dx, dz) * MathUtils.radiansToDegrees
                            }
                        } else if (dx * dx + dy * dy > 0.0001f) {
                            src.directionDeg = normalizeAngle(MathUtils.atan2(dx, dy) * MathUtils.radiansToDegrees)
                        }
                    }
                }
                fiber.pc++
            }
            "set_camera_pos" -> {
                val cx = evalNumber(obj, brick.str("x", "0"), 0f)
                val cy = evalNumber(obj, brick.str("y", "150"), 150f)
                val cz = evalNumber(obj, brick.str("z", "600"), 600f)
                onSetCameraPos(cx, cy, cz)
                fiber.pc++
            }
            "move_camera" -> {
                val dx = evalNumber(obj, brick.str("dx", "0"), 0f)
                val dy = evalNumber(obj, brick.str("dy", "0"), 0f)
                val dz = evalNumber(obj, brick.str("dz", "0"), 0f)
                onMoveCamera(dx, dy, dz)
                fiber.pc++
            }
            "camera_look_at" -> {
                val tx = evalNumber(obj, brick.str("x", "0"), 0f)
                val ty = evalNumber(obj, brick.str("y", "0"), 0f)
                val tz = evalNumber(obj, brick.str("z", "0"), 0f)
                onCameraLookAt(tx, ty, tz)
                fiber.pc++
            }
            "rotate_camera" -> {
                val dp = evalNumber(obj, brick.str("pitch", "0"), 0f)
                val dy = evalNumber(obj, brick.str("yaw", "15"), 15f)
                onRotateCamera(dp, dy)
                fiber.pc++
            }
            "camera_touch_rotate" -> {
                val mode = brick.str("mode", "включить").trim().lowercase()
                val enabled = !(mode.contains("выкл") || mode.contains("off") || mode.contains("нет") || mode == "false" || mode == "0")
                val speed = evalNumber(obj, brick.str("speed", "0.35"), 0.35f).coerceIn(0.05f, 3f)
                onSetTouchRotateCamera(enabled, speed)
                fiber.pc++
            }
            "set_camera_fov" -> {
                val fov = evalNumber(obj, brick.str("fov", "60"), 60f).coerceIn(15f, 120f)
                onSetCameraFov(fov)
                fiber.pc++
            }
            "camera_follow_object" -> {
                val target = brick.str("target").trim()
                val ox = evalNumber(obj, brick.str("ox", "0"), 0f)
                val oy = evalNumber(obj, brick.str("oy", "150"), 150f)
                val oz = evalNumber(obj, brick.str("oz", "600"), 600f)
                val rawMode = brick.str("viewMode", "от третьего лица").trim().lowercase()
                val viewMode = when {
                    rawMode.contains("перв") || rawMode.contains("first") -> "first"
                    rawMode.contains("втор") || rawMode.contains("second") -> "second"
                    else -> "third"
                }
                if (target.isNotEmpty()) {
                    onCameraFollow(target, ox, oy, oz, viewMode)
                }
                fiber.pc++
            }
            "camera_unfollow" -> {
                onCameraUnfollow()
                fiber.pc++
            }
            "reset_camera" -> {
                onResetCamera()
                fiber.pc++
            }
            "create_primitive" -> {
                val shape = brick.str("shape", "квадрат").trim()
                val primName = brick.str("name", "фигура1").trim().ifEmpty { "фигура1" }
                val px = evalNumber(obj, brick.str("x", "0"), 0f)
                val py = evalNumber(obj, brick.str("y", "0"), 0f)
                val pz = evalNumber(obj, brick.str("z", "0"), 0f)
                val sx = evalNumber(obj, brick.str("sx", "100"), 100f).coerceAtLeast(1f)
                val sy = evalNumber(obj, brick.str("sy", "100"), 100f).coerceAtLeast(1f)
                val sz = evalNumber(obj, brick.str("sz", "100"), 100f).coerceAtLeast(1f)
                val rx = evalNumber(obj, brick.str("rotX", "0"), 0f)
                val ry = evalNumber(obj, brick.str("rotY", "0"), 0f)
                val rz = evalNumber(obj, brick.str("rotZ", "0"), 0f)
                onCreatePrimitive(shape, primName, px, py, pz, sx, sy, sz, rx, ry, rz)
                fiber.pc++
            }
            "set_object_size" -> {
                val sx = evalNumber(obj, brick.str("sx", "100"), 100f).coerceIn(1f, 5000f)
                val sy = evalNumber(obj, brick.str("sy", "100"), 100f).coerceIn(1f, 5000f)
                val sz = evalNumber(obj, brick.str("sz", "100"), 100f).coerceIn(1f, 5000f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.scaleXPercent = sx
                    t.scaleYPercent = sy
                    t.scaleZPercent = sz
                }
                fiber.pc++
            }
            "set_scale_xyz" -> {
                val sx = evalNumber(obj, brick.str("sx", "100"), 100f).coerceIn(1f, 5000f)
                val sy = evalNumber(obj, brick.str("sy", "100"), 100f).coerceIn(1f, 5000f)
                val sz = evalNumber(obj, brick.str("sz", "100"), 100f).coerceIn(1f, 5000f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.scaleXPercent = sx
                    t.scaleYPercent = sy
                    t.scaleZPercent = sz
                }
                fiber.pc++
            }
            "change_scale_xyz" -> {
                val dx = evalNumber(obj, brick.str("dx", "10"), 10f)
                val dy = evalNumber(obj, brick.str("dy", "10"), 10f)
                val dz = evalNumber(obj, brick.str("dz", "10"), 10f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.scaleXPercent = (t.scaleXPercent + dx).coerceIn(1f, 5000f)
                    t.scaleYPercent = (t.scaleYPercent + dy).coerceIn(1f, 5000f)
                    t.scaleZPercent = (t.scaleZPercent + dz).coerceIn(1f, 5000f)
                }
                fiber.pc++
            }
            "set_object_color" -> {
                val targetName = brick.str("target").trim()
                val col = brick.str("color", "белый").trim()
                if (targetName.isNotEmpty()) {
                    onSetObjectColor(targetName, col)
                }
                fiber.pc++
            }

            // ---------- Поля ввода и Джойстик ----------
            "create_textfield" -> {
                val name = brick.str("name").trim()
                val fx = evalNumber(obj, brick.str("x", "0"), 0f)
                val fy = evalNumber(obj, brick.str("y", "0"), 0f)
                val fw = evalNumber(obj, brick.str("w", "220"), 220f).coerceAtLeast(60f)
                val fh = evalNumber(obj, brick.str("h", "52"), 52f).coerceAtLeast(36f)
                if (name.isNotEmpty()) {
                    GameMenuBridge.setOrUpdateTextField(name) { prev ->
                        (prev ?: TextFieldOverlayState(name = name)).copy(
                            x = fx, y = fy, w = fw, h = fh, visible = true
                        )
                    }
                }
                fiber.pc++
            }
            "set_textfield_placeholder" -> {
                val name = brick.str("name").trim()
                val ph = brick.str("text")
                if (name.isNotEmpty()) {
                    GameMenuBridge.setOrUpdateTextField(name) { prev ->
                        (prev ?: TextFieldOverlayState(name = name)).copy(placeholder = ph)
                    }
                }
                fiber.pc++
            }
            "set_textfield_text" -> {
                val name = brick.str("name").trim()
                val txt = brick.str("text")
                if (name.isNotEmpty()) {
                    GameMenuBridge.setOrUpdateTextField(name) { prev ->
                        val base = prev ?: TextFieldOverlayState(name = name)
                        base.copy(text = txt, version = base.version + 1)
                    }
                }
                fiber.pc++
            }
            "get_textfield_text" -> {
                val fieldName = brick.str("name").trim()
                val varName = brick.str("var").trim()
                if (fieldName.isNotEmpty() && varName.isNotEmpty()) {
                    val value = GameMenuBridge.getTextFieldValue(fieldName)
                    variables[varName] = value
                    getOrCreateDisplay(varName).value = value
                }
                fiber.pc++
            }
            "remove_textfield" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    GameMenuBridge.removeTextField(name)
                }
                fiber.pc++
            }
            "show_joystick" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                val jx = evalNumber(obj, brick.str("x", "-110"), -110f)
                val jy = evalNumber(obj, brick.str("y", "-200"), -200f)
                val jSize = evalNumber(obj, brick.str("size", "120"), 120f).coerceIn(60f, 320f)
                val j = joysticks.getOrPut(name) { JoystickState(name = name) }
                j.x = jx
                j.y = jy
                j.size = jSize
                j.visible = true
                fiber.pc++
            }
            "hide_joystick" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                joysticks[name]?.let {
                    it.visible = false
                    it.knobX = 0f
                    it.knobY = 0f
                    it.pointerId = -1
                }
                fiber.pc++
            }
            "bind_joystick_var" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                val axis = brick.str("axis").trim().lowercase()
                val varName = brick.str("var").trim()
                if (varName.isNotEmpty()) {
                    val j = joysticks[name]
                    val outVal = when {
                        axis.contains("y") -> j?.axisY ?: 0f
                        axis.contains("уг") || axis.contains("angle") -> j?.angleDeg ?: 0f
                        axis.contains("сил") || axis.contains("pow") -> j?.power ?: 0f
                        else -> j?.axisX ?: 0f
                    }
                    val formatted = formatNumber(outVal)
                    variables[varName] = formatted
                    getOrCreateDisplay(varName).value = formatted
                }
                fiber.pc++
            }
            "move_with_joystick" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                val speed = evalNumber(obj, brick.str("speed", "220"), 220f)
                val j = joysticks[name]
                if (j != null && j.visible && j.power > 0.02f) {
                    for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                        moveByJoystick(t, j, speed, lastDt)
                    }
                }
                fiber.pc++
            }
            "bind_joystick_object" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                val target = brick.str("target").trim()
                val speed = evalNumber(obj, brick.str("speed", "220"), 220f)
                val j = joysticks.getOrPut(name) { JoystickState(name = name) }
                j.boundObjectName = target
                j.boundSpeed = speed
                fiber.pc++
            }
            "set_joystick_texture" -> {
                val name = brick.str("name").trim().ifEmpty { "joy1" }
                val part = brick.str("part", "фон").trim().lowercase()
                val texName = brick.str("texture").trim()
                val j = joysticks.getOrPut(name) { JoystickState(name = name) }
                if (part.contains("стик") || part.contains("knob")) {
                    j.knobTextureName = texName
                } else {
                    j.baseTextureName = texName
                }
                fiber.pc++
            }

            // ---------- Видео ----------
            "play_video" -> {
                val videoName = brick.str("video").trim()
                if (videoName.isNotEmpty()) {
                    onPlayVideo(videoName)
                }
                fiber.pc++
            }
            "set_video_pos" -> {
                val vx = evalNumber(obj, brick.str("x", "0"), 0f)
                val vy = evalNumber(obj, brick.str("y", "0"), 0f)
                val vw = evalNumber(obj, brick.str("w", "320"), 320f).coerceAtLeast(60f)
                val vh = evalNumber(obj, brick.str("h", "180"), 180f).coerceAtLeast(40f)
                onSetVideoRect(vx, vy, vw, vh)
                fiber.pc++
            }
            "set_video_fullscreen" -> {
                val mode = brick.str("mode").trim().lowercase()
                val full = mode.contains("да") || mode.contains("yes") || mode == "true" || mode == "1"
                onSetVideoFullscreen(full)
                fiber.pc++
            }
            "stop_video" -> {
                onStopVideo()
                fiber.pc++
            }

            // ---------- Физика ----------
            "enable_physics" -> {
                val mode = brick.str("type").trim().lowercase()
                val isStatic = mode.contains("стат") || mode.contains("static")
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) {
                        it.physicsEnabled = true
                        it.isStaticBody = isStatic
                        if (isStatic) {
                            it.setVx = 0f; it.setVy = 0f; it.addVx = 0f; it.addVy = 0f
                        }
                    }
                } else {
                    for (t in targets) {
                        t.physicsEnabled = true
                        t.isStaticBody = isStatic
                        if (isStatic) {
                            t.vx = 0f
                            t.vy = 0f
                            t.vz = 0f
                        }
                    }
                }
                fiber.pc++
            }
            "disable_physics" -> {
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) {
                        it.physicsEnabled = false
                        it.setVx = 0f; it.setVy = 0f; it.addVx = 0f; it.addVy = 0f
                    }
                } else {
                    for (t in targets) {
                        t.physicsEnabled = false
                        t.vx = 0f
                        t.vy = 0f
                        t.vz = 0f
                    }
                }
                fiber.pc++
            }
            "set_gravity" -> {
                gravityX = evalNumber(obj, brick.str("gx", "0"), 0f)
                gravityY = evalNumber(obj, brick.str("gy", "-500"), -500f)
                fiber.pc++
            }
            "set_velocity" -> {
                val vx = evalNumber(obj, brick.str("vx", "0"), 0f)
                val vy = evalNumber(obj, brick.str("vy", "0"), 0f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) {
                        it.setVx = vx; it.setVy = vy; it.addVx = 0f; it.addVy = 0f
                    }
                } else {
                    for (t in targets) {
                        t.vx = vx
                        t.vy = vy
                    }
                }
                fiber.pc++
            }
            "add_impulse" -> {
                val fx = evalNumber(obj, brick.str("fx", "0"), 0f)
                val fy = evalNumber(obj, brick.str("fy", "350"), 350f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) {
                        it.addVx += fx; it.addVy += fy
                    }
                } else {
                    for (t in targets) {
                        t.vx += fx
                        t.vy += fy
                    }
                }
                fiber.pc++
            }
            "set_bounce" -> {
                val b = evalNumber(obj, brick.str("bounce", "0.4"), 0.4f).coerceIn(0f, 1f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) { it.bounce = b }
                } else {
                    for (t in targets) {
                        t.bounce = b
                    }
                }
                fiber.pc++
            }
            "set_friction" -> {
                val f = evalNumber(obj, brick.str("friction", "0.15"), 0.15f).coerceIn(0f, 1f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) { it.friction = f }
                } else {
                    for (t in targets) {
                        t.friction = f
                    }
                }
                fiber.pc++
            }
            "slide" -> {
                val f = evalNumber(obj, brick.str("friction", "0"), 0f).coerceIn(0f, 1f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) { it.friction = f }
                } else {
                    for (t in targets) t.friction = f
                }
                fiber.pc++
            }
            "bounce_back" -> {
                val b = evalNumber(obj, brick.str("bounce", "0.9"), 0.9f).coerceIn(0f, 1f)
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) { it.bounce = b }
                } else {
                    for (t in targets) t.bounce = b
                }
                fiber.pc++
            }
            "stop_physics" -> {
                val rawTarget = brick.str("target")
                val targets = resolvePhysicsTargets(obj, rawTarget)
                if (targets.isEmpty()) {
                    queuePendingPhysicsIfNamed(rawTarget) {
                        it.setVx = 0f; it.setVy = 0f; it.addVx = 0f; it.addVy = 0f
                    }
                } else {
                    for (t in targets) {
                        t.vx = 0f
                        t.vy = 0f
                        t.vz = 0f
                    }
                }
                fiber.pc++
            }

            // ---------- Свет ----------
            "create_point_light" -> {
                val lname = brick.str("name", "свет1").trim().ifEmpty { "свет1" }
                val lx = evalNumber(obj, brick.str("x", "0"), 0f)
                val ly = evalNumber(obj, brick.str("y", "220"), 220f)
                val lz = evalNumber(obj, brick.str("z", "180"), 180f)
                val lcolor = brick.str("color", "белый")
                val lintensity = evalNumber(obj, brick.str("intensity", "1.5"), 1.5f).coerceIn(0f, 50f)
                val lrange = evalNumber(obj, brick.str("range", "600"), 600f).coerceIn(10f, 10000f)
                onCreatePointLight(lname, lx, ly, lz, lcolor, lintensity, lrange)
                fiber.pc++
            }
            "create_dir_light" -> {
                val lname = brick.str("name", "солнце1").trim().ifEmpty { "солнце1" }
                val lx = evalNumber(obj, brick.str("x", "0"), 0f)
                val ly = evalNumber(obj, brick.str("y", "320"), 320f)
                val lz = evalNumber(obj, brick.str("z", "0"), 0f)
                val rx = evalNumber(obj, brick.str("rotX", "-45"), -45f)
                val ry = evalNumber(obj, brick.str("rotY", "-30"), -30f)
                val lcolor = brick.str("color", "белый")
                val lintensity = evalNumber(obj, brick.str("intensity", "1.2"), 1.2f).coerceIn(0f, 50f)
                onCreateDirLight(lname, lx, ly, lz, rx, ry, lcolor, lintensity)
                fiber.pc++
            }
            "set_ambient_light" -> {
                val lcolor = brick.str("color", "белый")
                val lintensity = evalNumber(obj, brick.str("intensity", "0.55"), 0.55f).coerceIn(0f, 5f)
                onSetAmbientLight(lcolor, lintensity)
                fiber.pc++
            }
            "set_light_pos" -> {
                val lname = brick.str("name", "свет1").trim()
                val lx = evalNumber(obj, brick.str("x", "0"), 0f)
                val ly = evalNumber(obj, brick.str("y", "220"), 220f)
                val lz = evalNumber(obj, brick.str("z", "180"), 180f)
                if (lname.isNotEmpty()) onSetLightPos(lname, lx, ly, lz)
                fiber.pc++
            }
            "set_light_color" -> {
                val lname = brick.str("name", "свет1").trim()
                val lcolor = brick.str("color", "белый")
                if (lname.isNotEmpty()) onSetLightColor(lname, lcolor)
                fiber.pc++
            }
            "set_light_intensity" -> {
                val lname = brick.str("name", "свет1").trim()
                val lintensity = evalNumber(obj, brick.str("intensity", "1.5"), 1.5f).coerceIn(0f, 50f)
                val lrange = evalNumber(obj, brick.str("range", "600"), 600f).coerceIn(10f, 10000f)
                if (lname.isNotEmpty()) onSetLightIntensity(lname, lintensity, lrange)
                fiber.pc++
            }
            "toggle_light" -> {
                val lname = brick.str("name", "свет1").trim()
                val mode = brick.str("mode").trim().lowercase()
                val enabled = !(mode.contains("выкл") || mode == "off" || mode == "false" || mode == "0")
                if (lname.isNotEmpty()) onToggleLight(lname, enabled)
                fiber.pc++
            }

            else -> fiber.pc++
        }
        return false
    }

    private fun resolvePhysicsTargets(owner: ObjectRuntimeState, rawTarget: String): List<ObjectRuntimeState> {
        val t = rawTarget.trim()
        if (t.isEmpty() ||
            t.equals("себя", ignoreCase = true) ||
            t.equals("self", ignoreCase = true) ||
            t.equals("this", ignoreCase = true) ||
            t.equals("этот объект", ignoreCase = true)
        ) {
            return if (objects.contains(owner)) listOf(owner) else emptyList()
        }
        return objects.filter { it.name.equals(t, ignoreCase = true) }
    }

    private fun triggerBroadcast(message: String): List<ScriptFiber> {
        val target = message.trim()
        val spawned = mutableListOf<ScriptFiber>()
        for ((owner, stacks) in stacksByObject) {
            for (stack in stacks) {
                if (stack.hat.typeId == "when_broadcast" &&
                    stack.hat.str("msg").trim().equals(target, ignoreCase = true)
                ) {
                    spawned.add(spawn(owner, stack))
                }
            }
        }
        return spawned
    }

    private fun cleanupFinishedMusics() {
        val now = System.currentTimeMillis()
        val it = activeMusics.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            val pastGrace = now - entry.startedAtMs >= MUSIC_START_GRACE_MS
            val done = entry.finished || (pastGrace && try { !entry.music.isPlaying } catch (_: Exception) { true })
            if (done) {
                try { entry.music.dispose() } catch (_: Exception) {}
                it.remove()
            }
        }
    }

    private fun updateActiveMusicVolume() {
        GameMenuBridge.onSetVolume?.invoke(globalVolume)
        cleanupFinishedMusics()
        for (entry in activeMusics) {
            try { entry.music.volume = globalVolume } catch (_: Exception) {}
        }
    }

    /** Приложение ушло в фон: музыка и звуки не должны играть. */
    fun onAppPaused() {
        stopAllAudio()
    }

    private fun stopAllAudio() {
        GameMenuBridge.onStopSounds?.invoke()
        for (entry in activeMusics) {
            try { entry.music.stop() } catch (_: Exception) {}
            try { entry.music.dispose() } catch (_: Exception) {}
        }
        activeMusics.clear()
        for (s in loadedSounds.values) {
            try { s.stop() } catch (_: Exception) {}
        }
    }

    private fun playSound(name: String) {
        if (soundFiles.isEmpty()) {
            GameMenuBridge.lastAudioError = "В сцене нет звуков"
            return
        }
        val cleanName = name.trim().trim('"', '\'')
        val rawFile = soundFiles.entries.firstOrNull { it.key.equals(cleanName, ignoreCase = true) }?.value
            ?: soundFiles.entries.firstOrNull {
                cleanName.isNotEmpty() &&
                    it.key.substringBeforeLast('.').equals(cleanName.substringBeforeLast('.'), ignoreCase = true)
            }?.value
            ?: if (cleanName.isBlank() || cleanName.equals("звук", ignoreCase = true) || cleanName.equals("sound", ignoreCase = true)) {
                soundFiles.values.firstOrNull()
            } else {
                null
            }
        if (rawFile == null) {
            GameMenuBridge.lastAudioError = "Звук не найден: $cleanName"
            return
        }

        val ioFile = rawFile.file()
        if (!ioFile.exists() || ioFile.length() <= 0L) {
            GameMenuBridge.lastAudioError = "Файл не найден: ${ioFile.name}"
            return
        }

        val key = ioFile.absolutePath
        val now = System.currentTimeMillis()

        // Важно: на Android libGDX требует AndroidFileHandle, а не базовый FileHandle,
        // поэтому всегда получаем дескриптор через Gdx.files.absolute(...).
        val gdxFile = Gdx.files?.absolute(key) ?: rawFile

        cleanupFinishedMusics()

        try {
            // При спаме одним и тем же звуком переиспользуем его же плеер,
            // чтобы не создавать лишние MediaPlayer и не обрывать основной звук.
            val sameKeyEntries = activeMusics.filter { it.key == key }
            if (sameKeyEntries.size >= MAX_SAME_SOUND_CONCURRENT) {
                val reuse = sameKeyEntries.minByOrNull { it.startedAtMs }
                if (reuse != null) {
                    try {
                        reuse.music.volume = globalVolume
                        reuse.music.position = 0f
                        reuse.finished = false
                        reuse.startedAtMs = now
                        if (!reuse.music.isPlaying) {
                            reuse.music.play()
                        }
                        GameMenuBridge.lastAudioError = null
                        return
                    } catch (_: Exception) {
                        activeMusics.remove(reuse)
                        try { reuse.music.stop() } catch (_: Exception) {}
                        try { reuse.music.dispose() } catch (_: Exception) {}
                    }
                }
            }

            // Если все слоты заняты, сначала вытесняем дубликат, а не самый первый (основной) звук.
            while (activeMusics.size >= MAX_ACTIVE_MUSICS) {
                val countsByKey = activeMusics.groupingBy { it.key }.eachCount()
                val dupVictim = activeMusics
                    .filter { (countsByKey[it.key] ?: 0) > 1 }
                    .minByOrNull { it.startedAtMs }
                val victim = dupVictim ?: if (activeMusics.size > 1) activeMusics[1] else activeMusics[0]
                activeMusics.remove(victim)
                try { victim.music.stop() } catch (_: Exception) {}
                try { victim.music.dispose() } catch (_: Exception) {}
            }

            val music = Gdx.audio.newMusic(gdxFile)
            val entry = PlayingMusic(key = key, music = music, startedAtMs = now)
            music.isLooping = false
            music.volume = globalVolume
            music.setOnCompletionListener { entry.finished = true }
            activeMusics.add(entry)
            music.play()
            GameMenuBridge.lastAudioError = null
            return
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Music playback failed for '$cleanName', falling back to Sound", e)
        }

        try {
            val sound = loadedSounds.getOrPut(key) { Gdx.audio.newSound(gdxFile) }
            sound.play(globalVolume)
            GameMenuBridge.lastAudioError = null
        } catch (e: Exception) {
            GameMenuBridge.lastAudioError = "Ошибка звука: ${e.message ?: cleanName}"
            Gdx.app?.error("YouBlock", "Sound playback failed: $cleanName", e)
        }
    }

    private fun calendarValue(field: Int, plus: Int = 0): FormulaEngine.Value =
        FormulaEngine.Value.Num((java.util.Calendar.getInstance().get(field) + plus).toDouble())

    private fun resolveFormulaValue(obj: ObjectRuntimeState, key: String): FormulaEngine.Value? {
        return when (key.lowercase()) {
            "x" -> FormulaEngine.Value.Num(obj.x.toDouble())
            "y" -> FormulaEngine.Value.Num(obj.y.toDouble())
            "z" -> FormulaEngine.Value.Num(obj.z.toDouble())
            "size", "размер" -> FormulaEngine.Value.Num(obj.scalePercent.toDouble())
            "dir", "direction", "направление" -> FormulaEngine.Value.Num(obj.directionDeg.toDouble())
            "layer", "слой" -> FormulaEngine.Value.Num(obj.layer.toDouble())
            // Свойства объекта
            "имя_объекта", "object_name" -> FormulaEngine.Value.Str(obj.name)
            "прозрачность", "transparency" -> FormulaEngine.Value.Num(obj.transparencyPercent.toDouble())
            "яркость", "brightness" -> FormulaEngine.Value.Num(obj.brightnessPercent.toDouble())
            "ширина", "width" -> FormulaEngine.Value.Num((obj.baseWidth * obj.scalePercent / 100f).toDouble())
            "высота", "height" -> FormulaEngine.Value.Num((obj.baseHeight * obj.scalePercent / 100f).toDouble())
            "номер_образа", "look_number" -> FormulaEngine.Value.Num((obj.lookIndex + 1).toDouble())
            "координата_x" -> FormulaEngine.Value.Num(obj.x.toDouble())
            "координата_y" -> FormulaEngine.Value.Num(obj.y.toDouble())
            "скорость_по_оси_x", "speed_x" -> FormulaEngine.Value.Num(obj.vx.toDouble())
            "скорость_по_оси_y", "speed_y" -> FormulaEngine.Value.Num(obj.vy.toDouble())
            // Датчики
            "ширина_экрана", "screen_width" -> FormulaEngine.Value.Num(Gdx.graphics.width.toDouble())
            "высота_экрана", "screen_height" -> FormulaEngine.Value.Num(Gdx.graphics.height.toDouble())
            "fps" -> FormulaEngine.Value.Num(Gdx.graphics.framesPerSecond.toDouble())
            "касается_экрана", "touching" -> FormulaEngine.Value.Num(if (Gdx.input.isTouched) 1.0 else 0.0)
            "касание_к_экрану_по_x", "touch_x" -> FormulaEngine.Value.Num(Gdx.input.x.toDouble())
            "касание_к_экрану_по_y", "touch_y" -> FormulaEngine.Value.Num(Gdx.input.y.toDouble())
            "количество_касаний", "touch_count" -> {
                var n = 0
                for (i in 0 until Gdx.input.maxPointers) if (Gdx.input.isTouched(i)) n++
                FormulaEngine.Value.Num(n.toDouble())
            }
            "таймер", "timer" -> FormulaEngine.Value.Num(timerSec.toDouble())
            "час", "hour" -> calendarValue(java.util.Calendar.HOUR_OF_DAY)
            "минута", "minute" -> calendarValue(java.util.Calendar.MINUTE)
            "секунда", "second" -> calendarValue(java.util.Calendar.SECOND)
            "день", "day" -> calendarValue(java.util.Calendar.DAY_OF_MONTH)
            "месяц", "month" -> calendarValue(java.util.Calendar.MONTH, 1)
            "год", "year" -> calendarValue(java.util.Calendar.YEAR)
            "день_недели", "weekday" -> calendarValue(java.util.Calendar.DAY_OF_WEEK)
            // Логические константы
            "касается_объекта", "touches_object" -> FormulaEngine.Value.Num(if (touchesObject(obj)) 1.0 else 0.0)
            "касается_пальца", "touches_finger" -> FormulaEngine.Value.Num(if (touchesObject(obj)) 1.0 else 0.0)
            "касается_края_экрана", "touches_edge" -> FormulaEngine.Value.Num(if (touchesEdge(obj)) 1.0 else 0.0)
            "ускорение_по_оси_x", "accel_x" -> FormulaEngine.Value.Num(Gdx.input.accelerometerX.toDouble())
            "ускорение_по_оси_y", "accel_y" -> FormulaEngine.Value.Num(Gdx.input.accelerometerY.toDouble())
            "ускорение_по_оси_z", "accel_z" -> FormulaEngine.Value.Num(Gdx.input.accelerometerZ.toDouble())
            "истина", "true" -> FormulaEngine.Value.Num(1.0)
            "ложь", "false" -> FormulaEngine.Value.Num(0.0)
            else -> {
                val raw = variables[key] ?: variables.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value ?: return null
                val asNum = raw.replace(',', '.').toDoubleOrNull()
                if (asNum != null) FormulaEngine.Value.Num(asNum) else FormulaEngine.Value.Str(raw)
            }
        }
    }

    private fun evaluateCondition(obj: ObjectRuntimeState, rawExpr: String): Boolean {
        return FormulaEngine.evalBoolean(rawExpr) { key -> resolveFormulaValue(obj, key) }
    }

    private fun evalNumber(obj: ObjectRuntimeState, raw: String, fallback: Float): Float {
        return FormulaEngine.evalNumber(raw, fallback) { key -> resolveFormulaValue(obj, key) }
    }

    private fun evalText(obj: ObjectRuntimeState, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return raw
        resolveFormulaValue(obj, trimmed)?.let { return it.asText() }
        val low = trimmed.lowercase()
        if (low == "pi" || low == "пи") return FormulaEngine.Value.Num(Math.PI).asText()
        val hasQuotes = trimmed.contains('"') || trimmed.contains('\'')
        val hasFormulaOps = trimmed.any { it in "+-*/%^()=<>" } ||
            trimmed.contains("&&") || trimmed.contains("||") || trimmed.contains("!=") ||
            trimmed.contains("≤") || trimmed.contains("≥") || trimmed.contains("≠")
        val hasVarMarker = FormulaEngine.hasMarkedVar(trimmed)
        val hasFnCall = hasFormulaOps && FormulaEngine.containsFunctionCall(trimmed)
        if (hasQuotes || hasFormulaOps) {
            var resolvedVar = false
            val res = FormulaEngine.eval(trimmed) { key ->
                resolveFormulaValue(obj, key)?.also { resolvedVar = true }
            }
            val pureMath = hasFormulaOps && trimmed.all { it.isDigit() || it.isWhitespace() || it in "+-*/%^().,×÷−" }
            if (res != null && (hasQuotes || resolvedVar || pureMath || hasVarMarker || hasFnCall)) {
                return res.asText()
            }
            if (hasVarMarker) {
                return FormulaEngine.replaceMarkedVars(raw) { key -> resolveFormulaValue(obj, key) }
            }
        }
        return raw
    }

    private fun formatNumber(value: Float): String {
        val asInt = value.toInt()
        return if (abs(value - asInt) < 0.0001f) asInt.toString() else String.format(java.util.Locale.US, "%.2f", value)
    }

    private fun normalizeAngle(deg: Float): Float {
        var a = deg % 360f
        if (a > 180f) a -= 360f
        if (a <= -180f) a += 360f
        return a
    }

    private fun compileObjectScripts(raw: List<RuntimeBrick>): List<CompiledStack> {
        if (raw.isEmpty()) return emptyList()
        val stacks = mutableListOf<CompiledStack>()
        var currentHat: RuntimeBrick? = null
        val body = mutableListOf<RuntimeBrick>()

        fun flush() {
            val hat = currentHat ?: return
            if (!hat.frozen) {
                stacks.add(compileStack(hat, body.toList()))
            }
            body.clear()
        }

        for (brick in raw) {
            if (brick.typeId in HAT_TYPES) {
                flush()
                currentHat = brick
            } else if (currentHat != null) {
                body.add(brick)
            }
        }
        flush()
        return stacks
    }

    private fun compileStack(hat: RuntimeBrick, bricks: List<RuntimeBrick>): CompiledStack {
        val n = bricks.size
        val jumpForward = IntArray(n) { -1 }
        val loopStart = IntArray(n) { -1 }
        val openStarts = ArrayDeque<Int>()
        val openElse = ArrayDeque<Int>()

        for (i in 0 until n) {
            when (bricks[i].typeId) {
                "repeat", "forever", "if_cond", "if_else" -> {
                    openStarts.addLast(i)
                }
                "else_branch" -> {
                    val ifIdx = openStarts.lastOrNull()
                    if (ifIdx != null &&
                        (bricks[ifIdx].typeId == "if_cond" || bricks[ifIdx].typeId == "if_else") &&
                        jumpForward[ifIdx] == -1
                    ) {
                        jumpForward[ifIdx] = i
                        openElse.addLast(i)
                    }
                }
                "end_loop" -> {
                    while (openStarts.isNotEmpty() &&
                        bricks[openStarts.last()].typeId != "repeat" &&
                        bricks[openStarts.last()].typeId != "forever"
                    ) {
                        val stray = openStarts.removeLast()
                        if (jumpForward[stray] == -1) jumpForward[stray] = i
                    }
                    val startIdx = openStarts.lastOrNull()
                    if (startIdx != null && (bricks[startIdx].typeId == "repeat" || bricks[startIdx].typeId == "forever")) {
                        openStarts.removeLast()
                        jumpForward[startIdx] = i
                        loopStart[i] = startIdx
                    }
                }
                "end_if" -> {
                    while (openStarts.isNotEmpty() &&
                        bricks[openStarts.last()].typeId != "if_cond" &&
                        bricks[openStarts.last()].typeId != "if_else"
                    ) {
                        val stray = openStarts.removeLast()
                        if (jumpForward[stray] == -1) jumpForward[stray] = i
                    }
                    val startIdx = openStarts.lastOrNull()
                    if (startIdx != null && (bricks[startIdx].typeId == "if_cond" || bricks[startIdx].typeId == "if_else")) {
                        openStarts.removeLast()
                        if (jumpForward[startIdx] == -1) {
                            jumpForward[startIdx] = i
                        }
                        if (openElse.isNotEmpty()) {
                            val elseIdx = openElse.last()
                            if (elseIdx > startIdx) {
                                openElse.removeLast()
                                jumpForward[elseIdx] = i
                            }
                        }
                    }
                }
            }
        }

        return CompiledStack(hat, bricks, jumpForward, loopStart)
    }

    fun dispose() {
        disposed = true
        activeFibers.clear()
        pendingSpawn.clear()
        stopAllAudio()
        for (s in loadedSounds.values) {
            try { s.dispose() } catch (_: Exception) {}
        }
        loadedSounds.clear()
    }
}

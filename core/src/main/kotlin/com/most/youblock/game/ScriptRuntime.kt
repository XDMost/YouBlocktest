package com.most.youblock.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import net.mgsx.gltf.scene3d.scene.Scene
import kotlin.math.abs

/** Один блок визуального скрипта, загруженный из scripts.json. */
data class RuntimeBrick(
    val typeId: String,
    val params: Map<String, String> = emptyMap(),
    val frozen: Boolean = false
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
    var speechText: String? = null,
    var overlayText: String? = null,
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
    var bounce: Float = 0.4f,
    var friction: Float = 0.15f,
    var modelLookIndex: Int = 0
) {
    val name: String get() = sceneObject.name

    fun currentWidth(): Float = baseWidth * (scalePercent / 100f).coerceAtLeast(0.01f) * (scaleXPercent / 100f).coerceAtLeast(0.01f)
    fun currentHeight(): Float = baseHeight * (scalePercent / 100f).coerceAtLeast(0.01f) * (scaleYPercent / 100f).coerceAtLeast(0.01f)
    fun alpha(): Float = (1f - transparencyPercent / 100f).coerceIn(0f, 1f)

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
            d.setColor(d.color.r, d.color.g, d.color.b, a)
        }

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
    var visible: Boolean = false
) {
    fun displayText(): String = when {
        label.isEmpty() -> value
        label.contains("{v}") -> label.replace("{v}", value)
        else -> "$label $value"
    }
}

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
    private val onSpawnModel: (modelName: String, x: Float, y: Float, z: Float) -> Unit = { _, _, _, _ -> },
    private val onCreatePrimitive: (shape: String, name: String, x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float) -> Unit = { _, _, _, _, _, _, _, _ -> },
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
    sceneScripts: List<SceneScriptFile> = emptyList()
) {
    companion object {
        private const val MAX_STEPS_PER_FRAME = 128
        private val HAT_TYPES = setOf(
            "when_started", "when_tapped", "when_object_tapped", "when_broadcast", "when_condition", "when_collides"
        )
    }

    private val stacksByObject = HashMap<ObjectRuntimeState, List<CompiledStack>>()
    private val activeFibers = ArrayList<ScriptFiber>()
    private val pendingSpawn = ArrayList<ScriptFiber>()
    private val conditionLatch = HashMap<Pair<ObjectRuntimeState, CompiledStack>, Boolean>()
    private val collisionLatch = HashMap<Pair<ObjectRuntimeState, CompiledStack>, Boolean>()
    private val loadedSounds = HashMap<String, Sound>()
    private val variables = LinkedHashMap<String, String>()
    private val variableDisplays = LinkedHashMap<String, VariableDisplay>()
    private val joysticks = LinkedHashMap<String, JoystickState>()
    private var gravityX = 0f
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

    fun handleTap(worldX: Float, worldY: Float): Boolean {
        if (disposed || !hasAnyScripts) return false
        var hitAny = false
        for (i in objects.lastIndex downTo 0) {
            val obj = objects[i]
            if (!obj.containsPoint2d(worldX, worldY)) continue
            val stacks = stacksByObject[obj].orEmpty()
            for (stack in stacks) {
                if (stack.hat.typeId == "when_tapped" && stack.hat.str("target").trim().isEmpty()) {
                    spawn(obj, stack)
                    hitAny = true
                }
            }
            // События «При нажатии на «объект»» из любых скриптов (включая глобальные файлы)
            for ((owner, allStacks) in stacksByObject) {
                for (stack in allStacks) {
                    val tId = stack.hat.typeId
                    if (tId == "when_object_tapped" || tId == "when_tapped") {
                        val targetName = stack.hat.str("target").trim()
                        if (targetName.isNotEmpty() && targetName.equals(obj.name, ignoreCase = true)) {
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

    private fun getOrCreateDisplay(name: String): VariableDisplay =
        variableDisplays.getOrPut(name) {
            VariableDisplay(name = name, value = variables[name] ?: "0")
        }

    fun getVisibleVariableDisplays(): List<VariableDisplay> {
        if (variableDisplays.isEmpty()) return emptyList()
        return variableDisplays.values.filter { it.visible }
    }

    fun getVisibleJoysticks(): List<JoystickState> {
        if (joysticks.isEmpty()) return emptyList()
        return joysticks.values.filter { it.visible }
    }

    /**
     * Физика успокоилась: все динамические объекты почти не двигаются.
     * Для предпросмотра в редакторе: тест идёт, пока это не станет true, потом выключается.
     */
    fun isPhysicsSettled(eps: Float = 0.5f): Boolean =
        objects.none {
            it.physicsEnabled && it.visible && !it.isStaticBody &&
                (kotlin.math.abs(it.vx) > eps || kotlin.math.abs(it.vy) > eps)
        }

    fun update(delta: Float, worldW: Float, worldH: Float) {
        if (disposed) return
        if (!started) start()

        val dt = delta.coerceIn(0f, 0.05f)
        lastDt = dt
        val halfW = maxOf(worldW * 0.5f, 100f)
        val halfH = maxOf(worldH * 0.5f, 100f)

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
            target.directionDeg = normalizeAngle(j.angleDeg)
        }
    }

    private fun stepPhysics(dt: Float, halfW: Float, halfH: Float) {
        if (dt <= 0f) return
        var anyDynamic = false
        for (obj in objects) {
            if (!obj.physicsEnabled || obj.isStaticBody || !obj.visible) continue
            anyDynamic = true
            obj.vx += gravityX * dt
            obj.vy += gravityY * dt
            obj.x += obj.vx * dt
            obj.y += obj.vy * dt
        }
        if (!anyDynamic) return

        // Парное разрешение AABB-столкновений между физическими телами
        for (i in objects.indices) {
            val a = objects[i]
            if (!a.physicsEnabled || !a.visible) continue
            for (j in i + 1 until objects.size) {
                val b = objects[j]
                if (!b.physicsEnabled || !b.visible) continue
                if (a.isStaticBody && b.isStaticBody) continue

                val dx = b.x - a.x
                val dy = b.y - a.y
                val overlapX = (a.currentWidth() + b.currentWidth()) * 0.5f - abs(dx)
                val overlapY = (a.currentHeight() + b.currentHeight()) * 0.5f - abs(dy)
                if (overlapX <= 0f || overlapY <= 0f) continue

                val e = maxOf(a.bounce, b.bounce).coerceIn(0f, 1f)
                val fr = (1f - maxOf(a.friction, b.friction).coerceIn(0f, 1f) * dt * 8f).coerceIn(0f, 1f)

                if (overlapX < overlapY) {
                    val sign = if (dx >= 0f) 1f else -1f
                    when {
                        !a.isStaticBody && !b.isStaticBody -> {
                            a.x -= sign * overlapX * 0.5f
                            b.x += sign * overlapX * 0.5f
                            val relVx = b.vx - a.vx
                            if (relVx * sign < 0f) {
                                val impulse = -(1f + e) * relVx * 0.5f
                                a.vx -= impulse
                                b.vx += impulse
                            }
                        }
                        !a.isStaticBody -> {
                            a.x -= sign * overlapX
                            if (a.vx * sign > 0f) a.vx = -a.vx * e
                        }
                        else -> {
                            b.x += sign * overlapX
                            if (b.vx * sign < 0f) b.vx = -b.vx * e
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
                                val impulse = -(1f + e) * relVy * 0.5f
                                a.vy -= impulse
                                b.vy += impulse
                            }
                            a.vx *= fr
                            b.vx *= fr
                        }
                        !a.isStaticBody -> {
                            a.y -= sign * overlapY
                            if (a.vy * sign > 0f) a.vy = if (abs(a.vy) > 15f) -a.vy * e else 0f
                            a.vx *= fr
                        }
                        else -> {
                            b.y += sign * overlapY
                            if (b.vy * sign < 0f) b.vy = if (abs(b.vy) > 15f) -b.vy * e else 0f
                            b.vx *= fr
                        }
                    }
                }
            }
        }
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
                        val sources = if (selfName.isNotEmpty()) {
                            objects.filter { it.name.equals(selfName, ignoreCase = true) }
                        } else {
                            listOf(owner)
                        }
                        val hit = sources.any { src ->
                            src.visible && objects.any { other ->
                                other !== src &&
                                    other.visible &&
                                    (targetName.isEmpty() || other.name.equals(targetName, ignoreCase = true)) &&
                                    overlaps2d(src, other)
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

    private fun overlaps2d(a: ObjectRuntimeState, b: ObjectRuntimeState): Boolean {
        val aw = a.currentWidth() * 0.5f
        val ah = a.currentHeight() * 0.5f
        val bw = b.currentWidth() * 0.5f
        val bh = b.currentHeight() * 0.5f
        return abs(a.x - b.x) < (aw + bw) && abs(a.y - b.y) < (ah + bh)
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

        // Замороженный блок пропускается (если это начало цикла/условия — пропускаем весь блок)
        if (brick.frozen) {
            val jump = fiber.stack.jumpForward.getOrElse(idx) { -1 }
            fiber.pc = if (jump >= 0 && (brick.typeId == "repeat" || brick.typeId == "forever" || brick.typeId == "if_cond")) {
                jump + 1
            } else {
                idx + 1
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
                fiber.loops.add(LoopFrame(startIndex = idx, remaining = 0, isForever = true))
                fiber.pc++
            }
            "if_cond" -> {
                if (evaluateCondition(obj, brick.str("cond"))) {
                    fiber.pc++
                } else {
                    val jump = fiber.stack.jumpForward[idx]
                    fiber.pc = if (jump >= 0) jump + 1 else idx + 1
                }
            }
            "else_branch" -> {
                val jump = fiber.stack.jumpForward[idx]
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
                    var vx = MathUtils.sin(rad)
                    var vy = MathUtils.cos(rad)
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
            "say_text" -> {
                val txt = brick.str("text").trim().takeIf { it.isNotEmpty() }
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.speechText = txt
                fiber.pc++
            }
            "set_text" -> {
                val txt = brick.str("text").takeIf { it.isNotBlank() }
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) t.overlayText = txt
                fiber.pc++
            }
            "set_look" -> {
                val targetLook = brick.str("look").trim()
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    if (t.modelInstance != null || t.pbrScene != null) {
                        if (targetLook.isNotEmpty()) onSwitchModelLook(t, targetLook)
                    } else {
                        val looks = objectLooks[t].orEmpty().ifEmpty { lookTextures }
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
                        val looks = objectLooks[t].orEmpty().ifEmpty { lookTextures }
                        if (looks.isNotEmpty()) {
                            t.lookIndex = (t.lookIndex + 1) % looks.size
                            t.setTexture(looks[t.lookIndex].second, baseObjectSize)
                        }
                    }
                }
                fiber.pc++
            }

            // ---------- Звуки ----------
            "play_sound" -> {
                val soundName = brick.str("sound").trim()
                playSound(soundName)
                fiber.pc++
            }
            "stop_sounds" -> {
                for (s in loadedSounds.values) {
                    try { s.stop() } catch (_: Exception) {}
                }
                fiber.pc++
            }
            "set_volume" -> {
                globalVolume = (evalNumber(obj, brick.str("vol", "100"), 100f) / 100f).coerceIn(0f, 1f)
                fiber.pc++
            }
            "change_volume" -> {
                val deltaVol = evalNumber(obj, brick.str("delta", "-10"), -10f) / 100f
                globalVolume = (globalVolume + deltaVol).coerceIn(0f, 1f)
                fiber.pc++
            }

            // ---------- Данные ----------
            "set_var" -> {
                val name = brick.str("name").trim()
                if (name.isNotEmpty()) {
                    val raw = brick.str("value")
                    val evaluated = FormulaEngine.eval(raw) { key -> resolveFormulaValue(obj, key) }
                    val finalVal = evaluated?.asText() ?: raw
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
                if (modelName.isNotEmpty()) {
                    onSpawnModel(modelName, mx, my, mz)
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
                onCreatePrimitive(shape, primName, px, py, pz, sx, sy, sz)
                fiber.pc++
            }
            "set_object_size" -> {
                val targetName = brick.str("target").trim()
                val sx = evalNumber(obj, brick.str("sx", "100"), 100f).coerceIn(1f, 5000f)
                val sy = evalNumber(obj, brick.str("sy", "100"), 100f).coerceIn(1f, 5000f)
                val sz = evalNumber(obj, brick.str("sz", "100"), 100f).coerceIn(1f, 5000f)
                if (targetName.isNotEmpty()) {
                    for (t in objects) {
                        if (t.name.equals(targetName, ignoreCase = true)) {
                            t.scaleXPercent = sx
                            t.scaleYPercent = sy
                            t.scaleZPercent = sz
                        }
                    }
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
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.physicsEnabled = true
                    t.isStaticBody = isStatic
                    if (isStatic) {
                        t.vx = 0f
                        t.vy = 0f
                    }
                }
                fiber.pc++
            }
            "disable_physics" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.physicsEnabled = false
                    t.vx = 0f
                    t.vy = 0f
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
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.vx = vx
                    t.vy = vy
                }
                fiber.pc++
            }
            "add_impulse" -> {
                val fx = evalNumber(obj, brick.str("fx", "0"), 0f)
                val fy = evalNumber(obj, brick.str("fy", "350"), 350f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.vx += fx
                    t.vy += fy
                }
                fiber.pc++
            }
            "set_bounce" -> {
                val b = evalNumber(obj, brick.str("bounce", "0.4"), 0.4f).coerceIn(0f, 1f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.bounce = b
                }
                fiber.pc++
            }
            "set_friction" -> {
                val f = evalNumber(obj, brick.str("friction", "0.15"), 0.15f).coerceIn(0f, 1f)
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.friction = f
                }
                fiber.pc++
            }
            "stop_physics" -> {
                for (t in resolvePhysicsTargets(obj, brick.str("target"))) {
                    t.vx = 0f
                    t.vy = 0f
                }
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

    private fun playSound(name: String) {
        if (soundFiles.isEmpty()) return
        val file = soundFiles.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
            ?: if (name.isBlank() || name.equals("звук", ignoreCase = true) || name.equals("sound", ignoreCase = true)) {
                soundFiles.values.firstOrNull()
            } else {
                null
            } ?: return

        try {
            val key = file.file().absolutePath
            val sound = loadedSounds.getOrPut(key) { Gdx.audio.newSound(file) }
            sound.play(globalVolume)
        } catch (e: Exception) {
            Gdx.app?.error("YouBlock", "Sound playback failed: $name", e)
        }
    }

    private fun resolveFormulaValue(obj: ObjectRuntimeState, key: String): FormulaEngine.Value? {
        return when (key.lowercase()) {
            "x" -> FormulaEngine.Value.Num(obj.x.toDouble())
            "y" -> FormulaEngine.Value.Num(obj.y.toDouble())
            "z" -> FormulaEngine.Value.Num(obj.z.toDouble())
            "size", "размер" -> FormulaEngine.Value.Num(obj.scalePercent.toDouble())
            "dir", "direction", "направление" -> FormulaEngine.Value.Num(obj.directionDeg.toDouble())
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

    private fun formatNumber(value: Float): String {
        val asInt = value.toInt()
        return if (abs(value - asInt) < 0.0001f) asInt.toString() else String.format("%.2f", value)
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
                "repeat", "forever", "if_cond" -> {
                    openStarts.addLast(i)
                }
                "else_branch" -> {
                    val ifIdx = openStarts.lastOrNull()
                    if (ifIdx != null && bricks[ifIdx].typeId == "if_cond") {
                        jumpForward[ifIdx] = i
                        openElse.addLast(i)
                    }
                }
                "end_loop" -> {
                    val startIdx = openStarts.lastOrNull()
                    if (startIdx != null && (bricks[startIdx].typeId == "repeat" || bricks[startIdx].typeId == "forever")) {
                        openStarts.removeLast()
                        jumpForward[startIdx] = i
                        loopStart[i] = startIdx
                    }
                }
                "end_if" -> {
                    val startIdx = openStarts.lastOrNull()
                    if (startIdx != null && bricks[startIdx].typeId == "if_cond") {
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
        for (s in loadedSounds.values) {
            try { s.dispose() } catch (_: Exception) {}
        }
        loadedSounds.clear()
    }
}

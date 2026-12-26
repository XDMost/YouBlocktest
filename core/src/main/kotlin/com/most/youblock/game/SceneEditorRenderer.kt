package com.most.youblock.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.math.collision.Ray
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Рендеринг и hit-testing визуального редактора сцены прямо поверх настоящего libGDX-мира:
 * сетка, оси XYZ, видимая камера (пирамида в 3D / рамка в 2D), выделение и гизмо Move/Rotate/Scale.
 */
internal object SceneEditorRenderer {
    private val COLOR_GRID = Color(1f, 1f, 1f, 0.14f)
    private val COLOR_GRID_MAJOR = Color(1f, 1f, 1f, 0.30f)
    private val COLOR_AXIS_X = Color(0.94f, 0.33f, 0.31f, 0.92f)
    private val COLOR_AXIS_Y = Color(0.40f, 0.73f, 0.42f, 0.92f)
    private val COLOR_AXIS_Z = Color(0.26f, 0.65f, 0.96f, 0.92f)
    private val COLOR_CAMERA = Color(1.0f, 0.84f, 0.31f, 0.95f)
    private val COLOR_CAMERA_DIM = Color(1.0f, 0.84f, 0.31f, 0.68f)
    private val COLOR_MOVE = Color(0.30f, 0.69f, 0.31f, 0.96f)
    private val COLOR_ROTATE = Color(1.0f, 0.60f, 0.0f, 0.96f)
    private val COLOR_SCALE = Color(0.26f, 0.65f, 0.96f, 0.96f)
    private val COLOR_HITBOX_STATIC = Color(0.20f, 0.56f, 1.0f, 0.92f)
    private val COLOR_HITBOX_STATIC_FILL = Color(0.20f, 0.56f, 1.0f, 0.14f)
    private val COLOR_HITBOX_DYNAMIC = Color(1.0f, 0.24f, 0.24f, 0.92f)
    private val COLOR_HITBOX_DYNAMIC_FILL = Color(1.0f, 0.24f, 0.24f, 0.16f)
    private val tmpHitboxMat = Matrix4()

    private fun toolColor(tool: EditorToolMode): Color = when (tool) {
        EditorToolMode.MOVE -> COLOR_MOVE
        EditorToolMode.ROTATE -> COLOR_ROTATE
        EditorToolMode.SCALE -> COLOR_SCALE
    }

    internal fun rotateEuler(p: Vector3, rxDeg: Float, ryDeg: Float, rzDeg: Float): Vector3 {
        val rz = rzDeg * MathUtils.degreesToRadians
        val cz = cos(rz); val sz = sin(rz)
        val x1 = p.x * cz - p.y * sz
        val y1 = p.x * sz + p.y * cz
        val z1 = p.z

        val rx = rxDeg * MathUtils.degreesToRadians
        val cx = cos(rx); val sx = sin(rx)
        val x2 = x1
        val y2 = y1 * cx - z1 * sx
        val z2 = y1 * sx + z1 * cx

        val ry = ryDeg * MathUtils.degreesToRadians
        val cy = cos(ry); val sy = sin(ry)
        return Vector3(
            x2 * cy + z2 * sy,
            y2,
            -x2 * sy + z2 * cy
        )
    }

    fun renderHitboxes(
        shapes: ShapeRenderer,
        viewCam: PerspectiveCamera,
        states: List<ObjectRuntimeState>,
        is3d: Boolean
    ) {
        val physical = states.filter { it.physicsEnabled && it.visible && !it.isLightMarker }
        if (physical.isEmpty()) return

        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(false)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
        shapes.projectionMatrix = viewCam.combined

        if (!is3d) {
            shapes.begin(ShapeRenderer.ShapeType.Filled)
            for (st in physical) {
                val hw = st.currentWidth() * 0.5f
                val hh = st.currentHeight() * 0.5f
                shapes.color = if (st.isStaticBody) COLOR_HITBOX_STATIC_FILL else COLOR_HITBOX_DYNAMIC_FILL
                shapes.rect(st.x - hw, st.y - hh, hw * 2f, hh * 2f)
            }
            shapes.end()
        }

        shapes.begin(ShapeRenderer.ShapeType.Line)
        for (st in physical) {
            val col = if (st.isStaticBody) COLOR_HITBOX_STATIC else COLOR_HITBOX_DYNAMIC
            shapes.color = col
            if (is3d) {
                val meshCol = if (st.isStaticBody) st.meshCollider else null
                if (meshCol != null) {
                    st.colliderTransform(tmpHitboxMat)
                    val tris = meshCol.debugTriangles(tmpHitboxMat)
                    var i = 0
                    while (i + 8 < tris.size) {
                        val ax = tris[i]; val ay = tris[i + 1]; val az = tris[i + 2]
                        val bx = tris[i + 3]; val by = tris[i + 4]; val bz = tris[i + 5]
                        val cx = tris[i + 6]; val cy = tris[i + 7]; val cz = tris[i + 8]
                        shapes.line(ax, ay, az, bx, by, bz)
                        shapes.line(bx, by, bz, cx, cy, cz)
                        shapes.line(cx, cy, cz, ax, ay, az)
                        i += 9
                    }
                } else {
                    val hx = st.currentWidth() * 0.5f
                    val hy = st.currentHeight() * 0.5f
                    val hz = st.currentDepth() * 0.5f
                    drawAxisAlignedBox3d(shapes, st.x, st.y, st.z, hx, hy, hz)
                }
            } else {
                val hw = st.currentWidth() * 0.5f
                val hh = st.currentHeight() * 0.5f
                shapes.rect(st.x - hw, st.y - hh, hw * 2f, hh * 2f)
            }
        }
        shapes.end()
        Gdx.gl.glDepthMask(true)
    }

    private fun drawAxisAlignedBox3d(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        cz: Float,
        hx: Float,
        hy: Float,
        hz: Float
    ) {
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz
        // Нижняя грань
        shapes.line(x0, y0, z0, x1, y0, z0)
        shapes.line(x1, y0, z0, x1, y0, z1)
        shapes.line(x1, y0, z1, x0, y0, z1)
        shapes.line(x0, y0, z1, x0, y0, z0)
        // Верхняя грань
        shapes.line(x0, y1, z0, x1, y1, z0)
        shapes.line(x1, y1, z0, x1, y1, z1)
        shapes.line(x1, y1, z1, x0, y1, z1)
        shapes.line(x0, y1, z1, x0, y1, z0)
        // Вертикальные рёбра
        shapes.line(x0, y0, z0, x0, y1, z0)
        shapes.line(x1, y0, z0, x1, y1, z0)
        shapes.line(x1, y0, z1, x1, y1, z1)
        shapes.line(x0, y0, z1, x0, y1, z1)
    }

    fun renderOverlay(
        shapes: ShapeRenderer,
        editorViewCam: PerspectiveCamera,
        states: List<ObjectRuntimeState>,
        sceneCam: SceneCameraData,
        is3d: Boolean,
        isVertical: Boolean,
        selectedId: String?,
        tool: EditorToolMode,
        axis: EditorAxisMode,
        hideCamera: Boolean = false,
        frameWorldW: Float = 0f,
        frameWorldH: Float = 0f
    ) {
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        Gdx.gl.glDepthMask(false)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        shapes.projectionMatrix = editorViewCam.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)

        val frameW = if (frameWorldW > 1f) frameWorldW else if (isVertical) 720f else 1280f
        val frameH = if (frameWorldH > 1f) frameWorldH else if (isVertical) 1280f else 720f
        val activeColor = toolColor(tool)

        if (is3d) {
            drawGrid3d(shapes)
            drawAxes3d(shapes)
            if (!hideCamera) {
                drawCameraFrustum3d(shapes, sceneCam, isVertical, selectedId == SceneEditorBridge.CAMERA_ID)
            }
            for (st in states) {
                if (st.isLightMarker && st.visible) {
                    drawLightGizmo3d(shapes, st, selectedId == st.sceneObject.id)
                }
            }
            val selState = selectedId?.let { id -> states.firstOrNull { it.sceneObject.id == id } }
            if (selState != null) {
                if (!selState.isLightMarker) {
                    drawSelectionBox3d(shapes, selState, activeColor)
                }
                drawGizmo3d(shapes, Vector3(selState.x, selState.y, selState.z), axis, editorViewCam.position)
            } else if (!hideCamera && selectedId == SceneEditorBridge.CAMERA_ID) {
                drawGizmo3d(shapes, Vector3(sceneCam.x, sceneCam.y, sceneCam.z), axis, editorViewCam.position)
            }
        } else {
            drawGrid2d(shapes, frameW, frameH)
            drawAxes2d(shapes)
            if (!hideCamera) {
                drawCameraFrame2d(shapes, sceneCam, frameW, frameH, selectedId == SceneEditorBridge.CAMERA_ID)
            }
            val selState = selectedId?.let { id -> states.firstOrNull { it.sceneObject.id == id } }
            if (selState != null) {
                drawSelectionRect2d(shapes, selState, activeColor)
            }
        }

        shapes.end()

        // Залитые наконечники гизмо и угловые маркеры
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        if (is3d) {
            val selState = selectedId?.let { id -> states.firstOrNull { it.sceneObject.id == id } }
            val origin = when {
                selState != null -> Vector3(selState.x, selState.y, selState.z)
                !hideCamera && selectedId == SceneEditorBridge.CAMERA_ID -> Vector3(sceneCam.x, sceneCam.y, sceneCam.z)
                else -> null
            }
            if (origin != null) {
                drawGizmoCaps3d(shapes, origin, tool, axis, editorViewCam.position)
            }
            if (!hideCamera) {
                drawCameraCore3d(shapes, sceneCam, selectedId == SceneEditorBridge.CAMERA_ID)
            }
            for (st in states) {
                if (st.isLightMarker && st.visible) {
                    drawLightCore3d(shapes, st, selectedId == st.sceneObject.id)
                }
            }
        } else {
            if (!hideCamera) {
                drawCameraIcon2d(shapes, sceneCam, selectedId == SceneEditorBridge.CAMERA_ID)
            }
            val selState = selectedId?.let { id -> states.firstOrNull { it.sceneObject.id == id } }
            if (selState != null) {
                drawSelectionCorners2d(shapes, selState, activeColor)
            }
        }
        shapes.end()

        Gdx.gl.glDepthMask(true)
    }

    private fun drawGrid3d(shapes: ShapeRenderer) {
        val count = 12
        val step = 150f
        val extent = count * step
        for (i in -count..count) {
            val pos = i * step
            shapes.color = if (i == 0) COLOR_GRID_MAJOR else COLOR_GRID
            shapes.line(pos, 0f, -extent, pos, 0f, extent)
            shapes.line(-extent, 0f, pos, extent, 0f, pos)
        }
    }

    private fun drawAxes3d(shapes: ShapeRenderer) {
        val len = 460f
        shapes.color = COLOR_AXIS_X
        shapes.line(0f, 0f, 0f, len, 0f, 0f)
        shapes.color = COLOR_AXIS_Y
        shapes.line(0f, 0f, 0f, 0f, len, 0f)
        shapes.color = COLOR_AXIS_Z
        shapes.line(0f, 0f, 0f, 0f, 0f, len)
    }

    private fun drawGrid2d(shapes: ShapeRenderer, frameW: Float, frameH: Float) {
        val extent = 3000f
        val step = 150f
        var x = -extent
        while (x <= extent) {
            shapes.color = if (abs(x) < 1f) COLOR_GRID_MAJOR else COLOR_GRID
            shapes.line(x, -extent, 0f, x, extent, 0f)
            x += step
        }
        var y = -extent
        while (y <= extent) {
            shapes.color = if (abs(y) < 1f) COLOR_GRID_MAJOR else COLOR_GRID
            shapes.line(-extent, y, 0f, extent, y, 0f)
            y += step
        }
        // Пунктирная базовая рамка проекта
        shapes.color = Color(0.9f, 0.9f, 0.9f, 0.25f)
        drawDashedRect2d(shapes, 0f, 0f, frameW, frameH, 0f, 24f)
    }

    private fun drawAxes2d(shapes: ShapeRenderer) {
        shapes.color = COLOR_AXIS_X
        shapes.line(-3000f, 0f, 0f, 3000f, 0f, 0f)
        shapes.color = COLOR_AXIS_Y
        shapes.line(0f, -3000f, 0f, 0f, 3000f, 0f)
    }

    private fun drawDashedRect2d(
        shapes: ShapeRenderer,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        rotDeg: Float,
        dash: Float
    ) {
        val hw = w * 0.5f
        val hh = h * 0.5f
        val rad = rotDeg * MathUtils.degreesToRadians
        val c = cos(rad)
        val s = sin(rad)
        fun pt(lx: Float, ly: Float) = Vector3(cx + lx * c - ly * s, cy + lx * s + ly * c, 0f)
        val corners = arrayOf(pt(-hw, -hh), pt(hw, -hh), pt(hw, hh), pt(-hw, hh))
        for (i in 0..3) {
            val a = corners[i]
            val b = corners[(i + 1) % 4]
            val len = a.dst(b).coerceAtLeast(1f)
            val steps = (len / (dash * 1.8f)).toInt().coerceAtLeast(1)
            for (k in 0 until steps) {
                val t0 = k / steps.toFloat()
                val t1 = ((k + 0.58f) / steps.toFloat()).coerceAtMost(1f)
                shapes.line(
                    a.x + (b.x - a.x) * t0, a.y + (b.y - a.y) * t0, 0f,
                    a.x + (b.x - a.x) * t1, a.y + (b.y - a.y) * t1, 0f
                )
            }
        }
    }

    private fun drawCameraFrame2d(
        shapes: ShapeRenderer,
        cam: SceneCameraData,
        frameW: Float,
        frameH: Float,
        selected: Boolean
    ) {
        val z = cam.zoom.coerceIn(0.1f, 10f)
        val cw = frameW / z
        val ch = frameH / z
        shapes.color = if (selected) COLOR_CAMERA else COLOR_CAMERA_DIM
        drawDashedRect2d(shapes, cam.x, cam.y, cw, ch, cam.rotZ, if (selected) 26f else 34f)
        if (selected) {
            // Двойной контур для чёткого выделения камеры
            drawDashedRect2d(shapes, cam.x, cam.y, cw + 14f, ch + 14f, cam.rotZ, 26f)
        }
    }

    private fun drawCameraIcon2d(shapes: ShapeRenderer, cam: SceneCameraData, selected: Boolean) {
        shapes.color = if (selected) COLOR_CAMERA else COLOR_CAMERA_DIM
        val r = if (selected) 18f else 13f
        shapes.box(cam.x - r * 1.3f, cam.y - r * 0.85f, r * 0.5f, r * 2.6f, r * 1.7f, r)
    }

    private fun drawSelectionRect2d(shapes: ShapeRenderer, st: ObjectRuntimeState, color: Color) {
        val hw = maxOf(st.currentWidth() * 0.5f, 24f)
        val hh = maxOf(st.currentHeight() * 0.5f, 24f)
        val rotDeg = 90f - st.directionDeg
        val rad = rotDeg * MathUtils.degreesToRadians
        val c = cos(rad); val s = sin(rad)
        fun pt(lx: Float, ly: Float) = Vector3(st.x + lx * c - ly * s, st.y + lx * s + ly * c, st.z)
        val p0 = pt(-hw, -hh)
        val p1 = pt(hw, -hh)
        val p2 = pt(hw, hh)
        val p3 = pt(-hw, hh)
        shapes.color = color
        shapes.line(p0, p1)
        shapes.line(p1, p2)
        shapes.line(p2, p3)
        shapes.line(p3, p0)
    }

    private fun drawSelectionCorners2d(shapes: ShapeRenderer, st: ObjectRuntimeState, color: Color) {
        val hw = maxOf(st.currentWidth() * 0.5f, 24f)
        val hh = maxOf(st.currentHeight() * 0.5f, 24f)
        val rotDeg = 90f - st.directionDeg
        val rad = rotDeg * MathUtils.degreesToRadians
        val c = cos(rad); val s = sin(rad)
        fun pt(lx: Float, ly: Float) = Vector3(st.x + lx * c - ly * s, st.y + lx * s + ly * c, st.z)
        shapes.color = color
        val sz = 14f
        for (p in arrayOf(pt(-hw, -hh), pt(hw, -hh), pt(hw, hh), pt(-hw, hh))) {
            shapes.box(p.x - sz * 0.5f, p.y - sz * 0.5f, p.z - 1f, sz, sz, 2f)
        }
    }

    private fun drawSelectionBox3d(shapes: ShapeRenderer, st: ObjectRuntimeState, color: Color) {
        val hx = maxOf(st.baseWidth * 0.5f * (st.scaleXPercent / 100f) * (st.scalePercent / 100f), 25f)
        val hy = maxOf(st.baseHeight * 0.5f * (st.scaleYPercent / 100f) * (st.scalePercent / 100f), 25f)
        val hz = maxOf(st.baseDepth * 0.5f * (st.scaleZPercent / 100f) * (st.scalePercent / 100f), 25f)
        val rx = st.rotX
        val ry = if (st.customRotation) st.rotY else (90f - st.directionDeg)
        val rz = st.rotZ
        val origin = Vector3(st.x, st.y, st.z)
        val verts = arrayOf(
            Vector3(-hx, -hy, -hz), Vector3(hx, -hy, -hz), Vector3(hx, hy, -hz), Vector3(-hx, hy, -hz),
            Vector3(-hx, -hy, hz), Vector3(hx, -hy, hz), Vector3(hx, hy, hz), Vector3(-hx, hy, hz)
        ).map { origin.cpy().add(rotateEuler(it, rx, ry, rz)) }
        val edges = arrayOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 0,
            4 to 5, 5 to 6, 6 to 7, 7 to 4,
            0 to 4, 1 to 5, 2 to 6, 3 to 7
        )
        shapes.color = color
        for ((a, b) in edges) shapes.line(verts[a], verts[b])
    }

    private fun drawCameraFrustum3d(shapes: ShapeRenderer, cam: SceneCameraData, isVertical: Boolean, selected: Boolean) {
        val pos = Vector3(cam.x, cam.y, cam.z)
        val c = if (selected) COLOR_CAMERA else COLOR_CAMERA_DIM
        shapes.color = c

        // Корпус камеры
        val b = arrayOf(
            Vector3(-34f, -24f, -28f), Vector3(34f, -24f, -28f), Vector3(34f, 24f, -28f), Vector3(-34f, 24f, -28f),
            Vector3(-34f, -24f, 28f), Vector3(34f, -24f, 28f), Vector3(34f, 24f, 28f), Vector3(-34f, 24f, 28f)
        ).map { pos.cpy().add(rotateEuler(it, cam.rotX, cam.rotY, cam.rotZ)) }
        val edges = arrayOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 0,
            4 to 5, 5 to 6, 6 to 7, 7 to 4,
            0 to 4, 1 to 5, 2 to 6, 3 to 7
        )
        for ((i, j) in edges) shapes.line(b[i], b[j])

        // Пирамида обзора вперёд (-Z) с учётом ориентации сцены
        val dist = 320f
        val fh = dist * tan(cam.fov.coerceIn(15f, 120f) * 0.5f * MathUtils.degreesToRadians)
        val aspect = if (isVertical) (9f / 16f) else (16f / 9f)
        val fw = fh * aspect
        val f = arrayOf(
            Vector3(-fw, -fh, -dist),
            Vector3(fw, -fh, -dist),
            Vector3(fw, fh, -dist),
            Vector3(-fw, fh, -dist)
        ).map { pos.cpy().add(rotateEuler(it, cam.rotX, cam.rotY, cam.rotZ)) }
        for (i in 0..3) {
            shapes.line(pos, f[i])
            shapes.line(f[i], f[(i + 1) % 4])
        }
        // Центральный луч прицела, чтобы точно видеть, куда смотрит камера
        val aimEnd = pos.cpy().add(rotateEuler(Vector3(0f, 0f, -1100f), cam.rotX, cam.rotY, cam.rotZ))
        val crossH = rotateEuler(Vector3(24f, 0f, 0f), cam.rotX, cam.rotY, cam.rotZ)
        val crossV = rotateEuler(Vector3(0f, 24f, 0f), cam.rotX, cam.rotY, cam.rotZ)
        val aimMid = pos.cpy().add(rotateEuler(Vector3(0f, 0f, -dist), cam.rotX, cam.rotY, cam.rotZ))
        shapes.color = Color(1f, 0.92f, 0.45f, if (selected) 0.85f else 0.55f)
        shapes.line(pos, aimEnd)
        shapes.line(aimMid.cpy().sub(crossH), aimMid.cpy().add(crossH))
        shapes.line(aimMid.cpy().sub(crossV), aimMid.cpy().add(crossV))
        shapes.color = c
        // Треугольник «верх» камеры
        val uL = pos.cpy().add(rotateEuler(Vector3(-24f, fh + 14f, -dist), cam.rotX, cam.rotY, cam.rotZ))
        val uR = pos.cpy().add(rotateEuler(Vector3(24f, fh + 14f, -dist), cam.rotX, cam.rotY, cam.rotZ))
        val uT = pos.cpy().add(rotateEuler(Vector3(0f, fh + 52f, -dist), cam.rotX, cam.rotY, cam.rotZ))
        shapes.line(uL, uR)
        shapes.line(uR, uT)
        shapes.line(uT, uL)
    }

    private fun drawCameraCore3d(shapes: ShapeRenderer, cam: SceneCameraData, selected: Boolean) {
        shapes.color = if (selected) COLOR_CAMERA else COLOR_CAMERA_DIM
        val s = if (selected) 26f else 18f
        shapes.box(cam.x - s * 0.5f, cam.y - s * 0.5f, cam.z + s * 0.5f, s, s, s)
    }

    private fun drawCircle3d(shapes: ShapeRenderer, cx: Float, cy: Float, cz: Float, r: Float, axis: Int, segs: Int = 20) {
        var prevX = 0f; var prevY = 0f; var prevZ = 0f
        for (i in 0..segs) {
            val a = (i.toFloat() / segs) * MathUtils.PI2
            val ca = cos(a) * r
            val sa = sin(a) * r
            val x: Float; val y: Float; val z: Float
            when (axis) {
                0 -> { x = cx + ca; y = cy; z = cz + sa } // XZ
                1 -> { x = cx + ca; y = cy + sa; z = cz } // XY
                else -> { x = cx; y = cy + ca; z = cz + sa } // YZ
            }
            if (i > 0) shapes.line(prevX, prevY, prevZ, x, y, z)
            prevX = x; prevY = y; prevZ = z
        }
    }

    private fun drawLightGizmo3d(shapes: ShapeRenderer, st: ObjectRuntimeState, selected: Boolean) {
        val col = Color(
            st.lightColorR.coerceIn(0.2f, 1f),
            st.lightColorG.coerceIn(0.2f, 1f),
            st.lightColorB.coerceIn(0.2f, 1f),
            if (selected) 1f else 0.78f
        )
        shapes.color = if (st.lightEnabled) col else Color(0.55f, 0.55f, 0.55f, 0.55f)
        val r = if (selected) 36f else 28f
        drawCircle3d(shapes, st.x, st.y, st.z, r, 0)
        drawCircle3d(shapes, st.x, st.y, st.z, r, 1)
        drawCircle3d(shapes, st.x, st.y, st.z, r, 2)
        if (st.lightType == "dir") {
            val dir = rotateEuler(Vector3(0f, 0f, -1f), st.rotX, st.rotY, 0f).nor()
            val side = rotateEuler(Vector3(1f, 0f, 0f), st.rotX, st.rotY, 0f).nor()
            val up = rotateEuler(Vector3(0f, 1f, 0f), st.rotX, st.rotY, 0f).nor()
            val rayLen = if (selected) 210f else 150f
            val offsets = listOf(
                Vector3(0f, 0f, 0f),
                side.cpy().scl(26f),
                side.cpy().scl(-26f),
                up.cpy().scl(26f),
                up.cpy().scl(-26f)
            )
            for (o in offsets) {
                val sx = st.x + o.x; val sy = st.y + o.y; val sz = st.z + o.z
                shapes.line(sx, sy, sz, sx + dir.x * rayLen, sy + dir.y * rayLen, sz + dir.z * rayLen)
            }
        } else if (selected) {
            shapes.color = Color(col.r, col.g, col.b, 0.30f)
            val rangeR = st.lightRange.coerceIn(60f, 1800f)
            drawCircle3d(shapes, st.x, st.y, st.z, rangeR, 0, 32)
            drawCircle3d(shapes, st.x, st.y, st.z, rangeR, 1, 32)
        }
    }

    private fun drawLightCore3d(shapes: ShapeRenderer, st: ObjectRuntimeState, selected: Boolean) {
        shapes.color = if (st.lightEnabled) {
            Color(st.lightColorR.coerceIn(0.3f, 1f), st.lightColorG.coerceIn(0.3f, 1f), st.lightColorB.coerceIn(0.3f, 1f), 0.96f)
        } else {
            Color(0.5f, 0.5f, 0.5f, 0.7f)
        }
        val s = if (selected) 26f else 18f
        shapes.box(st.x - s * 0.5f, st.y - s * 0.5f, st.z + s * 0.5f, s, s, s)
    }

    private fun gizmoLength(origin: Vector3, viewCamPos: Vector3): Float =
        (origin.dst(viewCamPos) * 0.22f).coerceIn(110f, 380f)

    private fun drawGizmo3d(
        shapes: ShapeRenderer,
        origin: Vector3,
        axis: EditorAxisMode,
        viewCamPos: Vector3
    ) {
        val len = gizmoLength(origin, viewCamPos)
        fun drawAxisLine(dir: Vector3, col: Color, active: Boolean) {
            shapes.color = if (active) col else Color(col.r, col.g, col.b, 0.35f)
            shapes.line(origin, origin.cpy().mulAdd(dir, len))
        }
        drawAxisLine(Vector3.X, COLOR_AXIS_X, axis == EditorAxisMode.X || axis == EditorAxisMode.ALL)
        drawAxisLine(Vector3.Y, COLOR_AXIS_Y, axis == EditorAxisMode.Y || axis == EditorAxisMode.ALL)
        drawAxisLine(Vector3.Z, COLOR_AXIS_Z, axis == EditorAxisMode.Z || axis == EditorAxisMode.ALL)
    }

    private fun drawGizmoCaps3d(
        shapes: ShapeRenderer,
        origin: Vector3,
        tool: EditorToolMode,
        axis: EditorAxisMode,
        viewCamPos: Vector3
    ) {
        val len = gizmoLength(origin, viewCamPos)
        val cap = (len * 0.09f).coerceIn(10f, 28f)
        fun drawCap(dir: Vector3, col: Color, active: Boolean) {
            shapes.color = if (active) col else Color(col.r, col.g, col.b, 0.35f)
            val tip = origin.cpy().mulAdd(dir, len)
            shapes.box(tip.x - cap * 0.5f, tip.y - cap * 0.5f, tip.z + cap * 0.5f, cap, cap, cap)
        }
        val activeToolHint = tool != EditorToolMode.MOVE
        val s = if (activeToolHint) 1f else 1f
        drawCap(Vector3.X, COLOR_AXIS_X, (axis == EditorAxisMode.X || axis == EditorAxisMode.ALL) && s > 0f)
        drawCap(Vector3.Y, COLOR_AXIS_Y, axis == EditorAxisMode.Y || axis == EditorAxisMode.ALL)
        drawCap(Vector3.Z, COLOR_AXIS_Z, axis == EditorAxisMode.Z || axis == EditorAxisMode.ALL)
    }

    /** Луч-сфера / луч-плоскость выбор объекта или камеры в 3D (возвращает null при клике в пустоту). */
    fun pick3d(
        ray: Ray,
        states: List<ObjectRuntimeState>,
        sceneCam: SceneCameraData
    ): String? {
        var bestId: String? = null
        var bestDist = Float.MAX_VALUE

        // Камера сцены
        val camPos = Vector3(sceneCam.x, sceneCam.y, sceneCam.z)
        raySphereDist(ray, camPos, 72f)?.let { d ->
            if (d < bestDist) {
                bestDist = d
                bestId = SceneEditorBridge.CAMERA_ID
            }
        }

        // Реальные объекты сцены и маркеры света
        for (st in states) {
            if (!st.visible) continue
            val radius = if (st.isLightMarker) {
                64f
            } else {
                val rx = maxOf(st.baseWidth * 0.5f * (st.scaleXPercent / 100f) * (st.scalePercent / 100f), 45f)
                val ry = maxOf(st.baseHeight * 0.5f * (st.scaleYPercent / 100f) * (st.scalePercent / 100f), 45f)
                val rz = maxOf(st.baseDepth * 0.5f * (st.scaleZPercent / 100f) * (st.scalePercent / 100f), 45f)
                maxOf(rx, maxOf(ry, rz)) * 1.15f
            }
            val center = Vector3(st.x, st.y, st.z)
            raySphereDist(ray, center, radius)?.let { d ->
                if (d < bestDist) {
                    bestDist = d
                    bestId = st.sceneObject.id
                }
            }
        }
        return bestId
    }

    private fun raySphereDist(ray: Ray, center: Vector3, radius: Float): Float? {
        val ocX = ray.origin.x - center.x
        val ocY = ray.origin.y - center.y
        val ocZ = ray.origin.z - center.z
        val b = ocX * ray.direction.x + ocY * ray.direction.y + ocZ * ray.direction.z
        val c = ocX * ocX + ocY * ocY + ocZ * ocZ - radius * radius
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        if (t > 0f) return t
        val t2 = -b + sqrt(disc)
        return if (t2 > 0f) t2 else null
    }

    /** Выбор объекта или камеры в 2D (возвращает null при клике в пустоту). */
    fun pick2d(
        wx: Float,
        wy: Float,
        states: List<ObjectRuntimeState>,
        sceneCam: SceneCameraData,
        isVertical: Boolean,
        viewCamDist: Float,
        worldH: Float,
        frameWorldW: Float = 0f,
        frameWorldH: Float = 0f
    ): String? {
        // Сначала проверяем объекты сверху вниз по слоям
        val topDown = states.sortedWith(compareByDescending<ObjectRuntimeState> { it.layer }.thenByDescending { it.layerOrder })
        for (st in topDown) {
            val hw = maxOf(st.currentWidth() * 0.5f, 36f)
            val hh = maxOf(st.currentHeight() * 0.5f, 36f)
            val rotRad = -(90f - st.directionDeg) * MathUtils.degreesToRadians
            val dx = wx - st.x
            val dy = wy - st.y
            val lx = dx * cos(rotRad) - dy * sin(rotRad)
            val ly = dx * sin(rotRad) + dy * cos(rotRad)
            if (abs(lx) <= hw && abs(ly) <= hh) {
                return st.sceneObject.id
            }
        }
        // Затем проверяем центр камеры и строго конечные стороны её повёрнутой рамки
        val frameW = if (frameWorldW > 1f) frameWorldW else if (isVertical) 720f else 1280f
        val frameH = if (frameWorldH > 1f) frameWorldH else if (isVertical) 1280f else 720f
        val z = sceneCam.zoom.coerceIn(0.1f, 10f)
        val halfW = (frameW * 0.5f) / z
        val halfH = (frameH * 0.5f) / z
        val dx = wx - sceneCam.x
        val dy = wy - sceneCam.y
        val rotRad = -sceneCam.rotZ * MathUtils.degreesToRadians
        val lx = dx * cos(rotRad) - dy * sin(rotRad)
        val ly = dx * sin(rotRad) + dy * cos(rotRad)
        val worldPerUnit = (viewCamDist / maxOf(worldH, 1f)).coerceAtLeast(0.25f)
        val edgeTol = 34f * worldPerUnit
        val centerTol = 58f * worldPerUnit
        val nearCenter = sqrt(lx * lx + ly * ly) <= centerTol
        val nearVert = abs(abs(lx) - halfW) <= edgeTol && abs(ly) <= halfH + edgeTol
        val nearHoriz = abs(abs(ly) - halfH) <= edgeTol && abs(lx) <= halfW + edgeTol
        if (nearCenter || nearVert || nearHoriz) {
            return SceneEditorBridge.CAMERA_ID
        }
        return null
    }
}

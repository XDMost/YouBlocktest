package com.most.youblock

import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.most.youblock.common.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val CAMERA_ID = "__camera__"

private enum class EditorTool { MOVE, ROTATE, SCALE }
private enum class EditorAxis { ALL, X, Y, Z }

private data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
    fun len() = sqrt(x * x + y * y + z * z)
    fun norm(): Vec3 {
        val l = len()
        return if (l > 0.0001f) Vec3(x / l, y / l, z / l) else Vec3(0f, 0f, 1f)
    }
}

private data class ProjectedPt(val x: Float, val y: Float, val depth: Float, val visible: Boolean)

private fun degToRad(deg: Float): Float = (deg * PI / 180.0).toFloat()

private fun rotateEulerXYZ(p: Vec3, rxDeg: Float, ryDeg: Float, rzDeg: Float): Vec3 {
    val rx = degToRad(rxDeg)
    val ry = degToRad(ryDeg)
    val rz = degToRad(rzDeg)
    // Match LibGDX transform order: rotateY -> rotateX -> rotateZ
    val cz = cos(rz); val sz = sin(rz)
    val x1 = p.x * cz - p.y * sz
    val y1 = p.x * sz + p.y * cz
    val z1 = p.z
    val cx = cos(rx); val sx = sin(rx)
    val x2 = x1
    val y2 = y1 * cx - z1 * sx
    val z2 = y1 * sx + z1 * cx
    val cy = cos(ry); val sy = sin(ry)
    return Vec3(
        x2 * cy + z2 * sy,
        y2,
        -x2 * sy + z2 * cy
    )
}

/**
 * Кнопка «Глаз», полностью нарисованная через Compose Canvas,
 * для открытия визуального редактора сцены (2D / 3D).
 */
@Composable
fun EyeCanvasButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    testTag: String = "scene_eye_button",
    buttonSize: androidx.compose.ui.unit.Dp = 72.dp
) {
    val cardBg = Color(0xFF383838)
    val borderColor = Color(0xFF4A4A4A)
    val iconColor = Color(0xFFE4E6DE)

    Box(
        modifier = modifier
            .size(buttonSize)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .semantics { this.contentDescription = contentDescription }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(buttonSize * 0.5f)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f

            val eyePath = Path().apply {
                moveTo(w * 0.06f, cy)
                quadraticTo(cx, h * 0.06f, w * 0.94f, cy)
                quadraticTo(cx, h * 0.94f, w * 0.06f, cy)
                close()
            }
            drawPath(
                path = eyePath,
                color = iconColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            // Радужка
            drawCircle(
                color = iconColor,
                radius = minOf(w, h) * 0.21f,
                center = Offset(cx, cy),
                style = Stroke(width = 2.2.dp.toPx())
            )
            // Зрачок
            drawCircle(
                color = iconColor,
                radius = minOf(w, h) * 0.095f,
                center = Offset(cx, cy)
            )
            // Блик
            drawCircle(
                color = cardBg,
                radius = minOf(w, h) * 0.036f,
                center = Offset(cx - w * 0.035f, cy - h * 0.04f)
            )
        }
    }
}

/**
 * Полноэкранный визуальный редактор сцены (2D и 3D).
 * Позволяет выделять, переносить, поворачивать и масштабировать объекты, а также
 * видеть и настраивать саму камеру сцены.
 */
@Composable
fun VisualSceneEditor(
    sceneDir: File?,
    sceneName: String,
    is3d: Boolean,
    isVertical: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEn = AppSettings.getLanguage(context) == AppSettings.LANG_EN

    val titleFont = remember { FontFamily(Font(R.font.russo_one, FontWeight.Normal)) }
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }

    val bgDark = Color(0xFF1D1F22)
    val panelBg = Color(0xFF2B2E31)
    val cardBg = Color(0xFF383C40)
    val borderColor = Color(0xFF4A4F56)
    val textPrimary = Color(0xFFE4E6DE)
    val textSecondary = Color(0xFF9EA39E)
    val moveColor = Color(0xFF4CAF50)
    val rotateColor = Color(0xFFFF9800)
    val scaleColor = Color(0xFF42A5F5)
    val cameraColor = Color(0xFFFFD54F)

    var objects by remember { mutableStateOf<List<SceneAsset>>(emptyList()) }
    val transforms = remember { mutableStateMapOf<String, ObjectTransformData>() }
    val bitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    var cameraConfig by remember {
        mutableStateOf(
            if (is3d) SceneCameraConfig(x = 0f, y = 180f, z = 720f, rotX = -12f, fov = 53.1301f)
            else SceneCameraConfig(x = 0f, y = 0f, z = 720f, zoom = 1f)
        )
    }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var activeTool by remember { mutableStateOf(EditorTool.MOVE) }
    var activeAxis by remember { mutableStateOf(EditorAxis.ALL) }

    // Параметры камеры самого редактора (орбита в 3D, панорамирование/зум в 2D)
    var viewYaw by remember { mutableFloatStateOf(30f) }
    var viewPitch by remember { mutableFloatStateOf(24f) }
    var viewDist by remember { mutableFloatStateOf(1450f) }
    var pan2dX by remember { mutableFloatStateOf(0f) }
    var pan2dY by remember { mutableFloatStateOf(0f) }
    var zoom2d by remember { mutableFloatStateOf(0.55f) }

    var canvasWidth by remember { mutableFloatStateOf(1f) }
    var canvasHeight by remember { mutableFloatStateOf(1f) }

    val frameW = if (isVertical) 720f else 1280f
    val frameH = if (isVertical) 1280f else 720f

    LaunchedEffect(sceneDir, is3d) {
        val dir = sceneDir ?: return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            val objs = SceneAssetManager.load(dir, SceneAssetManager.TYPE_OBJECTS)
            val tMap = HashMap<String, ObjectTransformData>()
            val bmpMap = HashMap<String, ImageBitmap>()
            for (obj in objs) {
                tMap[obj.id] = SceneAssetManager.readObjectTransform(dir, obj.id)
                if (!is3d && obj.imagePath != null) {
                    val imgFile = File(obj.imagePath)
                    if (imgFile.exists()) {
                        try {
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(imgFile.absolutePath, opts)
                            var sample = 1
                            while (maxOf(opts.outWidth / sample, opts.outHeight / sample) > 384) {
                                sample *= 2
                            }
                            val decode = BitmapFactory.Options().apply { inSampleSize = sample }
                            BitmapFactory.decodeFile(imgFile.absolutePath, decode)?.let { bmp ->
                                bmpMap[obj.id] = bmp.asImageBitmap()
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            }
            val cam = SceneAssetManager.readSceneCamera(dir, is3d)
            Triple(objs, tMap to bmpMap, cam)
        }
        objects = loaded.first
        transforms.clear()
        transforms.putAll(loaded.second.first)
        bitmaps.clear()
        bitmaps.putAll(loaded.second.second)
        cameraConfig = loaded.third
        selectedId = loaded.first.firstOrNull()?.id
    }

    fun persistAll(showToast: Boolean = false) {
        val dir = sceneDir ?: return
        val tSnapshot = transforms.toMap()
        val cSnapshot = cameraConfig
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                var allOk = SceneAssetManager.saveSceneCamera(dir, cSnapshot)
                for ((id, t) in tSnapshot) {
                    if (!SceneAssetManager.saveObjectTransform(dir, id, t)) allOk = false
                }
                allOk
            }
            if (showToast) {
                Toast.makeText(
                    context,
                    LanguageManager.get(if (ok) "options_saved" else "error_action"),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    BackHandler {
        persistAll(false)
        onBack()
    }

    fun build3dCameraBasis(): Triple<Vec3, Vec3, Vec3> {
        val yr = degToRad(viewYaw)
        val pr = degToRad(viewPitch)
        val cp = cos(pr)
        val camPos = Vec3(
            viewDist * cp * sin(yr),
            viewDist * sin(pr),
            viewDist * cp * cos(yr)
        )
        val forward = (Vec3(0f, 0f, 0f) - camPos).norm()
        val worldUp = Vec3(0f, 1f, 0f)
        val right = forward.cross(worldUp).norm()
        val up = right.cross(forward).norm()
        return Triple(camPos, forward, right)
    }

    fun project3d(p: Vec3, w: Float, h: Float): ProjectedPt {
        val (camPos, forward, right) = build3dCameraBasis()
        val up = right.cross(forward).norm()
        val rel = p - camPos
        val z = rel.dot(forward)
        if (z <= 5f) return ProjectedPt(0f, 0f, z, false)
        val focal = (h * 0.5f) / tan(degToRad(52f) * 0.5f)
        val sx = w * 0.5f + (rel.dot(right) / z) * focal
        val sy = h * 0.5f - (rel.dot(up) / z) * focal
        return ProjectedPt(sx, sy, z, true)
    }

    fun updateSelected(deltaPan: Offset, zoomFactor: Float) {
        val targetId = selectedId ?: return
        if (targetId == CAMERA_ID) {
            val c = cameraConfig
            cameraConfig = when (activeTool) {
                EditorTool.MOVE -> {
                    if (is3d) {
                        val s = (viewDist / 900f).coerceIn(0.4f, 4f)
                        when (activeAxis) {
                            EditorAxis.X -> c.copy(x = c.x + deltaPan.x * s)
                            EditorAxis.Y -> c.copy(y = c.y - deltaPan.y * s)
                            EditorAxis.Z -> c.copy(z = c.z + deltaPan.y * s)
                            EditorAxis.ALL -> c.copy(x = c.x + deltaPan.x * s, y = c.y - deltaPan.y * s)
                        }
                    } else {
                        val inv = 1f / zoom2d.coerceAtLeast(0.1f)
                        when (activeAxis) {
                            EditorAxis.X -> c.copy(x = c.x + deltaPan.x * inv)
                            EditorAxis.Y -> c.copy(y = c.y - deltaPan.y * inv)
                            else -> c.copy(x = c.x + deltaPan.x * inv, y = c.y - deltaPan.y * inv)
                        }
                    }
                }
                EditorTool.ROTATE -> {
                    if (is3d) {
                        when (activeAxis) {
                            EditorAxis.X -> c.copy(rotX = (c.rotX + deltaPan.y * 0.35f).coerceIn(-85f, 85f))
                            EditorAxis.Z -> c.copy(rotZ = c.rotZ + deltaPan.x * 0.35f)
                            else -> c.copy(
                                rotY = c.rotY - deltaPan.x * 0.35f,
                                rotX = (c.rotX + deltaPan.y * 0.25f).coerceIn(-85f, 85f)
                            )
                        }
                    } else {
                        c.copy(rotZ = c.rotZ + deltaPan.x * 0.4f)
                    }
                }
                EditorTool.SCALE -> {
                    if (is3d) {
                        val deltaFov = (deltaPan.y * 0.15f) + (if (zoomFactor != 1f) (1f - zoomFactor) * 40f else 0f)
                        c.copy(fov = (c.fov + deltaFov).coerceIn(15f, 120f))
                    } else {
                        val z = c.zoom * (if (zoomFactor != 1f) zoomFactor else (1f - deltaPan.y * 0.004f))
                        c.copy(zoom = z.coerceIn(0.2f, 5f))
                    }
                }
            }
        } else {
            val cur = transforms[targetId] ?: ObjectTransformData()
            val updated = when (activeTool) {
                EditorTool.MOVE -> {
                    if (is3d) {
                        val s = (viewDist / 900f).coerceIn(0.4f, 4f)
                        when (activeAxis) {
                            EditorAxis.X -> cur.copy(x = cur.x + deltaPan.x * s)
                            EditorAxis.Y -> cur.copy(y = cur.y - deltaPan.y * s)
                            EditorAxis.Z -> cur.copy(z = cur.z + deltaPan.y * s)
                            EditorAxis.ALL -> cur.copy(x = cur.x + deltaPan.x * s, y = cur.y - deltaPan.y * s)
                        }
                    } else {
                        val inv = 1f / zoom2d.coerceAtLeast(0.1f)
                        when (activeAxis) {
                            EditorAxis.X -> cur.copy(x = cur.x + deltaPan.x * inv)
                            EditorAxis.Y -> cur.copy(y = cur.y - deltaPan.y * inv)
                            else -> cur.copy(x = cur.x + deltaPan.x * inv, y = cur.y - deltaPan.y * inv)
                        }
                    }
                }
                EditorTool.ROTATE -> {
                    if (is3d) {
                        when (activeAxis) {
                            EditorAxis.X -> cur.copy(rotX = cur.rotX + deltaPan.y * 0.45f)
                            EditorAxis.Y -> cur.copy(rotY = cur.rotY + deltaPan.x * 0.45f)
                            EditorAxis.Z -> cur.copy(rotZ = cur.rotZ + deltaPan.x * 0.45f)
                            EditorAxis.ALL -> cur.copy(
                                rotY = cur.rotY + deltaPan.x * 0.45f,
                                rotX = cur.rotX + deltaPan.y * 0.35f
                            )
                        }
                    } else {
                        cur.copy(rotation2d = cur.rotation2d + deltaPan.x * 0.45f)
                    }
                }
                EditorTool.SCALE -> {
                    val mult = if (abs(zoomFactor - 1f) > 0.001f) zoomFactor else (1f - deltaPan.y * 0.005f + deltaPan.x * 0.005f)
                    when (activeAxis) {
                        EditorAxis.X -> cur.copy(scaleX = (cur.scaleX * mult).coerceIn(0.1f, 10f))
                        EditorAxis.Y -> cur.copy(scaleY = (cur.scaleY * mult).coerceIn(0.1f, 10f))
                        EditorAxis.Z -> cur.copy(scaleZ = (cur.scaleZ * mult).coerceIn(0.1f, 10f))
                        EditorAxis.ALL -> cur.copy(
                            scaleX = (cur.scaleX * mult).coerceIn(0.1f, 10f),
                            scaleY = (cur.scaleY * mult).coerceIn(0.1f, 10f),
                            scaleZ = (cur.scaleZ * mult).coerceIn(0.1f, 10f)
                        )
                    }
                }
            }
            transforms[targetId] = updated
        }
    }

    var viewportOrbitMode by remember { mutableStateOf(false) }

    val activeToolColor = when (activeTool) {
        EditorTool.MOVE -> moveColor
        EditorTool.ROTATE -> rotateColor
        EditorTool.SCALE -> scaleColor
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgDark)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // ---------- Верхняя панель ----------
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(panelBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cardBg)
                    .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                    .clickable {
                        persistAll(false)
                        onBack()
                    }
                    .semantics { contentDescription = LanguageManager.get("back") }
                    .testTag("scene_editor_back"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(18.dp)) {
                    val stroke = 2.2.dp.toPx()
                    drawLine(textPrimary, Offset(size.width, size.height / 2), Offset(size.width * 0.1f, size.height / 2), stroke, StrokeCap.Round)
                    drawLine(textPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.14f), stroke, StrokeCap.Round)
                    drawLine(textPrimary, Offset(size.width * 0.1f, size.height / 2), Offset(size.width * 0.42f, size.height * 0.86f), stroke, StrokeCap.Round)
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = LanguageManager.get("scene_editor_title"),
                    color = textPrimary,
                    fontSize = 16.sp,
                    fontFamily = titleFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$sceneName · ${if (is3d) "3D" else "2D"}",
                    color = textSecondary,
                    fontSize = 11.sp,
                    fontFamily = bodyFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Переключатель «Двигать сцену / объект»
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (viewportOrbitMode) cameraColor.copy(alpha = 0.2f) else cardBg)
                    .border(
                        1.dp,
                        if (viewportOrbitMode) cameraColor else borderColor,
                        RoundedCornerShape(12.dp)
                    )
                    .clickable { viewportOrbitMode = !viewportOrbitMode }
                    .padding(horizontal = 10.dp)
                    .testTag("scene_editor_orbit_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (viewportOrbitMode) {
                        if (is3d) LanguageManager.get("scene_editor_orbit") else LanguageManager.get("scene_editor_pan")
                    } else {
                        LanguageManager.get("scene_editor_edit_target")
                    },
                    color = if (viewportOrbitMode) cameraColor else textPrimary,
                    fontSize = 11.sp,
                    fontFamily = bodyFont
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Кнопка сохранения
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(moveColor.copy(alpha = 0.22f))
                    .border(1.dp, moveColor, RoundedCornerShape(12.dp))
                    .clickable { persistAll(true) }
                    .padding(horizontal = 12.dp)
                    .testTag("scene_editor_save"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = LanguageManager.get("save"),
                    color = textPrimary,
                    fontSize = 12.sp,
                    fontFamily = bodyFont
                )
            }
        }

        // ---------- Интерактивный холст сцены (2D / 3D) ----------
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onSizeChanged {
                    canvasWidth = it.width.toFloat().coerceAtLeast(1f)
                    canvasHeight = it.height.toFloat().coerceAtLeast(1f)
                }
                .pointerInput(is3d, selectedId, activeTool, activeAxis, viewportOrbitMode) {
                    detectTapGestures { tap ->
                        if (is3d) {
                            // Проверяем попадание по камере сцены
                            val camPt = project3d(Vec3(cameraConfig.x, cameraConfig.y, cameraConfig.z), canvasWidth, canvasHeight)
                            var bestId: String? = null
                            var bestDist = 72f
                            if (camPt.visible) {
                                val d = hypot(tap.x - camPt.x, tap.y - camPt.y)
                                if (d < bestDist) {
                                    bestDist = d
                                    bestId = CAMERA_ID
                                }
                            }
                            for (obj in objects) {
                                val t = transforms[obj.id] ?: ObjectTransformData()
                                val pt = project3d(Vec3(t.x, t.y, t.z), canvasWidth, canvasHeight)
                                if (pt.visible) {
                                    val d = hypot(tap.x - pt.x, tap.y - pt.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestId = obj.id
                                    }
                                }
                            }
                            selectedId = bestId
                            if (bestId != null) {
                                viewportOrbitMode = false
                            }
                        } else {
                            val cx = canvasWidth * 0.5f + pan2dX
                            val cy = canvasHeight * 0.5f + pan2dY
                            val wx = (tap.x - cx) / zoom2d
                            val wy = -(tap.y - cy) / zoom2d
                            var picked: String? = null
                            for (obj in objects.asReversed()) {
                                val t = transforms[obj.id] ?: ObjectTransformData()
                                val hw = 150f * t.scaleX
                                val hh = 150f * t.scaleY
                                if (abs(wx - t.x) <= hw && abs(wy - t.y) <= hh) {
                                    picked = obj.id
                                    break
                                }
                            }
                            if (picked == null) {
                                val halfCamW = (frameW * 0.5f) / cameraConfig.zoom.coerceAtLeast(0.1f)
                                val halfCamH = (frameH * 0.5f) / cameraConfig.zoom.coerceAtLeast(0.1f)
                                // Переводим точку нажатия в локальные координаты камеры с учётом её поворота
                                val dx = wx - cameraConfig.x
                                val dy = wy - cameraConfig.y
                                val rad = degToRad(cameraConfig.rotZ)
                                val lx = dx * cos(rad) - dy * sin(rad)
                                val ly = dx * sin(rad) + dy * cos(rad)
                                val edgeTol = 36f / zoom2d.coerceAtLeast(0.1f)
                                val distCenter = hypot(lx, ly)
                                val nearVerticalEdge = abs(abs(lx) - halfCamW) < edgeTol && abs(ly) <= halfCamH + edgeTol
                                val nearHorizontalEdge = abs(abs(ly) - halfCamH) < edgeTol && abs(lx) <= halfCamW + edgeTol
                                if (distCenter < 65f / zoom2d.coerceAtLeast(0.1f) || nearVerticalEdge || nearHorizontalEdge) {
                                    picked = CAMERA_ID
                                }
                            }
                            selectedId = picked
                            if (picked != null) {
                                viewportOrbitMode = false
                            }
                        }
                    }
                }
                .pointerInput(is3d, selectedId, activeTool, activeAxis, viewportOrbitMode) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (viewportOrbitMode || selectedId == null) {
                            if (is3d) {
                                viewYaw -= pan.x * 0.35f
                                viewPitch = (viewPitch + pan.y * 0.3f).coerceIn(-80f, 80f)
                                viewDist = (viewDist / zoom.coerceIn(0.5f, 2f)).coerceIn(300f, 5000f)
                            } else {
                                pan2dX += pan.x
                                pan2dY += pan.y
                                zoom2d = (zoom2d * zoom).coerceIn(0.15f, 3.5f)
                            }
                        } else {
                            if (abs(zoom - 1f) > 0.02f && activeTool != EditorTool.SCALE) {
                                if (is3d) {
                                    viewDist = (viewDist / zoom.coerceIn(0.5f, 2f)).coerceIn(300f, 5000f)
                                } else {
                                    zoom2d = (zoom2d * zoom).coerceIn(0.15f, 3.5f)
                                }
                            }
                            updateSelected(pan, zoom)
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (is3d) {
                    draw3dSceneViewport(
                        w = w,
                        h = h,
                        objects = objects,
                        transforms = transforms,
                        cam = cameraConfig,
                        selectedId = selectedId,
                        activeTool = activeTool,
                        activeAxis = activeAxis,
                        project = { pt -> project3d(pt, w, h) },
                        cameraColor = cameraColor,
                        toolColor = activeToolColor
                    )
                } else {
                    draw2dSceneViewport(
                        w = w,
                        h = h,
                        frameW = frameW,
                        frameH = frameH,
                        panX = pan2dX,
                        panY = pan2dY,
                        zoom = zoom2d,
                        objects = objects,
                        transforms = transforms,
                        bitmaps = bitmaps,
                        cam = cameraConfig,
                        selectedId = selectedId,
                        cameraColor = cameraColor,
                        toolColor = activeToolColor
                    )
                }
            }

            // Подсказка режима жестов в углу холста
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xBB1D1F22))
                    .border(1.dp, borderColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                val currentId = selectedId
                val badgeText = if (currentId == null) {
                    if (is3d) LanguageManager.get("scene_editor_orbit") else LanguageManager.get("scene_editor_pan")
                } else {
                    val selectedName = if (currentId == CAMERA_ID) {
                        LanguageManager.get("scene_editor_camera")
                    } else {
                        objects.firstOrNull { it.id == currentId }?.name ?: "—"
                    }
                    val toolName = when (activeTool) {
                        EditorTool.MOVE -> LanguageManager.get("scene_editor_move")
                        EditorTool.ROTATE -> LanguageManager.get("scene_editor_rotate")
                        EditorTool.SCALE -> LanguageManager.get("scene_editor_scale")
                    }
                    "$selectedName · $toolName"
                }
                Text(
                    text = badgeText,
                    color = when (currentId) {
                        CAMERA_ID -> cameraColor
                        null -> textSecondary
                        else -> textPrimary
                    },
                    fontSize = 11.sp,
                    fontFamily = bodyFont
                )
            }
        }

        // ---------- Нижняя панель инструментов и параметров ----------
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(panelBg)
                .border(1.dp, borderColor)
                .padding(top = 8.dp, bottom = 10.dp)
        ) {
            // Выбор объекта или камеры
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = CAMERA_ID) {
                    val isSel = selectedId == CAMERA_ID
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) cameraColor.copy(alpha = 0.24f) else cardBg)
                            .border(1.dp, if (isSel) cameraColor else borderColor, RoundedCornerShape(10.dp))
                            .clickable { selectedId = if (isSel) null else CAMERA_ID }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(cameraColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = LanguageManager.get("scene_editor_camera"),
                            color = if (isSel) cameraColor else textPrimary,
                            fontSize = 12.sp,
                            fontFamily = bodyFont
                        )
                    }
                }
                items(objects, key = { it.id }) { obj ->
                    val isSel = selectedId == obj.id
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) activeToolColor.copy(alpha = 0.22f) else cardBg)
                            .border(1.dp, if (isSel) activeToolColor else borderColor, RoundedCornerShape(10.dp))
                            .clickable { selectedId = if (isSel) null else obj.id }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = obj.name,
                            color = if (isSel) textPrimary else textSecondary,
                            fontSize = 12.sp,
                            fontFamily = bodyFont,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Переключатель инструментов + оси + слайдеры (только если что-то выбрано)
            val currentSel = selectedId
            if (currentSel == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = LanguageManager.get("scene_editor_select_hint"),
                        color = textSecondary,
                        fontSize = 12.sp,
                        fontFamily = bodyFont
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolButton(
                        label = LanguageManager.get("scene_editor_move"),
                        selected = activeTool == EditorTool.MOVE,
                        accent = moveColor,
                        onClick = { activeTool = EditorTool.MOVE },
                        modifier = Modifier.weight(1f).testTag("tool_move")
                    )
                    ToolButton(
                        label = LanguageManager.get("scene_editor_rotate"),
                        selected = activeTool == EditorTool.ROTATE,
                        accent = rotateColor,
                        onClick = { activeTool = EditorTool.ROTATE },
                        modifier = Modifier.weight(1f).testTag("tool_rotate")
                    )
                    ToolButton(
                        label = if (currentSel == CAMERA_ID) {
                            if (is3d) "FOV" else LanguageManager.get("scene_editor_zoom")
                        } else {
                            LanguageManager.get("scene_editor_scale")
                        },
                        selected = activeTool == EditorTool.SCALE,
                        accent = scaleColor,
                        onClick = { activeTool = EditorTool.SCALE },
                        modifier = Modifier.weight(1f).testTag("tool_scale")
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                val axes = if (is3d) listOf(EditorAxis.ALL, EditorAxis.X, EditorAxis.Y, EditorAxis.Z)
                else listOf(EditorAxis.ALL, EditorAxis.X, EditorAxis.Y)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    axes.forEach { ax ->
                        val label = when (ax) {
                            EditorAxis.ALL -> if (is3d) "XYZ" else "XY"
                            EditorAxis.X -> "X"
                            EditorAxis.Y -> "Y"
                            EditorAxis.Z -> "Z"
                        }
                        val axColor = when (ax) {
                            EditorAxis.X -> Color(0xFFEF5350)
                            EditorAxis.Y -> Color(0xFF66BB6A)
                            EditorAxis.Z -> Color(0xFF42A5F5)
                            EditorAxis.ALL -> textPrimary
                        }
                        val isSel = activeAxis == ax
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) axColor.copy(alpha = 0.22f) else cardBg)
                                .border(1.dp, if (isSel) axColor else borderColor, RoundedCornerShape(8.dp))
                                .clickable { activeAxis = ax },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, color = if (isSel) axColor else textSecondary, fontSize = 12.sp, fontFamily = bodyFont)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (currentSel == CAMERA_ID) {
                    val c = cameraConfig
                    when (activeTool) {
                        EditorTool.MOVE -> {
                            ValueSliderRow("X", c.x, -2000f..2000f, Color(0xFFEF5350)) { cameraConfig = c.copy(x = it) }
                            ValueSliderRow("Y", c.y, -2000f..2000f, Color(0xFF66BB6A)) { cameraConfig = c.copy(y = it) }
                            if (is3d) {
                                ValueSliderRow("Z", c.z, -2500f..2500f, Color(0xFF42A5F5)) { cameraConfig = c.copy(z = it) }
                            }
                        }
                        EditorTool.ROTATE -> {
                            if (is3d) {
                                ValueSliderRow("Pitch", c.rotX, -85f..85f, Color(0xFFEF5350)) { cameraConfig = c.copy(rotX = it) }
                                ValueSliderRow("Yaw", c.rotY, -180f..180f, Color(0xFF66BB6A)) { cameraConfig = c.copy(rotY = it) }
                            } else {
                                ValueSliderRow(if (isEn) "Angle" else "Угол", c.rotZ, -180f..180f, rotateColor) { cameraConfig = c.copy(rotZ = it) }
                            }
                        }
                        EditorTool.SCALE -> {
                            if (is3d) {
                                ValueSliderRow("FOV", c.fov, 15f..120f, cameraColor) { cameraConfig = c.copy(fov = it) }
                            } else {
                                ValueSliderRow(if (isEn) "Zoom" else "Зум", c.zoom, 0.2f..4f, cameraColor, decimals = true) { cameraConfig = c.copy(zoom = it) }
                            }
                        }
                    }
                } else {
                    val t = transforms[currentSel] ?: ObjectTransformData()
                    when (activeTool) {
                        EditorTool.MOVE -> {
                            ValueSliderRow("X", t.x, -1500f..1500f, Color(0xFFEF5350)) { transforms[currentSel] = t.copy(x = it) }
                            ValueSliderRow("Y", t.y, -1500f..1500f, Color(0xFF66BB6A)) { transforms[currentSel] = t.copy(y = it) }
                            if (is3d) {
                                ValueSliderRow("Z", t.z, -1500f..1500f, Color(0xFF42A5F5)) { transforms[currentSel] = t.copy(z = it) }
                            }
                        }
                        EditorTool.ROTATE -> {
                            if (is3d) {
                                ValueSliderRow("RX", t.rotX, -180f..180f, Color(0xFFEF5350)) { transforms[currentSel] = t.copy(rotX = it) }
                                ValueSliderRow("RY", t.rotY, -180f..180f, Color(0xFF66BB6A)) { transforms[currentSel] = t.copy(rotY = it) }
                                ValueSliderRow("RZ", t.rotZ, -180f..180f, Color(0xFF42A5F5)) { transforms[currentSel] = t.copy(rotZ = it) }
                            } else {
                                ValueSliderRow(if (isEn) "Angle" else "Угол", t.rotation2d, -180f..180f, rotateColor) {
                                    transforms[currentSel] = t.copy(rotation2d = it)
                                }
                            }
                        }
                        EditorTool.SCALE -> {
                            ValueSliderRow("SX", t.scaleX, 0.1f..5f, Color(0xFFEF5350), decimals = true) {
                                transforms[currentSel] = t.copy(scaleX = it)
                            }
                            ValueSliderRow("SY", t.scaleY, 0.1f..5f, Color(0xFF66BB6A), decimals = true) {
                                transforms[currentSel] = t.copy(scaleY = it)
                            }
                            if (is3d) {
                                ValueSliderRow("SZ", t.scaleZ, 0.1f..5f, Color(0xFF42A5F5), decimals = true) {
                                    transforms[currentSel] = t.copy(scaleZ = it)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.25f) else Color(0xFF383C40))
            .border(1.dp, if (selected) accent else Color(0xFF4A4F56), RoundedCornerShape(10.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFFE4E6DE) else Color(0xFF9EA39E),
            fontSize = 12.sp,
            fontFamily = bodyFont,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ValueSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    decimals: Boolean = false,
    onChange: (Float) -> Unit
) {
    val bodyFont = remember { FontFamily(Font(R.font.aminahs_bold, FontWeight.Normal)) }
    val formatted = if (decimals) String.format("%.2f", value) else value.roundToInt().toString()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontFamily = bodyFont,
            modifier = Modifier.width(42.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0xFF4A4F56)
            ),
            modifier = Modifier.weight(1f).height(28.dp)
        )
        Text(
            text = formatted,
            color = Color(0xFFE4E6DE),
            fontSize = 11.sp,
            fontFamily = bodyFont,
            modifier = Modifier.width(46.dp).padding(start = 6.dp)
        )
    }
}

private fun hypot(dx: Float, dy: Float): Float = sqrt(dx * dx + dy * dy)

private fun DrawScope.draw2dSceneViewport(
    w: Float,
    h: Float,
    frameW: Float,
    frameH: Float,
    panX: Float,
    panY: Float,
    zoom: Float,
    objects: List<SceneAsset>,
    transforms: Map<String, ObjectTransformData>,
    bitmaps: Map<String, ImageBitmap>,
    cam: SceneCameraConfig,
    selectedId: String?,
    cameraColor: Color,
    toolColor: Color
) {
    val cx = w * 0.5f + panX
    val cy = h * 0.5f + panY

    // Сетка
    val stepWorld = 100f
    val stepPx = stepWorld * zoom
    if (stepPx >= 12f) {
        val gridColor = Color(0xFF2E3236)
        val startX = cx % stepPx
        var x = startX
        while (x < w) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
            x += stepPx
        }
        val startY = cy % stepPx
        var y = startY
        while (y < h) {
            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            y += stepPx
        }
    }

    // Оси мира X / Y
    drawLine(Color(0x88EF5350), Offset(0f, cy), Offset(w, cy), strokeWidth = 2f)
    drawLine(Color(0x8866BB6A), Offset(cx, 0f), Offset(cx, h), strokeWidth = 2f)

    // Рамка стартового экрана проекта
    val fW = frameW * zoom
    val fH = frameH * zoom
    drawRect(
        color = Color(0x55E4E6DE),
        topLeft = Offset(cx - fW * 0.5f, cy - fH * 0.5f),
        size = Size(fW, fH),
        style = Stroke(width = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    )

    val textPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.parseColor("#E4E6DE")
        textSize = 24f
        textAlign = android.graphics.Paint.Align.CENTER
        isAntiAlias = true
    }

    // Объекты сцены
    for (obj in objects) {
        val t = transforms[obj.id] ?: ObjectTransformData()
        val ox = cx + t.x * zoom
        val oy = cy - t.y * zoom
        val drawW = (240f * t.scaleX * zoom).coerceAtLeast(18f)
        val drawH = (240f * t.scaleY * zoom).coerceAtLeast(18f)
        val isSel = selectedId == obj.id

        rotate(degrees = t.rotation2d, pivot = Offset(ox, oy)) {
            val bmp = bitmaps[obj.id]
            if (bmp != null) {
                val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1)
                val bw = if (aspect >= 1f) drawW else drawH * aspect
                val bh = if (aspect >= 1f) drawW / aspect else drawH
                drawImage(
                    image = bmp,
                    dstOffset = IntOffset((ox - bw * 0.5f).roundToInt(), (oy - bh * 0.5f).roundToInt()),
                    dstSize = IntSize(bw.roundToInt().coerceAtLeast(1), bh.roundToInt().coerceAtLeast(1))
                )
            } else {
                drawRect(
                    color = Color(0x664F6B88),
                    topLeft = Offset(ox - drawW * 0.5f, oy - drawH * 0.5f),
                    size = Size(drawW, drawH)
                )
            }

            drawRect(
                color = if (isSel) toolColor else Color(0x88E4E6DE),
                topLeft = Offset(ox - drawW * 0.5f, oy - drawH * 0.5f),
                size = Size(drawW, drawH),
                style = Stroke(width = if (isSel) 3.5f else 1.5f)
            )
            if (isSel) {
                // Маркеры углов
                val r = 6.dp.toPx()
                drawCircle(toolColor, r, Offset(ox - drawW * 0.5f, oy - drawH * 0.5f))
                drawCircle(toolColor, r, Offset(ox + drawW * 0.5f, oy - drawH * 0.5f))
                drawCircle(toolColor, r, Offset(ox - drawW * 0.5f, oy + drawH * 0.5f))
                drawCircle(toolColor, r, Offset(ox + drawW * 0.5f, oy + drawH * 0.5f))
            }
        }

        drawContext.canvas.nativeCanvas.drawText(obj.name, ox, oy + drawH * 0.5f + 28f, textPaint)
    }

    // Видимая рамка и значок камеры 2D
    val camSx = cx + cam.x * zoom
    val camSy = cy - cam.y * zoom
    val camW = (frameW / cam.zoom.coerceIn(0.1f, 10f)) * zoom
    val camH = (frameH / cam.zoom.coerceIn(0.1f, 10f)) * zoom
    val isCamSel = selectedId == CAMERA_ID

    rotate(degrees = cam.rotZ, pivot = Offset(camSx, camSy)) {
        drawRect(
            color = if (isCamSel) cameraColor else cameraColor.copy(alpha = 0.78f),
            topLeft = Offset(camSx - camW * 0.5f, camSy - camH * 0.5f),
            size = Size(camW, camH),
            style = Stroke(
                width = if (isCamSel) 4f else 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
            )
        )
        // Значок камеры в центре рамки
        val bw = 26.dp.toPx()
        val bh = 18.dp.toPx()
        drawRoundRect(
            color = Color(0xCC1D1F22),
            topLeft = Offset(camSx - bw * 0.5f, camSy - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())
        )
        drawRoundRect(
            color = cameraColor,
            topLeft = Offset(camSx - bw * 0.5f, camSy - bh * 0.5f),
            size = Size(bw, bh),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
            style = Stroke(width = 2.dp.toPx())
        )
        drawCircle(cameraColor, 4.5.dp.toPx(), Offset(camSx, camSy))
    }

    val camPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.parseColor("#FFD54F")
        textSize = 24f
        textAlign = android.graphics.Paint.Align.CENTER
        isAntiAlias = true
        isFakeBoldText = true
    }
    drawContext.canvas.nativeCanvas.drawText(
        LanguageManager.get("scene_editor_camera"),
        camSx,
        camSy - camH * 0.5f - 10f,
        camPaint
    )
}

private fun DrawScope.draw3dSceneViewport(
    w: Float,
    h: Float,
    objects: List<SceneAsset>,
    transforms: Map<String, ObjectTransformData>,
    cam: SceneCameraConfig,
    selectedId: String?,
    activeTool: EditorTool,
    activeAxis: EditorAxis,
    project: (Vec3) -> ProjectedPt,
    cameraColor: Color,
    toolColor: Color
) {
    // 1. Сетка на полу XZ (y = 0)
    val gridLines = 10
    val step = 150f
    val extent = gridLines * step
    for (i in -gridLines..gridLines) {
        val pos = i * step
        val color = if (i == 0) Color(0xFF4F555D) else Color(0xFF2B2F34)
        val a1 = project(Vec3(pos, 0f, -extent))
        val b1 = project(Vec3(pos, 0f, extent))
        if (a1.visible && b1.visible) drawLine(color, Offset(a1.x, a1.y), Offset(b1.x, b1.y), 1f)

        val a2 = project(Vec3(-extent, 0f, pos))
        val b2 = project(Vec3(extent, 0f, pos))
        if (a2.visible && b2.visible) drawLine(color, Offset(a2.x, a2.y), Offset(b2.x, b2.y), 1f)
    }

    // 2. Оси координат X (красный), Y (зелёный), Z (синий)
    fun drawAxis(to: Vec3, color: Color) {
        val p0 = project(Vec3(0f, 0f, 0f))
        val p1 = project(to)
        if (p0.visible && p1.visible) drawLine(color, Offset(p0.x, p0.y), Offset(p1.x, p1.y), 3f, StrokeCap.Round)
    }
    drawAxis(Vec3(420f, 0f, 0f), Color(0xFFEF5350))
    drawAxis(Vec3(0f, 420f, 0f), Color(0xFF66BB6A))
    drawAxis(Vec3(0f, 0f, 420f), Color(0xFF42A5F5))

    val labelPaint = android.graphics.Paint().apply {
        color = android.graphics.Color.parseColor("#E4E6DE")
        textSize = 24f
        textAlign = android.graphics.Paint.Align.CENTER
        isAntiAlias = true
    }

    // 3. Сортируем объекты по глубине (от дальних к ближним)
    val sorted = objects.map { obj ->
        val t = transforms[obj.id] ?: ObjectTransformData()
        val depth = project(Vec3(t.x, t.y, t.z)).depth
        Triple(obj, t, depth)
    }.sortedByDescending { it.third }

    val cubeVerts = arrayOf(
        Vec3(-1f, -1f, -1f), Vec3(1f, -1f, -1f), Vec3(1f, 1f, -1f), Vec3(-1f, 1f, -1f),
        Vec3(-1f, -1f, 1f), Vec3(1f, -1f, 1f), Vec3(1f, 1f, 1f), Vec3(-1f, 1f, 1f)
    )
    val cubeEdges = arrayOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 0,
        4 to 5, 5 to 6, 6 to 7, 7 to 4,
        0 to 4, 1 to 5, 2 to 6, 3 to 7
    )
    val faces = arrayOf(
        intArrayOf(0, 1, 2, 3), intArrayOf(4, 5, 6, 7),
        intArrayOf(0, 1, 5, 4), intArrayOf(2, 3, 7, 6),
        intArrayOf(0, 3, 7, 4), intArrayOf(1, 2, 6, 5)
    )

    for ((obj, t, _) in sorted) {
        val isSel = selectedId == obj.id
        val pos = Vec3(t.x, t.y, t.z)
        val half = 120f
        val proj = cubeVerts.map { v ->
            val scaled = Vec3(v.x * half * t.scaleX, v.y * half * t.scaleY, v.z * half * t.scaleZ)
            project(pos + rotateEulerXYZ(scaled, t.rotX, t.rotY, t.rotZ))
        }
        val fillColor = if (isSel) toolColor.copy(alpha = 0.24f) else Color(0x336688AA)
        val edgeColor = if (isSel) toolColor else Color(0xFFAAB8C8)

        for (f in faces) {
            val pts = f.map { proj[it] }
            if (pts.all { it.visible }) {
                val p = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (k in 1..3) lineTo(pts[k].x, pts[k].y)
                    close()
                }
                drawPath(p, fillColor)
            }
        }
        for ((a, b) in cubeEdges) {
            val p1 = proj[a]; val p2 = proj[b]
            if (p1.visible && p2.visible) {
                drawLine(edgeColor, Offset(p1.x, p1.y), Offset(p2.x, p2.y), if (isSel) 3f else 1.8f)
            }
        }
        val centerPt = project(pos)
        if (centerPt.visible) {
            drawContext.canvas.nativeCanvas.drawText(obj.name, centerPt.x, centerPt.y - 8f, labelPaint)
        }
        if (isSel) draw3dGizmo(pos, activeTool, activeAxis, project)
    }

    // 4. Видимая 3D-модель камеры (корпус + пирамида обзора/frustum + направление)
    val camPos = Vec3(cam.x, cam.y, cam.z)
    val isCamSel = selectedId == CAMERA_ID
    val bodyVerts = listOf(
        Vec3(-32f, -22f, -26f), Vec3(32f, -22f, -26f), Vec3(32f, 22f, -26f), Vec3(-32f, 22f, -26f),
        Vec3(-32f, -22f, 26f), Vec3(32f, -22f, 26f), Vec3(32f, 22f, 26f), Vec3(-32f, 22f, 26f)
    ).map { project(camPos + rotateEulerXYZ(it, cam.rotX, cam.rotY, cam.rotZ)) }

    val cEdge = if (isCamSel) cameraColor else cameraColor.copy(alpha = 0.85f)
    for ((a, b) in cubeEdges) {
        val p1 = bodyVerts[a]; val p2 = bodyVerts[b]
        if (p1.visible && p2.visible) {
            drawLine(cEdge, Offset(p1.x, p1.y), Offset(p2.x, p2.y), if (isCamSel) 3.4f else 2.2f)
        }
    }

    // Пирамида обзора (frustum) камеры вперёд вдоль локальной оси -Z
    val frustumDist = 230f
    val halfFovY = tan(degToRad(cam.fov.coerceIn(15f, 120f)) * 0.5f)
    val fh = frustumDist * halfFovY
    val fw = fh * (16f / 9f)
    val fCorners = listOf(
        Vec3(-fw, -fh, -frustumDist),
        Vec3(fw, -fh, -frustumDist),
        Vec3(fw, fh, -frustumDist),
        Vec3(-fw, fh, -frustumDist)
    ).map { project(camPos + rotateEulerXYZ(it, cam.rotX, cam.rotY, cam.rotZ)) }
    val apex = project(camPos)
    if (apex.visible) {
        for (i in 0..3) {
            val c1 = fCorners[i]
            val c2 = fCorners[(i + 1) % 4]
            if (c1.visible) drawLine(cEdge.copy(alpha = 0.75f), Offset(apex.x, apex.y), Offset(c1.x, c1.y), 2f)
            if (c1.visible && c2.visible) drawLine(cEdge, Offset(c1.x, c1.y), Offset(c2.x, c2.y), 2.2f)
        }
        // Верхний треугольник ориентации камеры
        val upBaseL = project(camPos + rotateEulerXYZ(Vec3(-16f, fh * 0.45f, -frustumDist * 0.45f), cam.rotX, cam.rotY, cam.rotZ))
        val upBaseR = project(camPos + rotateEulerXYZ(Vec3(16f, fh * 0.45f, -frustumDist * 0.45f), cam.rotX, cam.rotY, cam.rotZ))
        val upTip = project(camPos + rotateEulerXYZ(Vec3(0f, fh * 0.7f, -frustumDist * 0.45f), cam.rotX, cam.rotY, cam.rotZ))
        if (upBaseL.visible && upBaseR.visible && upTip.visible) {
            drawPath(
                Path().apply {
                    moveTo(upBaseL.x, upBaseL.y)
                    lineTo(upBaseR.x, upBaseR.y)
                    lineTo(upTip.x, upTip.y)
                    close()
                },
                color = cEdge
            )
        }

        val camLabelPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#FFD54F")
            textSize = 26f
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            isFakeBoldText = true
        }
        drawContext.canvas.nativeCanvas.drawText(
            LanguageManager.get("scene_editor_camera"),
            apex.x,
            apex.y - 36f,
            camLabelPaint
        )
    }

    if (isCamSel) draw3dGizmo(camPos, activeTool, activeAxis, project)
}

private fun DrawScope.draw3dGizmo(
    origin: Vec3,
    tool: EditorTool,
    axis: EditorAxis,
    project: (Vec3) -> ProjectedPt
) {
    val len = 180f
    val p0 = project(origin)
    if (!p0.visible) return

    fun drawGizmoLine(dir: Vec3, color: Color, active: Boolean) {
        val p1 = project(origin + dir * len)
        if (!p1.visible) return
        val stroke = if (active) 5.5f else 3.2f
        val c = if (active) color else color.copy(alpha = 0.5f)
        drawLine(c, Offset(p0.x, p0.y), Offset(p1.x, p1.y), stroke, StrokeCap.Round)
        when (tool) {
            EditorTool.SCALE -> drawRect(c, Offset(p1.x - 7f, p1.y - 7f), Size(14f, 14f))
            else -> drawCircle(c, if (active) 8f else 5.5f, Offset(p1.x, p1.y))
        }
    }

    drawGizmoLine(Vec3(1f, 0f, 0f), Color(0xFFEF5350), axis == EditorAxis.X || axis == EditorAxis.ALL)
    drawGizmoLine(Vec3(0f, 1f, 0f), Color(0xFF66BB6A), axis == EditorAxis.Y || axis == EditorAxis.ALL)
    drawGizmoLine(Vec3(0f, 0f, 1f), Color(0xFF42A5F5), axis == EditorAxis.Z || axis == EditorAxis.ALL)
}

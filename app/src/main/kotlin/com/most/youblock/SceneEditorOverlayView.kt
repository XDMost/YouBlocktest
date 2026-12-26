package com.most.youblock

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.most.youblock.game.EditorAxisMode
import com.most.youblock.game.EditorToolMode
import com.most.youblock.game.EditorTransformSnapshot
import com.most.youblock.game.SceneCameraData
import com.most.youblock.game.SceneEditorBridge
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Нативная панель управления поверх настоящего libGDX-вьюпорта в режиме редактора сцены.
 * Пропускает все касания по центру экрана напрямую в YouBlockGame.
 */
class SceneEditorOverlayView(
    context: Context,
    private val onSave: () -> Unit,
    private val onBack: () -> Unit
) : FrameLayout(context) {

    private val handler = Handler(Looper.getMainLooper())
    private val dp = resources.displayMetrics.density
    private fun d(v: Int): Int = (v * dp).roundToInt()

    private val panelBg = Color.parseColor("#E62B2E31")
    private val cardBg = Color.parseColor("#FF383C40")
    private val borderColor = Color.parseColor("#FF4A4F56")
    private val textPrimary = Color.parseColor("#FFE4E6DE")
    private val textSecondary = Color.parseColor("#FF9EA39E")
    private val moveColor = Color.parseColor("#FF4CAF50")
    private val rotateColor = Color.parseColor("#FFFF9800")
    private val scaleColor = Color.parseColor("#FF42A5F5")
    private val cameraColor = Color.parseColor("#FFFFD54F")
    private val axisXColor = Color.parseColor("#FFEF5350")
    private val axisYColor = Color.parseColor("#FF66BB6A")
    private val axisZColor = Color.parseColor("#FF42A5F5")

    private val isEn: Boolean get() = SceneEditorBridge.isEn

    private val titleView: TextView
    private val subtitleView: TextView
    private val orbitToggle: TextView
    private val modeBadge: TextView
    private val chipRow: LinearLayout
    private val hintText: TextView
    private val controlsContainer: LinearLayout
    private val toolRow: LinearLayout
    private val axisRow: LinearLayout
    private val sliderContainer: LinearLayout

    private var suppressSliderCallback = false
    private var lastRenderedSignature = ""

    private val refreshRunnable = object : Runnable {
        override fun run() {
            refreshUi(forceSliders = false)
        }
    }

    init {
        isClickable = false
        isFocusable = false

        // ---------- Верхняя панель ----------
        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(panelBg)
            setPadding(d(10), d(8), d(10), d(8))
            isClickable = true
        }

        val backBtn = makeButton("←", textPrimary, cardBg, borderColor, minWidthDp = 48) {
            onBack()
        }.apply {
            contentDescription = if (isEn) "Back" else "Назад"
            textSize = 18f
        }
        topBar.addView(backBtn, LinearLayout.LayoutParams(d(48), d(48)))

        val titleBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(10), 0, d(8), 0)
        }
        titleView = TextView(context).apply {
            text = if (isEn) "Scene Editor" else "Редактор сцены"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        subtitleView = TextView(context).apply {
            text = ""
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleBox.addView(titleView)
        titleBox.addView(subtitleView)
        topBar.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val resetBtn = makeButton("⌖", textPrimary, cardBg, borderColor, minWidthDp = 48) {
            SceneEditorBridge.enqueue(SceneEditorBridge.Command.ResetView)
        }.apply {
            contentDescription = if (isEn) "Reset view" else "Сбросить вид"
            textSize = 18f
        }
        topBar.addView(resetBtn, LinearLayout.LayoutParams(d(48), d(48)).apply { rightMargin = d(6) })

        orbitToggle = makeButton(
            if (isEn) "Edit" else "Правка",
            textPrimary,
            cardBg,
            borderColor,
            minWidthDp = 64
        ) {
            SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetOrbitMode(!SceneEditorBridge.orbitMode))
        }.apply {
            setPadding(d(10), 0, d(10), 0)
        }
        topBar.addView(orbitToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply { rightMargin = d(6) })

        val saveBtn = makeButton(
            if (isEn) "Save" else "Сохр.",
            textPrimary,
            Color.argb(65, 76, 175, 80),
            moveColor,
            minWidthDp = 68
        ) {
            onSave()
        }.apply {
            setPadding(d(12), 0, d(12), 0)
        }
        topBar.addView(saveBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)))

        addView(
            topBar,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP)
        )

        // Плашка активного режима в левом верхнем углу вьюпорта
        modeBadge = TextView(context).apply {
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(d(10), d(5), d(10), d(5))
            background = roundBg(Color.parseColor("#B81D1F22"), Color.argb(140, 74, 79, 86), 8f)
        }
        addView(
            modeBadge,
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply {
                topMargin = d(72)
                leftMargin = d(12)
            }
        )

        // ---------- Нижняя панель ----------
        val bottomPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(panelBg)
            setPadding(0, d(8), 0, d(10))
            isClickable = true
        }

        val chipScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(d(12), 0, d(12), 0)
            clipToPadding = false
        }
        chipRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipScroll.addView(chipRow)
        bottomPanel.addView(chipScroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        hintText = TextView(context).apply {
            text = if (isEn) "Tap an object or camera to select" else "Нажмите на объект или камеру, чтобы выбрать"
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(d(12), d(12), d(12), d(8))
        }
        bottomPanel.addView(hintText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        controlsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(12), d(6), d(12), 0)
        }

        toolRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        controlsContainer.addView(toolRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        axisRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        controlsContainer.addView(
            axisRow,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = d(6)
            }
        )

        sliderContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        controlsContainer.addView(
            sliderContainer,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = d(6)
            }
        )

        bottomPanel.addView(controlsContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        addView(
            bottomPanel,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )

        // Слушаем обновления из libGDX-потока
        SceneEditorBridge.onStateChanged = {
            handler.removeCallbacks(refreshRunnable)
            handler.post(refreshRunnable)
        }
        refreshUi(forceSliders = true)
    }

    fun dispose() {
        handler.removeCallbacks(refreshRunnable)
        SceneEditorBridge.onStateChanged = null
    }

    private fun roundBg(fill: Int, stroke: Int, radiusDp: Float, strokeDp: Float = 1f): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radiusDp * dp
            setStroke((strokeDp * dp).roundToInt().coerceAtLeast(1), stroke)
        }

    private fun makeButton(
        label: String,
        textColor: Int,
        fill: Int,
        stroke: Int,
        minWidthDp: Int = 48,
        onClick: () -> Unit
    ): TextView = TextView(context).apply {
        text = label
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        gravity = Gravity.CENTER
        minWidth = d(minWidthDp)
        minHeight = d(48)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        background = roundBg(fill, stroke, 10f)
        setOnClickListener { onClick() }
    }

    private fun activeToolColor(tool: EditorToolMode): Int = when (tool) {
        EditorToolMode.MOVE -> moveColor
        EditorToolMode.ROTATE -> rotateColor
        EditorToolMode.SCALE -> scaleColor
    }

    private fun refreshUi(forceSliders: Boolean) {
        val is3d = SceneEditorBridge.is3d
        val selId = SceneEditorBridge.selectedId
        val tool = SceneEditorBridge.tool
        val axis = SceneEditorBridge.axis
        val orbit = SceneEditorBridge.orbitMode
        val items = SceneEditorBridge.objectItems
        val tColor = activeToolColor(tool)

        subtitleView.text = "${SceneEditorBridge.sceneName} · ${if (is3d) "3D" else "2D"}"

        // Кнопка режима Орбита / Правка
        orbitToggle.text = if (orbit) {
            if (is3d) (if (isEn) "Orbit" else "Орбита") else (if (isEn) "Pan" else "Сдвиг")
        } else {
            if (isEn) "Edit" else "Правка"
        }
        orbitToggle.setTextColor(if (orbit) cameraColor else textPrimary)
        orbitToggle.background = roundBg(
            if (orbit) Color.argb(56, 255, 213, 79) else cardBg,
            if (orbit) cameraColor else borderColor,
            10f
        )

        // Плашка состояния
        val badgeLabel = if (selId == null) {
            if (is3d) (if (isEn) "Orbit" else "Орбита") else (if (isEn) "Pan" else "Сдвиг")
        } else {
            val name = if (selId == SceneEditorBridge.CAMERA_ID) {
                if (isEn) "Camera" else "Камера"
            } else {
                items.firstOrNull { it.first == selId }?.second ?: "—"
            }
            val toolName = when (tool) {
                EditorToolMode.MOVE -> if (isEn) "Move" else "Перенос"
                EditorToolMode.ROTATE -> if (isEn) "Rotate" else "Поворот"
                EditorToolMode.SCALE -> if (selId == SceneEditorBridge.CAMERA_ID) {
                    if (is3d) "FOV" else (if (isEn) "Zoom" else "Зум")
                } else {
                    if (isEn) "Scale" else "Размер"
                }
            }
            "$name · $toolName"
        }
        modeBadge.text = badgeLabel
        modeBadge.setTextColor(
            when (selId) {
                SceneEditorBridge.CAMERA_ID -> cameraColor
                null -> textSecondary
                else -> textPrimary
            }
        )

        // Перестраиваем чипы и ряды кнопок только при изменении структуры/выделения
        val sig = "$is3d|$selId|$tool|$axis|${items.joinToString(",") { "${it.first}:${it.second}" }}"
        val structureChanged = sig != lastRenderedSignature
        if (structureChanged) {
            lastRenderedSignature = sig

            // Чипы: Камера + все реальные объекты
            chipRow.removeAllViews()
            val camSel = selId == SceneEditorBridge.CAMERA_ID
            val camChip = makeButton(
                if (isEn) "● Camera" else "● Камера",
                if (camSel) cameraColor else textPrimary,
                if (camSel) Color.argb(62, 255, 213, 79) else cardBg,
                if (camSel) cameraColor else borderColor,
                minWidthDp = 84
            ) {
                val target = if (camSel) null else SceneEditorBridge.CAMERA_ID
                SceneEditorBridge.enqueue(SceneEditorBridge.Command.Select(target))
            }.apply { setPadding(d(12), 0, d(12), 0) }
            chipRow.addView(camChip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply { rightMargin = d(8) })

            for ((id, name) in items) {
                val isSel = selId == id
                val chip = makeButton(
                    name,
                    if (isSel) textPrimary else textSecondary,
                    if (isSel) Color.argb(58, Color.red(tColor), Color.green(tColor), Color.blue(tColor)) else cardBg,
                    if (isSel) tColor else borderColor,
                    minWidthDp = 72
                ) {
                    val target = if (isSel) null else id
                    SceneEditorBridge.enqueue(SceneEditorBridge.Command.Select(target))
                }.apply { setPadding(d(12), 0, d(12), 0) }
                chipRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply { rightMargin = d(8) })
            }

            if (selId == null) {
                hintText.visibility = View.VISIBLE
                controlsContainer.visibility = View.GONE
            } else {
                hintText.visibility = View.GONE
                controlsContainer.visibility = View.VISIBLE

                // Инструменты
                toolRow.removeAllViews()
                val scaleLabel = if (selId == SceneEditorBridge.CAMERA_ID) {
                    if (is3d) "FOV" else (if (isEn) "Zoom" else "Зум")
                } else {
                    if (isEn) "Scale" else "Размер"
                }
                val tools = listOf(
                    Triple(EditorToolMode.MOVE, if (isEn) "Move" else "Перенос", moveColor),
                    Triple(EditorToolMode.ROTATE, if (isEn) "Rotate" else "Поворот", rotateColor),
                    Triple(EditorToolMode.SCALE, scaleLabel, scaleColor)
                )
                tools.forEachIndexed { idx, (mode, label, accent) ->
                    val isSel = tool == mode
                    val btn = makeButton(
                        label,
                        if (isSel) textPrimary else textSecondary,
                        if (isSel) Color.argb(64, Color.red(accent), Color.green(accent), Color.blue(accent)) else cardBg,
                        if (isSel) accent else borderColor
                    ) {
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetTool(mode))
                    }
                    toolRow.addView(btn, LinearLayout.LayoutParams(0, d(48), 1f).apply {
                        if (idx < tools.lastIndex) rightMargin = d(6)
                    })
                }

                // Оси
                axisRow.removeAllViews()
                val axes = if (is3d) {
                    listOf(
                        Triple(EditorAxisMode.ALL, "XYZ", textPrimary),
                        Triple(EditorAxisMode.X, "X", axisXColor),
                        Triple(EditorAxisMode.Y, "Y", axisYColor),
                        Triple(EditorAxisMode.Z, "Z", axisZColor)
                    )
                } else {
                    listOf(
                        Triple(EditorAxisMode.ALL, "XY", textPrimary),
                        Triple(EditorAxisMode.X, "X", axisXColor),
                        Triple(EditorAxisMode.Y, "Y", axisYColor)
                    )
                }
                axes.forEachIndexed { idx, (ax, label, accent) ->
                    val isSel = axis == ax
                    val btn = makeButton(
                        label,
                        if (isSel) accent else textSecondary,
                        if (isSel) Color.argb(56, Color.red(accent), Color.green(accent), Color.blue(accent)) else cardBg,
                        if (isSel) accent else borderColor
                    ) {
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetAxis(ax))
                    }
                    axisRow.addView(btn, LinearLayout.LayoutParams(0, d(48), 1f).apply {
                        if (idx < axes.lastIndex) rightMargin = d(6)
                    })
                }
            }
        }

        // Обновляем слайдеры
        if (selId != null) {
            if (structureChanged || forceSliders) {
                rebuildSliders(selId, tool, is3d)
            } else {
                updateSliderValues(selId, tool, is3d)
            }
        }
    }

    private data class SliderSpec(
        val key: String,
        val label: String,
        val value: Float,
        val min: Float,
        val max: Float,
        val accent: Int,
        val decimals: Boolean,
        val onChange: (Float) -> Unit
    )

    private fun currentSpecs(selId: String, tool: EditorToolMode, is3d: Boolean): List<SliderSpec> {
        return if (selId == SceneEditorBridge.CAMERA_ID) {
            val c: SceneCameraData = SceneEditorBridge.cameraSnapshot
            when (tool) {
                EditorToolMode.MOVE -> buildList {
                    add(SliderSpec("cx", "X", c.x, -2500f, 2500f, axisXColor, false) {
                        val cur = SceneEditorBridge.cameraSnapshot
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(x = it, isCustom = true)))
                    })
                    add(SliderSpec("cy", "Y", c.y, -2500f, 2500f, axisYColor, false) {
                        val cur = SceneEditorBridge.cameraSnapshot
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(y = it, isCustom = true)))
                    })
                    if (is3d) {
                        add(SliderSpec("cz", "Z", c.z, -3000f, 3000f, axisZColor, false) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(z = it, isCustom = true)))
                        })
                    }
                }
                EditorToolMode.ROTATE -> if (is3d) {
                    listOf(
                        SliderSpec("crx", "Pitch", c.rotX, -85f, 85f, axisXColor, false) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(rotX = it, isCustom = true)))
                        },
                        SliderSpec("cry", "Yaw", c.rotY, -180f, 180f, axisYColor, false) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(rotY = it, isCustom = true)))
                        }
                    )
                } else {
                    listOf(
                        SliderSpec("crz", if (isEn) "Angle" else "Угол", c.rotZ, -180f, 180f, rotateColor, false) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(rotZ = it, isCustom = true)))
                        }
                    )
                }
                EditorToolMode.SCALE -> if (is3d) {
                    listOf(
                        SliderSpec("fov", "FOV", c.fov, 15f, 120f, cameraColor, false) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(fov = it, isCustom = true)))
                        }
                    )
                } else {
                    listOf(
                        SliderSpec("zoom", if (isEn) "Zoom" else "Зум", c.zoom, 0.2f, 4f, cameraColor, true) {
                            val cur = SceneEditorBridge.cameraSnapshot
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateCamera(cur.copy(zoom = it, isCustom = true)))
                        }
                    )
                }
            }
        } else {
            val t: EditorTransformSnapshot = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
            when (tool) {
                EditorToolMode.MOVE -> buildList {
                    add(SliderSpec("ox", "X", t.x, -2000f, 2000f, axisXColor, false) {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(x = it)))
                    })
                    add(SliderSpec("oy", "Y", t.y, -2000f, 2000f, axisYColor, false) {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(y = it)))
                    })
                    if (is3d) {
                        add(SliderSpec("oz", "Z", t.z, -2000f, 2000f, axisZColor, false) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(z = it)))
                        })
                    }
                }
                EditorToolMode.ROTATE -> if (is3d) {
                    listOf(
                        SliderSpec("orx", "RX", t.rotX, -180f, 180f, axisXColor, false) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(rotX = it)))
                        },
                        SliderSpec("ory", "RY", t.rotY, -180f, 180f, axisYColor, false) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(rotY = it)))
                        },
                        SliderSpec("orz", "RZ", t.rotZ, -180f, 180f, axisZColor, false) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(rotZ = it)))
                        }
                    )
                } else {
                    listOf(
                        SliderSpec("or2", if (isEn) "Angle" else "Угол", t.rotation2d, -180f, 180f, rotateColor, false) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(rotation2d = it)))
                        }
                    )
                }
                EditorToolMode.SCALE -> buildList {
                    add(SliderSpec("osx", "SX", t.scaleX, 0.1f, 5f, axisXColor, true) {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleX = it)))
                    })
                    add(SliderSpec("osy", "SY", t.scaleY, 0.1f, 5f, axisYColor, true) {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleY = it)))
                    })
                    if (is3d) {
                        add(SliderSpec("osz", "SZ", t.scaleZ, 0.1f, 5f, axisZColor, true) {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleZ = it)))
                        })
                    }
                }
            }
        }
    }

    private fun rebuildSliders(selId: String, tool: EditorToolMode, is3d: Boolean) {
        sliderContainer.removeAllViews()
        val specs = currentSpecs(selId, tool, is3d)
        for (spec in specs) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                tag = spec.key
            }
            val label = TextView(context).apply {
                text = spec.label
                setTextColor(spec.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            row.addView(label, LinearLayout.LayoutParams(d(42), ViewGroup.LayoutParams.WRAP_CONTENT))

            val valText = TextView(context).apply {
                text = formatVal(spec.value, spec.decimals)
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.END
                tag = "val"
            }

            val seek = SeekBar(context).apply {
                max = 1000
                progress = valueToProgress(spec.value, spec.min, spec.max)
                tag = "seek"
                progressDrawable?.setTint(spec.accent)
                thumb?.setTint(spec.accent)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        if (!fromUser || suppressSliderCallback) return
                        val v = spec.min + (spec.max - spec.min) * (progress / 1000f)
                        valText.text = formatVal(v, spec.decimals)
                        spec.onChange(v)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            row.addView(seek, LinearLayout.LayoutParams(0, d(30), 1f))
            row.addView(valText, LinearLayout.LayoutParams(d(48), ViewGroup.LayoutParams.WRAP_CONTENT))

            sliderContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun updateSliderValues(selId: String, tool: EditorToolMode, is3d: Boolean) {
        val specs = currentSpecs(selId, tool, is3d)
        if (sliderContainer.childCount != specs.size) {
            rebuildSliders(selId, tool, is3d)
            return
        }
        suppressSliderCallback = true
        for (i in specs.indices) {
            val spec = specs[i]
            val row = sliderContainer.getChildAt(i) as? LinearLayout ?: continue
            val seek = row.findViewWithTag<SeekBar>("seek")
            val valText = row.findViewWithTag<TextView>("val")
            if (seek != null && !seek.isPressed) {
                seek.progress = valueToProgress(spec.value, spec.min, spec.max)
            }
            valText?.text = formatVal(spec.value, spec.decimals)
        }
        suppressSliderCallback = false
    }

    private fun valueToProgress(value: Float, min: Float, max: Float): Int {
        val t = ((value - min) / (max - min).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        return (t * 1000f).roundToInt()
    }

    private fun formatVal(value: Float, decimals: Boolean): String =
        if (decimals) String.format(Locale.US, "%.2f", value) else value.roundToInt().toString()
}

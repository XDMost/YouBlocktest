package com.most.youblock

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import com.most.youblock.game.EditorAxisMode
import com.most.youblock.game.EditorToolMode
import com.most.youblock.game.EditorTransformSnapshot
import com.most.youblock.game.GameMenuBridge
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
    private val onBack: () -> Unit,
    private val onSimulationChanged: (Boolean) -> Unit = {}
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
    private val resetBtn: TextView
    private val orbitToggle: TextView
    private val saveBtn: TextView
    private val camPreviewToggle: TextView
    private val simToggle: TextView
    private val hitboxToggle: TextView
    private val uiModeToggle: TextView
    private val modeBadge: TextView
    private val bottomPanel: LinearLayout
    private val chipRow: LinearLayout
    private val hintText: TextView
    private val controlsContainer: LinearLayout
    private val toolRow: LinearLayout
    private val axisRow: LinearLayout
    private val sliderContainer: LinearLayout

    private var suppressSliderCallback = false
    private var lastRenderedSignature = ""
    private var lastNotifiedSimulating = false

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

        resetBtn = makeButton("⌖", textPrimary, cardBg, borderColor, minWidthDp = 48) {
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

        saveBtn = makeButton(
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

        // Плашка активного режима и кнопки управления (тест, вид камеры, хитбоксы) в левом верхнем углу вьюпорта
        val overlayScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(d(12), 0, d(12), 0)
        }
        val overlayBadges = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        modeBadge = TextView(context).apply {
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setPadding(d(10), d(6), d(10), d(6))
            background = roundBg(Color.parseColor("#B81D1F22"), Color.argb(140, 74, 79, 86), 8f)
        }
        overlayBadges.addView(modeBadge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            rightMargin = d(8)
        })
        simToggle = makeButton(
            if (isEn) "▶ Play" else "▶ Тест",
            Color.parseColor("#FFA5D6A7"),
            Color.argb(175, 29, 46, 31),
            moveColor,
            minWidthDp = 78
        ) {
            SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetSimulating(!SceneEditorBridge.simulating))
        }.apply {
            textSize = 11f
            setPadding(d(10), 0, d(10), 0)
            contentDescription = if (isEn) "Run test simulation in editor" else "Запустить тестовую симуляцию в редакторе"
        }
        overlayBadges.addView(simToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply {
            rightMargin = d(8)
        })
        camPreviewToggle = makeButton(
            if (isEn) "Cam view" else "Вид кам.",
            textPrimary,
            Color.parseColor("#B81D1F22"),
            borderColor,
            minWidthDp = 76
        ) {
            SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetCameraPreview(!SceneEditorBridge.cameraPreview))
        }.apply {
            textSize = 11f
            setPadding(d(10), 0, d(10), 0)
            contentDescription = if (isEn) "Preview from scene camera" else "Предпросмотр из камеры сцены"
        }
        overlayBadges.addView(camPreviewToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply {
            rightMargin = d(8)
        })
        hitboxToggle = makeButton(
            if (isEn) "Hitboxes" else "Хитбоксы",
            textPrimary,
            Color.parseColor("#B81D1F22"),
            borderColor,
            minWidthDp = 82
        ) {
            GameMenuBridge.showHitboxes = !GameMenuBridge.showHitboxes
            refreshUi(forceSliders = false)
        }.apply {
            textSize = 11f
            setPadding(d(10), 0, d(10), 0)
            contentDescription = if (isEn) "Toggle hitbox visualization" else "Показать или скрыть хитбоксы"
        }
        overlayBadges.addView(hitboxToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply {
            rightMargin = d(8)
        })
        uiModeToggle = makeButton(
            if (isEn) "UI" else "UI",
            textPrimary,
            Color.parseColor("#B81D1F22"),
            borderColor,
            minWidthDp = 56
        ) {
            SceneEditorBridge.enqueue(SceneEditorBridge.Command.SetUiEditMode(!SceneEditorBridge.uiEditMode))
        }.apply {
            textSize = 11f
            setPadding(d(12), 0, d(12), 0)
            contentDescription = if (isEn) "Edit screen UI elements" else "Редактировать UI элементы на экране"
        }
        overlayBadges.addView(uiModeToggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)))
        overlayScroll.addView(overlayBadges)
        addView(
            overlayScroll,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply {
                topMargin = d(72)
            }
        )

        // ---------- Нижняя панель ----------
        bottomPanel = LinearLayout(context).apply {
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
        val simulating = SceneEditorBridge.simulating
        if (simulating != lastNotifiedSimulating) {
            lastNotifiedSimulating = simulating
            onSimulationChanged(simulating)
        }
        val showHitboxes = GameMenuBridge.showHitboxes
        val items = SceneEditorBridge.objectItems
        val tColor = activeToolColor(tool)

        subtitleView.text = if (simulating) {
            "${SceneEditorBridge.sceneName} · ${if (isEn) "Simulation" else "Симуляция"}"
        } else {
            "${SceneEditorBridge.sceneName} · ${if (is3d) "3D" else "2D"}"
        }

        val uiMode = SceneEditorBridge.uiEditMode
        val selUiId = SceneEditorBridge.selectedUiId
        val uiItems = SceneEditorBridge.uiElements

        // Скрываем инструменты редактирования на время живой симуляции
        resetBtn.visibility = if (simulating || uiMode) View.GONE else View.VISIBLE
        orbitToggle.visibility = if (simulating || uiMode) View.GONE else View.VISIBLE
        saveBtn.visibility = if (simulating) View.GONE else View.VISIBLE
        camPreviewToggle.visibility = if (simulating || uiMode) View.GONE else View.VISIBLE
        uiModeToggle.visibility = if (simulating) View.GONE else View.VISIBLE
        bottomPanel.visibility = if (simulating) View.GONE else View.VISIBLE

        // Кнопка тестовой симуляции
        simToggle.text = if (simulating) {
            if (isEn) "■ Stop" else "■ Стоп"
        } else {
            if (isEn) "▶ Play" else "▶ Тест"
        }
        simToggle.setTextColor(if (simulating) Color.parseColor("#FFEF9A9A") else Color.parseColor("#FFA5D6A7"))
        simToggle.background = roundBg(
            if (simulating) Color.argb(190, 92, 26, 26) else Color.argb(175, 29, 46, 31),
            if (simulating) axisXColor else moveColor,
            10f
        )

        // Кнопка отображения хитбоксов (синий — статичные, красный — динамичные)
        hitboxToggle.text = if (isEn) "Hitboxes" else "Хитбоксы"
        hitboxToggle.setTextColor(if (showHitboxes) Color.parseColor("#FF90CAF9") else textPrimary)
        hitboxToggle.background = roundBg(
            if (showHitboxes) Color.argb(145, 24, 62, 108) else Color.parseColor("#B81D1F22"),
            if (showHitboxes) scaleColor else borderColor,
            10f
        )

        val uiAccent = Color.parseColor("#FF7C6DF7")
        uiModeToggle.text = if (uiMode) {
            if (isEn) "3D/2D" else "Сцена"
        } else {
            if (isEn) "UI" else "UI"
        }
        uiModeToggle.setTextColor(if (uiMode) Color.parseColor("#FFD2CCFF") else textPrimary)
        uiModeToggle.background = roundBg(
            if (uiMode) Color.argb(145, 65, 52, 155) else Color.parseColor("#B81D1F22"),
            if (uiMode) uiAccent else borderColor,
            10f
        )

        if (simulating) {
            modeBadge.text = if (isEn) "LIVE TEST" else "ТЕСТ"
            modeBadge.setTextColor(Color.parseColor("#FFA5D6A7"))
            return
        }

        if (uiMode) {
            val selUi = selUiId?.let { id -> uiItems.firstOrNull { it.id == id } }
            modeBadge.text = if (selUi != null) {
                "UI · ${selUi.name.ifBlank { selUi.kind }}"
            } else {
                if (isEn) "UI MODE" else "РЕЖИМ UI"
            }
            modeBadge.setTextColor(Color.parseColor("#FFD2CCFF"))
            subtitleView.text = "${SceneEditorBridge.sceneName} · UI"

            val uiSig = "UI|$selUiId|${uiItems.joinToString(",") { "${it.id}:${it.kind}:${it.name}" }}"
            val uiStructChanged = uiSig != lastRenderedSignature
            if (uiStructChanged) {
                lastRenderedSignature = uiSig
                chipRow.removeAllViews()
                for (el in uiItems) {
                    val isSel = el.id == selUiId
                    val icon = when (el.kind) {
                        "joystick" -> "◎"
                        "textfield" -> "▭"
                        "variable" -> "∑"
                        "video" -> "▶"
                        else -> "T"
                    }
                    val title = "$icon ${el.name.ifBlank { el.kind }}"
                    val chip = makeButton(
                        title,
                        if (isSel) Color.WHITE else textSecondary,
                        if (isSel) Color.argb(120, 109, 93, 246) else cardBg,
                        if (isSel) uiAccent else borderColor,
                        minWidthDp = 76
                    ) {
                        val target = if (isSel) null else el.id
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.SelectUi(target))
                    }.apply { setPadding(d(12), 0, d(12), 0) }
                    chipRow.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)).apply { rightMargin = d(8) })
                }

                toolRow.visibility = View.GONE
                axisRow.visibility = View.GONE
                if (selUi == null) {
                    hintText.text = if (uiItems.isEmpty()) {
                        if (isEn) "Add joystick, textfield, text, variable or video blocks in scripts first"
                        else "Сначала добавьте в скрипты блоки джойстика, поля ввода, текста, переменной или видео"
                    } else {
                        if (isEn) "Tap a UI element to select and drag it on screen"
                        else "Нажмите на UI-элемент, чтобы выбрать и перетаскивать его по экрану"
                    }
                    hintText.visibility = View.VISIBLE
                    controlsContainer.visibility = View.GONE
                } else {
                    hintText.visibility = View.GONE
                    controlsContainer.visibility = View.VISIBLE
                }
            }
            if (selUi != null) {
                val specs = currentUiSpecs(selUi.id)
                if (uiStructChanged || forceSliders) {
                    rebuildSlidersFromSpecs(specs)
                } else {
                    updateSliderValuesFromSpecs(specs)
                }
            }
            return
        }

        // Возвращаем видимость tool/axis при выходе из UI-режима
        toolRow.visibility = View.VISIBLE
        axisRow.visibility = View.VISIBLE
        hintText.text = if (isEn) {
            "Tap an object to select and drag it · Drag empty space to orbit"
        } else {
            "Нажмите на объект для выбора и перетаскивания · Тяните пустое место для обзора"
        }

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

        val camPreview = SceneEditorBridge.cameraPreview
        camPreviewToggle.text = if (camPreview) {
            if (isEn) "Exit cam" else "Из кам."
        } else {
            if (isEn) "Cam view" else "Вид кам."
        }
        camPreviewToggle.setTextColor(if (camPreview) cameraColor else textPrimary)
        camPreviewToggle.background = roundBg(
            if (camPreview) Color.argb(90, 255, 213, 79) else Color.parseColor("#B81D1F22"),
            if (camPreview) cameraColor else borderColor,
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
                        if (idx < axes.lastIndex || (is3d && selId == SceneEditorBridge.CAMERA_ID)) rightMargin = d(6)
                    })
                }
                if (is3d && selId == SceneEditorBridge.CAMERA_ID) {
                    val aimBtn = makeButton(
                        if (isEn) "Aim" else "На цель",
                        cameraColor,
                        Color.argb(56, 255, 213, 79),
                        cameraColor,
                        minWidthDp = 72
                    ) {
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.AimCameraAtCenter)
                    }.apply {
                        setPadding(d(10), 0, d(10), 0)
                        contentDescription = if (isEn) "Aim camera at scene" else "Направить камеру на сцену"
                    }
                    axisRow.addView(aimBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, d(48)))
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
        val suffix: String = "",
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
                    val avgPct = (if (is3d) {
                        (t.scaleX + t.scaleY + t.scaleZ) / 3f
                    } else {
                        (t.scaleX + t.scaleY) / 2f
                    }) * 100f
                    add(SliderSpec("os_all", if (isEn) "All" else "Все", avgPct, 5f, 1000f, scaleColor, false, "%") { newPct ->
                        val newVal = newPct / 100f
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        val curAvg = if (is3d) {
                            (cur.scaleX + cur.scaleY + cur.scaleZ) / 3f
                        } else {
                            (cur.scaleX + cur.scaleY) / 2f
                        }
                        val next = if (curAvg > 0.001f) {
                            val ratio = newVal / curAvg
                            cur.copy(
                                scaleX = (cur.scaleX * ratio).coerceAtLeast(0.01f),
                                scaleY = (cur.scaleY * ratio).coerceAtLeast(0.01f),
                                scaleZ = if (is3d) (cur.scaleZ * ratio).coerceAtLeast(0.01f) else cur.scaleZ
                            )
                        } else {
                            cur.copy(
                                scaleX = newVal.coerceAtLeast(0.01f),
                                scaleY = newVal.coerceAtLeast(0.01f),
                                scaleZ = if (is3d) newVal.coerceAtLeast(0.01f) else cur.scaleZ
                            )
                        }
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, next))
                    })
                    add(SliderSpec("osx", "SX", t.scaleX * 100f, 5f, 1000f, axisXColor, false, "%") {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleX = (it / 100f).coerceAtLeast(0.01f))))
                    })
                    add(SliderSpec("osy", "SY", t.scaleY * 100f, 5f, 1000f, axisYColor, false, "%") {
                        val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleY = (it / 100f).coerceAtLeast(0.01f))))
                    })
                    if (is3d) {
                        add(SliderSpec("osz", "SZ", t.scaleZ * 100f, 5f, 1000f, axisZColor, false, "%") {
                            val cur = SceneEditorBridge.transformSnapshots[selId] ?: EditorTransformSnapshot()
                            SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateObject(selId, cur.copy(scaleZ = (it / 100f).coerceAtLeast(0.01f))))
                        })
                    }
                }
            }
        }
    }

    private fun currentUiSpecs(uiId: String): List<SliderSpec> {
        val el = SceneEditorBridge.uiSnapshots[uiId] ?: return emptyList()
        return buildList {
            add(SliderSpec("ux", "X", el.x, -800f, 800f, axisXColor, false) {
                val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, it, cur.y, cur.w, cur.h, cur.size))
            })
            add(SliderSpec("uy", "Y", el.y, -600f, 600f, axisYColor, false) {
                val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, cur.x, it, cur.w, cur.h, cur.size))
            })
            when (el.kind) {
                "joystick" -> add(SliderSpec("usize", if (isEn) "Size" else "Разм.", el.size, 50f, 360f, scaleColor, false) {
                    val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                    SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, cur.x, cur.y, it, it, it))
                })
                "textfield", "video" -> {
                    add(SliderSpec("uw", if (isEn) "W" else "Шир.", el.w, 60f, 1000f, scaleColor, false) {
                        val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, cur.x, cur.y, it, cur.h, cur.size))
                    })
                    add(SliderSpec("uh", if (isEn) "H" else "Выс.", el.h, 32f, 600f, rotateColor, false) {
                        val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                        SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, cur.x, cur.y, cur.w, it, cur.size))
                    })
                }
                else -> add(SliderSpec("ufont", if (isEn) "Size" else "Разм.", el.size, 10f, 96f, scaleColor, false) {
                    val cur = SceneEditorBridge.uiSnapshots[uiId] ?: return@SliderSpec
                    SceneEditorBridge.enqueue(SceneEditorBridge.Command.UpdateUiElement(uiId, cur.x, cur.y, cur.w, cur.h, it))
                })
            }
        }
    }

    private fun rebuildSliders(selId: String, tool: EditorToolMode, is3d: Boolean) {
        rebuildSlidersFromSpecs(currentSpecs(selId, tool, is3d))
    }

    private fun rebuildSlidersFromSpecs(specs: List<SliderSpec>) {
        sliderContainer.removeAllViews()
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
            row.addView(label, LinearLayout.LayoutParams(d(46), ViewGroup.LayoutParams.WRAP_CONTENT))

            val valText = TextView(context).apply {
                text = formatVal(spec.value, spec.decimals, spec.suffix)
                setTextColor(textPrimary)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                gravity = Gravity.CENTER
                minHeight = d(36)
                setPadding(d(6), d(4), d(6), d(4))
                background = roundBg(cardBg, borderColor, 8f)
                isClickable = true
                isFocusable = true
                tag = "val"
                setOnClickListener {
                    val curVal = (tag as? Float) ?: spec.value
                    showNumericInputDialog(spec.label + spec.suffix.let { if (it.isNotEmpty()) " ($it)" else "" }, curVal, spec.decimals) { entered ->
                        val safe = when (spec.key) {
                            "fov" -> entered.coerceIn(1f, 179f)
                            "zoom" -> entered.coerceAtLeast(0.01f)
                            else -> entered
                        }
                        if (safe.isFinite()) {
                            spec.onChange(safe)
                            text = formatVal(safe, spec.decimals, spec.suffix)
                            tag = safe
                        }
                    }
                }
            }
            valText.tag = spec.value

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
                        valText.text = formatVal(v, spec.decimals, spec.suffix)
                        valText.tag = v
                        spec.onChange(v)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            row.addView(seek, LinearLayout.LayoutParams(0, d(36), 1f))
            val lpVal = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = d(6)
            }
            valText.minWidth = d(58)
            row.addView(valText, lpVal)

            sliderContainer.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun showNumericInputDialog(
        title: String,
        currentValue: Float,
        decimals: Boolean,
        onConfirm: (Float) -> Unit
    ) {
        val input = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or
                InputType.TYPE_NUMBER_FLAG_DECIMAL or
                InputType.TYPE_NUMBER_FLAG_SIGNED
            imeOptions = EditorInfo.IME_ACTION_DONE
            setText(
                if (decimals || kotlin.math.abs(currentValue - currentValue.roundToInt()) > 0.001f) {
                    String.format(Locale.US, "%.2f", currentValue).trimEnd('0').trimEnd('.')
                } else {
                    currentValue.roundToInt().toString()
                }
            )
            setTextColor(textPrimary)
            setHintTextColor(textSecondary)
            setBackgroundColor(cardBg)
            setPadding(d(14), d(12), d(14), d(12))
            setSelection(0, text.length)
        }
        val wrap = FrameLayout(context).apply {
            setPadding(d(18), d(12), d(18), d(4))
            addView(input, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val dialog = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(wrap)
            .setPositiveButton(if (isEn) "OK" else "ОК") { _, _ ->
                val parsed = input.text.toString().trim().replace(',', '.').toFloatOrNull()
                if (parsed != null && parsed.isFinite()) {
                    onConfirm(parsed)
                }
            }
            .setNegativeButton(if (isEn) "Cancel" else "Отмена", null)
            .create()
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                val parsed = input.text.toString().trim().replace(',', '.').toFloatOrNull()
                if (parsed != null && parsed.isFinite()) {
                    onConfirm(parsed)
                }
                dialog.dismiss()
                true
            } else {
                false
            }
        }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
        input.requestFocus()
    }

    private fun updateSliderValues(selId: String, tool: EditorToolMode, is3d: Boolean) {
        updateSliderValuesFromSpecs(currentSpecs(selId, tool, is3d))
    }

    private fun updateSliderValuesFromSpecs(specs: List<SliderSpec>) {
        if (sliderContainer.childCount != specs.size) {
            rebuildSlidersFromSpecs(specs)
            return
        }
        suppressSliderCallback = true
        for (i in specs.indices) {
            val spec = specs[i]
            val row = sliderContainer.getChildAt(i) as? LinearLayout ?: continue
            val seek = row.findViewWithTag<SeekBar>("seek")
            val valText = row.getChildAt(2) as? TextView
            if (seek != null && !seek.isPressed) {
                seek.progress = valueToProgress(spec.value, spec.min, spec.max)
            }
            valText?.text = formatVal(spec.value, spec.decimals, spec.suffix)
            valText?.tag = spec.value
        }
        suppressSliderCallback = false
    }

    private fun valueToProgress(value: Float, min: Float, max: Float): Int {
        val t = ((value - min) / (max - min).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        return (t * 1000f).roundToInt()
    }

    private fun formatVal(value: Float, decimals: Boolean, suffix: String = ""): String =
        (if (decimals) String.format(Locale.US, "%.2f", value) else value.roundToInt().toString()) + suffix
}

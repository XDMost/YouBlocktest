package com.most.youblock.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.FitViewport
import kotlin.math.abs

/**
 * Показ сцен.
 * Координаты: (0,0) — центр экрана. Вертикальные проекты — мир 720x1280, горизонтальные — 1280x720.
 * Меню: кнопка в правом верхнем углу. По нажатию вырастает панель с тремя кнопками:
 * закрыть меню (кнопка превращается в крестик), координаты, выход обратно.
 * Открытие и закрытие анимированы.
 */
class YouBlockGame(
    private val scenes: List<LoadedScene>,
    private val onExit: () -> Unit = { Gdx.app.exit() },
    private val externalMenu: Boolean = false
) : ApplicationAdapter() {

    companion object {
        private const val LANDSCAPE_W = 1280f
        private const val LANDSCAPE_H = 720f
        private const val PORTRAIT_W = 720f
        private const val PORTRAIT_H = 1280f
        private const val MAX_TEXTURE_SIDE = 1024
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

        private const val MENU_R = 44f      // радиус главной кнопки
        private const val SUB_R = 36f       // радиус кнопок панели
        private const val GAP = 92f         // расстояние между кнопками панели
        private const val MARGIN = 64f      // отступ главной кнопки от угла
        private const val ANIM_SPEED = 12f  // скорость анимации (больше — быстрее)
    }

    private lateinit var batch: SpriteBatch
    private lateinit var shapes: ShapeRenderer
    private lateinit var font: BitmapFont
    private lateinit var layout: GlyphLayout
    private lateinit var camera: OrthographicCamera
    private lateinit var viewport: FitViewport
    private lateinit var uiCamera: OrthographicCamera
    private lateinit var uiViewport: FitViewport
    private val touch = Vector3()

    private var worldW = LANDSCAPE_W
    private var worldH = LANDSCAPE_H
    private var index = 0
    private var current: SceneRender? = null
    private var menuOpen = false
    private var menuAnim = 0f           // 0 — закрыто, 1 — открыто
    private var showCoords = false

    /** Подготовленная сцена: текстуры и размеры уже вычислены. */
    private class SceneRender(
        val scene: LoadedScene,
        val textures: Array<Texture?>,
        val widths: FloatArray,
        val heights: FloatArray,
        val background: Color,
        val title: String
    ) {
        fun dispose() {
            for (t in textures) t?.dispose()
        }
    }

    override fun create() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        layout = GlyphLayout()
        font = createFont()
        camera = OrthographicCamera()
        viewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, camera)
        uiCamera = OrthographicCamera()
        uiViewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, uiCamera)
        if (scenes.isNotEmpty()) {
            applyWorld(scenes[index].isVertical)
            current = prepare(scenes[index])
        }
    }

    override fun resize(width: Int, height: Int) {
        resizeViews(width, height)
    }

    override fun render() {
        val uiHandled: Boolean
        if (externalMenu) {
            // Меню нарисовано на Canvas; игра берёт только состояние координат
            showCoords = GameMenuBridge.showCoords
            uiHandled = false
        } else {
            updateMenuAnimation()
            uiHandled = handleUi()
        }
        if (!uiHandled) handleSceneSwitch()

        val r = current
        val bg = r?.background ?: DEFAULT_BACKGROUND
        Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        if (r != null) {
            viewport.apply()
            if (showCoords) drawCoords()
            drawWorld(r)
        }

        uiViewport.apply()
        drawUi(r?.title ?: "Сцены не найдены")
    }

    // ---------- Анимация меню ----------

    private fun updateMenuAnimation() {
        val target = if (menuOpen) 1f else 0f
        menuAnim += (target - menuAnim) * MathUtils.clamp(Gdx.graphics.deltaTime * ANIM_SPEED, 0f, 1f)
        if (abs(target - menuAnim) < 0.002f) menuAnim = target
    }

    /** Плавная кривая: медленный старт и конец. */
    private fun ease(t: Float): Float {
        val c = MathUtils.clamp(t, 0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** Масштаб кнопки панели с задержкой: 0 — не видна, 1 — полностью. */
    private fun itemScale(i: Int): Float {
        val raw = (menuAnim - 0.25f - (i - 1) * 0.2f) / 0.6f
        return ease(raw)
    }

    // ---------- Размер мира и вьюпорты ----------

    private fun applyWorld(vertical: Boolean) {
        val w = if (vertical) PORTRAIT_W else LANDSCAPE_W
        val h = if (vertical) PORTRAIT_H else LANDSCAPE_H
        if (w == worldW && h == worldH) return
        worldW = w
        worldH = h
        viewport.setWorldSize(w, h)
        uiViewport.setWorldSize(w, h)
        resizeViews(Gdx.graphics.width, Gdx.graphics.height)
    }

    private fun resizeViews(width: Int, height: Int) {
        viewport.update(width, height, true)
        camera.position.set(0f, 0f, 0f) // (0,0) сцены — центр экрана
        camera.update()
        uiViewport.update(width, height, true)
    }

    // ---------- Ввод ----------

    private fun menuCenterX() = worldW - MARGIN
    private fun menuCenterY() = worldH - MARGIN
    private fun panelY(i: Int) = menuCenterY() - i * GAP

    /** Возвращает true, если касание пришлось на меню. */
    private fun handleUi(): Boolean {
        if (!Gdx.input.justTouched()) return false
        touch.set(Gdx.input.x.toFloat(), Gdx.input.y.toFloat(), 0f)
        uiViewport.unproject(touch)
        val tx = touch.x
        val ty = touch.y
        val cx = menuCenterX()

        // Главная кнопка: открывает и закрывает меню
        if (inCircle(tx, ty, cx, menuCenterY(), MENU_R + 8f)) {
            menuOpen = !menuOpen
            return true
        }
        if (!menuOpen) return false

        // Кнопки панели принимаются, когда они почти полностью появились
        if (itemScale(1) > 0.8f && inCircle(tx, ty, cx, panelY(1), SUB_R + 8f)) {
            showCoords = !showCoords
            return true
        }
        if (itemScale(2) > 0.8f && inCircle(tx, ty, cx, panelY(2), SUB_R + 8f)) {
            onExit()
            return true
        }
        menuOpen = false // касание мимо панели закрывает её
        return true
    }

    private fun inCircle(px: Float, py: Float, cx: Float, cy: Float, r: Float): Boolean {
        val dx = px - cx
        val dy = py - cy
        return dx * dx + dy * dy <= r * r
    }

    private fun handleSceneSwitch() {
        if (scenes.size < 2) return
        when {
            Gdx.input.isKeyJustPressed(Input.Keys.RIGHT) -> step(1)
            Gdx.input.isKeyJustPressed(Input.Keys.LEFT) -> step(-1)
            Gdx.input.justTouched() -> {
                val w = Gdx.graphics.width
                when {
                    Gdx.input.x > w * 2 / 3 -> step(1)
                    Gdx.input.x < w / 3 -> step(-1)
                }
            }
        }
    }

    private fun step(direction: Int) {
        index = (index + direction + scenes.size) % scenes.size
        applyWorld(scenes[index].isVertical)
        current?.dispose()
        current = prepare(scenes[index])
    }

    // ---------- Отрисовка мира ----------

    private fun drawWorld(r: SceneRender) {
        batch.projectionMatrix = camera.combined
        batch.begin()
        for (i in r.scene.objects.indices) {
            val tex = r.textures[i] ?: continue
            val obj = r.scene.objects[i]
            val w = r.widths[i]
            val h = r.heights[i]
            batch.draw(tex, obj.x - w / 2f, obj.y - h / 2f, w, h)
        }
        batch.end()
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

    private fun drawUi(title: String) {
        shapes.projectionMatrix = uiCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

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
        if (current == null) font.draw(batch, title, 24f, worldH - 24f)
        batch.end()
    }

    /** Панель растёт вниз от главной кнопки. */
    private fun drawPanel() {
        val cx = menuCenterX()
        val cy = menuCenterY()
        val r = MENU_R
        val fullBottom = panelY(2) - SUB_R - 22f
        val curBottom = cy - (cy - fullBottom) * ease(menuAnim)
        val cBottom = curBottom + r

        drawCapsule(cx + 3f, cy - 6f, cBottom - 6f, r + 4f, SHADOW)
        drawCapsule(cx, cy, cBottom, r + 3f, RING)
        drawCapsule(cx, cy, cBottom, r, PANEL)
    }

    /** Капсула между центрами верхнего и нижнего кругов. */
    private fun drawCapsule(cx: Float, cyTop: Float, cyBottom: Float, r: Float, color: Color) {
        shapes.color = color
        shapes.circle(cx, cyTop, r)
        shapes.circle(cx, cyBottom, r)
        shapes.rect(cx - r, cyBottom, r * 2f, cyTop - cyBottom)
    }

    /** Кнопка панели: появляется с масштабом, с кольцом, тенью и бликом. */
    private fun drawSubItem(i: Int, s: Float) {
        val cx = menuCenterX()
        val cy = panelY(i)
        val r = SUB_R * s
        val fill = if (i == 2) RED else BUTTON

        drawRound(cx, cy, r, fill)

        if (i == 1) {
            // Квадрат: контур, заполненный, когда координаты включены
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

    /** Главная кнопка: три полоски, при открытии превращаются в крестик. */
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

    /** Круглая кнопка: тень, кольцо, заливка и блик сверху. */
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

    /** Полоска заданной длины, повёрнутая на угол, с центром в (x, y). */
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

    // ---------- Подготовка сцен ----------

    private fun prepare(scene: LoadedScene): SceneRender {
        val count = scene.objects.size
        val textures = arrayOfNulls<Texture>(count)
        val widths = FloatArray(count)
        val heights = FloatArray(count)

        scene.objects.forEachIndexed { i, obj ->
            val tex = obj.image?.let { loadTexture(it) }
            textures[i] = tex
            if (tex != null) {
                val k = BASE_OBJECT_SIZE / maxOf(tex.width, tex.height)
                widths[i] = tex.width * k * obj.scale
                heights[i] = tex.height * k * obj.scale
            }
        }

        val background = parseColor(scene.background) ?: DEFAULT_BACKGROUND
        return SceneRender(
            scene, textures, widths, heights, background,
            "${scene.projectName} / ${scene.sceneName}"
        )
    }

    private fun loadTexture(file: FileHandle): Texture? {
        return try {
            val src = Pixmap(file)
            val side = maxOf(src.width, src.height)
            val pixmap = if (side <= MAX_TEXTURE_SIDE) src else scaleDown(src, side)
            val tex = Texture(pixmap)
            tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
            pixmap.dispose()
            tex
        } catch (e: Exception) {
            null
        }
    }

    private fun scaleDown(src: Pixmap, side: Int): Pixmap {
        val k = MAX_TEXTURE_SIDE.toFloat() / side
        val w = (src.width * k).toInt().coerceAtLeast(1)
        val h = (src.height * k).toInt().coerceAtLeast(1)
        val dst = Pixmap(w, h, src.format)
        dst.setFilter(Pixmap.Filter.BiLinear)
        dst.drawPixmap(src, 0, 0, src.width, src.height, 0, 0, w, h)
        src.dispose()
        return dst
    }

    private fun parseColor(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        return try {
            Color.valueOf(hex.removePrefix("#"))
        } catch (e: Exception) {
            null
        }
    }

    /** Шрифт с кириллицей: сначала из assets (Android), потом из ресурсов jar (ПК). */
    private fun createFont(): BitmapFont {
        return try {
            val internal = Gdx.files.internal("fonts/ui.ttf")
            val handle = if (internal.exists()) internal else Gdx.files.classpath("fonts/ui.ttf")
            val generator = FreeTypeFontGenerator(handle)
            val param = FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                size = 28
                characters = FreeTypeFontGenerator.DEFAULT_CHARS + CYRILLIC
            }
            val f = generator.generateFont(param)
            generator.dispose()
            f
        } catch (e: Exception) {
            BitmapFont()
        }
    }

    override fun dispose() {
        current?.dispose()
        if (::batch.isInitialized) batch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}

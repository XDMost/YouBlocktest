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
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.viewport.FitViewport

/**
 * Показ сцен.
 * Координаты: (0,0) — центр экрана.
 * Вертикальные проекты показываются в мире 720x1280, горизонтальные — 1280x720.
 * Меню: круглая кнопка справа сверху. Открывает панель: закрыть меню, показать координаты, выход.
 * Переключение сцен: стрелки на ПК, касание левой или правой трети экрана на телефоне.
 */
class YouBlockGame(
    private val scenes: List<LoadedScene>,
    private val onExit: () -> Unit = { Gdx.app.exit() }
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
        private val RED = Color(0.580f, 0.145f, 0.157f, 1f)
        private val WHITE = Color(0.97f, 0.97f, 0.97f, 1f)

        private const val BTN_R = 28f
        private const val MENU_MARGIN = 48f
        private const val PANEL_W = 80f
        private const val GAP = 96f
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
        val uiHandled = handleUi()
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

    /** Возвращает true, если касание пришлось на меню. */
    private fun handleUi(): Boolean {
        if (!Gdx.input.justTouched()) return false
        touch.set(Gdx.input.x.toFloat(), Gdx.input.y.toFloat(), 0f)
        uiViewport.unproject(touch)
        val tx = touch.x
        val ty = touch.y
        val cx = menuCenterX()

        if (!menuOpen) {
            if (inCircle(tx, ty, cx, menuCenterY(), BTN_R + 6f)) {
                menuOpen = true
                return true
            }
            return false
        }

        when {
            inCircle(tx, ty, cx, panelY(0), BTN_R + 6f) -> menuOpen = false          // закрыть меню
            inCircle(tx, ty, cx, panelY(1), BTN_R + 6f) -> showCoords = !showCoords  // координаты
            inCircle(tx, ty, cx, panelY(2), BTN_R + 6f) -> onExit()                  // выход
            else -> menuOpen = false                                                 // мимо панели
        }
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

    // ---------- Расположение меню (в координатах мира UI) ----------

    private fun menuCenterX() = worldW - MENU_MARGIN
    private fun menuCenterY() = worldH - MENU_MARGIN
    private fun panelY(i: Int) = menuCenterY() - i * GAP

    // ---------- Отрисовка ----------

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
        for (i in r.scene.objects.indices) {
            val obj = r.scene.objects[i]
            font.draw(batch, obj.name, obj.x, obj.y - r.heights[i] / 2f - 4f)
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

    private fun drawUi(title: String) {
        val cx = menuCenterX()
        shapes.projectionMatrix = uiCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)

        if (!menuOpen) {
            shapes.color = BUTTON
            shapes.circle(cx, menuCenterY(), BTN_R)
            shapes.color = WHITE
            for (k in 0..2) shapes.rect(cx - 14f, menuCenterY() - 10f + k * 10f, 28f, 3f)
        } else {
            shapes.color = PANEL
            shapes.rect(cx - PANEL_W / 2f, panelY(2) - 40f, PANEL_W, (menuCenterY() + 40f) - (panelY(2) - 40f))
            shapes.color = BUTTON
            shapes.circle(cx, panelY(0), BTN_R)
            shapes.circle(cx, panelY(1), BTN_R)
            shapes.color = RED
            shapes.circle(cx, panelY(2), BTN_R)

            // Крестик «закрыть»
            drawX(cx, panelY(0), 12f, WHITE)

            // Квадрат «координаты»: заполненный, когда координаты включены
            val sy = panelY(1)
            shapes.color = WHITE
            shapes.rect(cx - 13f, sy - 13f, 26f, 26f)
            shapes.color = if (showCoords) WHITE else BUTTON
            shapes.rect(cx - 9f, sy - 9f, 18f, 18f)

            // Крестик «выход»
            drawX(cx, panelY(2), 12f, WHITE)
        }
        shapes.end()

        batch.projectionMatrix = uiCamera.combined
        batch.begin()
        font.draw(batch, title, 20f, worldH - 20f)
        batch.end()
    }

    private fun drawX(cx: Float, cy: Float, half: Float, c: Color) {
        shapes.color = c
        shapes.rectLine(cx - half, cy - half, cx + half, cy + half, 4f)
        shapes.rectLine(cx - half, cy + half, cx + half, cy - half, 4f)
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

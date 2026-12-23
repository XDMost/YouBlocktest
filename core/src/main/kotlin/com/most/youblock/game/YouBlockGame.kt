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
 * Координаты: (0,0) — центр экрана. Интерфейс рисуется в координатах 1280x720.
 * Меню: кнопка справа сверху открывает панель снизу с двумя кнопками:
 * «Показать координаты» (оси через (0,0) с делениями каждые 100) и «Выход обратно».
 * Переключение сцен: стрелки на ПК, касание левой или правой трети экрана на телефоне.
 */
class YouBlockGame(
    private val scenes: List<LoadedScene>,
    private val onExit: () -> Unit = { Gdx.app.exit() }
) : ApplicationAdapter() {

    companion object {
        private const val REF_WIDTH = 1280f
        private const val REF_HEIGHT = 720f
        private const val MAX_TEXTURE_SIDE = 1024
        private const val BASE_OBJECT_SIZE = 300f
        private const val CYRILLIC =
            "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"

        private val DEFAULT_BACKGROUND = Color(0.22f, 0.30f, 0.38f, 1f)
        private val PANEL = Color(0f, 0f, 0f, 0.55f)
        private val BUTTON = Color(0.18f, 0.18f, 0.18f, 1f)
        private val ICON = Color(0.89f, 0.90f, 0.87f, 1f)

        private const val MENU_X = REF_WIDTH - 76f
        private const val MENU_Y = REF_HEIGHT - 76f
        private const val MENU_SIZE = 56f
        private const val BTN_Y = 40f
        private const val BTN_W = 360f
        private const val BTN_H = 64f
        private const val COORDS_X = REF_WIDTH / 2f - BTN_W - 10f
        private const val EXIT_X = REF_WIDTH / 2f + 10f
        private const val PANEL_H = 124f

        private val TICK_X = (-6..6).filter { it != 0 }.map { it * 100 }
        private val TICK_Y = (-3..3).filter { it != 0 }.map { it * 100 }
        private val TICK_LABELS_X = TICK_X.map { it.toString() }
        private val TICK_LABELS_Y = TICK_Y.map { it.toString() }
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
        viewport = FitViewport(REF_WIDTH, REF_HEIGHT, camera)
        uiCamera = OrthographicCamera()
        uiViewport = FitViewport(REF_WIDTH, REF_HEIGHT, uiCamera)
        if (scenes.isNotEmpty()) current = prepare(scenes[index])
    }

    override fun resize(width: Int, height: Int) {
        viewport.update(width, height, true)
        camera.position.set(0f, 0f, 0f) // (0,0) сцены — центр экрана
        camera.update()
        uiViewport.update(width, height, true)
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

    /** Возвращает true, если касание пришлось на меню. */
    private fun handleUi(): Boolean {
        if (!Gdx.input.justTouched()) return false
        touch.set(Gdx.input.x.toFloat(), Gdx.input.y.toFloat(), 0f)
        uiViewport.unproject(touch)
        val tx = touch.x
        val ty = touch.y

        if (inside(tx, ty, MENU_X, MENU_Y, MENU_SIZE, MENU_SIZE)) {
            menuOpen = !menuOpen
            return true
        }
        if (!menuOpen) return false

        when {
            inside(tx, ty, COORDS_X, BTN_Y, BTN_W, BTN_H) -> {
                showCoords = !showCoords
                menuOpen = false
            }
            inside(tx, ty, EXIT_X, BTN_Y, BTN_W, BTN_H) -> onExit()
            else -> menuOpen = false
        }
        return true
    }

    private fun inside(px: Float, py: Float, x: Float, y: Float, w: Float, h: Float): Boolean =
        px >= x && px <= x + w && py >= y && py <= y + h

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
        current?.dispose()
        current = prepare(scenes[index])
    }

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
        shapes.projectionMatrix = camera.combined
        shapes.begin(ShapeRenderer.ShapeType.Line)
        shapes.color = Color(1f, 1f, 1f, 0.6f)
        shapes.line(-REF_WIDTH / 2f, 0f, REF_WIDTH / 2f, 0f)
        shapes.line(0f, -REF_HEIGHT / 2f, 0f, REF_HEIGHT / 2f)
        for (x in TICK_X) shapes.line(x.toFloat(), -6f, x.toFloat(), 6f)
        for (y in TICK_Y) shapes.line(-6f, y.toFloat(), 6f, y.toFloat())
        shapes.end()

        batch.projectionMatrix = camera.combined
        batch.begin()
        font.data.setScale(0.5f)
        for (i in TICK_X.indices) font.draw(batch, TICK_LABELS_X[i], TICK_X[i] - 10f, -10f)
        for (i in TICK_Y.indices) font.draw(batch, TICK_LABELS_Y[i], 8f, TICK_Y[i] + 6f)
        font.data.setScale(1f)
        batch.end()
    }

    private fun drawUi(title: String) {
        shapes.projectionMatrix = uiCamera.combined
        shapes.begin(ShapeRenderer.ShapeType.Filled)
        shapes.color = BUTTON
        shapes.rect(MENU_X, MENU_Y, MENU_SIZE, MENU_SIZE)
        shapes.color = ICON
        for (k in 0..2) shapes.rect(MENU_X + 10f, MENU_Y + 14f + k * 10f, 36f, 4f)
        if (menuOpen) {
            shapes.color = PANEL
            shapes.rect(0f, 0f, REF_WIDTH, PANEL_H)
            shapes.color = BUTTON
            shapes.rect(COORDS_X, BTN_Y, BTN_W, BTN_H)
            shapes.rect(EXIT_X, BTN_Y, BTN_W, BTN_H)
        }
        shapes.end()

        batch.projectionMatrix = uiCamera.combined
        batch.begin()
        font.draw(batch, title, 20f, REF_HEIGHT - 20f)
        if (menuOpen) {
            val label = if (showCoords) "Скрыть координаты" else "Показать координаты"
            drawCentered(label, COORDS_X + BTN_W / 2f, BTN_Y + BTN_H / 2f)
            drawCentered("Выход обратно", EXIT_X + BTN_W / 2f, BTN_Y + BTN_H / 2f)
        }
        batch.end()
    }

    private fun drawCentered(text: String, cx: Float, cy: Float) {
        layout.setText(font, text)
        font.draw(batch, layout, cx - layout.width / 2f, cy + layout.height / 2f)
    }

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

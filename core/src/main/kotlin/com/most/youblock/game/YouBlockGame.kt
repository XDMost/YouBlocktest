package com.most.youblock.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g3d.Environment
import com.badlogic.gdx.graphics.VertexAttributes
import com.badlogic.gdx.graphics.g3d.Material
import com.badlogic.gdx.graphics.g3d.Model
import com.badlogic.gdx.graphics.g3d.utils.MeshPartBuilder
import com.badlogic.gdx.graphics.g3d.utils.ModelBuilder
import com.badlogic.gdx.graphics.g3d.ModelBatch
import com.badlogic.gdx.graphics.g3d.ModelInstance
import com.badlogic.gdx.graphics.g3d.attributes.ColorAttribute
import com.badlogic.gdx.graphics.g3d.attributes.TextureAttribute
import com.badlogic.gdx.graphics.g3d.environment.DirectionalLight
import com.badlogic.gdx.graphics.g3d.loader.ObjLoader
import com.badlogic.gdx.math.collision.BoundingBox
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.g3d.decals.CameraGroupStrategy
import com.badlogic.gdx.graphics.g3d.decals.Decal
import com.badlogic.gdx.graphics.g3d.decals.DecalBatch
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
    private val externalMenu: Boolean = false,
    private val onReady: () -> Unit = {}
) : ApplicationAdapter() {

    companion object {
        private const val LANDSCAPE_W = 1280f
        private const val LANDSCAPE_H = 720f
        private const val PORTRAIT_W = 720f
        private const val PORTRAIT_H = 1280f
        // Расстояние до экрана для перспективы: z = 0 — обычный размер,
        // z больше 0 — дальше (меньше и темнее), z меньше 0 — ближе (крупнее)
        private const val FOCAL = 1000f
        private const val MAX_TEXTURE_SIDE = 1024
        private const val MODEL_SIZE = 300f
        /** Угол обзора, при котором на плоскости z=0 видна высота мира в точности. */
        private const val FOV_DEG = 53.1301f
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
    private lateinit var camera: PerspectiveCamera
    private lateinit var decalBatch: DecalBatch
    private lateinit var modelBatch: ModelBatch
    private lateinit var environment: Environment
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
    private var lastError: String? = null
    private var readyNotified = false
    private var debugOn = false
    private var debugLines: List<String> = emptyList()
    private var debugLine = ""

    /** Подготовленная сцена: текстуры и размеры уже вычислены. */
    private class SceneRender(
        val scene: LoadedScene,
        val textures: List<Texture>,
        val decals: List<Decal>,
        val models: List<ModelInstance>,
        val loadedModels: List<Model>,
        val is3d: Boolean,
        val background: Color,
        val title: String
    ) {
        fun dispose() {
            for (t in textures) t.dispose()
            for (m in loadedModels) m.dispose()
        }
    }

    override fun create() {
        batch = SpriteBatch()
        shapes = ShapeRenderer()
        layout = GlyphLayout()
        font = createFont()
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        modelBatch = ModelBatch()
        environment = Environment().apply {
            set(ColorAttribute(ColorAttribute.AmbientLight, 0.55f, 0.55f, 0.55f, 1f))
            add(DirectionalLight().set(0.75f, 0.75f, 0.75f, -0.4f, -1f, -0.6f))
        }
        camera = PerspectiveCamera(FOV_DEG, LANDSCAPE_W, LANDSCAPE_H)
        decalBatch = DecalBatch(CameraGroupStrategy(camera))
        viewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, camera)
        uiCamera = OrthographicCamera()
        uiViewport = FitViewport(LANDSCAPE_W, LANDSCAPE_H, uiCamera)
        if (scenes.isNotEmpty()) {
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
            debugOn = GameMenuBridge.showDebug
            uiHandled = false
        } else {
            updateMenuAnimation()
            uiHandled = handleUi()
        }
        if (!uiHandled) handleSceneSwitch()

        val r = current
        val bg = r?.background ?: DEFAULT_BACKGROUND
        Gdx.gl.glClearColor(bg.r, bg.g, bg.b, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        Gdx.gl.glEnable(GL20.GL_BLEND)
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)

        if (r != null) {
            viewport.apply()
            if (showCoords) drawCoords()
            drawWorld(r)
        }

        uiViewport.apply()
        drawUi(r?.title ?: "Сцены не найдены")
        if (!readyNotified) {
            readyNotified = true
            onReady()
        }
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

    /**
     * Мир равен экрану телефона в dp: пиксели, поделённые на плотность.
     * Полей нет, (0,0) — центр экрана. На ПК плотность 1, мир равен окну.
     */
    private fun resizeViews(width: Int, height: Int) {
        val density = Gdx.graphics.density.takeIf { it > 0f } ?: 1f
        worldW = width / density
        worldH = height / density
        viewport.setWorldSize(worldW, worldH)
        uiViewport.setWorldSize(worldW, worldH)
        viewport.update(width, height, true)
        val dist = worldH
        camera.fieldOfView = FOV_DEG
        camera.near = 1f
        camera.far = dist * 20f
        camera.position.set(0f, 0f, dist) // камера прямо перед сценой
        camera.up.set(0f, 1f, 0f)
        camera.lookAt(0f, 0f, 0f)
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
        current?.dispose()
        current = prepare(scenes[index])
    }

    // ---------- Отрисовка мира ----------

    /** Коэффициент перспективы для глубины z. */
    private fun projection(z: Float): Float {
        val depth = maxOf(z, -FOCAL * 0.8f)
        return FOCAL / (FOCAL + depth)
    }

    private fun drawWorld(r: SceneRender) {
        camera.update()
        if (r.models.isNotEmpty()) {
            Gdx.gl.glEnable(GL20.GL_DEPTH_TEST)
            modelBatch.begin(camera)
            for (m in r.models) modelBatch.render(m, environment)
            modelBatch.end()
            Gdx.gl.glDisable(GL20.GL_DEPTH_TEST)
        }
        for (d in r.decals) decalBatch.add(d)
        decalBatch.flush()
    }

    /** Одна сцена может содержать и 2D-спрайты, и 3D-модели: собираем оба набора. */
    private fun mergeScene(scene: LoadedScene, background: Color, title: String): SceneRender {
        val two = prepare2d(scene, background, title)
        val three = prepare3d(scene, background, title)
        return SceneRender(
            scene, two.textures + three.textures, two.decals, three.models, three.loadedModels,
            three.models.isNotEmpty(), background, title
        )
    }

    /** Отладка в левом верхнем углу (включается из меню). */
    private fun drawDebug() {
        val lines = listOf("FPS ${Gdx.graphics.framesPerSecond}") + debugLines
        var y = worldH - 24f
        font.data.setScale(0.6f)
        for (line in lines) {
            font.draw(batch, line, 24f, y)
            y -= 26f
        }
        font.data.setScale(1f)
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
        font.data.setScale(0.6f)
        if (debugOn) drawDebug()
        lastError?.let { font.draw(batch, "3D: $it", 24f, 60f) }
        font.data.setScale(1f)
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
        val background = parseColor(scene.background) ?: DEFAULT_BACKGROUND
        val title = "${scene.projectName} / ${scene.sceneName}"
        val t0 = System.nanoTime()
        val r = mergeScene(scene, background, title)
        val ms = (System.nanoTime() - t0) / 1_000_000
        debugLines = listOf(
            "сцена: $title",
            "режим: ${scene.mode}",
            "объекты: ${scene.objects.size}",
            "спрайты: ${r.decals.size}  модели: ${r.models.size}",
            "загрузка: ${ms} мс  ошибки: $failedCount"
        )
        debugLine = "mode=${scene.mode} objs=${scene.objects.size} tex=${r.textures.size} " +
            "decals=${r.decals.size} models=${r.models.size} load=${ms}ms"
        return r
    }

    private fun prepare2d(scene: LoadedScene, background: Color, title: String): SceneRender {
        val textures = ArrayList<Texture>()
        val decals = ArrayList<Pair<Float, Decal>>()
        for (obj in scene.objects) {
            val tex = obj.image?.let { loadTexture(it) } ?: continue
            textures.add(tex)
            val k = BASE_OBJECT_SIZE / maxOf(tex.width, tex.height)
            val w = tex.width * k * obj.scale
            val h = tex.height * k * obj.scale
            val decal = Decal.newDecal(w, h, TextureRegion(tex), GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA)
            decal.setPosition(obj.x, obj.y, obj.z)
            decals.add(obj.z to decal)
        }
        return SceneRender(
            scene, textures, decals.sortedBy { it.first }.map { it.second },
            emptyList(), emptyList(), false, background, title
        )
    }

    /** Каждый объект 3D режима — OBJ модель, центрированная в (x, y, z) и приведённая к размеру MODEL_SIZE. */
    private fun prepare3d(scene: LoadedScene, background: Color, title: String): SceneRender {
        val textures = ArrayList<Texture>()
        val models = ArrayList<ModelInstance>()
        val loaded = ArrayList<Model>()
        for (obj in scene.objects) {
            val file = obj.modelFile ?: continue
            try {
                val model = loadModelSafe(file)
                loaded.add(model)
                obj.modelTexture?.let { tf ->
                    loadTexture(tf)?.let { tex ->
                        textures.add(tex)
                        for (m in model.materials) m.set(TextureAttribute.createDiffuse(tex))
                    }
                }
                val bb = BoundingBox()
                model.calculateBoundingBox(bb)
                val dim = bb.getDimensions(Vector3())
                val center = bb.getCenter(Vector3())
                val maxDim = maxOf(dim.x, maxOf(dim.y, dim.z)).coerceAtLeast(0.0001f)
                val k = MODEL_SIZE / maxDim * obj.scale
                val inst = ModelInstance(model)
                inst.transform.idt()
                    .translate(obj.x, obj.y, obj.z)
                    .scale(k, k, k)
                    .translate(-center.x, -center.y, -center.z)
                models.add(inst)
            } catch (e: Exception) {
                // Модель не прочиталась: ставим красный куб, чтобы объект был виден, и пишем причину в лог
                Gdx.app.error("YouBlock", "3D model failed: ${obj.name}", e)
                lastError = "${obj.name}: ${e.message}"
                val box = ModelBuilder().createBox(
                    MODEL_SIZE * 0.5f, MODEL_SIZE * 0.5f, MODEL_SIZE * 0.5f,
                    Material(ColorAttribute.createDiffuse(Color.RED)),
                    (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal).toLong()
                )
                loaded.add(box)
                val inst = ModelInstance(box)
                inst.transform.idt().translate(obj.x, obj.y, obj.z)
                models.add(inst)
            }
        }
        return SceneRender(scene, textures, emptyList(), models, loaded, true, background, title)
    }

    /** Сначала обычная загрузка; если не вышло — без строк mtllib/usemtl (файла .mtl может не быть). */
    private fun loadModelSafe(file: FileHandle): Model {
        return try {
            ObjLoader().loadModel(file)
        } catch (first: Exception) {
            val lines = file.readString().lines()
                .filter { !it.startsWith("mtllib") && !it.startsWith("usemtl") }
            val tmp = Gdx.files.local("cache/${file.name()}")
            tmp.parent().mkdirs()
            tmp.writeString(lines.joinToString("\n"), false)
            try {
                ObjLoader().loadModel(tmp)
            } catch (second: Exception) {
                loadObjManual(file)
            }
        }
    }

    /** Свой разбор OBJ: f v, v/vt, v//vn, v/vt/vn, отрицательные индексы; неверные грани пропускаются. */
    private fun loadObjManual(file: FileHandle): Model {
        val positions = ArrayList<FloatArray>()
        val normals = ArrayList<FloatArray>()
        val uvs = ArrayList<FloatArray>()
        val mb = ModelBuilder()
        mb.begin()
        val part = mb.part(
            "mesh", GL20.GL_TRIANGLES,
            (VertexAttributes.Usage.Position or VertexAttributes.Usage.Normal or VertexAttributes.Usage.TextureCoordinates).toLong(),
            Material(ColorAttribute.createDiffuse(Color.WHITE))
        )

        fun resolve(token: String, size: Int): Int? {
            if (token.isEmpty()) return null
            val n = token.toIntOrNull() ?: return null
            val idx = if (n < 0) size + n else n - 1
            return if (idx in 0 until size) idx else null
        }

        for (raw in file.readString().lineSequence()) {
            val parts = raw.trim().split(Regex("\\s+"))
            when (parts.firstOrNull()) {
                "v" -> if (parts.size >= 4) {
                    positions.add(floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                }
                "vn" -> if (parts.size >= 4) {
                    normals.add(floatArrayOf(parts[1].toFloat(), parts[2].toFloat(), parts[3].toFloat()))
                }
                "vt" -> if (parts.size >= 3) {
                    uvs.add(floatArrayOf(parts[1].toFloat(), parts[2].toFloat()))
                }
                "f" -> {
                    val refs = parts.drop(1).mapNotNull { token ->
                        val f = token.split("/")
                        val p = resolve(f[0], positions.size) ?: return@mapNotNull null
                        val t = f.getOrNull(1)?.let { resolve(it, uvs.size) }
                        val n = f.getOrNull(2)?.let { resolve(it, normals.size) }
                        Triple(p, t, n)
                    }
                    if (refs.size >= 3) {
                        // Нормаль грани — для вершин без vn, иначе освещение будет неверным
                        val fn = faceNormal(positions[refs[0].first], positions[refs[1].first], positions[refs[2].first])
                        val verts = refs.map { (p, t, n) ->
                            MeshPartBuilder.VertexInfo().apply {
                                setPos(positions[p][0], positions[p][1], positions[p][2])
                                if (n != null) setNor(normals[n][0], normals[n][1], normals[n][2])
                                else setNor(fn[0], fn[1], fn[2])
                                // В OBJ V начинается снизу, в текстуре libGDX — сверху: переворачиваем
                                if (t != null) setUV(uvs[t][0], 1f - uvs[t][1])
                            }
                        }
                        for (k in 1 until verts.size - 1) part.triangle(verts[0], verts[k], verts[k + 1])
                    }
                }
            }
        }
        return mb.end()
    }

    private fun faceNormal(a: FloatArray, b: FloatArray, c: FloatArray): FloatArray {
        val ux = b[0] - a[0]
        val uy = b[1] - a[1]
        val uz = b[2] - a[2]
        val vx = c[0] - a[0]
        val vy = c[1] - a[1]
        val vz = c[2] - a[2]
        val nx = uy * vz - uz * vy
        val ny = uz * vx - ux * vz
        val nz = ux * vy - uy * vx
        val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz)
        return if (len > 0f) floatArrayOf(nx / len, ny / len, nz / len) else floatArrayOf(0f, 0f, 1f)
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
        if (::decalBatch.isInitialized) decalBatch.dispose()
        if (::modelBatch.isInitialized) modelBatch.dispose()
        if (::shapes.isInitialized) shapes.dispose()
        if (::font.isInitialized) font.dispose()
    }
}

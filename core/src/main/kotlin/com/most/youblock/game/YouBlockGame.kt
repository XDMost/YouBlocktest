package com.most.youblock.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch

/**
 * Тестовый показ сцен: объекты выводятся сеткой картинок.
 * Стрелки влево и вправо переключают сцены.
 * Шрифт по умолчанию не умеет кириллицу, поэтому названия могут отображаться неправильно.
 */
class YouBlockGame(private val scenes: List<LoadedScene>) : ApplicationAdapter() {

    private lateinit var batch: SpriteBatch
    private lateinit var font: BitmapFont
    private val textures = HashMap<String, Texture>()
    private var index = 0

    override fun create() {
        batch = SpriteBatch()
        font = BitmapFont()
    }

    override fun render() {
        Gdx.gl.glClearColor(0.17f, 0.17f, 0.17f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)

        if (scenes.size > 1) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) index = (index + 1) % scenes.size
            if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) index = (index - 1 + scenes.size) % scenes.size
        }

        val w = Gdx.graphics.width.toFloat()
        val h = Gdx.graphics.height.toFloat()
        batch.projectionMatrix.setToOrtho2D(0f, 0f, w, h)

        batch.begin()
        if (scenes.isEmpty()) {
            font.draw(batch, "No scenes found", 20f, h - 20f)
        } else {
            drawScene(scenes[index], w, h)
        }
        batch.end()
    }

    private fun drawScene(scene: LoadedScene, w: Float, h: Float) {
        font.draw(batch, "${scene.projectName} / ${scene.sceneName}", 20f, h - 20f)

        val cell = 170f
        val cols = maxOf(1, ((w - 40f) / cell).toInt())
        scene.objects.forEachIndexed { i, obj ->
            val col = i % cols
            val row = i / cols
            val x = 20f + col * cell
            val y = h - 90f - (row + 1) * cell

            obj.image?.let { file ->
                val tex = textures.getOrPut(file.path()) { Texture(file) }
                batch.draw(tex, x, y + 30f, 150f, 120f)
            }
            font.draw(batch, obj.name, x, y + 20f)
        }
    }

    override fun dispose() {
        if (::batch.isInitialized) batch.dispose()
        if (::font.isInitialized) font.dispose()
        textures.values.forEach { it.dispose() }
    }
}

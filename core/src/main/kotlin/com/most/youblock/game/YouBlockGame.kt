package com.most.youblock.game

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20

/**
 * Заглушка игры. Сюда будут приходить данные сцены из редактора.
 * Пока просто окрашивает экран, чтобы проверить запуск.
 */
open class YouBlockGame : ApplicationAdapter() {

    override fun create() {
        // Загрузка ресурсов сцены
    }

    override fun render() {
        Gdx.gl.glClearColor(0.17f, 0.17f, 0.17f, 1f)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT)
    }

    override fun dispose() {
        // Освобождение ресурсов
    }
}

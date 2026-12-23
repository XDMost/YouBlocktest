package com.most.youblock.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File

/**
 * Запуск: YouBlock.exe "путь\к\YouBlockProject"
 * Без аргумента берётся папка YouBlockProject в домашнем каталоге пользователя.
 */
fun main(args: Array<String>) {
    val folder = args.firstOrNull()?.let { File(it) }
        ?: File(System.getProperty("user.home"), "YouBlockProject")
    val scenes = SceneLoader.loadAll(FileHandle(folder))

    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("YouBlock (тест)")
        setWindowedMode(1280, 720)
        setResizable(true)
        setForegroundFPS(60)
        setIdleFPS(30)
        useVsync(true)
    }
    Lwjgl3Application(YouBlockGame(scenes), config)
}

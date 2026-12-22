package com.most.youblock.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.most.youblock.game.YouBlockGame

fun main() {
    val config = Lwjgl3ApplicationConfiguration().apply {
        setTitle("YouBlock")
        setWindowedMode(1280, 720)
        setResizable(true)
        setForegroundFPS(60)
    }
    Lwjgl3Application(YouBlockGame(), config)
}

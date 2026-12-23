package com.most.youblock

import android.content.pm.ActivityInfo
import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File

/**
 * Запускает игру для одной сцены.
 * Ориентация берётся из проекта: вертикальный — портрет, горизонтальный — альбом.
 */
class GameActivity : AndroidApplication() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scene = intent.getStringExtra(EXTRA_SCENE_DIR)
            ?.let { SceneLoader.loadScene(FileHandle(File(it))) }

        requestedOrientation = if (scene?.isVertical == true) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        initialize(YouBlockGame(listOfNotNull(scene)) { finish() }, config)
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
    }
}

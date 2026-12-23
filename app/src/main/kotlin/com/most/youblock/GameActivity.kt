package com.most.youblock

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File

/**
 * Запускает игру libGDX для одной сцены. Путь к папке сцены передаётся через EXTRA_SCENE_DIR.
 */
class GameActivity : AndroidApplication() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scene = intent.getStringExtra(EXTRA_SCENE_DIR)
            ?.let { SceneLoader.loadScene(FileHandle(File(it))) }
        val scenes = listOfNotNull(scene)

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
            hideStatusBar = true
        }

        initialize(YouBlockGame(scenes) { finish() }, config)
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
    }
}

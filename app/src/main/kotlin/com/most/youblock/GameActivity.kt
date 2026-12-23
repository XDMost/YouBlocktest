package com.most.youblock

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.widget.FrameLayout
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.GameControls
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File

/**
 * Запускает игру для одной сцены.
 * Игра рисуется libGDX, меню — Canvas-оверлей поверх неё.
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

        val controls = GameControls()
        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        val game = YouBlockGame(listOfNotNull(scene), controls, builtInMenu = false) { finish() }
        val gameView = initializeForView(game, config)

        val root = FrameLayout(this)
        root.addView(
            gameView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        root.addView(
            GameMenuView(this, controls) { finish() },
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
    }
}

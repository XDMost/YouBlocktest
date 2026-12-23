package com.most.youblock

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import java.io.File

/**
 * Игра для одной сцены: libGDX рисует мир, Canvas рисует меню поверх.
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

        val game = YouBlockGame(listOfNotNull(scene), { finish() }, true)
        val glView = initializeForView(game, config)

        val root = FrameLayout(this)
        root.addView(
            glView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(
            MenuOverlayView(this),
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
    }
}

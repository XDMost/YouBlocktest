package com.most.youblock

import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.View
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
 * Ориентация принудительная: горизонтальный проект всегда в альбоме,
 * вертикальный — всегда в портрете, даже если включён автоповорот.
 */
class GameActivity : AndroidApplication() {

    private var forcedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    private lateinit var glView: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Без системной анимации открытия: иначе игровая поверхность мигает во время перехода
        overridePendingTransition(0, 0)

        val scene = intent.getStringExtra(EXTRA_SCENE_DIR)
            ?.let { SceneLoader.loadScene(FileHandle(File(it))) }

        forcedOrientation = if (scene?.isVertical == true) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        applyForcedOrientation()

        val config = AndroidApplicationConfiguration().apply {
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        glView = initializeForView(
            YouBlockGame(listOfNotNull(scene), { runOnUiThread { finish() } }, true) {
                // Показываем игру сразу после первого кадра, без фиксированной задержки
                runOnUiThread { glView.visibility = View.VISIBLE }
            },
            config
        )

        window.setBackgroundDrawable(ColorDrawable(0xFF000000.toInt()))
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
        // Скрываем игровой вид до первого кадра, чтобы не было вспышки
        glView.visibility = View.INVISIBLE
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    override fun onResume() {
        super.onResume()
        // Возврат из других экранов (например, после выхода из меню): снова фиксируем ориентацию
        applyForcedOrientation()
    }

    private fun applyForcedOrientation() {
        if (requestedOrientation != forcedOrientation) {
            requestedOrientation = forcedOrientation
        }
    }

    companion object {
        const val EXTRA_SCENE_DIR = "scene_dir"
    }
}

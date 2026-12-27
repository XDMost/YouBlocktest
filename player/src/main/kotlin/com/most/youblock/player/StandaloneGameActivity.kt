package com.most.youblock.player

import android.content.pm.ActivityInfo
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.most.youblock.game.LoadedScene
import com.most.youblock.game.SceneLoader
import com.most.youblock.game.YouBlockGame
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Автономный плеер для экспортированных APK-проектов.
 * Не содержит редактора и меню симулятора — только запуск сцен из assets/youblock_project/.
 */
class StandaloneGameActivity : AndroidApplication() {

    private var forcedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
    private var splashOverlay: SplashOverlayView? = null
    private var overlaysController: StandaloneOverlaysController? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)
        volumeControlStream = AudioManager.STREAM_MUSIC

        val isVertical = readBundledIsVertical()
        forcedOrientation = if (isVertical) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        applyForcedOrientation()

        val config = AndroidApplicationConfiguration().apply {
            r = 8
            g = 8
            b = 8
            a = 0
            depth = 24
            useAccelerometer = false
            useCompass = false
            useImmersiveMode = true
        }

        val root = FrameLayout(this)
        val glView = initializeForView(
            YouBlockGame(
                scenes = emptyList(),
                onExit = {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) finish()
                    }
                },
                externalMenu = true,
                showLoadingText = false,
                waitForLoadBeforeReady = true,
                onReady = {
                    runOnUiThread {
                        val overlay = splashOverlay ?: return@runOnUiThread
                        overlay.dismissWhenReady {
                            if (splashOverlay === overlay) {
                                root.removeView(overlay)
                                splashOverlay = null
                            }
                        }
                    }
                },
                asyncScenesSupplier = {
                    loadBundledScenes()
                }
            ),
            config
        )

        val splash = SplashOverlayView(this)
        splashOverlay = splash

        window.setBackgroundDrawable(ColorDrawable(0xFF000000.toInt()))
        val overlayLayer = FrameLayout(this)
        overlaysController = StandaloneOverlaysController(this, overlayLayer)

        root.addView(
            glView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(
            overlayLayer,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(
            splash,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        setContentView(root)
    }

    private fun readBundledIsVertical(): Boolean {
        return try {
            assets.open("$ASSET_PROJECT_DIR/project.json").bufferedReader().use { reader ->
                JSONObject(reader.readText()).optBoolean("isVertical", true)
            }
        } catch (_: Exception) {
            true
        }
    }

    private fun loadBundledScenes(): List<LoadedScene> {
        val projectsRoot = File(filesDir, EXTRACT_ROOT_DIR)
        val projectDir = File(projectsRoot, EXTRACT_PROJECT_NAME)
        ensureExtracted(projectDir)
        val rootHandle = Gdx.files?.absolute(projectsRoot.absolutePath) ?: FileHandle(projectsRoot)
        return SceneLoader.loadAll(rootHandle)
    }

    private fun ensureExtracted(targetDir: File) {
        val stampFile = File(targetDir, STAMP_FILE)
        val assetStamp = try {
            assets.open("$ASSET_PROJECT_DIR/$STAMP_FILE").bufferedReader().use { it.readText().trim() }
        } catch (_: Exception) {
            ""
        }
        val localStamp = if (stampFile.exists()) {
            try { stampFile.readText().trim() } catch (_: Exception) { "" }
        } else {
            ""
        }
        if (targetDir.isDirectory && assetStamp.isNotEmpty() && assetStamp == localStamp && File(targetDir, "project.json").exists()) {
            return
        }

        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        targetDir.mkdirs()
        copyAssetTree(ASSET_PROJECT_DIR, targetDir)
    }

    private fun copyAssetTree(assetPath: String, destDir: File) {
        val children = assets.list(assetPath) ?: return
        if (children.isEmpty()) {
            copyAssetFile(assetPath, destDir)
            return
        }
        destDir.mkdirs()
        for (name in children) {
            val childAsset = "$assetPath/$name"
            val childDest = File(destDir, name)
            val grandChildren = assets.list(childAsset)
            if (grandChildren != null && grandChildren.isNotEmpty()) {
                copyAssetTree(childAsset, childDest)
            } else {
                copyAssetFile(childAsset, childDest)
            }
        }
    }

    private fun copyAssetFile(assetPath: String, destFile: File) {
        destFile.parentFile?.mkdirs()
        assets.open(assetPath).use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output, bufferSize = 32 * 1024)
            }
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    override fun onResume() {
        super.onResume()
        applyForcedOrientation()
        overlaysController?.start()
    }

    override fun onPause() {
        overlaysController?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        overlaysController?.dispose()
        overlaysController = null
        super.onDestroy()
    }

    private fun applyForcedOrientation() {
        if (requestedOrientation != forcedOrientation) {
            requestedOrientation = forcedOrientation
        }
    }

    companion object {
        const val ASSET_PROJECT_DIR = "youblock_project"
        const val STAMP_FILE = "export_stamp.txt"
        private const val EXTRACT_ROOT_DIR = "youblock_standalone"
        private const val EXTRACT_PROJECT_NAME = "project"
    }
}

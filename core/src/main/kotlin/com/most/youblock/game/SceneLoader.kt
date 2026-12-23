package com.most.youblock.game

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader

/**
 * Объект сцены. Координаты (0,0) — центр экрана.
 * x, y, scale берутся из asset.json, если поля нет — объект стоит в (0,0) в масштабе 1.
 */
data class SceneObject(
    val name: String,
    val image: FileHandle?,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val z: Float = 0f
)

/** Сцена, готовая к показу. background — цвет фона в виде #RRGGBB (необязательно). */
data class LoadedScene(
    val projectName: String,
    val sceneName: String,
    val objects: List<SceneObject>,
    val background: String? = null,
    val isVertical: Boolean = true
)

/**
 * Читает структуру, которую создаёт приложение на телефоне:
 * YouBlockProject/<проект>/project.json
 * YouBlockProject/<проект>/scenes/<сцена>/scene.json
 * YouBlockProject/<проект>/scenes/<сцена>/assets/objects/<объект>/asset.json + image.png
 */
object SceneLoader {
    private val reader = JsonReader()

    fun loadAll(root: FileHandle): List<LoadedScene> {
        val result = mutableListOf<LoadedScene>()
        if (!root.isDirectory()) return result
        for (projectDir in root.list()) {
            if (!projectDir.isDirectory()) continue
            val scenesDir = projectDir.child("scenes")
            if (!scenesDir.isDirectory()) continue
            for (sceneDir in scenesDir.list()) {
                loadScene(sceneDir)?.let { result.add(it) }
            }
        }
        return result
    }

    fun loadScene(sceneDir: FileHandle): LoadedScene? {
        return try {
            if (!sceneDir.isDirectory()) return null

            val sceneMeta = sceneDir.child("scene.json")
            val sceneJson = if (sceneMeta.exists()) reader.parse(sceneMeta) else null
            val sceneName = sceneJson?.getString("name", sceneDir.name()) ?: sceneDir.name()
            val background = sceneJson?.getString("background", null)

            // sceneDir -> scenes -> project
            val projectDir = sceneDir.parent().parent()
            val projectMeta = projectDir.child("project.json")
            val projectJson = if (projectMeta.exists()) reader.parse(projectMeta) else null
            val projectName = projectJson?.getString("name", projectDir.name()) ?: projectDir.name()

            val isVertical = projectJson?.getBoolean("isVertical", true) ?: true
            LoadedScene(projectName, sceneName, loadObjects(sceneDir), background, isVertical)
        } catch (e: Exception) {
            null
        }
    }

    private fun loadObjects(sceneDir: FileHandle): List<SceneObject> {
        val objectsDir = sceneDir.child("assets").child("objects")
        if (!objectsDir.isDirectory()) return emptyList()
        return objectsDir.list()
            .filter { it.isDirectory() }
            .map { dir ->
                val meta = dir.child("asset.json")
                val json = if (meta.exists()) reader.parse(meta) else null
                SceneObject(
                    name = json?.getString("name", dir.name()) ?: dir.name(),
                    image = dir.child("image.png").takeIf { it.exists() },
                    x = json?.getFloat("x", 0f) ?: 0f,
                    y = json?.getFloat("y", 0f) ?: 0f,
                    scale = json?.getFloat("scale", 1f) ?: 1f,
                    z = json?.getFloat("z", 0f) ?: 0f
                )
            }
    }
}

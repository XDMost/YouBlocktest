package com.most.youblock.game

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader

/** Объект сцены: имя и картинка (может отсутствовать). */
data class SceneObject(val name: String, val image: FileHandle?)

/** Сцена, готовая к показу. */
data class LoadedScene(val projectName: String, val sceneName: String, val objects: List<SceneObject>)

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
            val sceneName = if (sceneMeta.exists()) {
                reader.parse(sceneMeta).getString("name", sceneDir.name())
            } else {
                sceneDir.name()
            }

            // sceneDir -> scenes -> project
            val projectDir = sceneDir.parent().parent()
            val projectMeta = projectDir.child("project.json")
            val projectName = if (projectMeta.exists()) {
                reader.parse(projectMeta).getString("name", projectDir.name())
            } else {
                projectDir.name()
            }

            LoadedScene(projectName, sceneName, loadObjects(sceneDir))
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
                val name = if (meta.exists()) {
                    reader.parse(meta).getString("name", dir.name())
                } else {
                    dir.name()
                }
                val image = dir.child("image.png").takeIf { it.exists() }
                SceneObject(name, image)
            }
    }
}

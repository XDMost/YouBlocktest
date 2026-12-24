package com.most.youblock.game

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader

/**
 * Объект сцены.
 * 2D: image — своя картинка или картинка выбранного спрайта.
 * 3D: modelFile — файл model.obj модели, modelTexture — её текстура (файл или спрайт).
 */
data class SceneObject(
    val name: String,
    val image: FileHandle?,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val z: Float = 0f,
    val modelFile: FileHandle? = null,
    val modelTexture: FileHandle? = null
)

data class LoadedScene(
    val projectName: String,
    val sceneName: String,
    val objects: List<SceneObject>,
    val background: String? = null,
    val isVertical: Boolean = true,
    val mode: String = "2d"
)

/** Читает структуру, которую создаёт приложение на телефоне. */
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
            val mode = sceneJson?.getString("mode", "2d") ?: "2d"

            // sceneDir -> scenes -> project
            val projectDir = sceneDir.parent().parent()
            val projectMeta = projectDir.child("project.json")
            val projectJson = if (projectMeta.exists()) reader.parse(projectMeta) else null
            val projectName = projectJson?.getString("name", projectDir.name()) ?: projectDir.name()
            val isVertical = projectJson?.getBoolean("isVertical", true) ?: true

            LoadedScene(projectName, sceneName, loadObjects(sceneDir, mode), background, isVertical, mode)
        } catch (e: Exception) {
            null
        }
    }

    private fun loadObjects(sceneDir: FileHandle, mode: String): List<SceneObject> {
        val objectsDir = sceneDir.child("assets").child("objects")
        if (!objectsDir.isDirectory()) return emptyList()
        return objectsDir.list()
            .filter { it.isDirectory() }
            .map { dir ->
                val meta = dir.child("asset.json")
                val json = if (meta.exists()) reader.parse(meta) else null
                val name = json?.getString("name", dir.name()) ?: dir.name()
                val spriteId = json?.getString("spriteId", "") ?: ""
                val modelId = json?.getString("modelId", "") ?: ""

                val own = dir.child("image.png").takeIf { it.exists() }
                val spriteImage = if (spriteId.isNotEmpty()) spriteImageOf(sceneDir, spriteId) else null

                val modelDir = if (modelId.isNotEmpty()) findById(sceneDir, "models", modelId) else null
                val ownObj = dir.list().firstOrNull { it.name().endsWith(".obj", ignoreCase = true) }
                val modelFile = ownObj ?: modelDir?.list()?.firstOrNull { it.name().endsWith(".obj", ignoreCase = true) }
                val modelTexture = textureOf(sceneDir, dir) ?: modelDir?.let { textureOf(sceneDir, it) }

                SceneObject(
                    name = name,
                    image = own ?: spriteImage,
                    x = json?.getFloat("x", 0f) ?: 0f,
                    y = json?.getFloat("y", 0f) ?: 0f,
                    scale = json?.getFloat("scale", 1f) ?: 1f,
                    z = json?.getFloat("z", 0f) ?: 0f,
                    modelFile = if (mode == "3d") modelFile else null,
                    modelTexture = if (mode == "3d") modelTexture else null
                )
            }
    }

    /** Текстура модели: сначала спрайт, потом файл texture.png. */
    private fun textureOf(sceneDir: FileHandle, modelDir: FileHandle): FileHandle? {
        val meta = modelDir.child("asset.json")
        val spriteId = if (meta.exists()) reader.parse(meta).getString("textureSpriteId", "") else ""
        if (spriteId.isNotEmpty()) {
            spriteImageOf(sceneDir, spriteId)?.let { return it }
        }
        return modelDir.child("texture.png").takeIf { it.exists() }
    }

    private fun spriteImageOf(sceneDir: FileHandle, spriteId: String): FileHandle? =
        findById(sceneDir, "sprites", spriteId)?.child("image.png")?.takeIf { it.exists() }

    private fun findById(sceneDir: FileHandle, type: String, id: String): FileHandle? {
        val dir = sceneDir.child("assets").child(type)
        if (!dir.isDirectory()) return null
        return dir.list().firstOrNull { d ->
            d.isDirectory() && d.child("asset.json").exists() &&
                reader.parse(d.child("asset.json")).getString("id", "") == id
        }
    }
}

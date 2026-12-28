package com.most.youblock.game

import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.JsonValue

/**
 * Объект сцены.
 * 2D: image — своя картинка или картинка выбранного спрайта.
 * 3D: modelFile — файл .obj модели, modelDir — папка с .obj/.mtl/текстурами,
 * modelTexture — явно заданная пользователем текстура (спрайт или texture.png).
 */
data class SceneCameraData(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 720f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val fov: Float = 53.1301f,
    val zoom: Float = 1f,
    val isCustom: Boolean = false
)

data class SceneScriptFile(
    val name: String,
    val bricks: List<RuntimeBrick> = emptyList(),
    val scriptsFilePath: String = ""
)

data class SceneObject(
    val name: String,
    val image: FileHandle?,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val id: String = "",
    val z: Float = 0f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val scaleZ: Float = 1f,
    val rotation2d: Float = 0f,
    val modelFile: FileHandle? = null,
    val modelTexture: FileHandle? = null,
    val modelDir: FileHandle? = null,
    val scripts: List<RuntimeBrick> = emptyList(),
    val looks: List<Pair<String, FileHandle>> = emptyList(),
    val modelLooks: List<Pair<String, FileHandle>> = emptyList(),
    val scriptsFilePath: String = "",
    val primitive: String = ""
)

data class LoadedScene(
    val projectName: String,
    val sceneName: String,
    val objects: List<SceneObject>,
    val background: String? = null,
    val isVertical: Boolean = true,
    val mode: String = "2d",
    val spritesByName: Map<String, FileHandle> = emptyMap(),
    val soundsByName: Map<String, FileHandle> = emptyMap(),
    val fontsByName: Map<String, FileHandle> = emptyMap(),
    val modelsByName: Map<String, SceneObject> = emptyMap(),
    val videosByName: Map<String, FileHandle> = emptyMap(),
    val camera: SceneCameraData? = null,
    val sceneScripts: List<SceneScriptFile> = emptyList()
)

/** Читает структуру, которую создаёт приложение на телефоне. */
object SceneLoader {
    private val reader = JsonReader()

    /** Быстро читает только ориентацию проекта (без полного сканирования сцены). */
    fun readIsVertical(sceneDir: FileHandle): Boolean {
        return try {
            val projectDir = sceneDir.parent().parent()
            val projectMeta = projectDir.child("project.json")
            if (projectMeta.exists()) {
                reader.parse(projectMeta)?.getBoolean("isVertical", true) ?: true
            } else {
                true
            }
        } catch (e: Exception) {
            true
        }
    }

    fun loadAll(root: FileHandle): List<LoadedScene> {
        val result = mutableListOf<LoadedScene>()
        if (!root.isDirectory) return result
        for (projectDir in root.list()) {
            if (!projectDir.isDirectory) continue
            val scenesDir = projectDir.child("scenes")
            if (!scenesDir.isDirectory) continue
            for (sceneDir in scenesDir.list()) {
                loadScene(sceneDir)?.let { result.add(it) }
            }
        }
        return result
    }

    fun loadScene(sceneDir: FileHandle): LoadedScene? {
        return try {
            if (!sceneDir.isDirectory) return null

            val sceneMeta = sceneDir.child("scene.json")
            val sceneJson = parseJsonSafe(sceneMeta)
            val sceneName = sceneJson?.getString("name", sceneDir.name()) ?: sceneDir.name()
            val background = sceneJson?.getString("background", null)
            val mode = sceneJson?.getString("mode", "2d") ?: "2d"

            // sceneDir -> scenes -> project
            val projectDir = sceneDir.parent().parent()
            val projectMeta = projectDir.child("project.json")
            val projectJson = parseJsonSafe(projectMeta)
            val projectName = projectJson?.getString("name", projectDir.name()) ?: projectDir.name()
            val isVertical = projectJson?.getBoolean("isVertical", true) ?: true

            val sharedProjectDir = projectDir?.takeIf { it.isDirectory }
            LoadedScene(
                projectName = projectName,
                sceneName = sceneName,
                objects = loadObjects(sceneDir, sharedProjectDir),
                background = background,
                isVertical = isVertical,
                mode = mode,
                spritesByName = loadNamedImages(sharedProjectDir, sceneDir, "sprites"),
                soundsByName = loadNamedMedia(sharedProjectDir, sceneDir, "sounds"),
                fontsByName = loadNamedFonts(sharedProjectDir, sceneDir),
                modelsByName = loadNamedModels(sharedProjectDir, sceneDir),
                videosByName = loadNamedMedia(sharedProjectDir, sceneDir, "video"),
                camera = loadCamera(sceneJson),
                sceneScripts = loadSceneScripts(sceneDir)
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun parseJsonSafe(file: FileHandle): JsonValue? =
        try {
            if (file.exists()) reader.parse(file) else null
        } catch (e: Exception) {
            null
        }

    /** Один проход по папке: кэшируем id -> (папка, json) чтобы не перечитывать диски в O(N*M). */
    private fun indexAssetsInto(
        rootDir: FileHandle,
        type: String,
        target: MutableMap<String, Pair<FileHandle, JsonValue?>>
    ) {
        val dir = rootDir.child("assets").child(type)
        if (!dir.isDirectory) return
        for (entry in dir.list()) {
            if (!entry.isDirectory) continue
            val json = parseJsonSafe(entry.child("asset.json"))
            val id = json?.getString("id", "") ?: ""
            if (id.isNotEmpty()) target[id] = entry to json
        }
    }

    /** Объединяет устаревшие ресурсы сцены с общими ресурсами проекта (общие имеют приоритет при совпадении id). */
    private fun indexSharedAssets(
        projectDir: FileHandle?,
        sceneDir: FileHandle,
        type: String
    ): Map<String, Pair<FileHandle, JsonValue?>> {
        val map = HashMap<String, Pair<FileHandle, JsonValue?>>()
        indexAssetsInto(sceneDir, type, map)
        if (projectDir != null && projectDir.path() != sceneDir.path()) {
            indexAssetsInto(projectDir, type, map)
        }
        return map
    }

    private fun loadObjects(sceneDir: FileHandle, projectDir: FileHandle?): List<SceneObject> {
        val objectsDir = sceneDir.child("assets").child("objects")
        if (!objectsDir.isDirectory) return emptyList()

        val sprites = indexSharedAssets(projectDir, sceneDir, "sprites")
        val models = indexSharedAssets(projectDir, sceneDir, "models")

        return objectsDir.list()
            .filter { it.isDirectory }
            .map { dir ->
                val json = parseJsonSafe(dir.child("asset.json"))
                val name = json?.getString("name", dir.name()) ?: dir.name()
                val spriteId = json?.getString("spriteId", "") ?: ""
                val modelId = json?.getString("modelId", "") ?: ""

                val ownImage = dir.child("image.png").takeIf { it.exists() }
                val looks = loadLooks(dir)
                val firstLookImage = looks.firstOrNull()?.second
                val spriteImage = if (spriteId.isNotEmpty()) spriteImageOf(sprites, spriteId) else null

                val modelEntry = if (modelId.isNotEmpty()) models[modelId] else null
                val modelLibDir = modelEntry?.first
                val modelLibJson = modelEntry?.second

                val ownModel = findModelFile(dir)
                val libModel = modelLibDir?.let { findModelFile(it) }
                val modelFile = ownModel ?: libModel
                val resolvedModelDir = when {
                    ownModel != null -> dir
                    libModel != null -> modelLibDir
                    else -> null
                }

                // Явная пользовательская текстура (объекта или модели): спрайт или texture.png
                val explicitTexture = explicitTextureOf(sprites, dir, json)
                    ?: modelLibDir?.let { explicitTextureOf(sprites, it, modelLibJson) }

                val modelLooks = loadModelLooks(dir, models, ownModel)
                val objId = json?.getString("id", dir.name()) ?: dir.name()
                SceneObject(
                    name = name,
                    image = firstLookImage ?: ownImage ?: spriteImage,
                    x = json?.getFloat("x", 0f) ?: 0f,
                    y = json?.getFloat("y", 0f) ?: 0f,
                    scale = json?.getFloat("scale", 1f) ?: 1f,
                    id = objId,
                    z = json?.getFloat("z", 0f) ?: 0f,
                    rotX = json?.getFloat("rotX", 0f) ?: 0f,
                    rotY = json?.getFloat("rotY", 0f) ?: 0f,
                    rotZ = json?.getFloat("rotZ", 0f) ?: 0f,
                    scaleX = json?.getFloat("scaleX", 1f) ?: 1f,
                    scaleY = json?.getFloat("scaleY", 1f) ?: 1f,
                    scaleZ = json?.getFloat("scaleZ", 1f) ?: 1f,
                    rotation2d = json?.getFloat("rotation", 0f) ?: 0f,
                    modelFile = modelFile,
                    modelTexture = explicitTexture,
                    modelDir = resolvedModelDir,
                    scripts = loadScripts(dir),
                    looks = looks,
                    modelLooks = modelLooks,
                    scriptsFilePath = dir.child("scripts.json").file().absolutePath,
                    primitive = json?.getString("primitive", "") ?: ""
                )
            }
    }

    private fun loadCamera(sceneJson: JsonValue?): SceneCameraData? {
        val cam = sceneJson?.get("camera") ?: return null
        return SceneCameraData(
            x = cam.getFloat("x", 0f),
            y = cam.getFloat("y", 0f),
            z = cam.getFloat("z", 720f),
            rotX = cam.getFloat("rotX", 0f),
            rotY = cam.getFloat("rotY", 0f),
            rotZ = cam.getFloat("rotZ", 0f),
            fov = cam.getFloat("fov", 53.1301f).coerceIn(15f, 120f),
            zoom = cam.getFloat("zoom", 1f).coerceIn(0.1f, 10f),
            isCustom = cam.getBoolean("isCustom", true)
        )
    }

    private fun loadSceneScripts(sceneDir: FileHandle): List<SceneScriptFile> {
        val scriptsDir = sceneDir.child("assets").child("scripts")
        if (!scriptsDir.isDirectory) return emptyList()
        val result = ArrayList<SceneScriptFile>()
        for (dir in scriptsDir.list()) {
            if (!dir.isDirectory) continue
            val json = parseJsonSafe(dir.child("asset.json"))
            val name = json?.getString("name", dir.name()) ?: dir.name()
            val bricks = loadScripts(dir)
            if (bricks.isNotEmpty()) {
                result.add(
                    SceneScriptFile(
                        name = name,
                        bricks = bricks,
                        scriptsFilePath = dir.child("scripts.json").file().absolutePath
                    )
                )
            }
        }
        return result
    }

    private fun loadScripts(objectDir: FileHandle): List<RuntimeBrick> {
        val scriptsFile = objectDir.child("scripts.json")
        if (!scriptsFile.exists()) return emptyList()
        val root = parseJsonSafe(scriptsFile) ?: return emptyList()
        val blocks = root.get("blocks") ?: return emptyList()
        if (!blocks.isArray) return emptyList()
        val result = ArrayList<RuntimeBrick>(blocks.size)
        var entry = blocks.child
        while (entry != null) {
            val typeId = entry.getString("typeId", "")
            if (typeId.isNotEmpty()) {
                val brickId = entry.getString("id", "")
                val paramsMap = HashMap<String, String>()
                val paramsNode = entry.get("params")
                var p = paramsNode?.child
                while (p != null) {
                    paramsMap[p.name] = p.asString() ?: ""
                    p = p.next
                }
                val frozen = entry.getBoolean("frozen", false)
                result.add(RuntimeBrick(typeId = typeId, params = paramsMap, frozen = frozen, id = brickId))
            }
            entry = entry.next
        }
        return result
    }

    private fun collectNamedImages(
        rootDir: FileHandle,
        type: String,
        map: MutableMap<String, FileHandle>
    ) {
        val parent = rootDir.child("assets").child(type)
        if (!parent.isDirectory) return
        for (dir in parent.list()) {
            if (!dir.isDirectory) continue
            val img = dir.child("image.png").takeIf { it.exists() } ?: continue
            val json = parseJsonSafe(dir.child("asset.json"))
            val name = json?.getString("name", dir.name()) ?: dir.name()
            map[name] = img
        }
    }

    private fun loadNamedImages(
        projectDir: FileHandle?,
        sceneDir: FileHandle,
        type: String
    ): Map<String, FileHandle> {
        val map = LinkedHashMap<String, FileHandle>()
        collectNamedImages(sceneDir, type, map)
        if (projectDir != null && projectDir.path() != sceneDir.path()) {
            collectNamedImages(projectDir, type, map)
        }
        return map
    }

    private fun loadLooks(objectDir: FileHandle): List<Pair<String, FileHandle>> {
        val metaFile = objectDir.child("looks.json")
        if (!metaFile.exists()) return emptyList()
        val root = parseJsonSafe(metaFile) ?: return emptyList()
        val arr = root.get("looks") ?: return emptyList()
        if (!arr.isArray) return emptyList()
        val looksDir = objectDir.child("looks")
        if (!looksDir.isDirectory) return emptyList()
        val result = ArrayList<Pair<String, FileHandle>>(arr.size)
        var entry = arr.child
        while (entry != null) {
            val name = entry.getString("name", "").trim()
            val fileName = entry.getString("file", "").trim()
            if (fileName.isNotEmpty()) {
                val f = looksDir.child(fileName)
                if (f.exists() && f.length() > 0) {
                    result.add(name.ifEmpty { fileName } to f)
                }
            }
            entry = entry.next
        }
        return result
    }

    private fun loadModelLooks(
        objectDir: FileHandle,
        models: Map<String, Pair<FileHandle, JsonValue?>>,
        ownModel: FileHandle?
    ): List<Pair<String, FileHandle>> {
        val metaFile = objectDir.child("looks.json")
        if (!metaFile.exists()) return emptyList()
        val root = parseJsonSafe(metaFile) ?: return emptyList()
        val arr = root.get("looks") ?: return emptyList()
        if (!arr.isArray) return emptyList()
        val result = ArrayList<Pair<String, FileHandle>>(arr.size)
        var entry = arr.child
        while (entry != null) {
            val name = entry.getString("name", "").trim()
            val modelId = entry.getString("modelId", "").trim()
            if (modelId.isNotEmpty()) {
                val resolved = if (modelId == "__own__") {
                    ownModel
                } else {
                    models[modelId]?.first?.let { findModelFile(it) }
                }
                if (resolved != null && resolved.exists()) {
                    result.add(name.ifEmpty { resolved.nameWithoutExtension() } to resolved)
                }
            }
            entry = entry.next
        }
        return result
    }

    private fun collectNamedFonts(rootDir: FileHandle, map: MutableMap<String, FileHandle>) {
        val parent = rootDir.child("assets").child("fonts")
        if (!parent.isDirectory) return
        for (dir in parent.list()) {
            if (!dir.isDirectory) continue
            val fontFile = dir.list().firstOrNull { f ->
                !f.isDirectory && f.length() > 0 && (
                    f.name().endsWith(".ttf", ignoreCase = true) ||
                        f.name().endsWith(".otf", ignoreCase = true)
                    )
            } ?: continue
            val json = parseJsonSafe(dir.child("asset.json"))
            val name = json?.getString("name", dir.name()) ?: dir.name()
            map[name] = fontFile
        }
    }

    private fun loadNamedFonts(projectDir: FileHandle?, sceneDir: FileHandle): Map<String, FileHandle> {
        val map = LinkedHashMap<String, FileHandle>()
        collectNamedFonts(sceneDir, map)
        if (projectDir != null && projectDir.path() != sceneDir.path()) {
            collectNamedFonts(projectDir, map)
        }
        return map
    }

    private fun collectNamedMedia(
        rootDir: FileHandle,
        type: String,
        map: MutableMap<String, FileHandle>
    ) {
        val parent = rootDir.child("assets").child(type)
        if (!parent.isDirectory) return
        for (dir in parent.list()) {
            if (!dir.isDirectory) continue
            val media = dir.list().firstOrNull { f ->
                !f.isDirectory && f.name() != "asset.json" && f.length() > 0
            } ?: continue
            val json = parseJsonSafe(dir.child("asset.json"))
            val name = json?.getString("name", dir.name()) ?: dir.name()
            map[name] = media
        }
    }

    private fun loadNamedMedia(
        projectDir: FileHandle?,
        sceneDir: FileHandle,
        type: String
    ): Map<String, FileHandle> {
        val map = LinkedHashMap<String, FileHandle>()
        collectNamedMedia(sceneDir, type, map)
        if (projectDir != null && projectDir.path() != sceneDir.path()) {
            collectNamedMedia(projectDir, type, map)
        }
        return map
    }

    private fun collectNamedModels(
        rootDir: FileHandle,
        sprites: Map<String, Pair<FileHandle, JsonValue?>>,
        map: MutableMap<String, SceneObject>
    ) {
        val parent = rootDir.child("assets").child("models")
        if (!parent.isDirectory) return
        for (dir in parent.list()) {
            if (!dir.isDirectory) continue
            val modelFile = findModelFile(dir) ?: continue
            val json = parseJsonSafe(dir.child("asset.json"))
            val name = json?.getString("name", dir.name()) ?: dir.name()
            val explicitTexture = explicitTextureOf(sprites, dir, json)
            map[name] = SceneObject(
                name = name,
                image = null,
                modelFile = modelFile,
                modelTexture = explicitTexture,
                modelDir = dir
            )
        }
    }

    private fun loadNamedModels(projectDir: FileHandle?, sceneDir: FileHandle): Map<String, SceneObject> {
        val sprites = indexSharedAssets(projectDir, sceneDir, "sprites")
        val map = LinkedHashMap<String, SceneObject>()
        collectNamedModels(sceneDir, sprites, map)
        if (projectDir != null && projectDir.path() != sceneDir.path()) {
            collectNamedModels(projectDir, sprites, map)
        }
        return map
    }

    private fun findModelFile(dir: FileHandle): FileHandle? {
        val files = dir.list().filter { !it.isDirectory }
        return files.firstOrNull { it.name().endsWith(".glb", ignoreCase = true) }
            ?: files.firstOrNull { it.name().endsWith(".gltf", ignoreCase = true) }
            ?: files.firstOrNull { it.name().endsWith(".g3db", ignoreCase = true) }
            ?: files.firstOrNull { it.name().endsWith(".g3dj", ignoreCase = true) }
            ?: files.firstOrNull { it.name().endsWith(".obj", ignoreCase = true) }
    }

    /** Явно назначенная пользователем текстура: сначала выбранный спрайт, затем texture.png. */
    private fun explicitTextureOf(
        sprites: Map<String, Pair<FileHandle, JsonValue?>>,
        dir: FileHandle,
        json: JsonValue?
    ): FileHandle? {
        val spriteId = json?.getString("textureSpriteId", "") ?: ""
        if (spriteId.isNotEmpty()) {
            spriteImageOf(sprites, spriteId)?.let { return it }
        }
        return dir.child("texture.png").takeIf { it.exists() }
    }

    private fun spriteImageOf(
        sprites: Map<String, Pair<FileHandle, JsonValue?>>,
        spriteId: String
    ): FileHandle? =
        sprites[spriteId]?.first?.child("image.png")?.takeIf { it.exists() }
}

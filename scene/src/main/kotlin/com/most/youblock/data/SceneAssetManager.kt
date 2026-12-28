package com.most.youblock

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.round

data class SceneAsset(
    val id: String,
    val name: String,
    val imagePath: String?,
    val createdAt: Long,
    val primitive: String? = null
)

data class ObjectTransformData(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotX: Float = 0f,
    val rotY: Float = 0f,
    val rotZ: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val scaleZ: Float = 1f,
    val rotation2d: Float = 0f,
    val layer: Int = 0
)

data class ScriptBlockSaveSpec(
    val scriptsFilePath: String,
    val blockId: String,
    val blockIndex: Int,
    val blockType: String,
    val targetName: String,
    val current: ObjectTransformData,
    val initial: ObjectTransformData
)

data class UiBlockSaveSpec(
    val scriptsFilePath: String,
    val blockId: String,
    val blockIndex: Int,
    val blockType: String,
    val targetName: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val size: Float,
    val initX: Float,
    val initY: Float,
    val initW: Float,
    val initH: Float,
    val initSize: Float
)

data class SceneCameraConfig(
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

object SceneAssetManager {
    private const val TAG = "SceneAssetManager"
    private const val ASSETS_DIR = "assets"
    private const val ASSET_META = "asset.json"
    private const val SCENE_META = "scene.json"
    private const val IMAGE_FILE = "image.png"
    private const val FONT_FILE = "font.ttf"
    private const val MODEL_FILE = "model.obj"
    private const val TEXTURE_FILE = "texture.png"

    const val TYPE_OBJECTS = "objects"
    const val TYPE_SCRIPTS = "scripts"
    const val TYPE_SPRITES = "sprites"
    const val TYPE_FONTS = "fonts"
    const val TYPE_SOUNDS = "sounds"
    const val TYPE_VIDEO = "video"
    const val TYPE_MODELS = "models"

    val SHARED_TYPES = setOf(TYPE_SPRITES, TYPE_FONTS, TYPE_SOUNDS, TYPE_VIDEO, TYPE_MODELS)

    fun isSharedType(type: String): Boolean = type in SHARED_TYPES

    /** Корневая папка проекта для папки сцены (<project>/scenes/<scene>). */
    fun projectDirForScene(sceneDir: File): File? =
        sceneDir.parentFile?.takeIf { it.name == "scenes" }?.parentFile?.takeIf { it.isDirectory }
            ?: sceneDir.parentFile?.parentFile?.takeIf { it.isDirectory && File(it, "project.json").exists() }

    private fun typeDir(sceneDir: File, type: String): File =
        File(File(sceneDir, ASSETS_DIR), type)

    private fun sanitize(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "untitled" }

    private fun uniqueDir(parent: File, baseName: String): File {
        val safe = sanitize(baseName)
        var candidate = File(parent, safe)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "$safe ($counter)")
            counter++
        }
        return candidate
    }

    private fun readMeta(dir: File): JSONObject? =
        try {
            JSONObject(File(dir, ASSET_META).readText())
        } catch (e: Exception) {
            null
        }

    private fun writeMeta(dir: File, obj: JSONObject): Boolean =
        try {
            File(dir, ASSET_META).writeText(obj.toString())
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error writing asset meta", e)
            false
        }

    private fun findById(sceneDir: File, type: String, id: String): File? {
        val dirs = typeDir(sceneDir, type).listFiles { f -> f.isDirectory } ?: return null
        return dirs.firstOrNull { readMeta(it)?.optString("id") == id }
    }

    /** Возвращает папку конкретного ресурса (например, для хранения scripts.json внутри объекта). */
    fun getAssetDir(sceneDir: File, type: String, id: String): File? =
        findById(sceneDir, type, id)

    private fun isInside(child: File, parent: File): Boolean =
        try {
            child.canonicalPath.startsWith(parent.canonicalPath + File.separator)
        } catch (e: Exception) {
            false
        }

    // Имя файла внутри папки объекта зависит от типа; для звука и видео сохраняем реальное расширение
    private fun fileNameFor(context: Context, type: String, uri: Uri): String {
        val mimeExt = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(context.contentResolver.getType(uri))
            ?.lowercase()
        val nameExt = displayName(context, uri)
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it.isNotBlank() && it.length <= 5 && it.all { ch -> ch.isLetterOrDigit() } }
        val rawExt = when {
            !mimeExt.isNullOrBlank() && mimeExt != "bin" -> mimeExt
            !nameExt.isNullOrBlank() -> nameExt
            type == TYPE_SOUNDS -> "mp3"
            else -> "bin"
        }
        val ext = when (rawExt) {
            "mpga" -> "mp3"
            "oga" -> "ogg"
            "x-wav" -> "wav"
            "x-m4a" -> "m4a"
            else -> rawExt
        }
        return when (type) {
            TYPE_FONTS -> FONT_FILE
            TYPE_SOUNDS -> "sound.$ext"
            TYPE_VIDEO -> "video.$ext"
            TYPE_MODELS -> MODEL_FILE
            else -> IMAGE_FILE
        }
    }

    /** Объект, который ссылается на другой ресурс (модель или спрайт), без копирования файла. */
    fun addRef(sceneDir: File, type: String, name: String, key: String, value: String): Boolean {
        if (isNameTaken(sceneDir, type, name)) return false
        val parent = typeDir(sceneDir, type)
        if (!parent.exists() && !parent.mkdirs()) return false
        val dir = uniqueDir(parent, name)
        if (!dir.mkdirs()) return false
        return writeMeta(dir, JSONObject().apply {
            put("id", UUID.randomUUID().toString())
            put("name", name)
            put("createdAt", System.currentTimeMillis())
            put(key, value)
        })
    }

    /** Создаёт объект-фигуру (square, circle, triangle, cylinder) без внешнего файла. */
    fun addPrimitive(sceneDir: File, name: String, shape: String): Boolean {
        val clean = name.trim()
        if (clean.isEmpty() || isNameTaken(sceneDir, TYPE_OBJECTS, clean)) return false
        val parent = typeDir(sceneDir, TYPE_OBJECTS)
        if (!parent.exists() && !parent.mkdirs()) return false
        val dir = uniqueDir(parent, clean)
        if (!dir.mkdirs()) return false
        return writeMeta(dir, JSONObject().apply {
            put("id", UUID.randomUUID().toString())
            put("name", clean)
            put("createdAt", System.currentTimeMillis())
            put("primitive", shape.trim().lowercase())
        })
    }

    /** Меняет ссылку у ресурса; value = null снимает ссылку. */
    fun setRef(sceneDir: File, type: String, id: String, key: String, value: String?): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        val obj = readMeta(dir) ?: return false
        if (value == null) obj.remove(key) else obj.put(key, value)
        return writeMeta(dir, obj)
    }

    /** Текстура модели из файла: копируется и при необходимости конвертируется в PNG для libGDX. */
    fun setTextureFile(context: Context, sceneDir: File, modelId: String, uri: Uri): Boolean =
        setTextureFileFor(context, sceneDir, TYPE_MODELS, modelId, uri)

    /** Текстура модели из спрайтов: файл не копируется, хранится только ссылка. */
    fun setTextureSprite(sceneDir: File, modelId: String, spriteId: String): Boolean =
        setTextureSpriteFor(sceneDir, TYPE_MODELS, modelId, spriteId)

    /** Текстура у ресурса (объекта или модели) из файла. */
    fun setTextureFileFor(context: Context, sceneDir: File, type: String, id: String, uri: Uri): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        return try {
            val saved = saveNormalizedTexture(context, uri, File(dir, TEXTURE_FILE))
            if (!saved) return false
            setRef(sceneDir, type, id, "textureSpriteId", null)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving texture", e)
            false
        }
    }

    /** Текстура у ресурса (объекта или модели) из спрайта: только ссылка. */
    fun setTextureSpriteFor(sceneDir: File, type: String, id: String, spriteId: String): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        File(dir, TEXTURE_FILE).delete()
        return setRef(sceneDir, type, id, "textureSpriteId", spriteId)
    }

    /** Есть ли у ресурса текстура (файл или ссылка на спрайт). */
    fun hasTexture(sceneDir: File, type: String, id: String): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        return File(dir, TEXTURE_FILE).exists() || readMeta(dir)?.has("textureSpriteId") == true
    }

    /** Удаляет текстуру: файл и ссылку на спрайт. */
    fun removeTexture(sceneDir: File, type: String, id: String): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        File(dir, TEXTURE_FILE).delete()
        return setRef(sceneDir, type, id, "textureSpriteId", null)
    }

    fun findSpriteImage(sceneDir: File, spriteId: String): String? {
        val projectDir = projectDirForScene(sceneDir)
        val dir = projectDir?.let { findById(it, TYPE_SPRITES, spriteId) }
            ?: findById(sceneDir, TYPE_SPRITES, spriteId)
            ?: return null
        return File(dir, IMAGE_FILE).takeIf { it.exists() }?.absolutePath
    }

    /** Возвращает корневую папку (projectDir или sceneDir), в которой лежит ресурс с заданным id. */
    fun findSharedOwnerDir(projectDir: File?, sceneDir: File?, type: String, id: String): File? {
        if (projectDir != null && findById(projectDir, type, id) != null) return projectDir
        if (sceneDir != null && findById(sceneDir, type, id) != null) return sceneDir
        return null
    }

    /**
     * Загружает общие ресурсы проекта (sprites, sounds, fonts, video, models),
     * объединяя <projectDir>/assets/<type> с устаревшими ресурсами конкретной сцены <sceneDir>/assets/<type>.
     */
    fun loadShared(projectDir: File?, sceneDir: File?, type: String): List<SceneAsset> {
        val merged = LinkedHashMap<String, SceneAsset>()
        if (sceneDir != null) {
            for (item in load(sceneDir, type)) {
                merged[item.id] = item
            }
        }
        if (projectDir != null && projectDir != sceneDir) {
            for (item in load(projectDir, type)) {
                merged[item.id] = item
            }
        }
        return merged.values.sortedBy { it.createdAt }
    }

    /**
     * Сохраняет изображение как PNG с безопасным ограничением размера (до 1024px),
     * чтобы libGDX стабильно читал WebP/JPG/BMP/HEIF и не зависал от 4K-текстур.
     */
    private fun saveNormalizedTexture(context: Context, uri: Uri, target: File, maxSide: Int = 1024): Boolean {
        val resolver = context.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            ?: return false

        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) {
            // Если не удалось прочитать размеры, копируем исходный файл напрямую
            resolver.openInputStream(uri)?.use { src ->
                FileOutputStream(target).use { out -> src.copyTo(out) }
            } ?: return false
            return target.exists() && target.length() > 0
        }

        var sample = 1
        while (maxOf(srcW / sample, srcH / sample) > maxSide * 2) sample *= 2

        val decodeOpts = android.graphics.BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return false

        val side = maxOf(decoded.width, decoded.height)
        val finalBitmap = if (side > maxSide) {
            val scale = maxSide.toFloat() / side
            val w = (decoded.width * scale).toInt().coerceAtLeast(1)
            val h = (decoded.height * scale).toInt().coerceAtLeast(1)
            android.graphics.Bitmap.createScaledBitmap(decoded, w, h, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val isJpeg = target.name.endsWith(".jpg", ignoreCase = true) ||
            target.name.endsWith(".jpeg", ignoreCase = true)
        val format = if (isJpeg) {
            android.graphics.Bitmap.CompressFormat.JPEG
        } else {
            android.graphics.Bitmap.CompressFormat.PNG
        }
        return try {
            FileOutputStream(target).use { out ->
                finalBitmap.compress(format, 92, out)
            }
            target.exists() && target.length() > 0
        } finally {
            finalBitmap.recycle()
        }
    }

    private fun isImageToConvert(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext == "webp" || ext == "bmp" || ext == "gif" || ext == "heic" || ext == "heif"
    }

    private fun isSupportedImage(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext == "png" || ext == "jpg" || ext == "jpeg" || isImageToConvert(fileName)
    }

    private fun copyModelFile(context: Context, uri: Uri, dir: File, rawName: String): String? {
        val safeName = sanitize(rawName)
        return if (isImageToConvert(safeName)) {
            val pngName = safeName.substringBeforeLast('.') + ".png"
            val target = File(dir, pngName)
            if (saveNormalizedTexture(context, uri, target)) pngName else null
        } else {
            val target = File(dir, safeName)
            if (isSupportedImage(safeName)) {
                val ok = saveNormalizedTexture(context, uri, target)
                if (ok) safeName else null
            } else {
                val input = context.contentResolver.openInputStream(uri) ?: return null
                input.use { src -> FileOutputStream(target).use { out -> src.copyTo(out) } }
                safeName
            }
        }
    }

    private fun isModelFile(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".obj") ||
            lower.endsWith(".glb") ||
            lower.endsWith(".gltf") ||
            lower.endsWith(".g3db") ||
            lower.endsWith(".g3dj")
    }

    /**
     * Импорт 3D файлов (obj, mtl, glb, gltf, bin, g3db, g3dj, текстуры) в папку type:
     * TYPE_MODELS — библиотека моделей, TYPE_OBJECTS — файлы самого объекта.
     * Возвращает id новой записи или null.
     */
    fun addModel(context: Context, sceneDir: File, name: String, uris: List<Uri>, type: String = TYPE_MODELS): String? {
        if (isNameTaken(sceneDir, type, name)) return null
        val parent = typeDir(sceneDir, type)
        if (!parent.exists() && !parent.mkdirs()) return null
        val dir = uniqueDir(parent, name)
        if (!dir.mkdirs()) return null
        return try {
            var hasModel = false
            for (uri in uris) {
                val fileName = displayName(context, uri) ?: continue
                val savedName = copyModelFile(context, uri, dir, fileName) ?: continue
                if (isModelFile(savedName)) hasModel = true
            }
            if (!hasModel) {
                dir.deleteRecursively()
                return null
            }
            val id = UUID.randomUUID().toString()
            val saved = writeMeta(dir, JSONObject().apply {
                put("id", id)
                put("name", name)
                put("createdAt", System.currentTimeMillis())
            })
            if (saved) id else null
        } catch (e: Exception) {
            Log.e(TAG, "Error adding model", e)
            dir.deleteRecursively()
            null
        }
    }

    private fun displayName(context: Context, uri: Uri): String? {
        val fromQuery = try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (e: Exception) {
            null
        }
        return fromQuery?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
    }

    fun isNameTaken(sceneDir: File, type: String, name: String, excludeId: String? = null): Boolean {
        val dirs = typeDir(sceneDir, type).listFiles { f -> f.isDirectory } ?: return false
        return dirs.any { dir ->
            val obj = readMeta(dir) ?: return@any false
            obj.optString("id") != excludeId &&
                obj.optString("name").equals(name.trim(), ignoreCase = true)
        }
    }

    private fun uniqueName(base: String, taken: (String) -> Boolean): String {
        if (!taken(base)) return base
        var i = 2
        while (taken("$base $i")) i++
        return "$base $i"
    }

    fun load(sceneDir: File, type: String): List<SceneAsset> {
        val dirs = typeDir(sceneDir, type).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val obj = readMeta(dir) ?: return@mapNotNull null
            SceneAsset(
                id = obj.optString("id", dir.name),
                name = obj.optString("name", dir.name),
                imagePath = dir.listFiles { f -> f.isFile && f.name != ASSET_META && f.length() > 0 }
                    ?.firstOrNull()?.absolutePath
                    ?: obj.optString("spriteId", "").takeIf { it.isNotEmpty() }?.let { findSpriteImage(sceneDir, it) },
                createdAt = obj.optLong("createdAt", dir.lastModified()),
                primitive = obj.optString("primitive", "").takeIf { it.isNotBlank() }
            )
        }.sortedBy { it.createdAt }
    }

    fun add(context: Context, sceneDir: File, type: String, name: String, imageUri: Uri): Boolean {
        if (isNameTaken(sceneDir, type, name)) return false
        val parent = typeDir(sceneDir, type)
        if (!parent.exists() && !parent.mkdirs()) return false
        val dir = uniqueDir(parent, name)
        if (!dir.mkdirs()) return false

        return try {
            val input = context.contentResolver.openInputStream(imageUri)
            if (input == null) {
                dir.deleteRecursively()
                return false
            }
            input.use { src ->
                FileOutputStream(File(dir, fileNameFor(context, type, imageUri))).use { out -> src.copyTo(out) }
            }
            writeMeta(dir, JSONObject().apply {
                put("id", UUID.randomUUID().toString())
                put("name", name)
                put("createdAt", System.currentTimeMillis())
            })
        } catch (e: Exception) {
            Log.e(TAG, "Error adding asset", e)
            dir.deleteRecursively()
            false
        }
    }

    fun rename(sceneDir: File, type: String, id: String, newName: String): Boolean {
        if (isNameTaken(sceneDir, type, newName, id)) return false
        val dir = findById(sceneDir, type, id) ?: return false
        val obj = readMeta(dir) ?: return false
        obj.put("name", newName)
        return writeMeta(dir, obj)
    }

    /**
     * Заменяет файлы модели новыми. id и имя остаются, поэтому объекты, которые ссылаются
     * на модель, начинают показывать новую. Текстура модели (texture.png) сохраняется.
     */
    fun replaceModelFiles(context: Context, sceneDir: File, modelId: String, uris: List<Uri>): Boolean {
        val dir = findById(sceneDir, TYPE_MODELS, modelId) ?: return false
        dir.listFiles()
            ?.filter { it.isFile && it.name != ASSET_META && it.name != TEXTURE_FILE }
            ?.forEach { it.delete() }
        var hasModel = false
        return try {
            for (uri in uris) {
                val fileName = displayName(context, uri) ?: continue
                val savedName = copyModelFile(context, uri, dir, fileName) ?: continue
                if (isModelFile(savedName)) hasModel = true
            }
            hasModel
        } catch (e: Exception) {
            Log.e(TAG, "Error replacing model", e)
            false
        }
    }

    /** Имена объектов, которые ссылаются на модель из библиотеки внутри одной сцены. */
    fun objectsUsingModel(sceneDir: File, modelId: String): List<String> {
        val dirs = typeDir(sceneDir, TYPE_OBJECTS).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { d ->
            readMeta(d)?.takeIf { it.optString("modelId") == modelId }?.optString("name", d.name)
        }
    }

    /** Имена объектов во всех сценах проекта, которые ссылаются на общую модель. */
    fun objectsUsingModelInProject(projectDir: File, modelId: String): List<String> {
        val scenesDir = File(projectDir, "scenes")
        val sceneFolders = scenesDir.listFiles { f -> f.isDirectory } ?: return emptyList()
        val result = ArrayList<String>()
        for (sDir in sceneFolders) {
            val sceneName = try {
                val meta = File(sDir, SCENE_META)
                if (meta.exists()) JSONObject(meta.readText()).optString("name", sDir.name) else sDir.name
            } catch (_: Exception) {
                sDir.name
            }
            val names = objectsUsingModel(sDir, modelId)
            for (objName in names) {
                result.add("$objName ($sceneName)")
            }
        }
        return result
    }

    /** Есть ли объекты во всех сценах проекта, которые ссылаются на общую модель. */
    fun isModelUsedInProject(projectDir: File, modelId: String): Boolean {
        val scenesDir = File(projectDir, "scenes")
        val sceneFolders = scenesDir.listFiles { f -> f.isDirectory } ?: return false
        return sceneFolders.any { isModelUsed(it, modelId) }
    }

    /** Есть ли объекты, которые ссылаются на модель из библиотеки. */
    fun isModelUsed(sceneDir: File, modelId: String): Boolean {
        val dirs = typeDir(sceneDir, TYPE_OBJECTS).listFiles { f -> f.isDirectory } ?: return false
        return dirs.any { readMeta(it)?.optString("modelId") == modelId }
    }

    fun delete(sceneDir: File, type: String, id: String): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        // Модель из библиотеки, на которую есть ссылки, не удаляем: объекты перестанут её показывать
        if (type == TYPE_MODELS && isModelUsed(sceneDir, id)) return false
        val parent = typeDir(sceneDir, type)
        return isInside(dir, parent) && dir.deleteRecursively()
    }

    /** Удаляет общий ресурс (или устаревший ресурс сцены), проверяя использование 3D-модели во всём проекте. */
    fun deleteShared(projectDir: File?, sceneDir: File?, type: String, id: String): Boolean {
        val owner = findSharedOwnerDir(projectDir, sceneDir, type, id) ?: return false
        if (type == TYPE_MODELS) {
            val used = if (projectDir != null && owner == projectDir) {
                isModelUsedInProject(projectDir, id)
            } else {
                isModelUsed(owner, id)
            }
            if (used) return false
        }
        val dir = findById(owner, type, id) ?: return false
        val parent = typeDir(owner, type)
        return isInside(dir, parent) && dir.deleteRecursively()
    }

    fun copy(sceneDir: File, type: String, id: String, newName: String): Boolean {
        val src = findById(sceneDir, type, id) ?: return false
        val parent = typeDir(sceneDir, type)
        val finalName = uniqueName(newName) { isNameTaken(sceneDir, type, it) }
        val dst = uniqueDir(parent, finalName)
        return try {
            src.copyRecursively(dst, overwrite = false)
            val obj = readMeta(dst) ?: JSONObject()
            obj.put("id", UUID.randomUUID().toString())
            obj.put("name", finalName)
            obj.put("createdAt", System.currentTimeMillis())
            writeMeta(dst, obj)
        } catch (e: Exception) {
            Log.e(TAG, "Error copying asset", e)
            if (isInside(dst, parent)) dst.deleteRecursively()
            false
        }
    }
    /** Создаёт новый отдельный файл скрипта в папке assets/scripts/. */
    fun addScript(sceneDir: File, name: String): SceneAsset? {
        val clean = name.trim()
        if (clean.isEmpty() || isNameTaken(sceneDir, TYPE_SCRIPTS, clean)) return null
        val parent = typeDir(sceneDir, TYPE_SCRIPTS)
        if (!parent.exists() && !parent.mkdirs()) return null
        val dir = uniqueDir(parent, clean)
        if (!dir.mkdirs()) return null
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val ok = writeMeta(dir, JSONObject().apply {
            put("id", id)
            put("name", clean)
            put("createdAt", now)
        })
        return if (ok) SceneAsset(id = id, name = clean, imagePath = null, createdAt = now) else {
            dir.deleteRecursively()
            null
        }
    }

    /** Читает сохранённые трансформации объекта (позиция, поворот, масштаб). */
    fun readObjectTransform(sceneDir: File, objectId: String): ObjectTransformData {
        val dir = findById(sceneDir, TYPE_OBJECTS, objectId) ?: return ObjectTransformData()
        val obj = readMeta(dir) ?: return ObjectTransformData()
        return ObjectTransformData(
            x = obj.optDouble("x", 0.0).toFloat(),
            y = obj.optDouble("y", 0.0).toFloat(),
            z = obj.optDouble("z", 0.0).toFloat(),
            rotX = obj.optDouble("rotX", 0.0).toFloat(),
            rotY = obj.optDouble("rotY", 0.0).toFloat(),
            rotZ = obj.optDouble("rotZ", 0.0).toFloat(),
            scaleX = obj.optDouble("scaleX", 1.0).toFloat().coerceAtLeast(0.01f),
            scaleY = obj.optDouble("scaleY", 1.0).toFloat().coerceAtLeast(0.01f),
            scaleZ = obj.optDouble("scaleZ", 1.0).toFloat().coerceAtLeast(0.01f),
            rotation2d = obj.optDouble("rotation", 0.0).toFloat()
        )
    }

    /** Сохраняет трансформации объекта в его asset.json, не затрагивая остальные поля. */
    fun saveObjectTransform(sceneDir: File, objectId: String, t: ObjectTransformData): Boolean {
        val dir = findById(sceneDir, TYPE_OBJECTS, objectId) ?: return false
        val obj = readMeta(dir) ?: return false
        obj.put("x", t.x.toDouble())
        obj.put("y", t.y.toDouble())
        obj.put("z", t.z.toDouble())
        obj.put("rotX", t.rotX.toDouble())
        obj.put("rotY", t.rotY.toDouble())
        obj.put("rotZ", t.rotZ.toDouble())
        obj.put("scaleX", t.scaleX.coerceAtLeast(0.01f).toDouble())
        obj.put("scaleY", t.scaleY.coerceAtLeast(0.01f).toDouble())
        obj.put("scaleZ", t.scaleZ.coerceAtLeast(0.01f).toDouble())
        obj.put("rotation", t.rotation2d.toDouble())
        return writeMeta(dir, obj)
    }

    private fun isPlainNumberOrBlank(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return true
        return trimmed.replace(',', '.').toFloatOrNull() != null
    }

    private fun formatBlockNum(value: Float): String {
        val rounded = round(value * 100f) / 100f
        val raw = String.format(Locale.US, "%.2f", rounded)
        val trimmed = if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
        return if (trimmed == "-0" || trimmed.isEmpty()) "0" else trimmed
    }

    /**
     * Сохраняет изменённые в редакторе параметры (позиция, поворот, масштаб, слой)
     * как настоящие блоки в `when_started` внутри `scripts.json` объекта:
     * если подходящий блок уже есть — обновляет его, иначе создаёт новый.
     */
    fun saveObjectTransformAsBlocks(
        sceneDir: File,
        objectId: String,
        is3d: Boolean,
        current: ObjectTransformData,
        initial: ObjectTransformData
    ): Boolean {
        val metaOk = saveObjectTransform(sceneDir, objectId, current)
        val dir = findById(sceneDir, TYPE_OBJECTS, objectId) ?: return metaOk
        val objMeta = readMeta(dir)
        val objName = objMeta?.optString("name", "").orEmpty().trim()

        val xyChanged = abs(current.x - initial.x) > 0.05f || abs(current.y - initial.y) > 0.05f
        val xChanged = abs(current.x - initial.x) > 0.05f
        val yChanged = abs(current.y - initial.y) > 0.05f
        val zChanged = abs(current.z - initial.z) > 0.05f
        val pos3dChanged = xyChanged || zChanged
        val sxChanged = abs(current.scaleX - initial.scaleX) > 0.005f
        val syChanged = abs(current.scaleY - initial.scaleY) > 0.005f
        val szChanged = abs(current.scaleZ - initial.scaleZ) > 0.005f
        val scaleChanged = sxChanged || syChanged || (is3d && szChanged)
        val rot3dChanged = abs(current.rotX - initial.rotX) > 0.1f ||
            abs(current.rotY - initial.rotY) > 0.1f ||
            abs(current.rotZ - initial.rotZ) > 0.1f
        val rot2dChanged = abs(current.rotation2d - initial.rotation2d) > 0.1f
        val layerChanged = !is3d && current.layer != initial.layer

        val anythingChanged = if (is3d) {
            pos3dChanged || scaleChanged || rot3dChanged
        } else {
            xyChanged || scaleChanged || rot2dChanged || layerChanged
        }
        if (!anythingChanged) return metaOk

        return try {
            val file = File(dir, "scripts.json")
            val root = if (file.exists()) JSONObject(file.readText()) else JSONObject()
            val blocks = root.optJSONArray("blocks") ?: org.json.JSONArray().also { root.put("blocks", it) }

            val hatTypes = setOf(
                "when_started", "when_tapped", "when_released", "when_object_tapped",
                "when_screen_released", "when_object_released",
                "when_broadcast", "when_clone_started", "when_condition", "when_collides"
            )
            val capStartTypes = setOf("repeat", "forever", "if_cond", "if_else")
            val capEndTypes = setOf("end_loop", "end_if")

            // Копируем блоки в изменяемый список для удобной вставки сразу после when_started
            val list = ArrayList<JSONObject>(blocks.length() + 6)
            for (i in 0 until blocks.length()) {
                blocks.optJSONObject(i)?.let { list.add(it) }
            }

            fun targetsSelf(block: JSONObject): Boolean {
                val raw = block.optJSONObject("params")?.optString("target", "").orEmpty().trim()
                return raw.isEmpty() ||
                    raw.equals("себя", ignoreCase = true) ||
                    raw.equals("self", ignoreCase = true) ||
                    raw.equals("this", ignoreCase = true) ||
                    raw.equals("этот объект", ignoreCase = true) ||
                    (objName.isNotEmpty() && raw.equals(objName, ignoreCase = true))
            }

            fun targetsExplicitName(block: JSONObject): Boolean {
                if (objName.isEmpty()) return false
                val raw = block.optJSONObject("params")?.optString("target", "").orEmpty().trim()
                return raw.isNotEmpty() && raw.equals(objName, ignoreCase = true)
            }

            fun collectTopLevelStartBlocks(items: List<JSONObject>, matcher: (JSONObject) -> Boolean): List<JSONObject> {
                val out = ArrayList<JSONObject>()
                var inStart = false
                var depth = 0
                for (b in items) {
                    val t = b.optString("typeId")
                    if (t in hatTypes) {
                        inStart = t == "when_started" && !b.optBoolean("frozen", false)
                        depth = 0
                        continue
                    }
                    if (!inStart || b.optBoolean("frozen", false)) continue
                    if (t in capStartTypes) {
                        depth++
                        continue
                    }
                    if (t in capEndTypes) {
                        if (depth > 0) depth--
                        continue
                    }
                    if (depth == 0 && matcher(b)) {
                        out.add(b)
                    }
                }
                return out
            }

            fun putIfEditable(obj: JSONObject, key: String, value: Float) {
                if (isPlainNumberOrBlank(obj.optString(key, ""))) {
                    obj.put(key, formatBlockNum(value))
                }
            }

            // Также обновляем явные блоки в отдельных глобальных скриптах сцены (без вставки новых блоков)
            var updatedGlobalPos = false
            var updatedGlobalX = false
            var updatedGlobalY = false
            var updatedGlobalRot = false
            var updatedGlobalScale = false
            var updatedGlobalLayer = false
            if (objName.isNotEmpty()) {
                val globalScriptAssets = load(sceneDir, TYPE_SCRIPTS)
                for (sf in globalScriptAssets) {
                    val sfDir = getAssetDir(sceneDir, TYPE_SCRIPTS, sf.id) ?: continue
                    val sfFile = File(sfDir, "scripts.json")
                    if (!sfFile.exists()) continue
                    try {
                        val sfRoot = JSONObject(sfFile.readText())
                        val sfArr = sfRoot.optJSONArray("blocks") ?: continue
                        val sfList = ArrayList<JSONObject>(sfArr.length())
                        for (i in 0 until sfArr.length()) sfArr.optJSONObject(i)?.let { sfList.add(it) }
                        val sfTop = collectTopLevelStartBlocks(sfList) { targetsExplicitName(it) }
                        if (sfTop.isEmpty()) continue
                        var sfMod = false
                        if (is3d) {
                            if (pos3dChanged) {
                                val lastPos = sfTop.lastOrNull { it.optString("typeId") == "set_pos_3d" }
                                if (lastPos != null) {
                                    val p = lastPos.optJSONObject("params") ?: JSONObject().also { lastPos.put("params", it) }
                                    if (xChanged) putIfEditable(p, "x", current.x)
                                    if (yChanged) putIfEditable(p, "y", current.y)
                                    if (zChanged) putIfEditable(p, "z", current.z)
                                    updatedGlobalPos = true
                                    sfMod = true
                                }
                            }
                            if (rot3dChanged) {
                                val lastRot = sfTop.lastOrNull { it.optString("typeId") == "set_rotation_3d" }
                                if (lastRot != null) {
                                    val p = lastRot.optJSONObject("params") ?: JSONObject().also { lastRot.put("params", it) }
                                    putIfEditable(p, "rx", current.rotX)
                                    putIfEditable(p, "ry", current.rotY)
                                    putIfEditable(p, "rz", current.rotZ)
                                    updatedGlobalRot = true
                                    sfMod = true
                                }
                            }
                            if (scaleChanged) {
                                val sxPct = current.scaleX.coerceAtLeast(0.01f) * 100f
                                val syPct = current.scaleY.coerceAtLeast(0.01f) * 100f
                                val szPct = current.scaleZ.coerceAtLeast(0.01f) * 100f
                                val uniform = abs(sxPct - syPct) < 0.5f && abs(syPct - szPct) < 0.5f
                                val lastScale = sfTop.lastOrNull {
                                    it.optString("typeId") in setOf("set_object_size", "set_scale_xyz") ||
                                        (uniform && it.optString("typeId") == "set_size")
                                }
                                if (lastScale != null) {
                                    val p = lastScale.optJSONObject("params") ?: JSONObject().also { lastScale.put("params", it) }
                                    if (lastScale.optString("typeId") == "set_size") {
                                        putIfEditable(p, "size", sxPct)
                                        sfTop.filter { it.optString("typeId") in setOf("set_scale_xyz", "set_object_size") }.forEach { other ->
                                            val op = other.optJSONObject("params") ?: return@forEach
                                            putIfEditable(op, "sx", 100f); putIfEditable(op, "sy", 100f); putIfEditable(op, "sz", 100f)
                                        }
                                    } else {
                                        putIfEditable(p, "sx", sxPct); putIfEditable(p, "sy", syPct); putIfEditable(p, "sz", szPct)
                                        sfTop.filter { it.optString("typeId") == "set_size" }.forEach { other ->
                                            val op = other.optJSONObject("params") ?: return@forEach
                                            putIfEditable(op, "size", 100f)
                                        }
                                    }
                                    updatedGlobalScale = true
                                    sfMod = true
                                }
                            }
                        } else {
                            if (xChanged) {
                                val lastX = sfTop.lastOrNull { it.optString("typeId") == "place_at" || it.optString("typeId") == "set_x" }
                                if (lastX != null) {
                                    val p = lastX.optJSONObject("params") ?: JSONObject().also { lastX.put("params", it) }
                                    putIfEditable(p, "x", current.x)
                                    updatedGlobalX = true
                                    sfMod = true
                                }
                            }
                            if (yChanged) {
                                val lastY = sfTop.lastOrNull { it.optString("typeId") == "place_at" || it.optString("typeId") == "set_y" }
                                if (lastY != null) {
                                    val p = lastY.optJSONObject("params") ?: JSONObject().also { lastY.put("params", it) }
                                    putIfEditable(p, "y", current.y)
                                    updatedGlobalY = true
                                    sfMod = true
                                }
                            }
                            if (rot2dChanged) {
                                var dirDeg = (90f - current.rotation2d) % 360f
                                if (dirDeg > 180f) dirDeg -= 360f
                                if (dirDeg <= -180f) dirDeg += 360f
                                val lastDir = sfTop.lastOrNull { it.optString("typeId") == "point_direction" }
                                if (lastDir != null) {
                                    val p = lastDir.optJSONObject("params") ?: JSONObject().also { lastDir.put("params", it) }
                                    putIfEditable(p, "deg", dirDeg)
                                    updatedGlobalRot = true
                                    sfMod = true
                                }
                            }
                            if (scaleChanged) {
                                val sxPct = current.scaleX.coerceAtLeast(0.01f) * 100f
                                val syPct = current.scaleY.coerceAtLeast(0.01f) * 100f
                                val uniform = abs(sxPct - syPct) < 0.5f
                                val lastScale = sfTop.lastOrNull {
                                    it.optString("typeId") in setOf("set_scale_xyz", "set_object_size") ||
                                        (uniform && it.optString("typeId") == "set_size")
                                }
                                if (lastScale != null) {
                                    val p = lastScale.optJSONObject("params") ?: JSONObject().also { lastScale.put("params", it) }
                                    if (lastScale.optString("typeId") == "set_size") {
                                        putIfEditable(p, "size", sxPct)
                                        sfTop.filter { it.optString("typeId") in setOf("set_scale_xyz", "set_object_size") }.forEach { other ->
                                            val op = other.optJSONObject("params") ?: return@forEach
                                            putIfEditable(op, "sx", 100f); putIfEditable(op, "sy", 100f); putIfEditable(op, "sz", 100f)
                                        }
                                    } else {
                                        putIfEditable(p, "sx", sxPct); putIfEditable(p, "sy", syPct); putIfEditable(p, "sz", 100f)
                                        sfTop.filter { it.optString("typeId") == "set_size" }.forEach { other ->
                                            val op = other.optJSONObject("params") ?: return@forEach
                                            putIfEditable(op, "size", 100f)
                                        }
                                    }
                                    updatedGlobalScale = true
                                    sfMod = true
                                }
                            }
                            if (layerChanged) {
                                val lastLayer = sfTop.lastOrNull { it.optString("typeId") == "set_layer" }
                                if (lastLayer != null) {
                                    val p = lastLayer.optJSONObject("params") ?: JSONObject().also { lastLayer.put("params", it) }
                                    if (isPlainNumberOrBlank(p.optString("layer", ""))) {
                                        p.put("layer", current.layer.toString())
                                    }
                                    updatedGlobalLayer = true
                                    sfMod = true
                                }
                            }
                        }
                        if (sfMod) {
                            sfFile.writeText(sfRoot.toString(2))
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed updating global script ${sf.name}", e)
                    }
                }
            }

            var startHatIdx = list.indexOfFirst {
                it.optString("typeId") == "when_started" && !it.optBoolean("frozen", false)
            }
            val needAnyOwnInsert = if (is3d) {
                (pos3dChanged && !updatedGlobalPos) || (rot3dChanged && !updatedGlobalRot) || (scaleChanged && !updatedGlobalScale)
            } else {
                (xChanged && !updatedGlobalX) || (yChanged && !updatedGlobalY) || (rot2dChanged && !updatedGlobalRot) || (scaleChanged && !updatedGlobalScale) || (layerChanged && !updatedGlobalLayer)
            }
            if (startHatIdx < 0 && needAnyOwnInsert) {
                list.add(JSONObject().apply {
                    put("id", UUID.randomUUID().toString())
                    put("typeId", "when_started")
                    put("params", JSONObject())
                    put("frozen", false)
                })
                startHatIdx = list.lastIndex
            }

            // Точка вставки новых блоков (в конце прямого участка первого when_started до первой петли/ветвления)
            var insertAt = (startHatIdx + 1).coerceAtMost(list.size)
            if (startHatIdx >= 0) {
                var sectionEnd = list.size
                for (i in startHatIdx + 1 until list.size) {
                    val t = list[i].optString("typeId")
                    if (t in hatTypes || t in capStartTypes) {
                        sectionEnd = i
                        break
                    }
                }
                for (i in startHatIdx + 1 until sectionEnd) {
                    val t = list[i].optString("typeId")
                    if (t in setOf("place_at", "set_x", "set_y", "set_pos_3d", "set_size", "set_scale_xyz", "set_object_size", "point_direction", "set_rotation_3d", "set_layer")) {
                        insertAt = i + 1
                    }
                }
            }

            // Все верхнеуровневые блоки во ВСЕХ активных ветках when_started (включая блоки после циклов/условий и во 2-й+ ветке when_started)
            val topStartBlocks = collectTopLevelStartBlocks(list) { targetsSelf(it) }

            fun findLastBlock(typeId: String): JSONObject? =
                topStartBlocks.lastOrNull { it.optString("typeId") == typeId }

            fun findLastAny(vararg typeIds: String): JSONObject? =
                topStartBlocks.lastOrNull { it.optString("typeId") in typeIds }

            fun resetAllBlocks(typeId: String, vararg keysTo100: String) {
                for (b in topStartBlocks) {
                    if (b.optString("typeId") != typeId) continue
                    val p = b.optJSONObject("params") ?: JSONObject().also { b.put("params", it) }
                    for (k in keysTo100) putIfEditable(p, k, 100f)
                }
            }

            fun insertNewBlock(typeId: String, params: JSONObject) {
                val b = JSONObject().apply {
                    put("id", UUID.randomUUID().toString())
                    put("typeId", typeId)
                    put("params", params)
                    put("frozen", false)
                }
                list.add(insertAt, b)
                insertAt++
            }

            var modified = false

            if (is3d) {
                if (pos3dChanged) {
                    val existing = findLastBlock("set_pos_3d")
                    if (existing != null) {
                        val p = existing.optJSONObject("params") ?: JSONObject().also { existing.put("params", it) }
                        if (xChanged) putIfEditable(p, "x", current.x)
                        if (yChanged) putIfEditable(p, "y", current.y)
                        if (zChanged) putIfEditable(p, "z", current.z)
                        modified = true
                    } else if (!updatedGlobalPos) {
                        insertNewBlock("set_pos_3d", JSONObject().apply {
                            put("x", formatBlockNum(current.x))
                            put("y", formatBlockNum(current.y))
                            put("z", formatBlockNum(current.z))
                        })
                        modified = true
                    }
                }
                if (rot3dChanged) {
                    val existing = findLastBlock("set_rotation_3d")
                    if (existing != null) {
                        val p = existing.optJSONObject("params") ?: JSONObject().also { existing.put("params", it) }
                        putIfEditable(p, "rx", current.rotX)
                        putIfEditable(p, "ry", current.rotY)
                        putIfEditable(p, "rz", current.rotZ)
                        modified = true
                    } else if (!updatedGlobalRot) {
                        insertNewBlock("set_rotation_3d", JSONObject().apply {
                            put("rx", formatBlockNum(current.rotX))
                            put("ry", formatBlockNum(current.rotY))
                            put("rz", formatBlockNum(current.rotZ))
                        })
                        modified = true
                    }
                }
                if (scaleChanged) {
                    val sxPct = current.scaleX.coerceAtLeast(0.01f) * 100f
                    val syPct = current.scaleY.coerceAtLeast(0.01f) * 100f
                    val szPct = current.scaleZ.coerceAtLeast(0.01f) * 100f
                    val uniform = abs(sxPct - syPct) < 0.5f && abs(syPct - szPct) < 0.5f
                    val exObjSize = findLastBlock("set_object_size")
                    val exScaleXyz = findLastBlock("set_scale_xyz")
                    val exSize = findLastBlock("set_size")
                    when {
                        exObjSize != null -> {
                            val p = exObjSize.optJSONObject("params") ?: JSONObject().also { exObjSize.put("params", it) }
                            putIfEditable(p, "sx", sxPct)
                            putIfEditable(p, "sy", syPct)
                            putIfEditable(p, "sz", szPct)
                            resetAllBlocks("set_size", "size")
                            modified = true
                        }
                        exScaleXyz != null -> {
                            val p = exScaleXyz.optJSONObject("params") ?: JSONObject().also { exScaleXyz.put("params", it) }
                            putIfEditable(p, "sx", sxPct)
                            putIfEditable(p, "sy", syPct)
                            putIfEditable(p, "sz", szPct)
                            resetAllBlocks("set_size", "size")
                            modified = true
                        }
                        exSize != null && uniform -> {
                            val p = exSize.optJSONObject("params") ?: JSONObject().also { exSize.put("params", it) }
                            putIfEditable(p, "size", sxPct)
                            resetAllBlocks("set_scale_xyz", "sx", "sy", "sz")
                            resetAllBlocks("set_object_size", "sx", "sy", "sz")
                            modified = true
                        }
                        !updatedGlobalScale -> {
                            resetAllBlocks("set_size", "size")
                            insertNewBlock("set_scale_xyz", JSONObject().apply {
                                put("sx", formatBlockNum(sxPct))
                                put("sy", formatBlockNum(syPct))
                                put("sz", formatBlockNum(szPct))
                            })
                            modified = true
                        }
                    }
                }
            } else {
                if (xyChanged) {
                    val lastXBlock = findLastAny("place_at", "set_x")
                    val lastYBlock = findLastAny("place_at", "set_y")
                    when {
                        lastXBlock != null || lastYBlock != null -> {
                            if (xChanged) {
                                if (lastXBlock != null) {
                                    val p = lastXBlock.optJSONObject("params") ?: JSONObject().also { lastXBlock.put("params", it) }
                                    putIfEditable(p, "x", current.x)
                                    modified = true
                                } else if (!updatedGlobalX) {
                                    insertNewBlock("set_x", JSONObject().apply { put("x", formatBlockNum(current.x)) })
                                    modified = true
                                }
                            }
                            if (yChanged) {
                                if (lastYBlock != null) {
                                    val p = lastYBlock.optJSONObject("params") ?: JSONObject().also { lastYBlock.put("params", it) }
                                    putIfEditable(p, "y", current.y)
                                    modified = true
                                } else if (!updatedGlobalY) {
                                    insertNewBlock("set_y", JSONObject().apply { put("y", formatBlockNum(current.y)) })
                                    modified = true
                                }
                            }
                        }
                        !updatedGlobalX && !updatedGlobalY -> {
                            insertNewBlock("place_at", JSONObject().apply {
                                put("x", formatBlockNum(current.x))
                                put("y", formatBlockNum(current.y))
                            })
                            modified = true
                        }
                        else -> {
                            if (xChanged && !updatedGlobalX) {
                                insertNewBlock("set_x", JSONObject().apply { put("x", formatBlockNum(current.x)) })
                                modified = true
                            }
                            if (yChanged && !updatedGlobalY) {
                                insertNewBlock("set_y", JSONObject().apply { put("y", formatBlockNum(current.y)) })
                                modified = true
                            }
                        }
                    }
                }
                if (rot2dChanged) {
                    var dirDeg = (90f - current.rotation2d) % 360f
                    if (dirDeg > 180f) dirDeg -= 360f
                    if (dirDeg <= -180f) dirDeg += 360f
                    val exDir = findLastBlock("point_direction")
                    if (exDir != null) {
                        val p = exDir.optJSONObject("params") ?: JSONObject().also { exDir.put("params", it) }
                        putIfEditable(p, "deg", dirDeg)
                        modified = true
                    } else if (!updatedGlobalRot) {
                        insertNewBlock("point_direction", JSONObject().apply {
                            put("deg", formatBlockNum(dirDeg))
                        })
                        modified = true
                    }
                }
                if (scaleChanged) {
                    val sxPct = current.scaleX.coerceAtLeast(0.01f) * 100f
                    val syPct = current.scaleY.coerceAtLeast(0.01f) * 100f
                    val uniform = abs(sxPct - syPct) < 0.5f
                    val exSize = findLastBlock("set_size")
                    val exScaleXyz = findLastBlock("set_scale_xyz")
                    val exObjSize = findLastBlock("set_object_size")
                    when {
                        exSize != null && uniform -> {
                            val p = exSize.optJSONObject("params") ?: JSONObject().also { exSize.put("params", it) }
                            putIfEditable(p, "size", sxPct)
                            resetAllBlocks("set_scale_xyz", "sx", "sy", "sz")
                            resetAllBlocks("set_object_size", "sx", "sy", "sz")
                            modified = true
                        }
                        exScaleXyz != null -> {
                            val p = exScaleXyz.optJSONObject("params") ?: JSONObject().also { exScaleXyz.put("params", it) }
                            putIfEditable(p, "sx", sxPct)
                            putIfEditable(p, "sy", syPct)
                            putIfEditable(p, "sz", 100f)
                            resetAllBlocks("set_size", "size")
                            modified = true
                        }
                        exObjSize != null -> {
                            val p = exObjSize.optJSONObject("params") ?: JSONObject().also { exObjSize.put("params", it) }
                            putIfEditable(p, "sx", sxPct)
                            putIfEditable(p, "sy", syPct)
                            putIfEditable(p, "sz", 100f)
                            resetAllBlocks("set_size", "size")
                            modified = true
                        }
                        updatedGlobalScale -> Unit
                        uniform -> {
                            resetAllBlocks("set_scale_xyz", "sx", "sy", "sz")
                            resetAllBlocks("set_object_size", "sx", "sy", "sz")
                            insertNewBlock("set_size", JSONObject().apply {
                                put("size", formatBlockNum(sxPct))
                            })
                            modified = true
                        }
                        else -> {
                            resetAllBlocks("set_size", "size")
                            insertNewBlock("set_scale_xyz", JSONObject().apply {
                                put("sx", formatBlockNum(sxPct))
                                put("sy", formatBlockNum(syPct))
                                put("sz", "100")
                            })
                            modified = true
                        }
                    }
                }
                if (layerChanged) {
                    val exLayer = findLastBlock("set_layer")
                    if (exLayer != null) {
                        val p = exLayer.optJSONObject("params") ?: JSONObject().also { exLayer.put("params", it) }
                        if (isPlainNumberOrBlank(p.optString("layer", ""))) {
                            p.put("layer", current.layer.toString())
                        }
                        modified = true
                    } else if (!updatedGlobalLayer) {
                        insertNewBlock("set_layer", JSONObject().apply {
                            put("layer", current.layer.toString())
                        })
                        modified = true
                    }
                }
            }

            if (modified) {
                val outArr = org.json.JSONArray()
                for (b in list) outArr.put(b)
                root.put("blocks", outArr)
                file.writeText(root.toString(2))
            }
            metaOk
        } catch (e: Exception) {
            Log.e(TAG, "Error saving object transform as blocks", e)
            metaOk
        }
    }

    /**
     * Сохраняет изменения трансформации объекта, созданного блоком (create_primitive / spawn_model),
     * обратно в scripts.json, не перезаписывая формулы и не трогая неизменённые параметры.
     */
    fun saveScriptBlockTransform(spec: ScriptBlockSaveSpec): Boolean {
        return try {
            val file = File(spec.scriptsFilePath)
            if (!file.exists()) return false
            val root = JSONObject(file.readText())
            val blocks = root.optJSONArray("blocks") ?: return false

            var targetIdx = -1
            if (spec.blockId.isNotEmpty()) {
                for (i in 0 until blocks.length()) {
                    val b = blocks.optJSONObject(i) ?: continue
                    if (b.optString("id") == spec.blockId) {
                        targetIdx = i
                        break
                    }
                }
            }
            if (targetIdx < 0 && spec.blockIndex in 0 until blocks.length()) {
                val candidate = blocks.optJSONObject(spec.blockIndex)
                if (candidate != null && candidate.optString("typeId") == spec.blockType) {
                    targetIdx = spec.blockIndex
                }
            }
            if (targetIdx < 0) return false

            val block = blocks.optJSONObject(targetIdx) ?: return false
            val params = block.optJSONObject("params") ?: JSONObject().also { block.put("params", it) }

            val cur = spec.current
            val init = spec.initial
            val xChanged = abs(cur.x - init.x) > 0.05f
            val yChanged = abs(cur.y - init.y) > 0.05f
            val zChanged = abs(cur.z - init.z) > 0.05f
            val sxChanged = abs(cur.scaleX - init.scaleX) > 0.005f
            val syChanged = abs(cur.scaleY - init.scaleY) > 0.005f
            val szChanged = abs(cur.scaleZ - init.scaleZ) > 0.005f
            val rxChanged = abs(cur.rotX - init.rotX) > 0.1f
            val ryChanged = abs(cur.rotY - init.rotY) > 0.1f
            val rzChanged = abs(cur.rotZ - init.rotZ) > 0.1f

            var modified = false
            fun putIfEditable(obj: JSONObject, key: String, value: Float) {
                if (isPlainNumberOrBlank(obj.optString(key, ""))) {
                    obj.put(key, formatBlockNum(value))
                    modified = true
                }
            }

            if (xChanged) putIfEditable(params, "x", cur.x)
            if (yChanged) putIfEditable(params, "y", cur.y)
            if (zChanged) putIfEditable(params, "z", cur.z)

            if (sxChanged) putIfEditable(params, "sx", cur.scaleX.coerceIn(0.01f, 50f) * 100f)
            if (syChanged) putIfEditable(params, "sy", cur.scaleY.coerceIn(0.01f, 50f) * 100f)
            if (szChanged) putIfEditable(params, "sz", cur.scaleZ.coerceIn(0.01f, 50f) * 100f)

            if (rxChanged) putIfEditable(params, "rotX", cur.rotX)
            if (ryChanged) putIfEditable(params, "rotY", cur.rotY)
            if (rzChanged) putIfEditable(params, "rotZ", cur.rotZ)

            // Синхронизируем сопутствующие блоки set_pos_3d / set_object_size / set_rotation_3d / set_light_pos для этого же имени
            if (spec.targetName.isNotEmpty() && (xChanged || yChanged || zChanged || sxChanged || syChanged || szChanged || rxChanged || ryChanged || rzChanged)) {
                val isLightBlock = spec.blockType == "create_point_light" || spec.blockType == "create_dir_light"
                for (i in 0 until blocks.length()) {
                    val other = blocks.optJSONObject(i) ?: continue
                    if (other.optBoolean("frozen", false)) continue
                    val op = other.optJSONObject("params") ?: continue
                    val oType = other.optString("typeId")
                    if (isLightBlock && oType == "set_light_pos") {
                        if (!op.optString("name").trim().equals(spec.targetName, ignoreCase = true)) continue
                        if (xChanged) putIfEditable(op, "x", cur.x)
                        if (yChanged) putIfEditable(op, "y", cur.y)
                        if (zChanged) putIfEditable(op, "z", cur.z)
                        continue
                    }
                    if (!op.optString("target").trim().equals(spec.targetName, ignoreCase = true)) continue
                    when (oType) {
                        "set_pos_3d" -> {
                            if (xChanged) putIfEditable(op, "x", cur.x)
                            if (yChanged) putIfEditable(op, "y", cur.y)
                            if (zChanged) putIfEditable(op, "z", cur.z)
                        }
                        "set_object_size" -> {
                            if (sxChanged) putIfEditable(op, "sx", cur.scaleX.coerceIn(0.01f, 50f) * 100f)
                            if (syChanged) putIfEditable(op, "sy", cur.scaleY.coerceIn(0.01f, 50f) * 100f)
                            if (szChanged) putIfEditable(op, "sz", cur.scaleZ.coerceIn(0.01f, 50f) * 100f)
                        }
                        "set_rotation_3d" -> {
                            if (rxChanged) putIfEditable(op, "rx", cur.rotX)
                            if (ryChanged) putIfEditable(op, "ry", cur.rotY)
                            if (rzChanged) putIfEditable(op, "rz", cur.rotZ)
                        }
                    }
                }
            }

            if (modified) {
                file.writeText(root.toString(2))
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving script block transform", e)
            false
        }
    }

    /** Сохраняет позицию/размер UI-элемента (джойстик, текстовое поле, переменная, текст, видео) обратно в scripts.json. */
    fun saveUiBlockTransform(spec: UiBlockSaveSpec): Boolean {
        return try {
            val file = File(spec.scriptsFilePath)
            if (!file.exists()) return false
            val root = JSONObject(file.readText())
            val blocks = root.optJSONArray("blocks") ?: return false

            var targetIdx = -1
            if (spec.blockId.isNotEmpty()) {
                for (i in 0 until blocks.length()) {
                    val b = blocks.optJSONObject(i) ?: continue
                    if (b.optString("id") == spec.blockId) {
                        targetIdx = i
                        break
                    }
                }
            }
            if (targetIdx < 0 && spec.blockIndex in 0 until blocks.length()) {
                val candidate = blocks.optJSONObject(spec.blockIndex)
                if (candidate != null && candidate.optString("typeId") == spec.blockType) {
                    targetIdx = spec.blockIndex
                }
            }
            if (targetIdx < 0) return false

            val block = blocks.optJSONObject(targetIdx) ?: return false
            val params = block.optJSONObject("params") ?: JSONObject().also { block.put("params", it) }

            val xChanged = abs(spec.x - spec.initX) > 0.25f
            val yChanged = abs(spec.y - spec.initY) > 0.25f
            val wChanged = abs(spec.w - spec.initW) > 0.5f
            val hChanged = abs(spec.h - spec.initH) > 0.5f
            val sizeChanged = abs(spec.size - spec.initSize) > 0.25f
            if (!xChanged && !yChanged && !wChanged && !hChanged && !sizeChanged) return true

            var modified = false
            fun putIfEditable(obj: JSONObject, key: String, value: Float) {
                if (isPlainNumberOrBlank(obj.optString(key, ""))) {
                    obj.put(key, formatBlockNum(value))
                    modified = true
                }
            }

            if (xChanged) putIfEditable(params, "x", spec.x)
            if (yChanged) putIfEditable(params, "y", spec.y)

            when (spec.blockType) {
                "show_joystick" -> {
                    if (sizeChanged) putIfEditable(params, "size", spec.size.coerceIn(40f, 500f))
                }
                "create_textfield", "set_video_pos" -> {
                    if (wChanged) putIfEditable(params, "w", spec.w.coerceIn(40f, 1600f))
                    if (hChanged) putIfEditable(params, "h", spec.h.coerceIn(30f, 1200f))
                }
                "show_var", "set_var_pos", "show_text", "set_text_pos" -> {
                    // Синхронизируем сопутствующие блоки размера/позиции для этого же имени
                    val nameKey = if (spec.blockType.contains("var")) "name" else "target"
                    val sizeType = if (spec.blockType.contains("var")) "set_var_size" else "set_text_size"
                    val posType = if (spec.blockType.contains("var")) "set_var_pos" else "set_text_pos"
                    for (i in 0 until blocks.length()) {
                        val other = blocks.optJSONObject(i) ?: continue
                        if (other.optBoolean("frozen", false)) continue
                        val oType = other.optString("typeId")
                        val op = other.optJSONObject("params") ?: continue
                        val match = if (nameKey == "name") {
                            op.optString("name").trim().equals(spec.targetName, ignoreCase = true)
                        } else {
                            spec.targetName.isEmpty() || op.optString("target").trim().equals(spec.targetName, ignoreCase = true)
                        }
                        if (!match) continue
                        if (oType == posType && i != targetIdx) {
                            if (xChanged) putIfEditable(op, "x", spec.x)
                            if (yChanged) putIfEditable(op, "y", spec.y)
                        }
                        if (oType == sizeType && sizeChanged) {
                            putIfEditable(op, "size", spec.size.coerceIn(8f, 120f))
                        }
                    }
                }
            }

            if (modified) {
                file.writeText(root.toString(2))
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving UI block transform", e)
            false
        }
    }

    /** Читает настройки камеры из scene.json. */
    fun readSceneCamera(sceneDir: File, is3d: Boolean): SceneCameraConfig {
        val defaultCam = if (is3d) {
            SceneCameraConfig(x = 0f, y = 180f, z = 720f, rotX = -12f, rotY = 0f, rotZ = 0f, fov = 53.1301f, zoom = 1f, isCustom = false)
        } else {
            SceneCameraConfig(x = 0f, y = 0f, z = 720f, rotX = 0f, rotY = 0f, rotZ = 0f, fov = 53.1301f, zoom = 1f, isCustom = false)
        }
        return try {
            val file = File(sceneDir, SCENE_META)
            if (!file.exists()) return defaultCam
            val root = JSONObject(file.readText())
            val cam = root.optJSONObject("camera") ?: return defaultCam
            SceneCameraConfig(
                x = cam.optDouble("x", defaultCam.x.toDouble()).toFloat(),
                y = cam.optDouble("y", defaultCam.y.toDouble()).toFloat(),
                z = cam.optDouble("z", defaultCam.z.toDouble()).toFloat(),
                rotX = cam.optDouble("rotX", defaultCam.rotX.toDouble()).toFloat(),
                rotY = cam.optDouble("rotY", defaultCam.rotY.toDouble()).toFloat(),
                rotZ = cam.optDouble("rotZ", defaultCam.rotZ.toDouble()).toFloat(),
                fov = cam.optDouble("fov", defaultCam.fov.toDouble()).toFloat().coerceIn(15f, 120f),
                zoom = cam.optDouble("zoom", 1.0).toFloat().coerceIn(0.1f, 10f),
                isCustom = cam.optBoolean("isCustom", true)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error reading scene camera", e)
            defaultCam
        }
    }

    /** Сохраняет настройки камеры в scene.json. */
    fun saveSceneCamera(sceneDir: File, cam: SceneCameraConfig): Boolean {
        return try {
            val file = File(sceneDir, SCENE_META)
            val root = if (file.exists()) JSONObject(file.readText()) else JSONObject()
            val camJson = JSONObject().apply {
                put("x", cam.x.toDouble())
                put("y", cam.y.toDouble())
                put("z", cam.z.toDouble())
                put("rotX", cam.rotX.toDouble())
                put("rotY", cam.rotY.toDouble())
                put("rotZ", cam.rotZ.toDouble())
                put("fov", cam.fov.coerceIn(15f, 120f).toDouble())
                put("zoom", cam.zoom.coerceIn(0.1f, 10f).toDouble())
                put("isCustom", true)
            }
            root.put("camera", camJson)
            file.writeText(root.toString())
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving scene camera", e)
            false
        }
    }
}

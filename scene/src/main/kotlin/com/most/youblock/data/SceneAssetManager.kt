package com.most.youblock

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class SceneAsset(
    val id: String,
    val name: String,
    val imagePath: String?,
    val createdAt: Long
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
    val rotation2d: Float = 0f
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

    // Имя файла внутри папки объекта зависит от типа; для звука и видео сохраняем расширение
    private fun fileNameFor(context: Context, type: String, uri: Uri): String {
        val ext = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(context.contentResolver.getType(uri)) ?: "bin"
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
        val dir = findById(sceneDir, TYPE_SPRITES, spriteId) ?: return null
        return File(dir, IMAGE_FILE).takeIf { it.exists() }?.absolutePath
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
                createdAt = obj.optLong("createdAt", dir.lastModified())
            )
        }.sortedByDescending { it.createdAt }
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

    /** Имена объектов, которые ссылаются на модель из библиотеки. */
    fun objectsUsingModel(sceneDir: File, modelId: String): List<String> {
        val dirs = typeDir(sceneDir, TYPE_OBJECTS).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { d ->
            readMeta(d)?.takeIf { it.optString("modelId") == modelId }?.optString("name", d.name)
        }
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
            scaleX = obj.optDouble("scaleX", 1.0).toFloat().coerceIn(0.05f, 20f),
            scaleY = obj.optDouble("scaleY", 1.0).toFloat().coerceIn(0.05f, 20f),
            scaleZ = obj.optDouble("scaleZ", 1.0).toFloat().coerceIn(0.05f, 20f),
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
        obj.put("scaleX", t.scaleX.coerceIn(0.05f, 20f).toDouble())
        obj.put("scaleY", t.scaleY.coerceIn(0.05f, 20f).toDouble())
        obj.put("scaleZ", t.scaleZ.coerceIn(0.05f, 20f).toDouble())
        obj.put("rotation", t.rotation2d.toDouble())
        return writeMeta(dir, obj)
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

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

object SceneAssetManager {
    private const val TAG = "SceneAssetManager"
    private const val ASSETS_DIR = "assets"
    private const val ASSET_META = "asset.json"
    private const val IMAGE_FILE = "image.png"
    private const val FONT_FILE = "font.ttf"
    private const val MODEL_FILE = "model.obj"
    private const val TEXTURE_FILE = "texture.png"

    const val TYPE_OBJECTS = "objects"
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

    /** Текстура модели из файла: копируется в папку модели. */
    fun setTextureFile(context: Context, sceneDir: File, modelId: String, uri: Uri): Boolean {
        val dir = findById(sceneDir, TYPE_MODELS, modelId) ?: return false
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            input.use { src -> FileOutputStream(File(dir, TEXTURE_FILE)).use { out -> src.copyTo(out) } }
            setRef(sceneDir, TYPE_MODELS, modelId, "textureSpriteId", null)
        } catch (e: Exception) {
            Log.e(TAG, "Error saving texture", e)
            false
        }
    }

    /** Текстура модели из спрайтов: файл не копируется, хранится только ссылка. */
    fun setTextureSprite(sceneDir: File, modelId: String, spriteId: String): Boolean {
        val dir = findById(sceneDir, TYPE_MODELS, modelId) ?: return false
        File(dir, TEXTURE_FILE).delete()
        return setRef(sceneDir, TYPE_MODELS, modelId, "textureSpriteId", spriteId)
    }

    /** Текстура у ресурса (объекта или модели) из файла. */
    fun setTextureFileFor(context: Context, sceneDir: File, type: String, id: String, uri: Uri): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
        return try {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            input.use { src -> FileOutputStream(File(dir, TEXTURE_FILE)).use { out -> src.copyTo(out) } }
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
     * Импорт 3D файлов (obj, mtl, текстуры) в папку type: TYPE_MODELS — библиотека моделей,
     * TYPE_OBJECTS — файлы самого объекта. Возвращает id новой записи или null.
     */
    fun addModel(context: Context, sceneDir: File, name: String, uris: List<Uri>, type: String = TYPE_MODELS): String? {
        if (isNameTaken(sceneDir, type, name)) return null
        val parent = typeDir(sceneDir, type)
        if (!parent.exists() && !parent.mkdirs()) return null
        val dir = uniqueDir(parent, name)
        if (!dir.mkdirs()) return null
        return try {
            var hasObj = false
            for (uri in uris) {
                val fileName = displayName(context, uri) ?: continue
                val input = context.contentResolver.openInputStream(uri) ?: continue
                input.use { src ->
                    FileOutputStream(File(dir, sanitize(fileName))).use { out -> src.copyTo(out) }
                }
                if (fileName.endsWith(".obj", ignoreCase = true)) hasObj = true
            }
            if (!hasObj) {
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

    private fun displayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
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
        var hasObj = false
        return try {
            for (uri in uris) {
                val fileName = displayName(context, uri) ?: continue
                val input = context.contentResolver.openInputStream(uri) ?: continue
                input.use { src -> FileOutputStream(File(dir, sanitize(fileName))).use { out -> src.copyTo(out) } }
                if (fileName.endsWith(".obj", ignoreCase = true)) hasObj = true
            }
            hasObj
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
}

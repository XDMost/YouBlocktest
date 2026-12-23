package com.most.youblock

import android.content.Context
import android.net.Uri
import android.util.Log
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

    const val TYPE_OBJECTS = "objects"
    const val TYPE_SPRITES = "sprites"
    const val TYPE_FONTS = "fonts"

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
                imagePath = listOf(IMAGE_FILE, FONT_FILE).map { File(dir, it) }
                    .firstOrNull { it.exists() && it.length() > 0 }?.absolutePath,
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
                FileOutputStream(File(dir, if (type == TYPE_FONTS) FONT_FILE else IMAGE_FILE)).use { out -> src.copyTo(out) }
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

    fun delete(sceneDir: File, type: String, id: String): Boolean {
        val dir = findById(sceneDir, type, id) ?: return false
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

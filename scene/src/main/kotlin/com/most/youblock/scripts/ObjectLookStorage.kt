package com.most.youblock

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Один образ (внешний вид) объекта. Для 2D — картинка, для 3D — 3D модель. */
data class ObjectLook(
    val id: String,
    val name: String,
    val fileName: String,
    val modelId: String = "",
    val primitive: String = ""
) {
    val isModel: Boolean get() = modelId.isNotEmpty() || primitive.isNotEmpty()
    fun file(objectDir: File): File = File(File(objectDir, ObjectLookStorage.LOOKS_DIR), fileName)
}

/**
 * Хранение образов объекта в <objectDir>/looks.json и <objectDir>/looks/<id>.png.
 * Первый образ всегда синхронизируется с <objectDir>/image.png, чтобы он автоматически
 * отображался в редакторе сцены, в симуляторе и в экспортируемом APK.
 */
object ObjectLookStorage {
    private const val TAG = "ObjectLookStorage"
    const val LOOKS_DIR = "looks"
    private const val META_FILE = "looks.json"
    private const val PRIMARY_IMAGE = "image.png"
    private const val VARS_FILE = "variables.json"

    fun load(objectDir: File, defaultLookName: String = "Образ 1"): List<ObjectLook> {
        val meta = File(objectDir, META_FILE)
        val looksDir = File(objectDir, LOOKS_DIR)
        val parsed = if (meta.exists()) {
            try {
                val root = JSONObject(meta.readText())
                val arr = root.optJSONArray("looks") ?: JSONArray()
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id", "")
                        if (id.isBlank()) continue
                        val name = o.optString("name", id)
                        val fileName = o.optString("file", "$id.png")
                        val modelId = o.optString("modelId", "")
                        val primitive = o.optString("primitive", "")
                        if (modelId.isNotEmpty() || primitive.isNotEmpty() || File(looksDir, fileName).exists()) {
                            add(ObjectLook(id = id, name = name, fileName = fileName, modelId = modelId, primitive = primitive))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error loading looks", e)
                emptyList()
            }
        } else {
            emptyList()
        }

        if (parsed.isNotEmpty()) return parsed

        // Если образов ещё нет, но у объекта уже есть своя картинка image.png — подхватываем её как первый образ
        val ownImg = File(objectDir, PRIMARY_IMAGE)
        if (ownImg.exists() && ownImg.length() > 0) {
            return try {
                if (!looksDir.exists()) looksDir.mkdirs()
                val id = UUID.randomUUID().toString()
                val fileName = "$id.png"
                ownImg.copyTo(File(looksDir, fileName), overwrite = true)
                val initial = listOf(ObjectLook(id = id, name = defaultLookName, fileName = fileName))
                saveMeta(objectDir, initial)
                initial
            } catch (e: Exception) {
                Log.e(TAG, "Error seeding initial look", e)
                emptyList()
            }
        }

        return emptyList()
    }

    private fun saveMeta(objectDir: File, looks: List<ObjectLook>): Boolean {
        return try {
            val arr = JSONArray()
            for (l in looks) {
                arr.put(
                    JSONObject().apply {
                        put("id", l.id)
                        put("name", l.name)
                        put("file", l.fileName)
                        if (l.modelId.isNotEmpty()) put("modelId", l.modelId)
                        if (l.primitive.isNotEmpty()) put("primitive", l.primitive)
                    }
                )
            }
            val root = JSONObject().apply {
                put("version", 1)
                put("looks", arr)
            }
            File(objectDir, META_FILE).writeText(root.toString(2))
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error saving looks meta", e)
            false
        }
    }

    private fun syncPrimaryImage(objectDir: File, looks: List<ObjectLook>) {
        val first = looks.firstOrNull() ?: return
        if (first.isModel) {
            syncPrimaryModel(objectDir, looks)
            return
        }
        val src = first.file(objectDir)
        if (!src.exists()) return
        try {
            src.copyTo(File(objectDir, PRIMARY_IMAGE), overwrite = true)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing primary image", e)
        }
    }

    private fun syncPrimaryModel(objectDir: File, looks: List<ObjectLook>) {
        val firstModel = looks.firstOrNull { it.isModel } ?: return
        if (firstModel.modelId == "__own__") return
        val assetFile = File(objectDir, "asset.json")
        if (!assetFile.exists()) return
        try {
            val json = JSONObject(assetFile.readText())
            if (firstModel.primitive.isNotEmpty()) {
                json.remove("modelId")
                json.put("primitive", firstModel.primitive.trim().lowercase())
            } else {
                json.remove("primitive")
                json.put("modelId", firstModel.modelId)
            }
            assetFile.writeText(json.toString(2))
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing primary model", e)
        }
    }

    /** Загрузка образов для 3D-объекта: образом выступает сама 3D модель или фигура-примитив. */
    fun loadFor3d(objectDir: File, sceneDir: File?, defaultLookName: String = "Образ 1"): List<ObjectLook> {
        val existing = load(objectDir).filter { it.isModel }
        if (existing.isNotEmpty()) return existing

        val assetFile = File(objectDir, "asset.json")
        val (modelId, primitiveShape) = try {
            if (assetFile.exists()) {
                val json = JSONObject(assetFile.readText())
                json.optString("modelId", "") to json.optString("primitive", "")
            } else {
                "" to ""
            }
        } catch (_: Exception) {
            "" to ""
        }
        val hasOwnModel = objectDir.listFiles()?.any { f ->
            f.isFile && (
                f.name.endsWith(".glb", true) || f.name.endsWith(".gltf", true) ||
                    f.name.endsWith(".obj", true) || f.name.endsWith(".g3db", true) || f.name.endsWith(".g3dj", true)
                )
        } == true

        val resolvedModelId = when {
            modelId.isNotEmpty() -> modelId
            hasOwnModel -> "__own__"
            else -> ""
        }
        if (resolvedModelId.isEmpty() && primitiveShape.isEmpty()) return emptyList()

        val label = if (resolvedModelId.isNotEmpty() && resolvedModelId != "__own__" && sceneDir != null) {
            val projectDir = SceneAssetManager.projectDirForScene(sceneDir)
            SceneAssetManager.loadShared(projectDir, sceneDir, SceneAssetManager.TYPE_MODELS)
                .firstOrNull { it.id == resolvedModelId }?.name ?: defaultLookName
        } else {
            defaultLookName
        }
        val seeded = listOf(
            ObjectLook(
                id = UUID.randomUUID().toString(),
                name = label,
                fileName = "",
                modelId = resolvedModelId,
                primitive = primitiveShape.trim().lowercase()
            )
        )
        saveMeta(objectDir, seeded)
        return seeded
    }

    fun addModelLook(objectDir: File, name: String, modelId: String): List<ObjectLook> {
        if (!objectDir.exists()) objectDir.mkdirs()
        val existing = load(objectDir).filter { it.isModel }.toMutableList()
        val id = UUID.randomUUID().toString()
        existing.add(
            ObjectLook(
                id = id,
                name = name.trim().ifEmpty { "Модель ${existing.size + 1}" },
                fileName = "",
                modelId = modelId
            )
        )
        saveOrder(objectDir, existing)
        return existing
    }

    fun addPrimitiveLook(objectDir: File, name: String, shape: String): List<ObjectLook> {
        if (!objectDir.exists()) objectDir.mkdirs()
        val existing = load(objectDir).filter { it.isModel }.toMutableList()
        val id = UUID.randomUUID().toString()
        existing.add(
            ObjectLook(
                id = id,
                name = name.trim().ifEmpty { "Фигура ${existing.size + 1}" },
                fileName = "",
                modelId = "",
                primitive = shape.trim().lowercase()
            )
        )
        saveOrder(objectDir, existing)
        return existing
    }

    fun saveOrder(objectDir: File, looks: List<ObjectLook>): Boolean {
        val ok = saveMeta(objectDir, looks)
        if (ok) syncPrimaryImage(objectDir, looks)
        return ok
    }

    fun addFromUri(context: Context, objectDir: File, name: String, uri: Uri): Pair<List<ObjectLook>, Boolean> {
        if (!objectDir.exists()) objectDir.mkdirs()
        val looksDir = File(objectDir, LOOKS_DIR).apply { mkdirs() }
        val existing = load(objectDir).toMutableList()
        val id = UUID.randomUUID().toString()
        val fileName = "$id.png"
        val target = File(looksDir, fileName)
        return if (copyNormalizedPng(context, uri, target)) {
            existing.add(ObjectLook(id = id, name = name.trim().ifEmpty { "Образ ${existing.size + 1}" }, fileName = fileName))
            val saved = saveOrder(objectDir, existing)
            existing to saved
        } else {
            try { target.delete() } catch (_: Exception) {}
            existing to false
        }
    }

    fun addFromFile(objectDir: File, name: String, sourceFile: File): List<ObjectLook> {
        if (!sourceFile.exists()) return load(objectDir)
        val looksDir = File(objectDir, LOOKS_DIR).apply { mkdirs() }
        val existing = load(objectDir).toMutableList()
        val id = UUID.randomUUID().toString()
        val fileName = "$id.png"
        return try {
            sourceFile.copyTo(File(looksDir, fileName), overwrite = true)
            existing.add(ObjectLook(id = id, name = name.trim().ifEmpty { "Образ ${existing.size + 1}" }, fileName = fileName))
            saveOrder(objectDir, existing)
            existing
        } catch (e: Exception) {
            Log.e(TAG, "Error copying look file", e)
            existing
        }
    }

    fun rename(objectDir: File, lookId: String, newName: String): List<ObjectLook> {
        val updated = load(objectDir).map {
            if (it.id == lookId) it.copy(name = newName.trim().ifEmpty { it.name }) else it
        }
        saveMeta(objectDir, updated)
        return updated
    }

    fun moveToFirst(objectDir: File, lookId: String): List<ObjectLook> {
        val list = load(objectDir).toMutableList()
        val idx = list.indexOfFirst { it.id == lookId }
        if (idx <= 0) return list
        val item = list.removeAt(idx)
        list.add(0, item)
        saveOrder(objectDir, list)
        return list
    }

    fun delete(objectDir: File, lookId: String): List<ObjectLook> {
        val list = load(objectDir).toMutableList()
        val target = list.firstOrNull { it.id == lookId } ?: return list
        list.remove(target)
        try {
            target.file(objectDir).delete()
        } catch (_: Exception) {
        }
        saveOrder(objectDir, list)
        if (list.isEmpty()) {
            try {
                File(objectDir, PRIMARY_IMAGE).delete()
            } catch (_: Exception) {
            }
        }
        return list
    }

    /** Сохранённый список пользовательских переменных сцены (в <sceneDir>/variables.json). */
    fun loadSceneVariables(sceneDir: File?): List<String> {
        if (sceneDir == null) return emptyList()
        val f = File(sceneDir, VARS_FILE)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i, "").trim()
                    if (s.isNotEmpty() && !contains(s)) add(s)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSceneVariable(sceneDir: File?, name: String): List<String> {
        val clean = name.trim()
        if (sceneDir == null || clean.isEmpty()) return loadSceneVariables(sceneDir)
        val existing = loadSceneVariables(sceneDir).toMutableList()
        if (existing.none { it.equals(clean, ignoreCase = true) }) {
            existing.add(clean)
            try {
                val arr = JSONArray()
                existing.forEach { arr.put(it) }
                File(sceneDir, VARS_FILE).writeText(arr.toString(2))
            } catch (e: Exception) {
                Log.e(TAG, "Error saving scene variables", e)
            }
        }
        return existing
    }

    private fun copyNormalizedPng(context: Context, uri: Uri, target: File, maxSide: Int = 1024): Boolean {
        val resolver = context.contentResolver
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val w0 = bounds.outWidth
            val h0 = bounds.outHeight
            if (w0 > 0 && h0 > 0) {
                var sample = 1
                while (maxOf(w0 / sample, h0 / sample) > maxSide * 2) sample *= 2
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
                if (decoded != null) {
                    return writeScaledPng(decoded, target, maxSide)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "BitmapFactory decode failed, trying fallback", e)
        }

        // Fallback 1: ImageDecoder on Android 9+ (handles HEIF/WebP/animated images)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            try {
                val source = android.graphics.ImageDecoder.createSource(resolver, uri)
                val decoded = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val side = maxOf(info.size.width, info.size.height)
                    if (side > maxSide) {
                        val k = maxSide.toFloat() / side
                        decoder.setTargetSize(
                            (info.size.width * k).toInt().coerceAtLeast(1),
                            (info.size.height * k).toInt().coerceAtLeast(1)
                        )
                    }
                }
                return writeScaledPng(decoded, target, maxSide)
            } catch (e: Exception) {
                Log.w(TAG, "ImageDecoder fallback failed", e)
            }
        }

        // Fallback 2: direct raw copy
        return try {
            resolver.openInputStream(uri)?.use { src ->
                FileOutputStream(target).use { out -> src.copyTo(out) }
            } ?: return false
            target.exists() && target.length() > 0
        } catch (e: Exception) {
            Log.e(TAG, "Raw stream copy failed for look image", e)
            false
        }
    }

    private fun writeScaledPng(decoded: Bitmap, target: File, maxSide: Int): Boolean {
        val side = maxOf(decoded.width, decoded.height)
        val finalBmp = if (side > maxSide) {
            val k = maxSide.toFloat() / side
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * k).toInt().coerceAtLeast(1),
                (decoded.height * k).toInt().coerceAtLeast(1),
                true
            ).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        return try {
            FileOutputStream(target).use { out -> finalBmp.compress(Bitmap.CompressFormat.PNG, 92, out) }
            target.exists() && target.length() > 0
        } finally {
            finalBmp.recycle()
        }
    }
}

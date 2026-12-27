package com.most.youblock

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class ProjectData(
    val id: String,
    val name: String,
    val pocketName: String,
    val isVertical: Boolean,
    val iconUri: String?,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
)

data class SceneData(
    val id: String,
    val name: String,
    val note: String,
    val iconUri: String?,
    val createdAt: Long = System.currentTimeMillis()
)

object ProjectManager {
    private const val TAG = "ProjectManager"
    private const val ROOT_DIR_NAME = "YouBlockProject"
    private const val LEGACY_DIR_NAME = "BasedProjects"
    private const val SCHEMA_VERSION = 1
    private const val PROJECT_META = "project.json"
    private const val SCENE_META = "scene.json"
    private const val SCENES_DIR = "scenes"
    private const val ICON_FILE = "icon.png"
    private const val TMP_SUFFIX = ".tmp"

    // ---------- Доступ и корневая папка ----------

    fun hasStorageAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED
        }

    @Suppress("DEPRECATION")
    private fun getRootDir(): File {
        val root = File(Environment.getExternalStorageDirectory(), ROOT_DIR_NAME)
        if (!root.exists() && !root.mkdirs()) {
            Log.e(TAG, "Failed to create root dir: ${root.absolutePath}")
        }
        return root
    }

    // Скрывает YouBlockProject от галереи: .nomedia в корне действует и на вложенные папки
    fun hideFromGallery(context: Context) {
        val root = getRootDir()
        val marker = File(root, ".nomedia")
        if (!marker.exists()) {
            try {
                marker.createNewFile()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create .nomedia", e)
                return
            }
        }
        android.media.MediaScannerConnection.scanFile(context, arrayOf(root.absolutePath), null, null)
    }

    // ---------- Вспомогательные функции ----------

    private fun sanitizeName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifEmpty { "untitled" }
    }

    // Свободное имя папки: "Имя", "Имя (1)", "Имя (2)"...
    private fun uniqueDir(parent: File, baseName: String): File {
        val safe = sanitizeName(baseName)
        var candidate = File(parent, safe)
        var counter = 1
        while (candidate.exists()) {
            candidate = File(parent, "$safe ($counter)")
            counter++
        }
        return candidate
    }

    // Защита от удаления чего-либо за пределами корня
    private fun isInside(child: File, parent: File): Boolean =
        try {
            child.canonicalPath.startsWith(parent.canonicalPath + File.separator)
        } catch (e: Exception) {
            false
        }

    private fun deleteDirSafely(dir: File, root: File): Boolean =
        isInside(dir, root) && dir.deleteRecursively()

    private fun readMeta(dir: File, metaName: String): JSONObject? =
        try {
            JSONObject(File(dir, metaName).readText())
        } catch (e: Exception) {
            null
        }

    // Атомарная запись: сначала .tmp, затем переименование
    private fun writeMeta(dir: File, metaName: String, obj: JSONObject): Boolean {
        return try {
            obj.put("schemaVersion", SCHEMA_VERSION)
            val target = File(dir, metaName)
            val tmp = File(dir, metaName + TMP_SUFFIX)
            tmp.writeText(obj.toString())
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) return false
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error writing $metaName in ${dir.name}", e)
            false
        }
    }

    private fun updateMeta(dir: File, metaName: String, change: (JSONObject) -> Unit): Boolean {
        val obj = readMeta(dir, metaName) ?: return false
        change(obj)
        return writeMeta(dir, metaName, obj)
    }

    private fun findDirById(parent: File, metaName: String, id: String): File? {
        val dirs = parent.listFiles { f -> f.isDirectory } ?: return null
        return dirs.firstOrNull { readMeta(it, metaName)?.optString("id") == id }
    }

    private fun findProjectDir(projectId: String): File? =
        findDirById(getRootDir(), PROJECT_META, projectId)

    private fun scenesDirOf(projectDir: File): File = File(projectDir, SCENES_DIR)

    private fun findSceneDir(projectId: String, sceneId: String): File? {
        val project = findProjectDir(projectId) ?: return null
        return findDirById(scenesDirOf(project), SCENE_META, sceneId)
    }

    // Иконка всегда лежит как icon.png в папке объекта, путь не храним
    private fun resolveIcon(dir: File): String? {
        val icon = File(dir, ICON_FILE)
        return if (icon.exists() && icon.length() > 0) icon.absolutePath else null
    }

    private fun copyIcon(context: Context, uri: Uri, dir: File): Boolean {
        return try {
            val target = File(dir, ICON_FILE)
            val input = context.contentResolver.openInputStream(uri) ?: return false
            input.use { source -> FileOutputStream(target).use { source.copyTo(it) } }
            target.length() > 0
        } catch (e: Exception) {
            Log.e(TAG, "Error saving icon", e)
            false
        }
    }

    // ---------- Миграция из старой папки приложения ----------

    fun migrateLegacy(context: Context) {
        val legacyBase = context.getExternalFilesDir(null) ?: return
        val legacyRoot = File(legacyBase, LEGACY_DIR_NAME)
        if (!legacyRoot.isDirectory || !hasStorageAccess()) return

        val root = getRootDir()
        val legacyDirs = legacyRoot.listFiles { f -> f.isDirectory } ?: return

        for (dir in legacyDirs) {
            val meta = readMeta(dir, PROJECT_META) ?: continue
            val id = meta.optString("id", "")
            if (id.isEmpty() || findDirById(root, PROJECT_META, id) != null) continue

            val target = uniqueDir(root, meta.optString("name", dir.name))
            try {
                dir.copyRecursively(target, overwrite = false)
            } catch (e: Exception) {
                Log.e(TAG, "Migration failed for ${dir.name}", e)
                deleteDirSafely(target, root)
            }
        }
    }

    // ---------- Проекты ----------

    // ---------- Уникальность названий ----------

    fun isProjectNameTaken(name: String, excludeId: String? = null): Boolean {
        val dirs = getRootDir().listFiles { f -> f.isDirectory } ?: return false
        return dirs.any { dir ->
            val obj = readMeta(dir, PROJECT_META) ?: return@any false
            obj.optString("id") != excludeId &&
                obj.optString("name").equals(name.trim(), ignoreCase = true)
        }
    }

    fun isSceneNameTaken(projectId: String, name: String, excludeId: String? = null): Boolean {
        val project = findProjectDir(projectId) ?: return false
        val dirs = scenesDirOf(project).listFiles { f -> f.isDirectory } ?: return false
        return dirs.any { dir ->
            val obj = readMeta(dir, SCENE_META) ?: return@any false
            obj.optString("id") != excludeId &&
                obj.optString("name").equals(name.trim(), ignoreCase = true)
        }
    }

    // Имя копии: убирает уже стоящий суффикс копии и добавляет один новый
    fun copyName(name: String, suffix: String): String {
        val base = name.replace(Regex(Regex.escape(" ($suffix)") + "( \\d+)?$"), "")
        return "$base ($suffix)"
    }

    private fun uniqueName(base: String, taken: (String) -> Boolean): String {
        if (!taken(base)) return base
        var i = 2
        while (taken("$base $i")) i++
        return "$base $i"
    }

    private fun latestModifiedTime(dir: File): Long {
        return try {
            dir.walkTopDown()
                .maxDepth(4)
                .filter { !it.name.endsWith(TMP_SUFFIX) }
                .maxOfOrNull { it.lastModified() } ?: dir.lastModified()
        } catch (_: Exception) {
            dir.lastModified()
        }
    }

    fun touchProject(projectId: String, now: Long = System.currentTimeMillis()) {
        val dir = findProjectDir(projectId) ?: return
        updateMeta(dir, PROJECT_META) { it.put("updatedAt", now) }
    }

    fun loadProjects(context: Context): List<ProjectData> {
        val dirs = getRootDir().listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val obj = readMeta(dir, PROJECT_META) ?: return@mapNotNull null
            val createdAt = obj.optLong("createdAt", dir.lastModified())
            val storedUpdatedAt = obj.optLong("updatedAt", createdAt)
            val effectiveUpdatedAt = maxOf(storedUpdatedAt, latestModifiedTime(dir))
            ProjectData(
                id = obj.optString("id", dir.name),
                name = obj.optString("name", dir.name),
                pocketName = obj.optString("pocketName", "com.example.myapp"),
                isVertical = obj.optBoolean("isVertical", true),
                iconUri = resolveIcon(dir),
                createdAt = createdAt,
                updatedAt = effectiveUpdatedAt
            )
        }.sortedByDescending { it.updatedAt }
    }

    fun saveProject(context: Context, project: ProjectData, sourceImageUri: Uri?): Boolean {
        if (isProjectNameTaken(project.name)) return false
        val dir = uniqueDir(getRootDir(), project.name)
        if (!dir.mkdirs()) {
            Log.e(TAG, "Failed to create project dir: ${dir.absolutePath}")
            return false
        }
        sourceImageUri?.let { copyIcon(context, it, dir) }

        return writeMeta(dir, PROJECT_META, JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("pocketName", project.pocketName)
            put("isVertical", project.isVertical)
            put("createdAt", project.createdAt)
            put("updatedAt", project.updatedAt)
        })
    }

    fun renameProject(context: Context, projectId: String, newName: String): Boolean {
        if (isProjectNameTaken(newName, projectId)) return false
        val dir = findProjectDir(projectId) ?: return false
        return updateMeta(dir, PROJECT_META) {
            it.put("name", newName)
            it.put("updatedAt", System.currentTimeMillis())
        }
    }

    fun updateProjectOptions(
        context: Context,
        projectId: String,
        name: String,
        pocketName: String,
        isVertical: Boolean
    ): Boolean {
        if (isProjectNameTaken(name, projectId)) return false
        val dir = findProjectDir(projectId) ?: return false
        return updateMeta(dir, PROJECT_META) {
            it.put("name", name)
            it.put("pocketName", pocketName)
            it.put("isVertical", isVertical)
            it.put("updatedAt", System.currentTimeMillis())
        }
    }

    fun updateProjectIcon(context: Context, projectId: String, sourceImageUri: Uri): Boolean {
        val dir = findProjectDir(projectId) ?: return false
        return try {
            val target = File(dir, ICON_FILE)
            val tmp = File(dir, ICON_FILE + TMP_SUFFIX)
            val input = context.contentResolver.openInputStream(sourceImageUri) ?: return false
            input.use { source -> FileOutputStream(tmp).use { source.copyTo(it) } }
            if (tmp.length() <= 0L) {
                tmp.delete()
                return false
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.delete()
                    return false
                }
            }
            updateMeta(dir, PROJECT_META) { it.put("updatedAt", System.currentTimeMillis()) }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error updating project icon", e)
            false
        }
    }

    fun removeProjectIcon(projectId: String): Boolean {
        val dir = findProjectDir(projectId) ?: return false
        val icon = File(dir, ICON_FILE)
        val ok = !icon.exists() || icon.delete()
        if (ok) updateMeta(dir, PROJECT_META) { it.put("updatedAt", System.currentTimeMillis()) }
        return ok
    }

    fun deleteProject(context: Context, projectId: String): Boolean {
        val dir = findProjectDir(projectId) ?: return false
        return deleteDirSafely(dir, getRootDir())
    }

    fun copyProject(context: Context, projectId: String, newName: String): Boolean {
        val root = getRootDir()
        val src = findDirById(root, PROJECT_META, projectId) ?: return false
        val finalName = uniqueName(newName) { isProjectNameTaken(it) }
        val dst = uniqueDir(root, finalName)
        return try {
            src.copyRecursively(dst, overwrite = false)
            val now = System.currentTimeMillis()
            updateMeta(dst, PROJECT_META) {
                it.put("id", UUID.randomUUID().toString())
                it.put("name", finalName)
                it.put("createdAt", now)
                it.put("updatedAt", now)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error copying project", e)
            deleteDirSafely(dst, root)
            false
        }
    }

    fun getProjectDir(projectId: String): File? = findProjectDir(projectId)

    fun uniqueProjectName(base: String): String = uniqueName(base) { isProjectNameTaken(it) }

    fun importProjectDir(sourceProjectDir: File): ProjectData? {
        val meta = readMeta(sourceProjectDir, PROJECT_META) ?: return null
        val rawName = meta.optString("name", sourceProjectDir.name).trim().ifEmpty { "Imported" }
        val finalName = uniqueProjectName(rawName)
        val root = getRootDir()
        val dst = uniqueDir(root, finalName)
        return try {
            sourceProjectDir.copyRecursively(dst, overwrite = false)
            val newId = UUID.randomUUID().toString()
            val createdAt = System.currentTimeMillis()
            val pocketName = meta.optString("pocketName", "com.example.myapp")
                .trim()
                .ifEmpty { "com.example.myapp" }
            val isVertical = meta.optBoolean("isVertical", true)
            val updated = JSONObject(meta.toString()).apply {
                put("id", newId)
                put("name", finalName)
                put("pocketName", pocketName)
                put("isVertical", isVertical)
                put("createdAt", createdAt)
                put("updatedAt", createdAt)
            }
            if (!writeMeta(dst, PROJECT_META, updated)) {
                deleteDirSafely(dst, root)
                return null
            }
            ProjectData(
                id = newId,
                name = finalName,
                pocketName = pocketName,
                isVertical = isVertical,
                iconUri = resolveIcon(dst),
                createdAt = createdAt,
                updatedAt = createdAt
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error importing project", e)
            deleteDirSafely(dst, root)
            null
        }
    }

    // ---------- Сцены ----------

    fun loadScenes(context: Context, projectId: String): List<SceneData> {
        val project = findProjectDir(projectId) ?: return emptyList()
        val dirs = scenesDirOf(project).listFiles { f -> f.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { dir ->
            val obj = readMeta(dir, SCENE_META) ?: return@mapNotNull null
            SceneData(
                id = obj.optString("id", dir.name),
                name = obj.optString("name", dir.name),
                note = obj.optString("note", ""),
                iconUri = resolveIcon(dir),
                createdAt = obj.optLong("createdAt", dir.lastModified())
            )
        }.sortedBy { it.createdAt }
    }

    fun saveScene(context: Context, projectId: String, scene: SceneData, sourceImageUri: Uri?): Boolean {
        val project = findProjectDir(projectId)
        if (project == null) {
            Log.e(TAG, "Project not found: $projectId")
            return false
        }
        val scenesDir = scenesDirOf(project)
        if (!scenesDir.exists()) scenesDir.mkdirs()

        if (isSceneNameTaken(projectId, scene.name)) return false
        val dir = uniqueDir(scenesDir, scene.name)
        if (!dir.mkdirs()) {
            Log.e(TAG, "Failed to create scene dir: ${dir.absolutePath}")
            return false
        }
        sourceImageUri?.let { copyIcon(context, it, dir) }

        val ok = writeMeta(dir, SCENE_META, JSONObject().apply {
            put("id", scene.id)
            put("name", scene.name)
            put("note", scene.note)
            put("createdAt", scene.createdAt)
        })
        if (ok) updateMeta(project, PROJECT_META) { it.put("updatedAt", System.currentTimeMillis()) }
        return ok
    }

    fun getSceneDir(projectId: String, sceneId: String): File? = findSceneDir(projectId, sceneId)

    fun getSceneMode(projectId: String, sceneId: String): String {
        val dir = findSceneDir(projectId, sceneId) ?: return "2d"
        return readMeta(dir, SCENE_META)?.optString("mode", "2d") ?: "2d"
    }

    fun setSceneMode(projectId: String, sceneId: String, mode: String): Boolean {
        val dir = findSceneDir(projectId, sceneId) ?: return false
        val ok = updateMeta(dir, SCENE_META) { it.put("mode", mode) }
        if (ok) touchProject(projectId)
        return ok
    }

    fun renameScene(context: Context, projectId: String, sceneId: String, newName: String): Boolean {
        if (isSceneNameTaken(projectId, newName, sceneId)) return false
        val dir = findSceneDir(projectId, sceneId) ?: return false
        val ok = updateMeta(dir, SCENE_META) { it.put("name", newName) }
        if (ok) touchProject(projectId)
        return ok
    }

    fun updateSceneOptions(
        context: Context,
        projectId: String,
        sceneId: String,
        name: String,
        note: String
    ): Boolean {
        if (isSceneNameTaken(projectId, name, sceneId)) return false
        val dir = findSceneDir(projectId, sceneId) ?: return false
        val ok = updateMeta(dir, SCENE_META) {
            it.put("name", name)
            it.put("note", note)
        }
        if (ok) touchProject(projectId)
        return ok
    }

    fun deleteScene(context: Context, projectId: String, sceneId: String): Boolean {
        val dir = findSceneDir(projectId, sceneId) ?: return false
        val project = findProjectDir(projectId) ?: return false
        val ok = deleteDirSafely(dir, scenesDirOf(project))
        if (ok) updateMeta(project, PROJECT_META) { it.put("updatedAt", System.currentTimeMillis()) }
        return ok
    }

    fun copyScene(context: Context, projectId: String, sceneId: String, newName: String): Boolean {
        val src = findSceneDir(projectId, sceneId) ?: return false
        val scenesDir = src.parentFile ?: return false
        val finalName = uniqueName(newName) { isSceneNameTaken(projectId, it) }
        val dst = uniqueDir(scenesDir, finalName)
        return try {
            src.copyRecursively(dst, overwrite = false)
            val ok = updateMeta(dst, SCENE_META) {
                it.put("id", UUID.randomUUID().toString())
                it.put("name", finalName)
                it.put("createdAt", System.currentTimeMillis())
            }
            if (ok) touchProject(projectId)
            ok
        } catch (e: Exception) {
            Log.e(TAG, "Error copying scene", e)
            deleteDirSafely(dst, scenesDir)
            false
        }
    }
}
package com.most.youblock.export

import android.content.Context
import android.net.Uri
import com.most.youblock.ProjectData
import com.most.youblock.ProjectManager
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Экспорт и импорт проектов в формате .yb (ZIP-архив папки проекта).
 * При импорте защищает от Zip Slip и чрезмерного размера архива.
 */
object ProjectArchiveManager {

    private const val MAX_ENTRIES = 5000
    private const val MAX_TOTAL_BYTES = 512L * 1024L * 1024L // 512 МБ
    private const val PROJECT_META = "project.json"

    fun suggestYbFileName(projectName: String): String {
        val safe = projectName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "project" }
        return "$safe.yb"
    }

    fun exportYb(context: Context, project: ProjectData, destUri: Uri): Result<Unit> {
        return try {
            val projectDir = ProjectManager.getProjectDir(project.id)
                ?: return Result.failure(IllegalStateException("Папка проекта не найдена"))

            val outStream = context.contentResolver.openOutputStream(destUri)
                ?: return Result.failure(IllegalStateException("Не удалось открыть файл для записи"))

            outStream.use { raw ->
                ZipOutputStream(BufferedOutputStream(raw, 64 * 1024)).use { zos ->
                    zos.setLevel(Deflater.DEFAULT_COMPRESSION)
                    writeDirectoryToZip(projectDir, projectDir, zos)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun writeDirectoryToZip(root: File, current: File, zos: ZipOutputStream) {
        val children = current.listFiles() ?: return
        val buffer = ByteArray(32 * 1024)
        for (file in children) {
            if (file.name == ".nomedia" || file.name.endsWith(".tmp")) continue
            if (file.isDirectory) {
                writeDirectoryToZip(root, file, zos)
            } else {
                val relPath = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val entry = ZipEntry(relPath)
                entry.time = file.lastModified()
                zos.putNextEntry(entry)
                FileInputStream(file).use { fis ->
                    while (true) {
                        val read = fis.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                }
                zos.closeEntry()
            }
        }
    }

    fun importYb(context: Context, srcUri: Uri): Result<ProjectData> {
        val tempRoot = File(context.cacheDir, "yb_import_${UUID.randomUUID()}")
        return try {
            if (!tempRoot.mkdirs()) {
                return Result.failure(IllegalStateException("Не удалось создать временную папку"))
            }
            val canonicalRoot = tempRoot.canonicalPath + File.separator

            val inStream = context.contentResolver.openInputStream(srcUri)
                ?: return Result.failure(IllegalStateException("Не удалось открыть выбранный файл"))

            var entryCount = 0
            var totalBytes = 0L
            val buffer = ByteArray(32 * 1024)

            inStream.use { raw ->
                ZipInputStream(BufferedInputStream(raw, 64 * 1024)).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        entryCount++
                        if (entryCount > MAX_ENTRIES) {
                            throw IllegalStateException("В архиве слишком много файлов")
                        }
                        val outFile = File(tempRoot, entry.name)
                        if (!outFile.canonicalPath.startsWith(canonicalRoot)) {
                            throw SecurityException("Недопустимый путь в архиве: ${entry.name}")
                        }
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val read = zis.read(buffer)
                                    if (read <= 0) break
                                    totalBytes += read
                                    if (totalBytes > MAX_TOTAL_BYTES) {
                                        throw IllegalStateException("Размер проекта превышает допустимый лимит")
                                    }
                                    fos.write(buffer, 0, read)
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }

            val projectRoot = locateProjectRoot(tempRoot)
                ?: return Result.failure(IllegalArgumentException("В архиве не найден project.json"))

            // Проверяем, что project.json — валидный JSON
            JSONObject(File(projectRoot, PROJECT_META).readText())

            val imported = ProjectManager.importProjectDir(projectRoot)
                ?: return Result.failure(IllegalStateException("Не удалось сохранить импортированный проект"))

            Result.success(imported)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                tempRoot.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    /** Поддерживает project.json как в корне архива, так и внутри одной корневой папки. */
    private fun locateProjectRoot(extractDir: File): File? {
        if (File(extractDir, PROJECT_META).isFile) return extractDir
        val entries = extractDir.listFiles { f -> !f.name.startsWith("__MACOSX") } ?: return null
        val dirs = entries.filter { it.isDirectory }
        if (dirs.size == 1 && File(dirs[0], PROJECT_META).isFile) return dirs[0]
        return null
    }
}

package com.most.youblock.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.security.KeyPairGeneratorSpec
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import com.most.youblock.AppSettings
import com.most.youblock.LanguageManager
import com.most.youblock.ProjectData
import com.most.youblock.ProjectManager
import com.most.youblock.common.R
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Calendar
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal

/**
 * Сборщик автономного APK на устройстве на базе лёгкого шаблона плеера (assets/player_template.apk):
 * в итоговый APK попадает только плеер (libGDX + :core) и файлы проекта,
 * без редактора, Jetpack Compose, Coil, Media3 и меню симулятора.
 */
object ApkExporter {

    private const val PLAYER_TEMPLATE_ASSET = "player_template.apk"
    private const val ASSET_PROJECT_DIR = "youblock_project"
    private const val STAMP_FILE = "export_stamp.txt"
    private const val KEY_ALIAS = "youblock_export_signing_key"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"

    fun suggestApkFileName(projectName: String): String {
        val safe = projectName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "game" }
        return "$safe.apk"
    }

    /** Возвращает размер итогового подписанного APK в байтах. */
    fun exportApk(
        context: Context,
        project: ProjectData,
        destUri: Uri,
        onProgress: (String) -> Unit
    ): Result<Long> {
        val tempDir = File(context.cacheDir, "apk_export_${UUID.randomUUID()}")
        return try {
            val projectDir = ProjectManager.getProjectDir(project.id)
                ?: return Result.failure(IllegalStateException("Папка проекта не найдена"))

            val scenesDir = File(projectDir, "scenes")
            val hasScenes = scenesDir.isDirectory && (scenesDir.listFiles { f -> f.isDirectory }?.isNotEmpty() == true)
            if (!hasScenes) {
                return Result.failure(IllegalStateException(LanguageManager.get("apk_empty_project")))
            }

            if (!tempDir.mkdirs()) {
                return Result.failure(IllegalStateException("Не удалось создать временную папку"))
            }

            onProgress(LanguageManager.get("exporting_apk_pack"))

            val templateApk = File(tempDir, "template.apk")
            try {
                context.assets.open(PLAYER_TEMPLATE_ASSET).use { input ->
                    FileOutputStream(templateApk).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                }
            } catch (_: Exception) {
                return Result.failure(IllegalStateException(LanguageManager.get("missing_player_template")))
            }

            val unsignedApk = File(tempDir, "unsigned.apk")
            val signedApk = File(tempDir, "signed.apk")
            val iconBitmap = loadProjectIcon(context, projectDir)

            try {
                buildUnsignedApk(
                    sourceApk = templateApk,
                    projectDir = projectDir,
                    project = project,
                    iconBitmap = iconBitmap,
                    outputApk = unsignedApk
                )
            } finally {
                iconBitmap?.recycle()
            }

            onProgress(LanguageManager.get("exporting_apk_sign"))
            signApk(context, unsignedApk, signedApk)

            val outStream = context.contentResolver.openOutputStream(destUri)
                ?: return Result.failure(IllegalStateException("Не удалось открыть файл для записи"))

            outStream.use { raw ->
                FileInputStream(signedApk).use { fis ->
                    fis.copyTo(raw, bufferSize = 64 * 1024)
                }
            }

            Result.success(signedApk.length())
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            try {
                tempDir.deleteRecursively()
            } catch (_: Exception) {
            }
        }
    }

    private fun loadProjectIcon(context: Context, projectDir: File): Bitmap? {
        val iconFile = File(projectDir, "icon.png")
        if (iconFile.exists() && iconFile.length() > 0L) {
            decodeSampledFile(iconFile, 512)?.let { return it }
        }
        return try {
            BitmapFactory.decodeResource(context.resources, R.drawable.deficon)
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeIcon(source: Bitmap, sizePx: Int, isWebp: Boolean): ByteArray {
        val target = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        // Заполняем иконку целиком без рамок и уменьшения (center-crop, как в карточке проекта)
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)
        val cropSize = minOf(srcW, srcH)
        val srcLeft = (srcW - cropSize) / 2
        val srcTop = (srcH - cropSize) / 2
        val srcRect = Rect(srcLeft, srcTop, srcLeft + cropSize, srcTop + cropSize)
        val dstRect = Rect(0, 0, sizePx, sizePx)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)

        val baos = ByteArrayOutputStream()
        val format = when {
            isWebp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> Bitmap.CompressFormat.WEBP_LOSSY
            isWebp -> @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP
            else -> Bitmap.CompressFormat.PNG
        }
        target.compress(format, 85, baos)
        target.recycle()
        return baos.toByteArray()
    }

    private fun buildUnsignedApk(
        sourceApk: File,
        projectDir: File,
        project: ProjectData,
        iconBitmap: Bitmap?,
        outputApk: File
    ) {
        val iconCache = HashMap<String, ByteArray>()
        fun getIconReplacement(entryName: String): ByteArray? {
            if (iconBitmap == null) return null
            val lower = entryName.lowercase()
            val isWebp = lower.endsWith(".webp")
            val isPng = lower.endsWith(".png")
            if (!isWebp && !isPng) return null
            if (lower.contains("background")) return null

            // В release-сборке :player AGP сокращает имена res/mipmap-*/ic_launcher*.webp -> res/xx.webp,
            // и все .webp файлы внутри :player — это именно иконки запуска.
            val isNamedLauncher = lower.contains("ic_launcher")
            val isShortenedPlayerWebp = isWebp && lower.startsWith("res/") && !lower.substring(4).contains('/')
            if (!isNamedLauncher && !isShortenedPlayerWebp) return null

            val sizePx = when {
                isShortenedPlayerWebp -> 432
                lower.contains("xxxhdpi") -> if (lower.contains("foreground")) 432 else 192
                lower.contains("xxhdpi") -> if (lower.contains("foreground")) 324 else 144
                lower.contains("xhdpi") -> if (lower.contains("foreground")) 216 else 96
                lower.contains("hdpi") -> if (lower.contains("foreground")) 162 else 72
                lower.contains("mdpi") -> if (lower.contains("foreground")) 108 else 48
                else -> 432
            }
            val key = "${sizePx}_${isWebp}"
            return iconCache.getOrPut(key) { encodeIcon(iconBitmap, sizePx, isWebp) }
        }

        val buffer = ByteArray(64 * 1024)
        ZipFile(sourceApk).use { zip ->
            val countingOut = CountingOutputStream(BufferedOutputStream(FileOutputStream(outputApk), 64 * 1024))
            ZipOutputStream(countingOut).use { zos ->
                zos.setLevel(Deflater.DEFAULT_COMPRESSION)

                val entries = zip.entries()
                while (entries.hasMoreElements()) {
                    val srcEntry = entries.nextElement()
                    val name = srcEntry.name
                    if (shouldSkipEntry(name)) continue

                    when {
                        name == "AndroidManifest.xml" -> {
                            val raw = zip.getInputStream(srcEntry).use { it.readBytes() }
                            val patched = BinaryXmlPatcher.patchManifest(
                                axmlBytes = raw,
                                newPackage = project.pocketName,
                                newAppName = project.name
                            )
                            writeDeflatedBytes(zos, name, patched)
                        }
                        else -> {
                            val iconOverride = getIconReplacement(name)
                            if (iconOverride != null) {
                                if (srcEntry.method == ZipEntry.STORED) {
                                    writeStoredBytesAligned(zos, countingOut, name, iconOverride, alignment = 4)
                                } else {
                                    writeDeflatedBytes(zos, name, iconOverride)
                                }
                            } else if (name == "resources.arsc" || srcEntry.method == ZipEntry.STORED) {
                                val bytes = zip.getInputStream(srcEntry).use { it.readBytes() }
                                val alignment = if (name.startsWith("lib/") && name.endsWith(".so")) 16384 else 4
                                writeStoredBytesAligned(zos, countingOut, name, bytes, alignment)
                            } else {
                                val dstEntry = ZipEntry(name)
                                zos.putNextEntry(dstEntry)
                                zip.getInputStream(srcEntry).use { input ->
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read <= 0) break
                                        zos.write(buffer, 0, read)
                                    }
                                }
                                zos.closeEntry()
                                zos.flush()
                            }
                        }
                    }
                }

                val stamp = "${project.id}:${System.currentTimeMillis()}:${UUID.randomUUID()}".toByteArray(Charsets.UTF_8)
                writeDeflatedBytes(zos, "assets/$ASSET_PROJECT_DIR/$STAMP_FILE", stamp)

                writeProjectAssets(projectDir, projectDir, zos, buffer)
            }
        }
    }

    private fun shouldSkipEntry(name: String): Boolean {
        if (name.startsWith("META-INF/")) {
            val upper = name.uppercase()
            if (upper == "META-INF/MANIFEST.MF" ||
                upper.endsWith(".SF") ||
                upper.endsWith(".RSA") ||
                upper.endsWith(".DSA") ||
                upper.endsWith(".EC")
            ) {
                return true
            }
        }
        if (name.startsWith("assets/$ASSET_PROJECT_DIR/")) return true
        return false
    }

    private fun writeDeflatedBytes(zos: ZipOutputStream, name: String, data: ByteArray) {
        val entry = ZipEntry(name)
        entry.method = ZipEntry.DEFLATED
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
        zos.flush()
    }

    private fun writeStoredBytesAligned(
        zos: ZipOutputStream,
        countingOut: CountingOutputStream,
        name: String,
        data: ByteArray,
        alignment: Int
    ) {
        zos.flush()
        val crc = CRC32().apply { update(data) }.value
        val nameLen = name.toByteArray(Charsets.UTF_8).size
        val dataStart = countingOut.count + 30L + nameLen
        val pad = ((alignment - (dataStart % alignment)) % alignment).toInt()

        val entry = ZipEntry(name)
        entry.method = ZipEntry.STORED
        entry.size = data.size.toLong()
        entry.compressedSize = data.size.toLong()
        entry.crc = crc
        if (pad > 0) {
            entry.extra = ByteArray(pad)
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
        zos.flush()
    }

    private fun writeProjectAssets(root: File, current: File, zos: ZipOutputStream, buffer: ByteArray) {
        val children = current.listFiles() ?: return
        for (file in children) {
            if (file.name == ".nomedia" || file.name.endsWith(".tmp")) continue
            if (file.isDirectory) {
                writeProjectAssets(root, file, zos, buffer)
            } else {
                val rel = file.relativeTo(root).path.replace(File.separatorChar, '/')
                val entry = ZipEntry("assets/$ASSET_PROJECT_DIR/$rel")
                entry.method = ZipEntry.DEFLATED
                zos.putNextEntry(entry)
                FileInputStream(file).use { fis ->
                    while (true) {
                        val read = fis.read(buffer)
                        if (read <= 0) break
                        zos.write(buffer, 0, read)
                    }
                }
                zos.closeEntry()
                zos.flush()
            }
        }
    }

    private fun signApk(context: Context, inputApk: File, outputApk: File) {
        val (privateKey, certs) = getOrCreateSigningIdentity(context)
        val signerConfig = ApkSigner.SignerConfig.Builder(
            KEY_ALIAS,
            privateKey,
            certs
        ).build()

        ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setMinSdkVersion(21)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(false)
            .setOtherSignersSignaturesPreserved(false)
            .setCreatedBy("YouBlock")
            .build()
            .sign()
    }

    private fun getOrCreateSigningIdentity(context: Context): Pair<PrivateKey, List<X509Certificate>> {
        if (AppSettings.getSigningKeyFile(context) != null) {
            return AppSettings.loadCustomSigningIdentity(context).getOrThrow()
        }
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!ks.containsAlias(KEY_ALIAS)) {
            generateSigningKey(context)
            ks.load(null)
        }
        val entry = ks.getEntry(KEY_ALIAS, null) as KeyStore.PrivateKeyEntry
        val cert = entry.certificate as X509Certificate
        return entry.privateKey to listOf(cert)
    }

    private fun generateSigningKey(context: Context) {
        val notBefore = Calendar.getInstance()
        val notAfter = Calendar.getInstance().apply { add(Calendar.YEAR, 25) }
        val subject = X500Principal("CN=YouBlock Export")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(subject)
                .setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(notBefore.time)
                .setCertificateNotAfter(notAfter.time)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
        } else {
            @Suppress("DEPRECATION")
            val kpg = KeyPairGenerator.getInstance("RSA", ANDROID_KEYSTORE)
            @Suppress("DEPRECATION")
            val spec = KeyPairGeneratorSpec.Builder(context)
                .setAlias(KEY_ALIAS)
                .setSubject(subject)
                .setSerialNumber(BigInteger.ONE)
                .setStartDate(notBefore.time)
                .setEndDate(notAfter.time)
                .setKeySize(2048)
                .build()
            kpg.initialize(spec)
            kpg.generateKeyPair()
        }
    }

    private class CountingOutputStream(out: OutputStream) : FilterOutputStream(out) {
        var count: Long = 0L
            private set

        override fun write(b: Int) {
            out.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            count += len
        }
    }
}

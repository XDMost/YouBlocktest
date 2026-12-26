package com.most.youblock

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate

/**
 * Локальные настройки приложения.
 * Все значения и файл подписи разработчика хранятся исключительно на устройстве
 * в приватном хранилище приложения.
 */
object AppSettings {
    private const val PREFS_NAME = "youblock_settings"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_CONFIRM_DELETE = "confirm_delete"
    private const val KEY_AUTOFILL_PARAMS = "autofill_params"
    private const val KEY_SIGNING_FILE_NAME = "signing_file_name"
    private const val KEY_SIGNING_ALIAS = "signing_alias"
    private const val KEY_SIGNING_STORE_PASS = "signing_store_pass"
    private const val KEY_SIGNING_KEY_PASS = "signing_key_pass"

    private const val SIGNING_DIR_NAME = "signing"
    private const val SIGNING_FILE_NAME = "developer_keystore"
    private const val MAX_KEYSTORE_BYTES = 5L * 1024L * 1024L

    const val LANG_RU = "ru"
    const val LANG_EN = "en"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLanguage(context: Context): String {
        val saved = prefs(context).getString(KEY_LANGUAGE, LANG_RU) ?: LANG_RU
        return if (saved == LANG_EN) LANG_EN else LANG_RU
    }

    fun setLanguage(context: Context, lang: String) {
        val normalized = if (lang == LANG_EN) LANG_EN else LANG_RU
        prefs(context).edit().putString(KEY_LANGUAGE, normalized).apply()
    }

    fun isConfirmDeleteEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_CONFIRM_DELETE, true)

    fun setConfirmDeleteEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_CONFIRM_DELETE, enabled).apply()
    }

    fun isAutofillEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTOFILL_PARAMS, true)

    fun setAutofillEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTOFILL_PARAMS, enabled).apply()
    }

    // ---------- Файл подписи разработчика (Keystore) ----------

    fun getSigningKeyFile(context: Context): File? {
        val file = File(File(context.applicationContext.filesDir, SIGNING_DIR_NAME), SIGNING_FILE_NAME)
        return file.takeIf { it.isFile && it.length() > 0L }
    }

    fun getSigningKeyName(context: Context): String =
        prefs(context).getString(KEY_SIGNING_FILE_NAME, "") ?: ""

    fun getSigningKeyAlias(context: Context): String =
        prefs(context).getString(KEY_SIGNING_ALIAS, "") ?: ""

    fun getSigningStorePassword(context: Context): String =
        prefs(context).getString(KEY_SIGNING_STORE_PASS, "") ?: ""

    fun getSigningKeyPassword(context: Context): String =
        prefs(context).getString(KEY_SIGNING_KEY_PASS, "") ?: ""

    fun setSigningCredentials(context: Context, alias: String, storePassword: String, keyPassword: String) {
        prefs(context).edit()
            .putString(KEY_SIGNING_ALIAS, alias.trim())
            .putString(KEY_SIGNING_STORE_PASS, storePassword)
            .putString(KEY_SIGNING_KEY_PASS, keyPassword)
            .apply()
    }

    fun saveSigningKeyFile(context: Context, uri: Uri): Result<String> {
        return try {
            val appCtx = context.applicationContext
            val displayName = resolveDisplayName(appCtx, uri).ifBlank { "keystore.p12" }
            val dir = File(appCtx.filesDir, SIGNING_DIR_NAME)
            if (!dir.exists() && !dir.mkdirs()) {
                return Result.failure(IllegalStateException("Не удалось создать папку для ключа"))
            }
            val dest = File(dir, SIGNING_FILE_NAME)
            val temp = File(dir, "$SIGNING_FILE_NAME.tmp")

            val input = appCtx.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Не удалось открыть выбранный файл"))

            var totalBytes = 0L
            input.use { ins ->
                FileOutputStream(temp).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = ins.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_KEYSTORE_BYTES) {
                            throw IllegalStateException("Файл слишком большой (макс. 5 МБ)")
                        }
                        out.write(buf, 0, read)
                    }
                }
            }
            if (totalBytes == 0L) {
                temp.delete()
                return Result.failure(IllegalStateException("Выбран пустой файл"))
            }
            if (dest.exists()) dest.delete()
            if (!temp.renameTo(dest)) {
                temp.copyTo(dest, overwrite = true)
                temp.delete()
            }
            prefs(appCtx).edit().putString(KEY_SIGNING_FILE_NAME, displayName).apply()
            Result.success(displayName)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun clearSigningKey(context: Context) {
        val file = File(File(context.applicationContext.filesDir, SIGNING_DIR_NAME), SIGNING_FILE_NAME)
        if (file.exists()) {
            try { file.delete() } catch (_: Exception) {}
        }
        prefs(context).edit()
            .remove(KEY_SIGNING_FILE_NAME)
            .remove(KEY_SIGNING_ALIAS)
            .remove(KEY_SIGNING_STORE_PASS)
            .remove(KEY_SIGNING_KEY_PASS)
            .apply()
    }

    /** Загружает приватный ключ и цепочку сертификатов из пользовательского keystore. */
    fun loadCustomSigningIdentity(context: Context): Result<Pair<PrivateKey, List<X509Certificate>>> {
        val file = getSigningKeyFile(context)
            ?: return Result.failure(IllegalStateException("Файл подписи не выбран"))
        val fileName = getSigningKeyName(context).lowercase()
        val storePass = getSigningStorePassword(context)
        val rawKeyPass = getSigningKeyPassword(context)
        val keyPass = if (rawKeyPass.isNotEmpty()) rawKeyPass else storePass
        val requestedAlias = getSigningKeyAlias(context)

        val candidateTypes = when {
            fileName.endsWith(".p12") || fileName.endsWith(".pfx") -> listOf("PKCS12", "BKS", "JKS")
            fileName.endsWith(".bks") -> listOf("BKS", "PKCS12", "JKS")
            else -> listOf("PKCS12", "JKS", "BKS")
        }

        var lastError: Exception? = null
        var hadUnsupportedType = false

        for (type in candidateTypes) {
            val ks = try {
                KeyStore.getInstance(type)
            } catch (e: Exception) {
                if (type == "JKS") hadUnsupportedType = true
                lastError = e
                continue
            }

            try {
                FileInputStream(file).use { fis ->
                    ks.load(fis, storePass.toCharArray())
                }
                val alias = when {
                    requestedAlias.isNotEmpty() -> {
                        if (!ks.containsAlias(requestedAlias)) {
                            return Result.failure(IllegalStateException("Alias «$requestedAlias» не найден в файле"))
                        }
                        requestedAlias
                    }
                    else -> {
                        val aliases = ks.aliases()
                        var firstKeyAlias: String? = null
                        while (aliases.hasMoreElements()) {
                            val a = aliases.nextElement()
                            if (ks.isKeyEntry(a)) {
                                firstKeyAlias = a
                                break
                            }
                        }
                        firstKeyAlias
                            ?: return Result.failure(IllegalStateException("В файле подписи не найден приватный ключ"))
                    }
                }
                val key = ks.getKey(alias, keyPass.toCharArray()) as? PrivateKey
                    ?: return Result.failure(IllegalStateException("Не удалось получить приватный ключ (проверьте пароль ключа)"))
                val chain = ks.getCertificateChain(alias)
                    ?.mapNotNull { it as? X509Certificate }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOfNotNull(ks.getCertificate(alias) as? X509Certificate)
                if (chain.isEmpty()) {
                    return Result.failure(IllegalStateException("В файле подписи отсутствует сертификат X.509"))
                }
                return Result.success(key to chain)
            } catch (e: Exception) {
                lastError = e
            }
        }

        val message = when {
            hadUnsupportedType && fileName.endsWith(".jks") ->
                "Формат .jks не поддерживается на Android — конвертируйте ключ в .p12 / .pfx"
            else -> lastError?.message ?: "Не удалось открыть файл подписи (проверьте формат и пароль)"
        }
        return Result.failure(IllegalStateException(message))
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) ?: "" else ""
            } ?: ""
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: ""
        }
    }
}

package ru.sinitsada.govorun.travel.data

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

class ModelSecurityException(message: String) : SecurityException(message)

object ModelSecurity {
    const val PINNED_TINYASR_COMMIT = "27a9038d667b49350b529dfcadb45c210f98be75"

    private val ALLOWED_HOSTS = setOf(
        "huggingface.co",
        "hf.co",
        "hf-mirror.com",
        "cdn-lfs.hf.co",
        "cdn-lfs-us-1.hf.co",
        "cdn-lfs.huggingface.co",
        "cas-bridge.xethub.hf.co",
        "modelscope.cn",
        "www.modelscope.cn",
        "github.com",
        "api.github.com",
        "raw.githubusercontent.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private val ALLOWED_SUFFIXES = listOf(
        ".huggingface.co",
        ".hf.co",
        ".hf-mirror.com",
        ".modelscope.cn",
        ".githubusercontent.com"
    )

    const val MAX_TEXT_BYTES: Int = 2 * 1024 * 1024
    const val MAX_MODEL_GZ_BYTES: Long = 150L * 1024L * 1024L
    const val MAX_MODEL_UNPACKED_BYTES: Long = 220L * 1024L * 1024L
    const val MAX_TTS_ARCHIVE_BYTES: Long = 120L * 1024L * 1024L
    const val MAX_TAR_UNPACKED_BYTES: Long = 350L * 1024L * 1024L
    const val MAX_GGUF_BYTES: Long = 2_500L * 1024L * 1024L
    const val MAX_APK_BYTES: Long = 350L * 1024L * 1024L

    private val SHA1_HEX_REGEX = Regex("^[0-9a-fA-F]{40}$")
    private val VERSION_NAME_REGEX = Regex("^[0-9]+(\\.[0-9]+){1,3}(-[A-Za-z0-9.]+)?$")

    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host in ALLOWED_HOSTS) return true
        return ALLOWED_SUFFIXES.any { host.endsWith(it) && host.length > it.length }
    }

    fun isValidSha1Hex(sha: String): Boolean = SHA1_HEX_REGEX.matches(sha)

    fun isValidVersionName(version: String): Boolean =
        version.length in 3..32 && VERSION_NAME_REGEX.matches(version)

    fun safeChildFile(baseDir: File, relativeName: String): File? {
        if (relativeName.isBlank()) return null
        val cleaned = relativeName.replace('\\', '/')
        if (cleaned.startsWith("/") || cleaned.contains("..")) return null
        val baseCanonical = baseDir.canonicalFile
        val targetCanonical = File(baseCanonical, cleaned).canonicalFile
        val basePath = baseCanonical.path.let { if (it.endsWith(File.separator)) it else "$it${File.separator}" }
        return if (targetCanonical.path.startsWith(basePath)) targetCanonical else null
    }

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65_536)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun computeGitBlobSha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8))
        val buf = ByteArray(65_536)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun gunzipWithLimit(input: InputStream, destFile: File, maxBytes: Long = MAX_MODEL_UNPACKED_BYTES) {
        val buf = ByteArray(65_536)
        var total = 0L
        GZIPInputStream(input).use { gzip ->
            FileOutputStream(destFile).use { out ->
                while (true) {
                    val n = gzip.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) {
                        throw ModelSecurityException("Распакованный файл превышает лимит безопасности (${maxBytes / (1024 * 1024)} МБ).")
                    }
                    out.write(buf, 0, n)
                }
            }
        }
    }
}

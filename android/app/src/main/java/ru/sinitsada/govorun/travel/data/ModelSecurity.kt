package ru.sinitsada.govorun.travel.data

import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest

class ModelSecurityException(message: String) : SecurityException(message)

object ModelSecurity {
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

    const val MAX_TAR_UNPACKED_BYTES: Long = 350L * 1024L * 1024L
    const val MAX_GGUF_BYTES: Long = 2_500L * 1024L * 1024L
    const val MAX_APK_BYTES: Long = 350L * 1024L * 1024L

    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        if (host in ALLOWED_HOSTS) return true
        return ALLOWED_SUFFIXES.any { host.endsWith(it) && host.length > it.length }
    }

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
}

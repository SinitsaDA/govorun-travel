package ru.sinitsada.govorun.travel.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.sinitsada.govorun.travel.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val shaSumsUrl: String?,
    val htmlUrl: String
)

data class AppUpdateState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadFraction: Float = 0f,
    val availableRelease: AppReleaseInfo? = null,
    val statusMessage: String? = null,
    val error: String? = null
)

object SemverUtils {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')

    fun isNewer(candidate: String, current: String): Boolean {
        val a = normalize(candidate).split('.').mapNotNull { it.toIntOrNull() }
        val b = normalize(current).split('.').mapNotNull { it.toIntOrNull() }
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    fun parseExpectedSha256(sumsText: String, targetFileName: String): String? {
        for (line in sumsText.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2) {
                val hash = parts[0].trim()
                val name = parts[1].trim().removePrefix("*")
                if (name.equals(targetFileName, ignoreCase = true) && hash.length == 64) {
                    return hash.lowercase()
                }
            }
        }
        return null
    }
}

/**
 * Built-in APK updater for Govorun Travel.
 * Checks GitHub Releases (respecting offlineOnlyMode), verifies SHA-256 of the downloaded APK,
 * and launches Android's native installer via FileProvider.
 * Requires the same permanent signing certificate across releases so updates install in place.
 */
class AppUpdater(private val context: Context) {
    companion object {
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/SinitsaDA/govorun-travel/releases/latest"
        private const val APK_ASSET_NAME = "GovorunTravel-arm64.apk"
        private const val SHA_ASSET_NAME = "SHA256SUMS.txt"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    suspend fun checkForUpdates(offlineOnly: Boolean, silent: Boolean = false) = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            if (!silent) {
                _state.value = _state.value.copy(
                    statusMessage = "Режим «Полностью офлайн» включён — проверка отключена.",
                    error = null
                )
            }
            return@withContext
        }
        if (_state.value.isChecking || _state.value.isDownloading) return@withContext

        _state.value = _state.value.copy(isChecking = true, error = null)
        try {
            val body = fetchTextHttps(LATEST_RELEASE_API)
            val root = json.parseToJsonElement(body).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.content.orEmpty()
            val htmlUrl = root["html_url"]?.jsonPrimitive?.content.orEmpty()
            val notes = root["body"]?.jsonPrimitive?.content.orEmpty()
            val assets = root["assets"]?.jsonArray.orEmpty()

            var apkUrl: String? = null
            var shaUrl: String? = null
            for (el in assets) {
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                val dl = obj["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                if (name.equals(APK_ASSET_NAME, ignoreCase = true)) apkUrl = dl
                if (name.equals(SHA_ASSET_NAME, ignoreCase = true)) shaUrl = dl
            }

            val ver = SemverUtils.normalize(tag)
            if (apkUrl != null && SemverUtils.isNewer(ver, BuildConfig.VERSION_NAME)) {
                _state.value = AppUpdateState(
                    availableRelease = AppReleaseInfo(
                        tag = tag,
                        version = ver,
                        notes = notes,
                        apkUrl = apkUrl,
                        shaSumsUrl = shaUrl,
                        htmlUrl = htmlUrl
                    ),
                    statusMessage = "Доступна новая версия v$ver!"
                )
            } else {
                _state.value = AppUpdateState(
                    statusMessage = if (silent) null else "Установлена последняя версия (v${BuildConfig.VERSION_NAME})."
                )
            }
        } catch (t: Throwable) {
            if (!silent) {
                _state.value = _state.value.copy(
                    isChecking = false,
                    error = "Не удалось проверить обновления (возможно, нет связи с GitHub)."
                )
                return@withContext
            }
        } finally {
            _state.value = _state.value.copy(isChecking = false)
        }
    }

    suspend fun downloadAndInstall(release: AppReleaseInfo, offlineOnly: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        if (offlineOnly) {
            return@withContext Result.failure(IllegalStateException("Отключите режим «Полностью офлайн»."))
        }
        if (!ModelSecurity.isAllowedDownloadUrl(release.apkUrl)) {
            return@withContext Result.failure(ModelSecurityException("Недоверенный адрес APK."))
        }

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadFraction = 0f,
            statusMessage = "Скачивание v${release.version}…",
            error = null
        )

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "govorun-travel-${release.version}.apk")
        val tmpFile = File(updatesDir, "govorun-travel-${release.version}.apk.part")

        try {
            val expectedSha = release.shaSumsUrl?.let { shaUrl ->
                runCatching {
                    val sums = fetchTextHttps(shaUrl)
                    SemverUtils.parseExpectedSha256(sums, APK_ASSET_NAME)
                }.getOrNull()
            }

            downloadApkWithRedirects(release.apkUrl, tmpFile)

            if (expectedSha != null) {
                _state.value = _state.value.copy(statusMessage = "Проверка подписи файла (SHA-256)…")
                val actual = ModelSecurity.sha256Hex(tmpFile)
                if (!actual.equals(expectedSha, ignoreCase = true)) {
                    throw ModelSecurityException("Контрольная сумма APK не совпала. Обновление отменено.")
                }
            }

            if (apkFile.exists()) apkFile.delete()
            if (!tmpFile.renameTo(apkFile)) {
                tmpFile.copyTo(apkFile, overwrite = true)
                tmpFile.delete()
            }

            withContext(Dispatchers.Main) {
                launchApkInstaller(apkFile)
            }

            _state.value = _state.value.copy(
                isDownloading = false,
                downloadFraction = 1f,
                statusMessage = "Открыт установщик v${release.version}"
            )
            Result.success(Unit)
        } catch (t: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            _state.value = _state.value.copy(
                isDownloading = false,
                error = t.message ?: "Ошибка скачивания обновления"
            )
            Result.failure(t)
        }
    }

    private fun launchApkInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun fetchTextHttps(initialUrl: String): String {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            if (!ModelSecurity.isAllowedDownloadUrl(currentUrl)) {
                throw ModelSecurityException("Неразрешённый адрес: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "GovorunTravel-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Пустой редирект")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("HTTP $code")
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Слишком много редиректов")
    }

    private fun downloadApkWithRedirects(initialUrl: String, destFile: File) {
        var currentUrl = initialUrl
        var redirects = 0
        while (redirects < 6) {
            if (!ModelSecurity.isAllowedDownloadUrl(currentUrl)) {
                throw ModelSecurityException("Редирект на неразрешённый хост: $currentUrl")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "GovorunTravel-Android/${BuildConfig.VERSION_NAME}")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location") ?: throw IllegalStateException("Пустой редирект")
                    currentUrl = URL(URL(currentUrl), loc).toString()
                    redirects++
                    continue
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("Сервер вернул HTTP $code")
                }
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { out ->
                        val buf = ByteArray(131_072)
                        var copied = 0L
                        var lastEmit = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > ModelSecurity.MAX_APK_BYTES) {
                                throw ModelSecurityException("Файл обновления превышает лимит безопасности.")
                            }
                            out.write(buf, 0, n)
                            if (copied - lastEmit >= 256_000L || copied == total) {
                                lastEmit = copied
                                _state.value = _state.value.copy(
                                    downloadFraction = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Слишком много редиректов при загрузке APK")
    }
}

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import ru.sinitsada.govorun.travel.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class AppReleaseInfo(
    val tag: String,
    val version: String,
    val notes: String,
    val apkUrl: String,
    val shaSumsUrl: String?,
    val htmlUrl: String
)

@Serializable
private data class CachedUpdateCheck(
    val lastCheckedAtMs: Long = 0L,
    val availableRelease: AppReleaseInfo? = null
)

data class AppUpdateState(
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadFraction: Float = 0f,
    val availableRelease: AppReleaseInfo? = null,
    val statusMessage: String? = null,
    val error: String? = null,
    val lastCheckedAtMs: Long = 0L
)

object SemverUtils {
    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    private fun parseParts(raw: String): Pair<List<Int>, String?>? {
        val clean = normalize(raw)
        if (clean.isEmpty()) return null
        val dashIdx = clean.indexOf('-')
        val core = if (dashIdx >= 0) clean.substring(0, dashIdx) else clean
        val pre = if (dashIdx >= 0) clean.substring(dashIdx + 1).ifBlank { null } else null
        val segments = core.split('.')
        val nums = ArrayList<Int>(segments.size)
        for (seg in segments) {
            val n = seg.toIntOrNull() ?: return null
            nums.add(n)
        }
        return nums to pre
    }

    fun isNewer(candidate: String, current: String): Boolean {
        val cand = parseParts(candidate) ?: return false
        val curr = parseParts(current) ?: return false
        val (a, aPre) = cand
        val (b, bPre) = curr
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        // Release (no prerelease tag) is newer than same-version prerelease/debug
        if (aPre == null && bPre != null) return true
        return false
    }

    fun parseExpectedSha256(sumsText: String, targetFileName: String): String? {
        for (line in sumsText.lineSequence()) {
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size >= 2) {
                val hash = parts[0].trim()
                val name = parts[1].trim().removePrefix("*")
                if (name.equals(targetFileName, ignoreCase = true) && hash.length == 64 &&
                    hash.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
                ) {
                    return hash.lowercase()
                }
            }
        }
        return null
    }
}

/**
 * Built-in APK updater for Govorun Travel.
 * Checks GitHub Releases (respecting offlineOnlyMode), requires SHA-256 verification (fail-closed),
 * persists the latest found release across restarts, and launches Android's installer via FileProvider.
 */
class AppUpdater(private val context: Context) {
    companion object {
        private const val LATEST_RELEASE_API =
            "https://api.github.com/repos/SinitsaDA/govorun-travel/releases/latest"
        private const val APK_ASSET_NAME = "GovorunTravel-arm64.apk"
        private const val SHA_ASSET_NAME = "SHA256SUMS.txt"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val cacheFile = File(context.noBackupFilesDir, "update_cache.json")
    private val _state = MutableStateFlow(AppUpdateState())
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    @Volatile
    private var pendingInstallApk: File? = null

    init {
        loadCache()
        cleanupOldUpdateApks()
    }

    private fun loadCache() {
        runCatching {
            if (!cacheFile.exists()) return
            val cached = json.decodeFromString<CachedUpdateCheck>(cacheFile.readText())
            val stillNewer = cached.availableRelease?.takeIf {
                ModelSecurity.isValidVersionName(it.version) &&
                    SemverUtils.isNewer(it.version, BuildConfig.VERSION_NAME)
            }
            _state.value = AppUpdateState(
                availableRelease = stillNewer,
                statusMessage = stillNewer?.let { "Доступна новая версия v${it.version}!" },
                lastCheckedAtMs = cached.lastCheckedAtMs
            )
        }
    }

    private fun saveCache(release: AppReleaseInfo?, checkedAtMs: Long) {
        runCatching {
            val payload = json.encodeToString(CachedUpdateCheck(checkedAtMs, release))
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(payload)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(payload)
                tmp.delete()
            }
        }
    }

    private fun cleanupOldUpdateApks(keep: File? = null) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates")
            if (!updatesDir.exists()) return
            updatesDir.listFiles()?.forEach { f ->
                if (f.isFile && (keep == null || f.canonicalPath != keep.canonicalPath)) {
                    f.delete()
                }
            }
        }
    }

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
                if (name.equals(APK_ASSET_NAME, ignoreCase = true) && ModelSecurity.isAllowedDownloadUrl(dl)) {
                    apkUrl = dl
                }
                if (name.equals(SHA_ASSET_NAME, ignoreCase = true) && ModelSecurity.isAllowedDownloadUrl(dl)) {
                    shaUrl = dl
                }
            }

            val ver = SemverUtils.normalize(tag)
            val nowMs = System.currentTimeMillis()
            if (apkUrl != null && shaUrl != null &&
                ModelSecurity.isValidVersionName(ver) &&
                SemverUtils.isNewer(ver, BuildConfig.VERSION_NAME)
            ) {
                val rel = AppReleaseInfo(
                    tag = tag,
                    version = ver,
                    notes = notes,
                    apkUrl = apkUrl,
                    shaSumsUrl = shaUrl,
                    htmlUrl = htmlUrl
                )
                saveCache(rel, nowMs)
                _state.value = AppUpdateState(
                    availableRelease = rel,
                    statusMessage = "Доступна новая версия v$ver!",
                    lastCheckedAtMs = nowMs
                )
            } else {
                saveCache(null, nowMs)
                _state.value = AppUpdateState(
                    statusMessage = if (silent) null else "Установлена последняя версия (v${BuildConfig.VERSION_NAME}).",
                    lastCheckedAtMs = nowMs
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
        if (_state.value.isDownloading) {
            return@withContext Result.failure(IllegalStateException("Загрузка обновления уже выполняется."))
        }
        if (!ModelSecurity.isAllowedDownloadUrl(release.apkUrl)) {
            return@withContext Result.failure(ModelSecurityException("Недоверенный адрес APK."))
        }
        if (!ModelSecurity.isValidVersionName(release.version)) {
            return@withContext Result.failure(ModelSecurityException("Некорректный номер версии обновления."))
        }
        val shaUrl = release.shaSumsUrl?.takeIf { ModelSecurity.isAllowedDownloadUrl(it) }
            ?: return@withContext Result.failure(
                ModelSecurityException("В релизе отсутствует SHA256SUMS.txt — установка отменена из соображений безопасности.")
            )

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadFraction = 0f,
            statusMessage = "Скачивание v${release.version}…",
            error = null
        )

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeName = "govorun-travel-${release.version}.apk"
        val apkFile = ModelSecurity.safeChildFile(updatesDir, safeName)
            ?: return@withContext Result.failure(ModelSecurityException("Небезопасное имя файла обновления."))
        val tmpFile = File(updatesDir, "$safeName.part")

        try {
            val sums = fetchTextHttps(shaUrl)
            val expectedSha = SemverUtils.parseExpectedSha256(sums, APK_ASSET_NAME)
                ?: throw ModelSecurityException("Не найден SHA-256 для $APK_ASSET_NAME в SHA256SUMS.txt.")

            downloadApkWithRedirects(release.apkUrl, tmpFile)

            _state.value = _state.value.copy(statusMessage = "Проверка контрольной суммы APK (SHA-256)…")
            val actual = ModelSecurity.sha256Hex(tmpFile)
            if (!actual.equals(expectedSha, ignoreCase = true)) {
                throw ModelSecurityException("Контрольная сумма APK не совпала. Обновление отменено.")
            }

            if (!tmpFile.renameTo(apkFile)) {
                if (apkFile.exists()) apkFile.delete()
                tmpFile.copyTo(apkFile, overwrite = true)
                tmpFile.delete()
            }
            cleanupOldUpdateApks(keep = apkFile)

            val openedSettings = withContext(Dispatchers.Main) {
                launchApkInstaller(apkFile)
            }

            _state.value = _state.value.copy(
                isDownloading = false,
                downloadFraction = 1f,
                statusMessage = if (openedSettings) {
                    "Разрешите «Установка неизвестных приложений» и вернитесь сюда — установщик откроется сам."
                } else {
                    "Открыт установщик v${release.version}"
                }
            )
            Result.success(Unit)
        } catch (t: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            _state.value = _state.value.copy(
                isDownloading = false,
                downloadFraction = 0f,
                error = t.message ?: "Ошибка скачивания обновления"
            )
            Result.failure(t)
        }
    }

    fun retryPendingInstallIfPermitted() {
        val apk = pendingInstallApk ?: return
        if (!apk.exists()) {
            pendingInstallApk = null
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallApk = null
            launchApkInstaller(apk)
            _state.value = _state.value.copy(
                statusMessage = "Открыт установщик обновления."
            )
        }
    }

    /** Returns true if Android unknown-sources settings were opened instead of the installer. */
    private fun launchApkInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            pendingInstallApk = apkFile
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(settingsIntent)
            return true
        }
        pendingInstallApk = null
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
        return false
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
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                conn.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > ModelSecurity.MAX_TEXT_BYTES) {
                            throw ModelSecurityException("Ответ сервера превышает лимит безопасности.")
                        }
                        out.write(buf, 0, n)
                    }
                }
                return out.toString(Charsets.UTF_8.name())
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
                val total = conn.contentLengthLong
                if (total > ModelSecurity.MAX_APK_BYTES) {
                    throw ModelSecurityException("Файл обновления превышает лимит безопасности.")
                }
                if (total <= 0L) {
                    _state.value = _state.value.copy(downloadFraction = -1f)
                }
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
                            if (total > 0L && (copied - lastEmit >= 256_000L || copied == total)) {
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

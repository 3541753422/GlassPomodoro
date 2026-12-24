package com.suiying.glasspomodoro

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val source: String,
    val tag: String,
    val version: String,
    val notes: String,
    val releasePageUrl: String,
    val downloadUrl: String?,
    val latencyMs: Long = 0L
)

/**
 * 并发向五个平台查询最新 Release，保留可达的结果并按响应延迟从低到高排序，
 * 调用方取第一个即延迟最低的可用源，失败时按顺序自动切换下一个。
 */
object UpdateChecker {

    private const val CONNECT_TIMEOUT_MS = 4000
    private const val READ_TIMEOUT_MS = 4000
    private const val MAX_BODY_CHARS = 256 * 1024
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val platforms: List<() -> UpdateInfo> = listOf(
        { fetchGitHub() },
        { fetchGitee() },
        { fetchGitLab() },
        { fetchGitCode() },
        { fetchGitea() }
    )

    fun checkAll(onResult: (List<UpdateInfo>) -> Unit) {
        Thread {
            val executor = Executors.newFixedThreadPool(platforms.size)
            val futures = platforms.map { fetcher ->
                executor.submit(Callable {
                    val start = SystemClock.elapsedRealtime()
                    val info = runCatching { fetcher() }.getOrNull() ?: return@Callable null
                    info.copy(latencyMs = SystemClock.elapsedRealtime() - start)
                })
            }
            val results = futures.mapNotNull { future ->
                runCatching {
                    future.get((CONNECT_TIMEOUT_MS + READ_TIMEOUT_MS + 1500).toLong(), TimeUnit.MILLISECONDS)
                }.getOrNull()
            }.sortedBy { it.latencyMs }
            executor.shutdownNow()
            Handler(Looper.getMainLooper()).post { onResult(results) }
        }.start()
    }

    fun isNewer(latest: String, current: String): Boolean {
        val a = parseVersion(latest)
        val b = parseVersion(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parseVersion(version: String): List<Int> =
        normalizeTag(version)
            .substringBefore('-')
            .substringBefore('+')
            .split('.')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }

    private fun normalizeTag(tag: String): String =
        tag.trim().removePrefix("v").removePrefix("V")

    private class HttpResponse(val code: Int, val body: String?, val location: String?)

    private fun httpGet(url: String, followRedirects: Boolean = true): HttpResponse? {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = followRedirects
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, text/html")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                return HttpResponse(code, null, conn.getHeaderField("Location"))
            }
            if (code != 200) return HttpResponse(code, null, null)
            val body = conn.inputStream.bufferedReader().use { reader ->
                val sb = StringBuilder()
                val buffer = CharArray(4096)
                var total = 0
                while (total < MAX_BODY_CHARS) {
                    val n = reader.read(buffer)
                    if (n < 0) break
                    sb.append(buffer, 0, n)
                    total += n
                }
                sb.toString()
            }
            return HttpResponse(code, body, null)
        } catch (_: Exception) {
            return null
        } finally {
            conn?.disconnect()
        }
    }

    private fun firstApk(assets: JSONArray?, urlKey: String): String? {
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val item = assets.optJSONObject(i) ?: continue
            if (item.optString("name").endsWith(".apk", ignoreCase = true)) {
                val url = item.optString(urlKey)
                if (url.isNotEmpty()) return url
            }
        }
        return null
    }

    private fun fetchGitHub(): UpdateInfo {
        val url = "https://api.github.com/repos/3541753422/GlassPomodoro/releases/latest"
        val res = httpGet(url) ?: error("no response")
        require(res.code == 200) { "http ${res.code}" }
        val json = JSONObject(res.body ?: error("empty body"))
        val tag = json.optString("tag_name")
        require(tag.isNotEmpty())
        val download = firstApk(json.optJSONArray("assets"), "browser_download_url")
        return UpdateInfo(
            source = "GitHub",
            tag = tag,
            version = normalizeTag(tag),
            notes = json.optString("body"),
            releasePageUrl = "https://github.com/3541753422/GlassPomodoro/releases/tag/$tag",
            downloadUrl = download
                ?: "https://github.com/3541753422/GlassPomodoro/releases/download/$tag/GlassPomodoro-$tag.apk"
        )
    }

    private fun fetchGitee(): UpdateInfo {
        val page = "https://gitee.com/fragmentary-shadow/GlassPomodoro/releases/latest"
        val res = httpGet(page, followRedirects = false) ?: error("no response")
        val tag = when {
            res.code in 300..399 -> extractGiteeTag(res.location)
            res.code == 200 -> extractGiteeTagFromHtml(res.body)
            else -> null
        } ?: error("http ${res.code}")
        return UpdateInfo(
            source = "Gitee",
            tag = tag,
            version = normalizeTag(tag),
            notes = "",
            releasePageUrl = "https://gitee.com/fragmentary-shadow/GlassPomodoro/releases/tag/$tag",
            downloadUrl = "https://gitee.com/fragmentary-shadow/GlassPomodoro/releases/download/$tag/GlassPomodoro-$tag.apk"
        )
    }

    private fun extractGiteeTag(location: String?): String? {
        if (location.isNullOrEmpty()) return null
        val match = Regex("/releases/tag/([^/?#]+)").find(location) ?: return null
        return URLDecoder.decode(match.groupValues[1], "UTF-8")
    }

    private fun extractGiteeTagFromHtml(html: String?): String? {
        if (html.isNullOrEmpty()) return null
        val patterns = listOf(
            Regex("/releases/tag/([^\"'<>/?#\\s]+)"),
            Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"")
        )
        for (pattern in patterns) {
            val match = pattern.find(html)
            if (match != null) return URLDecoder.decode(match.groupValues[1], "UTF-8")
        }
        return null
    }

    private fun fetchGitLab(): UpdateInfo {
        val url = "https://gitlab.com/api/v4/projects/90707568/releases"
        val res = httpGet(url) ?: error("no response")
        require(res.code == 200) { "http ${res.code}" }
        val array = JSONArray(res.body ?: error("empty body"))
        require(array.length() > 0)
        val json = array.optJSONObject(0) ?: error("empty release")
        val tag = json.optString("tag_name")
        require(tag.isNotEmpty())
        var download: String? = null
        val links = json.optJSONObject("assets")?.optJSONArray("links")
        if (links != null) {
            for (i in 0 until links.length()) {
                val item = links.optJSONObject(i) ?: continue
                if (item.optString("name").endsWith(".apk", ignoreCase = true)) {
                    val candidate = item.optString("direct_asset_url").ifEmpty { item.optString("url") }
                    if (candidate.isNotEmpty()) {
                        download = candidate
                        break
                    }
                }
            }
        }
        return UpdateInfo(
            source = "GitLab",
            tag = tag,
            version = normalizeTag(tag),
            notes = json.optString("description"),
            releasePageUrl = "https://gitlab.com/3541753422/GlassPomodoro/-/releases/$tag",
            downloadUrl = download
        )
    }

    private fun fetchGitCode(): UpdateInfo {
        val url = "https://api.gitcode.com/api/v5/repos/suiying112/GlassPomodoro/releases/latest"
        val res = httpGet(url) ?: error("no response")
        require(res.code == 200) { "http ${res.code}" }
        val json = JSONObject(res.body ?: error("empty body"))
        val tag = json.optString("tag_name")
        require(tag.isNotEmpty())
        val download = firstApk(json.optJSONArray("assets"), "browser_download_url")
        return UpdateInfo(
            source = "GitCode",
            tag = tag,
            version = normalizeTag(tag),
            notes = json.optString("body"),
            releasePageUrl = "https://gitcode.com/suiying112/GlassPomodoro/releases/tag/$tag",
            downloadUrl = download
                ?: "https://gitcode.com/suiying112/GlassPomodoro/releases/download/$tag/GlassPomodoro-$tag.apk"
        )
    }

    private fun fetchGitea(): UpdateInfo {
        val url = "https://gitea.com/api/v1/repos/suiying1120/GlassPomodoro/releases/latest"
        val res = httpGet(url) ?: error("no response")
        require(res.code == 200) { "http ${res.code}" }
        val json = JSONObject(res.body ?: error("empty body"))
        val tag = json.optString("tag_name")
        require(tag.isNotEmpty())
        val download = firstApk(json.optJSONArray("assets"), "browser_download_url")
        return UpdateInfo(
            source = "Gitea",
            tag = tag,
            version = normalizeTag(tag),
            notes = json.optString("body"),
            releasePageUrl = json.optString("html_url").ifEmpty {
                "https://gitea.com/suiying1120/GlassPomodoro/releases/tag/$tag"
            },
            downloadUrl = download
                ?: "https://gitea.com/suiying1120/GlassPomodoro/releases/download/$tag/GlassPomodoro-$tag.apk"
        )
    }

    // ---- 应用内下载 APK ----

    /**
     * 按延迟顺序依次尝试各平台下载地址，失败自动切换到下一个平台，
     * 下载到应用私有目录 updates/ 下，完成后回调到主线程。
     */
    fun downloadUpdate(
        context: Context,
        results: List<UpdateInfo>,
        tag: String,
        isCancelled: () -> Boolean,
        onProgress: (source: String, percent: Int) -> Unit,
        onComplete: (File?) -> Unit
    ) {
        val appContext = context.applicationContext
        Thread {
            val dir = File(appContext.filesDir, "updates").apply { mkdirs() }
            val target = File(dir, "GlassPomodoro-$tag.apk")
            val candidates = results.flatMap { info ->
                listOfNotNull(info.downloadUrl?.let { it to info.source })
            }
            var result: File? = null
            for ((url, source) in candidates) {
                if (isCancelled()) break
                result = tryDownload(url, source, dir, target, isCancelled, onProgress)
                if (result != null) break
            }
            Handler(Looper.getMainLooper()).post { onComplete(result) }
        }.start()
    }

    private fun tryDownload(
        url: String,
        source: String,
        dir: File,
        target: File,
        isCancelled: () -> Boolean,
        onProgress: (String, Int) -> Unit
    ): File? {
        var conn: HttpURLConnection? = null
        val tmp = File(dir, target.name + ".tmp")
        try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 15000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
            }
            if (conn.responseCode != 200) return null
            val total = conn.contentLengthLong
            var written = 0L
            var lastPercent = -1
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (isCancelled()) return null
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        written += n
                        if (total > 0) {
                            val percent = ((written * 100) / total).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                Handler(Looper.getMainLooper()).post { onProgress(source, percent) }
                            }
                        }
                    }
                }
            }
            if (total > 0 && written != total) return null
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) return null
            return target
        } catch (_: Exception) {
            return null
        } finally {
            conn?.disconnect()
            tmp.delete()
        }
    }
}

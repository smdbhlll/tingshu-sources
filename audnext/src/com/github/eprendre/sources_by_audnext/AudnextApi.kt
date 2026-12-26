package com.github.eprendre.sources_by_audnext

import com.github.eprendre.tingshu.utils.ExternalSourcePrefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID

internal const val SOURCE_ID = "4f7b457d28ef4128939190ef37a3b593"
internal const val UUID_PATH = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
internal fun JSONArray.objects() = List(length()) { getJSONObject(it) }
internal fun JSONObject.text(name: String) = (opt(name) as? String).orEmpty()

internal fun setting(key: String) = ExternalSourcePrefs.getString("$SOURCE_ID.$key", "").orEmpty()

private fun save(key: String, value: String) {
    ExternalSourcePrefs.putString("$SOURCE_ID.$key", value)
}

internal class AudnextError(message: String, val status: Int = 0) : IOException(message)

internal class AudnextApi private constructor(val base: String, private val username: String) {
    companion object {
        @Volatile private var current: AudnextApi? = null

        fun address(): String {
            val raw = setting("server").trim().trimEnd('/')
            val uri = runCatching { URI(raw) }.getOrNull()
            if (uri == null || uri.scheme !in listOf("https", "http") || uri.host.isNullOrEmpty() ||
                uri.userInfo != null || uri.query != null || uri.fragment != null ||
                uri.port !in -1..65535 || uri.normalize() != uri) {
                throw AudnextError("长按 Audnext 设置服务器地址，例如 https://books.example.org/abs")
            }
            return raw.removeSuffix("/abs") + "/abs"
        }

        @Synchronized
        fun configured(): AudnextApi {
            val base = address()
            val user = setting("username").trim()
            if (user.isEmpty()) throw AudnextError("请长按 Audnext 填写普通读者账号和密码")
            current?.let { if (it.base == base && it.username == user) return it }
            return AudnextApi(base, user).also { current = it }
        }

        fun active() = current
    }

    // Both tokens change together on refresh. Never restore them for a different site or account.
    @Volatile private var tokens = runCatching { JSONObject(setting("session")) }.getOrNull()
        ?.takeIf { it.text("base") == base && it.text("user") == username }

    fun coverToken(url: String): String? {
        if (!url.startsWith(base) || !COVER.matches(url.removePrefix(base))) return null
        return tokens?.text("access")?.takeIf { it.isNotEmpty() }
    }

    private fun storeTokens(value: JSONObject?) {
        synchronized(Companion) {
            if (current !== this) throw AudnextError("书源设置已更改，请重新打开")
            save("session", value?.toString().orEmpty())
            tokens = value
        }
    }

    @Synchronized
    private fun access(rejected: String? = null): String {
        if (current !== this) throw AudnextError("书源设置已更改，请重新打开")
        val password = setting("password")
        val previous = tokens
        val user = if (password.isNotEmpty()) {
            save("password", "")
            storeTokens(null)
            playing = null
            val device = setting("device").ifBlank {
                UUID.randomUUID().toString().also { save("device", it) }
            }
            val info = JSONObject().put("username", username).put("password", password).put("deviceId", device)
            send("/login", info).getJSONObject("user")
        } else {
            if (previous == null) throw AudnextError("请长按 Audnext 填写读者密码后重新打开")
            // A concurrent request may already have exchanged the rejected token.
            if (previous.getString("access") != rejected) return previous.getString("access")
            try {
                send("/auth/refresh", refresh = previous.getString("refresh")).getJSONObject("user")
            } catch (error: AudnextError) {
                if (error.status == 401) storeTokens(null)
                throw error
            }
        }
        val updated = JSONObject().put("base", base).put("user", username)
            .put("access", user.getString("accessToken")).put("refresh", user.getString("refreshToken"))
        storeTokens(updated)
        return updated.getString("access")
    }

    @Synchronized
    fun logout() {
        save("password", "")
        val previous = tokens ?: return
        try {
            send("/logout", refresh = previous.getString("refresh"))
        } finally {
            playing = null
            storeTokens(null)
        }
    }

    fun request(path: String, body: JSONObject? = null): JSONObject {
        val token = access()
        return try {
            send(path, body, token)
        } catch (error: AudnextError) {
            if (error.status != 401) throw error
            send(path, body, access(token))
        }
    }

    private fun send(path: String, body: JSONObject? = null, bearer: String? = null, refresh: String? = null): JSONObject {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 10000
            connection.readTimeout = 20000
            connection.setRequestProperty("Accept", "application/json")
            if (bearer != null) connection.setRequestProperty("Authorization", "Bearer $bearer")
            if (refresh != null) connection.setRequestProperty("x-refresh-token", refresh)
            if (path == "/login") connection.setRequestProperty("x-return-tokens", "true")
            if (refresh != null || body != null) connection.requestMethod = "POST"
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                val message = when (status) {
                    401 -> "登录失效或密码有误，请重新填写读者密码"
                    403 -> "请检查普通读者权限、站点登录验证和媒体策略"
                    404 -> "请检查服务器地址、Audiobookshelf 兼容层和书目权限"
                    429 -> "请检查设备和并发名额，稍后再试"
                    else -> "请求失败（HTTP $status）"
                }
                throw AudnextError(message, status)
            }
            val text = connection.inputStream.bufferedReader().use { it.readText() }
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    private class Playback(val item: String, val ticket: String, val indices: Map<String, Int>) {
        val started = System.nanoTime()
    }

    @Volatile private var playing: Playback? = null

    private fun closePlayback() {
        val session = playing ?: return
        playing = null
        try {
            request("/api/session/${session.ticket}/close", JSONObject())
        } catch (error: AudnextError) {
            if (error.status !in listOf(404, 409, 410)) throw error
        }
    }

    fun stopped() {
        val session = playing ?: return
        kotlin.concurrent.thread(name = "Audnext close") {
            synchronized(this) {
                if (session === playing && current === this) runCatching { closePlayback() }
            }
        }
    }

    @Synchronized
    fun audioUrl(episode: String): String {
        val match = EPISODE.matchEntire(episode.removePrefix(base))
        if (!episode.startsWith(base) || match == null) throw AudnextError("请刷新本书目录")
        val (item, file) = match.destructured
        access()
        var session = playing
        // Audnext expires an idle session after two hours. Reuse it between tracks.
        if (session == null || session.item != item || file !in session.indices ||
            System.nanoTime() - session.started > 90L * 60 * 1_000_000_000) {
            closePlayback()
            val options = JSONObject().put("forceDirectPlay", true).put("mediaPlayer", "TingShu")
            val reply = request("/api/items/$item/play", options)
            val ticket = UUID.fromString(reply.getString("id")).toString()
            val files = reply.getJSONObject("libraryItem").getJSONObject("media").getJSONArray("audioFiles")
            val indices = files.objects().associate { it.getString("ino") to it.getInt("index") }
            session = Playback(item, ticket, indices)
            playing = session
        }
        // Save stable file IDs in the host. Resolve only the requested track against the active version.
        val index = session.indices[file] ?: run {
            closePlayback()
            throw AudnextError("音轨已变更，请刷新本书目录")
        }
        return "$base/public/session/${session.ticket}/track/$index"
    }
}

private val COVER = Regex("/api/items/$UUID_PATH/cover")
private val EPISODE = Regex("/api/items/($UUID_PATH)/file/($UUID_PATH)")

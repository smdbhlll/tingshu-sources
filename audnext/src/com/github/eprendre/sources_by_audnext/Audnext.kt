package com.github.eprendre.sources_by_audnext

import com.github.eprendre.tingshu.extensions.showToast
import com.github.eprendre.tingshu.sources.AudioUrlCustomExtractor
import com.github.eprendre.tingshu.sources.AudioUrlExtractor
import com.github.eprendre.tingshu.sources.ConfigurableSource
import com.github.eprendre.tingshu.sources.CoverUrlExtraHeaders
import com.github.eprendre.tingshu.sources.IPlaybackStateCallback
import com.github.eprendre.tingshu.sources.TingShu
import com.github.eprendre.tingshu.utils.Book
import com.github.eprendre.tingshu.utils.BookDetail
import com.github.eprendre.tingshu.utils.Category
import com.github.eprendre.tingshu.utils.CategoryMenu
import com.github.eprendre.tingshu.utils.CategoryTab
import com.github.eprendre.tingshu.utils.ConfigItem
import com.github.eprendre.tingshu.utils.Episode
import org.json.JSONObject
import java.net.URLEncoder

object SourceEntry {
    @JvmStatic fun getDesc() = "Audnext 自建书库"
    @JvmStatic fun getCategory() = "自建书库"
    @JvmStatic fun getSources(): List<TingShu> = listOf(Audnext)
}

object Audnext : TingShu(), ConfigurableSource, CoverUrlExtraHeaders, IPlaybackStateCallback {
    private const val PAGE_SIZE = 30
    private val bookPath = Regex("/api/items/$UUID_PATH")
    private val categoryPath = Regex(
        "(/api/libraries/$UUID_PATH/items[?]sort=(?:addedAt|title|duration)&desc=[01]&limit=$PAGE_SIZE&page=)([0-9]+)"
    )

    override fun getSourceId() = SOURCE_ID
    override fun getName() = "Audnext"
    override fun getDesc() = "长按设置服务器和普通读者账号。请先在 Audnext 插件中心开启 Audiobookshelf 协议兼容层。"
    override fun getUrl() = runCatching { AudnextApi.address() }.getOrDefault("https://audnext.com/abs")
    override fun isWebViewNotRequired() = true
    override fun isCacheable() = false

    override fun getCustomConfigItems(): List<ConfigItem> = listOf(
        ConfigItem.Text("server", "Audnext 地址（可含 /abs）"),
        ConfigItem.Text("username", "普通读者用户名"),
        ConfigItem.Text("password", "读者密码（登录时自动清空）"),
        ConfigItem.Button("退出 Audnext 登录") {
            kotlin.concurrent.thread(name = "Audnext logout") {
                attempt(Unit) {
                    AudnextApi.configured().logout()
                    showToast("已退出 Audnext")
                }
            }
        }
    )

    private fun <T> attempt(fallback: T, action: () -> T): T = try {
        action()
    } catch (error: Exception) {
        // Transport errors can include private URLs. Show only messages created by this source.
        val message = (error as? AudnextError)?.message ?: "请检查服务器地址、网络连接和书库状态"
        showToast("Audnext · $message")
        fallback
    }

    private fun libraries(api: AudnextApi) = api.request("/api/libraries").getJSONArray("libraries").objects()

    override fun getCategoryMenus(): List<CategoryMenu> = attempt(emptyList()) {
        val api = AudnextApi.configured()
        val libraries = libraries(api)
        if (libraries.isEmpty()) showToast("Audnext · 此账号还没有可浏览的书库")
        libraries.map { library ->
            val path = "${api.base}/api/libraries/${library.getString("id")}/items"
            fun tab(title: String, sort: String, desc: Int) =
                CategoryTab(title, "$path?sort=$sort&desc=$desc&limit=$PAGE_SIZE&page=0")
            CategoryMenu(library.getString("name"), listOf(
                tab("最近添加", "addedAt", 1), tab("书名", "title", 0),
                tab("短篇优先", "duration", 0), tab("长篇优先", "duration", 1)
            ))
        }
    }

    override fun getCategoryList(url: String): Category = attempt(Category(emptyList(), 1, 1, url, "")) {
        val api = AudnextApi.configured()
        val path = url.removePrefix(api.base)
        val match = categoryPath.matchEntire(path)
        if (!url.startsWith(api.base) || match == null) throw AudnextError("请重新打开书库分类")
        val (prefix, page) = match.destructured
        val current = page.toInt() + 1
        val result = api.request(path)
        val total = ((result.getInt("total") + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
        val next = if (current < total) "${api.base}$prefix$current" else ""
        val books = result.getJSONArray("results").objects().map { book(api, it) }
        Category(books, current, total, url, next)
    }

    override fun search(keywords: String, page: Int): Pair<List<Book>, Int> {
        val empty = emptyList<Book>() to 1
        // The ABS search endpoint has a per-library limit and no page cursor.
        if (page > 1 || keywords.isBlank() || setting("server").isBlank()) return empty
        return attempt(empty) {
            val api = AudnextApi.configured()
            val query = URLEncoder.encode(keywords.trim(), "UTF-8")
            val books = libraries(api).flatMap { library ->
                val path = "/api/libraries/${library.getString("id")}/search?q=$query&limit=100"
                val hits = api.request(path).getJSONArray("book")
                hits.objects().map { book(api, it.getJSONObject("libraryItem")) }
            }
            books to 1
        }
    }

    private fun book(api: AudnextApi, item: JSONObject): Book {
        val media = item.getJSONObject("media")
        val metadata = media.getJSONObject("metadata")
        val url = "${api.base}/api/items/${item.getString("id")}"
        val cover = if (media.text("coverPath").isEmpty()) "" else "$url/cover"
        val result = Book(cover, url, metadata.text("title"), metadata.text("authorName"), metadata.text("narratorName"))
        result.intro = metadata.text("description").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        result.sourceId = SOURCE_ID
        val count = media.optInt("numAudioFiles")
        result.status = if (count == 0) "暂无音轨" else "$count 集"
        return result
    }

    override fun getBookDetailInfo(bookUrl: String, loadEpisodes: Boolean, loadFullPages: Boolean): BookDetail =
        attempt(BookDetail(emptyList())) {
            val api = AudnextApi.configured()
            val path = bookUrl.removePrefix(api.base)
            if (!bookUrl.startsWith(api.base) || !bookPath.matches(path)) throw AudnextError("请检查当前书库地址")
            val item = api.request(path)
            val book = book(api, item)
            val media = item.getJSONObject("media")
            val files = media.getJSONArray("audioFiles")
            val episodes = if (loadEpisodes) {
                files.objects().sortedBy { it.getInt("index") }.map { file ->
                    val title = file.text("title").ifBlank { "第 ${file.getInt("index")} 集" }
                    Episode(title, "$bookUrl/file/${file.getString("ino")}")
                }
            } else emptyList()
            BookDetail(episodes, book.intro, book.artist, book.author, files.length(), book.coverUrl)
        }

    override fun getAudioUrlExtractor(): AudioUrlExtractor {
        AudioUrlCustomExtractor.setUp { url -> attempt("") { AudnextApi.configured().audioUrl(url) } }
        return AudioUrlCustomExtractor
    }

    override fun coverHeaders(coverUrl: String, headers: MutableMap<String, String>): Boolean {
        val api = runCatching { AudnextApi.configured() }.getOrNull() ?: return false
        val token = api.coverToken(coverUrl) ?: return false
        headers["Authorization"] = "Bearer $token"
        return true
    }

    override fun onPlaybackStateChanged(state: String) {
        if (state == "stopped" || state == "error") AudnextApi.active()?.stopped()
    }
}

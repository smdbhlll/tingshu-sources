import com.github.eprendre.sources_by_m1ngzer.TingYouFm
import java.net.HttpURLConnection
import java.net.URL

/** Runs real compiled source methods; Android UI, extraction callbacks and playback need App testing. */
fun main() {
    // The merged entry includes an existing DEX-only Bili module. Load that entry
    // on ART with MergedSourceProbe; this JVM check covers real TingYou methods.
    check(TingYouFm.getSourceId() == "e898c34fe8fa4956923b362f0b8dd4dd")
    check(TingYouFm.getUrl() == "https://tingyouba.com/listening")
    val menus = TingYouFm.getCategoryMenus()
    check(menus.size > 1) { "分类菜单为空" }
    val category = TingYouFm.getCategoryList(menus.first().tabs.first().url)
    check(category.list.isNotEmpty()) { "分类列表为空" }
    println("[OK] Kotlin/Fuel 分类：${menus.size} 组，首分类 ${category.list.size} 本")
    val (books, pages) = TingYouFm.search("盗墓笔记", 1)
    check(books.isNotEmpty() && pages > 1) { "搜索失败" }
    val book = books.first()
    println("[OK] Kotlin/Fuel 搜索：${books.size} 本，首本《${book.title}》")
    // Simulate existing favorites from both older domains: IDs must still resolve through the active API.
    val oldBookUrl = book.bookUrl.replace("https://tingyouba.com", "https://tingyoufm.com")
    val detail = TingYouFm.getBookDetailInfo(oldBookUrl, true, true)
    check(detail.playList.isNotEmpty() && detail.episodesCount > 0) { "旧收藏详情/章节解析失败" }
    println("[OK] Kotlin/Fuel 旧收藏兼容：${detail.playList.size} 集")
    val extractor = TingYouFm.javaClass.getDeclaredMethod("extractAudioUrl", String::class.java)
    extractor.isAccessible = true
    val oldEpisodeUrl = detail.playList.first().url.replace("https://tingyouba.com", "https://www.tingyou.fm")
    val audio = extractor.invoke(TingYouFm, oldEpisodeUrl) as String
    check(audio.startsWith("https://")) { "音频提取失败" }
    val connection = URL(audio).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 20000
        connection.readTimeout = 20000
        TingYouFm.headers(audio).forEach { (name, value) -> connection.setRequestProperty(name, value) }
        connection.setRequestProperty("Range", "bytes=0-1023")
        val code = connection.responseCode
        val type = connection.contentType.orEmpty()
        check(code in listOf(200, 206)) { "音频 HTTP $code" }
        check(type.startsWith("audio/")) { "非音频响应 $type" }
        connection.inputStream.use { check(it.read() >= 0) }
        println("[OK] Kotlin/Fuel 旧章节播放地址：HTTP $code $type ${connection.getHeaderField("Content-Range")}")
    } finally {
        connection.disconnect()
    }

    // Verify 301 redirect handling preserves POST body and refreshes currentBase (no POST->GET HTTP 500).
    val baseField = TingYouFm.javaClass.getDeclaredField("currentBase")
    baseField.isAccessible = true
    val probeField = TingYouFm.javaClass.getDeclaredField("lastFallbackProbeAt")
    probeField.isAccessible = true

    baseField.set(TingYouFm, "https://tingyoufm.com")
    val (migratedBooks, _) = TingYouFm.search("盗墓笔记", 1)
    check(migratedBooks.isNotEmpty()) { "301 域名迁移 POST 搜索恢复失败" }
    check(TingYouFm.getUrl() == "https://tingyouba.com/listening") { "301 迁移后未刷新 currentBase: ${TingYouFm.getUrl()}" }
    println("[OK] Kotlin/Fuel 301 POST 保方法跟随：tingyoufm.com -> ${TingYouFm.getUrl()}")

    baseField.set(TingYouFm, "https://www.tingyou.fm")
    val (chainedBooks, _) = TingYouFm.search("盗墓笔记", 1)
    check(chainedBooks.isNotEmpty()) { "多跳根路径 301 POST 搜索恢复失败" }
    check(TingYouFm.getUrl() == "https://tingyouba.com/listening") { "多跳迁移后未刷新 currentBase: ${TingYouFm.getUrl()}" }
    println("[OK] Kotlin/Fuel 多跳 301 POST 跟随：www.tingyou.fm -> ${TingYouFm.getUrl()}")

    baseField.set(TingYouFm, "https://invalid.tingyou.invalid")
    probeField.setLong(TingYouFm, 0L)
    val (fallbackBooks, _) = TingYouFm.search("盗墓笔记", 1)
    check(fallbackBooks.isNotEmpty()) { "主域名失效后 canonical 兜底恢复失败" }
    check(TingYouFm.getUrl() == "https://tingyouba.com/listening") { "canonical 兜底后未刷新 currentBase: ${TingYouFm.getUrl()}" }
    println("[OK] Kotlin/Fuel canonical 兜底发现：invalid -> ${TingYouFm.getUrl()}")
}

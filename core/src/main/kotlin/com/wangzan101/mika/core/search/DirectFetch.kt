package com.wangzan101.mika.core.search

import com.wangzan101.mika.core.net.NetProxy
import com.wangzan101.mika.core.net.awaitBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import java.io.IOException

/**
 * 不经任何服务、直接用 HTTP 取一页,HTML 经 [HtmlReader] 读成文字;纯文本、JSON、XML 原样给。
 * 不跑脚本:非 2xx、不是网页的内容、读出来几乎没有字(多半要跑脚本才出内容,或被拦了)都算没取到,由 web_fetch 让模型改用浏览器。
 */
class DirectFetch(private val client: OkHttpClient = NetProxy.shared.client()) : WebFetch {
    override suspend fun fetch(url: String): WebFetchResult {
        val target = WebFetch.parseUrl(url)
            ?: return WebFetchResult.Failure("invalid_url", "Enter an HTTP or HTTPS address.")
        val request = Request.Builder().url(target)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
            .get().build()
        return try {
            client.newCall(request).awaitBody(TIMEOUT_SEC) { read(target.toString(), it) }
        } catch (e: IOException) {
            WebFetchResult.Failure("unreachable", "The page could not be reached (${e.javaClass.simpleName}).")
        }
    }

    private fun read(requested: String, response: Response): WebFetchResult {
        val final = response.request.url.toString()
        if (!response.isSuccessful) {
            return WebFetchResult.Failure("http_error", "The page returned HTTP ${response.code}.")
        }
        val body = response.body ?: return WebFetchResult.Failure("no_text", "The page returned no content.")
        val type = body.contentType()
        val mime = type?.let { "${it.type}/${it.subtype}".lowercase() }
        val source = body.source()
        source.request(MAX_BYTES)
        val bytes = source.buffer.readByteArray(minOf(source.buffer.size, MAX_BYTES))
        return when {
            mime == null || mime == "text/html" || mime == "application/xhtml+xml" -> {
                val doc = Jsoup.parse(bytes.inputStream(), type?.charset()?.name(), final)
                val page = HtmlReader.read(doc)
                if (page.text.length < MIN_HTML_CHARS) {
                    WebFetchResult.Failure(
                        "no_text",
                        "Only ${page.text.length} characters of text came back without running the page's scripts; " +
                            "the page probably needs JavaScript, a sign-in, or blocks plain fetches.",
                    )
                } else {
                    WebFetchResult.Success(WebPage(requested, final, page.title, page.text, page.links))
                }
            }
            mime.startsWith("text/") || mime.endsWith("/json") || mime.endsWith("+json") || mime.endsWith("/xml") || mime.endsWith("+xml") -> {
                val text = String(bytes, type.charset() ?: Charsets.UTF_8).trim()
                if (text.isEmpty()) WebFetchResult.Failure("no_text", "The page returned no text.")
                else WebFetchResult.Success(WebPage(requested, final, "", text))
            }
            else -> WebFetchResult.Failure("unsupported_content", "The address returned $mime, not a readable page.")
        }
    }

    companion object {
        /** 只读这么多字节:够一篇长文的 HTML,不把超大文件整个拉下来。 */
        private const val MAX_BYTES = 3L * 1024 * 1024
        /** HTML 读出来少于这么多字,当作没取到正文。 */
        const val MIN_HTML_CHARS = 200
        private const val TIMEOUT_SEC = 30
        /** 不少网站拒绝认不出的客户端:按安卓上的 Chrome 报。 */
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}

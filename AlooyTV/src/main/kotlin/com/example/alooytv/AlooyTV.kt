package com.example.alooytv

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

class AlooyTV : MainAPI() {
    override var mainUrl = "https://bt.alooy-tv.xyz"
    override var name = "alooyTV"
    override var lang = "ar"
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val hasMainPage = true
    override val hasChromecastSupport = true
    override val hasDownloadSupport = true

    private companion object {
        const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        const val SUB_SOURCE = "https://www.subtitlecat.com"

        const val MAX_ROW_ITEMS = 24
        const val MAX_SEARCH_ITEMS = 50
        const val NET_TIMEOUT_MS = 15_000L
        const val SERVER_TIMEOUT_MS = 25_000L

        // all site lists: label to (path, forced series? null = guess by episode count)
        val ROWS = listOf(
            Triple("الأحدث", "/tv-series.html", null),
            Triple("خليجي", "/genre/kleeji.html", true),
            Triple("عربي", "/genre/arabic.html", true),
            Triple("تركي", "/genre/turki.html", true),
            Triple("رمضان خليجي 2023", "/genre/ramadan-kleeji.html", true),
            Triple("رمضان عربي 2023", "/genre/ramadan-arabi.html", true),
            Triple("رمضان خليجي 2024", "/genre/ramadan-kleeji-2024.html", true),
            Triple("رمضان عربي 2024", "/genre/ramadan-arabi-2024.html", true),
            Triple("فارسي", "/genre/farisi.html", true),
            Triple("رمضان عربي 2025", "/genre/ramadan-arabi-2025.html", true),
            Triple("رمضان خليجي 2025", "/genre/ramadan-kleeji-2025.html", true),
            Triple("انمي", "/genre/anmi.html", null),
            Triple("افلام اجنبية", "/genre/foreign-movies.html", false),
            Triple("افلام كورية", "/genre/Korean-movies.html", false),
            Triple("مسلسلات اجنبية", "/genre/Foreign-series.html", true),
            Triple("مسلسلات كورية", "/genre/Korean-series.html", true),
            Triple("مسلسلات اسيوية", "/genre/asia-series.html", true),
            Triple("رمضان خليجي 2026", "/genre/ramadan-kleeji-2026.html", true),
            Triple("رمضان عربي 2026", "/genre/ramadan-arabi-2026.html", true),
            Triple("افلام عربية", "/genre/arabic-movies.html", false),
            Triple("مسرحيات", "/genre/masrahiyat.html", false),
        )

        const val CARD_SPLIT = "latest-movie-img-container"
        val LINK_RX = Regex("""href=['"]((?:https://bt\.alooy-tv\.xyz)?/watch/[a-z0-9\-]+\.html)['"]""")
        val POSTER_RX = Regex("""data-src="([^"]+)"""")
        val TITLE_RX = Regex("""<div class="movie-title">\s*<h3>\s*<a href="[^"]+">([^<>]+)</a>""")
        val COUNT_RX = Regex("""(\d+)\s*[^<>]{0,20}الحلقات""")
        // episode buttons: /watch/<slug>.html?key=<token> with Ep#N text
        val EP_RX = Regex("""href=['"]([^'"]+/watch/[a-z0-9\-]+\.html\?[^'"]*\bkey=[^'"]+)['"][^>]*>([^<>]{1,30})<""")
        val EPNUM_RX = Regex("""Ep#(\d+)""")
        // direct mp4 in <source>; placeholder https://vid2.0 has no letter TLD
        val SRC_RX = Regex("""<source[^>]+src="(https?://[^"]+)"""")
        // protocol-relative sources: src="//host/path.mp4"
        val PROTO_RX = Regex("""<source[^>]+src="(//[^"]+)"""")
        // download button carries the same mp4 base64-encoded
        val DL_RX = Regex("""download_video\.php\?video_url=([A-Za-z0-9+/=]+)""")
        // some episodes are served through /m3u8/?src=...; the real HLS URL is in the player page
        val M3U8_PAGE_RX = Regex("""(?:const|let|var)\s+url\s*=\s*["']([^"']+\.m3u8[^"']*)["']""")
        val M3U8_URL_RX = Regex("""["'](https?://[^"']+\.m3u8[^"']*)["']""")
        val TITLE_TAG_RX = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
        val OGIMG_RX = Regex("""<meta property="og:image" content="([^"]+)"""")
        val ORIGIN_RX = Regex("""^(https?://[^/]+)""")
    }

    // ---------------------------------------------------------------- main page

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        if (page > 1) return null

        val lists = coroutineScope {
            ROWS.map { (label, path, forceTv) ->
                async {
                    val items = fetchCards("$mainUrl$path", forceTv)
                    if (items.isEmpty()) null else HomePageList(label, items.take(MAX_ROW_ITEMS), true)
                }
            }.awaitAll().filterNotNull()
        }
        return if (lists.isEmpty()) null else newHomePageResponse(lists)
    }

    // ---------------------------------------------------------------- search

    override suspend fun search(query: String): List<SearchResponse> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val url = "$mainUrl/search?q=" + URLEncoder.encode(trimmed, "UTF-8")
        return try {
            val html = withTimeoutOrNull(NET_TIMEOUT_MS) {
                app.get(url, headers = pageHeaders()).text
            } ?: return emptyList()
            parseCards(html, null).take(MAX_SEARCH_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun fetchCards(listUrl: String, forceTv: Boolean? = null): List<SearchResponse> {
        return try {
            val html = withTimeoutOrNull(NET_TIMEOUT_MS) {
                app.get(listUrl, headers = pageHeaders()).text
            } ?: return emptyList()
            parseCards(html, forceTv)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseCards(html: String, forceTv: Boolean?): List<SearchResponse> {
        val out = mutableListOf<SearchResponse>()
        val seen = mutableSetOf<String>()
        for (chunk in html.split(CARD_SPLIT).drop(1)) {
            val window = if (chunk.length > 2500) chunk.substring(0, 2500) else chunk
            val link = LINK_RX.find(window)?.groupValues?.get(1) ?: continue
            val page = absUrl(link)
            if (!seen.add(page)) continue
            val poster = POSTER_RX.find(window)?.groupValues?.get(1)
                ?.takeIf { it.startsWith("http") }
            val title = TITLE_RX.find(window)?.groupValues?.get(1)?.trim()
                ?.ifBlank { null } ?: continue
            val epCount = COUNT_RX.find(window)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val isTv = forceTv ?: (epCount > 1)
            val data = dataJson(
                mapOf(
                    "u" to page,
                    "t" to title,
                    "ec" to epCount,
                    "ftv" to forceTv,
                )
            )
            if (isTv) {
                out += newTvSeriesSearchResponse(title, data, TvType.TvSeries) {
                    this.posterUrl = poster
                }
            } else {
                out += newMovieSearchResponse(title, data, TvType.Movie) {
                    this.posterUrl = poster
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------- details

    override suspend fun load(url: String): LoadResponse? {
        val info = try {
            JSONObject(url)
        } catch (_: Exception) {
            null
        }
        val pageUrl = info?.optString("u")?.ifBlank { null } ?: url
        if (!isTrustedPageUrl(pageUrl)) return null
        val forceTv = if (info?.has("ftv") == true) info.optBoolean("ftv") else null
        val hintSeries = forceTv ?: (info?.optInt("ec", 0)?.let { it > 1 } ?: false)

        val html = try {
            withTimeoutOrNull(NET_TIMEOUT_MS) {
                app.get(pageUrl, headers = pageHeaders()).text
            }
        } catch (_: Exception) {
            null
        } ?: throw ErrorLoadingException("alooyTV: no details")

        val title = TITLE_TAG_RX.find(html)?.groupValues?.get(1)
            ?.replace(Regex("""\s+"""), " ")?.trim()?.ifBlank { null }
            ?: info?.optString("t")?.ifBlank { null }
            ?: throw ErrorLoadingException("alooyTV: no title")
        val poster = OGIMG_RX.find(html)?.groupValues?.get(1)?.ifBlank { null }

        val episodes = mutableListOf<Pair<Int, String>>()
        val seenEp = mutableSetOf<String>()
        for (m in EP_RX.findAll(html)) {
            val epUrl = absUrl(m.groupValues[1])
            if (!seenEp.add(epUrl)) continue
            val number = EPNUM_RX.find(m.groupValues[2])?.groupValues?.get(1)?.toIntOrNull()
                ?: continue
            episodes += number to epUrl
        }

        if (hintSeries || episodes.size > 1) {
            val list = episodes.distinctBy { it.first }.sortedBy { it.first }.map { (number, epUrl) ->
                val data = dataJson(
                    mapOf(
                        "u" to epUrl,
                        "t" to title,
                        "e" to number,
                    )
                )
                newEpisode(data) {
                    this.episode = number
                }
            }
            if (list.isNotEmpty()) {
                return newTvSeriesLoadResponse(title, pageUrl, TvType.TvSeries, list) {
                    this.posterUrl = poster
                }
            }
            // forced series with no buttons found: fall through to movie
        }

        // single-button items play through their keyed url
        val playUrl = if (episodes.size == 1) episodes[0].second else pageUrl
        val data = dataJson(
            mapOf(
                "u" to playUrl,
                "t" to title,
            )
        )
        return newMovieLoadResponse(title, pageUrl, TvType.Movie, data) {
            this.posterUrl = poster
        }
    }

    // ---------------------------------------------------------------- links

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val info = try {
            JSONObject(data)
        } catch (_: Exception) {
            null
        } ?: return false
        val pageUrl = info.optString("u").ifBlank { null } ?: return false
        if (!isTrustedPageUrl(pageUrl)) return false
        val title = info.optString("t").ifBlank { null }
        val episode = info.optInt("e", 0).takeIf { it > 0 }

        val html = try {
            withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                app.get(pageUrl, headers = pageHeaders()).text
            }
        } catch (_: Exception) {
            null
        } ?: return false

        var found = false
        val seen = mutableSetOf<String>()
        val origin = ORIGIN_RX.find(pageUrl)?.groupValues?.get(1)
        suspend fun emit(streamUrl: String) {
            if (!isSafeHttpUrl(streamUrl)) return
            if (!seen.add(streamUrl)) return
            val isHls = streamUrl.contains(".m3u8", true)
            try {
                callback(
                    newExtractorLink(
                        source = name,
                        name = name,
                        url = streamUrl,
                        type = if (isHls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO,
                    ) {
                        this.referer = pageUrl
                        val headers = mutableMapOf(
                            "Referer" to pageUrl,
                            "User-Agent" to BROWSER_UA,
                        )
                        if (origin != null) headers["Origin"] = origin
                        this.headers = headers
                    }
                )
                found = true
            } catch (_: Exception) {
            }
        }
        for (m in SRC_RX.findAll(html)) {
            emit(m.groupValues[1])
        }
        if (!found) {
            // protocol-relative sources
            for (m in PROTO_RX.findAll(html)) {
                emit("https:" + m.groupValues[1])
            }
        }
        if (!found) {
            // download button carries the same mp4 base64-encoded
            for (m in DL_RX.findAll(html)) {
                val decoded = try {
                    String(
                        java.util.Base64.getMimeDecoder().decode(m.groupValues[1]),
                        Charsets.UTF_8,
                    ).trim()
                } catch (_: Exception) {
                    null
                }
                if (decoded != null) {
                    val target = decoded.substringBefore("#").trim()
                    if (isSafeHttpUrl(target)) {
                        emit(target)
                    } else if (
                        target.startsWith("/") ||
                        target.startsWith("m3u8") ||
                        target.startsWith("./")
                    ) {
                        // /m3u8/?src=... is a small player page, not the stream itself
                        resolveM3u8Page(target, pageUrl)?.let { emit(it) }
                    }
                }
            }
        }

        val arabic = findArabicSubtitle(title, null, null, episode)
        if (arabic != null) {
            try {
                subtitleCallback(
                    SubtitleFile("Arabic", arabic).apply {
                        this.headers = mapOf("User-Agent" to BROWSER_UA)
                    }
                )
            } catch (_: Exception) {
            }
        }

        return found
    }

    // ---------------------------------------------------------------- arabic subs

    private suspend fun findArabicSubtitle(
        title: String?,
        year: Int?,
        season: Int?,
        episode: Int?,
    ): String? {
        if (title.isNullOrBlank()) return null

        val query = if (episode != null) {
            "$title الحلقة $episode"
        } else {
            title
        }

        val search = try {
            withTimeoutOrNull(NET_TIMEOUT_MS) {
                app.get(
                    "$SUB_SOURCE/index.php?search=" + URLEncoder.encode(query, "UTF-8"),
                    headers = pageHeaders(),
                ).text
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val pages = Regex("""href="(subs/[^"]+\.html)"""")
            .findAll(search)
            .map { it.groupValues[1] }
            .take(3)
            .toList()

        for (page in pages) {
            val html = try {
                withTimeoutOrNull(NET_TIMEOUT_MS) {
                    app.get("$SUB_SOURCE/$page", headers = pageHeaders()).text
                }
            } catch (_: Exception) {
                null
            } ?: continue
            val href = Regex("""id="download_ar"[^>]*href="([^"]+)"""")
                .find(html)?.groupValues?.get(1) ?: continue
            val absolute = when {
                isSafeHttpUrl(href) -> href
                href.startsWith("/") -> SUB_SOURCE + href
                else -> "$SUB_SOURCE/$href"
            }
            return absolute.replace(" ", "%20").takeIf(::isSafeHttpUrl)
        }
        return null
    }

    // ---------------------------------------------------------------- helpers

    private suspend fun resolveM3u8Page(path: String, referer: String): String? {
        val html = try {
            withTimeoutOrNull(SERVER_TIMEOUT_MS) {
                app.get(absUrl(path), headers = pageHeaders(referer)).text
            }
        } catch (_: Exception) {
            null
        } ?: return null
        val match = M3U8_PAGE_RX.find(html) ?: M3U8_URL_RX.find(html) ?: return null
        return match.groupValues[1]
            .replace("\\/", "/")
            .replace("&amp;", "&")
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun pageHeaders(referer: String = "$mainUrl/"): Map<String, String> = mapOf(
        "User-Agent" to BROWSER_UA,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        "Referer" to referer,
    )

    private fun absUrl(path: String): String = when {
        path.isBlank() -> path
        path.startsWith("http://") || path.startsWith("https://") -> path
        path.startsWith("/") -> mainUrl + path
        else -> "$mainUrl/$path"
    }

    private fun isSafeHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return uri.scheme.equals("https", true) &&
            (host == URI(mainUrl).host.lowercase() ||
                host == URI(SUB_SOURCE).host.lowercase() ||
                host.endsWith(".ujeklsj.site")) &&
            !host.equals("vid6.0", true) &&
            !host.equals("vid10.0", true)
    }

    private fun isTrustedPageUrl(value: String): Boolean {
        val host = runCatching { URI(value).host?.lowercase() }.getOrNull() ?: return false
        return host == URI(mainUrl).host.lowercase() || host == URI(SUB_SOURCE).host.lowercase()
    }

    private fun dataJson(values: Map<String, Any?>): String {
        val json = JSONObject()
        values.forEach { (key, value) -> if (value != null) json.put(key, value) }
        return json.toString()
    }
}

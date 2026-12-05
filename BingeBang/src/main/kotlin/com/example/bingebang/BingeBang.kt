package com.example.bingebang

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLEncoder

class Cinejoy : MainAPI() {
    override var mainUrl = "https://cinejoy.pk"
    override var name = "Cinejoy"
    override var lang = "en"
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)
    override val hasMainPage = true
    override val hasChromecastSupport = true
    override val hasDownloadSupport = true

    private companion object {
        const val TMDB = "https://api.themoviedb.org/3"
        const val TMDB_KEY = "8476a7ab80ad76f0936744df0430e67c"
        const val WING = "https://lists2.wing.st"
        const val IMAGE = "https://image.tmdb.org/t/p/w500"
        const val MAX_ITEMS = 24
        const val MAX_COLLECTIONS = 3
        const val MAX_SEASONS = 20
        const val MAX_EPISODES = 500
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        if (page > 1) return null
        val lists = try {
            val root = JSONObject(app.get("$WING/joy").text)
            val collections = root.optJSONArray("collections")
            (0 until (collections?.length() ?: 0).coerceAtMost(MAX_COLLECTIONS)).flatMap { index ->
                val path = collections?.optJSONObject(index)?.optString("path").orEmpty()
                if (path.isBlank()) emptyList() else {
                    val items = JSONObject(app.get("$WING$path?limit=$MAX_ITEMS").text)
                        .optJSONArray("items")
                    items?.toSearchList().orEmpty()
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
        return lists.takeIf { it.isNotEmpty() }?.let {
            newHomePageResponse(listOf(HomePageList("Featured", it.take(MAX_ITEMS), true)))
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val value = query.trim()
        if (value.isBlank()) return emptyList()
        return try {
            val url = "$TMDB/search/multi?language=en-US&query=${URLEncoder.encode(value, "UTF-8")}" +
                "&page=1&include_adult=false&api_key=$TMDB_KEY"
            JSONObject(app.get(url).text).optJSONArray("results")?.toSearchList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun JSONArray.toSearchList(): List<SearchResponse> =
        (0 until length()).mapNotNull { optJSONObject(it)?.toSearchResponse() }

    private fun JSONObject.toSearchResponse(): SearchResponse? {
        val id = optJSONObject("ids")?.optInt("tmdb", 0)?.takeIf { it > 0 }
            ?: optInt("id", 0).takeIf { it > 0 }
            ?: return null
        val type = optString("media_type").ifBlank { optString("type") }.lowercase()
        if (type != "movie" && type != "tv") return null
        val title = optString("title").ifBlank { optString("name") }.ifBlank { return null }
        val path = if (type == "movie") "/movie/$id" else "/series/$id"
        val year = yearFrom(optString("release_date").ifBlank { optString("first_air_date") })
            ?: optInt("year", 0).takeIf { it > 0 }
        val score = optDouble("vote_average", optDouble("score", 0.0))
            .takeIf { it > 0 }?.let(Score::from10)
        val poster = optString("poster_path").ifBlank { optString("poster") }
        return if (type == "movie") newMovieSearchResponse(title, mainUrl + path, TvType.Movie) {
            posterUrl = image(poster)
            this.year = year
            this.score = score
        } else newTvSeriesSearchResponse(title, mainUrl + path, TvType.TvSeries) {
            posterUrl = image(poster)
            this.year = year
            this.score = score
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val safe = canonical(url)
        if (!isSafeHttpUrl(safe) || !safe.startsWith("$mainUrl/")) return null
        val match = Regex("""/(movie|series)/(\d+)(?:$|/)""").find(safe) ?: return null
        val type = match.groupValues[1]
        val id = match.groupValues[2]
        val detail = try {
            val endpoint = if (type == "movie") {
                "$TMDB/movie/$id?append_to_response=release_dates,images,watch/providers,credits,videos,external_ids,keywords&include_image_language=en,null&include_adult=false&api_key=$TMDB_KEY"
            } else {
                "$TMDB/tv/$id?append_to_response=content_ratings,images,watch/providers,credits,seasons,external_ids&include_image_language=en,null&api_key=$TMDB_KEY"
            }
            JSONObject(app.get(endpoint).text)
        } catch (_: Exception) {
            return null
        }
        val title = detail.optString("title").ifBlank { detail.optString("name") }.ifBlank { return null }
        val poster = image(detail.optString("poster_path"))
        val backdrop = image(detail.optString("backdrop_path"))
        val year = yearFrom(detail.optString("release_date").ifBlank { detail.optString("first_air_date") })
        val plot = detail.optString("overview").ifBlank { null }
        val score = detail.optDouble("vote_average", 0.0).takeIf { it > 0 }?.let(Score::from10)
        val tags = detail.optJSONArray("genres")?.names()
        val data = dataJson(mapOf("id" to id, "type" to type, "title" to title))

        if (type == "movie") {
            return newMovieLoadResponse(title, safe, TvType.Movie, data) {
                posterUrl = poster
                backgroundPosterUrl = backdrop
                this.year = year
                this.plot = plot
                this.score = score
                this.tags = tags
            }
        }

        val seasons = detail.optJSONArray("seasons")
            ?.let { (0 until it.length()).mapNotNull { index -> it.optJSONObject(index) } }
            .orEmpty()
            .filter { it.optInt("season_number", 0) > 0 }
            .take(MAX_SEASONS)
        val episodes = seasons.flatMap { season ->
            val number = season.optInt("season_number", 0)
            fetchEpisodes(id, number, title)
        }.take(MAX_EPISODES)
        if (episodes.isEmpty()) return null
        return newTvSeriesLoadResponse(title, safe, TvType.TvSeries, episodes) {
            posterUrl = poster
            backgroundPosterUrl = backdrop
            this.year = year
            this.plot = plot
            this.score = score
            this.tags = tags
            this.seasonNames = seasons.mapNotNull {
                val number = it.optInt("season_number", 0)
                number.takeIf { value -> value > 0 }?.let { value ->
                    SeasonData(value, it.optString("name").ifBlank { null }, null)
                }
            }
        }
    }

    private suspend fun fetchEpisodes(id: String, season: Int, title: String): List<Episode> {
        val episodes = try {
            JSONObject(app.get("$TMDB/tv/$id/season/$season?language=en-US&api_key=$TMDB_KEY").text)
                .optJSONArray("episodes")
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        return (0 until episodes.length().coerceAtMost(MAX_EPISODES)).mapNotNull { index ->
            val item = episodes.optJSONObject(index) ?: return@mapNotNull null
            val number = item.optInt("episode_number", 0).takeIf { it > 0 } ?: return@mapNotNull null
            newEpisode(dataJson(mapOf("id" to id, "type" to "tv", "s" to season, "e" to number, "title" to title))) {
                this.season = season
                this.episode = number
                name = item.optString("name").ifBlank { null }
                description = item.optString("overview").ifBlank { null }
                posterUrl = image(item.optString("still_path"))
                runTime = item.optInt("runtime", 0).takeIf { it > 0 }
            }
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        // Fixture evidence confirms metadata routes only; no resolver/stream/subtitle/audio
        // endpoint is documented, so never invent a playback URL.
        val candidate = runCatching { JSONObject(data).optString("url") }.getOrNull()
        if (!candidate.isNullOrBlank() && !isSafeHttpUrl(candidate)) return false
        return false
    }

    private fun canonical(url: String): String = url.trimEnd('/')

    private fun isSafeHttpUrl(value: String): Boolean {
        val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", true) && !uri.host.isNullOrBlank()
    }

    private fun image(path: String?): String? {
        val value = path?.ifBlank { null } ?: return null
        return if (value.startsWith("http")) value else IMAGE + if (value.startsWith("/")) value else "/$value"
    }

    private fun yearFrom(value: String): Int? =
        Regex("""^(\d{4})""").find(value)?.groupValues?.get(1)?.toIntOrNull()

    private fun JSONArray.names(): List<String>? =
        (0 until length()).mapNotNull { optJSONObject(it)?.optString("name")?.ifBlank { null } }.ifEmpty { null }

    private fun dataJson(values: Map<String, Any?>): String =
        JSONObject().apply { values.forEach { (key, value) -> if (value != null) put(key, value) } }.toString()
}

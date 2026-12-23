package com.nikyokki

import com.keyiflerolsun.AlanAdi
import com.keyiflerolsun.EngelAsici
import com.keyiflerolsun.ortakCoz
import com.keyiflerolsun.PichiveOynatici
import com.keyiflerolsun.YedekSunucu

import android.util.Log
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.utils.*
import org.jsoup.Jsoup

/**
 * 26.11.2026: site Next.js App Router'a geçti. Eski api/bg uçları 404,
 * __NEXT_DATA__ kalktı. Veriler SSR "flight" payload'ında, oynatıcı kaynakları
 * pichive iframe'lerinde.
 */
class AsyaWatch : MainAPI() {
    override var mainUrl = AlanAdi.al("AsyaWatch", "https://asyawatch.com")
    override var name = "AsyaWatch"
    override val hasMainPage = true
    override var lang = "tr"
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "film" to "Yeni Eklenen Filmler",
        "film:Aksiyon" to "Aksiyon Filmleri",
        "film:Dram" to "Dram Filmleri",
        "film:Komedi" to "Komedi Filmleri",
        "film:Korku" to "Korku Filmleri",
        "film:Bilim Kurgu" to "Bilim Kurgu Filmleri",
        "dizi" to "Yeni Eklenen Diziler",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val (kind, genre) = request.data.split(":", limit = 2).let {
            it[0] to it.getOrNull(1).orEmpty()
        }
        val list: List<SearchResponse> = if (kind == "film") {
            val html = EngelAsici.http.get("$mainUrl/film-izle").text
            // Kartta yalnız ilk tür yazıyor ("2026 · Aksiyon"); tür satırları sayfadaki film verisinden
            // (bütün türleriyle ~240 film) süzülür, veri okunamazsa kartlara düşülür.
            val filmler = if (genre.isBlank()) parseFilms(html) else parseFilmVerisi(html).ifEmpty { parseFilms(html) }
            filmler.filter { genre.isBlank() || it.genres.contains(genre, ignoreCase = true) }
                .map { it.toSearchResponse() }
        } else {
            parseSeries(EngelAsici.http.get("$mainUrl/kesfet").text)
        }
        val from = (page - 1) * 20
        val items = if (from >= list.size) emptyList() else list.drop(from).take(20)
        return newHomePageResponse(request.name, items, from + 20 < list.size)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        // 13.12.2026: sitenin kendi arama sayfası (/ara?q=) bütün arşivde arıyor; liste
        // sayfalarını süzmek yalnızca ilk sayfadakileri buluyordu (ör. "Tantara" çıkmıyordu).
        val aramaHtml = runCatching {
            EngelAsici.http.get("$mainUrl/ara?q=${java.net.URLEncoder.encode(query.trim(), "UTF-8")}").text
        }.getOrNull()
        if (aramaHtml != null) {
            val bulunan = parseFilms(aramaHtml).map { it.toSearchResponse() } + parseSeries(aramaHtml)
            if (bulunan.isNotEmpty()) return bulunan.take(40)
        }
        val films = parseFilms(EngelAsici.http.get("$mainUrl/film-izle").text).map { it.toSearchResponse() }
        val series = parseSeries(EngelAsici.http.get("$mainUrl/kesfet").text)
        return (films + series).filter { it.name.lowercase().contains(q) }.take(40)
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse {
        val html = EngelAsici.http.get(url).text
        val doc = Jsoup.parse(html)
        val ld = doc.select("script[type=application/ld+json]").mapNotNull { script ->
            runCatching { mapper.readTree(script.data()) }.getOrNull()
        }.firstOrNull { node -> node.path("@type").asText() in setOf("Movie", "TVSeries", "TVEpisode") }
            ?: throw ErrorLoadingException("İçerik bulunamadı")

        val title = ld.path("name").asText().ifBlank { doc.selectFirst("h1")?.text().orEmpty() }
        val poster = jsonText(ld, "image")?.let { cleanImg(it) }
        val plot = ld.path("description").asText().ifBlank { null }
        // 23.12.2026: datePublished içeriğin siteye eklendiği gün (hep 2026 çıkıyordu). Filmin yapım yılı
        // sayfanın Next.js verisinde; dizi sayfalarında yıl yok, boş kalır.
        val year = Regex("""\\"tax\\":\{\\"year\\":\{\\"name\\":\\"(\d{4})""").find(html)?.groupValues?.get(1)?.toIntOrNull()
        val score = ld.path("aggregateRating").path("ratingValue").asText()
            .takeIf { it.isNotBlank() && it != "0" && it != "0.0" }?.let { Score.from10(it) }
        val actors = ld.path("actor").mapNotNull { actor ->
            actor.path("name").asText().takeIf { it.isNotBlank() }?.let {
                Actor(it, jsonText(actor, "image"))
            }
        }
        val duration = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?").find(ld.path("timeRequired").asText())
            ?.let { (it.groupValues[1].toIntOrNull() ?: 0) * 60 + (it.groupValues[2].toIntOrNull() ?: 0) }
            ?: 0

        // Bölümler eskiden doğrudan "episode"daydı; 13.12.2026'dan beri sezon sezon "containsSeason" içinde
        fun liste(n: com.fasterxml.jackson.databind.JsonNode) = if (n.isArray) n.toList() else if (n.isMissingNode || n.isNull) emptyList() else listOf(n)
        val sezonlar = liste(ld.path("containsSeason")).map { it.path("seasonNumber").asInt(1) to liste(it.path("episode")) }
            .ifEmpty { listOf(1 to liste(ld.path("episode"))) }
        val episodes = sezonlar.flatMap { (sezon, bolumler) ->
            bolumler.mapIndexedNotNull { i, ep ->
                val epUrl = ep.path("url").asText().ifBlank { return@mapIndexedNotNull null }
                newEpisode(fixUrl(epUrl)) {
                    this.name = ep.path("name").asText()
                    this.season = sezon
                    this.episode = ep.path("episodeNumber").asInt(0).takeIf { it > 0 }
                        ?: Regex("""bolum-(\d+)""").find(epUrl)?.groupValues?.get(1)?.toIntOrNull() ?: (i + 1)
                }
            }
        }.distinctBy { it.data }

        return if (ld.path("@type").asText() == "TVSeries" && episodes.isNotEmpty()) {
            newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.year = year
                this.plot = plot
                this.score = score
                this.duration = duration
                addActors(actors)
            }
        } else {
            newMovieLoadResponse(title, url, if (ld.path("@type").asText() == "TVEpisode") TvType.TvSeries else TvType.Movie, url) {
                this.posterUrl = poster
                this.year = year
                this.plot = plot
                this.score = score
                this.duration = duration
                addActors(actors)
            }
        }
    }

    override fun getVideoInterceptor(extractorLink: ExtractorLink) = YedekSunucu

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val html = EngelAsici.http.get(data).text
        // 13.12.2026: oynatıcı iframe'leri sayfada değil, __NEXT_DATA__ içindeki base64
        // "secureData"da ve adresleri şemasız ("//four.pichive.online/...")
        val embeds = PichiveOynatici.iframeler(html + "\n" + PichiveOynatici.gizliVeri(html))
        if (embeds.isEmpty()) {
            Log.d("ASYA", "kaynak bulunamadı: $data")
            return false
        }
        var found = false
        for (embed in embeds) {
            found = if (embed.contains("pichive")) {
                PichiveOynatici.coz(embed, data, name, subtitleCallback, callback) || found
            } else {
                ortakCoz(embed, mainUrl, subtitleCallback, callback) || found
            }
        }
        return found
    }

    // 13.12.2026: kartlar "a.pc" sınıfını kaybetti, başlık <h2>'de, puan <h4>'te, türler
    // başlığın altındaki <span>'de. Eski düzen (b / .imdb / small) de okunmaya devam ediyor.
    private fun kartlar(html: String, onek: String) =
        Jsoup.parse(html).select("a[href^=$onek]").filter { it.attr("href").count { c -> c == '/' } == 2 }

    private fun kartBasligi(a: org.jsoup.nodes.Element): String? =
        a.selectFirst("b, h2, h3")?.text()?.ifBlank { null }
            ?: a.attr("title").removeSuffix(" izle").ifBlank { null }
            ?: a.selectFirst("img")?.attr("alt")?.ifBlank { null }
            ?: a.attr("aria-label").substringBefore(",").ifBlank { null }

    private fun kartResmi(a: org.jsoup.nodes.Element): String? =
        a.selectFirst("img")?.let { it.attr("src").ifBlank { it.attr("data-src") } }?.ifBlank { null }?.let { cleanImg(it) }

    private fun parseSeries(html: String): List<SearchResponse> =
        kartlar(html, "/dizi/").mapNotNull { a ->
            val title = kartBasligi(a) ?: return@mapNotNull null
            newTvSeriesSearchResponse(title, fixUrl(a.attr("href")), TvType.TvSeries) {
                this.posterUrl = kartResmi(a)
            }
        }.distinctBy { it.url }

    private fun parseFilms(html: String): List<FilmCard> =
        kartlar(html, "/film/").mapNotNull { a ->
            val title = kartBasligi(a) ?: return@mapNotNull null
            FilmCard(
                title = title,
                url = fixUrl(a.attr("href")),
                poster = kartResmi(a),
                score = (a.selectFirst(".imdb") ?: a.selectFirst("h4"))?.text()?.trim(),
                genres = (a.selectFirst("small") ?: a.selectFirst("h2 + span"))?.text().orEmpty()
            )
        }.distinctBy { it.url }

    /** Sayfaya gömülü film verisi: {"id":..,"t":"Colony","g":["Aksiyon","Bilim Kurgu"],"p":"…","u":"/film/colony"} */
    private fun parseFilmVerisi(html: String): List<FilmCard> {
        fun alan(kayit: String, ad: String) =
            Regex("""\\"$ad\\":\\"((?:[^"\\]|\\\\.)*?)\\"""").find(kayit)?.groupValues?.get(1)
        return Regex("""\{\\"id\\":\d+,([^{}]*)\}""").findAll(html).mapNotNull { m ->
            val kayit = m.groupValues[1]
            val baslik = alan(kayit, "t") ?: return@mapNotNull null
            val yol = alan(kayit, "u")?.takeIf { it.startsWith("/film/") } ?: return@mapNotNull null
            val turler = Regex("""\\"g\\":\[([^\]]*)]""").find(kayit)?.groupValues?.get(1)
                ?.replace("\\\"", "")?.replace(",", ", ").orEmpty()
            FilmCard(
                title = baslik,
                url = fixUrl(yol),
                poster = alan(kayit, "p")?.replace("\\/", "/"),
                score = Regex("""\\"im\\":([\d.]+)""").find(kayit)?.groupValues?.get(1),
                genres = turler
            )
        }.distinctBy { it.url }.toList()
    }

    private fun jsonText(node: com.fasterxml.jackson.databind.JsonNode, key: String): String? {
        val value = node.get(key) ?: return null
        return if (value.isTextual) value.asText() else value.path("url").asText().ifBlank { null }
    }

    private fun cleanImg(url: String?): String? =
        url?.replace("images-macellan-online.cdn.ampproject.org/i/s/", "")

    private data class FilmCard(
        val title: String,
        val url: String,
        val poster: String?,
        val score: String?,
        val genres: String
    )

    private fun FilmCard.toSearchResponse(): SearchResponse =
        newMovieSearchResponse(title, url, TvType.Movie) {
            this.posterUrl = poster
            this.score = this@toSearchResponse.score?.let { Score.from10(it) }
        }

    private companion object {
        val mapper: ObjectMapper = ObjectMapper().registerModule(KotlinModule.Builder().build())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
    }
}

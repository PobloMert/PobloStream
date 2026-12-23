// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun

import android.util.Log
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import okhttp3.Interceptor
import okhttp3.Response
import org.jsoup.Jsoup

class DiziKorea : MainAPI() {
    override var mainUrl              = AlanAdi.al("DiziKorea", "https://dizikorea3.com")
    override var name                 = "DiziKorea"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = true
    override val supportedTypes       = setOf(TvType.AsianDrama)

        override var sequentialMainPage = false // kategoriler aynı anda (TarayiciGetir fetch\'leri paralel)
    override var sequentialMainPageDelay       = 150L  // ? 0.15 saniye
    override var sequentialMainPageScrollDelay = 150L  // ? 0.15 saniye

    // ! CloudFlare v2
    private val interceptor      by lazy { TarayiciGetir.Yakalayici() } // Cloudflare: sayfa görünmez tarayıcıyla alınır



    override val mainPage = mainPageOf(
        "${mainUrl}/kore-dizileri-izle-dq2/sayfa/"  to "Kore Dizileri",   // 2026-12: -dq1 → -dq2
        "${mainUrl}/japon-dizileri-izle/sayfa/"     to "Japon Dizileri",
        "${mainUrl}/kore-filmleri-izle-dq/sayfa/" to "Kore Filmleri",
        "${mainUrl}/tayland-dizileri-izle/sayfa/" to "Tayland Dizileri",
        "${mainUrl}/tayland-filmleri/sayfa/"    to "Tayland Filmleri",
        "${mainUrl}/cin-dizileri-izle/sayfa/"   to "Çin Dizileri",
        "${mainUrl}/cin-filmleri/sayfa/"        to "Çin Filmleri"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val document = EngelAsici.http.get("${request.data}${page}", interceptor = interceptor).document
        Log.d("DZK", "Ana sayfa HTML içeriği:\n${document.outerHtml()}")
        val home     = document.select("a.poster-card").mapNotNull { it.toSearchResult() }

        return newHomePageResponse(request.name, home)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val title     = this.selectFirst("span.poster-card-title")?.text()?.trim()
            ?: this.selectFirst("div.poster-card-meta")?.text()?.trim()
            ?: return null
        val href      = fixUrlNull(this.attr("href")) ?: return null
        val posterUrl = fixUrlNull(this.selectFirst("div.poster-card-image img")?.attr("src"))

        return newTvSeriesSearchResponse(title, href, TvType.AsianDrama) { this.posterUrl = posterUrl }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val response = EngelAsici.http.get(
            "${mainUrl}/ara?q=$query",
            interceptor = interceptor
        ).parsedSafe<KoreaSearchResponse>()

        val results = mutableListOf<SearchResponse>()
        response?.items?.forEach { item ->
            val href = fixUrl(item.url)
            val title = item.title
            val posterUrl = fixUrlNull(item.poster)

            results.add(newTvSeriesSearchResponse(title, href, TvType.AsianDrama) {
                this.posterUrl = posterUrl
            })
        }

        return results
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val document = EngelAsici.http.get(url, interceptor = interceptor).document

        val title       = document.selectFirst("h1.series-title, h1.watch-title")?.text()?.trim() ?: return null
        val poster      = fixUrlNull(document.selectFirst("div.series-hero-poster img, img.sidebar-poster")?.attr("src"))
        val konu        = document.selectFirst("div.series-about-text")?.text()?.trim()?.ifBlank { null }
        // Yıl dizide rozet olarak, filmde yalnız sayfa başlığında: "The Shadow's Edge (2025) izle"
        val yil         = (document.select("span.meta-badge").map { it.text().trim() }.firstOrNull { it.matches(Regex("""(19|20)\d{2}""")) }
            ?: Regex("""\(((?:19|20)\d{2})\)""").find(document.title())?.groupValues?.get(1))?.toIntOrNull()

        if (url.contains("/dizi/")) {
            val episodes    = mutableListOf<Episode>()
            document.select("div.episode-list").forEach {
                val epSeason = it.attr("data-season").toIntOrNull()

                it.select("a.episode-item").forEach ep@ { episodeElement ->
                    val epHref    = fixUrlNull(episodeElement.attr("href")) ?: return@ep
                    val epEpisode = episodeElement.selectFirst("span.ep-number")?.text()?.trim()?.toIntOrNull()

                    episodes.add(newEpisode(epHref) {
                        this.name = "${epSeason}. Sezon ${epEpisode}. Bölüm"
                        this.season = epSeason
                        this.episode = epEpisode
                    })
                }
            }

            return newTvSeriesLoadResponse(title, url, TvType.AsianDrama, episodes) {
                this.posterUrl = poster
                this.plot      = konu
                this.year      = yil
            }
        } else {
            return newMovieLoadResponse(title, url, TvType.AsianDrama, url) {
                this.posterUrl = poster
                this.plot      = konu
                this.year      = yil
            }
        }
    }

    override suspend fun loadLinks(
    data: String,
    isCasting: Boolean,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    Log.d("DZK", "data » $data")
    val document = EngelAsici.http.get(data, interceptor = interceptor).document

    document.select("div.player-source iframe").forEach {
        val rawHhs = it.attr("data-src")
        Log.d("DZK", "Found button with data-src: $rawHhs")

        val iframe = fixUrlNull(rawHhs) ?: return@forEach
        Log.d("DZK", "iframe » $iframe")

        ortakCoz(iframe, "$mainUrl/", subtitleCallback, callback)
    }

    return true
    }
}

package com.keyiflerolsun

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.utils.M3u8Helper
import com.lagradost.cloudstream3.utils.AppUtils.tryParseJson
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.newExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.loadExtractor
import org.jsoup.nodes.Element

class DDizi : MainAPI() {
    override var mainUrl              = AlanAdi.al("Ddizi", "https://www.ddizi.tel")
    override var name                 = "DDizi"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.TvSeries)

    override val mainPage = mainPageOf(
        "$mainUrl/yeni-eklenenler1"  to "Son Eklenen Bölümler",
        "$mainUrl/yabanci-dizi-izle" to "Yabancı Diziler",
        "$mainUrl"                   to "Yerli Diziler",
        "$mainUrl/eski.diziler"      to "Eski Diziler"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page > 1) "${request.data}/$page" else request.data
        val document = EngelAsici.http.get(url, headers = getHeaders(mainUrl)).document
    
        val home = when (request.name) {
            "Yerli Diziler" -> {
                val listItems = document.selectFirst("ul.list_")  // Sadece ilkini al
                    ?.select("li > a")
                    ?.mapNotNull {
                        val title = it.text()?.trim() ?: return@mapNotNull null
                        val rawHref = it.attr("href") ?: return@mapNotNull null
        
                        // İstenmeyen bağlantıları atla
                        if (rawHref.contains("eski.diziler") || rawHref.contains("yabanci-dizi-izle")) {
                            return@mapNotNull null
                        }
        
                        val cleanedHref = fixUrl(rawHref.replace(Regex("-\\d*-?son-bolum-izle/?$"), ""))
        
                        val posterDoc = EngelAsici.http.get(cleanedHref, headers = getHeaders(mainUrl)).document
                        val posterUrl = posterDoc.afis()
        
                        newTvSeriesSearchResponse(title, cleanedHref, TvType.TvSeries) {
                            this.posterUrl = posterUrl
                        }
                    }?.take(36)
        
                listItems ?: emptyList()
            }
        
            else -> {
                document.select("div.dizi-boxpost, div.dizi-boxpost-cat")
                    .mapNotNull { it.toSearchResult() }
            }
        }
    
        val hasNextPage = document.selectFirst(".pagination a:contains(Sonraki)") != null
        return newHomePageResponse(request.name, home, hasNextPage)
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val linkElement = selectFirst("a") ?: return null
        val title = linkElement.kartAdi().ifBlank { return null }
        val href = fixUrl(linkElement.attr("href") ?: return null)
        val posterUrl = afis()

        return newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
            this.posterUrl = posterUrl
        }
    }

    /** Kart adı: bağlantının kendi yazısı. İçindeki <span class="bolum-etiket">26.Bölüm</span> ada yapışıyordu (23.12.2026). */
    private fun Element.kartAdi(): String = ownText().trim().ifBlank { text().trim() }

    /** Afiş: "img-back-cat" sınıfı artık resimde değil, onu saran <span>'da; asıl adres data-src'de (23.12.2026). */
    private fun Element.afis(): String? =
        selectFirst("div.afis img, img.afis, img.img-back, img.img-back-cat, .img-back-cat img")
            ?.let { fixUrlNull(it.attr("data-src").ifBlank { it.attr("src") }.ifBlank { null }) }

    override suspend fun search(query: String): List<SearchResponse> {
        Log.d("DDizi:", "Searching for $query")
        
        val formData = mapOf("arama" to query)
        
        val document = EngelAsici.http.post(
            "$mainUrl/arama/", 
            data = formData, 
            headers = getHeaders(mainUrl)
        ).document
        val results = ArrayList<SearchResponse>()
        
        try {
            val boxCatResults = document.select("div.dizi-boxpost-cat").mapNotNull { it.toSearchResult() }
            if (boxCatResults.isNotEmpty()) {
                Log.d("DDizi:", "Found ${boxCatResults.size} box-cat results")
                results.addAll(boxCatResults)
            }
        } catch (e: Exception) {
            Log.d("DDizi:", "Error parsing box-cat search results: ${e.message}")
        }
        
        if (results.isEmpty()) {
            try {
                val boxResults = document.select("div.dizi-boxpost").mapNotNull { it.toSearchResult() }
                if (boxResults.isNotEmpty()) {
                    Log.d("DDizi:", "Found ${boxResults.size} box results")
                    results.addAll(boxResults)
                }
            } catch (e: Exception) {
                Log.d("DDizi:", "Error parsing box search results: ${e.message}")
            }
        }
        
        if (results.isEmpty()) {
            try {
                val altResults = document.select("div.dizi-listesi a, div.yerli-diziler li a, div.yabanci-diziler li a").mapNotNull { 
                    val title = it.text()?.trim() ?: return@mapNotNull null
                    val href = fixUrl(it.attr("href") ?: return@mapNotNull null)
                    
                    newTvSeriesSearchResponse(title, href, TvType.TvSeries) {
                        this.posterUrl = null
                    }
                }
                
                if (altResults.isNotEmpty()) {
                    Log.d("DDizi:", "Found ${altResults.size} alternative results")
                    results.addAll(altResults)
                }
            } catch (e: Exception) {
                Log.d("DDizi:", "Error parsing alternative search results: ${e.message}")
            }
        }
        
        return results
    }

    override suspend fun load(url: String): LoadResponse {
        val document = EngelAsici.http.get(url, headers = getHeaders(mainUrl)).document
        val fullTitle = document.selectFirst("h1, h2")?.text()?.trim()
            ?: document.selectFirst("div.dizi-boxpost-cat a")?.kartAdi() ?: ""

        // Başlık ayrıştırma için daha basit bir yöntem
        val (ad, season, episode) = parseTitle(fullTitle)
        // Dizi sayfasında ad son bölümün kartından geliyor: "Ahh İstanbul 11.Bölüm Final"
        val title = if (episode != null) ad.removeSuffix(" Final") else ad
    
        val posterUrl = fixUrlNull(document.selectFirst("meta[property=og:image]")?.attr("content")?.ifBlank { null }) ?: document.afis()
    
        // Bölüm sayfasında ilk <p> telif satırı; açıklama og:description'da (23.12.2026)
        val plot = (document.selectFirst("div.dizi-aciklama, div.aciklama")?.text()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")
            ?: document.selectFirst("p")?.text())?.trim()?.ifBlank { null }

        val episodes = mutableListOf<Episode>()
    
        if (url.contains("/dizi/") || url.contains("/diziler/")) {
            // Dizi sayfasıysa tüm bölümleri topla
            var currentPage = 0
            var hasMorePages = true

            while (hasMorePages) {
                val pageUrl = if (currentPage == 0) url else "$url/sayfa-$currentPage"
                val pageDoc = if (currentPage == 0) document else EngelAsici.http.get(pageUrl, headers = getHeaders(mainUrl)).document

                val pageEpisodes = pageDoc.select("div.bolumler a, div.sezonlar a, div.dizi-arsiv a, div.dizi-boxpost-cat a")
                    .mapNotNull { ep ->
                        val name = ep.kartAdi()
                        val href = fixUrl(ep.attr("href"))
                        val (epTitle, epSeason, epEpisode) = parseTitle(name)
                        newEpisode(href) {
                            this.name = epTitle
                            this.season = epSeason
                            this.episode = epEpisode
                        }
                    }

                episodes.addAll(pageEpisodes)
                currentPage++
                hasMorePages = pageEpisodes.isNotEmpty() && pageDoc.selectFirst(".pagination a:contains(Sonraki)") != null
            }
        } else {
            // Tek bölüm sayfası
            episodes.add(newEpisode(url) {
                this.name = fullTitle
                this.season = season
                this.episode = episode
                this.description = plot
            })
        }

        return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
            this.posterUrl = posterUrl
            this.plot = plot
        }
    }

    private fun parseTitle(fullTitle: String): Triple<String, Int, Int?> {
        val seasonMatch = Regex("""(\d+)\.?\s*Sezon""", RegexOption.IGNORE_CASE).find(fullTitle)
        val episodeMatch = Regex("""(\d+)\.?\s*Bölüm""", RegexOption.IGNORE_CASE).find(fullTitle)
        val season = seasonMatch?.groupValues?.get(1)?.toIntOrNull() ?: 1
        val episode = episodeMatch?.groupValues?.get(1)?.toIntOrNull()

        // Baştaki sayı silinmez: "1899", "20 Dakika" gibi adların parçası (23.12.2026)
        val title = fullTitle.replace(Regex("""\d+\.?\s*Sezon\s*|\d+\.?\s*Bölüm\s*|Sezon Finali""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+izle\s*$""", RegexOption.IGNORE_CASE), "").trim()
        return Triple(title, season, episode)
    }

override suspend fun loadLinks(
    data: String,
    isCasting: Boolean,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    val document = EngelAsici.http.get(data, headers = getHeaders(mainUrl)).document

    // Check for iframe with YouTube in src
    val iframeSrc = document.selectFirst("iframe")?.attr("src")
    if (iframeSrc?.contains("youtube", ignoreCase = true) == true) {
        // Log the iframe src for debugging
        Log.d("DDizi:", "iframeSrc = $iframeSrc")
        
        // Extract the YouTube URL from the id parameter
        val youtubeUrl = Regex("""id=(https://.*?)(?:&|$)""").find(iframeSrc)?.groupValues?.get(1)
        if (youtubeUrl != null) {
        Log.d("DDizi:", "Calling loadExtractor with $youtubeUrl")
            try {
                loadExtractor(youtubeUrl, "", subtitleCallback, callback)
                return true
            } catch (e: Exception) {
                Log.e("DDizi:", "loadExtractor failed: ${e.message}", e)
            }
    }
}

    // Proceed to og:video extraction if YouTube iframe is not present or fails
    val ogVideo = document.selectFirst("meta[property=og:video]")?.attr("content")
        ?: return loadExtractor(data, data, subtitleCallback, callback) // Fallback to loadExtractor if no og:video

    val playerDoc = EngelAsici.http.get(ogVideo, headers = getHeaders(data)).document
    val jwScript = playerDoc.select("script").firstOrNull { it.html().contains("jwplayer") && it.html().contains("sources") }
        ?: return loadExtractor(ogVideo, data, subtitleCallback, callback) // Fallback to loadExtractor if no JW script

    val sourcesRegex = Regex("""sources:\s*\[\s*\{(.*?)\}\s*,?\s*\]""", RegexOption.DOT_MATCHES_ALL)
    val fileRegex = Regex("""file:\s*["'](.*?)["']""")
    val sourcesMatch = sourcesRegex.find(jwScript.html()) ?: return false
    val fileUrl = fileRegex.find(sourcesMatch.groupValues[1])?.groupValues?.get(1)?.replace("\\/", "/") ?: return false

    val isHls = fileUrl.contains(".m3u8") || fileUrl.contains("hls")
    val quality = Regex("""label:\s*["'](.*?)["']""").find(sourcesMatch.groupValues[1])?.groupValues?.get(1) ?: "Auto"

    // 23.12.2026: oynatıcı sayfası "no-referrer" diyorsa (Yandex, Twitter) video sunucusu site adresini görünce 403
    // veriyor; demiyorsa (streambox) tersine adresi ve sayfayı açan tarayıcı kimliğini istiyor ("security error").
    val adresGizli   = playerDoc.selectFirst("meta[name=referrer][content=no-referrer]") != null
    val videoReferer = if (adresGizli) "" else ogVideo
    val videoHeaders = mapOf("Accept" to "*/*", "User-Agent" to USER_AGENT) +
        if (adresGizli) emptyMap() else mapOf("Referer" to ogVideo)

    callback.invoke(
        newExtractorLink(
            source = name,
            name = "$name - $quality",
            url = fileUrl,
            type = if (isHls) ExtractorLinkType.M3U8 else INFER_TYPE
            ) {
            this.quality = getQualityFromName(quality)
            this.headers = videoHeaders
          }
    )

    if (isHls) {
        M3u8Helper.generateM3u8(name, fileUrl, videoReferer, headers = videoHeaders).forEach(callback)
    }

    return true
}

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

        private fun getHeaders(referer: String): Map<String, String> = mapOf(
            "accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,image/apng,*/*;q=0.8",
            "user-agent" to USER_AGENT,
            "referer" to referer
        )
    }
}

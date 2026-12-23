package com.nikyokki

import com.keyiflerolsun.AlanAdi
import com.keyiflerolsun.EngelAsici

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Element

class DMax : MainAPI() {
    override var mainUrl              = AlanAdi.al("DMax", "https://www.dmax.com.tr")
    override var name                 = "DMax"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val hasChromecastSupport = true
    override val hasDownloadSupport   = true
    override val supportedTypes       = setOf(TvType.TvSeries)
    private val headers = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:138.0) Gecko/20100101 Firefox/138.0",
        "Accept" to "*/*",
        "Accept-Language" to "en-US,en;q=0.5",
        "Content-Type" to "application/x-www-form-urlencoded; charset=UTF-8",
        "X-Requested-With" to "XMLHttpRequest",
        "Origin" to mainUrl,
        "DNT" to "1",
        "Sec-GPC" to "1",
        "Connection" to "keep-alive",
        "Referer" to mainUrl,
        "Sec-Fetch-Dest" to "empty",
        "Sec-Fetch-Mode" to "cors",
        "Sec-Fetch-Site" to "same-origin",
        "Priority" to "u=0"
    )

    override val mainPage = mainPageOf(
        "${mainUrl}/kesfet"      to "Öne Çıkanlar",
        "${mainUrl}/kesfet/a-z"      to "A-Z",
        "${mainUrl}/kesfet/turbo"      to "Turbo",
        "${mainUrl}/kesfet/dogayla-ic-ice"      to "Doğayla İç içe",
        "${mainUrl}/kesfet/zorlu-isler"      to "Zorlu İşler",
        "${mainUrl}/kesfet/spor"      to "Spor",
        "${mainUrl}/kesfet/belgesel"      to "Belgesel",
        "${mainUrl}/kesfet/nasil-yapiliyor"      to "Nasıl Yapılıyor?",
        "${mainUrl}/kesfet/filmler"      to "Filmler",   // 2026-12: Popcorn Kuşağı kaldırıldı
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        if (page > 1) {
            val url = "$mainUrl/ajax/more"
            val pageDocument = SuresiGecmisSertifika.http.post(url, headers = headers, data = mapOf("type" to "discover",
                "slug" to request.data.split("/").last(), "page" to page.toString())).document
            val home     = pageDocument.select("div.poster").mapNotNull { it.toMainPageResult() }
            return newHomePageResponse(request.name, home)
        }
        val document = SuresiGecmisSertifika.http.get(request.data).document
        val home     = document.select("section.grid.dyn-content div.poster").mapNotNull { it.toMainPageResult() }

        return newHomePageResponse(request.name, home)
    }

    private fun Element.toMainPageResult(): SearchResponse? {
        val href      = fixUrlNull(this.selectFirst("a")?.attr("href")) ?: return null
        // 2026-12: site kartlarda adı vermiyor (img alt boş); ad adresin sonundan türetilir
        val title     = this.selectFirst("img")?.attr("alt")?.ifBlank { null }
            ?: href.trimEnd('/').substringAfterLast('/').split('-').filter { it.isNotEmpty() }
                .joinToString(" ") { k -> k.replaceFirstChar { it.uppercase() } }.ifBlank { return null }
        val posterUrl = fixUrlNull(this.selectFirst("img")?.attr("src"))

        return newTvSeriesSearchResponse(title, href, TvType.TvSeries) { this.posterUrl = posterUrl }
    }

    override suspend fun search(query: String): List<SearchResponse> {

        val doc = SuresiGecmisSertifika.http.post("$mainUrl/ajax/search", headers = headers, data = mapOf("query" to query)).document
        return doc.select("section.posters div.poster").mapNotNull {
            it.toMainPageResult()
        }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    /** Bölüm adresinin sonundaki numara: ".../20-sezon-19-bolum" içindeki 19 */
    private val bolumNo = Regex("""\d+(?=-[^-]+$)""")

    override suspend fun load(url: String): LoadResponse {
        val doc = SuresiGecmisSertifika.http.get(url).document
        val title = doc.selectFirst("div.slide-title h1")?.text() ?: "Bilinmeyen Başlık"
        val poster = doc.selectFirst("div.slide-background")?.attr("data-mobile-src")
        val description = doc.selectFirst("div.slide-description p")?.text()
        val programId = doc.selectFirst("li.current a")?.attr("data-program-id") ?: ""
        val episodeses = mutableListOf<Episode>()
        // Her sezon ayrı istek (~1 sn): eşzamanlı istenir, sıra korunur
        doc.select("select#video-filter-changer option").amap { it ->
            val szn = it.attr("value").toIntOrNull()
            val page = SuresiGecmisSertifika.http.post("$mainUrl/ajax/more", headers = headers, data =
            mapOf("type" to "episodes", "program_id" to programId, "page" to "0", "season" to szn.toString())).document
            val hre = page.selectFirst("div.item a")?.attr("href") ?: return@amap emptyList()
            // Yalnız sondaki bölüm numarası değişir: "20-sezon-20-bolum"da sezon da değişince başka sezonun bölümü açılıyordu
            val epNum = bolumNo.find(hre)?.value?.toIntOrNull() ?: 1
            (epNum downTo minOf(1, epNum)).map { i ->
                newEpisode(hre.replace(bolumNo, i.toString())) {
                    this.season = szn
                    this.episode = i
                }
            }
        }.forEach { episodeses.addAll(it) }
        if (episodeses.size == 0) {
            val docu = SuresiGecmisSertifika.http.get("$url/kisa-videolar").document
            docu.select("div.items a").forEach { it ->
                val href = it.attr("href")
                val img = it.selectFirst("img")?.attr("src")
                val epName = it.selectFirst("strong")?.text() + " - Kısa Video"
                episodeses.add(newEpisode(href) {
                    this.posterUrl = img
                    this.name = epName
                })
            }
        }

        return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodeses) {
            this.posterUrl = poster
            this.plot = description
        }

    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        Log.d("TLC", "data » $data")
        val document = SuresiGecmisSertifika.http.get(data).document
        val videoCode = document.selectFirst("div.videp-player-container div")?.attr("data-video-code")
        Log.d("TLC", "videoCode » $videoCode")
        val vidUrl = "https://dygvideo.dygdigital.com/api/redirect?PublisherId=27&ReferenceId=$videoCode&SecretKey=NtvApiSecret2014*"
        callback.invoke(
            newExtractorLink(
                source = this.name,
                name = this.name,
                url = vidUrl,
                ExtractorLinkType.M3U8
            ) {
                this.referer = "$mainUrl/"
                this. quality = Qualities.Unknown.value
            }
        )
        return true
    }
}

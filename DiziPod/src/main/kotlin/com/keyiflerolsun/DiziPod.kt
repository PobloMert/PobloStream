// ! Fikir ve oynatıcı akışı: patr0n (feroxx/Kekik-cloudstream). Liste, arama ve sezonlar sitenin
// ! Aralık 2026 yapısına göre yeniden yazıldı.

package com.keyiflerolsun

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class DiziPod : MainAPI() {
    override var mainUrl              = AlanAdi.al("DiziPod", "https://dizipod.com")
    override var name                 = "DiziPod"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = true
    override val supportedTypes       = setOf(TvType.TvSeries, TvType.Movie)

    override val mainPage = mainPageOf(
        "${mainUrl}/tum-bolumler/"                to "Yeni Bölümler",
        "${mainUrl}/trendler/"                    to "Trend Diziler",
        "${mainUrl}/dil/ingilizce/?type=filmler"  to "Yeni Filmler",
        "${mainUrl}/netflix-dizileri/"            to "Netflix Dizileri",
        "${mainUrl}/disney-dizileri/"             to "Disney+ Dizileri",
        "${mainUrl}/amazon-prime-dizileri/"       to "Prime Video Dizileri",
        "${mainUrl}/hbo-max-dizileri/"            to "HBO Max Dizileri",
        "${mainUrl}/apple-tv-dizileri/"           to "Apple TV+ Dizileri",
        "${mainUrl}/kore-dizileri/"               to "Kore Dizileri",
        "${mainUrl}/cin-dizileri/"                to "Çin Dizileri",
        "${mainUrl}/japon-dizileri/"              to "Japon Dizileri",
        "${mainUrl}/ulke/hindistan/?type=diziler" to "Hint Dizileri",   // menüdeki /hint-dizileri/ boş
        "${mainUrl}/asya-filmleri/"               to "Asya Filmleri",
        "${mainUrl}/tur/aksiyon/"                 to "Aksiyon",
        "${mainUrl}/tur/komedi/"                  to "Komedi",
        "${mainUrl}/tur/dram/"                    to "Dram",
        "${mainUrl}/tur/gerilim/"                 to "Gerilim",
        "${mainUrl}/tur/suc/"                     to "Suç",
        "${mainUrl}/tur/gizem/"                   to "Gizem",
        "${mainUrl}/tur/korku/"                   to "Korku",
        "${mainUrl}/tur/bilim-kurgu/"             to "Bilim Kurgu",
        "${mainUrl}/tur/fantastik/"               to "Fantastik",
        "${mainUrl}/tur/romantik/"                to "Romantik",
        "${mainUrl}/tur/animasyon/"               to "Animasyon",
        "${mainUrl}/tur/belgesel/"                to "Belgesel",
        "${mainUrl}/tur/mini-seri/"               to "Mini Dizi",
    )

    private val ajaxAdresi get() = "$mainUrl/wp/wp-admin/admin-ajax.php"
    private val ajaxBasligi = mapOf("X-Requested-With" to "XMLHttpRequest")
    private val bolumDeseni = Regex("""-(\d+)-sezon-(\d+)-bolum""")

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val ayrac    = if ("?" in request.data) "&" else "?"
        val adres    = if (page > 1) "${request.data}${ayrac}pg=$page" else request.data
        val document = EngelAsici.http.get(adres, referer = "$mainUrl/").document

        // Sıradaki sayfanın bağlantısı yoksa liste bitmiştir (Trend Diziler tek sayfa)
        val sonraki  = Regex("""[?&]pg=${page + 1}(?!\d)""")
        val devami   = document.select("a[href*='pg=']").any { sonraki.containsMatchIn(it.attr("href")) }
        return newHomePageResponse(request.name, kartlar(document), hasNext = devami)
    }

    /** Asıl listenin kartları. Sayfalardaki "En Popüler 5" ve "Popüler Yapımlar" kutuları her listede aynı, alınmaz. */
    private fun kartlar(document: Document): List<SearchResponse> {
        val bolumler = document.select("ul.list > li > a[href*='-bolum']")
        if (bolumler.isNotEmpty()) {
            // Yeni Bölümler: dizi başına en yeni bölüm; load() bölüm adresinden dizinin sayfasına geçer
            return bolumler.distinctBy { it.selectFirst(".title")?.text() }
                .mapNotNull { it.karta(ek = it.selectFirst(".episode")?.text()) }
        }
        return document.select("ul.premium-listing > li > a, article.tease-premium, ul.is-trend-page > li > a")
            .mapNotNull { it.karta() }
            .distinctBy { it.url }
    }

    private fun Element.karta(ek: String? = null): SearchResponse? {
        val link = fixUrlNull(attr("href").ifBlank { selectFirst("a[href]")?.attr("href") }) ?: return null
        val ad   = selectFirst(".title")?.text()?.trim()?.ifBlank { null } ?: return null
        return kart(if (ek.isNullOrBlank()) ad else "$ad - $ek", link, selectFirst("img")?.attr("src"))
    }

    private fun kart(ad: String, link: String, afis: String?): SearchResponse =
        if ("/film/" in link) newMovieSearchResponse(ad, link, TvType.Movie) { posterUrl = buyukAfis(afis) }
        else newTvSeriesSearchResponse(ad, link, TvType.TvSeries) { posterUrl = buyukAfis(afis) }

    /** Site afişleri wp.com'dan küçültülmüş ister (?resize=100,140); aynı servisten TV'ye yetecek boyu istenir. */
    private fun buyukAfis(url: String?): String? = fixUrlNull(url?.ifBlank { null })
        ?.let { if (".wp.com/" in it) it.substringBefore("?") + "?w=400" else it }

    /** Sitenin "Detaylı Arama" penceresinin ucu: arama sayfasının aksine afişle birlikte döner. */
    override suspend fun search(query: String): List<SearchResponse> {
        val yanit = EngelAsici.http.post(
            ajaxAdresi, data = mapOf("action" to "dp_live_search", "q" to query),
            headers = ajaxBasligi, referer = "$mainUrl/",
        ).text
        val veri = runCatching { JSONObject(yanit).getJSONObject("data") }.getOrNull() ?: return emptyList()
        return listOf("series", "films").flatMap { grup ->
            val liste = veri.optJSONArray(grup) ?: JSONArray()
            (0 until liste.length()).mapNotNull { i ->
                val o    = liste.optJSONObject(i) ?: return@mapNotNull null
                val ad   = Jsoup.parse(o.optString("title")).text().ifBlank { return@mapNotNull null }
                val link = o.optString("url").ifBlank { return@mapNotNull null }
                kart(ad, link, o.optString("thumb"))
            }
        }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        var adres    = url
        var document = EngelAsici.http.get(adres, referer = "$mainUrl/").document
        if ("/diziler/" !in adres && "/film/" !in adres) {   // bölüm adresi: dizinin sayfasına geç
            adres    = fixUrlNull(document.selectFirst("a[href~=/diziler/[^/]+/]")?.attr("href")) ?: return null
            document = EngelAsici.http.get(adres, referer = "$mainUrl/").document
        }
        return if ("/film/" in adres) film(adres, document) else dizi(adres, document)
    }

    private suspend fun film(adres: String, document: Document): LoadResponse? {
        val baslik = document.selectFirst("h1")?.text()?.trim()?.ifBlank { null } ?: return null
        val bilgi  = document.selectFirst(".movie-hero__meta")
        return newMovieLoadResponse(baslik, adres, TvType.Movie, adres) {
            posterUrl = buyukAfis(document.selectFirst("img.movie-hero__poster")?.attr("src"))
            plot      = document.selectFirst(".movie-hero__sub + p")?.text()?.trim()
            year      = document.selectFirst(".movie-hero__title a[href*='/yil/']")?.text()?.trim()?.toIntOrNull()
            tags      = bilgi?.select("a[href*='/tur/']")?.map { it.text().trim() }
            duration  = bilgi?.text()?.let { Regex("""(\d+)\s*dk""").find(it)?.groupValues?.get(1)?.toIntOrNull() }
            score     = document.selectFirst(".imdb-pill__score")?.text()?.let { Score.from10(it) }
            addActors(oyuncular(document))
        }
    }

    private suspend fun dizi(adres: String, document: Document): LoadResponse? {
        val baslik = document.selectFirst("h1")?.text()?.trim()?.ifBlank { null } ?: return null

        // Dizi sayfası yalnız açık sekmenin bölümlerini listeler; öteki sezonlar kendi sayfasında
        val oteki    = document.select("a.session-tab[href]:not(.active)").mapNotNull { fixUrlNull(it.attr("href")) }.distinct()
        val bolumler = (bolumler(document) + oteki.amap { sezon ->
            runCatching { bolumler(EngelAsici.http.get(sezon, referer = adres).document) }
                .onFailure { Log.e("DZPOD", "Sezon sayfası alınamadı: $sezon (${it.message})") }.getOrDefault(emptyList())
        }.flatten()).distinctBy { it.data }.sortedWith(compareBy({ it.season }, { it.episode }))

        if (bolumler.isEmpty() && document.select(".no-item").text().contains("üye olun")) {
            throw ErrorLoadingException("Site bu dizinin bölümlerini yalnızca üyelerine gösteriyor.")
        }

        return newTvSeriesLoadResponse(baslik, adres, TvType.TvSeries, bolumler) {
            posterUrl = buyukAfis(document.selectFirst(".serie-mini-detail .poster img")?.attr("src"))
            plot      = document.selectFirst(".serie-details > p")?.text()?.trim()
            year      = document.selectFirst("td a[href*='/yil/']")?.text()?.trim()?.toIntOrNull()
            tags      = document.select(".aside-category a").map { it.text().trim() }
            score     = document.selectFirst(".dp-votes strong")?.text()?.let { Score.from10(it) }
            addActors(oyuncular(document))
            addTrailer(document.selectFirst("#serieTrailerUrl")?.attr("data-trailer-url")?.ifBlank { null })
        }
    }

    private fun bolumler(document: Document): List<Episode> =
        document.select(".episode-card a[href], .episodes-grid-modern a[href]").mapNotNull { a ->
            val link = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            val (sezon, bolum) = bolumDeseni.find(link)?.destructured ?: return@mapNotNull null
            newEpisode(link) {
                this.name    = "$bolum. Bölüm"
                this.season  = sezon.toInt()
                this.episode = bolum.toInt()
            }
        }

    private fun oyuncular(document: Document): List<Actor> =
        document.select(".item-actor").mapNotNull { o ->
            val ad = o.selectFirst(".title")?.text()?.trim()?.ifBlank { null } ?: return@mapNotNull null
            Actor(ad, fixUrlNull(o.selectFirst("img")?.attr("src")))
        }.distinctBy { it.name }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val icerikNo = EngelAsici.http.get(data, referer = "$mainUrl/").document
            .selectFirst("#episode-player-container")?.attr("data-post-id")?.ifBlank { null } ?: return false
        val yanit    = EngelAsici.http.get(
            "$ajaxAdresi?action=get_episode_player&post_id=$icerikNo", headers = ajaxBasligi, referer = data
        ).text
        val cerceve  = runCatching { Jsoup.parse(JSONObject(yanit).getString("data")).selectFirst("iframe")?.attr("src") }
            .getOrNull()?.ifBlank { null }?.let { fixUrl(it) }
        if (cerceve == null) {
            Log.e("DZPOD", "Oynatıcı yok ($data): ${yanit.take(200)}")
            return false
        }
        return oynatici(cerceve, callback)
    }

    /** player.dizipod.com/embed/…: jwplayer ayarı paketli (p,a,c,k,e,d). Altyazı videonun içine gömülü. */
    private suspend fun oynatici(cerceve: String, callback: (ExtractorLink) -> Unit): Boolean {
        // Paketin içinde adresler çift kaçışlı (https:\\/\\/…): eğik çizgiden önceki bütün ters bölüler atılır
        val betik     = getAndUnpack(EngelAsici.http.get(cerceve, referer = "$mainUrl/").text).replace(Regex("""\\+/"""), "/")
        val kaynaklar = Regex(""""file"\s*:\s*"(https?:[^"]+)"(?:\s*,\s*"label"\s*:\s*"([^"]*)")?""").findAll(betik)
            .distinctBy { it.groupValues[1] }.toList()
        if (kaynaklar.isEmpty()) Log.e("DZPOD", "Video adresi çözülemedi: $cerceve")

        // Tarayıcının gönderdiği gibi yalnızca oynatıcının kökü; referersiz istekte sunucu 404 veriyor
        val kok = cerceve.split("/").take(3).joinToString("/") + "/"
        kaynaklar.forEach { k ->
            val (video, etiket) = k.destructured
            callback(
                newExtractorLink(source = name, name = name, url = video, type = if (".m3u8" in video) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO) {
                    this.referer = kok
                    this.quality = getQualityFromName(etiket)
                }
            )
        }
        return kaynaklar.isNotEmpty()
    }
}

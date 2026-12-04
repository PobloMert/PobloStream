// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun

import android.util.Log
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import okhttp3.Interceptor
import okhttp3.Response
import org.jsoup.Jsoup
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class DiziMom : MainAPI() {
    override var mainUrl              = AlanAdi.al("DiziMom", "https://www.dizidad.com")
    override var name                 = "DiziMom"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.TvSeries)

    override var sequentialMainPage = false // kategoriler aynı anda (TarayiciGetir fetch\'leri paralel)
    override var sequentialMainPageDelay       = 50L  // ? 0.05 saniye
    override var sequentialMainPageScrollDelay = 50L  // ? 0.05 saniye

    // ! CloudFlare v2
    private val interceptor      by lazy { TarayiciGetir.Yakalayici() } // Cloudflare: sayfa görünmez tarayıcıyla alınır


    
    override val mainPage = mainPageOf(
        "${mainUrl}/tum-bolumler/page/"        to "Son Bölümler",
        "${mainUrl}/yerli-dizi-izle/page/"     to "Yerli Diziler",
        "${mainUrl}/yabanci-dizi-izle/page/"   to "Yabancı Diziler",
        "${mainUrl}/tv-programlari-izle/page/" to "TV Programları",
        // "${mainUrl}/turkce-dublaj-diziler/page/"      to "Dublajlı Diziler",   // ! "Son Bölümler" Ana sayfa yüklenmesini yavaşlattığı için bunlar devre dışı bırakılmıştır..
        // "${mainUrl}/netflix-dizileri-izle/page/"      to "Netflix Dizileri",
        // "${mainUrl}/kore-dizileri-izle/page/"         to "Kore Dizileri",
        // "${mainUrl}/full-hd-hint-dizileri-izle/page/" to "Hint Dizileri",
    )

    // ! 05.12.2026: site yeni temaya geçti (dd-* sınıfları). Eski seçiciler yedek olarak duruyor.
    private val BOLUM_KARTI = "article.dd-home-episode, div.episode-box"
    private val DIZI_KARTI  = "article.dd-archive-card, div.single-item"

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val document = EngelAsici.http.get("${request.data}${page}/", interceptor = interceptor).document
        val home     = if (request.data.contains("/tum-bolumler/")) {
            bolumKartlari(document.select(BOLUM_KARTI), diziAdiyla = false)
        } else {
            document.select(DIZI_KARTI).mapNotNull { it.diziler() }
        }

        return newHomePageResponse(request.name, home)
    }

    // Bölüm kartı dizinin sayfasını göstermiyor: bölüm sayfasındaki "Dizinin Sayfasına Git" bağlantısı
    // okunur. Kartlar aynı anda açılır (sırayla 25 sayfa çok yavaş).
    private suspend fun bolumKartlari(kartlar: List<Element>, diziAdiyla: Boolean): List<SearchResponse> = coroutineScope {
        kartlar.map { async { runCatching { it.sonBolumler(diziAdiyla) }.getOrNull() } }
            .awaitAll().filterNotNull().distinctBy { it.url }
    }

    private suspend fun Element.sonBolumler(diziAdiyla: Boolean): SearchResponse? {
        val bag       = this.selectFirst("a.dd-home-card-link, div.episode-name a") ?: return null
        val name      = (this.selectFirst("div.dd-home-episode-copy h3")?.text() ?: bag.attr("title").ifBlank { bag.text() })
            .substringBefore(" izle").trim().ifBlank { return null }

        val epHref    = fixUrlNull(bag.attr("href")) ?: return null
        val epDoc     = EngelAsici.http.get(epHref, interceptor = interceptor).document
        val dizi      = epDoc.selectFirst("a#benzerli, div#benzerli a") ?: return null
        val href      = fixUrlNull(dizi.attr("href")) ?: return null

        val title     = if (diziAdiyla) {
            dizi.selectFirst("strong.go")?.text()?.substringBefore(" izle")?.trim()?.ifBlank { null }
                ?: name.replace(Regex("""\s*\d+\.Sezon.*"""), "")
        } else {
            name.replace(".Sezon ", "x").replace(".Bölüm", "")
        }

        val posterUrl = fixUrlNull(this.selectFirst("img")?.tembelGorsel())

        return newTvSeriesSearchResponse(title, href, TvType.TvSeries) { this.posterUrl = posterUrl }
    }

    private fun Element.diziler(): SearchResponse? {
        val bag       = this.selectFirst("h2.dd-archive-name a, div.categorytitle a") ?: return null
        val title     = bag.text().substringBefore(" izle").trim()
        val href      = fixUrlNull(bag.attr("href")) ?: return null
        val posterUrl = fixUrlNull(this.selectFirst("img.dd-archive-poster, div.cat-img img")?.tembelGorsel())

        return newTvSeriesSearchResponse(title, href, TvType.TvSeries) { this.posterUrl = posterUrl }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = EngelAsici.http.get("${mainUrl}/?s=${query}", interceptor = interceptor).document

        // Yeni temada arama bölüm listesi döndürüyor; her bölüm dizisine çevrilir (aynı dizi bir kez).
        val diziler = document.select(DIZI_KARTI).mapNotNull { it.diziler() }
        val bolumler = bolumKartlari(document.select(BOLUM_KARTI), diziAdiyla = true)
        return (diziler + bolumler).distinctBy { it.url }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val document = EngelAsici.http.get(url, interceptor = interceptor).document

        val title       = document.selectFirst("h1.dd-series-title, div.title h1")?.text()?.substringBefore(" izle")?.trim() ?: return null
        val poster      = fixUrlNull(document.selectFirst("div.category_image img")?.tembelGorsel())
        val year        = document.select("div.dd-series-badges span").firstNotNullOfOrNull { Regex("""^\d{4}$""").find(it.text().trim())?.value?.toIntOrNull() }
            ?: document.selectXpath("//div[span[contains(text(), 'Yapım Yılı')]]").text().substringAfter("Yapım Yılı : ").trim().toIntOrNull()
        val description = document.selectFirst("div.category_desc")?.text()?.trim()
        val tags        = document.select("div.genres a").mapNotNull { it.text().trim().ifBlank { null } }.distinct()
        val oyuncular   = document.selectFirst("div.dd-series-cast-list")?.text()
            ?: document.selectXpath("//div[span[contains(text(), 'Oyuncular')]]").text().substringAfter("Oyuncular : ")
        val actors      = oyuncular.split(",").map { it.trim() }.filter { it.isNotBlank() }.map { Actor(it) }

        val episodes    = document.select("div.bolumust").mapNotNull {
            val epName    = it.selectFirst("div.baslik")?.text()?.trim() ?: return@mapNotNull null
            val epHref    = fixUrlNull(it.selectFirst("a")?.attr("href")) ?: return@mapNotNull null
            val epEpisode = Regex("""(\d+)\.Bölüm""").find(epName)?.groupValues?.get(1)?.toIntOrNull()
            val epSeason  = Regex("""(\d+)\.Sezon""").find(epName)?.groupValues?.get(1)?.toIntOrNull() ?: 1

            newEpisode(epHref) {
                this.name    = epName.substringBefore(" izle").replace(title, "").trim()
                this.season  = epSeason
                this.episode = epEpisode
            }
        }

        return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
            this.posterUrl = poster
            this.year      = year
            this.plot      = description
            this.tags      = tags
            addActors(actors)
        }
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        Log.d("DZM", "data » $data")

        val ua = mapOf("User-Agent" to "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36")

        EngelAsici.http.post(
            "${mainUrl}/wp-login.php",
            headers = ua,
            referer = "${mainUrl}/",
            data    = mapOf(
                "log"         to "keyiflerolsun",
                "pwd"         to "12345",
                "rememberme"  to "forever",
                "redirect_to" to mainUrl,
            )
        )

        val document = EngelAsici.http.get(data, headers=ua, interceptor = interceptor).document

        val iframes = mutableListOf<String>()

        // ! 26.11.2026: oynatici iframe'i lazy-load ile geliyor; src="about:blank",
        // ! gercek adres data-src icinde. Tum iframe'lari tara (tek oynatici yetmiyor).
        document.select("div.video iframe").forEach { frame ->
            val kaynak = sequenceOf("data-src", "data-lazy-src", "src")
                .map { frame.attr(it) }
                .firstOrNull { it.isNotBlank() && !it.equals("about:blank", true) && !it.startsWith("data:") }
                ?: return@forEach
            val url = fixUrlNull(kaynak) ?: return@forEach
            if (url !in iframes) iframes.add(url)
        }

        document.select("div.sources a").forEach {
            val subDocument = EngelAsici.http.get(it.attr("href"), headers=ua, interceptor = interceptor).document
            val subIframe   = subDocument.select("div.video iframe").firstNotNullOfOrNull { frame ->
                sequenceOf("data-src", "data-lazy-src", "src")
                    .map { attrName -> frame.attr(attrName) }
                    .firstOrNull { value -> value.isNotBlank() && !value.equals("about:blank", true) && !value.startsWith("data:") }
            } ?: return@forEach

            fixUrlNull(subIframe)?.let { url -> if (url !in iframes) iframes.add(url) }
        }

        for (iframe in iframes) {
            Log.d("DZM", "iframe » $iframe")
            loadExtractor(iframe, "${mainUrl}/", subtitleCallback, callback)
        }

        return true
    }
}

// ! Tembel yuklenen (lazy-load) gorsellerde src base64 placeholder olur; data-src esas kaynaktir.
private fun Element.tembelGorsel(): String? {
    val aday = attr("data-src").ifBlank { attr("data-lazy-src") }.ifBlank { attr("src") }
    return aday.takeIf { it.isNotBlank() && !it.startsWith("data:") && it != "about:blank" }
}

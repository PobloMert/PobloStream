// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.
// ! Yeniden yazıldı: Ahmet — yeni HTML yapısı (film-card-wrapper) + jetfilmizle.app
// ! 05.12.2026: jetfilmizle.eu; oynatıcı /jetplayer ucundan (Dublaj + Altyazılı, 6'şar kaynak),
// !             diziler, yeni kategori adresleri ve sayfalama (/sayfa-N).

package com.keyiflerolsun

import android.util.Log
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

class JetFilmizle : MainAPI() {
    override var mainUrl              = AlanAdi.al("JetFilmizle", "https://jetfilmizle.uk")
    override var name                 = "JetFilmizle"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.Movie, TvType.TvSeries)

    // ! CloudFlare bypass
    private val interceptor      by lazy { TarayiciGetir.Yakalayici() } // Cloudflare: sayfa görünmez tarayıcıyla alınır

    override val mainPage = mainPageOf(
        "${mainUrl}/filmler"                     to "Son Filmler",
        "${mainUrl}/turkce-dublaj"               to "Türkçe Dublaj",
        "${mainUrl}/turkce-altyazili"            to "Türkçe Altyazılı",
        "${mainUrl}/filmler/one-cikan-filmler"   to "Editörün Seçimi",
        "${mainUrl}/yerli-filmler"               to "Yerli Filmler",
        "${mainUrl}/saglayici/netflix"           to "Netflix",
        "${mainUrl}/yabanci-diziler"             to "Yabancı Diziler",
        "${mainUrl}/yerli-diziler"               to "Yerli Diziler",
        "${mainUrl}/tur/aksiyon"                 to "Aksiyon",
        "${mainUrl}/tur/komedi"                  to "Komedi",
        "${mainUrl}/tur/korku"                   to "Korku",
        "${mainUrl}/tur/bilim-kurgu"             to "Bilim Kurgu",
        "${mainUrl}/tur/dram"                    to "Dram",
        "${mainUrl}/tur/animasyon"               to "Animasyon",
        "${mainUrl}/tur/anime"                   to "Anime",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        // Site sayfalamayı "/sayfa-N" ile yapıyor ("/page/N" artık 404)
        val urlpage  = if (page == 1) request.data else "${request.data}/sayfa-$page"
        val document = EngelAsici.http.get(urlpage, interceptor = interceptor).document
        val home     = document.select("div.film-card-wrapper").mapNotNull { it.toSearchResult() }

        return newHomePageResponse(request.name, home, hasNext = home.isNotEmpty())
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val link = selectFirst("a[title]") ?: selectFirst("a") ?: return null
        var title = link.attr("title").takeIf { it.isNotBlank() } ?: link.text().takeIf { it.isNotBlank() } ?: return null
        title = title.replace(Regex("""\s+[İi]zle.*$"""), "").trim()

        val href      = fixUrlNull(link.attr("href")) ?: return null
        val gorsel    = selectFirst(".film-poster img, img.card-img-top") ?: selectFirst("img")
        val posterUrl = gorsel?.let { fixUrlNull(it.attr("data-src").ifBlank { it.attr("src") }) }

        return if (href.contains("/dizi/")) {
            newTvSeriesSearchResponse(title, href, TvType.TvSeries) { this.posterUrl = posterUrl }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) { this.posterUrl = posterUrl }
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = EngelAsici.http.get("${mainUrl}/arama?q=$query", referer = "${mainUrl}/", interceptor = interceptor).document
        return document.select("div.film-card-wrapper").mapNotNull { it.toSearchResult() }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val document = EngelAsici.http.get(url, interceptor = interceptor).document

        val title       = document.selectFirst("h1.film-title, h1")?.text()
            ?.replace(Regex("""\s+[İi]zle.*$"""), "")?.replace(Regex("""\s*\(\d{4}\)\s*$"""), "")?.trim() ?: return null
        val gorsel      = document.selectFirst("img.film-poster, img.card-img-top")
        val poster      = gorsel?.let { fixUrlNull(it.attr("data-src").ifBlank { it.attr("src") }) }
        val description = document.selectFirst("div.film-description")?.text()?.removePrefix("Açıklama")
            ?.substringBefore("Devamını oku")?.trim()
        val bilgi       = document.selectFirst("section.film-detay.film-bilgileri-section")
        val year        = Regex("""\((\d{4})\)""").find(document.selectFirst("h1")?.text() ?: "")?.groupValues?.get(1)?.toIntOrNull()
            ?: Regex("""\b(19|20)\d{2}\b""").find(bilgi?.text() ?: "")?.value?.toIntOrNull()
        // Türler sayfadaki JSON-LD'de ("genre":["Komedi"]); menüdeki tür bağlantıları her sayfada aynı
        val tags        = Regex(""""genre"\s*:\s*\[([^\]]*)]""").find(document.html())?.groupValues?.get(1)
            ?.let { Regex(""""([^"]+)"""").findAll(it).map { m -> m.groupValues[1].trim() }.toList() }.orEmpty().distinct()
        val actors      = document.select("a[href*='/oyuncu/']").mapNotNull { a ->
            a.text().trim().takeIf { it.isNotBlank() }?.let { Actor(it) }
        }.distinctBy { it.name }
        val trailer     = document.selectFirst("iframe#trailerIframe")?.attr("data-src")?.takeIf { it.isNotBlank() }

        val recommendations = document.select("section.benzer-filmler-section div.film-card-wrapper, div.similar-films div.film-card-wrapper")
            .mapNotNull { it.toSearchResult() }

        if (url.contains("/dizi/")) {
            val episodes = diziBolumleri(url, document)
            return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl       = poster
                this.year            = year
                this.plot            = description
                this.tags            = tags
                this.recommendations = recommendations
                addActors(actors)
                trailer?.let { addTrailer(it) }
            }
        }

        return newMovieLoadResponse(title, url, TvType.Movie, url) {
            this.posterUrl       = poster
            this.year            = year
            this.plot            = description
            this.tags            = tags
            this.recommendations = recommendations
            addActors(actors)
            trailer?.let { addTrailer(it) }
        }
    }

    /** Dizi sayfasındaki bölüm düğmeleri: her bölüm, dublaj ve altyazılı için ayrı kaynak sırasıyla gelir.
     *  Bölümün verisi: "sayfaAdresi#dublaj=3;altyazili=3" */
    private fun diziBolumleri(url: String, document: Document): List<Episode> {
        val bolumler = linkedMapOf<Pair<Int, Int>, MutableList<String>>()
        document.select("button.episode-btn[data-source-index]").forEach { b ->
            val sezon = b.attr("data-season").toIntOrNull() ?: 1
            val bolum = b.attr("data-episode").toIntOrNull() ?: return@forEach
            val tip   = b.attr("data-player-type").ifBlank { return@forEach }
            bolumler.getOrPut(sezon to bolum) { mutableListOf() }.add("$tip=${b.attr("data-source-index")}")
        }
        return bolumler.entries.sortedWith(compareBy({ it.key.first }, { it.key.second })).map { (k, kaynaklar) ->
            newEpisode("$url#${kaynaklar.distinct().joinToString(";")}") {
                this.season  = k.first
                this.episode = k.second
                this.name    = "${k.second}. Bölüm"
            }
        }
    }

    override fun getVideoInterceptor(extractorLink: ExtractorLink) = TekrarDene

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        Log.d("JTF", "data » $data")
        val sayfa    = data.substringBefore("#")
        val yanit    = EngelAsici.http.get(sayfa, interceptor = interceptor)
        val document = yanit.document
        val filmId   = document.selectFirst("input[name=film_id]")?.attr("value")?.ifBlank { null }

        // (tip, sıra, düğme adı): filmde kaynak düğmeleri, dizide bölümün kendi sıraları
        val secimler = if (data.contains("#")) {
            data.substringAfter("#").split(";").mapNotNull {
                val tip = it.substringBefore("=", "").ifBlank { return@mapNotNull null }
                Triple(tip, it.substringAfter("="), "")
            }
        } else {
            document.select("button.player-source-btn[data-source-index]:not(.episode-btn)").map {
                Triple(it.attr("data-player-type"), it.attr("data-source-index"), it.text().trim())
            }
        }.distinct()

        var bulundu = false
        if (filmId != null && secimler.isNotEmpty()) {
            val cerezler = yanit.cookies
            val iframeler = coroutineScope {
                secimler.map { (tip, sira, ad) ->
                    async {
                        runCatching {
                            val cevap = EngelAsici.http.post(
                                "${mainUrl}/jetplayer",
                                headers = mapOf("X-Requested-With" to "XMLHttpRequest", "Origin" to mainUrl),
                                referer = sayfa,
                                cookies = cerezler,
                                data    = mapOf("film_id" to filmId, "source_index" to sira, "player_type" to tip),
                            ).text
                            Regex("""<iframe[^>]+src=['"]([^'"]+)['"]""").findAll(cevap).map { m ->
                                Triple(tip, ad, m.groupValues[1])
                            }.toList()
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }

            // Hepsi aynı anda açılır ama listeye sitedeki sırayla girer: uygulama ilk kaynaktan başlıyor, o da dublaj olmalı
            coroutineScope {
                iframeler.distinctBy { it.third }.map { (tip, ad, adres) ->
                    async {
                        val iframe = fixUrlNull(if (adres.startsWith("//")) "https:$adres" else adres) ?: return@async emptyList()
                        val etiket = listOf(if (tip == "dublaj") "Dublaj" else "Altyazılı", ad).filter { it.isNotBlank() }.joinToString(" · ")
                        Log.d("JTF", "$etiket » $iframe")
                        kaynakAc(iframe, etiket, subtitleCallback)
                    }
                }.forEach { kaynak -> kaynak.await().forEach { bulundu = true; callback(it) } }
            }
        }

        // İndirme bağlantıları (Pixeldrain) yedek kaynak olarak
        document.select("a.download-btn[href*='pixeldrain.com']").forEach { link ->
            val href = fixUrlNull(link.attr("href")) ?: return@forEach
            if (loadExtractor(href, "${mainUrl}/", subtitleCallback, callback)) bulundu = true
        }

        return bulundu
    }

    /** iframe'i açar; bağlantı adının başına Dublaj/Altyazılı etiketini ekler. */
    private suspend fun kaynakAc(iframe: String, etiket: String, subtitleCallback: (SubtitleFile) -> Unit): List<ExtractorLink> {
        val gelen = java.util.Collections.synchronizedList(mutableListOf<ExtractorLink>())
        val topla: (ExtractorLink) -> Unit = { gelen.add(it) }
        runCatching {
            when {
                iframe.contains("videopark.") && iframe.contains("/vip/") -> JetOynatici.vip(iframe, mainUrl, etiket, subtitleCallback, topla)
                iframe.contains("videopark.") || iframe.contains("playerx.") -> JetOynatici.kaynaklar(iframe, mainUrl, etiket, subtitleCallback, topla)
                else -> ortakCoz(iframe, "${mainUrl}/", subtitleCallback, topla)
            }
        }.onFailure { Log.w("JTF", "$etiket açılmadı: ${it.message}") }
        return gelen.toList().map { it.etiketle(etiket) }
    }
}

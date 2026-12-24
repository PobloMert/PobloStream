// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

class TurkAnime : MainAPI() {
    override var mainUrl              = AlanAdi.al("TurkAnime", "https://turkanime.to")
    override var name                 = "TurkAnime"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.Anime)

    // Türler sitenin menüsünden; içi boş olanlar (Şeytanlar, Shoujo Ai, Yaoi) alınmadı
    override val mainPage = mainPageOf(
        "${mainUrl}/ajax/sezonlukanime"              to "Bu Sezon",
        "${mainUrl}/ajax/yenieklenenseriler"         to "Yeni Eklenen Animeler",
        "${mainUrl}/anime-turu/aksiyon/"             to "Aksiyon",
        "${mainUrl}/anime-turu/macera/"              to "Macera",
        "${mainUrl}/anime-turu/fantastik/"           to "Fantastik",
        "${mainUrl}/anime-turu/komedi/"              to "Komedi",
        "${mainUrl}/anime-turu/dram/"                to "Dram",
        "${mainUrl}/anime-turu/romantizm/"           to "Romantizm",
        "${mainUrl}/anime-turu/bilim-kurgu/"         to "Bilim Kurgu",
        "${mainUrl}/anime-turu/isekai/"              to "Isekai",
        "${mainUrl}/anime-turu/shounen/"             to "Shounen",
        "${mainUrl}/anime-turu/seinen/"              to "Seinen",
        "${mainUrl}/anime-turu/gizem/"               to "Gizem",
        "${mainUrl}/anime-turu/gerilim/"             to "Gerilim",
        "${mainUrl}/anime-turu/korku/"               to "Korku",
        "${mainUrl}/anime-turu/psikolojik/"          to "Psikolojik",
        "${mainUrl}/anime-turu/dogaustu-gucler/"     to "Doğaüstü Güçler",
        "${mainUrl}/anime-turu/super-gucler/"        to "Süper Güçler",
        "${mainUrl}/anime-turu/dovus-sanatlari/"     to "Dövüş Sanatları",
        "${mainUrl}/anime-turu/okul/"                to "Okul",
        "${mainUrl}/anime-turu/yasamdan-kesitler/"   to "Yaşamdan Kesitler",
        "${mainUrl}/anime-turu/spor/"                to "Spor",
        "${mainUrl}/anime-turu/muzik/"               to "Müzik",
        "${mainUrl}/anime-turu/oyun/"                to "Oyun",
        "${mainUrl}/anime-turu/buyu/"                to "Büyü",
        "${mainUrl}/anime-turu/mitoloji/"            to "Mitoloji",
        "${mainUrl}/anime-turu/vampir/"              to "Vampir",
        "${mainUrl}/anime-turu/tarihi/"              to "Tarihi",
        "${mainUrl}/anime-turu/samuray/"             to "Samuray",
        "${mainUrl}/anime-turu/askeri/"              to "Askeri",
        "${mainUrl}/anime-turu/uzay/"                to "Uzay",
        "${mainUrl}/anime-turu/mecha/"               to "Mecha",
        "${mainUrl}/anime-turu/polisiye/"            to "Polisiye",
        "${mainUrl}/anime-turu/organize-suc/"        to "Organize Suç",
        "${mainUrl}/anime-turu/hayatta-kalma/"       to "Hayatta Kalma",
        "${mainUrl}/anime-turu/zaman-yolculugu/"     to "Zaman Yolculuğu",
        "${mainUrl}/anime-turu/reenkarnasyon/"       to "Reenkarnasyon",
        "${mainUrl}/anime-turu/shoujo/"              to "Shoujo",
        "${mainUrl}/anime-turu/josei/"               to "Josei",
        "${mainUrl}/anime-turu/ask-ucgeni/"          to "Aşk Üçgeni",
        "${mainUrl}/anime-turu/harem/"               to "Harem",
        "${mainUrl}/anime-turu/ecchi/"               to "Ecchi",
        "${mainUrl}/anime-turu/parodi/"              to "Parodi",
        "${mainUrl}/anime-turu/gurme/"               to "Gurme",
        "${mainUrl}/anime-turu/idol/"                to "İdol",
        "${mainUrl}/anime-turu/cocuklar/"            to "Çocuklar",
        "${mainUrl}/anime-turu/arabalar/"            to "Arabalar",
        "${mainUrl}/anime-turu/avangart/"            to "Avangart",
        "${mainUrl}/anime-turu/boys-love/"           to "Boys Love",
        "${mainUrl}/anime-turu/yuri/"                to "Yuri",
        "${mainUrl}/harf/A/"                         to "A ile Başlayanlar",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse? {
        // Sitenin kendi sekmeleri (/ajax/…) tek sayfadır: ?page=2 aynı listeyi tekrar verir
        val tekSayfa = "/ajax/" in request.data
        val url      = if (page > 1) "${request.data}?page=$page" else request.data
        val document = EngelAsici.http.get(url).document
        val items    = document.select("article.panel-card").mapNotNull { it.toSearchResult() }

        return newHomePageResponse(request.name, items, hasNext = !tekSayfa && items.isNotEmpty())
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val link    = selectFirst("h2.panel-title a") ?: return null
        val href    = fixUrlNull(link.attr("href")) ?: return null
        val title   = link.text().trim().ifBlank { return null }
        val poster  = fixUrlNull(selectFirst("img.kart-afis-gorsel")?.attr("src"))
            ?: fixUrlNull(selectFirst("img")?.attr("src"))

        return newAnimeSearchResponse(title, href, TvType.Anime) { this.posterUrl = poster }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = EngelAsici.http.get("${mainUrl}/ara?q=${URLEncoder.encode(query, "UTF-8")}").document
        return document.select("article.panel-card").mapNotNull { it.toSearchResult() }
    }

    override suspend fun load(url: String): LoadResponse? {
        val document = EngelAsici.http.get(url).document

        val title    = document.selectFirst("h1.panel-title")?.text()?.trim() ?: return null
        val poster   = fixUrlNull(document.selectFirst("img.anime-detay-afis-gorsel")?.attr("src"))
        val plot     = document.selectFirst("meta[name=description]")?.attr("content")
            ?.replace("&#039;", "'")
            ?.replace("&quot;", "\"")
            ?.replace("&amp;", "&")
            ?.trim()
        val tags     = document.select("a.anime-etiket").map { it.text().trim() }.filter { it.isNotBlank() }
        val year     = document.select("table.anime-bilgi tr")
            .firstOrNull { it.selectFirst("td b")?.text()?.contains("Başlama Tarihi") == true }
            ?.select("td")?.lastOrNull()?.text()?.take(4)?.toIntOrNull()

        val animeId  = Regex("""animeId=(\d+)""").find(document.html())?.groupValues?.get(1)
        val episodes = if (animeId != null) {
            val episodeDoc = EngelAsici.http.get(
                "${mainUrl}/ajax/bolumler&animeId=$animeId",
                headers = mapOf("X-Requested-With" to "XMLHttpRequest"),
                referer = url
            ).document

            episodeDoc.select("a.menum-satir").mapNotNull { element ->
                val href = fixUrlNull(element.attr("href")) ?: return@mapNotNull null
                val name = element.attr("title").ifBlank { element.text() }.trim()
                if (name.isBlank()) return@mapNotNull null

                newEpisode(href) {
                    this.name    = name
                    this.episode = Regex("""(\d+)""").find(name)?.groupValues?.get(1)?.toIntOrNull()
                }
            }
        } else emptyList()

        return newAnimeLoadResponse(title, url, TvType.Anime) {
            this.posterUrl = poster
            this.plot      = plot
            this.tags      = tags
            this.year      = year
            addEpisodes(DubStatus.Subbed, episodes)
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val document = EngelAsici.http.get(data).document
        val sources  = document.select("[data-source]")
            .mapNotNull { it.attr("data-source").takeIf { source -> source.isNotBlank() } }
            .distinct()

        // Bilinen animelerde bölüm başına 10-80 kaynak var; tek tek açınca bölüm dakikalarca yükleniyordu (24.12.2026).
        // Sunucular aynı anda, her birinin kaynakları ikişer ikişer açılır; cevap vermeyen sunucunun (bugün Sibnet)
        // geri kalan kaynakları beklenmez.
        val sayfaSirasi  = Semaphore(6)
        val sunucuSirasi = ConcurrentHashMap<String, Semaphore>()
        val cevapsiz     = Collections.synchronizedSet(mutableSetOf<String>())
        coroutineScope {
            for (source in sources) launch {
                runCatching {
                    val embed  = sayfaSirasi.withPermit { EngelAsici.http.get(source, referer = data).document }
                    // src'si olmayan çerçeve: sitenin "Bu kaynak çalışmıyor" diye işaretlediği video
                    val iframe = fixUrlNull(embed.selectFirst("iframe")?.attr("src")) ?: return@runCatching
                    val sunucu = iframe.substringAfter("//").substringBefore("/")

                    sunucuSirasi.getOrPut(sunucu) { Semaphore(2) }.withPermit {
                        if (sunucu in cevapsiz) return@withPermit
                        val basla = System.currentTimeMillis()
                        var geldi = false
                        ortakCoz(iframe, "$mainUrl/", subtitleCallback) { geldi = true; callback(it) }
                        if (!geldi && System.currentTimeMillis() - basla > 8_000) cevapsiz += sunucu
                    }
                }
            }
        }

        return true
    }
}

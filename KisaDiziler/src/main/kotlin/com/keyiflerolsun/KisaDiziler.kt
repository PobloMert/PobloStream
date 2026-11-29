package com.keyiflerolsun

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Kısa diziler (dikey mini diziler) için üç ücretsiz site tek eklentide:
 *  - Shortizle (Laravel + Inertia): sayfa verisi <script data-page="app"> içindeki JSON'dan okunur.
 *    Bölüm sayfası her oynatıcı için imzalı bir "resolve_url" verir; aynı oturum çerezleriyle
 *    istenince m3u8 adresi döner.
 *  - Mini Dizi İzle (WordPress): bölüm sayfasındaki oynatıcı kutusu bölüm no + jeton taşır;
 *    sitenin kendi oynatma API'si (wp-json/minidizizle/v1/playback) bunlarla m3u8 verir.
 *  - DramaDizim: düz HTML katalog; bölümün yayın adresini sitenin kendi /api/proxy/{dizi}/{bölüm}
 *    servisi verir (m3u8 ya da mp4).
 * Hepsinde yalnızca herkese açık, ücretsiz bölümler listelenir.
 */
class KisaDiziler : MainAPI() {
    companion object {
        const val SHORTIZLE = "KisaDiziler"
        const val MINIDIZI = "KisaDizilerMinidizi"
        const val DRAMADIZIM = "KisaDizilerDramadizim"
    }

    override var mainUrl              = AlanAdi.al(SHORTIZLE, "https://shortizle.com")
    private val miniUrl               = AlanAdi.al(MINIDIZI, "https://minidiziizle.com")
    private val ddUrl                 = AlanAdi.al(DRAMADIZIM, "https://dramadizim.org")
    override var name                 = "Kısa Diziler"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.TvSeries, TvType.AsianDrama)

    private val http get() = EngelAsici.http
    private val siIcin = "Shortizle"
    private val mdIcin = "Mini Dizi"
    private val ddIcin = "DramaDizim"

    override val mainPage = mainPageOf(
        "x:dublaj"              to "Türkçe Dublaj",
        "s:yeni"                to "$siIcin · Yeni Eklenenler",
        "m:kat:ask"             to "$mdIcin · Aşk",
        "d:kat:dramabox"        to "$ddIcin · DramaBox",
        "s:kat:intikam"         to "$siIcin · İntikam",
        "m:kat:milyarder"       to "$mdIcin · Milyarder",
        "d:kat:reelshort"       to "$ddIcin · ReelShort",
        "s:kat:gizli-kimlik"    to "$siIcin · Gizli Kimlik",
        "m:kat:intikam"         to "$mdIcin · İntikam",
        "d:kat:netshort"        to "$ddIcin · NetShort",
        "s:kat:ask"             to "$siIcin · Aşk",
        "m:kat:mafya"           to "$mdIcin · Mafya",
        "d:kat:goodshort"       to "$ddIcin · GoodShort",
        "s:kat:aile"            to "$siIcin · Aile",
        "m:kat:k-drama"         to "$mdIcin · K-Drama",
        "d:kat:dramawave"       to "$ddIcin · DramaWave",
        "s:kat:fantastik"       to "$siIcin · Fantastik",
        "m:kat:gizli-kimlik"    to "$mdIcin · Gizli Kimlik",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val (site, tur, slug) = (request.data.split(":") + listOf("", "")).let { Triple(it[0], it[1], it[2]) }
        val (liste, sonraki) = when (site) {
            "x" -> dublajRafi(page)
            "s" -> if (tur == "yeni") {
                if (page > 1) return newHomePageResponse(request.name, emptyList(), false)
                val p = inertia("$mainUrl/")
                siKartlari(p.optJSONArray("newest") ?: p.optJSONObject("newest")?.optJSONArray("data")) to false
            } else {
                val t = inertia("$mainUrl/kategori/$slug?page=$page").optJSONObject("titles")
                siKartlari(t?.optJSONArray("data")) to t.sonrakiVar()
            }
            "d" -> {
                val url = if (page > 1) "$ddUrl/kategori/$slug/sayfa/$page" else "$ddUrl/kategori/$slug"
                val doc = http.get(url).document
                ddKartlari(doc) to (doc.selectFirst("a[href$='/kategori/$slug/sayfa/${page + 1}']") != null)
            }
            else -> {
                val url = if (page > 1) "$miniUrl/kategori/$slug/page/$page/" else "$miniUrl/kategori/$slug/"
                val doc = http.get(url).document
                mdKartlari(doc) to (doc.selectFirst("a[href*='/kategori/$slug/page/${page + 1}/']") != null)
            }
        }
        return newHomePageResponse(request.name, liste, sonraki)
    }

    /**
     * Üç sitenin Türkçe dublajlı dizileri tek rafta:
     * Shortizle'de "dublaj" araması yalnız dublajlıları verir (has_dublaj ile ayrıca süzülür),
     * Mini Dizi'nin /dublajli-mini-diziler/ sayfası, DramaDizim'de "dublajlı" araması (tek sayfa).
     */
    private suspend fun dublajRafi(page: Int): Pair<List<SearchResponse>, Boolean> = coroutineScope {
        val si = async {
            runCatching {
                val t = inertia("$mainUrl/search?q=dublaj&page=$page").optJSONObject("titles")
                siKartlari(t?.optJSONArray("data"), yalnizDublaj = true) to t.sonrakiVar()
            }.getOrDefault(emptyList<SearchResponse>() to false)
        }
        val md = async {
            runCatching {
                val doc = http.get(if (page > 1) "$miniUrl/dublajli-mini-diziler/page/$page/" else "$miniUrl/dublajli-mini-diziler/").document
                mdKartlari(doc) to (doc.selectFirst("a[href*='/dublajli-mini-diziler/page/${page + 1}/']") != null)
            }.getOrDefault(emptyList<SearchResponse>() to false)
        }
        val dd = async {
            if (page > 1) emptyList() else runCatching {
                ddKartlari(http.get("$ddUrl/arama?q=dublajl%C4%B1").document).filter { it.name.contains("dublaj", true) }
            }.getOrDefault(emptyList())
        }
        val (s, sSon) = si.await(); val (m, mSon) = md.await()
        karistir(s, m, dd.await()) to (sSon || mSon)
    }

    override suspend fun search(query: String): List<SearchResponse> = coroutineScope {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val si = async { runCatching { siAra(q) }.getOrDefault(emptyList()) }
        val md = async { runCatching { mdAra(q) }.getOrDefault(emptyList()) }
        val dd = async { runCatching { ddAra(q) }.getOrDefault(emptyList()) }
        karistir(si.await(), md.await(), dd.await())
    }

    private suspend fun siAra(q: String) = siKartlari(inertia("$mainUrl/search?q=$q").optJSONObject("titles")?.optJSONArray("data"))

    private suspend fun mdAra(q: String): List<SearchResponse> =
        JSONObject(http.get("$miniUrl/wp-json/minidizizle/v1/arama?q=$q").text).optJSONArray("sonuclar").nesneler().mapNotNull { o ->
            val link = o.optString("link").takeIf { "/icerik/" in it } ?: return@mapNotNull null
            newTvSeriesSearchResponse(o.optString("baslik"), link, TvType.AsianDrama) {
                posterUrl = o.optString("afis").takeIf { it.startsWith("http") }
            }
        }

    private suspend fun ddAra(q: String) = ddKartlari(http.get("$ddUrl/arama?q=$q").document)

    /**
     * Sitelerin listelerini sırayla karıştırır; aynı dizi birden çok sitede varsa yalnız ilki kalır
     * (detay sayfası diğer sitelerdeki kopyalarını zaten kaynak olarak ekler, bkz. [load]).
     */
    private fun karistir(vararg listeler: List<SearchResponse>): List<SearchResponse> {
        val gorulen = HashSet<String>()
        return (0 until (listeler.maxOfOrNull { it.size } ?: 0))
            .flatMap { i -> listeler.mapNotNull { it.getOrNull(i) } }
            .filter { gorulen.add(anahtar(it.name)) }
    }

    /**
     * Dizi ayrıntısı. Aynı dizi diğer iki sitede de varsa (adı aynıysa) onların bölümleri de eklenir:
     * her bölümde birden çok site kaynak olarak görünür, biri çalışmazsa öbürü oynatılır.
     * Bölümün verisi sitelerin bölüm adreslerinin "|" ile birleşimidir.
     */
    override suspend fun load(url: String): LoadResponse? {
        val ana = tekYukle(url) as? TvSeriesLoadResponse ?: return null
        val esler = runCatching { esleriniBul(ana, url) }.getOrDefault(emptyList())
        if (esler.isEmpty()) return ana
        val kaynaklar = (listOf(ana) + esler)
        val numaralar = kaynaklar.flatMap { k -> k.episodes.mapNotNull { it.episode } }.toSortedSet()
        val bolumler = numaralar.map { no ->
            val adresler = kaynaklar.mapNotNull { k -> k.episodes.firstOrNull { it.episode == no }?.data }
            newEpisode(adresler.joinToString("|")) {
                this.name = ana.episodes.firstOrNull { it.episode == no }?.name ?: "Bölüm $no"
                this.episode = no
                this.season = 1
            }
        }
        val siteler = kaynaklar.map { siteAdi(it.url) }.distinct()
        return newTvSeriesLoadResponse(ana.name, ana.url, TvType.AsianDrama, bolumler) {
            posterUrl = ana.posterUrl
            // DramaDizim'in açıklaması çoğu dizide genel bir tanıtım cümlesi: önce diğer sitelerin konusu
            plot = kaynaklar.sortedBy { if (it.url.contains(host(ddUrl))) 1 else 0 }
                .firstNotNullOfOrNull { it.plot?.takeIf { p -> p.isNotBlank() } }?.let { "$it\n\nKaynaklar: ${siteler.joinToString(", ")}" }
            year = ana.year
            tags = (kaynaklar.flatMap { it.tags.orEmpty() }).distinct()
        }
    }

    private suspend fun tekYukle(url: String): LoadResponse? = when {
        url.contains(host(ddUrl))   -> ddYukle(url)
        url.contains(host(miniUrl)) -> mdYukle(url)
        else                        -> siYukle(url)
    }

    /** Diğer sitelerde aynı adlı diziyi arar (her site en çok ~10 sn; gecikirse atlanır). */
    private suspend fun esleriniBul(ana: TvSeriesLoadResponse, url: String): List<TvSeriesLoadResponse> = coroutineScope {
        val hedef = anahtar(ana.name)
        if (hedef.length < 3) return@coroutineScope emptyList()
        val q = java.net.URLEncoder.encode(ana.name.replace(Regex("""(?i)\(?dublajl[ıi]\)?"""), "").trim(), "UTF-8")
        val arayicilar = listOf<Pair<String, suspend () -> List<SearchResponse>>>(
            host(mainUrl) to { siAra(q) }, host(miniUrl) to { mdAra(q) }, host(ddUrl) to { ddAra(q) },
        ).filter { !url.contains(it.first) }
        arayicilar.map { (_, ara) ->
            async {
                withTimeoutOrNull(10_000) {
                    runCatching {
                        val bulunan = ara().firstOrNull { anahtar(it.name) == hedef } ?: return@runCatching null
                        tekYukle(bulunan.url) as? TvSeriesLoadResponse
                    }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull().filter { e ->
            // Aynı adlı ama farklı dizi olmasın: bölüm sayıları birbirine yakın olmalı (sitelerden biri geride olabilir)
            val (az, cok) = listOf(e.episodes.size, ana.episodes.size).sorted()
            az > 0 && cok <= az * 2
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        var bulundu = false
        for (adres in data.split("|").filter { it.isNotBlank() }) {
            bulundu = runCatching {
                when {
                    adres.contains(host(ddUrl))   -> ddLinkler(adres, subtitleCallback, callback)
                    adres.contains(host(miniUrl)) -> mdLinkler(adres, subtitleCallback, callback)
                    else                          -> siLinkler(adres, subtitleCallback, callback)
                }
            }.getOrDefault(false) || bulundu
        }
        return bulundu
    }

    /** Dizi adlarını karşılaştırmak için: küçük harf, "(Dublajlı)" ve noktalama atılır. */
    // Aksanlar da atılır (ş→s, ü→u, "i̇"→i): siteler Türkçe harfleri farklı yazabiliyor
    private fun anahtar(ad: String): String = ad.lowercase(java.util.Locale.forLanguageTag("tr"))
        .replace("ı", "i")
        .let { java.text.Normalizer.normalize(it, java.text.Normalizer.Form.NFD) }
        .replace(Regex("""\p{Mn}+"""), "")
        .replace(Regex("""\(?dublajli\)?"""), " ")
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()

    private fun siteAdi(url: String) = when {
        url.contains(host(ddUrl))   -> ddIcin
        url.contains(host(miniUrl)) -> mdIcin
        else                        -> siIcin
    }

    private fun JSONObject?.sonrakiVar() =
        this?.optString("next_page_url").orEmpty().let { it.isNotEmpty() && it != "null" }

    // ─────────────────────────── Shortizle ───────────────────────────

    /** Inertia sayfasının "props" nesnesi (normal GET; X-Inertia başlığı gönderilmez, sürüm uyuşmazlığı olmaz). */
    private suspend fun inertia(url: String, cerez: MutableMap<String, String>? = null): JSONObject {
        val r = http.get(url, cookies = cerez ?: emptyMap())
        cerez?.putAll(r.cookies)
        return sayfaVerisi(r.text)
    }

    private fun sayfaVerisi(html: String): JSONObject {
        val ham = Regex("""<script[^>]*data-page="app"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.get(1) ?: throw ErrorLoadingException("Shortizle sayfa verisi bulunamadı")
        return JSONObject(org.jsoup.parser.Parser.unescapeEntities(ham, false)).optJSONObject("props") ?: JSONObject()
    }

    private fun siAfis(o: JSONObject): String? =
        o.optString("poster").takeIf { it.startsWith("http") }
            ?: Regex("""url\(['"]?(https?://[^'")]+)""").find(o.optString("poster_gradient"))?.groupValues?.get(1)

    private fun siKartlari(dizi: JSONArray?, yalnizDublaj: Boolean = false): List<SearchResponse> = dizi.nesneler().mapNotNull { o ->
        if (o.optBoolean("is_adult") || o.optString("access_tier", "free") != "free") return@mapNotNull null
        if (yalnizDublaj && !o.optBoolean("has_dublaj")) return@mapNotNull null
        val slug = o.optString("slug").ifEmpty { return@mapNotNull null }
        newTvSeriesSearchResponse(o.optString("name"), "$mainUrl/icerik/$slug", TvType.AsianDrama) {
            posterUrl = siAfis(o)
        }
    }

    private suspend fun siYukle(url: String): LoadResponse? {
        val t = inertia(url).optJSONObject("title") ?: return null
        val slug = t.optString("slug")
        val bolumler = t.optJSONArray("seasons").nesneler().flatMap { s ->
            val sezon = s.optInt("number", 1)
            s.optJSONArray("episodes").nesneler().filter { !it.optBoolean("is_upcoming") }.map { e ->
                val no = e.optInt("number")
                newEpisode("$mainUrl/watch/$slug/$sezon/$no") {
                    this.name = e.optString("name").ifBlank { "Bölüm $no" }
                    this.season = sezon
                    this.episode = no
                }
            }
        }
        val diller = listOfNotNull("Altyazılı".takeIf { t.optBoolean("has_altyazi") }, "Dublaj".takeIf { t.optBoolean("has_dublaj") })
        return newTvSeriesLoadResponse(t.optString("name"), url, TvType.AsianDrama, bolumler) {
            posterUrl = siAfis(t)
            plot = t.optString("description").takeIf { it.isNotBlank() && it != "null" }
            year = t.optInt("year").takeIf { it > 1900 }
            tags = t.optJSONArray("genres").nesneler().map { it.optString("name") }.filter { it.isNotBlank() } + diller
        }
    }

    private suspend fun siLinkler(data: String, altyazi: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val cerez = mutableMapOf<String, String>()
        val kaynaklar = inertia(data, cerez).optJSONObject("externalSources") ?: return false
        var bulundu = false
        for (dil in listOf("altyazi", "dublaj")) {
            val etiket = if (dil == "dublaj") "Türkçe Dublaj" else "Türkçe Altyazılı"
            kaynaklar.optJSONArray(dil).nesneler().forEachIndexed { i, k ->
                runCatching {
                    var adres = k.optString("url").takeIf { it.startsWith("http") }
                    var tur = k.optString("type")
                    k.optString("resolve_url").takeIf { it.isNotBlank() && it != "null" }?.let { r ->
                        val c = JSONObject(http.get(tamAdres(mainUrl, r), cookies = cerez, referer = data,
                            headers = mapOf("Accept" to "application/json")).text)
                        adres = c.optString("url").takeIf { it.startsWith("http") } ?: adres
                        tur = c.optString("type", tur)
                    }
                    val u = adres ?: return@runCatching
                    k.optString("subtitle_url").takeIf { it.isNotBlank() && it != "null" }?.let {
                        altyazi(newSubtitleFile("Türkçe", tamAdres(mainUrl, it)))
                    }
                    if (tur == "hls" || tur == "mp4" || u.contains(".m3u8") || u.contains(".mp4")) {
                        callback(newExtractorLink(name, "$siIcin · $etiket" + (if (i > 0) " ${i + 1}" else ""), u,
                            if (tur == "mp4" || u.contains(".mp4")) ExtractorLinkType.VIDEO else ExtractorLinkType.M3U8) {
                            referer = "$mainUrl/"
                            quality = Qualities.Unknown.value
                        })
                    } else loadExtractor(u, "$mainUrl/", altyazi, callback)
                    bulundu = true
                }
            }
        }
        return bulundu
    }

    // ─────────────────────────── Mini Dizi İzle ───────────────────────────

    private fun mdKartlari(doc: Document): List<SearchResponse> = doc.select("article.mdz-kart").mapNotNull { k ->
        val link = k.selectFirst("a.mdz-kart__link[href*='/icerik/']")?.attr("href") ?: return@mapNotNull null
        val baslik = k.selectFirst("[data-baslik]")?.attr("data-baslik")?.takeIf { it.isNotBlank() }
            ?: k.selectFirst("img")?.attr("alt")?.removeSuffix(" afişi") ?: return@mapNotNull null
        newTvSeriesSearchResponse(baslik, link, TvType.AsianDrama) {
            posterUrl = k.selectFirst("[data-afis]")?.attr("data-afis")?.takeIf { it.startsWith("http") }
                ?: k.selectFirst("img")?.attr("src")
        }
    }

    private suspend fun mdYukle(url: String): LoadResponse? {
        val doc = http.get(url).document
        val baslik = doc.selectFirst("h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.substringBefore(" Türkçe") ?: return null
        val bolumler = doc.select("li.mdz-bolum a.mdz-bolum__link[href*='/bolum/']").distinctBy { it.attr("href") }.mapIndexed { i, a ->
            val no = a.selectFirst(".mdz-bolum__no")?.text()?.trim()?.toIntOrNull() ?: (i + 1)
            newEpisode(a.attr("href")) {
                this.name = "Bölüm $no"
                this.episode = no
                this.season = 1
            }
        }.sortedBy { it.episode }
        return newTvSeriesLoadResponse(baslik, url, TvType.AsianDrama, bolumler) {
            posterUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = doc.select("div.mdz-tekil__icerik p").joinToString("\n\n") { it.text() }.ifBlank {
                doc.selectFirst("meta[name=description]")?.attr("content")
            }
            tags = doc.select("a[href*='/kategori/'][rel~=tag], .mdz-tekil__turler a").map { it.text().trim() }
                .filter { it.isNotBlank() }.distinct()
        }
    }

    private suspend fun mdLinkler(data: String, altyazi: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val kutu = http.get(data).document.selectFirst("div.mdz-oynatici[data-bolum][data-jeton]") ?: return false
        val bolum = kutu.attr("data-bolum")
        val jeton = java.net.URLEncoder.encode(kutu.attr("data-jeton"), "UTF-8")
        val yol = if (kutu.attr("data-havuz") == "1") "pool-playback" else "playback"
        suspend fun iste(dil: String?) = JSONObject(http.get(
            "$miniUrl/wp-json/minidizizle/v1/$yol/$bolum?token=$jeton" + (dil?.let { "&dil=$it" } ?: ""),
            referer = data, headers = mapOf("Accept" to "application/json")).text)

        val ilk = iste(null)
        val diller = ilk.optJSONArray("diller")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
        val yanitlar = listOf(ilk) + diller.filter { it != ilk.optString("dil") }.mapNotNull { d -> runCatching { iste(d) }.getOrNull() }
        var bulundu = false
        for (y in yanitlar) {
            val u = y.optString("video_url").takeIf { it.startsWith("http") } ?: continue
            val etiket = if (y.optString("dil") == "dublaj") "Türkçe Dublaj" else "Türkçe Altyazılı"
            y.optJSONArray("subtitles").nesneler().forEach { s ->
                val su = s.optString("url").ifBlank { s.optString("src") }.takeIf { it.startsWith("http") } ?: return@forEach
                altyazi(newSubtitleFile(s.optString("label").ifBlank { "Türkçe" }, su))
            }
            when (y.optString("tur")) {
                "hls" -> callback(newExtractorLink(name, "$mdIcin · $etiket", u, ExtractorLinkType.M3U8) {
                    referer = "$miniUrl/"; quality = Qualities.Unknown.value
                })
                "mp4" -> callback(newExtractorLink(name, "$mdIcin · $etiket", u, ExtractorLinkType.VIDEO) {
                    referer = "$miniUrl/"; quality = Qualities.Unknown.value
                })
                else -> loadExtractor(u, "$miniUrl/", altyazi, callback)
            }
            bulundu = true
        }
        return bulundu
    }

    // ─────────────────────────── DramaDizim ───────────────────────────

    private fun ddKartlari(doc: Document): List<SearchResponse> = doc.select("li.card a.card-link[href*='/dizi/']").mapNotNull { a ->
        val link = a.attr("href").takeIf { Regex("""/dizi/[^/]+/?$""").containsMatchIn(it) } ?: return@mapNotNull null
        val baslik = a.selectFirst(".card-title")?.text()?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        newTvSeriesSearchResponse(baslik, tamAdres(ddUrl, link), TvType.AsianDrama) {
            posterUrl = a.selectFirst("img")?.attr("src")?.let { tamAdres(ddUrl, it) }
        }
    }.distinctBy { it.url }

    private suspend fun ddYukle(url: String): LoadResponse? {
        // Bölüm adresi gelirse dizi sayfasına dön
        val diziUrl = url.replace(Regex("""/bolum-\d+/?$"""), "")
        val doc = http.get(diziUrl).document
        val baslik = doc.selectFirst("h1")?.text()?.removeSuffix(" İzle")?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val bolumler = doc.select("a.ep[href*='/bolum-']").distinctBy { it.attr("href") }.mapNotNull { a ->
            val no = a.attr("data-episode").toIntOrNull()
                ?: Regex("""/bolum-(\d+)""").find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull() ?: return@mapNotNull null
            newEpisode(tamAdres(ddUrl, a.attr("href"))) {
                this.name = "Bölüm $no"
                this.episode = no
                this.season = 1
            }
        }.sortedBy { it.episode }
        val aciklama = doc.selectFirst("meta[property=og:description]")?.attr("content")
            ?.replace(Regex("""^.*? izle:\s*"""), "")?.replace(Regex("""\s*HD Türkçe.*$"""), "")
        return newTvSeriesLoadResponse(baslik, diziUrl, TvType.AsianDrama, bolumler) {
            posterUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = aciklama?.takeIf { it.isNotBlank() }
            tags = listOf(if (baslik.contains("Dublaj", true)) "Dublaj" else "Altyazılı")
        }
    }

    private suspend fun ddLinkler(data: String, altyazi: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val m = Regex("""/dizi/([^/]+)/bolum-(\d+)""").find(data) ?: return false
        val (slug, no) = m.destructured
        val j = JSONObject(http.get("$ddUrl/api/proxy/$slug/$no", referer = data,
            headers = mapOf("Accept" to "application/json")).text)
        val u = j.optString("src").takeIf { j.optBoolean("ok") && it.isNotBlank() }?.let { tamAdres(ddUrl, it) } ?: return false
        j.optJSONArray("subs").nesneler().forEach { s ->
            val su = s.optString("src").ifBlank { s.optString("url") }.takeIf { it.isNotBlank() } ?: return@forEach
            altyazi(newSubtitleFile(s.optString("label").ifBlank { "Türkçe" }, tamAdres(ddUrl, su)))
        }
        val etiket = if (slug.startsWith("dublajli")) "Türkçe Dublaj" else "Türkçe"
        callback(newExtractorLink(name, "$ddIcin · $etiket", u,
            if (j.optString("type") == "mp4") ExtractorLinkType.VIDEO else ExtractorLinkType.M3U8) {
            referer = "$ddUrl/"; quality = Qualities.Unknown.value
        })
        return true
    }

    // ─────────────────────────── Yardımcılar ───────────────────────────

    private fun host(adres: String) = adres.substringAfter("://").substringBefore('/').removePrefix("www.")

    private fun tamAdres(kok: String, yol: String) = if (yol.startsWith("http")) yol else kok.trimEnd('/') + "/" + yol.trimStart('/')

    private fun JSONArray?.nesneler(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}

package com.keyiflerolsun

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document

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
        val (liste, sonraki) = if (site == "s") {
            if (tur == "yeni") {
                if (page > 1) return newHomePageResponse(request.name, emptyList(), false)
                val p = inertia("$mainUrl/")
                siKartlari(p.optJSONArray("newest") ?: p.optJSONObject("newest")?.optJSONArray("data")) to false
            } else {
                val t = inertia("$mainUrl/kategori/$slug?page=$page").optJSONObject("titles")
                siKartlari(t?.optJSONArray("data")) to (t?.optString("next_page_url").orEmpty().let { it.isNotEmpty() && it != "null" })
            }
        } else if (site == "d") {
            val url = if (page > 1) "$ddUrl/kategori/$slug/sayfa/$page" else "$ddUrl/kategori/$slug"
            val doc = http.get(url).document
            ddKartlari(doc) to (doc.selectFirst("a[href$='/kategori/$slug/sayfa/${page + 1}']") != null)
        } else {
            val url = if (page > 1) "$miniUrl/kategori/$slug/page/$page/" else "$miniUrl/kategori/$slug/"
            val doc = http.get(url).document
            mdKartlari(doc) to doc.selectFirst("a[href*='/kategori/$slug/page/${page + 1}/']").let { it != null }
        }
        return newHomePageResponse(request.name, liste, sonraki)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val q = java.net.URLEncoder.encode(query, "UTF-8")
        val si = runCatching {
            siKartlari(inertia("$mainUrl/search?q=$q").optJSONObject("titles")?.optJSONArray("data"))
        }.getOrDefault(emptyList())
        val md = runCatching {
            val j = JSONObject(http.get("$miniUrl/wp-json/minidizizle/v1/arama?q=$q").text)
            j.optJSONArray("sonuclar").nesneler().mapNotNull { o ->
                val link = o.optString("link").takeIf { "/icerik/" in it } ?: return@mapNotNull null
                newTvSeriesSearchResponse(o.optString("baslik"), link, TvType.AsianDrama) {
                    posterUrl = o.optString("afis").takeIf { it.startsWith("http") }
                }
            }
        }.getOrDefault(emptyList())
        val dd = runCatching { ddKartlari(http.get("$ddUrl/arama?q=$q").document) }.getOrDefault(emptyList())
        // Sonuçlar sitelerden sırayla karışık gelsin
        return (0 until maxOf(si.size, md.size, dd.size)).flatMap { listOfNotNull(si.getOrNull(it), md.getOrNull(it), dd.getOrNull(it)) }
    }

    override suspend fun load(url: String): LoadResponse? = when {
        url.contains(host(ddUrl))   -> ddYukle(url)
        url.contains(host(miniUrl)) -> mdYukle(url)
        else                        -> siYukle(url)
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean = when {
        data.contains(host(ddUrl))   -> ddLinkler(data, subtitleCallback, callback)
        data.contains(host(miniUrl)) -> mdLinkler(data, subtitleCallback, callback)
        else                         -> siLinkler(data, subtitleCallback, callback)
    }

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

    private fun siKartlari(dizi: JSONArray?): List<SearchResponse> = dizi.nesneler().mapNotNull { o ->
        if (o.optBoolean("is_adult") || o.optString("access_tier", "free") != "free") return@mapNotNull null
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

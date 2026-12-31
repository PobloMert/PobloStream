// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.
// 21 Ara 2026: eski adres (dizipal1.rest) videoları yalnız ücretli üyeliğe açtığı için
// eklenti dizipal2334.com yapısına göre yeniden yazıldı. Oynatıcı DiziPal Orijinal'inkiyle aynı (dplayer82).

package com.keyiflerolsun

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class DiziPal : MainAPI() {
    override var mainUrl              = AlanAdi.al("DiziPal", "https://dizipal2335.com")
    override var name                 = "DiziPal"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = true
    override val supportedTypes       = setOf(TvType.TvSeries, TvType.Movie, TvType.Anime)

    override val mainPage = mainPageOf(
        "${mainUrl}/yeni-eklenen-bolumler"         to "Yeni Bölümler",
        "${mainUrl}/diziler"                       to "Yeni Diziler",
        "${mainUrl}/filmler"                       to "Yeni Filmler",
        "${mainUrl}/trendler"                      to "Trendler",
        "${mainUrl}/filmler/kategori/aksiyon"     to "Aksiyon Filmleri",
        "${mainUrl}/filmler/kategori/komedi"      to "Komedi Filmleri",
        "${mainUrl}/filmler/kategori/dram"        to "Dram Filmleri",
        "${mainUrl}/filmler/kategori/korku"       to "Korku Filmleri",
        "${mainUrl}/filmler/kategori/bilim-kurgu" to "Bilim Kurgu Filmleri",
        "${mainUrl}/filmler/kategori/animasyon"   to "Animasyon Filmleri",
        "${mainUrl}/anime"                        to "Anime",
    )

    private val interceptor by lazy { TarayiciGetir.Yakalayici() }

    private val basliklar = mapOf(
        "User-Agent"      to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
        "Accept"          to "text/html,application/xhtml+xml,application/xml;q=0.9,image/webp,*/*;q=0.8",
        "Accept-Language" to "tr-TR,tr;q=0.9,en;q=0.8",
    )

    private suspend fun sayfa(url: String): Document {
        suspend fun iste() = EngelAsici.http.get(url, headers = basliklar, referer = "$mainUrl/", interceptor = interceptor)
        // Ana sayfanın 11 satırı aynı anda istenince site arada birini 429 ile geri çeviriyor: satır boş kalıyordu
        val ilk = iste()
        val yanit = if (ilk.code != 429) ilk else { delay(2000); iste() }
        // 31.12.2026: site kendini yeni alan adına yönlendiriyor (dizipal2339.com → dizipal2340.com).
        // mainUrl yönlendirilmemiş kalırsa POST araması ölü adrese gidiyor; 301'de POST GET'e dönüp boş
        // sonuç geliyordu ("Harry" araması BOS). Referer ve arama adresi de yönlendirilmiş adres olmalı.
        val kok = Regex("^https?://[^/]+").find(yanit.url.toString())?.value
        if (!kok.isNullOrBlank() && kok != mainUrl) mainUrl = kok
        return yanit.document
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        // Sitenin sayfalaması çalışmıyor (2. sayfa 1. sayfanın aynısı); yalnız ilk sayfa gösterilir.
        // Dizi kategorileri ve sıralama sayfaları sunucuda süzülmüyor (hepsi "Yeni Diziler"), film kategorileri süzülüyor.
        val liste = if (page > 1) emptyList() else sayfa(request.data).let(::kartlar)
        return newHomePageResponse(request.name, liste, hasNext = false)
    }

    /** Sayfadaki dizi/film kartları. Bölüm kartları dizinin sayfasına yönlendirilir. */
    private fun kartlar(document: Document): List<SearchResponse> =
        document.select("a[href*='/dizi/'], a[href*='/film/']")
            .filter { it.selectFirst("img") != null }
            .mapNotNull { it.kartaCevir() }
            .distinctBy { it.url }

    private fun Element.kartaCevir(): SearchResponse? {
        val link  = diziAdresi(fixUrlNull(attr("href")) ?: return null)
        if (!link.contains("-dizi-izle") && !link.contains("-film-izle")) return null
        val img   = selectFirst("img")
        val ad    = (selectFirst("span.font-bold, span.font-semibold, strong")?.text()
            ?: attr("title").ifBlank { null }
            ?: img?.attr("alt"))?.let(::temizAd)?.ifBlank { null } ?: return null
        val afis  = fixUrlNull(img?.attr("data-src")?.ifBlank { null } ?: img?.attr("src"))
            ?.takeUnless { it.endsWith(".svg") }
        return if (link.contains("/film/")) newMovieSearchResponse(ad, link, TvType.Movie) { posterUrl = afis }
        else newTvSeriesSearchResponse(ad, link, TvType.TvSeries) { posterUrl = afis }
    }

    /** Bölüm adresini (…/dizi/ad/2-sezon/9-bolum) dizinin sayfasına (…/dizi/ad-dizi-izle) çevirir. */
    private fun diziAdresi(url: String): String =
        Regex("""^(.*?/dizi/)([^/]+)/\d+-sezon(?:/.*)?$""").find(url)?.let { "${it.groupValues[1]}${it.groupValues[2]}-dizi-izle" } ?: url

    private fun temizAd(s: String): String =
        s.replace(Regex("""\s+(izle|İzle|afişi)\s*$"""), "").trim()

    override suspend fun search(query: String): List<SearchResponse> {
        val ana  = sayfa(mainUrl)
        val form = ana.selectFirst("form[data-action*=searchcontent]")
        val veri = mutableMapOf("type" to "hepsi", "searchterm" to query)
        form?.select("input[type=hidden]")?.forEach { veri[it.attr("name")] = it.attr("value") }
        val yanit = runCatching {
            EngelAsici.http.post(
                "$mainUrl/bg/searchcontent", data = veri, referer = "$mainUrl/",
                headers = basliklar + mapOf("X-Requested-With" to "XMLHttpRequest", "Accept" to "application/json"),
            ).text
        }.getOrNull() ?: return emptyList()
        val sonuc = runCatching { JSONObject(yanit).getJSONObject("data").optJSONArray("result") }.getOrNull() ?: JSONArray()
        return (0 until sonuc.length()).mapNotNull { i ->
            val o    = sonuc.optJSONObject(i) ?: return@mapNotNull null
            val slug = o.optString("used_slug").ifBlank { return@mapNotNull null }
            val ad   = o.optString("object_name").ifBlank { return@mapNotNull null }
            val link = "$mainUrl/${slug.trimStart('/')}"
            val afis = o.optString("object_poster_url").ifBlank { null }
            val yil  = o.optInt("object_release_year").takeIf { it > 0 }
            if (slug.startsWith("film/")) newMovieSearchResponse(ad, link, TvType.Movie) { posterUrl = afis; year = yil }
            else newTvSeriesSearchResponse(ad, link, TvType.TvSeries) { posterUrl = afis; year = yil }
        }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val adres    = diziAdresi(url)
        val document = sayfa(adres)

        val baslik = document.selectFirst("h1")?.ownText()?.let(::temizAd)
            ?.replace(Regex("""\s*\((19|20)\d{2}\)\s*$"""), "")?.ifBlank { null } ?: return null
        val afis   = fixUrlNull(document.selectFirst("img[alt$=afişi]")?.attr("src"))
            ?: document.selectFirst("meta[property=og:image]")?.attr("content")
        val konu   = (document.selectFirst("#heroSynopsis, #movieSynopsis, #epSynopsis")?.text()
            ?: document.selectFirst("meta[property=og:description]")?.attr("content"))?.trim()
        val turler = document.select("a[href*='/kategori/']").map { it.text().trim() }.filter { it.isNotEmpty() }.distinct()
        val h1Blok = document.selectFirst("h1")?.parent()
        val yil    = h1Blok?.select("span")?.firstNotNullOfOrNull { Regex("""^(19|20)\d{2}$""").find(it.text().trim())?.value?.toIntOrNull() }
            ?: Regex("""\((19|20)\d{2}\)""").find(document.selectFirst("h1")?.text() ?: "")?.value?.trim('(', ')')?.toIntOrNull()
        val puan   = h1Blok?.parent()?.text()?.let { Regex("""(\d\.\d)\s*IMDb""").find(it)?.groupValues?.get(1) }
        val oyuncular = document.select("img[alt]").filter { it.attr("src").contains("/artist/") }.map { Actor(it.attr("alt")) }

        if (adres.contains("/film/")) {
            return newMovieLoadResponse(baslik, adres, TvType.Movie, adres) {
                posterUrl = afis; plot = konu; year = yil; tags = turler
                score = puan?.let { Score.from10(it) }
                addActors(oyuncular)
            }
        }

        val aciklamalar = bolumAciklamalari(document)
        val bolumler = document.select("a[href*='-sezon/']").mapNotNull { a ->
            val link = fixUrlNull(a.attr("href")) ?: return@mapNotNull null
            val m = Regex("""/(\d+)-sezon/(\d+)-bolum""").find(link) ?: return@mapNotNull null
            Triple(link, m.groupValues[1].toInt(), m.groupValues[2].toInt()) to a.selectFirst("strong")?.text()?.trim()
        }.groupBy { it.first.first }.map { (link, grup) ->
            val (_, sezon, bolum) = grup.first().first
            val ad = grup.firstNotNullOfOrNull { it.second?.ifBlank { null } }
            newEpisode(link) {
                this.name = ad ?: "$bolum. Bölüm"
                this.season = sezon
                this.episode = bolum
                this.description = aciklamalar[link.substringAfter("/dizi/")]
            }
        }.sortedWith(compareBy({ it.season }, { it.episode }))

        return newTvSeriesLoadResponse(baslik, adres, TvType.TvSeries, bolumler) {
            posterUrl = afis; plot = konu; year = yil; tags = turler
            score = puan?.let { Score.from10(it) }
            addActors(oyuncular)
        }
    }

    /** Sayfadaki TVSeries ld+json'dan bölüm açıklamaları (anahtar: "/dizi/" sonrası yol). */
    private fun bolumAciklamalari(document: Document): Map<String, String> {
        val harita = mutableMapOf<String, String>()
        document.select("script[type=application/ld+json]").forEach { s ->
            val o = runCatching { JSONObject(s.data()) }.getOrNull() ?: return@forEach
            val sezonlar = o.optJSONArray("containsSeason") ?: return@forEach
            for (i in 0 until sezonlar.length()) {
                val bolumler = sezonlar.optJSONObject(i)?.optJSONArray("episode") ?: continue
                for (j in 0 until bolumler.length()) {
                    val b = bolumler.optJSONObject(j) ?: continue
                    val yol = b.optString("url").substringAfter("/dizi/", "")
                    val acik = b.optString("description")
                    if (yol.isNotEmpty() && acik.isNotBlank()) harita[yol] = acik
                }
            }
        }
        return harita
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val document = sayfa(data)
        val sifreli  = document.selectFirst("div[data-rm-k=true]")?.text().orEmpty()
        val iframe   = if (sifreli.isNotBlank()) coz(sifreli) else document.selectFirst("iframe[src]")?.attr("src").orEmpty()
        if (iframe.isBlank()) {
            Log.e("DZP", "Oynatıcı bulunamadı: $data")
            return false
        }
        val tamAdres = when {
            iframe.startsWith("//") -> "https:$iframe"
            iframe.startsWith("http") -> iframe
            else -> "https://${iframe.trimStart('/')}"
        }
        DiziPalPlayer().getUrl(url = tamAdres, referer = "$mainUrl/", subtitleCallback = subtitleCallback, callback = callback)
        return true
    }

    override fun getVideoInterceptor(extractorLink: ExtractorLink) = YedekSunucu

    /** Sayfadaki {"ciphertext","iv","salt"} verisini çözer (PBKDF2-SHA512 + AES-CBC); sonuç oynatıcı adresi. */
    private fun coz(ham: String): String = runCatching {
        val o    = JSONObject(ham)
        val anahtar = "3hPn4uCjTVtfYWcjIcoJQ4cL1WWk1qxXI39egLYOmNv6IblA7eKJz68uU3eLzux1biZLCms0quEjTYniGv5z1JcKbNIsDQFSeIZOBZJz4is6pD7UyWDggWWzTLBQbHcQFpBQdClnuQaMNUHtLHTpzCvZy33p6I7wFBvL4fnXBYH84aUIyWGTRvM2G5cfoNf4705tO2kv"
        fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val spec = javax.crypto.spec.PBEKeySpec(anahtar.toCharArray(), hex(o.getString("salt")), 999, 256)
        val gizli = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA512").generateSecret(spec).encoded
        val sifre = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding")
        sifre.init(javax.crypto.Cipher.DECRYPT_MODE, javax.crypto.spec.SecretKeySpec(gizli, "AES"), javax.crypto.spec.IvParameterSpec(hex(o.getString("iv"))))
        String(sifre.doFinal(base64DecodeArray(o.getString("ciphertext"))), Charsets.UTF_8).replace("\\/", "/")
    }.onFailure { Log.e("DZP", "Çözme hatası: ${it.message}") }.getOrDefault("")
}

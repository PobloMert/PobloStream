// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun

import com.fasterxml.jackson.annotation.JsonProperty
import android.util.Log
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import com.lagradost.cloudstream3.utils.StringUtils.decodeUri
import okhttp3.Interceptor
import okhttp3.Response
import android.util.Base64
import org.jsoup.Jsoup
import java.util.regex.Pattern

class FullHDFilm : MainAPI() {
    override var mainUrl              = AlanAdi.al("FullHDFilm", "https://hdfilm.us")
    override var name                 = "FullHDFilm"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.Movie)

    override val mainPage = mainPageOf(
        "${mainUrl}/film-arsivi"                          to "Son Eklenenler",
        "${mainUrl}/tur/turkce-dublaj-film-izle"          to "Türkçe Dublaj",
        "${mainUrl}/tur/turkce-altyazili-film-izle"       to "Altyazılı Filmler",
        "${mainUrl}/tur/netflix-filmleri-izle"		       to "Netflix",
        "${mainUrl}/tur/kult-film-izle"                   to "Kült Filmler",
        "${mainUrl}/category/aile-filmleri-izle"	       to "Aile",
        "${mainUrl}/category/aksiyon-filmleri-izle"       to "Aksiyon",
        "${mainUrl}/category/animasyon-filmleri-izle"	   to "Animasyon",
        "${mainUrl}/category/belgesel-filmleri-izle"	   to "Belgesel",
        "${mainUrl}/category/bilim-kurgu-filmleri-izle"   to "Bilim-Kurgu",
        "${mainUrl}/category/biyografi-filmleri-izle"	   to "Biyografi",
        "${mainUrl}/category/dram-filmleri-izle"		   to "Dram",
        "${mainUrl}/category/fantastik-filmler-izle"	   to "Fantastik",
        "${mainUrl}/category/gerilim-filmleri-izle"	   to "Gerilim",
        "${mainUrl}/category/gizem-filmleri-izle"		   to "Gizem",
        "${mainUrl}/category/komedi-filmleri-izle"		   to "Komedi",
        "${mainUrl}/category/korku-filmleri-izle"		   to "Korku",
        "${mainUrl}/category/macera-filmleri-izle"		   to "Macera",
        "${mainUrl}/category/muzikal-filmleri-izle"       to "Müzikal",
        "${mainUrl}/category/romantik-filmler-izle"	   to "Romantik",
        "${mainUrl}/category/savas-filmleri-izle"		   to "Savaş",
        "${mainUrl}/category/spor-filmleri-izle"          to "Spor",
        "${mainUrl}/category/suc-filmleri-izle"		   to "Suç",
        "${mainUrl}/category/tarih-filmleri-izle"         to "Tarih",
        "${mainUrl}/category/western-filmleri-izle"       to "Western",
        "${mainUrl}/tur/yerli-film-izle"			       to "Yerli Film"
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
                "Referer" to "https://fullhdfilm2.us:443/login_up.php/"
            )
        val baseUrl = request.data
        val urlpage = if (page == 1) baseUrl else "$baseUrl/page/$page"
        val document = EngelAsici.http.get(urlpage, headers=headers).document
        val home     = document.select("div.movie-poster").mapNotNull { it.toMainPageResult() }

        return newHomePageResponse(request.name, home, hasNext = home.isNotEmpty())
    }

    private fun Element.toMainPageResult(): SearchResponse? {
        val title     = this.selectFirst("img")?.attr("alt")?.trim() ?: return null
        val href      = fixUrlNull(this.selectFirst("a")?.attr("href")) ?: return null
        val posterUrl = EngelAsici.resim(fixUrlNull(this.selectFirst("img")?.attr("src")))

        return newMovieSearchResponse(title, href, TvType.Movie) { this.posterUrl = posterUrl }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = EngelAsici.http.get("${mainUrl}/?s=${query}").document

        return document.select("div.movie-poster").mapNotNull { it.toMainPageResult() }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun load(url: String): LoadResponse? {
        val document = EngelAsici.http.get(url).document
    
        val title       = document.selectFirst("h1")?.text() ?: return null
    
        val poster      = EngelAsici.resim(fixUrlNull(document.selectFirst("div.poster img")?.attr("src")))
        // #details'in 2. div'inin ilk div'i yalnızca özet; select() kardeş div.others'ı da (tarih, oyuncular…) katıyordu
        val description = document.selectFirst("div#details > div:nth-child(2) > div")?.text()?.trim()
        val tags        = document.select("div.tur a, div.categories a").map { it.text().trim() }.distinct()
        // div.release kenar çubuğundaki başka filmlere ait; filmin kendi yılı "Yayın Tarihi" satırında
        val year        = Regex("""(\d{4})""").find(document.selectFirst("div.yayin-tarihi")?.ownText() ?: "")?.groupValues?.get(1)?.toIntOrNull()
        val actors = document.selectFirst("div.oyuncular")?.ownText() ?.split(",") ?.map { Actor(it.trim()) } ?: emptyList()
    
        return newMovieLoadResponse(title, url, TvType.Movie, url) {
            this.posterUrl = poster
            this.year = year
            this.plot = description
            this.tags = tags
            addActors(actors)
        }
    }

    /** Sayfadaki base64 oynatıcı bloğu: (iframe adresi, başlık yorumu "KULTPlayer, Türkçe Dublaj, 1080p, tr") */
    private fun oynatici(sourceCode: String): Pair<String, String>? {
        val kod = Regex("""<script[^>]*>(PCEtLWJhc2xpazp[^<]*)</script>""").find(sourceCode)?.groupValues?.get(1) ?: return null
        return runCatching {
            // android.util.Base64 bilgisayardaki testte boş döner: o durumda Java'nınki
            val bayt   = (Base64.decode(kod, Base64.DEFAULT) as ByteArray?) ?: java.util.Base64.getMimeDecoder().decode(kod)
            val html   = String(bayt, Charsets.UTF_8)
            val iframe = fixUrlNull(Jsoup.parse(html).selectFirst("iframe")?.attr("src")) ?: return null
            iframe to (Regex("""<!--baslik:([^>]*)-->""").find(html)?.groupValues?.get(1)?.trim() ?: "")
        }.getOrNull()
    }

    private fun getIframe(sourceCode: String): String {
        // Base64 kodlu iframe'i içeren script bloğunu yakala
        val base64ScriptRegex = Regex("""<script[^>]*>(PCEtLWJhc2xpazp[^<]*)</script>""")
        val base64Encoded = base64ScriptRegex.find(sourceCode)?.groupValues?.get(1) ?: return ""
    
        return try {
            // Base64 decode
            val decodedHtml = String(Base64.decode(base64Encoded, Base64.DEFAULT), Charsets.UTF_8)
    
            // Jsoup ile parse edip iframe src'sini al
            val iframeSrc = Jsoup.parse(decodedHtml).selectFirst("iframe")?.attr("src")
    
            fixUrlNull(iframeSrc) ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    private fun extractSubtitleUrl(sourceCode: String): String? {
        // playerjsSubtitle değişkenini regex ile bul (genelleştirilmiş)
        val patterns = listOf(
            Pattern.compile("var playerjsSubtitle = \"\\[Türkçe\\](https?://[^\\s\"]+?\\.srt)\";"),
            Pattern.compile("var playerjsSubtitle = \"(https?://[^\\s\"]+?\\.srt)\";"), // Türkçe etiketi olmadan
            Pattern.compile("subtitle:\\s*\"(https?://[^\\s\"]+?\\.srt)\"") // Alternatif subtitle formatı
        )
        for (pattern in patterns) {
            val matcher = pattern.matcher(sourceCode)
            if (matcher.find()) {
                val subtitleUrl = matcher.group(1)
                Log.d("FHDF", "Found subtitle URL: $subtitleUrl")
                return subtitleUrl
            }
        }
        Log.d("FHDF", "No subtitle URL found in source code")
        return null
    }

    private suspend fun extractSubtitleFromIframe(iframeUrl: String): String? {
        if (iframeUrl.isEmpty()) return null
        try {
            val headers = mapOf(
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
                "Referer" to mainUrl
            )
            val iframeResponse = EngelAsici.http.get(iframeUrl, headers=headers)
            val iframeSource = iframeResponse.text
            Log.d("FHDF", "Iframe source length: ${iframeSource.length}")
            return extractSubtitleUrl(iframeSource)
        } catch (e: Exception) {
            Log.d("FHDF", "Iframe subtitle extraction error: ${e.message}")
            return null
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        Log.d("FHDF", "data » $data")

        val headers = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36",
            "Referer" to mainUrl
        )
        val response = EngelAsici.http.get(data, headers=headers)
        val sourceCode = response.text
        Log.d("FHDF", "Source code length: ${sourceCode.length}")

        // Ana sayfadan altyazı URL’sini çek
        var subtitleUrl = extractSubtitleUrl(sourceCode)

        // Iframe’den altyazı URL’sini çek
        val iframeSrc = getIframe(sourceCode)
        Log.d("FHDF", "iframeSrc: $iframeSrc")
        if (subtitleUrl == null && iframeSrc.isNotEmpty()) {
            subtitleUrl = extractSubtitleFromIframe(iframeSrc)
        }

        // Altyazı bulunursa subtitleCallback ile gönder
        if (subtitleUrl != null) {
            try {
                // Altyazı URL’sinin erişilebilirliğini kontrol et
                val subtitleResponse = EngelAsici.http.get(subtitleUrl, headers=headers, allowRedirects=true)
                if (subtitleResponse.isSuccessful) {
                    subtitleCallback(SubtitleFile("Türkçe", subtitleUrl))
                    Log.d("FHDF", "Subtitle added: $subtitleUrl")
                } else {
                    Log.d("FHDF", "Subtitle URL inaccessible: ${subtitleResponse.code}")
                }
            } catch (e: Exception) {
                Log.d("FHDF", "Subtitle URL error: ${e.message}")
            }
        }

        // Film birden çok "part" sayfasında: dil sekmeleri (Türkçe Altyazı / Türkçe Dublaj) ve oynatıcı
        // düğmeleri "?page=N" bağlantıları. Önceden yalnızca ilk sayfa (çoğunlukla altyazılı) açılıyordu.
        val sayfaAdresi = data.substringBefore("?")
        val partlar     = linkedMapOf("1" to sourceCode)
        val bekleyen    = ArrayDeque<String>()
        fun partlariTopla(html: String) {
            Jsoup.parse(html).select("#action-parts a[href*=page=]").forEach {
                val no = Regex("""page=(\d+)""").find(it.attr("href"))?.groupValues?.get(1) ?: return@forEach
                if (no !in partlar && no !in bekleyen) bekleyen.add(no)
            }
        }
        partlariTopla(sourceCode)
        while (bekleyen.isNotEmpty() && partlar.size < 8) {
            val no = bekleyen.removeFirst()
            val html = runCatching { EngelAsici.http.get("$sayfaAdresi?page=$no", headers = headers).text }.getOrNull() ?: continue
            partlar[no] = html
            partlariTopla(html)
        }

        var bulundu = false
        val gorulen = mutableSetOf<String>()
        for ((_, html) in partlar) {
            val (iframe, baslik) = oynatici(html) ?: continue
            if (!gorulen.add(iframe)) continue
            val parcalar = baslik.split(",").map { it.trim() }
            val dil      = when {
                parcalar.any { it.contains("Dublaj", true) }  -> "Dublaj"
                parcalar.any { it.contains("Altyaz", true) }  -> "Altyazılı"
                else -> ""
            }
            val etiket   = listOf(dil, parcalar.firstOrNull().orEmpty()).filter { it.isNotBlank() }.joinToString(" · ")
            Log.d("FHDF", "$etiket » $iframe")
            if (etiketliExtractor(iframe, mainUrl, etiket, subtitleCallback, callback)) bulundu = true
        }

        if (!bulundu && iframeSrc.isNotEmpty()) {
            return loadExtractor(iframeSrc, mainUrl, subtitleCallback, callback) // eski yol
        }

        return bulundu
    }
}

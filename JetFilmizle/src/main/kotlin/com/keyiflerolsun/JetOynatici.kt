package com.keyiflerolsun

import android.util.Log
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * JetFilmizle'nin kendi oynatıcıları (05.12.2026):
 *  - videopark.top/oplayer, videopark.top/you, playerx.info: sayfada JWPlayer biçiminde
 *    "sources":[{"file":..}] ve "tracks":[{"file":..,"label":..}] (altyazılar) var.
 *  - videopark.top/vip: WORKER_URL/api/video?id=VIDEO_ID → hlsSource / mp4Sources.
 *  - videopark.top/apollo (23.12.2026): get_video.php'ye {id} gönderilir → {"hlsUrl":"hls/…"}.
 *  - videopark.top/go (23.12.2026): WORKER_BASE/v/VIDEO_ID/info → {"qualities":[360]}; video /v/VIDEO_ID?q=360.
 */
internal object JetOynatici {
    private const val EKLENTI = "JetFilmizle"   // eklentinin adı: uygulama TekrarDene'yi bağlantının source'undan bulur

    private fun origin(url: String) = runCatching { URI(url).let { "${it.scheme}://${it.host}" } }.getOrDefault(url)

    private fun tur(adres: String, tip: String?) =
        if (tip == "hls" || adres.contains(".m3u8") || adres.contains("/m/") || adres.contains("/hls")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO

    private fun dizi(html: String, anahtar: String): JSONArray? {
        val bas = Regex(""""?$anahtar"?\s*[:=]\s*\[""").find(html) ?: return null
        // Köşeli parantezleri sayarak dizinin sonunu bul (içinde iç içe nesneler var)
        var derinlik = 0
        var i = bas.range.last
        var tirnak = false
        while (i < html.length) {
            val c = html[i]
            if (c == '"' && html[i - 1] != '\\') tirnak = !tirnak
            if (!tirnak) {
                if (c == '[') derinlik++
                if (c == ']') { derinlik--; if (derinlik == 0) break }
            }
            i++
        }
        return runCatching { JSONArray(html.substring(bas.range.last, i + 1)) }.getOrNull()
    }

    /** Yanıttaki bir kaynak; ad boşsa HLS ("Auto"), değilse kalite ("360p"). */
    private class Kaynak(val ad: String, val adres: String, val tip: String?)

    /** Adres oynatılmadan önce yoklanır: HLS'te altı parça, MP4'te iki yer istenir; sunucu birini bile reddederse sağlam değildir. */
    private suspend fun saglamMi(adres: String, kok: String): Boolean {
        val basliklar = mapOf("Origin" to kok)
        suspend fun geliyor(u: String, bas: Int) = runCatching {
            EngelAsici.http.get(u, referer = "$kok/", headers = basliklar + ("Range" to "bytes=$bas-${bas + 1023}"), timeout = 5).let { it.body.close(); it.code < 400 }
        }.getOrDefault(true)   // bizim ağımızın kopması adresin suçu değil
        if ("/m/" !in adres) return geliyor(adres, 0) && geliyor(adres, 1_000_000)

        // Listenin yalnız başı okunur: tamamı bir filmde 400 KB
        suspend fun liste(u: String): List<String>? = runCatching {
            val yanit = EngelAsici.http.get(u, referer = "$kok/", headers = basliklar, timeout = 8)
            yanit.body.byteStream().bufferedReader().useLines { it.take(120).toList() }.takeIf { yanit.code == 200 && it.firstOrNull() == "#EXTM3U" }
        }.getOrNull()
        fun adresler(u: String, satirlar: List<String>) = satirlar.filter { it.isNotBlank() && !it.startsWith("#") }.map { URI(u).resolve(it.trim()).toString() }

        var bakilan  = adres
        var satirlar = liste(bakilan) ?: return false
        if (satirlar.any { it.startsWith("#EXT-X-STREAM-INF") }) {
            bakilan  = adresler(bakilan, satirlar).firstOrNull() ?: return false
            satirlar = liste(bakilan) ?: return false
        }
        return coroutineScope {
            adresler(bakilan, satirlar).filterIndexed { i, _ -> i % 8 == 2 }.take(6).map { async { geliyor(it, 0) } }.awaitAll().all { it }
        }
    }

    /**
     * Videopark'ın verdiği adreslerin bir bölümü bozuk: isteklerin çoğu 502 alıyor ve bu sonradan düzelmiyor. Sağlam
     * olan film boyunca sağlam kalıyor (24.12.2026). Sitenin oynatıcısı hata alınca "nocache=1" ile yeni adres istiyor;
     * burada aynısı oynatmadan önce yapılıyor ve her kalitenin sağlam çıkan adresi dönüyor. Hiçbiri sağlam değilse
     * son yanıt kalır, gerisi TekrarDene'ye düşer.
     */
    private suspend fun saglamlar(kok: String, iste: suspend (taze: Boolean) -> List<Kaynak>): List<Kaynak> {
        val saglam = mutableMapOf<String, Kaynak>()
        var son    = emptyList<Kaynak>()
        val sonAn  = System.currentTimeMillis() + 8_000   // sonraki kaynaklar bunu bekliyor
        for (deneme in 1..4) {
            if (System.currentTimeMillis() > sonAn) break
            val gelen = runCatching { iste(deneme > 1) }.getOrDefault(emptyList())
            if (gelen.isEmpty() && deneme > 1) break
            if (gelen.isNotEmpty()) son = gelen
            coroutineScope {
                gelen.filter { it.ad !in saglam }.map { async { it.takeIf { k -> saglamMi(k.adres, kok) } } }.awaitAll()
            }.filterNotNull().forEach { saglam[it.ad] = it }
            Log.d("JTF", "Videopark yanıtı $deneme: ${gelen.size} adres, sağlam kaliteler ${saglam.keys.map { it.ifEmpty { "Auto" } }}")
            if (gelen.take(2).any { it.ad in saglam }) break   // HLS ya da en yüksek kalite tamam
        }
        return son.mapNotNull { saglam[it.ad] }.ifEmpty { son.filter { "/m/" !in it.adres }.ifEmpty { son } }
    }

    private fun tazelik() = "nocache=1&_=${System.currentTimeMillis()}"

    private suspend fun apollo(iframe: String, callback: (ExtractorLink) -> Unit) {
        val id    = Regex("""[?&]id=([^&#]+)""").find(iframe)?.groupValues?.get(1) ?: return
        val yanit = EngelAsici.http.post(
            URI(iframe).resolve("get_video.php").toString(),
            headers = mapOf("X-Requested-With" to "XMLHttpRequest"),
            referer = iframe,
            data    = mapOf("id" to id)
        ).text.removePrefix("\uFEFF")
        val liste = runCatching { JSONObject(yanit).optString("hlsUrl") }.getOrNull()?.ifBlank { null } ?: return
        callback(newExtractorLink("Videopark Apollo", "Videopark Apollo", URI(iframe).resolve(liste).toString(), ExtractorLinkType.M3U8) {
            this.referer = iframe
            this.quality = Qualities.Unknown.value
        })
    }

    private suspend fun gold(html: String, kok: String, callback: (ExtractorLink) -> Unit) {
        val taban = Regex("""WORKER_BASE\s*=\s*["']([^"']+)""").find(html)?.groupValues?.get(1)?.replace("\\/", "/")?.trimEnd('/') ?: return
        val id    = Regex("""VIDEO_ID\s*=\s*["']?(\d+)""").find(html)?.groupValues?.get(1) ?: return
        val bilgi = runCatching { JSONObject(EngelAsici.http.get("$taban/v/$id/info", referer = "$kok/").text).optJSONArray("qualities") }.getOrNull()
        val kaliteler = (0 until (bilgi?.length() ?: 0)).map { bilgi!!.optInt(it) }.filter { it > 0 }.ifEmpty { listOf(0) }
        for (kalite in kaliteler) {
            val ek = if (kalite > 0) "?q=$kalite" else ""
            callback(newExtractorLink(EKLENTI, "Videopark Gold", "$taban/v/$id$ek", ExtractorLinkType.VIDEO) {
                this.referer = "$kok/"
                this.quality = if (kalite > 0) kalite else Qualities.Unknown.value
            })
        }
    }

    suspend fun kaynaklar(
        iframe: String,
        mainUrl: String,
        etiket: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val html    = EngelAsici.http.get(iframe, referer = "$mainUrl/").text
        val kok     = origin(iframe)
        val ad      = if (iframe.contains("playerx.")) "PlayerX" else "Videopark"

        if (iframe.contains("/apollo/")) return apollo(iframe, callback)
        if (html.contains("WORKER_BASE")) return gold(html, kok, callback)

        dizi(html, "tracks")?.let { liste ->
            for (i in 0 until liste.length()) {
                val t = liste.optJSONObject(i) ?: continue
                val dosya = t.optString("file").ifBlank { continue }
                val dil   = t.optString("label").ifBlank { t.optString("lang", "Altyazı") }
                subtitleCallback(SubtitleFile(dil, URI(iframe).resolve(dosya).toString()))
            }
        }

        fun oku(liste: JSONArray?): List<Kaynak> {
            val nesneler = (0 until (liste?.length() ?: 0)).mapNotNull { liste!!.optJSONObject(it) }
            var hlsVar   = false
            return nesneler.mapNotNull { s ->
                val dosya = s.optString("file")
                if (!dosya.contains("/") && !dosya.contains(".m3u8") && !dosya.contains(".mp4")) return@mapNotNull null // boş ya da değişken adı (data.hlsUrl)
                val adres = URI(iframe).resolve(dosya).toString()
                if (adres.contains("/m/")) {
                    // Videopark oplayer aynı yayını kalitelere bölüp tekrar listeliyor: ana (master) liste yeter
                    if (hlsVar) return@mapNotNull null
                    hlsVar = true
                }
                Kaynak(s.optString("label").takeIf { it !in setOf("Otomatik", "Auto") }.orEmpty(), adres, s.optString("type"))
            }.distinctBy { it.adres }
        }

        val yenile    = Regex("""/oplayer/.*[?&](id=[^&#]+)""").find(iframe)?.let { URI(iframe).resolve("reload.php?${it.groupValues[1]}").toString() }
        val sayfadaki = oku(dizi(html, "sources"))
        val secilen   = if (yenile == null) sayfadaki else saglamlar(kok) { taze ->
            if (taze) oku(JSONObject(EngelAsici.http.get("$yenile&${tazelik()}", referer = iframe).text).optJSONArray("sources")) else sayfadaki
        }
        for (k in secilen) {
            callback(
                newExtractorLink(EKLENTI, "$ad ${k.ad}".trim(), k.adres, tur(k.adres, k.tip)) {
                    this.referer = "$kok/"
                    this.headers = mapOf("Origin" to kok)
                    this.quality = Regex("""(\d{3,4})p?""").find(k.ad)?.groupValues?.get(1)?.toIntOrNull() ?: Qualities.Unknown.value
                }
            )
        }
    }

    suspend fun vip(
        iframe: String,
        mainUrl: String,
        etiket: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val html   = EngelAsici.http.get(iframe, referer = "$mainUrl/").text
        val worker = Regex("""WORKER_URL\s*=\s*['"]([^'"]+)""").find(html)?.groupValues?.get(1) ?: return
        val id     = Regex("""VIDEO_ID\s*=\s*['"]([^'"]+)""").find(html)?.groupValues?.get(1) ?: return
        val kok    = origin(iframe)

        var altyazilar: JSONArray? = null
        val secilen = saglamlar(kok) { taze ->
            val json = JSONObject(EngelAsici.http.get("$worker/api/video?id=$id" + if (taze) "&${tazelik()}" else "", referer = iframe).text)
            if (altyazilar == null) altyazilar = json.optJSONArray("tracks")
            val hls = json.optJSONObject("hlsSource")?.optString("file")?.ifBlank { null }?.let { Kaynak("", it, "hls") }
            val mp4 = json.optJSONArray("mp4Sources").let { d -> (0 until (d?.length() ?: 0)).mapNotNull { d!!.optJSONObject(it) } }
                .filter { it.optString("file").isNotBlank() }.map { Kaynak(it.optString("label").ifBlank { "MP4" }, it.optString("file"), "mp4") }
            listOfNotNull(hls) + mp4
        }
        for (k in secilen) {
            callback(newExtractorLink(EKLENTI, "Videopark VIP ${k.ad}".trim(), k.adres, if (k.tip == "hls") ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO) {
                this.referer = "$kok/"
                this.quality = Regex("""(\d{3,4})""").find(k.ad)?.value?.toIntOrNull() ?: Qualities.Unknown.value
            })
        }
        altyazilar?.let { liste ->
            for (i in 0 until liste.length()) {
                val t = liste.optJSONObject(i) ?: continue
                val dosya = t.optString("file").ifBlank { continue }
                subtitleCallback(SubtitleFile(t.optString("label", "Altyazı"), dosya))
            }
        }
    }
}

package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * JetFilmizle'nin kendi oynatıcıları (05.12.2026):
 *  - videopark.top/oplayer, videopark.top/you, playerx.info: sayfada JWPlayer biçiminde
 *    "sources":[{"file":..}] ve "tracks":[{"file":..,"label":..}] (altyazılar) var.
 *  - videopark.top/vip: WORKER_URL/api/video?id=VIDEO_ID → hlsSource / mp4Sources.
 */
internal object JetOynatici {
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

        dizi(html, "tracks")?.let { liste ->
            for (i in 0 until liste.length()) {
                val t = liste.optJSONObject(i) ?: continue
                val dosya = t.optString("file").ifBlank { continue }
                val dil   = t.optString("label").ifBlank { t.optString("lang", "Altyazı") }
                subtitleCallback(SubtitleFile(dil, URI(iframe).resolve(dosya).toString()))
            }
        }

        val kaynak = dizi(html, "sources") ?: return
        val gorulen = mutableSetOf<String>()
        for (i in 0 until kaynak.length()) {
            val s = kaynak.optJSONObject(i) ?: continue
            val dosya = s.optString("file").ifBlank { continue }
            val adres = URI(iframe).resolve(dosya).toString()
            if (!gorulen.add(adres)) continue
            val etiketAd = s.optString("label").takeIf { it.isNotBlank() && it !in setOf("Otomatik", "Auto") }?.let { "$ad $it" } ?: ad
            callback(
                newExtractorLink(ad, etiketAd, adres, tur(adres, s.optString("type"))) {
                    this.referer = "$kok/"
                    this.headers = mapOf("Origin" to kok)
                    this.quality = Regex("""(\d{3,4})p?""").find(s.optString("label"))?.groupValues?.get(1)?.toIntOrNull()
                        ?: Qualities.Unknown.value
                }
            )
            // Videopark oplayer aynı yayını kalitelere bölüp tekrar listeliyor: ana (master) liste yeter
            if (adres.contains("/m/")) break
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
        val json   = runCatching { JSONObject(EngelAsici.http.get("$worker/api/video?id=$id", referer = iframe).text) }.getOrNull() ?: return
        val kok    = origin(iframe)

        json.optJSONObject("hlsSource")?.optString("file")?.takeIf { it.isNotBlank() }?.let { adres ->
            callback(newExtractorLink("Videopark VIP", "Videopark VIP", adres, ExtractorLinkType.M3U8) {
                this.referer = "$kok/"
                this.quality = Qualities.Unknown.value
            })
        }
        json.optJSONArray("mp4Sources")?.let { liste ->
            for (i in 0 until liste.length()) {
                val s = liste.optJSONObject(i) ?: continue
                val adres = s.optString("file").ifBlank { continue }
                val etiketAd = s.optString("label").ifBlank { "MP4" }
                callback(newExtractorLink("Videopark VIP", "Videopark VIP $etiketAd", adres, ExtractorLinkType.VIDEO) {
                    this.referer = "$kok/"
                    this.quality = Regex("""(\d{3,4})""").find(etiketAd)?.value?.toIntOrNull() ?: Qualities.Unknown.value
                })
            }
        }
        json.optJSONArray("tracks")?.let { liste ->
            for (i in 0 until liste.length()) {
                val t = liste.optJSONObject(i) ?: continue
                val dosya = t.optString("file").ifBlank { continue }
                subtitleCallback(SubtitleFile(t.optString("label", "Altyazı"), dosya))
            }
        }
    }
}

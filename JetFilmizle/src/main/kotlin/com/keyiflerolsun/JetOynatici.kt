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
 *  - videopark.top/apollo (23.12.2026): get_video.php'ye {id} gönderilir → {"hlsUrl":"hls/…"}.
 *  - videopark.top/go (23.12.2026): WORKER_BASE/v/VIDEO_ID/info → {"qualities":[360]}; video /v/VIDEO_ID?q=360.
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

    /**
     * oplayer'ın HLS ana listesi açılsa da dizilerde alt listeleri 400 veriyor ("Manifest alinamadi", 23.12.2026);
     * sitenin oynatıcısı o zaman aynı sayfadaki MP4'e geçiyor. Açılmayan HLS listeye hiç konmaz.
     */
    private suspend fun hlsAciliyor(adres: String, kok: String): Boolean = runCatching {
        val basliklar = mapOf("Origin" to kok)
        val ana = EngelAsici.http.get(adres, referer = "$kok/", headers = basliklar)
        if (ana.code != 200 || !ana.text.trimStart().startsWith("#EXTM3U")) return@runCatching false
        if ("#EXT-X-STREAM-INF" !in ana.text) return@runCatching true
        val alt = ana.text.lines().firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: return@runCatching false
        EngelAsici.http.get(URI(adres).resolve(alt).toString(), referer = "$kok/", headers = basliklar).code == 200
    }.getOrDefault(false)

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
            callback(newExtractorLink("Videopark Gold", "Videopark Gold", "$taban/v/$id$ek", ExtractorLinkType.VIDEO) {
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

        val kaynak = dizi(html, "sources") ?: return
        val gorulen = mutableSetOf<String>()
        var hlsBakildi = false
        for (i in 0 until kaynak.length()) {
            val s = kaynak.optJSONObject(i) ?: continue
            val dosya = s.optString("file").ifBlank { continue }
            if (!dosya.contains("/") && !dosya.contains(".m3u8") && !dosya.contains(".mp4")) continue // adres değil, değişken adı (data.hlsUrl)
            val adres = URI(iframe).resolve(dosya).toString()
            if (!gorulen.add(adres)) continue
            if (adres.contains("/m/")) {
                // Videopark oplayer aynı yayını kalitelere bölüp tekrar listeliyor: ana (master) liste yeter
                if (hlsBakildi) continue
                hlsBakildi = true
                if (!hlsAciliyor(adres, kok)) continue
            }
            val etiketAd = s.optString("label").takeIf { it.isNotBlank() && it !in setOf("Otomatik", "Auto") }?.let { "$ad $it" } ?: ad
            callback(
                newExtractorLink(ad, etiketAd, adres, tur(adres, s.optString("type"))) {
                    this.referer = "$kok/"
                    this.headers = mapOf("Origin" to kok)
                    this.quality = Regex("""(\d{3,4})p?""").find(s.optString("label"))?.groupValues?.get(1)?.toIntOrNull()
                        ?: Qualities.Unknown.value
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

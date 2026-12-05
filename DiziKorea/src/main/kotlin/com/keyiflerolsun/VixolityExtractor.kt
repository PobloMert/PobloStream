package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink

/**
 * dizikorea3.com oynatıcısı (05.12.2026): pl.vixolity.com/<kod>
 * Sayfadaki ayar betiği kodlanmış: onaltılık → ters çevir → base64 → her harf -anahtar → base64.
 * Çözülen ayardaki "kaynak" doğrudan HLS ana listesi (1080p/480p + altyazılar).
 */
class Vixolity : ExtractorApi() {
    override val name            = "Vixolity"
    override val mainUrl         = "https://pl.vixolity.com"
    override val requiresReferer = true

    private fun b64(s: String): ByteArray =
        (android.util.Base64.decode(s, android.util.Base64.DEFAULT) as ByteArray?) ?: java.util.Base64.getMimeDecoder().decode(s)

    private fun coz(html: String): String? {
        val m = Regex("""\}\)\('([0-9a-fA-F]+)'\s*,\s*(\d+)\)""").find(html) ?: return null
        val hex = m.groupValues[1]
        val anahtar = m.groupValues[2].toInt()
        val metin = String(ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }, Charsets.ISO_8859_1)
        val ara = String(b64(metin.reversed()), Charsets.ISO_8859_1)
        val kaydirilmis = ara.map { (it.code - anahtar).toChar() }.joinToString("")
        return String(b64(kaydirilmis), Charsets.UTF_8)
    }

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        val html   = EngelAsici.http.get(url, referer = referer ?: "$mainUrl/").text
        val betik  = coz(html) ?: return
        val kaynak = Regex(""""kaynak"\s*:\s*"([^"]+)"""").find(betik)?.groupValues?.get(1)?.replace("\\/", "/") ?: return

        // Altyazılar ana listede EXT-X-MEDIA olarak; site Türkçeyi "st" (Sesotho) diye etiketliyor
        runCatching {
            val liste = EngelAsici.http.get(kaynak, referer = "$mainUrl/").text
            Regex("""#EXT-X-MEDIA:TYPE=SUBTITLES[^\n]*""").findAll(liste).forEach { m ->
                val satir = m.value
                val dil   = Regex("""LANGUAGE="([^"]+)"""").find(satir)?.groupValues?.get(1).orEmpty()
                val ad    = Regex("""NAME="([^"]+)"""").find(satir)?.groupValues?.get(1).orEmpty()
                val uri   = Regex("""URI="([^"]+)"""").find(satir)?.groupValues?.get(1) ?: return@forEach
                // URI bir alt liste; asıl .vtt dosyası içindeki ilk adres
                val vtt = EngelAsici.http.get(uri, referer = "$mainUrl/").text.lines()
                    .firstOrNull { it.isNotBlank() && !it.startsWith("#") }?.trim() ?: return@forEach
                val etiket = when (dil) {
                    "st", "tr" -> "Türkçe"
                    "en"       -> "English"
                    "de"       -> "Deutsch"
                    else       -> ad.ifBlank { dil }
                }
                subtitleCallback(SubtitleFile(etiket, vtt))
            }
        }

        callback(newExtractorLink(name, name, kaynak, ExtractorLinkType.M3U8) {
            this.referer = "$mainUrl/"
            this.quality = Qualities.Unknown.value
        })
    }
}

package com.keyiflerolsun
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import java.net.URI

/**
 * vidmoly.* (23.12.2026). Sayfa video adresini artık tek tırnakla yazıyor (file: 'https://…/master.m3u8'),
 * CloudStream'in çözücüsü ve bizim eski satırlarımız yalnız çift tırnağı arıyordu.
 * Sunucu, "Sec-Fetch-Dest: iframe" başlığı olmadan videosuz bir sayfa veriyor.
 */
open class VidmolyVideo : ExtractorApi() {
    override val name            = "Vidmoly"
    override val mainUrl         = "https://vidmoly.net"
    override val requiresReferer = false

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        val sayfa = EngelAsici.http.get(
            url,
            headers = mapOf(
                "User-Agent"     to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36",
                "Sec-Fetch-Dest" to "iframe"
            ),
            referer = referer
        ).text

        val video = Regex("""file\s*:\s*["'](https?://[^"']+\.m3u8[^"']*)["']""").find(sayfa)?.groupValues?.get(1)
            ?: throw ErrorLoadingException("Video not found")

        // Altyazılar: { file: '…vtt', label: 'Turkish', kind: 'captions' }; 'thumbnails' olanlar önizleme resmi
        Regex("""\{[^{}]*?file\s*:\s*["']([^"']+)["'][^{}]*\}""").findAll(sayfa).forEach { m ->
            val adres = m.groupValues[1]
            if ("thumbnails" in m.value || !Regex("""\.(vtt|srt|ass)(\?|$)""").containsMatchIn(adres)) return@forEach
            val dil = Regex("""label\s*:\s*["']([^"']+)["']""").find(m.value)?.groupValues?.get(1) ?: "Türkçe"
            subtitleCallback.invoke(SubtitleFile(dil, URI(url).resolve(adres).toString()))
        }

        callback.invoke(
            newExtractorLink(this.name, this.name, video, ExtractorLinkType.M3U8) {
                this.referer = URI(url).let { "${it.scheme}://${it.host}/" }
                this.quality = Qualities.Unknown.value
            }
        )
    }
}

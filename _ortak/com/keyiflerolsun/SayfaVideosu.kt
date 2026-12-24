package com.keyiflerolsun
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.getAndUnpack
import com.lagradost.cloudstream3.utils.newExtractorLink
import java.net.URI

/**
 * Video adresini sayfasında hazır veren sunucular (24.12.2026):
 *  - mp4upload.com: <video src="…/video.mp4">. Uygulamanın çözücüsü eski player.src("…") biçimini arıyor.
 *  - uqload.vc: sıkıştırılmış betikte sources:[{file:"…/master.m3u8"}]. Uygulama bu alan adını tanımıyor.
 */
open class SayfaVideosu(override val name: String) : ExtractorApi() {
    override val mainUrl         = ""
    override val requiresReferer = false

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        val sayfa = EngelAsici.http.get(url, referer = referer).text
        val metin = if ("eval(function(p,a,c,k" in sayfa) sayfa + getAndUnpack(sayfa) else sayfa
        val video = Regex("""(?:<video[^>]*?\ssrc=|sources\s*:\s*\[\s*\{\s*file\s*:\s*)["'](https?://[^"']+)["']""").find(metin)?.groupValues?.get(1)
            ?: throw ErrorLoadingException("Video not found")

        callback.invoke(
            newExtractorLink(this.name, this.name, video, if (".m3u8" in video) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO) {
                this.referer = URI(url).let { "${it.scheme}://${it.host}/" }
                this.quality = Qualities.Unknown.value
            }
        )
    }
}

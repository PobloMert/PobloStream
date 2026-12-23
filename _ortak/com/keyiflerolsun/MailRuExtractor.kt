package com.keyiflerolsun
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

import com.fasterxml.jackson.annotation.JsonProperty
import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.AppUtils
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.getQualityFromName
import com.lagradost.cloudstream3.utils.newExtractorLink

/**
 * my.mail.ru videoları (23.12.2026). CloudStream'in kendi çözücüsü MP4 dosyasını HLS diye işaretliyor,
 * oynatıcı da açamıyor; burada doğru türle veriliyor. Dosya "video_key" çerezi olmadan inmiyor.
 */
open class MailRuVideo : ExtractorApi() {
    override val name            = "MailRu"
    override val mainUrl         = "https://my.mail.ru"
    override val requiresReferer = false

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        // /video/embed/<kimlik>; kullanıcı videolarında (videoapi.my.mail.ru/…) bilgi adresi sayfanın içinde
        val kimlik = Regex("""/video/(?:embed|meta)/(-?\d+)""").find(url)?.groupValues?.get(1)
        val bilgi  = if (kimlik != null) "$mainUrl/+/video/meta/$kimlik" else {
            Regex(""""meta(?:data)?Url"\s*:\s*"([^"]+)"""").find(EngelAsici.http.get(url, referer = referer).text)?.groupValues?.get(1)
                ?.replace("\\/", "/")?.let { tamAdres(it) } ?: throw ErrorLoadingException("Video not found")
        }

        val yanit    = EngelAsici.http.get(bilgi, referer = url)
        val anahtar  = yanit.cookies["video_key"]
        val videolar = AppUtils.tryParseJson<Bilgi>(yanit.text)?.videolar.orEmpty()
        if (videolar.isEmpty()) throw ErrorLoadingException("Video not found")

        for (video in videolar) {
            callback.invoke(
                newExtractorLink(this.name, this.name, tamAdres(video.url), ExtractorLinkType.VIDEO) {
                    this.referer = url
                    this.quality = getQualityFromName(video.kalite)
                    if (anahtar != null) this.headers = mapOf("Cookie" to "video_key=$anahtar")
                }
            )
        }
    }

    private fun tamAdres(adres: String) = when {
        adres.startsWith("//") -> "https:$adres"
        adres.startsWith("/")  -> mainUrl + adres
        else                   -> adres
    }

    data class Bilgi(@JsonProperty("videos") val videolar: List<Video>? = null)

    data class Video(
        @JsonProperty("url") val url: String,
        @JsonProperty("key") val kalite: String? = null,
    )
}

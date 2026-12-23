// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.fasterxml.jackson.annotation.JsonProperty

open class Odnoklassniki : ExtractorApi() {
    override val name            = "Odnoklassniki"
    override val mainUrl         = "https://odnoklassniki.ru"
    override val requiresReferer = false

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        Log.d("Kekik_${this.name}", "url » $url")

        val userAgent = mapOf("User-Agent" to "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/114.0.0.0 Mobile Safari/537.36")

        // 23.12.2026: ok.ru video listesini artık düz &quot; ile yazıyor (eskiden \&quot; idi); iki biçim de okunur
        val videoReq  = EngelAsici.http.get(url, headers=userAgent).text
            .replace("\\&quot;", "\"").replace("&quot;", "\"").replace("&amp;", "&").replace("\\\\", "\\")
            .replace(Regex("\\\\u([0-9A-Fa-f]{4})")) { matchResult ->
                Integer.parseInt(matchResult.groupValues[1], 16).toChar().toString()
            }
        val videosStr = Regex(""""videos":(\[[^]]*])""").find(videoReq)?.groupValues?.get(1) ?: throw ErrorLoadingException("Video not found")
        val videos    = AppUtils.tryParseJson<List<OkRuVideo>>(videosStr) ?: throw ErrorLoadingException("Video not found")

        // Parçalı liste ilk sırada: tek dosya, başındaki birkaç MB'lık dizin inmeden başlamıyor (TV'de 26 sn bekletti)
        Regex(""""hlsManifestUrl":"([^"]+)"""").find(videoReq)?.groupValues?.get(1)?.let { liste ->
            callback.invoke(
                newExtractorLink(source = this.name, name = this.name, url = liste, type = ExtractorLinkType.M3U8) {
                    headers = userAgent
                    this.quality = videos.maxOfOrNull { kalite(it.name) } ?: Qualities.Unknown.value
                }
            )
        }

        for (video in videos) {
            Log.d("Kekik_${this.name}", "video » $video")

            val videoUrl  = if (video.url.startsWith("//")) "https:${video.url}" else video.url

            callback.invoke(
              newExtractorLink(
                source = this.name,
                name = this.name,
                url = videoUrl,
                type = INFER_TYPE
            ) {
                headers = userAgent
                this.quality = kalite(video.name) // `Int` olarak ayarlandı
              /**
              * varsayılan olarak false olması gerekiyor şimdilik böyle kalsın ve ellemeyelim 
              * isM3u8 = false
              */
        }
    )
        }
    }

    private fun kalite(ad: String) = getQualityFromName(
        ad.uppercase()
            .replace("MOBILE", "144p")
            .replace("LOWEST", "240p")
            .replace("LOW",    "360p")
            .replace("SD",     "480p")
            .replace("HD",     "720p")
            .replace("FULL",   "1080p")
            .replace("QUAD",   "1440p")
            .replace("ULTRA",  "4k")
    )

    data class OkRuVideo(
        @JsonProperty("name") val name: String,
        @JsonProperty("url")  val url: String,
    )
}

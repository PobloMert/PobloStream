// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.

package com.keyiflerolsun
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

import android.util.Log
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.fasterxml.jackson.annotation.JsonProperty

open class YildizKisaFilm : ExtractorApi() {
    override val name            = "YildizKisaFilm"
    override val mainUrl         = "https://yildizkisafilm.org"
    override val requiresReferer = true

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        val extRef  = referer ?: ""
        val vidId   = if (url.contains("video/")) {
            url.substringAfter("video/")
        } else {
            url.substringAfter("?data=")
        }
        val postUrl = "${mainUrl}/player/index.php?data=${vidId}&do=getVideo"
        Log.d("Kekik_${this.name}", "postUrl » $postUrl")

        val response = EngelAsici.http.post(
            postUrl,
            data = mapOf(
                "hash" to vidId,
                "r"    to extRef
            ),
            referer = extRef,
            headers = mapOf(
                "Content-Type"     to "application/x-www-form-urlencoded; charset=UTF-8",
                "X-Requested-With" to "XMLHttpRequest"
            )
        )

        val videoResponse = response.parsedSafe<SystemResponse>() ?: throw ErrorLoadingException("failed to parse response")
        val m3uLink       = videoResponse.securedLink

        callback.invoke(
            newExtractorLink(
                source  = this.name,
                name    = this.name,
                url     = m3uLink,
                type    = INFER_TYPE
            ) {
                quality = Qualities.Unknown.value
                headers = mapOf("Referer" to extRef)
            }
        )
    }

    data class SystemResponse(
        @JsonProperty("hls")         val hls: Any? = null, // vidpapi boolean döndürüyor
        @JsonProperty("videoImage")  val videoImage: String? = null,
        @JsonProperty("videoSource") val videoSource: String,
        @JsonProperty("securedLink") val securedLink: String
    )
}

// hdfilm.us oynatıcısı (FirePlayer): aynı player/index.php?do=getVideo API'si
class Vidpapi : YildizKisaFilm() {
    override val name    = "Vidpapi"
    override val mainUrl = "https://vidpapi.xyz"
}
// dizidad.com (DiziMom) oynatıcısı, 05.12.2026: aynı FirePlayer API'si
class Hlsmoly : YildizKisaFilm() {
    override val name    = "Hlsmoly"
    override val mainUrl = "https://hlsmoly.com"
}

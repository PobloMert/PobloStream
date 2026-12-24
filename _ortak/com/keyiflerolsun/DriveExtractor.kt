// ! Bu araç @keyiflerolsun tarafından | @KekikAkademi için yazılmıştır.
// ! Ortak video çözücüsü (_ortak/): birden çok eklenti kullanır; kök build.gradle.kts her eklentiye ekler.

package com.keyiflerolsun

import com.lagradost.cloudstream3.ErrorLoadingException
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import java.net.URLDecoder

/**
 * Google Drive videoları: drive.google.com/file/d/<kimlik>/preview (TurkAnime, ÇizgiMax).
 *
 * get_video_info, Drive'ın kendi oynatıcısı için hazırladığı kaliteleri veriyor; hepsi listelenir (24.12.2026,
 * önceden yalnız sonuncusu alınıyordu). Drive yeni yüklenen videoyu henüz hazırlamamışsa dosyanın kendisi verilir.
 */
open class Drive : ExtractorApi() {
    override val name            = "Google Drive"
    override val mainUrl         = "https://drive.google.com"
    override val requiresReferer = false

    override suspend fun getUrl(url: String, referer: String?, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit) {
        val kimlik = Regex("""(?:/d/|[?&]id=)([\w-]+)""").find(url)?.groupValues?.get(1) ?: throw ErrorLoadingException("Video not found")
        val bilgi  = EngelAsici.http.get("$mainUrl/get_video_info?docid=$kimlik&drive_originator_app=303").text
            .split("&").associate { it.substringBefore("=") to URLDecoder.decode(it.substringAfter("=", ""), "UTF-8") }

        // fmt_list "37/1920x1080/9/0/115,22/1280x720/…", fmt_stream_map "18|https://…,22|https://…"
        val yukseklik = bilgi["fmt_list"].orEmpty().split(",")
            .associate { it.substringBefore("/") to it.split("/").getOrNull(1)?.substringAfter("x")?.toIntOrNull() }
        val videolar  = bilgi["fmt_stream_map"].orEmpty().split(Regex(""",(?=\d+\|)""")).filter { "|" in it }

        for (video in videolar) {
            callback.invoke(
                newExtractorLink(this.name, this.name, video.substringAfter("|"), ExtractorLinkType.VIDEO) {
                    this.quality = yukseklik[video.substringBefore("|")] ?: Qualities.Unknown.value
                }
            )
        }
        if (videolar.isNotEmpty()) return

        // Silinmiş ya da izleme sınırı dolmuş dosyada video yerine bir HTML sayfası geliyor
        val dosya = "https://drive.usercontent.google.com/download?id=$kimlik&export=download&confirm=t"
        val yanit = EngelAsici.http.get(dosya, headers = mapOf("Range" to "bytes=0-0"))
        val tur   = yanit.headers["Content-Type"].orEmpty()
        if (yanit.code !in 200..299 || tur.isBlank() || tur.startsWith("text/")) throw ErrorLoadingException(bilgi["reason"] ?: "Video not found")

        callback.invoke(newExtractorLink(this.name, this.name, dosya, ExtractorLinkType.VIDEO))
    }
}

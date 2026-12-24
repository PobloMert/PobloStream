package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import java.net.URI

/**
 * loadExtractor yerine kullanılır (23.12.2026).
 *
 * CloudStream'in içindeki ok.ru, Mail.ru, vidmoly ve Mp4Upload çözücüleri bu sitelerin bugünkü sayfalarını açamıyor.
 * loadExtractor adresi tutan İLK çözücüyü seçtiği ve eklentilerinkini listenin sonuna eklediği için
 * eklentinin kendi çözücüsünü kaydetmesi işe yaramıyor. Burada bu sunucular için bizimki doğrudan çağrılır;
 * o açamazsa ve başka her adreste iş yine loadExtractor'a kalır. Bağlantı geldiyse true.
 * Uygulamanın tanımadığı Google Drive ve uqload.vc de buradan açılır (24.12.2026).
 *
 * ! _ortak/ klasöründedir; kök build.gradle.kts her eklentiye ekler.
 */
suspend fun ortakCoz(
    url: String,
    referer: String?,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    val adres  = if (url.startsWith("//")) "https:$url" else url
    val sunucu = runCatching { URI(adres.substringBefore("?")).host }.getOrNull()?.lowercase()?.removePrefix("www.").orEmpty()
    val bizim  = when {
        sunucu == "ok.ru" || sunucu.endsWith(".ok.ru") || sunucu.endsWith("odnoklassniki.ru") -> Odnoklassniki()
        sunucu.endsWith("my.mail.ru")                                                         -> MailRuVideo()
        sunucu.startsWith("vidmoly.")                                                         -> VidmolyVideo()
        sunucu == "drive.google.com"                                                          -> Drive()
        sunucu.startsWith("uqload.")                                                          -> SayfaVideosu("Uqload")
        sunucu == "mp4upload.com"                                                             -> SayfaVideosu("Mp4Upload")
        else                                                                                  -> null
    }

    if (bizim != null) {
        var geldi = false
        bizim.getSafeUrl(adres, referer, subtitleCallback) { geldi = true; callback(it) }
        if (geldi) return true
    }
    // Uygulamanın Embedgram çözücüsü adresi boş bağlantı verebiliyor; listede açılmayan bir kaynak olarak duruyordu
    return loadExtractor(adres, referer, subtitleCallback) { if (it.url.isNotBlank()) callback(it) }
}

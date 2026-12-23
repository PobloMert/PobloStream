package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import java.net.URI

/**
 * loadExtractor yerine kullanılır (23.12.2026).
 *
 * CloudStream'in içindeki ok.ru, Mail.ru ve vidmoly çözücüleri bu sitelerin bugünkü sayfalarını açamıyor.
 * loadExtractor adresi tutan İLK çözücüyü seçtiği ve eklentilerinkini listenin sonuna eklediği için
 * eklentinin kendi çözücüsünü kaydetmesi işe yaramıyor. Burada bu üç sunucu için bizimki doğrudan çağrılır;
 * o açamazsa ve başka her adreste iş yine loadExtractor'a kalır. Bağlantı geldiyse true.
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
        else                                                                                  -> null
    }

    if (bizim != null) {
        var geldi = false
        bizim.getSafeUrl(adres, referer, subtitleCallback) { geldi = true; callback(it) }
        if (geldi) return true
    }
    return loadExtractor(adres, referer, subtitleCallback, callback)
}

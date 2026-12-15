package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.loadExtractor
import com.lagradost.cloudstream3.utils.newExtractorLink

/**
 * Aynı filmin dublaj ve altyazılı kaynakları CloudStream'de aynı adla ("Vidmoly") görünmesin diye
 * bağlantı adının başına etiket ekler: "Dublaj · Moly - Vidmoly".
 *
 * ! _ortak/ klasöründedir; kök build.gradle.kts her eklentiye ekler.
 */
suspend fun ExtractorLink.etiketle(etiket: String): ExtractorLink {
    val asil = this
    if (etiket.isBlank() || asil.name.startsWith(etiket)) return asil
    return newExtractorLink(asil.source, "$etiket - ${asil.name}", asil.url, asil.type) {
        this.referer       = asil.referer
        this.quality       = asil.quality
        this.headers       = asil.headers
        this.extractorData = asil.extractorData
    }
}

/** loadExtractor + etiket: dönen bağlantıları toplayıp etiketleyerek iletir. Bağlantı geldiyse true. */
suspend fun etiketliExtractor(
    url: String,
    referer: String?,
    etiket: String,
    subtitleCallback: (SubtitleFile) -> Unit,
    callback: (ExtractorLink) -> Unit
): Boolean {
    val gelen = java.util.Collections.synchronizedList(mutableListOf<ExtractorLink>())
    runCatching { loadExtractor(url, referer, subtitleCallback) { gelen.add(it) } }
    gelen.toList().forEach { callback(it.etiketle(etiket)) }
    return gelen.isNotEmpty()
}

/**
 * HLS ana listesindeki (master m3u8) ses parçalarının adları: ["Türkçe", "İngilizce"].
 * Okunamazsa boş liste döner; bağlantı adı etiketsiz kalır, oynatma etkilenmez.
 */
suspend fun hlsSesDilleri(url: String, headers: Map<String, String> = emptyMap()): List<String> = runCatching {
    val metin = app.get(url, headers = headers, timeout = 10L).text
    if (!metin.trimStart().startsWith("#EXTM3U")) return@runCatching emptyList<String>()
    Regex("""#EXT-X-MEDIA:[^\r\n]*""").findAll(metin)
        .filter { "TYPE=AUDIO" in it.value }
        .mapNotNull { Regex("""NAME="([^"]+)"""").find(it.value)?.groupValues?.get(1)?.trim() }
        .filter { it.isNotEmpty() }.distinct().toList()
}.getOrDefault(emptyList())

/** Kaynak adına eklenecek ses bilgisi: birden çok ses parçası varsa " · Ses: Türkçe/İngilizce". */
fun sesEki(diller: List<String>): String = if (diller.size > 1) " · Ses: " + diller.joinToString("/") else ""

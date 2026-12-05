package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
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

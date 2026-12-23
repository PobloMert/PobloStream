package com.keyiflerolsun

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.getQualityFromName
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * pichive.online oynatıcısı (AsyaWatch, Dizilla ve aynı altyapıdaki siteler).
 *
 * iframe sayfasındaki `window.NP_CONFIG` kaynakları ve altyazıları verir; adreslere
 * `p=<iş kanıtı>` eklenmezse sunucu video vermez. İş kanıtı fonksiyonu (`window.NP_GATE`:
 * tuz, sayı tabanı, birleştirme sırası, hash kelimesi, maske) sayfadan sayfaya ve zamanla
 * değişiyor; bu yüzden sabit yazılmaz, her seferinde sayfadan okunur.
 * (Dizilla 26.11.2026'da sabit yazılmıştı; 13.12.2026'da değişince bağlantı çıkmaz olmuştu.)
 */
object PichiveOynatici {
    /** iframe.php adresleri: tam, şemasız ("//four.pichive.online/...") ya da JSON'da kaçışlı ("\/"). */
    val IFRAME = Regex("""(?:https?:)?(?:\\?/){2}[a-zA-Z0-9.\-]+(?:\\?/)iframe\.php\?v=[a-zA-Z0-9_\-]+""")

    /** Metindeki iframe adreslerini https ile, tekrarsız döndürür. */
    fun iframeler(metin: String): List<String> =
        IFRAME.findAll(metin).map { it.value.replace("\\/", "/") }
            .map { if (it.startsWith("//")) "https:$it" else it }
            .distinct().toList()

    /** Next.js sayfasındaki __NEXT_DATA__ "secureData" alanını (base64) çözer; yoksa boş. */
    fun gizliVeri(html: String): String {
        val veri = Regex(""""secureData"\s*:\s*"([A-Za-z0-9+/=]+)"""").find(html)?.groupValues?.get(1) ?: return ""
        return runCatching { String(java.util.Base64.getDecoder().decode(veri), Charsets.UTF_8) }.getOrDefault("")
    }

    suspend fun coz(
        iframe: String,
        sayfa: String,
        kaynakAdi: String,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val html = EngelAsici.http.get(iframe, referer = sayfa).text
        val ham = jsonBlogu(html, "window.NP_CONFIG") ?: return false
        val ayar = runCatching { JSONObject(ham) }.getOrNull() ?: return false
        val n = ayar.optJSONObject("gate")?.optString("n").orEmpty()
        val jeton = if (n.isNotBlank()) isKaniti(html, n) else ""

        val kaynaklar = ayar.optJSONArray("sources") ?: JSONArray()
        var bulundu = false
        for (i in 0 until kaynaklar.length()) {
            val k = kaynaklar.optJSONObject(i) ?: continue
            val master = k.optString("master").ifBlank { continue }
            callback(
                newExtractorLink(
                    source = kaynakAdi,
                    name = k.optString("name").ifBlank { k.optString("title").ifBlank { kaynakAdi } },
                    url = jetonla(master, jeton),
                    type = ExtractorLinkType.M3U8
                ) {
                    this.referer = iframe
                    this.headers = mapOf("Referer" to iframe)
                    this.quality = getQualityFromName(k.optString("quality"))
                }
            )
            bulundu = true
        }
        val altyazilar = ayar.optJSONArray("subtitles") ?: JSONArray()
        for (i in 0 until altyazilar.length()) {
            val a = altyazilar.optJSONObject(i) ?: continue
            val url = a.optString("url").ifBlank { continue }
            val etiket = a.optString("label").ifBlank { a.optString("langLabel").ifBlank { a.optString("lang", "Altyazı") } }
            subtitleCallback(newSubtitleFile(etiket, jetonla(url, jeton)) { this.headers = mapOf("Referer" to iframe) })
        }
        return bulundu
    }

    private fun jetonla(url: String, jeton: String): String =
        if (url.isBlank() || jeton.isBlank()) url else url + (if (url.contains("?")) "&" else "?") + "p=$jeton"

    private fun jsonBlogu(metin: String, onek: String): String? {
        val bas = metin.indexOf('{', metin.indexOf(onek).takeIf { it >= 0 } ?: return null).takeIf { it >= 0 } ?: return null
        var derinlik = 0
        var tirnak = false
        var kacis = false
        for (i in bas until metin.length) {
            val c = metin[i]
            if (tirnak) {
                if (kacis) kacis = false else if (c == '\\') kacis = true else if (c == '"') tirnak = false
                continue
            }
            when (c) {
                '"' -> tirnak = true
                '{' -> derinlik++
                '}' -> if (--derinlik == 0) return metin.substring(bas, i + 1)
            }
        }
        return null
    }

    private val GATE = Regex("""window\.NP_GATE\s*=\s*function\s*\(([^)]*)\)\s*\{(.*?)\};""", RegexOption.DOT_MATCHES_ALL)
    private val TUZ = Regex("""var\s+(\w+)\s*=\s*String\.fromCharCode\(([^)]+)\)""")
    private val TABAN = Regex("""toString\((\d+)\)""")
    private val ADAY = Regex("""var\s+(\w+)\s*=\s*\w+\.toString\(\d+\)""")
    private val KELIME = Regex("""\)\[(\d+)\]""")
    private val MASKE = Regex("""&(\d+)""")
    private val KAYDIRMA = Regex(""">>>(\d+)\)*\s*={2,3}\s*0""")

    /** NP_GATE'i sayfadan okuyup SHA-256 iş kanıtını bulur; okunamazsa boş. */
    private fun isKaniti(html: String, n: String): String {
        val fn = GATE.find(html)?.groupValues ?: return ""
        val parametreler = fn[1].split(",").map { it.trim() }
        if (parametreler.size < 2) return ""
        val govde = fn[2]
        val tuzEsle = TUZ.find(govde) ?: return ""
        val tuzDegiskeni = tuzEsle.groupValues[1]
        val tuz = tuzEsle.groupValues[2].split(",").mapNotNull { it.trim().toIntOrNull()?.toChar() }.joinToString("")
        val taban = TABAN.find(govde)?.groupValues?.get(1)?.toIntOrNull() ?: 36
        val adayDegiskeni = ADAY.find(govde)?.groupValues?.get(1) ?: return ""
        val kelime = KELIME.find(govde)?.groupValues?.get(1)?.toIntOrNull() ?: 2
        // Koşul iki biçimde yazılıyor: "...[2]&4095)===0" ya da (23.12.2026'dan beri) "...[5]>>>20)===0"
        val kaydirma = KAYDIRMA.find(govde)?.groupValues?.get(1)?.toIntOrNull()
        val maske = MASKE.find(govde)?.groupValues?.get(1)?.toIntOrNull() ?: 4095
        val ifade = Regex("""${Regex.escape(parametreler[1])}\(([^)]*)\)""").find(govde)?.groupValues?.get(1) ?: return ""
        val parcalar: List<String?> = ifade.split("+").map { p ->
            when (val t = p.trim()) {
                parametreler[0] -> n
                tuzDegiskeni -> tuz
                adayDegiskeni -> null
                else -> t.trim('\'', '"')
            }
        }
        val sha = MessageDigest.getInstance("SHA-256")
        val at = kelime * 4
        for (i in 0 until 50_000_000) {
            val aday = i.toString(taban)
            val h = sha.digest(parcalar.joinToString("") { it ?: aday }.toByteArray(Charsets.UTF_8))
            val w = ((h[at].toInt() and 0xff) shl 24) or ((h[at + 1].toInt() and 0xff) shl 16) or
                    ((h[at + 2].toInt() and 0xff) shl 8) or (h[at + 3].toInt() and 0xff)
            if ((if (kaydirma != null) w ushr kaydirma else w and maske) == 0) return aday
        }
        return ""
    }
}

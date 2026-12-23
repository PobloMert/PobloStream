package com.keyiflerolsun

import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.LiveStreamLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MovieLoadResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.extractorApis
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.app
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Eklentinin gerçek sitede çalıştığını dener: ana sayfadan liste çeker ve ilk içeriğin
 * detay sayfasını açar. Site tasarımı değişip seçiciler bozulursa (adres aynı kalsa bile) yakalar.
 *
 * Her eklenti için kök build.gradle.kts çalıştırır:  ./gradlew <Eklenti>:testDebugUnitTest
 * Sonuç build/eklenti_testi.json'a yazılır (EKLENTI_TESTI.py rapora çevirir).
 * ! _test/ klasöründedir; kök build.gradle.kts her eklentinin test kaynaklarına ekler.
 */
class EklentiTesti {
    @Test
    fun anaSayfaVeDetay() {
        val sinif = System.getProperty("pobl.api") ?: return
        // Eklenti oluşmadan: EngelAsici istemcisi app.baseClient'tan türetildiği için gözcüyü de taşısın
        sunucuGozcusuKur()
        val cikti = System.getProperty("pobl.cikti")?.let { File(it) }
        // Uygulamanın okuyacağı adresler (depodaki domains.json) denensin
        System.getProperty("pobl.alanlar")?.let { File(it) }?.takeIf { it.exists() }?.let { AlanAdi.yukle(it.readText()) }
        val api = Class.forName(sinif).getDeclaredConstructor().newInstance() as MainAPI
        val kayit = JSONObject().put("eklenti", System.getProperty("pobl.ad")).put("adres", api.mainUrl)

        var hata: String? = null
        try {
            runBlocking {
                withTimeout(300_000) {
                    var ilk: SearchResponse? = null
                    var bolum = ""
                    var tumListe: List<SearchResponse> = emptyList()
                    // İlk 3 ana sayfa bölümünden biri dolu gelmeli
                    for (s in api.mainPage.take(3)) {
                        val yanit = runCatching {
                            api.getMainPage(1, MainPageRequest(s.name, s.data, s.horizontalImages))
                        }.onFailure { kayit.put("bolum_hatasi", "${s.name}: ${it.javaClass.simpleName}: ${it.message}") }
                            .getOrNull()
                        val liste = yanit?.items?.flatMap { it.list }.orEmpty()
                        // Satırlarını kendisi kuran eklentide (DiziYou, SporTV) istek adı boş: ilk satırın adı yazılsın
                        val ad = s.name.ifBlank { yanit?.items?.firstOrNull()?.name.orEmpty() }
                        if (liste.isNotEmpty()) { ilk = liste.first(); tumListe = liste; bolum = ad; kayit.put("liste", liste.size); break }
                    }
                    val icerik = ilk ?: error("ana sayfa boş (${api.mainPage.take(3).joinToString { it.name }})")
                    kayit.put("bolum", bolum).put("ilk", icerik.name).put("ilk_url", icerik.url)
                    val detay = api.load(icerik.url) ?: error("detay sayfası açılmadı: ${icerik.url}")
                    kayit.put("detay", detay.name)
                    // Dizi bölümsüz geliyorsa sayfa tasarımı değişmiş demektir: kesin bozukluk
                    if (detay is TvSeriesLoadResponse) {
                        kayit.put("bolum_sayisi", detay.episodes.size)
                        if (detay.episodes.isEmpty()) error("dizide bölüm yok: ${detay.name} (bölüm listesi seçicisi bozulmuş olabilir)")
                    }
                    // Arama: ilk içeriğin adının ilk kelimeleriyle ara (ayrı alan; eklentiyi "bozuk" saydırmaz,
                    // raporda "arama" sütununda görünür)
                    // Bölüm işaretlerini (S1B7, 3x4, "2. Sezon", "Bölüm") at; ilk anlamlı kelime (en az 4 harf)
                    val sorgu = icerik.name
                        .replace(Regex("""(?i)\bS\d+\s*B\d+\b|\b\d+x\d+\b|\b\d+\.?\s*(sezon|bölüm)\b|\b(sezon|bölüm|izle)\b"""), " ")
                        .replace(Regex("""[^\p{L}\p{N} ]"""), " ").trim().split(Regex("\\s+"))
                        .firstOrNull { it.length >= 4 && it.any { c -> c.isLetter() } } ?: ""
                    if (sorgu.isNotBlank()) {
                        val arama = runCatching { withTimeout(40_000) { api.search(sorgu) } }
                        kayit.put("arama_sorgu", sorgu)
                        kayit.put("arama", arama.fold(
                            { s -> if (s.isNullOrEmpty()) "BOS" else "OK (${s.size})" },
                            { e -> "HATA: ${e.javaClass.simpleName}: ${e.message}".take(150) }
                        ))
                    }
                    // Film/dizi: oynatılabilir kaynak geliyor mu? Ayrı alan ("kaynak"); eklentiyi BOZUK saydırmaz,
                    // çünkü bazı video sunucuları (Vidmoly, OK.ru...) bilgisayardan/yurt dışından cevap vermiyor.
                    if (detay !is LiveStreamLoadResponse) {
                        eklentiCozuculeriniKaydet(api)
                        denenenSunucular.clear()
                        gozcuAcik = true
                        val kaynak = try { kaynakDene(api, detay, tumListe) } finally { gozcuAcik = false }
                        kayit.put("kaynak", kaynak)
                        // Kaynak gelmediyse video sunucularının cevabı: raporda "test edilemedi" (sunucu
                        // bilgisayara/yurt dışına kapalı) ile "gerçek arıza" ayrılır (EKLENTI_TESTI.py)
                        if (!kaynak.startsWith("OK")) {
                            val siteHost = runCatching { java.net.URI(api.mainUrl).host }.getOrNull()
                            val sunucular = JSONObject()
                            denenenSunucular.filterKeys { it != siteHost }.forEach { (h, c) -> sunucular.put(h, c) }
                            kayit.put("sunucular", sunucular)
                        }
                    }
                    // Canlı yayında bağlantı da denenir
                    if (detay is LiveStreamLoadResponse) {
                        var sayi = 0
                        api.loadLinks(detay.dataUrl, false, {}) { sayi++ }
                        kayit.put("baglanti", sayi)
                        if (sayi == 0) error("canlı yayın bağlantısı yok: ${detay.name}")

                        // Her kanal ayrı ayrı: bir kanal kapanırsa raporda ismiyle görünür
                        // (eklentiyi "çalışmıyor" saydırmaz; diğer kanallar çalışıyor olabilir)
                        val kanallar = org.json.JSONObject()
                        for (k in tumListe.drop(1).take(20)) {
                            val sonuc = runCatching {
                                withTimeout(30_000) {
                                    val d = api.load(k.url) as? LiveStreamLoadResponse ?: error("detay yok")
                                    var n = 0
                                    api.loadLinks(d.dataUrl, false, {}) { n++ }
                                    if (n == 0) error("bağlantı yok")
                                }
                            }
                            kanallar.put(k.name, sonuc.fold({ "OK" }, { e -> "HATA: ${e.message ?: e.javaClass.simpleName}".take(120) }))
                        }
                        kanallar.put(detay.name, "OK")
                        kayit.put("kanallar", kanallar)
                    }
                }
            }
        } catch (t: Throwable) {
            hata = "${t.javaClass.simpleName}: ${t.message}".take(300)
        }
        // Ana sayfanın bütün satırları: boş gelen ya da başka bir satırla aynı içeriği gösteren satır raporda
        // ayrı tabloda görünür (eklentiyi bozuk saydırmaz; kategori adresi değişmiş olabilir)
        if (hata == null) {
            val satirlar = JSONObject()
            val tekrar = org.json.JSONArray()
            val imzalar = HashMap<String, String>()
            runCatching {
                runBlocking {
                    withTimeout(180_000) {
                        for (s in api.mainPage.take(30)) {
                            val r = runCatching {
                                withTimeout(30_000) { api.getMainPage(1, MainPageRequest(s.name, s.data, s.horizontalImages)) }
                            }
                            val listeler = r.getOrNull()?.items.orEmpty()
                            val istekAdi = s.name.ifBlank { "(adsız)" }
                            when {
                                r.isFailure -> satirlar.put(istekAdi, "HATA: ${r.exceptionOrNull()?.javaClass?.simpleName}")
                                listeler.isEmpty() || listeler.all { it.list.isEmpty() } -> satirlar.put(istekAdi, 0)
                                else -> for (l in listeler) {
                                    val ad = l.name.ifBlank { istekAdi }
                                    satirlar.put(ad, l.list.size)
                                    if (l.list.size < 3) continue
                                    val imza = l.list.map { it.url }.sorted().joinToString("|")
                                    imzalar[imza]?.let { onceki -> if (onceki != ad) tekrar.put("$ad = $onceki") } ?: imzalar.put(imza, ad)
                                }
                            }
                        }
                    }
                }
            }
            kayit.put("satirlar", satirlar)
            if (tekrar.length() > 0) kayit.put("tekrar_satirlar", tekrar)
        }
        // Cloudflare doğrulaması isteyen site bilgisayarda (WebView yok) denenemez: bozuk sayılmaz
        val durum = when {
            hata == null -> "CALISIYOR"
            TarayiciGetir.dogrulamali.isNotEmpty() || cloudflareMi(api.mainUrl) -> "DOGRULANAMADI"
            else -> "BOZUK"
        }
        kayit.put("durum", durum).put("hata", hata ?: JSONObject.NULL)
        cikti?.apply { parentFile?.mkdirs(); writeText(kayit.toString(2)) }
        println(kayit.toString(2))
        assertTrue(hata ?: "", durum != "BOZUK")
    }

    /** Kaynak denenirken çözücülerin (app.get) istek attığı sunucular → en iyi cevap (HTTP kodu ya da hata adı). */
    private val denenenSunucular = java.util.concurrent.ConcurrentHashMap<String, String>()

    @Volatile private var gozcuAcik = false

    private fun sunucuGozcusuKur() {
        app.baseClient = app.baseClient.newBuilder().addInterceptor { zincir ->
            if (!gozcuAcik) return@addInterceptor zincir.proceed(zincir.request())
            val host = zincir.request().url.host
            try {
                zincir.proceed(zincir.request()).also { r ->
                    denenenSunucular.merge(host, r.code.toString()) { eski, yeni -> if (eski.startsWith("2")) eski else yeni }
                }
            } catch (e: java.io.IOException) {
                denenenSunucular.putIfAbsent(host, e.javaClass.simpleName)
                throw e
            }
        }.build()
    }

    /** İzlenecek veri: film → dataUrl, dizi → ilk bölüm. */
    private fun oynatmaVerisi(d: LoadResponse): String? = when (d) {
        is MovieLoadResponse    -> d.dataUrl
        is TvSeriesLoadResponse -> d.episodes.firstOrNull()?.data
        is AnimeLoadResponse    -> d.episodes.values.firstOrNull()?.firstOrNull()?.data
        else                    -> null
    }

    /** İlk içerikte kaynak yoksa listedeki ikinci içerik de denenir (tek filmin kaynağı kalkmış olabilir). */
    private suspend fun kaynakDene(api: MainAPI, detay: LoadResponse, liste: List<SearchResponse>): String {
        var son = "YOK"
        val adaylar = listOf<suspend () -> LoadResponse?>({ detay }, { liste.getOrNull(1)?.let { api.load(it.url) } })
        for (al in adaylar) {
            val sonuc = runCatching {
                withTimeout(60_000) {
                    val veri = oynatmaVerisi(al() ?: return@withTimeout "YOK") ?: return@withTimeout "YOK"
                    var link = 0; var altyazi = 0
                    api.loadLinks(veri, false, { altyazi++ }) { link++ }
                    if (link > 0) "OK ($link kaynak, $altyazi altyazı)" else "YOK"
                }
            }.getOrElse { e -> "HATA: ${e.javaClass.simpleName}: ${e.message}".take(150) }
            if (sonuc.startsWith("OK")) return sonuc
            son = sonuc
        }
        return son
    }

    /**
     * Uygulamada Plugin.load() eklentinin kendi çözücülerini (registerExtractorAPI) kaydeder; testte bu çalışmaz.
     * Derlenmiş com.keyiflerolsun sınıfları arasındaki ExtractorApi'ler bulunup listenin başına eklenir.
     */
    private fun eklentiCozuculeriniKaydet(api: MainAPI) {
        val yukleyici = javaClass.classLoader
        val ekli = extractorApis.map { it.javaClass.name }.toMutableSet()
        // Sınıflar klasörde (kotlin-classes) ya da jar'da (classes.jar) olabilir
        val adlar = mutableSetOf<String>()
        fun jarOku(jar: java.util.jar.JarFile) = jar.use { j ->
            j.entries().toList().map { it.name }
                .filter { it.startsWith("com/keyiflerolsun/") && it.count { c -> c == '/' } == 2 }
                .map { it.substringAfterLast('/') }
        }
        // Eklenti sınıfının bulunduğu jar/klasör (jar'da klasör kaydı olmayabilir)
        runCatching { File(api.javaClass.protectionDomain.codeSource.location.toURI()) }.getOrNull()?.let { yer ->
            runCatching {
                if (yer.isFile) jarOku(java.util.jar.JarFile(yer))
                else File(yer, "com/keyiflerolsun").listFiles()?.map { it.name }.orEmpty()
            }.getOrDefault(emptyList()).filter { it.endsWith(".class") && '$' !in it }
                .mapTo(adlar) { "com.keyiflerolsun." + it.removeSuffix(".class") }
        }
        for (kok in yukleyici.getResources("com/keyiflerolsun").toList()) {
            runCatching {
                when (kok.protocol) {
                    "file" -> File(kok.toURI()).listFiles()?.map { it.name }.orEmpty()
                    "jar"  -> jarOku(java.util.jar.JarFile(File(java.net.URI(kok.path.substringBefore("!/")))))  // önbellekteki JarFile kapatılmasın
                    else   -> emptyList()
                }
            }.getOrDefault(emptyList())
                .filter { it.endsWith(".class") && '$' !in it }
                .mapTo(adlar) { "com.keyiflerolsun." + it.removeSuffix(".class") }
        }
        for (ad in adlar) {
                if (ad in ekli) continue
                runCatching {
                    val c = Class.forName(ad, false, yukleyici)
                    if (ExtractorApi::class.java.isAssignableFrom(c) && !java.lang.reflect.Modifier.isAbstract(c.modifiers)) {
                        // Uygulamada da eklentinin çözücüleri listenin SONUNA eklenir (registerExtractorAPI); başa eklemek
                        // uygulamanın kendi çözücüsünün önce seçildiği hataları gizliyordu (23.12.2026)
                        extractorApis.add(c.getDeclaredConstructor().newInstance() as ExtractorApi)
                        ekli += ad
                    }
                }
        }
    }

    /** Site tarayıcı olmayan istemciye Cloudflare doğrulaması mı gösteriyor? (CloudflareKiller bilgisayarda çalışmaz) */
    private fun cloudflareMi(adres: String): Boolean = runCatching {
        runBlocking {
            withTimeout(20_000) {
                val y = EngelAsici.http.get("$adres/", timeout = 15)
                y.code in setOf(403, 503, 429) && (y.text.contains("Just a moment") || y.text.contains("challenge-platform"))
            }
        }
    }.getOrDefault(false)
}

package com.keyiflerolsun

import android.util.Log
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * pichive / dplayer82 oynatıcısının yedek sunucuları (AsyaWatch, Dizilla, DiziPal, DiziPal Orijinal).
 *
 * Film parça parça birkaç sunucuya dağıtılıyor. Biri hata verince sitenin kendi oynatıcısı aynı parçayı ana
 * listede yazan yedekten ister (`#NP-FB:https://sunucu1/f|https://sunucu2/f`) ve hatalı sunucuyu 5 dakika
 * kullanmaz. Uygulamanın oynatıcısı bu satırı bilmediği için film duruyordu (24.12.2026, TV'de: 26. saniyede
 * "429, çok istek"). Burada sitenin yaptığının aynısı yapılır.
 *
 * Kullanım (MainAPI içinde):  override fun getVideoInterceptor(extractorLink: ExtractorLink) = YedekSunucu
 * ! Uygulama eklentiyi bağlantının `source` alanından bulur: source eklentinin adı olmalı, yoksa çağrılmaz.
 */
object YedekSunucu : Interceptor {
    private const val DINLENME = 5 * 60_000L
    private val YEDEK_SATIRI = Regex("""(?m)^#NP-FB:(.+)$""")

    @Volatile private var yedekler = emptyList<String>()     // "https://sunucu/f"
    private val hatali = ConcurrentHashMap<String, Long>()   // sunucu → ne zamana kadar kullanılmayacak

    override fun intercept(chain: Interceptor.Chain): Response {
        val istek = chain.request()
        val sunucu = parcaSunucusu(istek.url) ?: return chain.proceed(istek).also(::yedekleriOku)
        val yol = istek.url.toString().removePrefix(sunucu)
        val simdi = System.currentTimeMillis()
        val hepsi = (listOf(sunucu) + yedekler).distinct()
        // Hepsi hatalıysa her parçada hepsine sormak sınırı uzatır: yalnız dinlenmesi en önce bitecek olana sorulur
        val sira = hepsi.filter { (hatali[it] ?: 0L) < simdi }.ifEmpty { listOf(hepsi.minBy { hatali[it] ?: 0L }) }
        var sonYanit: Response? = null
        var sonHata: IOException? = null
        for (aday in sira) {
            sonYanit?.close()
            sonYanit = null
            try {
                val yanit = chain.proceed(istek.newBuilder().url(aday + yol).build())
                if (yanit.isSuccessful) return yanit
                Log.d("YedekSunucu", "$aday ${yanit.code} verdi, yedeğe geçiliyor")
                sonYanit = yanit
            } catch (e: IOException) {
                if (chain.call().isCanceled()) throw e   // kullanıcı ileri sardı ya da çıktı: sunucunun suçu değil
                Log.d("YedekSunucu", "$aday cevap vermedi (${e.message}), yedeğe geçiliyor")
                sonHata = e
            }
            hatali[aday] = System.currentTimeMillis() + DINLENME
        }
        return sonYanit ?: throw (sonHata ?: IOException("Video sunucularının hiçbiri cevap vermedi"))
    }

    /** Video parçası isteğiyse sunucunun yedekle değişecek kısmı ("https://sunucu/f"), değilse null. */
    private fun parcaSunucusu(url: HttpUrl): String? {
        val kok = yedekler.firstOrNull()?.toHttpUrlOrNull()?.encodedPath ?: return null
        if (!url.encodedPath.startsWith("$kok/")) return null
        return url.toString().substringBefore(url.encodedPath) + kok
    }

    private fun yedekleriOku(yanit: Response) {
        if (!yanit.isSuccessful || yanit.header("Content-Type")?.contains("mpegurl", true) != true) return
        val satir = YEDEK_SATIRI.find(yanit.peekBody(64 * 1024L).string())?.groupValues?.get(1) ?: return
        yedekler = satir.trim().split("|").filter { it.startsWith("https://") }
    }
}

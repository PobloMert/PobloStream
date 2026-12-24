package com.keyiflerolsun

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException

/**
 * Videopark'ın aracı sunucuları (*.workers.dev) aynı adrese bir 200, bir 400/502 veriyor: kalite listeleri ve
 * film parçaları çoğu zaman ilk istekte, bazen ancak birkaç istekte geliyor (24.12.2026). Sitenin oynatıcısı
 * hatada yeniden deniyor, uygulamanınki birkaç denemeden sonra kaynağı bırakıyordu.
 *
 * ! Uygulama eklentiyi bağlantının `source` alanından bulur: source "JetFilmizle" olmalı, yoksa çağrılmaz.
 */
object TekrarDene : Interceptor {
    private const val SURE_MS = 15_000L   // oynatıcının tamponu bu kadar beklemeyi kaldırıyor
    private const val ARA_MS  = 300L

    override fun intercept(chain: Interceptor.Chain): Response {
        val istek = chain.request()
        var yanit = chain.proceed(istek)
        if (!istek.url.host.endsWith(".workers.dev")) return yanit

        val sonAn = System.currentTimeMillis() + SURE_MS
        var deneme = 1
        while ((yanit.code == 400 || yanit.code >= 500) && System.currentTimeMillis() < sonAn) {
            yanit.close()
            try { Thread.sleep(ARA_MS) } catch (e: InterruptedException) { throw InterruptedIOException("Beklerken kesildi") }
            if (chain.call().isCanceled()) throw IOException("İstek iptal edildi")   // kullanıcı ileri sardı ya da çıktı
            yanit = chain.proceed(istek)
            deneme++
        }
        if (deneme > 1) Log.d("JTF", "${istek.url.host} $deneme. denemede ${yanit.code} verdi")
        return yanit
    }
}

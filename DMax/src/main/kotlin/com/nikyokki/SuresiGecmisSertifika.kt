package com.nikyokki

import com.lagradost.cloudstream3.app
import com.lagradost.nicehttp.Requests
import java.security.KeyStore
import java.security.cert.CertPathValidator
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * dmax.com.tr'nin güvenlik sertifikasının süresi 14 Kas 2026'da doldu ve site yenilemedi; ayrıca sunucu
 * zincirin ara sertifikasını göndermiyor. Uygulama bu yüzden bağlantıyı kesiyordu. Burada yalnızca bir
 * dmax.com.tr sertifikası için, eksik ara sertifika GlobalSign'dan alınmış haliyle (aşağıda) eklenir ve
 * süresi geçmişse sertifika yine de kabul edilir:
 * sertifika zinciri, sertifikanın geçerli olduğu son an itibarıyla sistemin güvendiği kök sertifikalara
 * kadar tam doğrulanır; adres (hostname) denetimi OkHttp'de aynen sürer. Başka her hata ve başka her
 * site için varsayılan denetim değişmeden uygulanır. Site sertifikasını yenileyince bu kod devreye girmez.
 */
object SuresiGecmisSertifika {
    private const val ALAN = "dmax.com.tr"

    private val varsayilan: X509TrustManager by lazy {
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    private val guven = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
            varsayilan.checkClientTrusted(chain, authType)

        override fun getAcceptedIssuers(): Array<X509Certificate> = varsayilan.acceptedIssuers

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            try {
                varsayilan.checkServerTrusted(chain, authType)
            } catch (e: CertificateException) {
                if (!yalnizSuresiGecmis(chain)) throw e
            }
        }
    }

    /** Sitenin göndermediği ara sertifika: GlobalSign Atlas R3 OV TLS CA 2026 Q2 (2028'e kadar geçerli),
     *  http://secure.globalsign.com/cacert/gsatlasr3ovtlsca2026q2.crt
     *  SHA-256: 8B:C4:73:66:C0:E8:2A:24:9E:E1:A8:76:98:13:B7:BF:D6:71:8D:25:3D:D6:9A:6C:4B:4B:E7:69:33:62:F1:E9 */
    private val ARA: X509Certificate by lazy {
        CertificateFactory.getInstance("X.509").generateCertificate(ARA_PEM.byteInputStream()) as X509Certificate
    }

    private const val ARA_PEM = """
-----BEGIN CERTIFICATE-----
MIIEkDCCA3igAwIBAgIRAIUVBBljp/BI9bl8t9E8LsUwDQYJKoZIhvcNAQELBQAw
TDEgMB4GA1UECxMXR2xvYmFsU2lnbiBSb290IENBIC0gUjMxEzARBgNVBAoTCkds
b2JhbFNpZ24xEzARBgNVBAMTCkdsb2JhbFNpZ24wHhcNMjYwMTIxMDMwMDQ4WhcN
MjgwMTIxMDAwMDAwWjBYMQswCQYDVQQGEwJCRTEZMBcGA1UEChMQR2xvYmFsU2ln
biBudi1zYTEuMCwGA1UEAxMlR2xvYmFsU2lnbiBBdGxhcyBSMyBPViBUTFMgQ0Eg
MjAyNiBRMjCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAOOmc9ikdLTr
65qXkRqiNpsVm/ktJXtQIYbsos7HHaYviyZKtRLwSKEdUP5BFFCM34/FSDLutlxR
gqpE18MwtEuyeiYpNfhIlYe6T7Ni7lSnRDO5fFUElQ2JoasPFUGnoW2EyHPt0vDq
cLmLeneT2v/BL7EYYaGC5Ilq6oXqlqx6KCNaBbWb6zcgt3EdZi53zRI935UvSpGX
6E/cr+LQklVx+TH5oxGMgt/0chbJvTgMAaR9ZMNgb9C1ipGaWZ80tH5Fsb8TU6d4
Jf1Pvl6hnzJPlJeblVGxpHx0UaAIbGrSdNUZy4YkLHiOZPjKOV3NEWqOZ+r6cPBM
OinO2IuLjkMCAwEAAaOCAV8wggFbMA4GA1UdDwEB/wQEAwIBhjAdBgNVHSUEFjAU
BggrBgEFBQcDAQYIKwYBBQUHAwIwEgYDVR0TAQH/BAgwBgEB/wIBADAdBgNVHQ4E
FgQUkRxtDetU9Y5Vbr0WUCRLgkCuMe8wHwYDVR0jBBgwFoAUj/BLf6guRSSuTVD6
Y5qL3uLdG7wwewYIKwYBBQUHAQEEbzBtMC4GCCsGAQUFBzABhiJodHRwOi8vb2Nz
cDIuZ2xvYmFsc2lnbi5jb20vcm9vdHIzMDsGCCsGAQUFBzAChi9odHRwOi8vc2Vj
dXJlLmdsb2JhbHNpZ24uY29tL2NhY2VydC9yb290LXIzLmNydDA2BgNVHR8ELzAt
MCugKaAnhiVodHRwOi8vY3JsLmdsb2JhbHNpZ24uY29tL3Jvb3QtcjMuY3JsMCEG
A1UdIAQaMBgwCAYGZ4EMAQICMAwGCisGAQQBoDIKAQIwDQYJKoZIhvcNAQELBQAD
ggEBABLrPscDXN3KE4zTGOXzAJthjXJLhuX96kj762BBQbzYLpSAfTrkl5OALccJ
o7IxxzB/aVM3obrfml8t8+zaBRFg4g8OxrRbBQpNBiJJPlYm+Pj4LZHMSvOGGinC
hEej2L0y2NwsNnH4m98xqYFDLc6T3PJspGQRJmfIVQJnlmEAHnBMPi3lP/EiqDJH
74P+5L3GG8eEc8jVo3oJZXgQQuNz+9TKEgH0EGQKPYi0x11ksZnVb/T4lUy7FJqq
FWMu4hCS1m5ges0Np8Z290/jZiGDsbnCTmHNutgwFSRwJCtKTiJ6hI4cw/jodUdy
YobQp2l8RrcOdsRwg9Aakk1OBDk=
-----END CERTIFICATE-----
"""

    /** Sertifika dmax.com.tr'nin ve (gerekirse son geçerli anı itibarıyla) zincir sistem köklerine kadar doğrulanıyor mu? */
    private fun yalnizSuresiGecmis(chain: Array<X509Certificate>): Boolean = runCatching {
        val yaprak = chain.firstOrNull() ?: return false
        val adlar = yaprak.subjectAlternativeNames.orEmpty().mapNotNull { it.getOrNull(1) as? String }
        if (adlar.none { it.removePrefix("*.") == ALAN || it.endsWith(".$ALAN") }) return false
        val kokler = varsayilan.acceptedIssuers.map { TrustAnchor(it, null) }.toSet()
        val zincir = chain.filter { it.subjectX500Principal != it.issuerX500Principal }.toMutableList()
        if (zincir.none { it.subjectX500Principal == ARA.subjectX500Principal }) zincir.add(ARA)
        val yol = CertificateFactory.getInstance("X.509").generateCertPath(zincir)
        val ayar = PKIXParameters(kokler).apply {
            isRevocationEnabled = false
            // Süresi geçmişse sertifikanın geçerli olduğu son an itibarıyla doğrula
            date = minOf(Date(), Date(yaprak.notAfter.time - 60_000))
        }
        CertPathValidator.getInstance("PKIX").validate(yol, ayar)
        true
    }.getOrDefault(false)

    /** Uygulamanın normal istemcisi; yalnızca sertifika denetimi yukarıdaki gibi. EngelAsici'nin bölmeli
     *  soketi kullanılmaz: bu sunucu bölünmüş TLS selamlamasına bağlantıyı kopararak cevap veriyor
     *  ("Connection reset" / "illegal_parameter"); site engelli olmadığı için gerek de yok. */
    val http: Requests by lazy {
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(guven), null) }
        Requests(
            baseClient           = app.baseClient.newBuilder().sslSocketFactory(ssl.socketFactory, guven).build(),
            defaultHeaders       = app.defaultHeaders,
            defaultReferer       = app.defaultReferer,
            defaultData          = app.defaultData,
            defaultCookies       = app.defaultCookies,
            defaultCacheTime     = app.defaultCacheTime,
            defaultCacheTimeUnit = app.defaultCacheTimeUnit,
            defaultTimeOut       = app.defaultTimeOut,
            responseParser       = app.responseParser
        )
    }
}

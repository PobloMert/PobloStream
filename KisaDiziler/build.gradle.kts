version = 2

cloudstream {
    authors     = listOf("Ahmet")
    language    = "tr"
    description = "Kısa diziler (dikey mini diziler): Shortizle, Mini Dizi İzle ve DramaDizim. Türkçe altyazılı ve dublajlı, siteler ücretsiz yayınlıyor."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("TvSeries", "AsianDrama")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/KisaDiziler.png"
}

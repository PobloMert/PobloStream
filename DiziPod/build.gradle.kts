version = 1

cloudstream {
    authors     = listOf("patr0n", "Ahmet")
    language    = "tr"
    description = "DiziPod: yabancı ve Asya dizileri ile filmler, orijinal dilinde Türkçe altyazılı."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("TvSeries", "Movie")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/DiziPod.png"
}

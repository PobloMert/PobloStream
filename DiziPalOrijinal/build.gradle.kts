version = 4

cloudstream {
    authors     = listOf("keyiflerolsun", "muratcesmecioglu", "feroxx", "Ahmet")
    language    = "tr"
    description = "Dizipal Orijinal: yabancı dizi ve filmler. Türkçe ses için oynatıcıda Parçalar > Ses parçaları > Türkçe. Cloudflare doğrulaması uygulama tarafından geçilir."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("TvSeries", "Movie")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/DiziPalOrijinal.png"
}

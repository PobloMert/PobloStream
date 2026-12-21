version = 38

cloudstream {
    authors     = listOf("keyiflerolsun", "muratcesmecioglu", "Ahmet")
    language    = "tr"
    description = "DiziPal (dizipal2334.com): yabancı dizi, film ve anime. Türkçe ses için oynatıcıda Parçalar > Ses parçaları > Türkçe."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("TvSeries", "Movie", "Anime")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/DiziPal.png"
}

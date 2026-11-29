version = 20

cloudstream {
    authors     = listOf("keyiflerolsun", "Ahmet")
    language    = "tr"
    description = "Türk Anime TV - Türkiye'nin Online Anime izleme sitesi."

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("Anime")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/TurkAnime.png"
}
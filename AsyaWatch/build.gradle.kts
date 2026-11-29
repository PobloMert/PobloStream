version = 14

cloudstream {
    authors     = listOf("nikyokki", "Ahmet")
    language    = "tr"
    description = "Asyawatch"

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 1 // will be 3 if unspecified
    tvTypes = listOf("Movie", "TvSeries")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/AsyaWatch.png"
}
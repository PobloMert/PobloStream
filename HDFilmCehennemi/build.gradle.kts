version = 69

cloudstream {
    authors     = listOf("hexated", "keyiflerolsun", "Ahmet")
    language    = "tr"
    description = "Türkiye'nin en hızlı hd film izleme sitesi"

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 0 // 2026-12-23: ana sayfa ve arama çalışıyor, ama site film sayfasını uygulamalara kapatıyor ("Bu uygulama desteklenmiyor", HTTP 403; TV'de denendi). Haftalık test bunu göremez; site izin verirse 1 yap
    tvTypes = listOf("Movie", "TvSeries")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/HDFilmCehennemi.png"
}


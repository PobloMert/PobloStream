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
    status  = 0 // 2026-12-22: ana sayfa ve arama çalışıyor; film sayfası ve oynatıcı Cloudflare doğrulaması istediği için yalnız TV'de denenebilir (haftalık test göremez). TV'de video açılırsa 1 yap
    tvTypes = listOf("Movie", "TvSeries")
    iconUrl = "https://raw.githubusercontent.com/PobloMert/PobloStream/master/assets/ikonlar/HDFilmCehennemi.png"
}


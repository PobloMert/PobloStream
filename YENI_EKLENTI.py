#!/usr/bin/env python3
"""
Yeni eklenti iskeleti: tek komutla klasör, derleme dosyası, Kotlin sınıfları, site adresi,
simge, README satırı ve değişiklik notu hazırlanır. Geriye yalnızca sitenin seçicilerini
(CSS) yazmak kalır.

    python YENI_EKLENTI.py SiteAdi https://site.com
    python YENI_EKLENTI.py SiteAdi https://site.com --tur film --icerik "Film" --aciklama "Site.com filmleri"
    python YENI_EKLENTI.py SiteAdi https://site.com --kuru      # yalnız ne yapılacağını gösterir

Ne yapar:
  SiteAdi/build.gradle.kts                         sürüm 1, durum 3 (beta: çalışınca 1 yapın)
  SiteAdi/src/main/AndroidManifest.xml
  SiteAdi/src/main/kotlin/com/keyiflerolsun/SiteAdi.kt         MainAPI iskeleti (seçiciler en üstte)
  SiteAdi/src/main/kotlin/com/keyiflerolsun/SiteAdiPlugin.kt   AlanAdi + ayar ekranı bağlı
  domains.json            "SiteAdi": "https://site.com" (alfabetik sıraya)
  assets/ikonlar/SiteAdi.png    sitenin en büyük simgesi (bulunamazsa uyarır)
  README.md               eklenti tablosuna satır (🆕)
  DEGISIKLIKLER.md        bugünün başlığı altına "- **SiteAdi** v1: yeni eklenti …"

Var olan klasörün üzerine yazmaz. Değiştirdiği dosyaların önceki hâlini _yedekler/ klasörüne
"<dosya>.dosya_yedek_YYYYAAGG" olarak kopyalar.

Sonra:
  1. SiteAdi.kt içindeki SECICI_* değerlerini sitenin HTML'ine göre düzenleyin (TODO yazan yerler).
  2. Test:  ./gradlew :SiteAdi:testDebugUnitTest   (Türkçe karakterli yolda değil, ASCII bir kopyada; bkz. HAFTALIK_TEST.ps1)
  3. Çalışınca build.gradle.kts'de status = 1 yapın.
"""
import argparse
import datetime
import io
import json
import pathlib
import re
import shutil
import sys
import urllib.parse
import urllib.request

KOK = pathlib.Path(__file__).resolve().parent
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0 Safari/537.36"
REPO = "https://raw.githubusercontent.com/PobloMert/PobloStream/master"

TURLER = {
    # --tur: (tvTypes, kart türü, load yanıtı)
    "dizi": ('listOf("TvSeries")', "TvType.TvSeries"),
    "film": ('listOf("Movie")', "TvType.Movie"),
    "anime": ('listOf("Anime")', "TvType.Anime"),
    "asya": ('listOf("AsianDrama")', "TvType.AsianDrama"),
    "belgesel": ('listOf("Documentary")', "TvType.Documentary"),
}

GRADLE = """version = 1

cloudstream {{
    authors     = listOf("Ahmet")
    language    = "tr"
    description = "{aciklama}"

    /**
     * Status int as the following:
     * 0: Down
     * 1: Ok
     * 2: Slow
     * 3: Beta only
    **/
    status  = 3 // TODO: eklenti çalışınca 1 yapın
    tvTypes = {tv_types}
    iconUrl = "{repo}/assets/ikonlar/{ad}.png"
}}
"""

PLUGIN = """package com.keyiflerolsun

import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin
import android.content.Context

@CloudstreamPlugin
class {ad}Plugin: Plugin() {{
    override fun load(context: Context) {{
        AlanAdi.kur(context)
        openSettings = {{ AlanAdi.ayarEkrani(it, "{ad}") }} // eklenti ayarı: site adresini elle değiştirme
        registerMainAPI({ad}())
    }}
}}
"""

ANA = '''package com.keyiflerolsun

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * {ad} ({site}). YENI_EKLENTI.py ile oluşturuldu ({tarih}).
 *
 * Doldurulacak yerler "TODO" ile işaretli: önce en üstteki seçicileri sitenin HTML'ine göre yazın;
 * çoğu sitede başka bir şeye dokunmak gerekmez.
 *  - İstekler EngelAsici.http ile yapılır (DNS engeli ve SNI engeli VPN'siz aşılır).
 *  - Site Cloudflare doğrulaması gösteriyorsa sayfayı TarayiciGetir ile alın
 *    (örnek: DiziBox.kt). Sitenin kendi korumasını atlatmaya çalışmayın.
 *  - Site adresi domains.json'dan okunur; adres değişince yalnız o dosya güncellenir.
 */
class {ad} : MainAPI() {{
    override var mainUrl              = AlanAdi.al("{ad}", "{site}")
    override var name                 = "{ad}"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf({tv_type})

    // ─────────── TODO: sitenin seçicileri ───────────
    /** Liste sayfasındaki her içerik kartı (ana sayfa, kategori, arama). */
    private val SECICI_KART      = "article, div.movie-box, div.item"
    /** Kartın içindeki başlık ve bağlantı. */
    private val SECICI_BASLIK    = "h2, h3, .title"
    private val SECICI_LINK      = "a[href]"
    /** Detay sayfası. */
    private val SECICI_AD        = "h1"
    private val SECICI_ACIKLAMA  = "div.description p, div.summary p"
    private val SECICI_BOLUM     = "div.episodes a[href]"   // dizi değilse kullanılmaz
    /** Bölüm/film sayfasındaki oynatıcı(lar). */
    private val SECICI_OYNATICI  = "iframe[src], iframe[data-src]"
    /** Arama adresi (%s = aranan kelime). */
    private val ARAMA_ADRESI     = "$mainUrl/?s=%s"
    // ────────────────────────────────────────────────

    // TODO: ana sayfa rafları (adres → başlık). Sayfa numarası için adresin sonuna "page/N" eklenir.
    override val mainPage = mainPageOf(
        "$mainUrl/"                  to "Son Eklenenler",
    )

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {{
        val url = if (page > 1) "${{request.data.trimEnd('/')}}/page/$page/" else request.data
        val doc = EngelAsici.http.get(url).document
        val liste = doc.select(SECICI_KART).mapNotNull {{ it.kart() }}
        return newHomePageResponse(request.name, liste, hasNext = liste.isNotEmpty())
    }}

    override suspend fun search(query: String): List<SearchResponse> {{
        val doc = EngelAsici.http.get(ARAMA_ADRESI.format(java.net.URLEncoder.encode(query, "UTF-8"))).document
        return doc.select(SECICI_KART).mapNotNull {{ it.kart() }}
    }}

    private fun Element.kart(): SearchResponse? {{
        val link = selectFirst(SECICI_LINK)?.attr("abs:href")?.takeIf {{ it.isNotBlank() }} ?: return null
        val ad = selectFirst(SECICI_BASLIK)?.text()?.trim()?.takeIf {{ it.isNotBlank() }}
            ?: selectFirst("img")?.attr("alt")?.trim()?.takeIf {{ it.isNotBlank() }} ?: return null
        return newMovieSearchResponse(ad, link, {tv_type}) {{
            posterUrl = afis(this@kart)
        }}
    }}

    /** img'de tembel yükleme (data-src) ya da srcset olabilir. */
    private fun afis(e: Element): String? = e.selectFirst("img")?.let {{ img ->
        listOf("data-src", "data-lazy-src", "src").map {{ img.attr("abs:$it") }}.firstOrNull {{ it.startsWith("http") }}
    }}

    override suspend fun load(url: String): LoadResponse? {{
        val doc = EngelAsici.http.get(url).document
        val ad = doc.selectFirst(SECICI_AD)?.text()?.trim() ?: return null
        val afisUrl = doc.selectFirst("meta[property=og:image]")?.attr("content")
        val aciklama = doc.select(SECICI_ACIKLAMA).joinToString("\\n\\n") {{ it.text() }}.ifBlank {{
            doc.selectFirst("meta[name=description]")?.attr("content")
        }}
        val bolumler = doc.select(SECICI_BOLUM).mapIndexed {{ i, a ->
            newEpisode(a.attr("abs:href")) {{
                name = a.text().trim().ifBlank {{ null }}
                episode = Regex("""(\\d+)\\.?\\s*[Bb]ölüm""").find(a.text())?.groupValues?.get(1)?.toIntOrNull() ?: (i + 1)
            }}
        }}
        // Bölüm listesi yoksa film gibi davranılır: oynatıcı bu sayfada
        return if (bolumler.isNotEmpty()) newTvSeriesLoadResponse(ad, url, TvType.TvSeries, bolumler) {{
            posterUrl = afisUrl; plot = aciklama
        }} else newMovieLoadResponse(ad, url, {tv_type}, url) {{
            posterUrl = afisUrl; plot = aciklama
        }}
    }}

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {{
        val doc = EngelAsici.http.get(data).document
        var bulundu = false
        // TODO: site oynatıcıyı iframe yerine bir API ya da JS değişkeniyle veriyorsa burayı değiştirin
        for (iframe in doc.select(SECICI_OYNATICI)) {{
            val src = iframe.attr("abs:src").ifBlank {{ iframe.attr("abs:data-src") }}.takeIf {{ it.startsWith("http") }} ?: continue
            bulundu = loadExtractor(src, "$mainUrl/", subtitleCallback, callback) || bulundu
        }}
        return bulundu
    }}
}}
'''


def yedekle(dosya: pathlib.Path, kuru: bool):
    if kuru or not dosya.exists():
        return
    hedef_klasor = KOK / "_yedekler"
    hedef_klasor.mkdir(exist_ok=True)
    gun = datetime.date.today().strftime("%Y%m%d")
    hedef = hedef_klasor / f"{dosya.name}.dosya_yedek_{gun}"
    n = 2
    while hedef.exists():
        hedef = hedef_klasor / f"{dosya.name}.dosya_yedek{n}_{gun}"
        n += 1
    shutil.copy2(dosya, hedef)


def yaz(dosya: pathlib.Path, metin: str, kuru: bool):
    print(("  (kuru) " if kuru else "  ") + str(dosya.relative_to(KOK)))
    if not kuru:
        dosya.parent.mkdir(parents=True, exist_ok=True)
        dosya.write_text(metin, encoding="utf-8", newline="\n")


def simge_bul(site: str):
    """Sitenin en büyük simgesi (PIL.Image) ve adresi; bulunamazsa (None, None)."""
    try:
        from PIL import Image
    except ImportError:
        print("  ! Pillow kurulu değil (pip install pillow); simge atlandı")
        return None, None

    def al(url, n=3_000_000):
        r = urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=15)
        return r.read(n), r.geturl()

    adaylar = []
    try:
        html, son = al(site + "/", 600_000)
        for tag in re.findall(r"<link[^>]+>", html.decode("utf-8", "replace"), re.I):
            rel = (re.search(r'rel=["\']([^"\']+)', tag, re.I) or [None, ""])[1].lower()
            href = (re.search(r'href=["\']([^"\']+)', tag, re.I) or [None, None])[1]
            if "icon" not in rel or not href or href.startswith("data:"):
                continue
            boyut = re.search(r'sizes=["\'](\d+)x', tag, re.I)
            adaylar.append((int(boyut.group(1)) if boyut else (180 if "apple" in rel else 32), urllib.parse.urljoin(son, href)))
    except Exception as e:
        print(f"  ! ana sayfa açılamadı ({e}); yaygın simge adresleri deneniyor")
    adaylar += [(180, site + "/apple-touch-icon.png"), (48, site + "/favicon.ico")]

    en_iyi = (None, None)
    for _, url in sorted(adaylar, reverse=True):
        try:
            im = Image.open(io.BytesIO(al(url)[0]))
            if im.format == "ICO":
                im = im.ico.getimage(sorted(im.ico.sizes())[-1])
            im.load()
        except Exception:
            continue
        if min(im.size) >= 16 and (en_iyi[0] is None or min(im.size) > min(en_iyi[0].size)):
            en_iyi = (im, url)
        if min(im.size) >= 180:
            break
    return en_iyi


def simge_kaydet(im, dosya: pathlib.Path):
    from PIL import Image
    kaynak = min(im.size)
    im = im.convert("RGBA")
    if kaynak < 64:  # küçük simge: bulanıklaştırmadan büyüt
        im = im.resize((64, 64), Image.NEAREST)
    else:
        boyut = min(256, max(im.size))
        if im.size != (boyut, boyut):
            im = im.resize((boyut, boyut), Image.LANCZOS)
    dosya.parent.mkdir(parents=True, exist_ok=True)
    im.save(dosya)


def main():
    ap = argparse.ArgumentParser(description="Yeni eklenti iskeleti oluşturur.")
    ap.add_argument("ad", help="Eklenti/klasör adı (ör. DiziGom); harf ve rakam")
    ap.add_argument("site", help="Sitenin adresi (ör. https://dizigom.tv)")
    ap.add_argument("--tur", choices=sorted(TURLER), default="dizi", help="içerik türü (varsayılan: dizi)")
    ap.add_argument("--icerik", help="README tablosundaki 'İçerik' sütunu (varsayılan: türden)")
    ap.add_argument("--aciklama", help="CloudStream'deki eklenti açıklaması")
    ap.add_argument("--kuru", action="store_true", help="hiçbir dosyaya yazmadan ne yapılacağını göster")
    a = ap.parse_args()

    if not re.fullmatch(r"[A-Z][A-Za-z0-9]{1,40}", a.ad):
        sys.exit("Ad büyük harfle başlamalı ve yalnız harf/rakam içermeli (ör. DiziGom).")
    site = a.site.strip().rstrip("/")
    if not site.startswith("http"):
        site = "https://" + site
    host = urllib.parse.urlsplit(site).hostname
    if not host:
        sys.exit(f"Geçersiz adres: {a.site}")

    klasor = KOK / a.ad
    if klasor.exists():
        sys.exit(f"{a.ad}/ klasörü zaten var; üzerine yazılmaz.")
    alanlar_dosya = KOK / "domains.json"
    alanlar = json.loads(alanlar_dosya.read_text(encoding="utf-8"))
    if any(k.lower() == a.ad.lower() for k in alanlar):
        sys.exit(f"domains.json'da '{a.ad}' zaten var.")

    tv_types, tv_type = TURLER[a.tur]
    icerik = a.icerik or {"dizi": "Dizi", "film": "Film", "anime": "Anime", "asya": "Asya dizileri", "belgesel": "Belgesel"}[a.tur]
    aciklama = (a.aciklama or f"{host.removeprefix('www.')} — {icerik.lower()}").replace('"', "'")
    bugun = datetime.date.today()
    print(f"Yeni eklenti: {a.ad}  ({site}, tür: {a.tur})")

    # 1) Eklenti dosyaları
    kotlin = klasor / "src/main/kotlin/com/keyiflerolsun"
    yaz(klasor / "build.gradle.kts", GRADLE.format(ad=a.ad, aciklama=aciklama, tv_types=tv_types, repo=REPO), a.kuru)
    yaz(klasor / "src/main/AndroidManifest.xml", '<?xml version="1.0" encoding="utf-8"?>\n<manifest />', a.kuru)
    yaz(kotlin / f"{a.ad}Plugin.kt", PLUGIN.format(ad=a.ad), a.kuru)
    yaz(kotlin / f"{a.ad}.kt", ANA.format(ad=a.ad, site=site, tv_type=tv_type, tarih=bugun.isoformat()), a.kuru)

    # 2) domains.json (alfabetik)
    alanlar[a.ad] = site
    alanlar = dict(sorted(alanlar.items(), key=lambda kv: kv[0].lower()))
    yedekle(alanlar_dosya, a.kuru)
    yaz(alanlar_dosya, json.dumps(alanlar, indent=2, ensure_ascii=False) + "\n", a.kuru)

    # 3) Simge
    simge = KOK / "assets/ikonlar" / f"{a.ad}.png"
    im, kaynak = simge_bul(site)
    if im is None:
        print(f"  ! simge bulunamadı: {simge.relative_to(KOK)} dosyasını elle ekleyin")
    else:
        print(("  (kuru) " if a.kuru else "  ") + f"{simge.relative_to(KOK)}  ({min(im.size)} px, {kaynak})")
        if not a.kuru:
            simge_kaydet(im, simge)

    # 4) README tablosu (alfabetik)
    readme = KOK / "README.md"
    metin = readme.read_text(encoding="utf-8")
    satirlar = metin.split("\n")
    tablo = [i for i, s in enumerate(satirlar) if re.match(r"^\| [A-Za-z]", s) and not s.startswith("| Eklenti")]
    if tablo:
        yeni = f"| {a.ad} 🆕 | {icerik} | {host.removeprefix('www.')} |"
        yer = next((i for i in tablo if satirlar[i][2:].split(" ")[0].lower() > a.ad.lower()), tablo[-1] + 1)
        satirlar.insert(yer, yeni)
        yedekle(readme, a.kuru)
        yaz(readme, "\n".join(satirlar), a.kuru)
    else:
        print("  ! README'de eklenti tablosu bulunamadı; satırı elle ekleyin")

    # 5) DEGISIKLIKLER.md: bugünün başlığı altına
    notlar = KOK / "DEGISIKLIKLER.md"
    metin = notlar.read_text(encoding="utf-8")
    baslik = f"## {bugun.isoformat()}"
    satir = f"- **{a.ad}** v1: yeni eklenti ({host.removeprefix('www.')})."
    if baslik + "\n\n**Yeni**\n" in metin:  # bugünün "Yeni" grubu varsa en üstüne
        metin = metin.replace(baslik + "\n\n**Yeni**\n", f"{baslik}\n\n**Yeni**\n{satir}\n", 1)
    elif baslik in metin:
        metin = metin.replace(baslik + "\n\n", f"{baslik}\n\n**Yeni**\n{satir}\n\n", 1)
    else:
        ilk = metin.find("\n## ")
        metin = metin[:ilk + 1] + f"{baslik}\n\n**Yeni**\n{satir}\n\n" + metin[ilk + 1:] if ilk >= 0 else metin + f"\n{baslik}\n\n{satir}\n"
    yedekle(notlar, a.kuru)
    yaz(notlar, metin, a.kuru)

    print(f"""
Bitti. Sırada:
  1. {a.ad}/src/main/kotlin/com/keyiflerolsun/{a.ad}.kt içindeki TODO'ları (seçiciler, raflar) doldurun.
  2. Test (ASCII bir kopyada):  ./gradlew :{a.ad}:testDebugUnitTest
  3. Çalışınca {a.ad}/build.gradle.kts içinde status = 1 yapın.""" + ("\n(kuru çalıştırma: hiçbir dosya değişmedi)" if a.kuru else ""))


if __name__ == "__main__":
    main()

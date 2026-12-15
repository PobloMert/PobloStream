#!/usr/bin/env python3
"""
Eklenti testinin (_test/EklentiTesti.kt) sonuçlarını toplar ve eklenti durumlarını günceller.

Önce testleri çalıştırın:
    ./gradlew testDebugUnitTest --continue          (tek eklenti: ./gradlew :DiziBox:testDebugUnitTest)
Sonra:
    python EKLENTI_TESTI.py                 # tablo
    python EKLENTI_TESTI.py --durum         # build.gradle.kts'deki status'u sonuca göre değiştir
    python EKLENTI_TESTI.py --rapor r.md    # markdown rapor (GitHub Actions PR gövdesi)

--durum: BOZUK → status = 0 (CloudStream "çalışmıyor" gösterir), status 0 iken yeniden CALISIYOR → 1.
DOGRULANAMADI (Cloudflare; bilgisayarda WebView yok) ve sonucu olmayan eklentilere dokunulmaz.

! Klasör yolunda Türkçe karakter (ör. "Masaüstü") varsa Gradle testi sınıfı bulamıyor; testi
  ASCII bir yolda çalıştırın. GitHub Actions'ta sorun yok.
"""
import argparse
import json
import os
import pathlib
import re

KOK = pathlib.Path(__file__).resolve().parent
DURUM_RE = re.compile(r"^(\s*status\s*=\s*)(\d)", re.M)


def sonuclar(kaynak=None):
    """Test sonuçları; [kaynak] verilirse oradaki kopyanın build klasörlerinden okunur
    (klasör yolunda Türkçe karakter olunca testler ASCII bir kopyada çalıştırılıyor)."""
    for f in sorted(pathlib.Path(kaynak or KOK).glob("*/build/eklenti_testi.json")):
        try:
            yield json.loads(f.read_text(encoding="utf-8"))
        except ValueError:
            pass


# Bilgisayardan/yurt dışından açılınca 200 dönüp video vermeyen sunucular (TV'de Türkiye'den çalışıyor)
BILGISAYARDA_VIDEO_VERMEYEN = ("ok.ru", "odnoklassniki.ru", "vidmoly")
# Kaynak ararken istenen ama video sunucusu olmayan adresler (sonucu etkilemez)
SITE_DISI_YARDIMCI = ("cloudflare-dns.com", "dns.google", "jsdelivr.net", "githubusercontent.com")


def kaynak_sinifi(kaynak, sunucular):
    """Kaynak gelmemesinin sebebi: ("denenemedi", açıklama) eklenti hatası sayılmaz; ("ariza", açıklama) incelenmeli.

    - Test ortamında eksik kütüphane (NoClassDefFoundError): uygulamada var, testte yok.
    - Video sunucuları istek aldı ama hiçbiri 2xx vermedi (403, 451, zaman aşımı...): sunucu bilgisayara ya da
      yurt dışına kapalı (OK.ru, Vidmoly gibi); TV'de denenmeli.
    - Hiç sunucuya gidilmediyse (oynatıcı bulunamadı) ya da sunucu 2xx verip bağlantı çıkmadıysa: gerçek arıza olabilir.
    """
    k = str(kaynak)
    if "NoClassDefFoundError" in k or "ClassNotFoundException" in k:
        return "denenemedi", "test ortamında kütüphane eksik (uygulamada var)"
    sunucular = {h: c for h, c in (sunucular or {}).items() if not h.endswith(SITE_DISI_YARDIMCI)}
    bilinen = [h for h in sunucular if any(b in h for b in BILGISAYARDA_VIDEO_VERMEYEN)]
    if bilinen and not any(str(c).startswith("2") for h, c in sunucular.items() if h not in bilinen):
        return "denenemedi", f"{', '.join(bilinen[:3])} bilgisayardan video vermiyor (TV'de çalışıyor)"
    if sunucular and not any(str(c).startswith("2") for c in sunucular.values()):
        ozet = ", ".join(f"{h}: {c}" for h, c in list(sunucular.items())[:4])
        return "denenemedi", f"video sunucusu bilgisayardan cevap vermedi ({ozet})"
    if not sunucular:
        return "ariza", "oynatıcı bulunamadı ya da çözücüsü yok (hiç video sunucusuna gidilmedi)"
    ozet = ", ".join(f"{h}: {c}" for h, c in list(sunucular.items())[:4])
    return "ariza", f"sunucu cevap verdi ama bağlantı çıkmadı ({ozet})"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--durum", action="store_true", help="build.gradle.kts status değerini güncelle")
    ap.add_argument("--rapor", help="markdown rapor dosyası")
    ap.add_argument("--sonuclar", help="test sonuçlarının bulunduğu kopya klasör (varsayılan: bu depo)")
    a = ap.parse_args()

    satirlar, degisen, arama_sorun, kanal_sorun, kaynak_sorun, kaynak_denenemedi = [], [], [], [], [], []
    satir_sorun = []
    for s in sonuclar(a.sonuclar):
        ad, durum = s.get("eklenti"), s.get("durum")
        g = KOK / ad / "build.gradle.kts"
        metin = g.read_text(encoding="utf-8") if g.exists() else ""
        m = DURUM_RE.search(metin)
        eski = int(m.group(2)) if m else None
        yeni = eski
        if durum == "BOZUK" and eski not in (0, None):
            yeni = 0
        elif durum == "CALISIYOR" and eski == 0:
            yeni = 1
        if a.durum and m and yeni != eski:
            g.write_text(metin[:m.start(2)] + str(yeni) + metin[m.end(2):], encoding="utf-8", newline="\n")
        if yeni != eski:
            degisen.append((ad, eski, yeni))
        ayrinti = s.get("hata") or f"{s.get('liste', '?')} içerik ({s.get('bolum', '')}), detay: {s.get('detay', '')}"
        arama = s.get("arama", "-")
        kaynak = s.get("kaynak", "-")
        satirlar.append((ad, durum, s.get("adres", ""), str(ayrinti).replace("|", "/")[:160], str(arama).replace("|", "/"),
                         str(kaynak).replace("|", "/")))
        if durum == "CALISIYOR" and str(kaynak).startswith(("YOK", "HATA")):
            sinif, neden = kaynak_sinifi(kaynak, s.get("sunucular"))
            (kaynak_denenemedi if sinif == "denenemedi" else kaynak_sorun).append((ad, s.get("ilk", ""), neden))
            kaynak = f"{kaynak} ({'DENENEMEDİ' if sinif == 'denenemedi' else 'ARIZA?'})"
        for kanal, sonuc in (s.get("kanallar") or {}).items():
            if sonuc != "OK":
                kanal_sorun.append((ad, kanal, sonuc))
        if durum == "CALISIYOR":
            bos = [ad_ for ad_, n in (s.get("satirlar") or {}).items() if n == 0 or str(n).startswith("HATA")]
            if bos:
                satir_sorun.append((ad, "boş / hatalı", ", ".join(f"{b} ({s['satirlar'][b]})" for b in bos)))
            if s.get("tekrar_satirlar"):
                satir_sorun.append((ad, "aynı içerik", "; ".join(s["tekrar_satirlar"])))
        if str(arama).startswith(("BOS", "HATA")):
            arama_sorun.append((ad, s.get("arama_sorgu", ""), arama))
        print(f"{ad:20} {durum:14} arama={arama:12} kaynak={kaynak:28} {ayrinti}")

    if a.rapor:
        r = []
        if os.environ.get("GITHUB_ACTIONS"):
            r += ["> ⚠️ Bu test GitHub'ın yurt dışındaki sunucusunda çalıştı. Birçok site (ve TRT yayını) yurt dışından "
                  "gelen bağlantıya boş sayfa/hata veriyor; **BOZUK görünen eklentiler Türkiye'de çalışıyor olabilir.** "
                  "Eklenti durumları burada değiştirilmez; Türkiye'den `python EKLENTI_TESTI.py --durum` ile yapılır.", ""]
        if degisen:
            baslik = "## Durumu değişen eklentiler" if a.durum else "## Durum önerisi (uygulanmadı)"
            r += [baslik, "", "| Eklenti | Önce | Sonra |", "|---|---|---|"]
            r += [f"| {ad} | {e} | {y} {'(çalışmıyor)' if y == 0 else '(çalışıyor)'} |" for ad, e, y in degisen]
            r += ["", "`status = 0` olan eklenti CloudStream'de \"çalışmıyor\" olarak görünür. Düzeltince test bir sonraki hafta 1'e geri alır.", ""]
        if kanal_sorun:
            r += ["## Açılmayan canlı kanallar", "", "| Eklenti | Kanal | Sonuç |", "|---|---|---|"]
            r += [f"| {ad} | {k} | {str(sn).replace('|', '/')} |" for ad, k, sn in kanal_sorun]
            r += ["", "Kanalın yayın adresi değişmiş olabilir; ilgili JSON'u (ör. SporTV/spor_tv_kanallar.json) düzeltin.", ""]
        if arama_sorun:
            r += ["## Araması sonuç vermeyenler", "", "| Eklenti | Sorgu | Sonuç |", "|---|---|---|"]
            r += [f"| {ad} | `{q}` | {a} |" for ad, q, a in arama_sorun]
            r += ["", "Arama bozuk olsa da eklenti \"çalışmıyor\" sayılmaz; seçicileri elle kontrol edin.", ""]
        if satir_sorun:
            r += ["## Ana sayfada boş ya da tekrarlı satırlar", "", "| Eklenti | Sorun | Satırlar |", "|---|---|---|"]
            r += [f"| {ad} | {t} | {str(x).replace('|', '/')} |" for ad, t, x in satir_sorun]
            r += ["", "Eklenti çalışıyor ama bu satırlar boş geliyor ya da başka bir satırla aynı içeriği gösteriyor; "
                  "kategori adresi değişmiş olabilir.", ""]
        if kaynak_sorun:
            r += ["## Video kaynağı gelmeyenler", "", "| Eklenti | İçerik | Sonuç |", "|---|---|---|"]
            r += [f"| {ad} | {i} | {str(k).replace('|', '/')} |" for ad, i, k in kaynak_sorun]
            r += ["", "Sayfa açılıyor ama oynatıcı kaynağı gelmiyor; site oynatıcısını değiştirmiş olabilir. İncelenmeli.", ""]
        if kaynak_denenemedi:
            r += ["## Kaynağı testte denenemeyenler (arıza sayılmaz)", "", "| Eklenti | İçerik | Sebep |", "|---|---|---|"]
            r += [f"| {ad} | {i} | {str(k).replace('|', '/')} |" for ad, i, k in kaynak_denenemedi]
            r += ["", "Video sunucusu bilgisayara/yurt dışına kapalı ya da test ortamında bir kütüphane yok; TV'de deneyin.", ""]
        r += ["## Test sonuçları", "", "| Eklenti | Durum | Arama | Kaynak | Adres | Ayrıntı |", "|---|---|---|---|---|---|"]
        r += [f"| {ad} | {d} | {ar} | {kn} | `{adr}` | {ay} |" for ad, d, adr, ay, ar, kn in satirlar]
        r += ["", "Test her eklentide ana sayfadan liste çeker, ilk içeriğin detay sayfasını açar (dizide bölüm listesi boşsa BOZUK) "
              "ve film/bölümün video kaynaklarını dener (Kaynak sütunu). "
              "DOGRULANAMADI: site Cloudflare doğrulaması istiyor, tarayıcısız test edilemedi (bozuk sayılmaz)."]
        pathlib.Path(a.rapor).write_text("\n".join(r) + "\n", encoding="utf-8")

    cikti = os.environ.get("GITHUB_OUTPUT")
    if cikti:
        with open(cikti, "a", encoding="utf-8") as f:
            f.write(f"degisti={1 if degisen else 0}\n")
    for ad, i, k in kaynak_sorun:
        print(f"  kaynak gelmeyen (incelenmeli): {ad} / {i}: {k}")
    for ad, i, k in kaynak_denenemedi:
        print(f"  kaynak denenemedi (arıza değil): {ad} / {i}: {k}")
    for ad, t, x in satir_sorun:
        print(f"  ana sayfa satırı ({t}): {ad}: {x}")
    for ad, k, sn in kanal_sorun:
        print(f"  açılmayan kanal: {ad} / {k}: {sn}")
    print(f"\n{len(satirlar)} eklenti, durumu değişen: {len(degisen)}")


if __name__ == "__main__":
    main()

# 📝 Değişiklikler

Eklentilerde kullanıcının fark edeceği değişiklikler. En yenisi en üstte.
Yeni bir sürüm çıkarınca buraya kısa bir satır ekleyin: `- **Eklenti** vN: ne değişti`.

## 31.12.2026 - DMax ve TLCtr kaldirildi

- dmax.com.tr ve tlctv.com.tr kalici olarak wbd.com kurumsal sayfasina yonlendiriyor; eklentiler silindi (gerekirse git gecmisinden geri alinir).

## 2026-12-31

**Düzeltme**
- **DiziPal**: arama ve oynatma düzeldi. Site yeni adrese geçmiş (dizipal2339.com → dizipal2340.com); eklenti eski adrese arama yaptığı için sonuç boş dönüyor ("Harry" araması boştu), bölümün video kaynağı da gelmiyordu. Eklenti artık sitenin yönlendirdiği güncel adresi kullanıyor (canlı test: arama 14 sonuç, kaynak 1 video + 2 altyazı).
- **DiziBox**: arama düzeldi. Sitenin kendi arama sayfası Cloudflare'de hata (520) veriyordu; eklenti artık sitenin canlı arama servisini kullanıyor.
- **KultFilmler**: boş kalan "Polisiye" ve "Politik" satırları kaldırıldı (site bu iki kategoriyi kaldırdı, adresleri 404).
- **DMax, TLCtr**: siteleri kapatıldı (dmax.com.tr ve tlctv.com.tr artık Warner Bros. Discovery'nin kurumsal sayfasına yönlendiriyor); eklentiler "çalışmıyor" olarak işaretlendi. Kanalların web sitesi geri açılırsa haftalık test otomatik geri açar.
- **Site adresleri**: otomatik denetimin bulduğu yeni adresler master'a alındı (DiziPal dizipal2339.com, DiziPal Orijinal dizipal1615.com).

## 2026-12-24

**Düzeltme**
- **DiziPal, DiziPal Orijinal, AsyaWatch, Dizilla**: film ya da bölüm oynarken yarıda kalmıyor. Video sunucusu arka arkaya çok istek alınca bir süre cevap vermiyordu (DiziPal'de bir film 26. saniyede durdu). Eklenti artık böyle bir durumda sitenin kendi oynatıcısı gibi yedek sunucuya geçiyor.
- **TurkAnime**: Google Drive, Uqload ve Mp4Upload kaynakları da açılıyor. Black Clover ve Tokyo Revengers'ın bazı yeni bölümleri yalnız Google Drive'da olduğu için hiç açılmıyordu. Kaynağı çok olan bölümler (ör. Dr. Stone 1) 50 saniyede bile yüklenmiyordu; artık ilk kaynak birkaç saniyede geliyor.
- **JetFilmizle**: bazı film ve diziler açılmıyor ya da oynarken hata veriyordu. Site, Videopark kaynaklarında bozuk adresler de veriyor; eklenti adresi oynatmadan önce yokluyor ve sağlam olanı seçiyor.
- **CizgiMax**: StreamRuby'nin yeni adresindeki bölümler açılıyor (ör. Tiny Toons Looniversity 1. sezon 20. bölüm).

## 2026-12-23

**Düzeltme: açılmayan videolar**
- **RareFilmm, TurkAnime, CizgiMax** ve ok.ru kullanan diğer eklentiler: ok.ru videoları yeniden açılıyor.
- **TurkAnime** ve Mail.ru kullanan diğer eklentiler: Mail.ru videoları yeniden açılıyor.
- **DiziKorea** ve Vidmoly kullanan diğer eklentiler: Vidmoly videoları yeniden açılıyor.
- **BelgeselX**: videolar yeniden açılıyor.
- **FullHDFilmizlesene**: altyazı listesi olmayan filmler de açılıyor (ör. Avengers: Infinity War).
- **JetFilmizle**: diziler yeniden açılıyor; Apollo ve Gold oynatıcıları da destekleniyor.
- **TvDiziler, DDizi**: MasterChef, Tuzlu Kahve ve Anne Yarısı gibi programlar yeniden açılıyor. TvDiziler'de videosu YouTube'da olan diziler (ör. Kusursuz Kiracı) da takılmadan oynuyor.
- **CizgiMax**: ok.ru kaynakları yanlış adrese gidiyordu.
- **DMax**: TV'de de açılıyor. Android, eklentinin içindeki sertifikayı okuyamadığı için bilgisayarda çalışan düzeltme TV'de işe yaramıyordu.
- **AsyaWatch, Dizilla**: sitelerin oynatıcısı 23 Aralık'ta değişince videolar açılmaz olmuştu, düzeltildi.
- **DMax, TLCtr**: bölüm ve sezon numarası aynı olan sezonlarda (ör. Hurda Avcıları 20. sezon) bölümler yanlış adrese gidip açılmıyordu.
- **RareFilmm** ve ok.ru kullanan diğer eklentiler: film birkaç saniyede başlıyor; TV'de 26 saniye bekletiyordu.

**Düzeltme: afişler ve bilgiler**
- **FullHDFilmizlesene**: kartlarda ve film sayfasında afiş var.
- **DDizi**: ilk iki satırda afiş var; dizi adıyla bölüm numarası artık bitişik değil. Adı sayıyla başlayan diziler (ör. 20 Dakika) sayısını kaybetmiyor.
- **Dizilla**: detay sayfasında başka bir dizinin afişi ve konusu çıkmıyor.
- **AsyaWatch**: filmlerde doğru yıl yazıyor (hep 2026 yazıyordu).
- **DiziKorea**: detay sayfasında konu ve yıl var.
- **BelgeselX**: detay sayfasında konu var.
- **DiziBox**: "Dizi Arşivi" satırında ve aramada dizi adları boş çıkıyordu.
- **DiziPal**: ana sayfada arada bir boş kalan satır (ör. Komedi Filmleri) yeniden isteniyor.
- **TLCtr**: kartlarda program adı var. Site adı vermediği için adresten türetiliyor; Türkçe harfler eksik görünebilir.

**Yeni adresler**
- **Dizilla** `dizilla.so`, **JetFilmizle** `jetfilmizle.uk`, **DiziPal** `dizipal2335.com`, **DiziPal Orijinal** `dizipal1610.com`, **Kısa Diziler** (DramaDizim) `dramadizi.app`.

**Düzeltme: diğer**
- **TLCtr, DMax**: çok sezonlu programların sayfası daha çabuk açılıyor.
- **DiziBox, DiziKorea, DiziMom, DiziPal, DiziPal Orijinal, Dizilla, HDFilmCehennemi, JetFilmizle, KultFilmler**: site uygulamayı reddettiğinde ekranda "Error loading" yerine nedeni yazıyor.
- **HDFilmCehennemi**: TV'de denendi, eklenti kapalı kalıyor. Site, film sayfalarını uygulamalara kapatıyor ("Bu uygulama desteklenmiyor"). TV'nin internet tarayıcısında site açılıyor ve film oynuyor.

## 2026-12-22

**Yeni**
- **DiziPod**: yabancı ve Asya dizileriyle filmler (dizipod.com). Orijinal dilinde; Türkçe altyazı videonun içinde. Ana sayfada yeni bölümler, platformlar, ülkeler ve türler; diziler bütün sezonlarıyla açılıyor. Site bazı dizileri yalnız üyelerine gösteriyor, onlarda bunu söyleyen bir mesaj çıkıyor.

**İyileştirme**
- **TurkAnime**: ana sayfada 8 yerine 51 satır var: Bu Sezon, Yeni Eklenen Animeler ve sitenin 48 türü.

**Düzeltme**
- **TurkAnime**: satırlarda ilerleyince hep aynı ilk 24 anime tekrarlanıyordu; artık sonraki sayfalar geliyor.
- **HDFilmCehennemi**: yeni adres (`hdfilmcehennemi.is`) ve yeni oynatıcı yolları eklendi; ana sayfa ve arama artık sitenin korumalı ana sayfasını beklemiyor. Boş gelen "Tavsiye Filmler" satırının yerinde "Nette İlk Filmler" var. Uygulama, sitenin gerçek sayfasını doğrulama ekranı sanıp atıyordu; bu da düzeltildi. Eklenti hâlâ kapalı; nedeni 2026-12-23 notunda.

## 2026-12-21

**Düzeltme**
- **DMax**: açılmıyordu ("bağlantıyı yarıda kesti"). Sebep engel değil, sitenin kendisi: güvenlik sertifikasının süresi 14 Kasım'da dolmuş ve sunucu sertifika zincirini eksik gönderiyor. Eklenti yalnızca dmax.com.tr için bu sertifikayı (zinciri GlobalSign'a kadar doğrulayarak) kabul ediyor; ana sayfa, arama ve videolar yeniden çalışıyor. Site kartlarda program adını vermediği için adlar adresten türetiliyor (Türkçe harfsiz görünebilir).
- **DiziPal**: eski site (dizipal1.rest) videoları yalnız ücretli üyeliğe açtığı için hiçbir film ya da bölüm oynamıyordu. Eklenti `dizipal2334.com`'a taşındı; ana sayfa, arama, diziler, filmler ve anime yeniden çalışıyor. Türkçe ses için oynatıcıda **Parçalar → Ses parçaları → Türkçe**.

## 2026-12-15

**Düzeltme**
- **DiziPal Orijinal**: Türkçe dublaj ayrı bir kaynak değil; videonun içinde Türkçe ve İngilizce ses parçası birlikte geliyor. Oynatıcı İngilizce'yi açarsa **Parçalar → Ses parçaları → Türkçe** seçip Uygula'ya basın; seçim sonraki bölüm ve filmlerde hatırlanıyor. (Bir önceki sürümde eklenen, aynı videoyu açan ikinci "Türkçe Dublaj" kaynağı kaldırıldı.)
- **DiziPal Orijinal**: site adresi `dizipal1604.com` oldu.
- **DiziPal Orijinal**: kaynak adında videodaki ses dilleri görünüyor ("· Ses: Türkçe/İngilizce").
- **DiziKorea**: Kore, Japon, Çin ve Tayland dizileri satırları boş geliyordu; sitenin değişen kategori adresleri güncellendi.
- **DiziPal**: Disney+ ve HBO Max satırları boş geliyordu; platform adresleri güncellendi.
- **AsyaWatch**: Bilim Kurgu (ve diğer tür) satırları artık filmin bütün türlerine bakıyor; Bilim Kurgu satırı boş geliyordu.
- **Dizilla**: site Aksiyon/Macera ve Bilim Kurgu/Fantastik türlerinde aynı listeyi gösterdiği için bu satırlar birleştirildi ("Aksiyon & Macera", "Bilim Kurgu & Fantastik").
- **DMax**: kaldırılan Popcorn Kuşağı satırının yerine Filmler satırı geldi.

## 2026-12-13 (2)

**Düzeltme**
- **AsyaWatch**: arama artık sitenin kendi arama sayfasını kullanıyor. Önceden yalnızca film ve keşfet listelerinin ilk sayfasında arıyordu; listede o an olmayan dizi ve filmler (ör. "Tantara") bulunamıyordu.

## 2026-12-13

**Düzeltme**
- **AsyaWatch**: yeniden çalışıyor. Site kart tasarımını ve oynatıcının yerini değiştirmişti: ana sayfa ve arama boş geliyordu, diziler film gibi açılıp bölümleri görünmüyordu, video bulunamıyordu. Üçü de düzeldi (diziler sezon/bölüm listesiyle açılıyor, video ve altyazılar geliyor).
- **Dizilla**: video yeniden açılıyor. Video sunucusu (pichive) her sayfada değişen bir doğrulama şifresi istiyor; eklenti şifrenin eski halini sabit kullandığı için bağlantı çıkmıyordu. Artık şifre her seferinde sayfadan okunuyor (AsyaWatch ile ortak çözücü; sunucu yine değişirse tek yerden düzeltilecek).
- **DiziPal**: site yeni bir oynatıcıya geçmişti, bölümlerde video bulunamıyordu. Yeni oynatıcı destekleniyor; Türkçe altyazı da geliyor.
- **SporTV**: yayın saatleri dışındaki kanallarda (ör. TJK TV gece) anlamsız oynatıcı hatası yerine "kanal bu saatte yayında olmayabilir" mesajı çıkıyor; yayının görüntü akışı da denetleniyor.
- **DiziPal Orijinal**: arama TV'de bazen hiç sonuç vermiyordu (Cloudflare doğrulama isteyince arama sessizce boş dönüyordu). Arama da artık sayfalar gibi gerekince görünmez tarayıcıdan yapılıyor.

## 2026-12-12

**İyileştirme**
- **Tüm eklentiler**: site taşınınca eklenti yeni adresi kendisi buluyor. Açılışta (6 saatte bir, arka planda) kayıtlı adres denetleniyor; aynı adlı yeni bir adrese yönlendiriyorsa (ör. dizipal1602 → dizipal1603) depodaki liste güncellenmeyi beklemeden yeni adres kullanılıyor. Güvenlik için yalnızca adı aynı kalan adreslere geçiliyor.
- **Tüm eklentiler**: bağlantı hatalarında "Error loading" yerine sebebi Türkçe yazılıyor: site bulunamadı (kapanmış/taşınmış), site yanıt vermedi ya da bağlantıyı kesti (internet sağlayıcısı ya da ülke engeli olabilir), site bu ülkeden erişime kapalı (Cloudflare 1009), yasal engel (HTTP 451). Böylece sorunun eklentiden mi engelden mi geldiği ekrandan anlaşılıyor.
- **DiziPal Orijinal**: adres `dizipal1603.com` (1599, 1601 ve 1602 eski adres olarak yönlendiriliyor).
- **DiziPal Orijinal**: bölümler daha hızlı açılıyor (site bölüm adreslerini http ile veriyordu; https'e çevrilince sayfa iki kez açılmıyor, bölüm başına ~2-3 sn kazanç).
- **Tüm eklentiler**: uygulama açılırken site adres listesi 25 kez yerine bir kez indiriliyor (eklentiler aynı listeyi paylaşıyor); açılış hızlandı.

**Bakım**
- Site adresi denetimi artık her gün çalışıyor; yeni adres de taşınmışsa yönlendirme zinciri sonuna kadar izleniyor, numaralı adres (dizipal1599) tamamen öldüyse sonraki numaralar deneniyor.
- GitHub derlemesinde `actions/setup-java` 6.3.0.
- Haftalık eklenti testi video kaynağı gelmeyenleri ikiye ayırıyor: gerçek arıza olabilecekler ve testte denenemeyenler (video sunucusu bilgisayara/yurt dışına kapalı, ör. OK.ru; ya da test ortamında kütüphane eksik). Yanlış alarmlar artık "incelenmeli" listesinde görünmüyor.
- Sürüm numarası kendiliğinden artıyor: kodu (ortak kod dahil) değişen her eklentinin sürümü derlemede bir artıyor, böylece TV'deki CloudStream güncellemeyi görüp indiriyor. Bu ilk derlemede bütün eklentiler bir kez artacak.

## 2026-12-05

**İyileştirme**
- **JetFilmizle** v50: diziler de açılıyor (Yabancı/Yerli Diziler rafları, bölümler). Her filmde sitenin bütün kaynakları ayrı ayrı listeleniyor ("Dublaj · …" / "Altyazılı · …"): PlayerX, Videopark, StreamTape vb.; sitenin kendi oynatıcılarındaki Türkçe/İngilizce altyazılar da geliyor. Yeni raflar: Türkçe Dublaj, Türkçe Altyazılı, Öne Çıkanlar, Yerli, Netflix ve türler; türler artık doğru okunuyor, fragman eklendi.
- **FullHDFilm** v40: filmdeki tüm oynatıcı seçenekleri (dublaj ve altyazılı ayrı) kaynak olarak geliyor. Yeni raflar: Son Eklenenler, Türkçe Dublaj, Kült Filmler, Müzikal, Spor, Tarih, Western.
- **FullHDFilmizlesene** v33: site adresleri değişince boşalan raflar yeni adreslerle düzeldi (En Çok İzlenen kaldırıldı, site sildi); Türkçe Dublaj, Türkçe Altyazılı, Dual, 4K ve yeni türler eklendi. Film henüz yoksa fragman film diye oynatılmıyor.
- **SinemaCX** v29: Türkçe Dublaj, Türkçe Altyazılı, Netflix, Marvel, HBO, Amazon rafları ve eksik türler eklendi.
- **KultFilmler** v20: Diziler, Mini Diziler ve Western rafları eklendi. Site yeni tasarıma geçince dizilerin bölüm listesi ve türler boş geliyordu, düzeldi.
- Tüm film eklentilerinde raflar sayfa sayfa kaydırılabiliyor.

**Düzeltme**
- **Dizilla** v48: "Yeni Eklenen Bölümler" rafındaki diziler bölümsüz açılıyordu (bölüm adresi dizi adresi sanılıyordu); artık dizi tüm bölümleriyle açılıyor.
- **DiziKorea** v45: site yeni oynatıcıya (vixolity) geçince filmler/bölümler açılmıyordu; artık oynatılıyor, Türkçe/İngilizce/Almanca altyazılarla.
- **DiziMom** v46: site yeni video sunucusuna (hlsmoly) geçince bölümler açılmıyordu; artık oynatılıyor.
- **DiziMom** v45: dizidad.com yeni tasarıma geçince ana sayfa boş geliyordu; Son Bölümler, Yerli/Yabancı Diziler, TV Programları ve arama yeniden çalışıyor. Aramada bölümler yerine diziler listeleniyor; detayda yıl ve oyuncular yeni sayfadan okunuyor.
- **JetFilmizle**: site `jetfilmizle.eu` adresine taşındı (`domains.json`); eski kayıtlı favoriler yeni adrese çevrilir.

**Bakım**
- Haftalık eklenti testi artık videonun açılıp açılmadığını da deniyor: raporda yeni "Kaynak" sütunu ve "Video kaynağı gelmeyenler" listesi var (eklentiyi çalışmıyor saydırmaz). Dizide bölüm listesi boş geliyorsa eklenti BOZUK sayılır.
- `ALAN_ADI_GUNCELLE.py`: Türkiye'den çalıştırınca erişim engelli siteleri (DNS çözülmüyor ama alan adı yaşıyor) artık "kapanmış" saymıyor; Windows konsolunda "→" yüzünden çökmesi düzeldi.

## 2026-11-29

**Yeni**
- **KisaDiziler** v3: ana sayfanın başında üç sitenin dublajlı dizilerini toplayan **Türkçe Dublaj** rafı. Aynı dizi birden çok sitede varsa tek dizi olarak görünüyor; bölümde her sitenin kaynağı ayrı listeleniyor, biri açılmazsa diğeri seçilebiliyor. Aramada aynı dizi artık tekrar etmiyor.
- **KisaDiziler** v2: üçüncü site eklendi: **DramaDizim** (DramaBox, ReelShort, NetShort, GoodShort, DramaWave yapımları). Ana sayfada kendi rafları var, arama üç sitede birden yapılıyor; eklenti ayarından üç sitenin adresi ayrı ayrı değiştirilebiliyor.
- **KisaDiziler** v1: kısa diziler (dikey mini diziler) tek eklentide: Shortizle ve Mini Dizi İzle. İki sitenin kategorileri ana sayfada, arama iki sitede birden; Türkçe dublaj ve altyazılı seçenekleri ayrı kaynak olarak görünür. Yalnızca sitelerin ücretsiz yayınladığı bölümler.

**Görünüm**
- **Tüm eklentiler**: simgeler artık depodan (`assets/ikonlar/`) geliyor; sitelerin güncel adresinden alınan en büyük simge. Eski adresleri gösteren (FullHDFilmizlesene, SinemaCX, DiziKorea) bozuk simgeler düzeldi.

**Düzeltme**
- **DiziBox** v29: TV artık sitenin masaüstü sayfasını alıyor; açıklama ve oyuncular görünüyor. Sayfalar eklentiye ~800 KB yerine ~35–75 KB olarak aktarılıyor (sitenin gömülü dizi menüsü atılıyor): TV'de ana sayfa, detay ve bölüm listesi belirgin şekilde hızlanır.
- **DiziPal Orijinal, HDFilmCehennemi, KultFilmler, DiziMom, DiziKorea, Dizilla, JetFilmizle**: Cloudflare çıkınca kullanılan görünmez tarayıcı masaüstü kimliğiyle geziniyor; TV, eklentilerin yazıldığı ve test edildiği sayfanın aynısını alıyor (mobil şablon farkları ortadan kalktı).

**Bakım**
- Eklentinin CloudStream'deki açıklamasına bu dosyadan "Son değişiklik" notu ekleniyor.
- README'ye derleme ve adres denetimi durum rozetleri eklendi.
- GitHub'a "Site adresi değişti" ve "Eklenti çalışmıyor" sorun bildirme formları eklendi.
- Dependabot: GitHub Actions sürümleri ayda bir kendiliğinden güncellenir (tek PR).

## 2026-11-28 (2)

**Yeni**
- **SporTV** v4: TRT 1 (milli maçlar) ve TV8 (Avrupa kupası maçları) eklendi; "Maç Yayınlayan Kanallar" grubu.
- **SporTV** v3: kanal kartında **şu an yayındaki program** görünüyor (TRT Spor, TRT Spor Yıldız, A Spor; kanalların resmi yayın akışından, 5 dakikada bir yenilenir). Kanal ve grup sırası JSON'daki `sira` ve `gruplar` alanlarıyla ayarlanıyor.
- **SporTV** v2: yalnızca kanalların kendi sitelerinden ücretsiz yayınladığı canlı yayınlar. Kanallar: TRT Spor, TRT Spor Yıldız, A Spor, HT Spor, TJK TV, TAY TV. Yayın adresi her açılışta kanalın kendi sayfasından ya da oynatıcısından alınır. Kanal listesi depodan okunur.
- **Tüm eklentiler**: site adresi artık depodaki [`domains.json`](domains.json) dosyasından okunuyor. Adres değişince yeni sürüm gerekmiyor.
- **Tüm eklentiler**: eski adresle kaydedilmiş favoriler otomatik olarak yeni adrese yönlendiriliyor.
- **Tüm eklentiler**: eklentinin ayarlarına (CloudStream → Eklentiler → ⚙️) **site adresi** alanı eklendi. Site taşındıysa yeni adresi elle yazabilirsiniz.

**Düzeltme**
- **DiziBox** v28: TV'de detay sayfasında açıklama yerine "Konu Bulunamadı" yazıyordu (site Android'e farklı, mobil bir şablon veriyor); düzeltildi. Sayfalar artık eklentiye ~1,76 MB yerine ~50 KB olarak aktarılıyor: site her sayfaya ~4.900 dizilik bir arama listesi gömüyor ve eklenti onu kullanmıyor. TV'de ana sayfa ve detaylar belirgin şekilde hızlanır.
- **KultFilmler** v18: site yeni tasarıma geçmişti, liste boş geliyordu. Ana sayfa, sayfalama, arama, detay ve oynatıcı (Vidpapi) yeni tasarıma uyarlandı.
- **DiziBox, HDFilmCehennemi, KultFilmler, DiziMom, DiziKorea, Dizilla, JetFilmizle**: Cloudflare doğrulaması çıkınca sayfa artık görünmez tarayıcıyla alınıyor. Önceki yöntem TV'de zaman aşımına düşebiliyordu.
- **DiziBox** v27: site yeni kart tasarımına geçmişti, ana sayfa boş geliyordu; düzeltildi (TV'de ana sayfa, detay ve oynatma denendi). Cloudflare uygulamanın resim yükleyicisine afiş vermediği için afişler artık görünmez tarayıcıyla alınıyor.
- **HDFilmCehennemi**: ana sayfa çalışıyor; olası alan adları artık her kategoride yeniden denenmiyor. Not: site şu an detay sayfalarında Cloudflare doğrulaması istiyor ve uygulama içi tarayıcıyı "Bu uygulama desteklenmiyor" diye engelliyor; site bu korumayı kaldırana kadar detay sayfaları açılmayabilir. Bu süre için eklenti CloudStream'de "çalışmıyor" olarak işaretlendi; koruma kalkınca Türkiye'den `python EKLENTI_TESTI.py --durum` ile (ya da elle) geri alınır.

**Hız**
- **DiziBox, HDFilmCehennemi, KultFilmler, DiziMom, DiziKorea, Dizilla**: ana sayfa kategorileri sırayla değil aynı anda yükleniyor.
- **DiziPal Orijinal** v3: tarayıcıda yalnızca sitenin ana sayfası açılıyor; diğer sayfalar hızlı yoldan ve aynı anda alınıyor. TV'de ana sayfa yaklaşık 3 saniyede doluyor (önceden ~16 sn). Ana sayfa, detay ve oynatma denendi.
- **FullHDFilm**: afiş sunucusu doğrudan açılıyorsa afişler vekil kullanılmadan yükleniyor.

**Bakım**
- Siteler uygulamayı engellediğinde "Error loading" yerine sebebini söyleyen Türkçe bir mesaj gösteriliyor.
- Haftalık test artık aramayı da deniyor; sonuç vermeyen aramalar raporda ayrıca listeleniyor.
- Haftalık test canlı yayın eklentilerinde her kanalı tek tek açıyor; açılmayan kanal raporda ismiyle görünür.
- Birden çok eklentide kopyası bulunan video çözücüler (Odnoklassniki, VideoSeyred, YildizKisaFilm/Vidpapi) tek ortak dosyada toplandı. RareFilmm'deki Odnoklassniki kopyasının hatalı Referer başlığı bu sayede düzeldi.
- Her pazartesi otomatik site adresi denetimi ve eklenti testi yapılıyor (GitHub'da yalnızca rapor; yurt dışı engelleri yüzünden eklenti durumu orada değiştirilmez, Türkiye'den `EKLENTI_TESTI.py --durum` ile değiştirilir).

## 2026-11-28

- **Tüm eklentiler**: Android ve TV'de engelli sitelere VPN'siz erişim düzeltildi.
- **DiziPal Orijinal** v2: TV'de açılmama sorunu giderildi (Cloudflare sayfası görünmez tarayıcıyla alınıyor).

## 2026-11-27

- VPN'siz erişim katmanı (DNS-over-HTTPS + bölünmüş TLS) bütün eklentilere eklendi.
- feroxx/Kekik-cloudstream'den 5 eklenti aktarıldı: **DiziKorea**, **DiziPal Orijinal**, **DiziYou**, **SinemaCX**, **TLCtr**.
- **FullHDFilm** v37: yeni site yapısı.

## 2026-11-26

- **BelgeselX** v15: bölüm yönlendirmesinde 403 hatası giderildi.
- **AsyaWatch** v8–v11: yeni site yapısı, sayfa koruması ve oynatıcı düzeltmeleri.

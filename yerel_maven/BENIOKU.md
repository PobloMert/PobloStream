# yerel_maven

Derlemenin JitPack'e bağlı kalmaması için JitPack'ten gelen paketlerin sabit sürümlü kopyaları.
Kök `build.gradle.kts` önce bu klasöre bakar; burada olmayan her şey Google / Maven Central'dan,
en son da JitPack'ten indirilir.

**Neden:** 29.11.2026'da JitPack, GitHub Actions sunucularına CloudStream'in gradle eklentisi için
üst üste "Could not find com.github.recloudstream:gradle:master-SNAPSHOT" verdi (bilgisayardan
indirilebiliyordu). Ayrıca `master-SNAPSHOT` her yeni commit'te değiştiği için derleme haber
vermeden bozulabiliyordu.

| Paket | Sürüm | Kaynak | Lisans |
|---|---|---|---|
| `com.github.recloudstream.gradle:gradle` (CloudStream gradle eklentisi) | `32895aedb6` (JitPack'teki `master-32895aedb6-1`) | https://github.com/recloudstream/gradle | LGPL-3.0 |
| `com.github.Blatzar:NiceHttp` | `0.4.18` | https://github.com/Blatzar/NiceHttp | GPL-3.0 |
| `com.github.vidstige:jadb` | `v1.2.1` | https://github.com/vidstige/jadb | Apache-2.0 |

Dosyalar değiştirilmeden kopyalandı. Tek fark: gradle eklentisinin `.pom` dosyasında sürüm
`master-SNAPSHOT` yerine `32895aedb6` yazıldı ve Gradle'ı `.module` dosyası aramaya yönlendiren
"published-with-gradle-metadata" satırı silindi.

## Güncelleme (CloudStream gradle eklentisinin yeni sürümü gerekirse)

1. Geçici olarak kök `build.gradle.kts` içinde `classpath("com.github.recloudstream:gradle:master-SNAPSHOT")`
   yazıp bir kez derleyin (paket Gradle önbelleğine iner).
2. `%USERPROFILE%\.gradle\caches\modules-2\files-2.1\com.github.recloudstream.gradle\gradle\master-SNAPSHOT\`
   altındaki `.jar` ve `.pom` dosyasını buraya yeni sürüm klasörüne kopyalayın (pom'daki sürümü düzeltin).
3. `classpath(...)` satırını yeni sürümle geri yazın.

import com.lagradost.cloudstream3.gradle.CloudstreamExtension
import com.android.build.gradle.BaseExtension

// ! Bu depo @keyiflerolsun'un Kekik-cloudstream projesinden (GPL-3.0) türetilmiştir.
// ! Bakım: Ahmet

buildscript {
    repositories {
        // ! Önce depodaki yerel_maven/: CloudStream'in gradle eklentisi ve JitPack'ten gelen iki kütüphane
        // ! burada sabit sürümle duruyor (JitPack, GitHub Actions'a zaman zaman 404 veriyor). Bkz. yerel_maven/BENIOKU.md
        maven(rootDir.resolve("yerel_maven"))
        google()
        mavenCentral()
        // Araçların ve bağımlılıkların çekildiği depo
        maven("https://jitpack.io")
    }

    dependencies {
        classpath("com.android.tools.build:gradle:8.7.3")
        // CloudStream'in gradle eklentisi: .cs3 dosyalarını üreten her şeyi yapan
        // ! Sabit sürüm (yerel_maven/): JitPack'teki master-SNAPSHOT her yeni commit'te değişip derlemeyi bozabiliyor
        classpath("com.github.recloudstream.gradle:gradle:32895aedb6")
        // ! Kotlin sürümü, cloudstream3 stub'ının derlendiği sürümle eşleşmeli (2026-11: 2.4.0)
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.0")
    }
}

allprojects {
    repositories {
        maven(rootDir.resolve("yerel_maven"))
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}

fun Project.cloudstream(configuration: CloudstreamExtension.() -> Unit) = extensions.getByName<CloudstreamExtension>("cloudstream").configuration()

fun Project.android(configuration: BaseExtension.() -> Unit) = extensions.getByName<BaseExtension>("android").configuration()

/**
 * DEGISIKLIKLER.md'den eklentinin en son değişikliği: CloudStream'deki eklenti açıklamasının sonuna
 * "Son değişiklik (28.11.2026): …" olarak eklenir. Notlar tek yerde (DEGISIKLIKLER.md) tutulur.
 * Eşleştirme: satırdaki **kalın** ad(lar), boşluksuz ve küçük harfle klasör adına eşit olmalı
 * (ör. "**DiziPal Orijinal**" → DiziPalOrijinal). Yalnız o eklentiyi anan satır, birden çok eklentiyi
 * anan satıra tercih edilir; "Tüm eklentiler" satırları kullanılmaz.
 */
fun sonDegisiklik(dosya: File, eklenti: String): String? {
    if (!dosya.exists()) return null
    val anahtar = eklenti.lowercase()
    fun ad(s: String) = s.replace(" ", "").lowercase()
    var tarih: String? = null
    var coklu: String? = null
    for (satir in dosya.readLines()) {
        Regex("""^## (\d{4})-(\d{2})-(\d{2})""").find(satir)?.let { m ->
            if (coklu != null) return coklu  // önceki (daha yeni) tarihte yalnız çoklu satır vardı
            val (y, a, g) = m.destructured; tarih = "$g.$a.$y"
        }
        if (tarih == null || !satir.startsWith("- **")) continue
        val kalin = Regex("""^- \*\*([^*]+)\*\*""").find(satir)?.groupValues?.get(1) ?: continue
        val adlar = kalin.split(",").map { ad(it.trim()) }
        if (anahtar !in adlar) continue
        val metin = satir.substringAfter("**$kalin**").trimStart(':', ' ')
            .replace(Regex("""^v\d+:\s*"""), "")
            .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1").replace("**", "").replace("`", "").trim()
        val kisa = if (metin.length > 160) metin.take(157).substringBeforeLast(' ') + "…" else metin
        val not = "Son değişiklik ($tarih): $kisa"
        if (adlar.size == 1) return not
        if (coklu == null) coklu = not
    }
    return coklu
}

/**
 * Kendiliğinden artan sürüm (yalnızca GitHub derlemesinde, ONCEKI_DERLEME tanımlıyken).
 *
 * CloudStream bir eklentiyi yalnızca sürüm numarası büyüyünce günceller. Ortak kod (_ortak/)
 * değişince her eklentinin sürümünü elle artırmak unutuluyordu (12.12.2026: TV yeni kodu almadı).
 * Derleme her eklentinin kaynak dosyalarının (eklenti klasörü + _ortak/) özetini çıkarır ve bir
 * önceki derlemenin özetiyle karşılaştırır: değiştiyse yayındaki sürüm + 1, değişmediyse yayındaki sürüm.
 * build.gradle.kts'deki elle yazılan sürüm alt sınırdır (elle artırmak hâlâ çalışır).
 * Önceki özetler ve yayındaki sürümler builds dalında: surum_ozetleri.json, plugins.json.
 */
val oncekiDerleme: File? = System.getenv("ONCEKI_DERLEME")?.let { File(it) }?.takeIf { it.isDirectory }

@Suppress("UNCHECKED_CAST")
fun jsonOku(dosya: File): Any? =
    if (dosya.isFile) runCatching { groovy.json.JsonSlurper().parse(dosya) }.getOrNull() else null

/** Eklenti adı → yayındaki sürüm (builds/plugins.json). */
val yayindakiSurumler: Map<String, Int> by lazy {
    (oncekiDerleme?.let { jsonOku(it.resolve("plugins.json")) } as? List<*>).orEmpty()
        .mapNotNull { it as? Map<*, *> }
        .mapNotNull { m -> (m["internalName"] as? String)?.let { ad -> ad to ((m["version"] as? Number)?.toInt() ?: 0) } }
        .toMap()
}

/** Eklenti adı → önceki derlemedeki kaynak özeti. */
val oncekiOzetler: Map<String, String>? by lazy {
    (oncekiDerleme?.let { jsonOku(it.resolve("surum_ozetleri.json")) } as? Map<*, *>)
        ?.entries?.associate { (k, v) -> k.toString() to v.toString() }
}

val yeniOzetler = java.util.concurrent.ConcurrentHashMap<String, String>()

/** Eklenti klasörü (build/ hariç) + _ortak/ dosyalarının SHA-256 özeti; satır sonları eşitlenir. */
fun kaynakOzeti(proje: Project): String {
    val md = java.security.MessageDigest.getInstance("SHA-256")
    val kok = proje.rootDir
    val dosyalar = (proje.fileTree(proje.projectDir) { exclude("build/**", ".gradle/**") }.files +
        proje.fileTree(kok.resolve("_ortak")).files)
        .sortedBy { it.relativeTo(kok).invariantSeparatorsPath }
    for (f in dosyalar) {
        md.update(f.relativeTo(kok).invariantSeparatorsPath.toByteArray())
        md.update(f.readBytes().toString(Charsets.ISO_8859_1).replace("\r\n", "\n").toByteArray(Charsets.ISO_8859_1))
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

if (oncekiDerleme != null) {
    gradle.projectsEvaluated {
        val cikti = rootProject.layout.buildDirectory.file("surum_ozetleri.json").get().asFile
        cikti.parentFile.mkdirs()
        cikti.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(yeniOzetler.toSortedMap())))
    }
}

subprojects {
    apply(plugin = "com.android.library")
    apply(plugin = "kotlin-android")
    apply(plugin = "com.lagradost.cloudstream3.gradle")

    cloudstream {
        // GitHub Actions içinde derlenirken GITHUB_REPOSITORY otomatik gelir.
        // Local derlemede (bilgisayarında) bu adres kullanılır.
        setRepo(System.getenv("GITHUB_REPOSITORY") ?: "https://github.com/PobloMert/PobloStream")

        authors = listOf("Ahmet")
    }

    // CloudStream'deki açıklamanın sonuna DEGISIKLIKLER.md'den son değişiklik notu
    afterEvaluate {
        // Kendiliğinden artan sürüm (bkz. oncekiDerleme)
        if (oncekiDerleme != null) {
            val elle = (version as? Number)?.toInt() ?: version.toString().toIntOrNull() ?: 0
            val yayinda = yayindakiSurumler[name] ?: 0
            val ozet = kaynakOzeti(this)
            yeniOzetler[name] = ozet
            val onceki = oncekiOzetler
            val degisti = when {
                yayinda == 0 -> false                 // yeni eklenti: elle yazılan sürümle başlar
                onceki == null -> true                // ilk kez özet tutuluyor: bir kez hepsi artar
                else -> onceki[name] != ozet
            }
            val yeni = maxOf(elle, if (degisti) yayinda + 1 else yayinda)
            if (yeni != elle) logger.lifecycle("sürüm: $name $elle → $yeni (yayında $yayinda${if (degisti) ", kaynak değişti" else ""})")
            version = yeni
        }

        val ext = extensions.getByName<CloudstreamExtension>("cloudstream")
        sonDegisiklik(rootProject.file("DEGISIKLIKLER.md"), project.name)?.let { not ->
            val once = ext.description?.trim()?.trimEnd('.').orEmpty()
            ext.description = if (once.isEmpty()) not else "$once. $not"
        }
    }

    android {
        namespace = "com.keyiflerolsun" // orijinal paket adlarıyla uyum için korunuyor

        // Ortak kod (ör. EngelAsici: VPN'siz erişim engeli aşma) her eklentiye eklenir
        sourceSets.getByName("main").java.srcDir(rootProject.file("_ortak"))
        // Eklenti testi (gerçek sitede ana sayfa + detay): ./gradlew <Eklenti>:testDebugUnitTest
        sourceSets.getByName("test").java.srcDir(rootProject.file("_test"))
        testOptions.unitTests.isReturnDefaultValues = true // android.util.Log vb. bilgisayarda sessizce çalışsın

        defaultConfig {
            minSdk = 21
            compileSdkVersion(35)
            targetSdk = 35
        }

        compileOptions {
            sourceCompatibility = JavaVersion.VERSION_11
            targetCompatibility = JavaVersion.VERSION_11
        }

        tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile> {
            compilerOptions {
                jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
                freeCompilerArgs.addAll(
                    listOf(
                        "-Xno-call-assertions",
                        "-Xno-param-assertions",
                        "-Xno-receiver-assertions"
                    )
                )
            }
        }
    }


    dependencies {
        val cloudstream by configurations
        val implementation by configurations

        // CloudStream sınıflarının stub'ları (derleme için)
        cloudstream("com.lagradost:cloudstream3:pre-release")

        // Uygulamanın eklediği bağımlılıklar — sürümler CloudStream uygulamasının
        // gradle/libs.versions.toml dosyasıyla eşleştirildi (2026-11 itibarıyla)
        implementation(kotlin("stdlib"))                                              // Kotlin'in temel kütüphanesi
        implementation("com.github.Blatzar:NiceHttp:0.4.18")                          // HTTP kütüphanesi
        implementation("org.jsoup:jsoup:1.22.1")                                      // HTML ayrıştırıcı
        implementation("org.jspecify:jspecify:1.0.0")                                 // jsoup'un kullandığı Nullable annotasyonları
        implementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.13.1")   // Kotlin için Jackson JSON kütüphanesi (uygulama bu sürümü sabitlemiş)
        implementation("com.fasterxml.jackson.core:jackson-databind:2.16.0")          // JSON-nesne dönüştürme kütüphanesi
        implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")     // Kotlin için asenkron işlemler
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
        implementation("com.github.vidstige:jadb:v1.2.1")

        // Eklenti testi: CloudStream sınıfları (derleme stub'ı ile aynı jar) + gerçek org.json + JUnit
        val testImplementation by configurations
        testImplementation(files(File(gradle.gradleUserHomeDir, "caches/cloudstream/cloudstream/cloudstream.jar")))
        testImplementation("org.json:json:20240303")
        testImplementation("junit:junit:4.13.2")
        // newExtractorLink'in kullandığı şifreleme kütüphanesi (uygulamada hazır gelir, testte eklenmeli)
        testImplementation("dev.whyoleg.cryptography:cryptography-core:0.5.0")
        testImplementation("dev.whyoleg.cryptography:cryptography-provider-jdk:0.5.0")
    }

    // Test edilecek ana sınıf: src içinde "class X : MainAPI()" (eklenti adına en çok benzeyen)
    tasks.withType<Test>().configureEach {
        val apiler = fileTree("src/main").matching { include("**/*.kt") }.files.mapNotNull { f ->
            val metin = f.readText()
            val paket = Regex("""^package\s+([\w.]+)""", RegexOption.MULTILINE).find(metin)?.groupValues?.get(1)
            Regex("""class\s+(\w+)\s*:\s*MainAPI\(\)""").find(metin)?.groupValues?.get(1)?.let { "$paket.$it" }
        }.sortedBy { if (it.substringAfterLast('.').equals(project.name, true)) 0 else if (it.endsWith("Donor")) 2 else 1 }
        apiler.firstOrNull()?.let { systemProperty("pobl.api", it) }
        systemProperty("pobl.ad", project.name)
        systemProperty("pobl.cikti", layout.buildDirectory.file("eklenti_testi.json").get().asFile.absolutePath)
        systemProperty("pobl.alanlar", rootProject.file("domains.json").absolutePath)
        outputs.upToDateWhen { false } // site her an değişebilir; önbellekten sonuç verme
        testLogging { showStandardStreams = true }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

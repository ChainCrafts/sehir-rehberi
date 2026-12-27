# Şehir Rehberi

Şehir Rehberi, İzmir’deki kafeleri, çalışma alanlarını, konserleri, sergileri ve parkları keşfetmek için geliştirilmiş bir Android uygulamasıdır. Haritada yakınınızdaki yerleri bulabilir, kullanıcı yorumlarını okuyabilir ve kendi önerilerinizi paylaşabilirsiniz.

[Demo APK’sı (v1.0.0, debug)](releases/SehirRehberi-v1.0.0-debug.apk) · [Tüm ekran görüntüleri](docs/screenshots/) · [Mimari ve UML](architecture_uml_guide.md) · [Proje raporu (DOCX)](docs/Sehir_Rehberi_Proje_Raporu.docx)

| Haritada keşif | Bu alanda ara | Mekân ayrıntıları | Kaydedilenler |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/03_explore_map.png" alt="İzmir haritasında kategoriye göre işaretlenmiş mekânlar" width="190"> | <img src="docs/screenshots/12_explore_search_area.png" alt="Bu alanda ara düğmesi ve yakınlaştırma düğmeleri görünen harita" width="190"> | <img src="docs/screenshots/06_place_detail_top.png" alt="Mekân fotoğrafları, puan ve adres bilgileri" width="190"> | <img src="docs/screenshots/09_saved_favorites.png" alt="Profil bilgileri ve favori mekânlar listesi" width="190"> |

## Hızlı başlangıç

Android 7.0 (API 24) veya üzeri bir cihazda [demo APK’sını](releases/SehirRehberi-v1.0.0-debug.apk) kurun ya da [kaynak koddan derleyin](#kurulum). Uygulama 10 örnek mekân ve 20 yorumla gelir.

1. **Hızlı Demo Giriş** düğmesiyle `demo` hesabını açın. Elle giriş için `demo` veya `ayse` kullanıcı adını ve `1234` parolasını kullanın.
2. **Keşfet** ekranında `Arkas` yazıp klavyedeki arama tuşuna basın. Harita sonuca odaklanır ve özet kartı açılır. **Detayları Gör** düğmesine dokunun.
3. Mekânı kalp simgesiyle favorilerinize ekleyin. **Profil & Kayıtlar → Kaydedilenler** sekmesinde göründüğünü kontrol edin.

Konum izni vermezseniz uygulama haritayı İzmir merkezinde açar ve mesafeleri bu noktadan hesaplar. Yeni harita görüntülerini yüklemek ve Firebase ile veri eşitlemek için internet bağlantısı gerekir.

> [!WARNING]
> Yeni hesap oluştururken yalnızca test amaçlı bir parola kullanın. Uygulama, çevrimdışı giriş için parolaları cihazdaki `SharedPreferences` alanında düz metin olarak saklar.

## Özellikler

- **Arama ve filtreleme** — Harita ve liste arasında geçiş yapın. Mekân adında ve adresinde arama yapın; Türkçe karakter, büyük/küçük harf ve kelime sırası fark etmez. Sonuçları kategoriye, mesafeye ve favorilere göre filtreleyin.
- **Bu alanda ara** — Haritayı kaydırın veya yakınlaştırın, ardından **Bu alanda ara** düğmesiyle sonuçları ekranda görünen bölgeyle sınırlayın. Seçili filtreler korunur. Sınırı kaldırmak için filtreleri sıfırlayın veya yeni bir metin araması yapın.
- **Karşılaştırma** — Mekânları yakınlığa, ortalama puana veya yorum sayısına göre sıralayın. Fotoğrafları, çalışma saatlerini ve yıldız dağılımını inceleyin.
- **Değerlendirme** — Mekânlara 1–5 yıldız verin, yorum yazın ve kendi yorumlarınızı silin.
- **Mekân ekleme** — Haritadan bir nokta seçin veya mevcut konumunuzu kullanın. Galeriden fotoğraf ekleyin. Kendi kayıtlarınızı **Eklediklerim** sekmesinden düzenleyin veya silin.
- **Yol tarifi ve paylaşım** — Hedefi bir harita uygulamasında açın. Mekân bilgilerini veya o anki konumunuzun bağlantısını Android’in paylaşım menüsünden gönderin.

## Kurulum

Android Studio, Android SDK Platform 36 ve Android 7.0 veya üzeri bir emülatör ya da fiziksel cihaz gerekir. Proje, [Gradle Wrapper](gradle/wrapper/gradle-wrapper.properties) ile Gradle 9.3.1 kullanır.

1. Android Studio’da **File → Open** ile `settings.gradle.kts` dosyasının bulunduğu proje klasörünü açın.
2. Gradle için JDK 17 veya 21 seçin ve proje eşitlemesinin tamamlanmasını bekleyin.
3. Hedef cihazı seçip **Run** ile `app` modülünü çalıştırın.

### Komut satırından derleme ve test

Proje kök dizininde aşağıdaki komutları çalıştırın.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Gradle, APK’yı `app/build/outputs/apk/debug/app-debug.apk` yoluna yazar. [JUnit ve Robolectric testleri](app/src/test/java/com/example/) metin ve harita alanı araması, filtreleme, puan hesaplama, yerel veri saklama, paylaşım ve ekran döndürme davranışlarını kapsar.

Debug derlemesi, arama sonuçlarını Logcat’e yazar. Metin aramaları için `tag:PlaceSearch`, **Bu alanda ara** için `tag:SearchArea` filtresini kullanın.

> [!TIP]
> Emülatör varsayılan olarak Kaliforniya konumunu kullanır ve harita orada boş görünür. İzmir’i ayarlamak için `adb emu geo fix 27.1415 38.4287` komutunu çalıştırıp uygulamada **Konumuma Git** düğmesine dokunun.

### Firebase yapılandırması

Projede `app/google-services.json` dosyası bulunur. Kendi Firebase projenizi kullanmak için aşağıdaki adımları izleyin.

1. Android uygulamasını `com.aistudio.sehirrehberi.izmrkv` paket adıyla kaydedin ve indirdiğiniz `google-services.json` dosyasını `app/` dizinindeki dosyanın yerine koyun.
2. Firebase Authentication’da **Email/Password** yöntemini etkinleştirin.
3. Cloud Firestore’da `sehir-rehberi-db` adlı veritabanını oluşturun ve [Firestore kurallarını](firestore.rules) bu veritabanına uygulayın.

## Mimari

Uygulama Kotlin ile yazılmıştır. Tek bir `MainActivity`, [Jetpack Navigation](app/src/main/res/navigation/nav_graph.xml) üzerinden beş ekranı yönetir. Ekranlar XML düzenleri ve View Binding kullanır.

| Bileşen | Sorumluluk |
| --- | --- |
| [MainViewModel](app/src/main/java/com/example/viewmodel/MainViewModel.kt) | Metin aramasını, harita alanını ve filtreleri uygular; ekran döndüğünde harita konumunu, seçili mekânı ve form taslağını korur. |
| [AppRepository](app/src/main/java/com/example/data/AppRepository.kt) | Örnek verileri yükler. Mekânları, yorumları ve kullanıcıya özel favorileri Gson ile cihazda saklar. |
| [FirebaseSyncManager](app/src/main/java/com/example/data/FirebaseSyncManager.kt) | Firebase Authentication ile oturum açar ve Firestore’daki mekân, yorum ve favori değişikliklerini dinler. |
| [ExploreMapFragment](app/src/main/java/com/example/ui/explore/ExploreMapFragment.kt) | osmdroid ile haritayı ve kategori işaretlerini gösterir. **Bu alanda ara** ve yakınlaştırma düğmelerini yönetir. Cihaz konumunu Google Play Hizmetleri üzerinden alır. |
| [PlaceSearch](app/src/main/java/com/example/util/PlaceSearch.kt) | Mekân adı ve adresinde Türkçe karakterlere duyarsız metin araması yapar. |

Bileşenler arasındaki ilişkiler için [sistem mimarisi diyagramını](system_architecture.svg), sınıflar ve veri akışları için [UML rehberini](architecture_uml_guide.md) inceleyebilirsiniz.

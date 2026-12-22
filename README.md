# Şehir Rehberi — Konum Tabanlı Sosyal Şehir Rehberi (Android)

İzmir odaklı, konum tabanlı mekan/etkinlik keşif ve sosyal değerlendirme Android uygulaması.

## Özellikler ve Ekranlar (5 Ekran)
1. **Giriş / Kayıt Ekranı (`AuthFragment`)** — Kullanıcı adı ve şifre ile kayıt olma, giriş yapma ve hızlı demo girişi (`demo / 1234`, `ayse / 1234`). Yeni kayıt olan kullanıcılar `SharedPreferences` ile kalıcı olarak saklanır.
2. **Keşfet – Harita ve Liste Görünümü (`ExploreMapFragment`)** — OSMDroid haritası + `FusedLocationProviderClient` GPS konum servisi; kategorilere özel farklı pin ikonları (Kafe, Çalışma Alanı, Konser, Sergi, Park), arama çubuğu (`SearchView`), kategori filtre çipleri (`ChipGroup`), **Filtrele ve Sırala BottomSheet** (`RadioGroup`, `Slider`, `MaterialSwitch`), harita/liste görünüm geçişi, canlı GPS konumu paylaşımı (`ACTION_SEND`) ve tıklanabilir alt özet kartı.
3. **Mekan / Etkinlik Detay Ekranı (`PlaceDetailFragment`)** — Çoklu fotoğraf karuseli (`ViewPager2`), ortalama puan, 5★–1★ puan dağılımı (`ProgressBar`), çalışma saatleri, açık adres, **Yol Tarifi Al** (Google Maps `geo:` örtülü intent), **Paylaş** (`ACTION_SEND` örtülü intent), 1–5 yıldız değerlendirme formu (`RatingBar`), kendi yorumunu silme ve yorumlar listesi (`RecyclerView`).
4. **Yeni Mekan Ekleme / Düzenleme Ekranı (`AddPlaceFragment`)** — Haritada dokunarak nokta seçme, "Mevcut Konumumu Kullan" GPS butonu, galeriden fotoğraf yükleme (`PickVisualMedia`), kategori seçimi, form doğrulama ve mevcut mekanı düzenleme desteği.
5. **Kaydedilenler ve Profil Ekranı (`SavedPlacesFragment`)** — Katlanabilir profil kartı (`CoordinatorLayout` + `AppBarLayout`), kullanıcı istatistikleri, canlı konum paylaşımı, çevrimdışı kaydedilen favoriler ve kullanıcının kendi eklediği mekanları düzenleyip silebildiği sekmeli (`TabLayout` + `RecyclerView`) ekran.

## Teknik Detaylar
- **Bulut Senkronizasyon (Firebase):** Firebase Authentication (Email/Password) ve Cloud Firestore (`sehir-rehberi-db`) ile arkadaşlarınız arasında anlık mekan, yorum ve favori senkronizasyonu; çevrimdışı modda `SharedPreferences` & Gson önbelleği.
- **Güvenlik Kuralları:** `firestore.rules` ile kimlik doğrulamalı erişim, yalnızca oluşturucu tarafından düzenleme/silme ve katı şema doğrulaması.
- **Ekran Çevirme (Rotation) Uyumluluğu:** `MainViewModel`, `onSaveInstanceState`, katlanabilir `AppBarLayout` ve yatay ekrana özel `layout-land/` düzenleri (`fragment_auth.xml`, `fragment_explore_map.xml`).
- **Örtülü Intent'ler (Implicit Intents):** Google Maps yol tarifi (`ACTION_VIEW` / `geo:`), mekan paylaşımı (`ACTION_SEND`) ve canlı GPS konumu paylaşımı (`ACTION_SEND`).

## Android Studio'da Çalıştırma
1. Android Studio'da **File → Open** menüsünden `sehir-rehberi` klasörünü açın (`app/google-services.json` projeye dahildir).
2. Gradle senkronizasyonunun tamamlanmasını bekleyin (`compileSdk = 36`, `minSdk = 24`).
3. Bir emülatör veya fiziksel Android cihazda **Run** butonuna basın.
4. Hızlı test için **Hızlı Demo Giriş** (`demo / 1234` veya `ayse / 1234`) kullanabilir veya yeni hesap oluşturabilirsiniz.

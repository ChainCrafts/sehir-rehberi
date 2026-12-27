package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.R
import com.example.model.Place
import com.example.model.PlaceCategory
import com.example.model.Review
import com.example.model.User
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Uygulamanın çevrimdışı öncelikli (offline-first) merkezi veri deposu.
 *
 * Bellek içi ArrayList koleksiyonları ile hızlı erişim sağlar, SharedPreferences + Gson ile
 * internet yokken bile kullanıcı hesaplarını, favorileri, mekanları ve yorumları saklar;
 * internet bağlantısı olduğunda FirebaseSyncManager üzerinden Cloud Firestore ile canlı senkronize olur.
 */
object AppRepository {

    private const val PREFS_NAME = "sehir_rehberi_prefs"
    private const val KEY_FAVORITES_MAP = "favorites_map_json"
    private const val KEY_CURRENT_USER = "current_username"
    private const val KEY_REGISTERED_USERS = "registered_users_json"
    private const val KEY_USER_PLACES = "user_added_places_json"
    private const val KEY_EDITED_PLACES = "edited_seeded_places_json"
    private const val KEY_DELETED_PLACE_IDS = "deleted_place_ids_json"
    private const val KEY_USER_REVIEWS = "user_added_reviews_json"
    private const val KEY_DELETED_REVIEW_IDS = "deleted_review_ids_json"

    private val gson = Gson()
    private var prefs: SharedPreferences? = null
    private var initialized = false

    /** Uygulama genelinde kullanılan bellek içi veri listeleri (ArrayList). */
    val users: ArrayList<User> = arrayListOf()
    val places: ArrayList<Place> = arrayListOf()
    val reviews: ArrayList<Review> = arrayListOf()
    val favorites: ArrayList<String> = arrayListOf()

    private val favoritesByUser: MutableMap<String, ArrayList<String>> = mutableMapOf()
    private val deletedPlaceIds: MutableSet<String> = mutableSetOf()
    private val deletedReviewIds: MutableSet<String> = mutableSetOf()
    private val editedSeededPlaces: MutableMap<String, Place> = mutableMapOf()
    private val changeListeners: MutableList<() -> Unit> = mutableListOf()

    /** Aktif oturum açmış kullanıcı (oturum yoksa null). */
    var currentUser: User? = null
        private set

    /** ViewModel gibi gözlemcilerin gerçek zamanlı bulut değişikliklerinden haberdar olmasını sağlar. */
    fun addChangeListener(listener: () -> Unit) {
        if (!changeListeners.contains(listener)) {
            changeListeners.add(listener)
        }
    }

    /** Kayıtlı veri değişikliği dinleyicisini temizler. */
    fun removeChangeListener(listener: () -> Unit) {
        changeListeners.remove(listener)
    }

    private fun notifyDataChanged() {
        changeListeners.toList().forEach { it.invoke() }
    }

    /**
     * Depoyu uygulama başlangıcında bir kez başlatır: hazır demo verilerini yükler,
     * cihazda kayıtlı kullanıcı değişikliklerini geri getirir ve Firebase senkronizasyonunu açar.
     */
    fun init(context: Context) {
        if (initialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        reloadFromPrefs()

        FirebaseSyncManager.init(
            context = context.applicationContext,
            onPlacesUpdated = { remotePlaces -> applyRemotePlaces(remotePlaces) },
            onReviewsUpdated = { remoteReviews -> applyRemoteReviews(remoteReviews) },
            onFavoritesUpdated = { remoteFavs -> applyRemoteFavorites(remoteFavs) }
        )
        if (currentUser != null) {
            FirebaseSyncManager.resumeSessionIfSignedIn()
        }

        initialized = true
    }

    /** Birim ve Robolectric testleri için depo durumunu temiz ve izole biçimde sıfırlar. */
    internal fun resetForTesting(context: Context, clearPrefs: Boolean = true) {
        FirebaseSyncManager.disableForTesting()
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (clearPrefs) {
            prefs?.edit()?.clear()?.commit()
        }
        initialized = false
        currentUser = null
        favorites.clear()
        favoritesByUser.clear()
        deletedPlaceIds.clear()
        deletedReviewIds.clear()
        editedSeededPlaces.clear()
        reloadFromPrefs()
        initialized = true
    }

    private fun reloadFromPrefs() {
        seedDemoUsers()
        seedDemoPlaces()
        seedDemoReviews()
        loadPersistedState()
    }

    /** Proje kontrolünün hızlı yapılabilmesi için hazır 2 demo kullanıcı hesabı oluşturur. */
    private fun seedDemoUsers() {
        users.clear()
        users.add(
            User(
                id = "user_demo",
                username = "demo",
                password = "1234",
                fullName = "Demo Gezgin"
            )
        )
        users.add(
            User(
                id = "user_ayse",
                username = "ayse",
                password = "1234",
                fullName = "Ayşe Yılmaz"
            )
        )
    }

    /**
     * 5 farklı kategoriye dağılmış 10 adet hazır İzmir mekan ve etkinlik noktasını oluşturur.
     * Gerçek İzmir GPS koordinatları kullanılarak mesafe ve harita testlerinin anlamlı olması sağlanır.
     */
    private fun seedDemoPlaces() {
        places.clear()
        val cafeImg = R.drawable.img_izmir_cafe_1797860606832
        val coworkImg = R.drawable.img_izmir_cowork_1797860609281
        val cultureImg = R.drawable.img_izmir_culture_1797860608985
        val parkImg = R.drawable.img_izmir_park_1797860609790

        places.addAll(
            listOf(
                Place(
                    id = "place_baristocrat",
                    title = "Baristocrat 3rd Wave Kahve",
                    category = PlaceCategory.KAFE,
                    description = "Alsancak’ın sakin ara sokaklarından birinde kendi çekirdeklerini kavuran, taş avlulu ve ferah üçüncü nesil kahve durağı. V60 demlemeleri ve ev yapımı limonlu tartı mutlaka denenmeli.",
                    address = "Kültür Mah. 1388. Sok. No:14, Alsancak / Konak",
                    openingHours = "Her gün 08:30 – 22:30",
                    latitude = 38.4368,
                    longitude = 27.1432,
                    imageResIds = listOf(cafeImg, coworkImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_kizlaragasi",
                    title = "Kızlarağası Hanı Kahvecisi",
                    category = PlaceCategory.KAFE,
                    description = "18. yüzyıldan kalma tarihi Kemeraltı hanının avlusunda fincanda pişirilen geleneksel Türk kahvesi. Tarihle iç içe keyifli bir İzmir molası.",
                    address = "Hisarönü, 906. Sok. Kızlarağası Hanı, Konak",
                    openingHours = "Her gün 08:00 – 20:00",
                    latitude = 38.4198,
                    longitude = 27.1319,
                    imageResIds = listOf(cafeImg, cultureImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_originel_cowork",
                    title = "Originel Coworking & Studio",
                    category = PlaceCategory.CALISMA_ALANI,
                    description = "Bostanlı sahiline bakan yüksek tavanlı, hızlı fiber internetli ve sessiz odaklanma odalarına sahip ortak çalışma alanı. Günlük geçiş ve sınırsız filtre kahve imkanı sunar.",
                    address = "Bostanlı Mah. Cemal Gürsel Cad. No:182, Karşıyaka",
                    openingHours = "Pzt–Cmt 08:00 – 22:00",
                    latitude = 38.4552,
                    longitude = 27.0984,
                    imageResIds = listOf(coworkImg, cafeImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_liman_cowork",
                    title = "Alsancak Liman Çalışma Evi",
                    category = PlaceCategory.CALISMA_ALANI,
                    description = "Yazılımcılar, tasarımcılar ve öğrenciler için ergonomik masalar, toplantı kabinleri ve bol gün ışığı sunan modern çalışma kulübü.",
                    address = "Alsancak Mah. Atatürk Cad. No:312, Konak",
                    openingHours = "Her gün 09:00 – 23:00",
                    latitude = 38.4395,
                    longitude = 27.1476,
                    imageResIds = listOf(coworkImg, parkImg),
                    createdByUsername = "demo"
                ),
                Place(
                    id = "place_havagazi",
                    title = "Tarihi Havagazı Fabrikası Sahnesi",
                    category = PlaceCategory.KONSER,
                    description = "Restore edilmiş endüstriyel taş binaların arasında açık hava caz, indie ve akustik konserlere ev sahipliği yapan eşsiz kültür kampüsü.",
                    address = "Umurbey Mah. Şehitler Cad. No:1518, Alsancak",
                    openingHours = "Etkinlik günleri 17:00 – 23:45",
                    latitude = 38.4426,
                    longitude = 27.1524,
                    imageResIds = listOf(cultureImg, parkImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_aassm",
                    title = "Ahmed Adnan Saygun Sanat Merkezi",
                    category = PlaceCategory.KONSER,
                    description = "Uluslararası akustiğiyle öne çıkan, senfoni orkestrası konserleri, oda müziği resitalleri ve caz gecelerine ev sahipliği yapan İzmir’in öncü konser salonu.",
                    address = "Mehmet Ali Akman Mah. Mithatpaşa Cad. No:1087, Konak",
                    openingHours = "Salı–Pazar 10:00 – 22:00",
                    latitude = 38.3976,
                    longitude = 27.0933,
                    imageResIds = listOf(cultureImg, coworkImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_arkas",
                    title = "Arkas Sanat Merkezi",
                    category = PlaceCategory.SERGI,
                    description = "Kordon’daki tarihi Fransız Konsolosluğu binasında yer alan, yıl boyu ücretsiz gezilebilen prestijli çağdaş ve klasik sanat sergileri.",
                    address = "Alsancak Mah. 1380. Sok. No:1, Kordon / Konak",
                    openingHours = "Salı–Pazar 10:00 – 18:00 (Pzt kapalı)",
                    latitude = 38.4316,
                    longitude = 27.1380,
                    imageResIds = listOf(cultureImg, cafeImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_ksf",
                    title = "İzmir Kültür Sanat Fabrikası",
                    category = PlaceCategory.SERGI,
                    description = "Eski Tekel Tütün Fabrikası’ndan dönüştürülen müze, kütüphane, sergi galerileri ve geniş peyzajlı kültür bahçesi.",
                    address = "Umurbey Mah. Ziya Gökalp Bulv. No:26, Alsancak",
                    openingHours = "Her gün 09:00 – 21:00",
                    latitude = 38.4390,
                    longitude = 27.1499,
                    imageResIds = listOf(cultureImg, parkImg),
                    createdByUsername = "demo"
                ),
                Place(
                    id = "place_kordon",
                    title = "Kordon Boyu & Gündoğdu Çimleri",
                    category = PlaceCategory.PARK,
                    description = "İzmir Körfezi boyunca uzanan palmiyeli sahil yürüyüş yolu, bisiklet şeridi ve gün batımını izlemek için kentin en sevilen buluşma noktası.",
                    address = "Alsancak Mah. 1. Kordon, Gündoğdu Meydanı, Konak",
                    openingHours = "7/24 Açık",
                    latitude = 38.4342,
                    longitude = 27.1394,
                    imageResIds = listOf(parkImg, cafeImg),
                    createdByUsername = "ayse"
                ),
                Place(
                    id = "place_kulturpark",
                    title = "İzmir Kültürpark (Fuar)",
                    category = PlaceCategory.PARK,
                    description = "Şehrin kalbinde asırlık ağaçlar, koşu parkurları, açık hava tiyatrosu ve göletleriyle nefes aldıran dev kent parkı.",
                    address = "Mimar Sinan Mah. Şair Eşref Bulv. No:50, Konak",
                    openingHours = "06:00 – 23:30",
                    latitude = 38.4278,
                    longitude = 27.1470,
                    imageResIds = listOf(parkImg, cultureImg),
                    createdByUsername = "ayse"
                )
            )
        )
    }

    /** Her mekanın ilk açılışta dolu ortalama puan ve yorum listesiyle görünmesi için 20 hazır yorum ekler. */
    private fun seedDemoReviews() {
        reviews.clear()
        reviews.addAll(
            listOf(
                Review("rev_1", "place_baristocrat", "ayse", 5.0f, "Etiyopya V60 harikaydı! Taş avlu sabah saatlerinde çok huzurlu.", "14 Ara 2026"),
                Review("rev_2", "place_baristocrat", "demo", 4.5f, "Baristalar çok ilgili, kahve kavrumu gerçekten taze. Hafta sonu biraz yoğun olabiliyor.", "18 Ara 2026"),

                Review("rev_3", "place_kizlaragasi", "demo", 5.0f, "Fincanda pişen kahvesi ve yanındaki lokumuyla klasik bir İzmir deneyimi.", "11 Ara 2026"),
                Review("rev_4", "place_kizlaragasi", "ayse", 4.5f, "Tarihi atmosferi harika, Kemeraltı gezisi sonrası dinlenmek için birebir.", "16 Ara 2026"),

                Review("rev_5", "place_originel_cowork", "ayse", 5.0f, "Körfez manzarasına karşı çalışmak motivasyonu tavan yapıyor. Wi-Fi hiç kesilmedi.", "15 Ara 2026"),
                Review("rev_6", "place_originel_cowork", "demo", 4.5f, "Sessiz telefon kabinleri ve geniş meşe masaları çok konforlu.", "19 Ara 2026"),

                Review("rev_7", "place_liman_cowork", "demo", 4.5f, "Üniversite projeleri için harika, priz sayısı bol ve kahveleri lezzetli.", "10 Ara 2026"),
                Review("rev_8", "place_liman_cowork", "ayse", 4.0f, "Akşam saatlerine kadar açık olması büyük avantaj.", "17 Ara 2026"),

                Review("rev_9", "place_havagazi", "ayse", 5.0f, "Yaz akşamı açık hava caz konserine geldik, ışıklandırma ve ses sistemi şahaneydi.", "12 Ara 2026"),
                Review("rev_10", "place_havagazi", "demo", 5.0f, "İzmir’in en güzel etkinlik mekanı! Ulaşımı da tramvayla çok kolay.", "19 Ara 2026"),

                Review("rev_11", "place_aassm", "demo", 5.0f, "Büyük salonun akustiği dünya standartlarında. Her sezon en az iki konsere gidiyorum.", "08 Ara 2026"),
                Review("rev_12", "place_aassm", "ayse", 4.5f, "Fuaye alanı çok şık, konser öncesi sergi gezmek de mümkün.", "14 Ara 2026"),

                Review("rev_13", "place_arkas", "ayse", 5.0f, "Sergi kürasyonları her dönem çok özenli. Ücretsiz giriş büyük incelik.", "09 Ara 2026"),
                Review("rev_14", "place_arkas", "demo", 4.5f, "Binanın tarihi dokusu eserlerle harika bir uyum içinde.", "17 Ara 2026"),

                Review("rev_15", "place_ksf", "demo", 4.5f, "Geniş bahçesi, sergi salonları ve kütüphanesiyle bütün gün geçirilebilecek bir alan.", "13 Ara 2026"),
                Review("rev_16", "place_ksf", "ayse", 4.5f, "Atölyeler ve geçici sergiler çok keyifli, kesinlikle uğrayın.", "18 Ara 2026"),

                Review("rev_17", "place_kordon", "ayse", 5.0f, "Gün batımında çimlerde oturup denizi izlemek İzmir’in ruhu resmen.", "15 Ara 2026"),
                Review("rev_18", "place_kordon", "demo", 5.0f, "Sabah koşusu ve akşam yürüyüşü için rakipsiz bir sahil şeridi.", "20 Ara 2026"),

                Review("rev_19", "place_kulturpark", "demo", 4.5f, "Şehrin tam ortasında devasa yeşil alan. Koşu parkuru çok bakımlı.", "11 Ara 2026"),
                Review("rev_20", "place_kulturpark", "ayse", 4.5f, "Hafta sonu sabahları ağaçların altında yürüyüş yapmak harika hissettiriyor.", "16 Ara 2026")
            )
        )
    }

    /** SharedPreferences içindeki JSON kayıtlarını okuyarak çevrimdışı durumları geri yükler. */
    private fun loadPersistedState() {
        val sp = prefs ?: return

        // 1. Yeni kayıt olan kullanıcı hesaplarını geri yükle
        val usersJson = sp.getString(KEY_REGISTERED_USERS, null)
        if (usersJson != null) {
            runCatching {
                val type = object : TypeToken<List<User>>() {}.type
                val restoredUsers: List<User> = gson.fromJson(usersJson, type)
                restoredUsers.forEach { restored ->
                    if (users.none { it.username.equals(restored.username, ignoreCase = true) }) {
                        users.add(restored)
                    }
                }
            }
        }

        // 2. Kullanıcı bazlı favoriler haritasını geri yükle (ilk açılışta demo favorileri ata)
        val favJson = sp.getString(KEY_FAVORITES_MAP, null)
        if (favJson != null) {
            runCatching {
                val type = object : TypeToken<MutableMap<String, ArrayList<String>>>() {}.type
                val restored: MutableMap<String, ArrayList<String>> = gson.fromJson(favJson, type)
                favoritesByUser.clear()
                favoritesByUser.putAll(restored)
            }
        } else {
            favoritesByUser["demo"] = arrayListOf("place_baristocrat", "place_kordon", "place_havagazi")
            favoritesByUser["ayse"] = arrayListOf("place_arkas", "place_originel_cowork")
            persistFavorites()
        }

        // 3. Silinmiş hazır mekan kimliklerini uygula
        val deletedPlacesJson = sp.getString(KEY_DELETED_PLACE_IDS, null)
        if (deletedPlacesJson != null) {
            runCatching {
                val type = object : TypeToken<Set<String>>() {}.type
                val restoredDeleted: Set<String> = gson.fromJson(deletedPlacesJson, type)
                deletedPlaceIds.clear()
                deletedPlaceIds.addAll(restoredDeleted)
                places.removeAll { deletedPlaceIds.contains(it.id) }
            }
        }

        // 4. Düzenlenmiş hazır mekan güncellemelerini uygula
        val editedPlacesJson = sp.getString(KEY_EDITED_PLACES, null)
        if (editedPlacesJson != null) {
            runCatching {
                val type = object : TypeToken<List<Place>>() {}.type
                val restoredEdited: List<Place> = gson.fromJson(editedPlacesJson, type)
                editedSeededPlaces.clear()
                restoredEdited.forEach { updated ->
                    editedSeededPlaces[updated.id] = updated
                    val idx = places.indexOfFirst { it.id == updated.id }
                    if (idx >= 0) {
                        places[idx] = updated
                    }
                }
            }
        }

        // 5. Kullanıcıların eklediği özel mekanları listeye ekle
        val customPlacesJson = sp.getString(KEY_USER_PLACES, null)
        if (customPlacesJson != null) {
            runCatching {
                val type = object : TypeToken<List<Place>>() {}.type
                val restoredPlaces: List<Place> = gson.fromJson(customPlacesJson, type)
                restoredPlaces.forEach { restored ->
                    if (places.none { it.id == restored.id }) {
                        places.add(0, restored)
                    }
                }
            }
        }

        // 6. Silinmiş yorumları filtrele
        val deletedReviewsJson = sp.getString(KEY_DELETED_REVIEW_IDS, null)
        if (deletedReviewsJson != null) {
            runCatching {
                val type = object : TypeToken<Set<String>>() {}.type
                val restoredDeleted: Set<String> = gson.fromJson(deletedReviewsJson, type)
                deletedReviewIds.clear()
                deletedReviewIds.addAll(restoredDeleted)
                reviews.removeAll { deletedReviewIds.contains(it.id) }
            }
        }

        if (deletedPlaceIds.isNotEmpty()) {
            reviews.removeAll { deletedPlaceIds.contains(it.placeId) }
        }

        // 7. Kullanıcıların eklediği yorumları geri yükle
        val customReviewsJson = sp.getString(KEY_USER_REVIEWS, null)
        if (customReviewsJson != null) {
            runCatching {
                val type = object : TypeToken<List<Review>>() {}.type
                val restoredReviews: List<Review> = gson.fromJson(customReviewsJson, type)
                restoredReviews.forEach { restored ->
                    if (!deletedReviewIds.contains(restored.id) &&
                        !deletedPlaceIds.contains(restored.placeId) &&
                        reviews.none { it.id == restored.id }
                    ) {
                        reviews.add(0, restored)
                    }
                }
            }
        }

        // 8. Önceki aktif kullanıcı oturumunu geri yükle
        val savedUsername = sp.getString(KEY_CURRENT_USER, null)
        if (!savedUsername.isNullOrBlank()) {
            currentUser = users.find { it.username.equals(savedUsername, ignoreCase = true) }
            syncActiveFavoritesList()
        }
    }

    /** Firestore'dan gelen güncel mekan listesini yerel hazır mekanlarla birleştirip arayüzü yeniler. */
    internal fun applyRemotePlaces(remotePlaces: List<Place>) {
        val existingLocalUris = places.associate { it.id to it.imageUris }
        val seeded = places.filter { !it.id.startsWith("user_place_") }

        places.clear()
        remotePlaces.forEach { remote ->
            if (!deletedPlaceIds.contains(remote.id)) {
                val mergedUris = if (remote.imageUris.isEmpty()) {
                    existingLocalUris[remote.id].orEmpty()
                } else {
                    remote.imageUris
                }
                places.add(remote.copy(imageUris = mergedUris))
            }
        }
        seeded.forEach { seed ->
            if (places.none { it.id == seed.id }) {
                places.add(seed)
            }
        }
        persistUserAddedPlaces()
        notifyDataChanged()
    }

    /** Firestore'dan gelen güncel yorum listesini yerel hazır yorumlarla birleştirir. */
    private fun applyRemoteReviews(remoteReviews: List<Review>) {
        val seeded = reviews.filter { !it.id.startsWith("user_rev_") }
        reviews.clear()
        remoteReviews.forEach { remote ->
            if (!deletedReviewIds.contains(remote.id) && !deletedPlaceIds.contains(remote.placeId)) {
                reviews.add(remote)
            }
        }
        seeded.forEach { seed ->
            if (reviews.none { it.id == seed.id }) {
                reviews.add(seed)
            }
        }
        persistUserAddedReviews()
        notifyDataChanged()
    }

    /** Firestore'daki kullanıcı favori listesini yerel çevrimdışı önbellekle eşitler. */
    private fun applyRemoteFavorites(remoteFavs: List<String>) {
        val username = currentUser?.username ?: return
        favoritesByUser[username] = ArrayList(remoteFavs.distinct().take(200))
        syncActiveFavoritesList()
        persistFavorites()
        notifyDataChanged()
    }

    private fun persistRegisteredUsers() {
        val customUsers = users.filter { it.id != "user_demo" && it.id != "user_ayse" }
        prefs?.edit()?.putString(KEY_REGISTERED_USERS, gson.toJson(customUsers))?.apply()
    }

    private fun persistFavorites() {
        prefs?.edit()?.putString(KEY_FAVORITES_MAP, gson.toJson(favoritesByUser))?.apply()
    }

    private fun persistUserAddedPlaces() {
        val customPlaces = places.filter { it.id.startsWith("user_place_") }
        prefs?.edit()?.putString(KEY_USER_PLACES, gson.toJson(customPlaces))?.apply()
    }

    private fun persistEditedSeededPlaces() {
        prefs?.edit()?.putString(KEY_EDITED_PLACES, gson.toJson(editedSeededPlaces.values.toList()))?.apply()
    }

    private fun persistDeletedPlaceIds() {
        prefs?.edit()?.putString(KEY_DELETED_PLACE_IDS, gson.toJson(deletedPlaceIds))?.apply()
    }

    private fun persistUserAddedReviews() {
        val customReviews = reviews.filter { it.id.startsWith("user_rev_") }
        prefs?.edit()?.putString(KEY_USER_REVIEWS, gson.toJson(customReviews))?.apply()
    }

    private fun persistDeletedReviewIds() {
        prefs?.edit()?.putString(KEY_DELETED_REVIEW_IDS, gson.toJson(deletedReviewIds))?.apply()
    }

    private fun syncActiveFavoritesList() {
        favorites.clear()
        val username = currentUser?.username ?: return
        val userFavs = favoritesByUser.getOrPut(username) { arrayListOf() }
        favorites.addAll(userFavs)
    }

    private fun upsertLocalUserSession(user: User, rawPassword: String) {
        val existingIdx = users.indexOfFirst { it.username.equals(user.username, ignoreCase = true) }
        val localCopy = user.copy(password = rawPassword)
        if (existingIdx >= 0) {
            users[existingIdx] = localCopy
        } else {
            users.add(localCopy)
        }
        currentUser = localCopy
        syncActiveFavoritesList()
        persistRegisteredUsers()
        prefs?.edit()?.putString(KEY_CURRENT_USER, localCopy.username)?.apply()
    }

    /**
     * Önce Firebase Authentication ile giriş yapmayı dener; internet bağlantısı yoksa
     * yerel kullanıcı listesine düşerek çevrimdışı oturum açma desteği sunar.
     */
    suspend fun loginWithCloud(username: String, password: String): FirebaseAuthOutcome {
        val clean = username.trim().lowercase(Locale.US)
        val demoFullName = when {
            clean == "demo" && password == "1234" -> "Demo Gezgin"
            clean == "ayse" && password == "1234" -> "Ayşe Yılmaz"
            else -> null
        }

        if (FirebaseSyncManager.isFirebaseEnabled) {
            val outcome = FirebaseSyncManager.login(clean, password, demoFallbackFullName = demoFullName)
            if (outcome.user != null) {
                upsertLocalUserSession(outcome.user, password)
                return FirebaseAuthOutcome(user = currentUser)
            }
            if (outcome.failureReason == AuthFailureReason.INVALID_CREDENTIALS) {
                return outcome
            }
        }

        val localUser = login(username, password)
        return if (localUser != null) {
            FirebaseAuthOutcome(user = localUser)
        } else {
            FirebaseAuthOutcome(failureReason = AuthFailureReason.INVALID_CREDENTIALS)
        }
    }

    /**
     * Önce Firebase Authentication üzerinde yeni hesap oluşturur; ağ erişimi yoksa
     * yerel kayıt akışıyla kullanıcıyı cihazda kalıcı olarak kaydeder.
     */
    suspend fun registerWithCloud(username: String, password: String, fullName: String): FirebaseAuthOutcome {
        val clean = username.trim().lowercase(Locale.US)
        if (FirebaseSyncManager.isFirebaseEnabled) {
            val outcome = FirebaseSyncManager.register(clean, password, fullName)
            if (outcome.user != null) {
                upsertLocalUserSession(outcome.user, password)
                return FirebaseAuthOutcome(user = currentUser)
            }
            if (outcome.failureReason == AuthFailureReason.USERNAME_TAKEN) {
                return outcome
            }
        }

        val localUser = register(username, password, fullName)
        return if (localUser != null) {
            FirebaseAuthOutcome(user = localUser)
        } else {
            FirebaseAuthOutcome(failureReason = AuthFailureReason.USERNAME_TAKEN)
        }
    }

    /** Yerel kullanıcı listesinde kullanıcı adı ve şifre doğrulaması yapar. */
    fun login(username: String, password: String): User? {
        val found = users.find {
            it.username.equals(username.trim(), ignoreCase = true) && it.password == password
        }
        if (found != null) {
            currentUser = found
            syncActiveFavoritesList()
            prefs?.edit()?.putString(KEY_CURRENT_USER, found.username)?.apply()
        }
        return found
    }

    /** Benzersiz kullanıcı adıyla yeni yerel hesap oluşturur ve SharedPreferences'a kaydeder. */
    fun register(username: String, password: String, fullName: String): User? {
        val cleanUsername = username.trim().lowercase(Locale.getDefault())
        if (users.any { it.username.equals(cleanUsername, ignoreCase = true) }) {
            return null
        }
        val newUser = User(
            id = "user_${UUID.randomUUID().toString().take(8)}",
            username = cleanUsername,
            password = password,
            fullName = fullName.trim().ifBlank { cleanUsername.replaceFirstChar { it.uppercase() } }
        )
        users.add(newUser)
        currentUser = newUser
        favoritesByUser[cleanUsername] = arrayListOf()
        syncActiveFavoritesList()
        persistRegisteredUsers()
        persistFavorites()
        prefs?.edit()?.putString(KEY_CURRENT_USER, newUser.username)?.apply()
        return newUser
    }

    /** Hem Firebase oturumunu hem de yerel aktif kullanıcı bilgisini sonlandırır. */
    fun logout() {
        FirebaseSyncManager.signOut()
        currentUser = null
        favorites.clear()
        prefs?.edit()?.remove(KEY_CURRENT_USER)?.apply()
    }

    fun isFavorite(placeId: String): Boolean = favorites.contains(placeId)

    /** Mekanın favori durumunu değiştirir, çevrimdışı kaydeder ve Firestore'a senkronize eder. */
    fun toggleFavorite(placeId: String): Boolean {
        val user = currentUser ?: return false
        val userFavs = favoritesByUser.getOrPut(user.username) { arrayListOf() }
        val isNowFavorite = if (userFavs.contains(placeId)) {
            userFavs.remove(placeId)
            false
        } else {
            userFavs.add(0, placeId)
            true
        }
        syncActiveFavoritesList()
        persistFavorites()
        FirebaseSyncManager.syncFavorites(user, userFavs)
        return isNowFavorite
    }

    fun getFavoritePlaceIds(): Set<String> = favorites.toSet()

    fun getPlaceById(placeId: String): Place? = places.find { it.id == placeId }

    /** Bir mekana ait tüm yorumları en yeniden en eskiye sıralı olarak döndürür. */
    fun getReviewsForPlace(placeId: String): List<Review> {
        return reviews.filter { it.placeId == placeId }.sortedByDescending { it.timestamp }
    }

    /** Bir mekanın tüm değerlendirmelerinden ortalama yıldız puanını hesaplar. */
    fun getAverageRating(placeId: String): Float {
        val placeReviews = reviews.filter { it.placeId == placeId }
        if (placeReviews.isEmpty()) return 0f
        return placeReviews.map { it.rating }.average().toFloat()
    }

    /** Detay ekranındaki 5★–1★ ProgressBar puan dağılımı kartı için yıldız sayılarını hesaplar. */
    fun getRatingDistribution(placeId: String): Map<Int, Int> {
        val counts = linkedMapOf(5 to 0, 4 to 0, 3 to 0, 2 to 0, 1 to 0)
        reviews.filter { it.placeId == placeId }.forEach { review ->
            val bucket = review.rating.roundToInt().coerceIn(1, 5)
            counts[bucket] = (counts[bucket] ?: 0) + 1
        }
        return counts
    }

    /** Yeni yıldız puanı ve yorum ekler; hem yerel önbelleğe hem Firestore'a yazar. */
    fun addReview(placeId: String, rating: Float, comment: String): Review {
        val author = currentUser?.username ?: "demo"
        val uid = FirebaseSyncManager.currentFirebaseUid() ?: currentUser?.id.orEmpty()
        val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("tr-TR")).format(Date())
        val review = Review(
            id = "user_rev_${UUID.randomUUID().toString().take(8)}",
            placeId = placeId,
            username = author,
            rating = rating,
            comment = comment.trim(),
            dateLabel = dateLabel,
            authorUid = uid,
            timestamp = System.currentTimeMillis()
        )
        reviews.add(0, review)
        persistUserAddedReviews()
        FirebaseSyncManager.upsertReview(review)
        return review
    }

    /** Yalnızca yorumun sahibinin kendi değerlendirmesini silmesine izin verir. */
    fun deleteReview(reviewId: String): Boolean {
        val target = reviews.find { it.id == reviewId } ?: return false
        val activeUsername = currentUser?.username ?: return false
        val activeUid = FirebaseSyncManager.currentFirebaseUid() ?: currentUser?.id.orEmpty()
        val ownsByUsername = target.username.equals(activeUsername, ignoreCase = true)
        val ownsByUid = target.authorUid.isNotBlank() && target.authorUid == activeUid
        if (!ownsByUsername && !ownsByUid) {
            return false
        }
        val removed = reviews.removeAll { it.id == reviewId }
        if (removed) {
            if (!reviewId.startsWith("user_rev_")) {
                deletedReviewIds.add(reviewId)
                persistDeletedReviewIds()
            } else {
                FirebaseSyncManager.deleteReview(reviewId)
            }
            persistUserAddedReviews()
        }
        return removed
    }

    /** Yeni bir mekan/etkinlik noktası oluşturur, yerel depoya kaydeder ve buluta gönderir. */
    fun addPlace(
        title: String,
        category: PlaceCategory,
        description: String,
        address: String,
        openingHours: String,
        latitude: Double,
        longitude: Double,
        imageUri: String?
    ): Place {
        val author = currentUser?.username ?: "demo"
        val uid = FirebaseSyncManager.currentFirebaseUid() ?: currentUser?.id.orEmpty()
        val uris = if (!imageUri.isNullOrBlank()) listOf(imageUri) else emptyList()
        val place = Place(
            id = "user_place_${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            category = category,
            description = description.trim(),
            address = address.trim(),
            openingHours = openingHours.trim().ifBlank { "09:00 – 22:00" },
            latitude = latitude,
            longitude = longitude,
            imageResIds = listOf(category.defaultImageRes),
            imageUris = uris,
            createdByUsername = author,
            ownerUid = uid,
            createdAt = System.currentTimeMillis()
        )
        places.add(0, place)
        persistUserAddedPlaces()
        FirebaseSyncManager.upsertPlace(place)
        return place
    }

    /** Kullanıcının daha önce eklediği bir mekanı günceller ve değişikliği hem yerel hem bulutta kalıcı kılar. */
    fun updatePlace(
        placeId: String,
        title: String,
        category: PlaceCategory,
        description: String,
        address: String,
        openingHours: String,
        latitude: Double,
        longitude: Double,
        imageUri: String?
    ): Place? {
        val index = places.indexOfFirst { it.id == placeId }
        if (index < 0) return null
        val existing = places[index]
        val updatedUris = if (!imageUri.isNullOrBlank()) listOf(imageUri) else existing.imageUris
        val updatedResIds = if (existing.category != category) {
            listOf(category.defaultImageRes)
        } else {
            existing.imageResIds.ifEmpty { listOf(category.defaultImageRes) }
        }
        val updated = existing.copy(
            title = title.trim(),
            category = category,
            description = description.trim(),
            address = address.trim(),
            openingHours = openingHours.trim().ifBlank { "09:00 – 22:00" },
            latitude = latitude,
            longitude = longitude,
            imageResIds = updatedResIds,
            imageUris = updatedUris
        )
        places[index] = updated
        if (placeId.startsWith("user_place_")) {
            persistUserAddedPlaces()
            FirebaseSyncManager.upsertPlace(updated)
        } else {
            editedSeededPlaces[placeId] = updated
            persistEditedSeededPlaces()
        }
        return updated
    }

    /** Mekanı, ilişkili yorumlarını ve favori kayıtlarını hem cihazdan hem Firestore'dan siler. */
    fun deletePlace(placeId: String): Boolean {
        val removed = places.removeAll { it.id == placeId }
        if (removed) {
            reviews.removeAll { it.placeId == placeId }
            favoritesByUser.values.forEach { it.remove(placeId) }
            if (!placeId.startsWith("user_place_")) {
                deletedPlaceIds.add(placeId)
                editedSeededPlaces.remove(placeId)
                persistDeletedPlaceIds()
                persistEditedSeededPlaces()
            } else {
                FirebaseSyncManager.deletePlace(placeId)
            }
            syncActiveFavoritesList()
            persistFavorites()
            persistUserAddedPlaces()
            persistUserAddedReviews()
        }
        return removed
    }

    /** Profil istatistik kartı için kullanıcının toplam yorum sayısını döndürür. */
    fun getUserReviewCount(username: String): Int {
        return reviews.count { it.username.equals(username, ignoreCase = true) }
    }
}

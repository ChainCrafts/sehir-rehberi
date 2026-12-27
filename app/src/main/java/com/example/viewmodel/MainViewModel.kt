package com.example.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.data.AppRepository
import com.example.data.FirebaseAuthOutcome
import com.example.model.Place
import com.example.model.PlaceCategory
import com.example.model.PlaceUiItem
import com.example.model.Review
import com.example.model.User
import com.example.util.GeoUtils
import com.example.util.PlaceSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Keşfet ekranı Filtrele & Sırala alt sayfasında kullanılan sıralama ölçütleri. */
enum class SortOption {
    NEAREST,
    HIGHEST_RATED,
    MOST_REVIEWED
}

/** Harita kamera konumunu ve yakınlaştırma seviyesini ekran çevirmelerinde koruyan durum sınıfı. */
data class MapCameraState(
    val latitude: Double = GeoUtils.IZMIR_DEFAULT_LAT,
    val longitude: Double = GeoUtils.IZMIR_DEFAULT_LNG,
    val zoomLevel: Double = 13.8
)

/** "Bu alanda ara" ile aranan, haritanın ekranda görünen bölgesinin sınırları. */
data class SearchArea(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double
) {
    fun contains(latitude: Double, longitude: Double): Boolean =
        latitude in south..north && longitude in west..east
}

/**
 * Yeni mekan ekleme veya mevcut mekanı düzenleme formunun tüm alanlarını saklayan taslak sınıfı.
 * ViewModel içinde tutulduğu için ekran döndürüldüğünde yazılan veriler ve seçilen pin kaybolmaz.
 */
data class AddPlaceDraft(
    val editingPlaceId: String? = null,
    val title: String = "",
    val address: String = "",
    val openingHours: String = "",
    val description: String = "",
    val category: PlaceCategory = PlaceCategory.KAFE,
    val pickedLatitude: Double = GeoUtils.IZMIR_DEFAULT_LAT,
    val pickedLongitude: Double = GeoUtils.IZMIR_DEFAULT_LNG,
    val pickedImageUri: String? = null
) {
    val isEditMode: Boolean get() = editingPlaceId != null
}

/**
 * MainActivity kapsamlı (activity-scoped) paylaşımlı ViewModel.
 *
 * Oturum bilgisini, arama/kategori/mesafe/sıralama filtrelerini, canlı GPS koordinatını,
 * harita kamera konumunu, seçili mekan önizlemesini, detay fotoğraf sayfasını ve mekan ekleme
 * taslağını ekran çevirmeleri (configuration changes) boyunca güvenle korur.
 */
class MainViewModel : ViewModel() {

    private val _currentUser = MutableLiveData<User?>(AppRepository.currentUser)
    val currentUser: LiveData<User?> = _currentUser

    private val _userLocation = MutableStateFlow(Pair(GeoUtils.IZMIR_DEFAULT_LAT, GeoUtils.IZMIR_DEFAULT_LNG))
    val userLocation: StateFlow<Pair<Double, Double>> = _userLocation.asStateFlow()

    private val _hasRealGpsFix = MutableLiveData(false)
    val hasRealGpsFix: LiveData<Boolean> = _hasRealGpsFix

    private val _selectedCategory = MutableLiveData<PlaceCategory?>(null)
    val selectedCategory: LiveData<PlaceCategory?> = _selectedCategory

    private val _searchQuery = MutableLiveData("")
    val searchQuery: LiveData<String> = _searchQuery

    private val _sortOption = MutableLiveData(SortOption.NEAREST)
    val sortOption: LiveData<SortOption> = _sortOption

    private val _maxDistanceKm = MutableLiveData(DEFAULT_MAX_DISTANCE_KM)
    val maxDistanceKm: LiveData<Float> = _maxDistanceKm

    private val _favoritesOnly = MutableLiveData(false)
    val favoritesOnly: LiveData<Boolean> = _favoritesOnly

    // null: alan kısıtı yok, tüm şehirde arama yapılır
    private val _searchArea = MutableLiveData<SearchArea?>(null)
    val searchArea: LiveData<SearchArea?> = _searchArea

    private val _isSearchAreaPromptVisible = MutableLiveData(false)
    val isSearchAreaPromptVisible: LiveData<Boolean> = _isSearchAreaPromptVisible

    private val _isListViewMode = MutableLiveData(false)
    val isListViewMode: LiveData<Boolean> = _isListViewMode

    private val _selectedPreviewPlaceId = MutableLiveData<String?>(null)
    val selectedPreviewPlaceId: LiveData<String?> = _selectedPreviewPlaceId

    private val _activeDetailPlaceId = MutableLiveData<String?>(null)
    val activeDetailPlaceId: LiveData<String?> = _activeDetailPlaceId

    private val _filteredPlaces = MutableLiveData<List<PlaceUiItem>>(emptyList())
    val filteredPlaces: LiveData<List<PlaceUiItem>> = _filteredPlaces

    private val _favoritePlaces = MutableLiveData<List<PlaceUiItem>>(emptyList())
    val favoritePlaces: LiveData<List<PlaceUiItem>> = _favoritePlaces

    private val _myAddedPlaces = MutableLiveData<List<PlaceUiItem>>(emptyList())
    val myAddedPlaces: LiveData<List<PlaceUiItem>> = _myAddedPlaces

    private val _activePlaceReviews = MutableLiveData<List<Review>>(emptyList())
    val activePlaceReviews: LiveData<List<Review>> = _activePlaceReviews

    private val _activePlaceDetail = MutableLiveData<PlaceUiItem?>(null)
    val activePlaceDetail: LiveData<PlaceUiItem?> = _activePlaceDetail

    // Ekran döndürme boyunca korunan yardımcı arayüz durumları
    var exploreCameraState: MapCameraState = MapCameraState()
    var hasCenteredOnInitialGps: Boolean = false
    var addPlaceDraft: AddPlaceDraft = AddPlaceDraft()
    var savedSelectedTabIndex: Int = 0
    var authSelectedTabIndex: Int = 0
    var detailPhotoPageIndex: Int = 0

    // Buluttan (Firestore) canlı veri geldiğinde tüm LiveData listelerini otomatik yeniler.
    private val repoChangeListener: () -> Unit = {
        refreshAllData()
    }

    init {
        AppRepository.addChangeListener(repoChangeListener)
        refreshAllData()
    }

    override fun onCleared() {
        super.onCleared()
        AppRepository.removeChangeListener(repoChangeListener)
    }

    /**
     * Depodaki tüm mekanları güncel GPS konumuna göre mesafe, ortalama puan ve favori bilgisiyle
     * zenginleştirir; aktif arama, kategori, mesafe ve sıralama filtrelerini uygular.
     */
    fun refreshAllData() {
        val (userLat, userLng) = _userLocation.value
        val favIds = AppRepository.getFavoritePlaceIds()
        val allItems = AppRepository.places.map { place ->
            PlaceUiItem(
                place = place,
                averageRating = AppRepository.getAverageRating(place.id),
                reviewCount = AppRepository.getReviewsForPlace(place.id).size,
                distanceKm = GeoUtils.distanceInKm(userLat, userLng, place.latitude, place.longitude),
                isFavorite = favIds.contains(place.id)
            )
        }

        val searchTerms = PlaceSearch.toTerms(_searchQuery.value.orEmpty())
        val category = _selectedCategory.value
        val maxDist = _maxDistanceKm.value ?: DEFAULT_MAX_DISTANCE_KM
        val onlyFavs = _favoritesOnly.value == true
        val area = _searchArea.value
        val sort = _sortOption.value ?: SortOption.NEAREST

        // Çoklu filtreleme: kategori + metin araması + maksimum mesafe + sadece favoriler + harita alanı
        val filtered = allItems.filter { item ->
            val matchesCategory = category == null || item.place.category == category
            val matchesQuery = PlaceSearch.matches(item.place, searchTerms)
            val matchesDistance = maxDist >= DEFAULT_MAX_DISTANCE_KM || item.distanceKm <= maxDist.toDouble()
            val matchesFavorite = !onlyFavs || item.isFavorite
            val matchesArea = area == null || area.contains(item.place.latitude, item.place.longitude)
            matchesCategory && matchesQuery && matchesDistance && matchesFavorite && matchesArea
        }

        // Seçili sıralama ölçütüne göre listeyi sırala
        _filteredPlaces.value = when (sort) {
            SortOption.NEAREST -> filtered.sortedBy { it.distanceKm }
            SortOption.HIGHEST_RATED -> filtered.sortedWith(
                compareByDescending<PlaceUiItem> { it.averageRating }
                    .thenByDescending { it.reviewCount }
                    .thenBy { it.distanceKm }
            )
            SortOption.MOST_REVIEWED -> filtered.sortedWith(
                compareByDescending<PlaceUiItem> { it.reviewCount }
                    .thenByDescending { it.averageRating }
                    .thenBy { it.distanceKm }
            )
        }

        _favoritePlaces.value = allItems.filter { it.isFavorite }

        val activeUsername = _currentUser.value?.username
        _myAddedPlaces.value = if (activeUsername != null) {
            allItems.filter { it.place.createdByUsername.equals(activeUsername, ignoreCase = true) }
        } else {
            emptyList()
        }

        // Detay ekranı açıksa puan, yorum veya favori değişimlerini canlı olarak yansıt
        val detailId = _activeDetailPlaceId.value
        if (detailId != null) {
            _activePlaceDetail.value = allItems.find { it.place.id == detailId }
            _activePlaceReviews.value = AppRepository.getReviewsForPlace(detailId)
        }
    }

    /** Firebase Authentication destekli asenkron kullanıcı girişi. */
    suspend fun loginAsync(username: String, password: String): FirebaseAuthOutcome {
        val outcome = AppRepository.loginWithCloud(username, password)
        if (outcome.user != null) {
            _currentUser.value = outcome.user
            refreshAllData()
        }
        return outcome
    }

    /** Firebase Authentication destekli asenkron yeni hesap kaydı. */
    suspend fun registerAsync(
        username: String,
        password: String,
        fullName: String
    ): FirebaseAuthOutcome {
        val outcome = AppRepository.registerWithCloud(username, password, fullName)
        if (outcome.user != null) {
            _currentUser.value = outcome.user
            refreshAllData()
        }
        return outcome
    }

    /** Yerel senkron kullanıcı girişi (çevrimdışı ve birim test kullanımı). */
    fun login(username: String, password: String): User? {
        val user = AppRepository.login(username, password)
        if (user != null) {
            _currentUser.value = user
            refreshAllData()
        }
        return user
    }

    /** Yerel senkron kullanıcı kaydı (çevrimdışı ve birim test kullanımı). */
    fun register(username: String, password: String, fullName: String): User? {
        val user = AppRepository.register(username, password, fullName)
        if (user != null) {
            _currentUser.value = user
            refreshAllData()
        }
        return user
    }

    /** Aktif oturumu sonlandırır ve ekran durumlarını sıfırlar. */
    fun logout() {
        AppRepository.logout()
        _currentUser.value = null
        _selectedPreviewPlaceId.value = null
        _activeDetailPlaceId.value = null
        hasCenteredOnInitialGps = false
        _isSearchAreaPromptVisible.value = false
        resetAdvancedFilters()
        refreshAllData()
    }

    /** Yeni GPS koordinatı geldiğinde mesafeleri ve harita işaretçisini günceller. */
    fun updateUserLocation(latitude: Double, longitude: Double, isRealGps: Boolean) {
        _userLocation.value = Pair(latitude, longitude)
        _hasRealGpsFix.value = isRealGps
        refreshAllData()
    }

    fun setCategoryFilter(category: PlaceCategory?) {
        if (_selectedCategory.value != category) {
            _selectedCategory.value = category
            refreshAllData()
        }
    }

    /** Metin araması değiştiğinde önceki alan kısıtını kaldırır; yeni arama tüm şehirde yapılır. */
    fun setSearchQuery(query: String) {
        if (_searchQuery.value != query) {
            _searchQuery.value = query
            _searchArea.value = null
            refreshAllData()
        }
    }

    /**
     * Klavyeden arama onaylandığında çağrılır: alan kısıtını kaldırıp hazır ve Firebase'den gelen
     * tüm mekanlarda arar. Tek sonuç varsa özet kartını açar ve sonuçları döndürür.
     */
    fun submitSearch(query: String): List<PlaceUiItem> {
        _searchQuery.value = query
        _searchArea.value = null
        _isSearchAreaPromptVisible.value = false
        refreshAllData()
        val results = _filteredPlaces.value.orEmpty()
        val previewId = _selectedPreviewPlaceId.value
        if (results.size == 1) {
            _selectedPreviewPlaceId.value = results.first().place.id
        } else if (previewId != null && results.none { it.place.id == previewId }) {
            _selectedPreviewPlaceId.value = null
        }
        return results
    }

    /** Kullanıcı haritayı hareket ettirdiğinde "Bu alanda ara" düğmesini gösterir. */
    fun onMapMovedByUser() {
        if (_isSearchAreaPromptVisible.value != true) {
            _isSearchAreaPromptVisible.value = true
        }
    }

    /** Seçili filtreleri koruyarak sonuçları verilen harita alanıyla sınırlar ve sonuç sayısını döndürür. */
    fun searchInArea(area: SearchArea): Int {
        _searchArea.value = area
        _isSearchAreaPromptVisible.value = false
        refreshAllData()
        val results = _filteredPlaces.value.orEmpty()
        // Sonuçlarda yer almayan bir mekanın özet kartını açık bırakma
        val previewId = _selectedPreviewPlaceId.value
        if (previewId != null && results.none { it.place.id == previewId }) {
            _selectedPreviewPlaceId.value = null
        }
        return results.size
    }

    /** Filtrele & Sırala BottomSheet üzerinden seçilen gelişmiş filtreleri uygular. */
    fun setAdvancedFilters(sort: SortOption, maxDistanceKm: Float, favoritesOnly: Boolean) {
        _sortOption.value = sort
        _maxDistanceKm.value = maxDistanceKm
        _favoritesOnly.value = favoritesOnly
        refreshAllData()
    }

    /** Harita alanı kısıtı dahil tüm gelişmiş filtreleri varsayılan değerlerine döndürür. */
    fun resetAdvancedFilters() {
        _sortOption.value = SortOption.NEAREST
        _maxDistanceKm.value = DEFAULT_MAX_DISTANCE_KM
        _favoritesOnly.value = false
        _searchArea.value = null
        refreshAllData()
    }

    /** Filtre düğmesinin aktif vurgu rengiyle gösterilip gösterilmeyeceğini belirler. */
    fun hasActiveAdvancedFilters(): Boolean {
        val sort = _sortOption.value ?: SortOption.NEAREST
        val dist = _maxDistanceKm.value ?: DEFAULT_MAX_DISTANCE_KM
        val onlyFavs = _favoritesOnly.value == true
        return sort != SortOption.NEAREST || dist < DEFAULT_MAX_DISTANCE_KM || onlyFavs ||
            _searchArea.value != null
    }

    fun toggleExploreViewMode() {
        _isListViewMode.value = !(_isListViewMode.value ?: false)
    }

    fun selectPreviewPlace(placeId: String?) {
        _selectedPreviewPlaceId.value = placeId
    }

    fun openPlaceDetail(placeId: String) {
        if (_activeDetailPlaceId.value != placeId) {
            detailPhotoPageIndex = 0
        }
        _activeDetailPlaceId.value = placeId
        refreshAllData()
    }

    fun toggleFavorite(placeId: String): Boolean {
        val nowFav = AppRepository.toggleFavorite(placeId)
        refreshAllData()
        return nowFav
    }

    fun addReview(placeId: String, rating: Float, comment: String) {
        AppRepository.addReview(placeId, rating, comment)
        refreshAllData()
    }

    fun deleteReview(reviewId: String): Boolean {
        val removed = AppRepository.deleteReview(reviewId)
        if (removed) {
            refreshAllData()
        }
        return removed
    }

    fun getRatingDistribution(placeId: String): Map<Int, Int> {
        return AppRepository.getRatingDistribution(placeId)
    }

    /** Düzenleme modundan çıkıldığında yeni mekan ekleme taslağını temizler. */
    fun startAddingNewPlace() {
        if (addPlaceDraft.isEditMode) {
            val (lat, lng) = _userLocation.value
            addPlaceDraft = AddPlaceDraft(pickedLatitude = lat, pickedLongitude = lng)
        }
    }

    /** Mevcut bir mekanı düzenlemek üzere tüm alanlarını AddPlaceDraft taslağına doldurur. */
    fun startEditingPlace(place: Place) {
        addPlaceDraft = AddPlaceDraft(
            editingPlaceId = place.id,
            title = place.title,
            address = place.address,
            openingHours = place.openingHours,
            description = place.description,
            category = place.category,
            pickedLatitude = place.latitude,
            pickedLongitude = place.longitude,
            pickedImageUri = place.imageUris.firstOrNull()
        )
    }

    /** Yeni mekanı kaydeder, taslağı sıfırlar ve harita kamerasını yeni eklenen pine odaklar. */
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
        val created = AppRepository.addPlace(
            title = title,
            category = category,
            description = description,
            address = address,
            openingHours = openingHours,
            latitude = latitude,
            longitude = longitude,
            imageUri = imageUri
        )
        addPlaceDraft = AddPlaceDraft()
        exploreCameraState = MapCameraState(created.latitude, created.longitude, 15.2)
        _selectedPreviewPlaceId.value = created.id
        _selectedCategory.value = null
        _searchQuery.value = ""
        _searchArea.value = null
        _isSearchAreaPromptVisible.value = false
        refreshAllData()
        return created
    }

    /** Düzenlenen mekanı kaydeder ve harita kamerasını güncellenen konuma odaklar. */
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
        val updated = AppRepository.updatePlace(
            placeId = placeId,
            title = title,
            category = category,
            description = description,
            address = address,
            openingHours = openingHours,
            latitude = latitude,
            longitude = longitude,
            imageUri = imageUri
        )
        if (updated != null) {
            addPlaceDraft = AddPlaceDraft()
            exploreCameraState = MapCameraState(updated.latitude, updated.longitude, 15.2)
            _selectedPreviewPlaceId.value = updated.id
            _searchArea.value = null
            _isSearchAreaPromptVisible.value = false
            refreshAllData()
        }
        return updated
    }

    fun deletePlace(placeId: String) {
        if (_selectedPreviewPlaceId.value == placeId) {
            _selectedPreviewPlaceId.value = null
        }
        if (_activeDetailPlaceId.value == placeId) {
            _activeDetailPlaceId.value = null
        }
        AppRepository.deletePlace(placeId)
        refreshAllData()
    }

    fun getUserReviewCount(): Int {
        val username = _currentUser.value?.username ?: return 0
        return AppRepository.getUserReviewCount(username)
    }

    /** Harita alt özet kartında gösterilecek seçili mekanın güncel PlaceUiItem modelini döndürür. */
    fun getPreviewPlaceItem(): PlaceUiItem? {
        val id = _selectedPreviewPlaceId.value ?: return null
        return _filteredPlaces.value?.find { it.place.id == id }
            ?: AppRepository.getPlaceById(id)?.let { place ->
                val (lat, lng) = _userLocation.value
                PlaceUiItem(
                    place = place,
                    averageRating = AppRepository.getAverageRating(place.id),
                    reviewCount = AppRepository.getReviewsForPlace(place.id).size,
                    distanceKm = GeoUtils.distanceInKm(lat, lng, place.latitude, place.longitude),
                    isFavorite = AppRepository.isFavorite(place.id)
                )
            }
    }

    companion object {
        const val DEFAULT_MAX_DISTANCE_KM = 25f
    }
}

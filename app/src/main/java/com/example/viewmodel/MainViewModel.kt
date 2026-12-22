package com.example.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.data.AppRepository
import com.example.model.Place
import com.example.model.PlaceCategory
import com.example.model.PlaceUiItem
import com.example.model.Review
import com.example.model.User
import com.example.util.GeoUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SortOption {
    NEAREST,
    HIGHEST_RATED,
    MOST_REVIEWED
}

data class MapCameraState(
    val latitude: Double = GeoUtils.IZMIR_DEFAULT_LAT,
    val longitude: Double = GeoUtils.IZMIR_DEFAULT_LNG,
    val zoomLevel: Double = 13.8
)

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
 * Activity-scoped shared ViewModel preserving auth state, search/category/advanced filters,
 * map camera position, live GPS location, selected place, photo pager index, and add/edit-place
 * form draft across configuration changes and screen rotations.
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

    var exploreCameraState: MapCameraState = MapCameraState()
    var hasCenteredOnInitialGps: Boolean = false
    var addPlaceDraft: AddPlaceDraft = AddPlaceDraft()
    var savedSelectedTabIndex: Int = 0
    var authSelectedTabIndex: Int = 0
    var detailPhotoPageIndex: Int = 0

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

        val query = _searchQuery.value.orEmpty().trim()
        val category = _selectedCategory.value
        val maxDist = _maxDistanceKm.value ?: DEFAULT_MAX_DISTANCE_KM
        val onlyFavs = _favoritesOnly.value == true
        val sort = _sortOption.value ?: SortOption.NEAREST

        val filtered = allItems.filter { item ->
            val matchesCategory = category == null || item.place.category == category
            val matchesQuery = query.isBlank() ||
                item.place.title.contains(query, ignoreCase = true) ||
                item.place.address.contains(query, ignoreCase = true) ||
                item.place.description.contains(query, ignoreCase = true)
            val matchesDistance = maxDist >= DEFAULT_MAX_DISTANCE_KM || item.distanceKm <= maxDist.toDouble()
            val matchesFavorite = !onlyFavs || item.isFavorite
            matchesCategory && matchesQuery && matchesDistance && matchesFavorite
        }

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

        // Keep detail screen live when rating, review, or favorite changes
        val detailId = _activeDetailPlaceId.value
        if (detailId != null) {
            _activePlaceDetail.value = allItems.find { it.place.id == detailId }
            _activePlaceReviews.value = AppRepository.getReviewsForPlace(detailId)
        }
    }

    suspend fun loginAsync(username: String, password: String): com.example.data.FirebaseAuthOutcome {
        val outcome = AppRepository.loginWithCloud(username, password)
        if (outcome.user != null) {
            _currentUser.value = outcome.user
            refreshAllData()
        }
        return outcome
    }

    suspend fun registerAsync(
        username: String,
        password: String,
        fullName: String
    ): com.example.data.FirebaseAuthOutcome {
        val outcome = AppRepository.registerWithCloud(username, password, fullName)
        if (outcome.user != null) {
            _currentUser.value = outcome.user
            refreshAllData()
        }
        return outcome
    }

    fun login(username: String, password: String): User? {
        val user = AppRepository.login(username, password)
        if (user != null) {
            _currentUser.value = user
            refreshAllData()
        }
        return user
    }

    fun register(username: String, password: String, fullName: String): User? {
        val user = AppRepository.register(username, password, fullName)
        if (user != null) {
            _currentUser.value = user
            refreshAllData()
        }
        return user
    }

    fun logout() {
        AppRepository.logout()
        _currentUser.value = null
        _selectedPreviewPlaceId.value = null
        _activeDetailPlaceId.value = null
        hasCenteredOnInitialGps = false
        resetAdvancedFilters()
        refreshAllData()
    }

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

    fun setSearchQuery(query: String) {
        if (_searchQuery.value != query) {
            _searchQuery.value = query
            refreshAllData()
        }
    }

    fun setAdvancedFilters(sort: SortOption, maxDistanceKm: Float, favoritesOnly: Boolean) {
        _sortOption.value = sort
        _maxDistanceKm.value = maxDistanceKm
        _favoritesOnly.value = favoritesOnly
        refreshAllData()
    }

    fun resetAdvancedFilters() {
        _sortOption.value = SortOption.NEAREST
        _maxDistanceKm.value = DEFAULT_MAX_DISTANCE_KM
        _favoritesOnly.value = false
        refreshAllData()
    }

    fun hasActiveAdvancedFilters(): Boolean {
        val sort = _sortOption.value ?: SortOption.NEAREST
        val dist = _maxDistanceKm.value ?: DEFAULT_MAX_DISTANCE_KM
        val onlyFavs = _favoritesOnly.value == true
        return sort != SortOption.NEAREST || dist < DEFAULT_MAX_DISTANCE_KM || onlyFavs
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

    fun startAddingNewPlace() {
        if (addPlaceDraft.isEditMode) {
            val (lat, lng) = _userLocation.value
            addPlaceDraft = AddPlaceDraft(pickedLatitude = lat, pickedLongitude = lng)
        }
    }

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
        // Reset draft & focus camera on the newly added place
        addPlaceDraft = AddPlaceDraft()
        exploreCameraState = MapCameraState(created.latitude, created.longitude, 15.2)
        _selectedPreviewPlaceId.value = created.id
        _selectedCategory.value = null
        _searchQuery.value = ""
        refreshAllData()
        return created
    }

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

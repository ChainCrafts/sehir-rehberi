package com.example.ui.explore

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.R
import com.example.databinding.BottomSheetFilterSortBinding
import com.example.databinding.FragmentExploreMapBinding
import com.example.model.PlaceCategory
import com.example.model.PlaceUiItem
import com.example.ui.adapter.PlaceAdapter
import com.example.util.GeoUtils
import com.example.util.IntentHelper
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.MapCameraState
import com.example.viewmodel.SortOption
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

class ExploreMapFragment : Fragment() {

    private var _binding: FragmentExploreMapBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var listAdapter: PlaceAdapter
    private var locationFallbackNotified = false
    private var shouldCenterOnNextFix = false

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentLocation(centerCamera = true, showSuccessToast = shouldCenterOnNextFix)
        } else {
            applyIzmirFallback(showMessage = true)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExploreMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())

        restoreCameraFromBundle(savedInstanceState)
        applyInsets()
        setupMap()
        setupSearchAndChips()
        setupListRecyclerView()
        setupButtons()
        observeViewModel()

        // Center on the user's live GPS location on initial launch (without overriding panned map on rotation)
        if (savedInstanceState == null && !viewModel.hasCenteredOnInitialGps) {
            requestOrFetchLocation(centerCamera = true, showSuccessToast = false)
        }
    }

    private fun restoreCameraFromBundle(savedInstanceState: Bundle?) {
        savedInstanceState?.let {
            if (it.containsKey(KEY_CAM_LAT) && it.containsKey(KEY_CAM_LNG)) {
                viewModel.exploreCameraState = MapCameraState(
                    latitude = it.getDouble(KEY_CAM_LAT),
                    longitude = it.getDouble(KEY_CAM_LNG),
                    zoomLevel = it.getDouble(KEY_CAM_ZOOM, 13.8)
                )
            }
        }
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.topOverlayContainer) { overlay, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            overlay.updatePadding(top = statusBars.top + 12)
            insets
        }
    }

    private fun setupMap() {
        binding.mapView.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 10.0
            maxZoomLevel = 19.5
            controller.setZoom(viewModel.exploreCameraState.zoomLevel)
            controller.setCenter(
                GeoPoint(
                    viewModel.exploreCameraState.latitude,
                    viewModel.exploreCameraState.longitude
                )
            )
        }
    }

    private fun setupSearchAndChips() {
        // Restore query text across rotations without triggering redundant resets
        val existingQuery = viewModel.searchQuery.value.orEmpty()
        if (existingQuery.isNotEmpty()) {
            binding.searchViewPlaces.setQuery(existingQuery, false)
        }

        binding.searchViewPlaces.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                viewModel.setSearchQuery(query.orEmpty())
                binding.searchViewPlaces.clearFocus()
                return true
            }

            override fun onQueryTextChange(newText: String?): Boolean {
                viewModel.setSearchQuery(newText.orEmpty())
                return true
            }
        })

        // Sync initial checked chip from ViewModel
        val checkedChipId = when (viewModel.selectedCategory.value) {
            null -> R.id.chip_all
            PlaceCategory.KAFE -> R.id.chip_kafe
            PlaceCategory.CALISMA_ALANI -> R.id.chip_calisma
            PlaceCategory.KONSER -> R.id.chip_konser
            PlaceCategory.SERGI -> R.id.chip_sergi
            PlaceCategory.PARK -> R.id.chip_park
        }
        binding.chipGroupCategories.check(checkedChipId)

        binding.chipGroupCategories.setOnCheckedStateChangeListener { _, checkedIds ->
            val selectedId = checkedIds.firstOrNull() ?: R.id.chip_all
            val category = when (selectedId) {
                R.id.chip_kafe -> PlaceCategory.KAFE
                R.id.chip_calisma -> PlaceCategory.CALISMA_ALANI
                R.id.chip_konser -> PlaceCategory.KONSER
                R.id.chip_sergi -> PlaceCategory.SERGI
                R.id.chip_park -> PlaceCategory.PARK
                else -> null
            }
            viewModel.setCategoryFilter(category)
        }
    }

    private fun setupListRecyclerView() {
        listAdapter = PlaceAdapter(
            showDeleteAction = false,
            onPlaceClick = { item ->
                navigateToDetail(item.place.id)
            },
            onFavoriteClick = { item ->
                val added = viewModel.toggleFavorite(item.place.id)
                Snackbar.make(
                    binding.root,
                    if (added) R.string.detail_favorite_added else R.string.detail_favorite_removed,
                    Snackbar.LENGTH_SHORT
                ).show()
            }
        )
        binding.rvExplorePlaces.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = listAdapter
        }
    }

    private fun setupButtons() {
        binding.btnFilterSort.setOnClickListener {
            showFilterSortBottomSheet()
        }

        binding.btnToggleViewMode.setOnClickListener {
            viewModel.toggleExploreViewMode()
        }

        binding.fabShareLocation.setOnClickListener {
            val (lat, lng) = viewModel.userLocation.value
            val displayName = viewModel.currentUser.value?.fullName
            IntentHelper.shareCurrentLocation(requireContext(), lat, lng, displayName)
        }

        binding.fabMyLocation.setOnClickListener {
            requestOrFetchLocation(centerCamera = true, showSuccessToast = true)
        }

        binding.fabAddPlace.setOnClickListener {
            viewModel.startAddingNewPlace()
            findNavController().navigate(R.id.action_explore_to_add)
        }

        binding.btnPreviewClose.setOnClickListener {
            viewModel.selectPreviewPlace(null)
        }

        // Clicking anywhere on the bottom summary card opens the detail screen
        binding.cardPlacePreview.setOnClickListener {
            val previewId = viewModel.selectedPreviewPlaceId.value ?: return@setOnClickListener
            navigateToDetail(previewId)
        }

        binding.btnPreviewDetails.setOnClickListener {
            val previewId = viewModel.selectedPreviewPlaceId.value ?: return@setOnClickListener
            navigateToDetail(previewId)
        }

        binding.btnPreviewFavorite.setOnClickListener {
            val previewId = viewModel.selectedPreviewPlaceId.value ?: return@setOnClickListener
            val added = viewModel.toggleFavorite(previewId)
            Snackbar.make(
                binding.root,
                if (added) R.string.detail_favorite_added else R.string.detail_favorite_removed,
                Snackbar.LENGTH_SHORT
            ).show()
        }

        updateFilterButtonTint()
    }

    private fun showFilterSortBottomSheet() {
        val dialog = BottomSheetDialog(requireContext())
        val sheetBinding = BottomSheetFilterSortBinding.inflate(layoutInflater)
        dialog.setContentView(sheetBinding.root)

        val currentSort = viewModel.sortOption.value ?: SortOption.NEAREST
        val checkedRadioId = when (currentSort) {
            SortOption.NEAREST -> R.id.rb_sort_nearest
            SortOption.HIGHEST_RATED -> R.id.rb_sort_rating
            SortOption.MOST_REVIEWED -> R.id.rb_sort_reviews
        }
        sheetBinding.rgSortOptions.check(checkedRadioId)

        val currentMaxDist = viewModel.maxDistanceKm.value ?: MainViewModel.DEFAULT_MAX_DISTANCE_KM
        sheetBinding.sliderMaxDistance.value = currentMaxDist.coerceIn(1f, MainViewModel.DEFAULT_MAX_DISTANCE_KM)
        updateDistanceSliderLabel(sheetBinding, sheetBinding.sliderMaxDistance.value)

        sheetBinding.sliderMaxDistance.addOnChangeListener { _, value, _ ->
            updateDistanceSliderLabel(sheetBinding, value)
        }

        sheetBinding.switchFavoritesOnly.isChecked = viewModel.favoritesOnly.value == true

        sheetBinding.btnFilterReset.setOnClickListener {
            viewModel.resetAdvancedFilters()
            updateFilterButtonTint()
            dialog.dismiss()
        }

        sheetBinding.btnFilterApply.setOnClickListener {
            val selectedSort = when (sheetBinding.rgSortOptions.checkedRadioButtonId) {
                R.id.rb_sort_rating -> SortOption.HIGHEST_RATED
                R.id.rb_sort_reviews -> SortOption.MOST_REVIEWED
                else -> SortOption.NEAREST
            }
            val selectedDist = sheetBinding.sliderMaxDistance.value
            val favOnly = sheetBinding.switchFavoritesOnly.isChecked
            viewModel.setAdvancedFilters(selectedSort, selectedDist, favOnly)
            updateFilterButtonTint()
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun updateDistanceSliderLabel(sheetBinding: BottomSheetFilterSortBinding, value: Float) {
        sheetBinding.tvDistanceValue.text = if (value >= MainViewModel.DEFAULT_MAX_DISTANCE_KM) {
            getString(R.string.filter_distance_unlimited)
        } else {
            getString(R.string.filter_distance_value, value.toInt())
        }
    }

    private fun updateFilterButtonTint() {
        val colorRes = if (viewModel.hasActiveAdvancedFilters()) {
            R.color.terracotta_secondary
        } else {
            R.color.aegean_primary
        }
        ImageViewCompat.setImageTintList(
            binding.btnFilterSort,
            ColorStateList.valueOf(ContextCompat.getColor(requireContext(), colorRes))
        )
    }

    private fun observeViewModel() {
        viewModel.filteredPlaces.observe(viewLifecycleOwner) { items ->
            listAdapter.submitList(items)
            binding.layoutExploreEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
            renderMapMarkers(items, viewModel.selectedPreviewPlaceId.value)
            updatePreviewCard()
            updateFilterButtonTint()
        }

        viewModel.selectedPreviewPlaceId.observe(viewLifecycleOwner) { selectedId ->
            renderMapMarkers(viewModel.filteredPlaces.value.orEmpty(), selectedId)
            updatePreviewCard()
        }

        viewModel.isListViewMode.observe(viewLifecycleOwner) { isList ->
            binding.listModeContainer.visibility = if (isList) View.VISIBLE else View.GONE
            binding.mapView.visibility = if (isList) View.INVISIBLE else View.VISIBLE
            binding.fabMyLocation.visibility = if (isList) View.GONE else View.VISIBLE
            binding.fabShareLocation.visibility = if (isList) View.GONE else View.VISIBLE
            binding.btnToggleViewMode.setImageResource(
                if (isList) R.drawable.ic_map else R.drawable.ic_list
            )
            binding.btnToggleViewMode.contentDescription = getString(
                if (isList) R.string.explore_toggle_map else R.string.explore_toggle_list
            )
            if (isList) {
                binding.cardPlacePreview.visibility = View.GONE
            } else {
                updatePreviewCard()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.userLocation.collect {
                    renderMapMarkers(
                        viewModel.filteredPlaces.value.orEmpty(),
                        viewModel.selectedPreviewPlaceId.value
                    )
                }
            }
        }
    }

    private fun renderMapMarkers(items: List<PlaceUiItem>, selectedPlaceId: String?) {
        val map = _binding?.mapView ?: return
        val ctx = context ?: return
        map.overlays.clear()

        // Tap anywhere on empty map to dismiss bottom summary card
        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (viewModel.selectedPreviewPlaceId.value != null) {
                    viewModel.selectPreviewPlace(null)
                    return true
                }
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        map.overlays.add(tapOverlay)

        // Draw user's current position marker
        val (userLat, userLng) = viewModel.userLocation.value
        val userMarker = Marker(map).apply {
            position = GeoPoint(userLat, userLng)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            icon = GeoUtils.createUserLocationMarkerDrawable(ctx)
            setInfoWindow(null)
            title = getString(R.string.explore_my_location)
        }
        map.overlays.add(userMarker)

        // Draw distinct category-specific markers for all filtered places
        items.forEach { uiItem ->
            val place = uiItem.place
            val isSelected = place.id == selectedPlaceId
            val marker = Marker(map).apply {
                position = GeoPoint(place.latitude, place.longitude)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = GeoUtils.createCategoryMarkerDrawable(ctx, place.category, isSelected)
                setInfoWindow(null)
                title = place.title
                setOnMarkerClickListener { _, _ ->
                    viewModel.selectPreviewPlace(place.id)
                    map.controller.animateTo(GeoPoint(place.latitude, place.longitude))
                    true
                }
            }
            map.overlays.add(marker)
        }

        map.invalidate()
    }

    private fun updatePreviewCard() {
        val isListMode = viewModel.isListViewMode.value == true
        val item = viewModel.getPreviewPlaceItem()

        if (isListMode || item == null) {
            binding.cardPlacePreview.visibility = View.GONE
            binding.fabStack.visibility = View.VISIBLE
            return
        }

        val ctx = requireContext()
        val place = item.place
        binding.cardPlacePreview.visibility = View.VISIBLE
        binding.fabStack.visibility = View.GONE

        binding.imgPreviewThumb.load(place.getPrimaryImageSource()) {
            crossfade(true)
            placeholder(place.category.defaultImageRes)
            error(place.category.defaultImageRes)
        }

        binding.tvPreviewCategory.text = getString(place.category.labelRes)
        binding.tvPreviewCategory.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, place.category.colorRes)
        )
        binding.tvPreviewTitle.text = place.title
        binding.tvPreviewRating.text = if (item.reviewCount > 0) {
            String.format(Locale.getDefault(), "%.1f (%d)", item.averageRating, item.reviewCount)
        } else {
            "Yeni"
        }
        binding.tvPreviewDistance.text = GeoUtils.formatDistance(ctx, item.distanceKm)
        binding.btnPreviewFavorite.setImageResource(
            if (item.isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline
        )
    }

    private fun navigateToDetail(placeId: String) {
        viewModel.openPlaceDetail(placeId)
        findNavController().navigate(R.id.action_explore_to_detail)
    }

    private fun requestOrFetchLocation(centerCamera: Boolean, showSuccessToast: Boolean) {
        shouldCenterOnNextFix = showSuccessToast
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            fetchCurrentLocation(centerCamera, showSuccessToast)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    @SuppressLint("MissingPermission")
    private fun fetchCurrentLocation(centerCamera: Boolean, showSuccessToast: Boolean) {
        val tokenSource = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
            .addOnSuccessListener { location ->
                if (!isAdded || _binding == null) return@addOnSuccessListener
                if (location != null) {
                    onRealGpsFound(location.latitude, location.longitude, centerCamera, showSuccessToast)
                } else {
                    fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                        if (!isAdded || _binding == null) return@addOnSuccessListener
                        if (lastLoc != null) {
                            onRealGpsFound(lastLoc.latitude, lastLoc.longitude, centerCamera, showSuccessToast)
                        } else {
                            applyIzmirFallback(showMessage = showSuccessToast)
                        }
                    }.addOnFailureListener {
                        applyIzmirFallback(showMessage = showSuccessToast)
                    }
                }
            }
            .addOnFailureListener {
                applyIzmirFallback(showMessage = showSuccessToast)
            }
    }

    private fun onRealGpsFound(lat: Double, lng: Double, centerCamera: Boolean, showSuccessToast: Boolean) {
        viewModel.updateUserLocation(lat, lng, isRealGps = true)
        if (centerCamera) {
            viewModel.hasCenteredOnInitialGps = true
            viewModel.exploreCameraState = MapCameraState(lat, lng, 14.8)
            val target = GeoPoint(lat, lng)
            binding.mapView.controller.animateTo(target, 14.8, 500L)
            if (showSuccessToast) {
                Snackbar.make(binding.root, R.string.explore_location_found, Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun applyIzmirFallback(showMessage: Boolean) {
        if (!isAdded || _binding == null) return
        viewModel.hasCenteredOnInitialGps = true
        viewModel.updateUserLocation(
            GeoUtils.IZMIR_DEFAULT_LAT,
            GeoUtils.IZMIR_DEFAULT_LNG,
            isRealGps = false
        )
        binding.mapView.controller.animateTo(GeoUtils.defaultIzmirGeoPoint(), 13.8, 500L)
        if (showMessage && !locationFallbackNotified) {
            locationFallbackNotified = true
            Snackbar.make(binding.root, R.string.explore_location_fallback, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        val center = binding.mapView.mapCenter
        viewModel.exploreCameraState = MapCameraState(
            latitude = center.latitude,
            longitude = center.longitude,
            zoomLevel = binding.mapView.zoomLevelDouble
        )
        binding.mapView.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.mapView?.let { map ->
            val center = map.mapCenter
            outState.putDouble(KEY_CAM_LAT, center.latitude)
            outState.putDouble(KEY_CAM_LNG, center.longitude)
            outState.putDouble(KEY_CAM_ZOOM, map.zoomLevelDouble)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val KEY_CAM_LAT = "explore_cam_lat"
        private const val KEY_CAM_LNG = "explore_cam_lng"
        private const val KEY_CAM_ZOOM = "explore_cam_zoom"
    }
}

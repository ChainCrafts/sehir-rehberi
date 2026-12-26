package com.example.ui.add

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import coil.load
import com.example.R
import com.example.databinding.FragmentAddPlaceBinding
import com.example.model.PlaceCategory
import com.example.util.GeoUtils
import com.example.viewmodel.MainViewModel
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.snackbar.Snackbar
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.io.FileOutputStream

/**
 * Ekran 4 — Yeni Mekan / Etkinlik Ekleme ve Düzenleme Ekranı (AddPlaceScreen).
 *
 * Harita üzerindeki + butonundan yeni mekan eklemek veya Profil > Eklediklerim sekmesinden
 * mevcut bir mekanı düzenlemek için açılır. Etkileşimli haritada dokunarak nokta seçme,
 * "Mevcut Konumumu Kullan" GPS butonu, Android Photo Picker (PickVisualMedia) ile fotoğraf
 * yükleme ve kategori/açıklama doğrulaması sunar. Form verileri ViewModel taslağında
 * tutulduğu için ekran çevirmesinde kaybolmaz.
 */
class AddPlaceFragment : Fragment() {

    private var _binding: FragmentAddPlaceBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var pickedMarker: Marker? = null
    private var savedZoomLevel = 14.5

    // Modern Android Photo Picker ile izin istemeden galeriden fotoğraf seçme başlatıcısı
    private val pickPhotoLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && isAdded) {
            val persistedPath = copyPickedPhotoLocally(uri) ?: uri.toString()
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(pickedImageUri = persistedPath)
            updatePhotoPreview()
        }
    }

    // "Mevcut Konumumu Kullan" tıklandığında GPS izni talep eden başlatıcı
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchGpsForPicker()
        } else {
            Snackbar.make(binding.root, R.string.explore_location_fallback, Snackbar.LENGTH_SHORT).show()
            movePickedLocation(GeoUtils.IZMIR_DEFAULT_LAT, GeoUtils.IZMIR_DEFAULT_LNG, animate = true)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddPlaceBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(requireActivity())

        savedInstanceState?.let {
            savedZoomLevel = it.getDouble(KEY_PICKER_ZOOM, 14.5)
        }

        applyInsets()
        restoreDraftToUi()
        setupMapPicker()
        setupCategoryChips()
        setupFormListeners()
        setupButtons()
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.addTopBar) { bar, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            bar.updatePadding(top = statusBars.top + 10)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.scrollAddPlace) { scroll, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            scroll.updatePadding(bottom = navBars.bottom + 32)
            insets
        }
    }

    /** ViewModel içindeki AddPlaceDraft taslağını (yeni ekleme veya düzenleme) tüm form alanlarına yansıtır. */
    private fun restoreDraftToUi() {
        val draft = viewModel.addPlaceDraft
        binding.tvAddHeaderTitle.setText(
            if (draft.isEditMode) R.string.edit_place_title else R.string.add_place_title
        )
        binding.btnPublishPlace.setText(
            if (draft.isEditMode) R.string.edit_place_submit else R.string.add_place_submit
        )

        binding.etPlaceName.setText(draft.title)
        binding.etPlaceAddress.setText(draft.address)
        binding.etPlaceHours.setText(draft.openingHours)
        binding.etPlaceDesc.setText(draft.description)

        val chipId = when (draft.category) {
            PlaceCategory.KAFE -> R.id.chip_add_kafe
            PlaceCategory.CALISMA_ALANI -> R.id.chip_add_calisma
            PlaceCategory.KONSER -> R.id.chip_add_konser
            PlaceCategory.SERGI -> R.id.chip_add_sergi
            PlaceCategory.PARK -> R.id.chip_add_park
        }
        binding.chipGroupAddCategory.check(chipId)
        updatePhotoPreview()
    }

    /**
     * Etkileşimli harita konum seçicisini kurar.
     * NestedScrollView içinde harita sürüklenirken kaydırma çakışmasını önlemek için
     * `requestDisallowInterceptTouchEvent` kullanır.
     */
    @SuppressLint("ClickableViewAccessibility")
    private fun setupMapPicker() {
        val draft = viewModel.addPlaceDraft
        val initialPoint = GeoPoint(draft.pickedLatitude, draft.pickedLongitude)

        binding.mapPicker.apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 10.0
            maxZoomLevel = 19.0
            controller.setZoom(savedZoomLevel)
            controller.setCenter(initialPoint)

            // Harita üzerinde parmak hareket ederken üst NestedScrollView'un olayı yakalamasını engeller.
            setOnTouchListener { v, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                }
                false
            }
        }

        // Haritada herhangi bir noktaya tek dokunuşla pin konumunu taşır.
        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p != null) {
                    movePickedLocation(p.latitude, p.longitude, animate = false)
                    return true
                }
                return false
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        binding.mapPicker.overlays.add(tapOverlay)

        pickedMarker = Marker(binding.mapPicker).apply {
            position = initialPoint
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            icon = GeoUtils.createCategoryMarkerDrawable(requireContext(), draft.category, isSelected = true)
            setInfoWindow(null)
        }
        binding.mapPicker.overlays.add(pickedMarker)
        binding.mapPicker.invalidate()
        updateCoordinateLabel(draft.pickedLatitude, draft.pickedLongitude)
    }

    /** Seçilen koordinatı ViewModel taslağına, harita pinine ve alt koordinat etiketine yansıtır. */
    private fun movePickedLocation(lat: Double, lng: Double, animate: Boolean) {
        viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(
            pickedLatitude = lat,
            pickedLongitude = lng
        )
        val geoPoint = GeoPoint(lat, lng)
        pickedMarker?.position = geoPoint
        if (animate) {
            binding.mapPicker.controller.animateTo(geoPoint, 15.5, 450L)
        }
        binding.mapPicker.invalidate()
        updateCoordinateLabel(lat, lng)
    }

    private fun updateCoordinateLabel(lat: Double, lng: Double) {
        binding.tvPickedCoords.text = getString(R.string.add_place_selected_coords, lat, lng)
    }

    /** Kategori çipi değiştiğinde harita pin ikonunu ve varsayılan önizleme görselini anında günceller. */
    private fun setupCategoryChips() {
        binding.chipGroupAddCategory.setOnCheckedStateChangeListener { _, checkedIds ->
            val category = when (checkedIds.firstOrNull()) {
                R.id.chip_add_calisma -> PlaceCategory.CALISMA_ALANI
                R.id.chip_add_konser -> PlaceCategory.KONSER
                R.id.chip_add_sergi -> PlaceCategory.SERGI
                R.id.chip_add_park -> PlaceCategory.PARK
                else -> PlaceCategory.KAFE
            }
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(category = category)
            pickedMarker?.icon = GeoUtils.createCategoryMarkerDrawable(
                requireContext(),
                category,
                isSelected = true
            )
            binding.mapPicker.invalidate()
            updatePhotoPreview()
        }
    }

    /** Yazılan her karakteri ViewModel taslağına kaydederek ekran çevirmesinde veri kaybını önler. */
    private fun setupFormListeners() {
        binding.etPlaceName.doAfterTextChanged {
            binding.tilPlaceName.error = null
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(title = it?.toString().orEmpty())
        }
        binding.etPlaceAddress.doAfterTextChanged {
            binding.tilPlaceAddress.error = null
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(address = it?.toString().orEmpty())
        }
        binding.etPlaceHours.doAfterTextChanged {
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(openingHours = it?.toString().orEmpty())
        }
        binding.etPlaceDesc.doAfterTextChanged {
            binding.tilPlaceDesc.error = null
            viewModel.addPlaceDraft = viewModel.addPlaceDraft.copy(description = it?.toString().orEmpty())
        }
    }

    private fun setupButtons() {
        binding.btnAddBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.btnUseCurrentGps.setOnClickListener {
            requestGpsOrFetch()
        }

        binding.btnPickPhoto.setOnClickListener {
            pickPhotoLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnPublishPlace.setOnClickListener {
            submitPlaceForm()
        }
    }

    private fun updatePhotoPreview() {
        val draft = viewModel.addPlaceDraft
        val uriStr = draft.pickedImageUri
        if (!uriStr.isNullOrBlank()) {
            binding.imgPickedPhoto.load(Uri.parse(uriStr)) {
                crossfade(true)
                error(draft.category.defaultImageRes)
            }
            binding.btnPickPhoto.setText(R.string.add_place_change_photo)
        } else {
            binding.imgPickedPhoto.load(draft.category.defaultImageRes) {
                crossfade(true)
            }
            binding.btnPickPhoto.setText(R.string.add_place_pick_photo)
        }
    }

    /**
     * Kullanıcının galeriden seçtiği fotoğrafı uygulamanın özel `filesDir/place_photos` dizinine
     * kopyalar; böylece geçici URI izinleri sona erse bile fotoğraf uygulama yeniden açıldığında görünür kalır.
     */
    private fun copyPickedPhotoLocally(sourceUri: Uri): String? {
        return runCatching {
            val ctx = requireContext()
            val dir = File(ctx.filesDir, "place_photos").apply { mkdirs() }
            val destFile = File(dir, "place_${System.currentTimeMillis()}.jpg")
            ctx.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(destFile).toString()
        }.getOrNull()
    }

    private fun requestGpsOrFetch() {
        val fineGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            fetchGpsForPicker()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    /** Yüksek doğruluklu GPS koordinatını alıp harita seçicisini kullanıcının bulunduğu noktaya taşır. */
    @SuppressLint("MissingPermission")
    private fun fetchGpsForPicker() {
        val tokenSource = CancellationTokenSource()
        fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
            .addOnSuccessListener { location ->
                if (!isAdded || _binding == null) return@addOnSuccessListener
                if (location != null) {
                    viewModel.updateUserLocation(location.latitude, location.longitude, isRealGps = true)
                    movePickedLocation(location.latitude, location.longitude, animate = true)
                    Snackbar.make(binding.root, R.string.explore_location_found, Snackbar.LENGTH_SHORT).show()
                } else {
                    val (lat, lng) = viewModel.userLocation.value
                    movePickedLocation(lat, lng, animate = true)
                }
            }
            .addOnFailureListener {
                if (!isAdded || _binding == null) return@addOnFailureListener
                val (lat, lng) = viewModel.userLocation.value
                movePickedLocation(lat, lng, animate = true)
            }
    }

    /** Zorunlu form alanlarını doğrular; moda göre yeni mekan ekler veya mevcut mekanı günceller. */
    private fun submitPlaceForm() {
        val draft = viewModel.addPlaceDraft
        var valid = true

        if (draft.title.isBlank()) {
            binding.tilPlaceName.error = getString(R.string.add_place_error_title)
            valid = false
        }
        if (draft.address.isBlank()) {
            binding.tilPlaceAddress.error = getString(R.string.add_place_error_address)
            valid = false
        }
        if (draft.description.isBlank()) {
            binding.tilPlaceDesc.error = getString(R.string.add_place_error_desc)
            valid = false
        }
        if (!valid) return

        val editingId = draft.editingPlaceId
        val resultTitle = if (editingId != null) {
            viewModel.updatePlace(
                placeId = editingId,
                title = draft.title,
                category = draft.category,
                description = draft.description,
                address = draft.address,
                openingHours = draft.openingHours,
                latitude = draft.pickedLatitude,
                longitude = draft.pickedLongitude,
                imageUri = draft.pickedImageUri
            )?.title ?: draft.title
        } else {
            viewModel.addPlace(
                title = draft.title,
                category = draft.category,
                description = draft.description,
                address = draft.address,
                openingHours = draft.openingHours,
                latitude = draft.pickedLatitude,
                longitude = draft.pickedLongitude,
                imageUri = draft.pickedImageUri
            ).title
        }

        val messageRes = if (editingId != null) R.string.edit_place_success else R.string.add_place_success
        Snackbar.make(
            requireActivity().findViewById(android.R.id.content),
            getString(messageRes, resultTitle),
            Snackbar.LENGTH_LONG
        ).show()

        findNavController().navigateUp()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.mapPicker?.let { map ->
            outState.putDouble(KEY_PICKER_ZOOM, map.zoomLevelDouble)
        }
    }

    override fun onResume() {
        super.onResume()
        binding.mapPicker.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapPicker.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val KEY_PICKER_ZOOM = "add_picker_zoom"
    }
}

package com.example.ui.saved

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.R
import com.example.databinding.FragmentSavedPlacesBinding
import com.example.model.PlaceUiItem
import com.example.ui.adapter.PlaceAdapter
import com.example.util.IntentHelper
import com.example.viewmodel.MainViewModel
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout

/**
 * Ekran 5 — Kaydedilenler ve Profil Ekranı (SavedPlacesScreen).
 *
 * Kullanıcının profil bilgilerini ve istatistiklerini (kayıtlı, eklenen, yorum sayısı) gösterir;
 * "Kaydedilenler" sekmesinde favoriye aldığı mekanları çevrimdışı listeler, "Eklediklerim"
 * sekmesinde ise kendi eklediği noktaları düzenleme ve onay dialoguyla silme imkanı sunar.
 * Katlanabilir AppBarLayout yapısı sayesinde yatay ekranda da rahatça kaydırılabilir.
 */
class SavedPlacesFragment : Fragment() {

    private var _binding: FragmentSavedPlacesBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var favoritesAdapter: PlaceAdapter
    private lateinit var myPlacesAdapter: PlaceAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSavedPlacesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        applyInsets()
        setupAdapters()
        setupTabs(savedInstanceState)
        setupProfileActions()
        observeData()
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.savedRoot) { root, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            root.updatePadding(top = statusBars.top)
            insets
        }
    }

    /** "Kaydedilenler" ve "Eklediklerim" sekmeleri için iki ayrı PlaceAdapter örneği hazırlar. */
    private fun setupAdapters() {
        favoritesAdapter = PlaceAdapter(
            showDeleteAction = false,
            onPlaceClick = { item -> openDetail(item) },
            onFavoriteClick = { item -> toggleFavorite(item) }
        )

        myPlacesAdapter = PlaceAdapter(
            showDeleteAction = true,
            onPlaceClick = { item -> openDetail(item) },
            onFavoriteClick = { item -> toggleFavorite(item) },
            onEditClick = { item -> editPlace(item) },
            onDeleteClick = { item -> confirmDeletePlace(item) }
        )

        binding.rvSavedPlaces.layoutManager = LinearLayoutManager(requireContext())
    }

    /** TabLayout sekmelerini kurar ve ekran döndürmede aktif sekme indeksini geri yükler. */
    private fun setupTabs(savedInstanceState: Bundle?) {
        val restoredTab = savedInstanceState?.getInt(KEY_SAVED_TAB, viewModel.savedSelectedTabIndex)
            ?: viewModel.savedSelectedTabIndex

        binding.tabSavedSections.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                viewModel.savedSelectedTabIndex = tab.position
                renderActiveTab()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        binding.tabSavedSections.getTabAt(restoredTab)?.select()
        renderActiveTab()
    }

    /** Profil kartındaki "Konumumu Paylaş" (örtülü intent) ve "Çıkış Yap" düğmelerini bağlar. */
    private fun setupProfileActions() {
        binding.btnProfileShareLocation.setOnClickListener {
            val (lat, lng) = viewModel.userLocation.value
            val displayName = viewModel.currentUser.value?.fullName
            IntentHelper.shareCurrentLocation(requireContext(), lat, lng, displayName)
        }

        binding.btnLogout.setOnClickListener {
            viewModel.logout()
            findNavController().navigate(R.id.action_saved_to_auth)
        }
    }

    /** Kullanıcı profili, favoriler ve eklenen mekanlar LiveData akışlarını canlı izler. */
    private fun observeData() {
        viewModel.currentUser.observe(viewLifecycleOwner) { user ->
            if (user == null) return@observe
            binding.tvProfileFullname.text = user.fullName
            binding.tvProfileUsername.text = "@${user.username} • ${user.city}"
            val initials = user.fullName
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .map { it.first().uppercaseChar() }
                .joinToString("")
                .ifBlank { user.username.take(2).uppercase() }
            binding.tvProfileAvatar.text = initials
            binding.tvStatReviewsCount.text = viewModel.getUserReviewCount().toString()
        }

        viewModel.favoritePlaces.observe(viewLifecycleOwner) { favs ->
            favoritesAdapter.submitList(favs)
            binding.tvStatFavoritesCount.text = favs.size.toString()
            binding.tvStatReviewsCount.text = viewModel.getUserReviewCount().toString()
            renderActiveTab()
        }

        viewModel.myAddedPlaces.observe(viewLifecycleOwner) { mine ->
            myPlacesAdapter.submitList(mine)
            binding.tvStatAddedCount.text = mine.size.toString()
            renderActiveTab()
        }
    }

    /** Seçili sekmeye göre RecyclerView adaptörünü ve boş durum mesajını günceller. */
    private fun renderActiveTab() {
        val showingFavorites = viewModel.savedSelectedTabIndex == 0
        if (showingFavorites) {
            if (binding.rvSavedPlaces.adapter !== favoritesAdapter) {
                binding.rvSavedPlaces.adapter = favoritesAdapter
            }
            val list = viewModel.favoritePlaces.value.orEmpty()
            binding.layoutSavedEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            binding.tvSavedEmptyTitle.setText(R.string.saved_empty_favorites_title)
            binding.tvSavedEmptySubtitle.setText(R.string.saved_empty_favorites_subtitle)
        } else {
            if (binding.rvSavedPlaces.adapter !== myPlacesAdapter) {
                binding.rvSavedPlaces.adapter = myPlacesAdapter
            }
            val list = viewModel.myAddedPlaces.value.orEmpty()
            binding.layoutSavedEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
            binding.tvSavedEmptyTitle.setText(R.string.saved_empty_added_title)
            binding.tvSavedEmptySubtitle.setText(R.string.saved_empty_added_subtitle)
        }
    }

    private fun openDetail(item: PlaceUiItem) {
        viewModel.openPlaceDetail(item.place.id)
        findNavController().navigate(R.id.action_saved_to_detail)
    }

    /** Seçilen mekanı düzenleme modunda AddPlaceFragment ekranında açar. */
    private fun editPlace(item: PlaceUiItem) {
        viewModel.startEditingPlace(item.place)
        findNavController().navigate(R.id.action_saved_to_add)
    }

    private fun toggleFavorite(item: PlaceUiItem) {
        val added = viewModel.toggleFavorite(item.place.id)
        Snackbar.make(
            binding.root,
            if (added) R.string.detail_favorite_added else R.string.detail_favorite_removed,
            Snackbar.LENGTH_SHORT
        ).show()
    }

    /** Yanlışlıkla silmeyi önlemek için MaterialAlertDialogBuilder ile onay penceresi gösterir. */
    private fun confirmDeletePlace(item: PlaceUiItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.saved_delete_confirm_title)
            .setMessage(getString(R.string.saved_delete_confirm_message, item.place.title))
            .setNegativeButton(R.string.saved_delete_confirm_negative, null)
            .setPositiveButton(R.string.saved_delete_confirm_positive) { _, _ ->
                viewModel.deletePlace(item.place.id)
                Snackbar.make(binding.root, R.string.saved_delete_done, Snackbar.LENGTH_SHORT).show()
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.let {
            outState.putInt(KEY_SAVED_TAB, it.tabSavedSections.selectedTabPosition)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val KEY_SAVED_TAB = "saved_tab_index"
    }
}

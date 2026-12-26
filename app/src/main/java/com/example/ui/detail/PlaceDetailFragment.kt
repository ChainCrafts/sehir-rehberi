package com.example.ui.detail

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.example.R
import com.example.databinding.FragmentPlaceDetailBinding
import com.example.model.PlaceUiItem
import com.example.ui.adapter.PhotoCarouselAdapter
import com.example.ui.adapter.ReviewAdapter
import com.example.util.GeoUtils
import com.example.util.IntentHelper
import com.example.viewmodel.MainViewModel
import com.google.android.material.snackbar.Snackbar
import java.util.Locale

/**
 * Ekran 3 — Mekan / Etkinlik Detay Ekranı (PlaceDetailScreen).
 *
 * Haritadaki özet karta veya liste öğesine tıklandığında açılır.
 * ViewPager2 fotoğraf galerisi, ortalama puan, 5★–1★ puan dağılımı (ProgressBar), çalışma saatleri,
 * açık adres, Google Maps'i tetikleyen "Yol Tarifi Al" örtülü intent'i, "Paylaş" örtülü intent'i,
 * 1–5 yıldız değerlendirme formu (RatingBar) ve RecyclerView yorum listesini içerir.
 */
class PlaceDetailFragment : Fragment() {

    private var _binding: FragmentPlaceDetailBinding? = null
    private val binding get() = _binding!!
    private val viewModel: MainViewModel by activityViewModels()

    private lateinit var reviewAdapter: ReviewAdapter
    private var carouselAdapter: PhotoCarouselAdapter? = null
    private var currentPhotoCount = 0
    private var lastLoadedPlaceId: String? = null
    private var restoredPhotoPage = 0

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPlaceDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Ekran çevrildiğinde kullanıcının baktığı fotoğraf karusel indeksini korur.
        restoredPhotoPage = savedInstanceState?.getInt(KEY_PHOTO_PAGE, viewModel.detailPhotoPageIndex)
            ?: viewModel.detailPhotoPageIndex

        applyInsets()
        setupRecyclerView()
        setupReviewComposer(savedInstanceState)
        setupNavigationAndActions()
        observePlaceDetail()
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.detailTopBar) { bar, insets ->
            val statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars())
            bar.updatePadding(top = statusBars.top + 12)
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(binding.detailScroll) { scroll, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            scroll.updatePadding(bottom = navBars.bottom + 32)
            insets
        }
    }

    /** Kullanıcı yorumlarını listeleyen RecyclerView ve kendi yorumunu silme işlevini hazırlar. */
    private fun setupRecyclerView() {
        reviewAdapter = ReviewAdapter(
            currentUsernameProvider = { viewModel.currentUser.value?.username },
            onDeleteReviewClick = { review ->
                if (viewModel.deleteReview(review.id)) {
                    Snackbar.make(binding.root, R.string.detail_review_deleted, Snackbar.LENGTH_SHORT).show()
                }
            }
        )
        binding.rvReviews.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = reviewAdapter
        }
    }

    /** 1–5 yıldız RatingBar ve yorum giriş alanını kurar; ekran döndürmede taslak yorumu geri yükler. */
    private fun setupReviewComposer(savedInstanceState: Bundle?) {
        savedInstanceState?.let {
            binding.ratingBarInput.rating = it.getFloat(KEY_REVIEW_RATING, 5f)
            binding.etReviewComment.setText(it.getString(KEY_REVIEW_COMMENT, ""))
        }

        binding.etReviewComment.doAfterTextChanged {
            binding.tilReviewComment.error = null
        }

        binding.btnSubmitReview.setOnClickListener {
            val detailItem = viewModel.activePlaceDetail.value ?: return@setOnClickListener
            val rating = binding.ratingBarInput.rating
            val comment = binding.etReviewComment.text?.toString()?.trim().orEmpty()

            if (rating < 1f) {
                Snackbar.make(binding.root, R.string.detail_review_error_rating, Snackbar.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (comment.isBlank()) {
                binding.tilReviewComment.error = getString(R.string.detail_review_error_comment)
                return@setOnClickListener
            }

            viewModel.addReview(detailItem.place.id, rating, comment)
            binding.etReviewComment.setText("")
            binding.ratingBarInput.rating = 5f
            Snackbar.make(binding.root, R.string.detail_review_added, Snackbar.LENGTH_SHORT).show()
        }
    }

    /** Geri, Favori, Yol Tarifi Al (Google Maps Örtülü Intent) ve Paylaş (ACTION_SEND) düğmelerini bağlar. */
    private fun setupNavigationAndActions() {
        binding.btnDetailBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.btnDetailFavorite.setOnClickListener {
            val item = viewModel.activePlaceDetail.value ?: return@setOnClickListener
            val added = viewModel.toggleFavorite(item.place.id)
            Snackbar.make(
                binding.root,
                if (added) R.string.detail_favorite_added else R.string.detail_favorite_removed,
                Snackbar.LENGTH_SHORT
            ).show()
        }

        binding.btnDirections.setOnClickListener {
            val item = viewModel.activePlaceDetail.value ?: return@setOnClickListener
            IntentHelper.openDirections(requireContext(), item.place)
        }

        binding.btnShare.setOnClickListener {
            val item = viewModel.activePlaceDetail.value ?: return@setOnClickListener
            IntentHelper.sharePlace(requireContext(), item.place, item.averageRating)
        }
    }

    /** Mekan detayı ve yorum listesi LiveData akışlarını izleyip arayüzü canlı günceller. */
    private fun observePlaceDetail() {
        viewModel.activePlaceDetail.observe(viewLifecycleOwner) { item ->
            if (item == null) {
                findNavController().navigateUp()
                return@observe
            }
            bindPlaceDetail(item)
        }

        viewModel.activePlaceReviews.observe(viewLifecycleOwner) { reviews ->
            reviewAdapter.submitList(reviews)
            binding.tvReviewsHeader.text = getString(R.string.detail_reviews_title, reviews.size)
            binding.tvEmptyReviews.visibility = if (reviews.isEmpty()) View.VISIBLE else View.GONE
            viewModel.activePlaceDetail.value?.let { updateRatingBreakdown(it.place.id, reviews.size) }
        }
    }

    /** Mekan bilgilerini, favori simgesini, puan dağılımını ve ViewPager2 fotoğraf galerisini doldurur. */
    private fun bindPlaceDetail(item: PlaceUiItem) {
        val ctx = requireContext()
        val place = item.place

        binding.tvDetailTitle.text = place.title
        binding.tvDetailCategory.text = getString(place.category.labelRes)
        binding.tvDetailCategory.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(ctx, place.category.colorRes)
        )
        binding.tvDetailRating.text = if (item.reviewCount > 0) {
            String.format(Locale.getDefault(), "%.1f", item.averageRating)
        } else {
            "Yeni"
        }
        binding.tvDetailReviewCount.text = "(${item.reviewCount} yorum)"
        binding.tvDetailDistance.text = GeoUtils.formatDistance(ctx, item.distanceKm)
        binding.tvDetailHours.text = place.openingHours
        binding.tvDetailAddress.text = place.address
        binding.tvDetailDescription.text = place.description
        binding.tvDetailAddedBy.text = getString(R.string.detail_added_by, place.createdByUsername)

        binding.btnDetailFavorite.setImageResource(
            if (item.isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline
        )
        binding.btnDetailFavorite.contentDescription = getString(
            if (item.isFavorite) R.string.detail_favorite_remove else R.string.detail_favorite_add
        )

        updateRatingBreakdown(place.id, item.reviewCount)

        // Fotoğraf karuseli yalnızca mekan değiştiğinde kurulur; favori basıldığında mevcut slayt sıfırlanmaz.
        if (lastLoadedPlaceId != place.id) {
            lastLoadedPlaceId = place.id
            val sources = place.getAllImageSources()
            currentPhotoCount = sources.size
            val initialPage = restoredPhotoPage.coerceIn(0, (currentPhotoCount - 1).coerceAtLeast(0))
            carouselAdapter = PhotoCarouselAdapter(place.category.defaultImageRes).also { adapter ->
                adapter.submitSources(sources)
                binding.viewPagerPhotos.adapter = adapter
            }
            binding.viewPagerPhotos.setCurrentItem(initialPage, false)
            renderPhotoDots(initialPage)
            binding.viewPagerPhotos.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    viewModel.detailPhotoPageIndex = position
                    restoredPhotoPage = position
                    if (_binding != null) {
                        renderPhotoDots(position)
                    }
                }
            })
        }
    }

    /** 5 yıldızdan 1 yıldıza kadar her puan grubunun yüzdelik ProgressBar çubuğunu günceller. */
    private fun updateRatingBreakdown(placeId: String, totalReviews: Int) {
        val dist = viewModel.getRatingDistribution(placeId)
        val total = totalReviews.coerceAtLeast(1)

        val c5 = dist[5] ?: 0
        val c4 = dist[4] ?: 0
        val c3 = dist[3] ?: 0
        val c2 = dist[2] ?: 0
        val c1 = dist[1] ?: 0

        binding.progressStar5.progress = if (totalReviews > 0) (c5 * 100 / total) else 0
        binding.progressStar4.progress = if (totalReviews > 0) (c4 * 100 / total) else 0
        binding.progressStar3.progress = if (totalReviews > 0) (c3 * 100 / total) else 0
        binding.progressStar2.progress = if (totalReviews > 0) (c2 * 100 / total) else 0
        binding.progressStar1.progress = if (totalReviews > 0) (c1 * 100 / total) else 0

        binding.tvCountStar5.text = c5.toString()
        binding.tvCountStar4.text = c4.toString()
        binding.tvCountStar3.text = c3.toString()
        binding.tvCountStar2.text = c2.toString()
        binding.tvCountStar1.text = c1.toString()
    }

    /** Çoklu fotoğraf karuselinin aktif slaytını gösteren alt nokta göstergelerini çizer. */
    private fun renderPhotoDots(activeIndex: Int) {
        val container = binding.layoutPhotoDots
        container.removeAllViews()
        if (currentPhotoCount <= 1) return

        val marginPx = (3 * resources.displayMetrics.density).toInt()
        for (i in 0 until currentPhotoCount) {
            val dot = ImageView(requireContext()).apply {
                setImageResource(
                    if (i == activeIndex) R.drawable.bg_dot_active else R.drawable.bg_dot_inactive
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginStart = marginPx
                    marginEnd = marginPx
                }
            }
            container.addView(dot)
        }
    }

    /** Ekran döndürülmeden önce yarım kalan yorum metnini, seçilen yıldızı ve galeri sayfasını kaydeder. */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        _binding?.let { b ->
            outState.putFloat(KEY_REVIEW_RATING, b.ratingBarInput.rating)
            outState.putString(KEY_REVIEW_COMMENT, b.etReviewComment.text?.toString().orEmpty())
            outState.putInt(KEY_PHOTO_PAGE, b.viewPagerPhotos.currentItem)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        lastLoadedPlaceId = null
        _binding = null
    }

    companion object {
        private const val KEY_REVIEW_RATING = "detail_review_rating"
        private const val KEY_REVIEW_COMMENT = "detail_review_comment"
        private const val KEY_PHOTO_PAGE = "detail_photo_page"
    }
}

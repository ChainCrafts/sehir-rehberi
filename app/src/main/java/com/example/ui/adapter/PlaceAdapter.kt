package com.example.ui.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.R
import com.example.databinding.ItemPlaceCardBinding
import com.example.model.PlaceUiItem
import com.example.util.GeoUtils
import java.util.Locale

/**
 * Keşfet (Liste Görünümü), Kaydedilenler ve Eklediklerim ekranlarındaki mekan kartlarını
 * verimli biçimde listeleyen RecyclerView ListAdapter sınıfı.
 * DiffUtil sayesinde yalnızca değişen kartlar yeniden çizilir.
 *
 * @property showDeleteAction true olduğunda kullanıcının kendi eklediği mekanlarda Düzenle ve Sil düğmeleri gösterilir.
 */
class PlaceAdapter(
    private val showDeleteAction: Boolean = false,
    private val onPlaceClick: (PlaceUiItem) -> Unit,
    private val onFavoriteClick: (PlaceUiItem) -> Unit,
    private val onEditClick: ((PlaceUiItem) -> Unit)? = null,
    private val onDeleteClick: ((PlaceUiItem) -> Unit)? = null
) : ListAdapter<PlaceUiItem, PlaceAdapter.PlaceViewHolder>(PlaceDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaceViewHolder {
        val binding = ItemPlaceCardBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PlaceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PlaceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    /** Tek bir mekan kartının görsel, kategori, puan, mesafe ve aksiyon düğmelerini bağlar. */
    inner class PlaceViewHolder(
        private val binding: ItemPlaceCardBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: PlaceUiItem) {
            val ctx = binding.root.context
            val place = item.place

            // Mekan kapak görselini Coil ile yumuşak geçiş (crossfade) eşliğinde yükler.
            binding.imgPlaceCard.load(place.getPrimaryImageSource()) {
                crossfade(true)
                placeholder(place.category.defaultImageRes)
                error(place.category.defaultImageRes)
            }

            // Kategori rozeti rengini ve etiketini mekanın kategorisine göre boyar.
            binding.tvItemCategory.text = ctx.getString(place.category.labelRes)
            binding.tvItemCategory.backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(ctx, place.category.colorRes)
            )
            binding.tvItemTitle.text = place.title
            binding.tvItemAddress.text = place.address
            binding.tvItemRating.text = if (item.reviewCount > 0) {
                String.format(Locale.getDefault(), "%.1f (%d)", item.averageRating, item.reviewCount)
            } else {
                "Yeni"
            }
            binding.tvItemDistance.text = GeoUtils.formatDistance(ctx, item.distanceKm)

            // Favori kalp simgesini aktif/pasif duruma göre günceller.
            binding.btnItemFavorite.setImageResource(
                if (item.isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_outline
            )
            binding.btnItemFavorite.contentDescription = ctx.getString(
                if (item.isFavorite) R.string.detail_favorite_remove else R.string.detail_favorite_add
            )

            // "Eklediklerim" sekmesinde Düzenle ve Sil düğmelerini görünür kılar.
            binding.btnItemEdit.visibility = if (showDeleteAction && onEditClick != null) {
                View.VISIBLE
            } else {
                View.GONE
            }

            binding.btnItemDelete.visibility = if (showDeleteAction && onDeleteClick != null) {
                View.VISIBLE
            } else {
                View.GONE
            }

            binding.root.setOnClickListener { onPlaceClick(item) }
            binding.btnItemFavorite.setOnClickListener { onFavoriteClick(item) }
            binding.btnItemEdit.setOnClickListener { onEditClick?.invoke(item) }
            binding.btnItemDelete.setOnClickListener { onDeleteClick?.invoke(item) }
        }
    }

    /** İki liste sürümü arasındaki farkları mekan kimliği ve içerik eşitliğiyle karşılaştırır. */
    class PlaceDiffCallback : DiffUtil.ItemCallback<PlaceUiItem>() {
        override fun areItemsTheSame(oldItem: PlaceUiItem, newItem: PlaceUiItem): Boolean {
            return oldItem.place.id == newItem.place.id
        }

        override fun areContentsTheSame(oldItem: PlaceUiItem, newItem: PlaceUiItem): Boolean {
            return oldItem == newItem
        }
    }
}

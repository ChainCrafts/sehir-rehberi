package com.example.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.databinding.ItemPhotoSlideBinding

/**
 * Mekan detay ekranındaki yatay kaydırılabilir fotoğraf galerisini (ViewPager2) besleyen adaptör.
 * Hem cihaz galerisinden seçilen fotoğraf URI'lerini hem de yerleşik drawable kaynaklarını yükler.
 */
class PhotoCarouselAdapter(
    @param:DrawableRes private val fallbackRes: Int
) : RecyclerView.Adapter<PhotoCarouselAdapter.PhotoViewHolder>() {

    private var sources: List<Any> = emptyList()

    /** Yeni fotoğraf kaynak listesini adaptöre aktarır ve galeriyi yeniler. */
    fun submitSources(newSources: List<Any>) {
        sources = newSources
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PhotoViewHolder {
        val binding = ItemPhotoSlideBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PhotoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PhotoViewHolder, position: Int) {
        holder.bind(sources[position])
    }

    override fun getItemCount(): Int = sources.size

    /** Tek bir fotoğraf slaydını Coil ile yükler; yükleme başarısız olursa kategori görseline düşer. */
    inner class PhotoViewHolder(
        private val binding: ItemPhotoSlideBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(source: Any) {
            binding.imgCarouselSlide.load(source) {
                crossfade(true)
                placeholder(fallbackRes)
                error(fallbackRes)
            }
        }
    }
}

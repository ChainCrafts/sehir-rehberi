package com.example.ui.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.databinding.ItemPhotoSlideBinding

class PhotoCarouselAdapter(
    @param:DrawableRes private val fallbackRes: Int
) : RecyclerView.Adapter<PhotoCarouselAdapter.PhotoViewHolder>() {

    private var sources: List<Any> = emptyList()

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

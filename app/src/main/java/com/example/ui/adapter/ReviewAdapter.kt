package com.example.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.databinding.ItemReviewBinding
import com.example.model.Review
import java.util.Locale

class ReviewAdapter(
    private val currentUsernameProvider: () -> String? = { null },
    private val onDeleteReviewClick: ((Review) -> Unit)? = null
) : ListAdapter<Review, ReviewAdapter.ReviewViewHolder>(ReviewDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val binding = ItemReviewBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ReviewViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ReviewViewHolder(
        private val binding: ItemReviewBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(review: Review) {
            binding.tvReviewAvatar.text = review.username.firstOrNull()?.uppercase() ?: "K"
            binding.tvReviewUsername.text = "@${review.username}"
            binding.tvReviewDate.text = review.dateLabel
            binding.tvReviewRating.text = String.format(Locale.getDefault(), "%.1f", review.rating)
            binding.tvReviewComment.text = review.comment

            val activeUser = currentUsernameProvider()
            val canDelete = onDeleteReviewClick != null &&
                activeUser != null &&
                review.username.equals(activeUser, ignoreCase = true)

            binding.btnReviewDelete.visibility = if (canDelete) View.VISIBLE else View.GONE
            binding.btnReviewDelete.setOnClickListener {
                onDeleteReviewClick?.invoke(review)
            }
        }
    }

    class ReviewDiffCallback : DiffUtil.ItemCallback<Review>() {
        override fun areItemsTheSame(oldItem: Review, newItem: Review): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: Review, newItem: Review): Boolean {
            return oldItem == newItem
        }
    }
}

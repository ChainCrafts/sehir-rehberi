package com.example.model

data class Review(
    val id: String,
    val placeId: String,
    val username: String,
    val rating: Float,
    val comment: String,
    val dateLabel: String,
    val authorUid: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

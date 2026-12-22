package com.example.model

data class Place(
    val id: String,
    val title: String,
    val category: PlaceCategory,
    val description: String,
    val address: String,
    val openingHours: String,
    val latitude: Double,
    val longitude: Double,
    val imageResIds: List<Int> = emptyList(),
    val imageUris: List<String> = emptyList(),
    val createdByUsername: String,
    val ownerUid: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    /**
     * Unified list of image sources (Strings for URI/URL or Int for drawable resource IDs)
     * consumed seamlessly by Coil in ViewPager2 and list cards.
     */
    fun getAllImageSources(): List<Any> {
        val sources = mutableListOf<Any>()
        sources.addAll(imageUris.filter { it.isNotBlank() })
        sources.addAll(imageResIds)
        if (sources.isEmpty()) {
            sources.add(category.defaultImageRes)
        }
        return sources
    }

    fun getPrimaryImageSource(): Any = getAllImageSources().first()
}

data class PlaceUiItem(
    val place: Place,
    val averageRating: Float,
    val reviewCount: Int,
    val distanceKm: Double,
    val isFavorite: Boolean
)

package com.example.model

/**
 * Haritada ve listelerde gösterilen bir mekan veya etkinlik noktasını temsil eden veri modeli.
 *
 * @property id Mekan için benzersiz kimlik (hazır veriler `place_*`, kullanıcı mekanları `user_place_*`).
 * @property title Mekanın veya etkinliğin başlığı.
 * @property category Mekanın kategorisi (harita pin ikonu ve filtreleme için kullanılır).
 * @property description Mekan hakkında detaylı açıklama.
 * @property address Açık adres bilgisi.
 * @property openingHours Çalışma saatleri metni (örn. "Her gün 08:30 – 22:30").
 * @property latitude GPS enlem koordinatı.
 * @property longitude GPS boylam koordinatı.
 * @property imageResIds Yerleşik drawable görsel kaynak kimlikleri.
 * @property imageUris Kullanıcının galeriden eklediği yerel URI veya uzak görsel URL'leri.
 * @property createdByUsername Mekanı ekleyen kullanıcının kullanıcı adı.
 * @property ownerUid Firebase Authentication üzerinden sahiplik doğrulaması için UID.
 * @property createdAt Oluşturulma zaman damgası (epoch milisaniye).
 */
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
     * Kullanıcı fotoğrafları (String URI/URL) ile yerleşik görselleri (Int Drawable ID)
     * tek bir listede birleştirir. Coil kütüphanesi her iki tipi de doğrudan yükleyebilir.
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

    /** Kart önizlemeleri için birincil kapak görselini döndürür. */
    fun getPrimaryImageSource(): Any = getAllImageSources().first()
}

/**
 * Arayüzde (RecyclerView kartları ve harita özet kartı) gösterilmek üzere hesaplanmış
 * ortalama puan, yorum sayısı, GPS mesafesi ve favori durumunu içeren sunum modeli.
 */
data class PlaceUiItem(
    val place: Place,
    val averageRating: Float,
    val reviewCount: Int,
    val distanceKm: Double,
    val isFavorite: Boolean
)

package com.example.model

/**
 * Bir mekana kullanıcı tarafından bırakılan yıldız puanını ve yorum metnini temsil eder.
 *
 * @property id Benzersiz yorum kimliği (`rev_*` hazır, `user_rev_*` kullanıcı yorumu).
 * @property placeId Yorumun ait olduğu mekanın kimliği.
 * @property username Yorumu yazan kullanıcının adı.
 * @property rating 1.0 ile 5.0 arasında seçilen yıldız puanı.
 * @property comment Kullanıcının metin yorumu.
 * @property dateLabel Arayüzde gösterilen biçimlendirilmiş Türkçe tarih etiketi.
 * @property authorUid Firebase güvenlik kuralları için yazarın Auth UID değeri.
 * @property timestamp Kronolojik sıralama için oluşturma zaman damgası (epoch ms).
 */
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

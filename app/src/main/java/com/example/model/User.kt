package com.example.model

/**
 * Uygulamaya kayıtlı veya giriş yapmış kullanıcı profilini temsil eden veri modeli.
 *
 * @property id Yerel kullanıcı kimliği veya Firebase Authentication UID değeri.
 * @property username Giriş ve etkileşimlerde kullanılan benzersiz kullanıcı adı.
 * @property password Yerel çevrimdışı oturum doğrulaması için parola.
 * @property fullName Profil kartında gösterilen ad soyad bilgisi.
 * @property city Kullanıcının şehir etiketi (varsayılan: İzmir).
 */
data class User(
    val id: String,
    val username: String,
    val password: String,
    val fullName: String,
    val city: String = "İzmir"
)

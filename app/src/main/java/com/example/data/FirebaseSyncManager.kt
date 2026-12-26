package com.example.data

import android.content.Context
import android.util.Log
import com.example.model.Place
import com.example.model.PlaceCategory
import com.example.model.Review
import com.example.model.User
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google Play Services Task nesnesini Kotlin Coroutines ile asenkron olarak
 * bekleyebilmek için kullanılan hafif uzantı fonksiyonu.
 */
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnCompleteListener { task ->
        if (task.isSuccessful) {
            cont.resume(task.result)
        } else {
            cont.resumeWithException(task.exception ?: RuntimeException("Task failed or cancelled"))
        }
    }
}

/** Kimlik doğrulama başarısızlık nedenlerini ayırt eden sonuç türleri. */
enum class AuthFailureReason {
    INVALID_CREDENTIALS,
    USERNAME_TAKEN,
    NETWORK_OR_UNKNOWN
}

/** Giriş veya kayıt işleminin sonucunu (kullanıcı veya hata nedeni) taşıyan veri sınıfı. */
data class FirebaseAuthOutcome(
    val user: User? = null,
    val failureReason: AuthFailureReason? = null
)

/**
 * Firebase Authentication (E-posta/Şifre sağlayıcısı) ve Cloud Firestore (`sehir-rehberi-db`)
 * gerçek zamanlı bulut senkronizasyonunu yöneten singleton servis sınıfı.
 *
 * Çevrimdışı çalışma ve birim test ortamlarında Firebase erişilemez olduğunda hata fırlatmadan
 * yerel önbellek ile uyumlu biçimde çalışmaya devam eder.
 */
object FirebaseSyncManager {

    private const val TAG = "FirebaseSyncManager"
    const val FIRESTORE_DATABASE_ID = "sehir-rehberi-db"
    private const val COLLECTION_USERS = "users"
    private const val COLLECTION_PLACES = "places"
    private const val COLLECTION_REVIEWS = "reviews"
    private const val USERNAME_EMAIL_DOMAIN = "@sehirrehberi.app"
    private const val PASSWORD_PAD_SUFFIX = "#Sehir26"

    // Gerçek zamanlı Firestore dinleyici kayıtları (çıkış yapıldığında bellek sızıntısı olmaması için kapatılır)
    private var placesListener: ListenerRegistration? = null
    private var reviewsListener: ListenerRegistration? = null
    private var userDocListener: ListenerRegistration? = null

    private var onPlacesSnapshot: ((List<Place>) -> Unit)? = null
    private var onReviewsSnapshot: ((List<Review>) -> Unit)? = null
    private var onFavoritesSnapshot: ((List<String>) -> Unit)? = null

    var isFirebaseEnabled: Boolean = false
        private set

    /**
     * Firebase uygulamasını başlatır ve buluttan gelen anlık güncellemeleri
     * AppRepository katmanına aktaracak geri çağırma (callback) fonksiyonlarını kaydeder.
     */
    fun init(
        context: Context,
        onPlacesUpdated: (List<Place>) -> Unit,
        onReviewsUpdated: (List<Review>) -> Unit,
        onFavoritesUpdated: (List<String>) -> Unit
    ) {
        onPlacesSnapshot = onPlacesUpdated
        onReviewsSnapshot = onReviewsUpdated
        onFavoritesSnapshot = onFavoritesUpdated

        isFirebaseEnabled = runCatching {
            val app = FirebaseApp.getApps(context.applicationContext).firstOrNull()
                ?: FirebaseApp.initializeApp(context.applicationContext)
            app != null
        }.getOrDefault(false)
    }

    /** Birim testlerinde ağ çağrısı yapılmadan deterministik test yürütmek için Firebase'i devre dışı bırakır. */
    internal fun disableForTesting() {
        stopListeners()
        isFirebaseEnabled = false
    }

    private fun getAuth(): FirebaseAuth? {
        if (!isFirebaseEnabled) return null
        return runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    /** Projenin özel adlandırılmış Enterprise Firestore veritabanı (`sehir-rehberi-db`) örneğini döndürür. */
    private fun getFirestore(): FirebaseFirestore? {
        if (!isFirebaseEnabled) return null
        return runCatching {
            FirebaseFirestore.getInstance(FirebaseApp.getInstance(), FIRESTORE_DATABASE_ID)
        }.getOrNull()
    }

    /** Aktif Firebase oturumundaki kullanıcının benzersiz UID değerini döndürür. */
    fun currentFirebaseUid(): String? = getAuth()?.currentUser?.uid

    /**
     * Uygulamadaki kullanıcı adını (örn. "demo") Firebase Authentication'ın beklediği
     * geçerli e-posta biçimine ("demo@sehirrehberi.app") dönüştürür.
     */
    internal fun usernameToEmail(username: String): String {
        val clean = username.trim().lowercase(Locale.US)
            .replace(Regex("[^a-z0-9._-]"), "_")
        return "$clean$USERNAME_EMAIL_DOMAIN"
    }

    /**
     * 4 karakterli demo parolalarının ("1234") Firebase Authentication'ın en az 6 karakterlik
     * güvenlik kuralını sorunsuz karşılaması için deterministik sonek ekler.
     */
    internal fun toFirebasePassword(rawPassword: String): String {
        return "$rawPassword$PASSWORD_PAD_SUFFIX"
    }

    /**
     * Kullanıcı adı ve parola ile Firebase Authentication oturumu açar.
     * Hazır demo hesapları (`demo`, `ayse`) bulutta henüz oluşturulmadıysa ilk girişte otomatik oluşturur
     * ve ardından gerçek zamanlı Firestore dinleyicilerini başlatır.
     */
    suspend fun login(
        username: String,
        password: String,
        demoFallbackFullName: String? = null
    ): FirebaseAuthOutcome {
        val auth = getAuth() ?: return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
        val cleanUsername = username.trim().lowercase(Locale.US)
        val email = usernameToEmail(cleanUsername)
        val fbPassword = toFirebasePassword(password)

        return try {
            val result = auth.signInWithEmailAndPassword(email, fbPassword).await()
            val uid = result.user?.uid ?: return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
            val profile = fetchOrCreateUserProfile(
                uid = uid,
                username = cleanUsername,
                fallbackFullName = demoFallbackFullName ?: cleanUsername.replaceFirstChar { it.uppercase() }
            )
            startRealtimeListeners(uid)
            FirebaseAuthOutcome(user = profile)
        } catch (ex: Exception) {
            val isDemoAccount = demoFallbackFullName != null
            val isNotFoundOrInvalid = ex is FirebaseAuthInvalidUserException ||
                ex is FirebaseAuthInvalidCredentialsException ||
                (ex is FirebaseAuthException && ex.errorCode in setOf("ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL"))

            if (isDemoAccount && isNotFoundOrInvalid) {
                // Hazır demo hesaplarını bulut veritabanında ilk kullanımda otomatik oluşturur.
                try {
                    val created = auth.createUserWithEmailAndPassword(email, fbPassword).await()
                    val uid = created.user?.uid
                        ?: return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
                    val profile = fetchOrCreateUserProfile(
                        uid = uid,
                        username = cleanUsername,
                        fallbackFullName = demoFallbackFullName
                    )
                    startRealtimeListeners(uid)
                    return FirebaseAuthOutcome(user = profile)
                } catch (createEx: Exception) {
                    if (createEx is FirebaseAuthUserCollisionException) {
                        return FirebaseAuthOutcome(failureReason = AuthFailureReason.INVALID_CREDENTIALS)
                    }
                    Log.w(TAG, "Demo auto-provision failed: ${createEx.message}")
                    return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
                }
            }

            if (isNotFoundOrInvalid) {
                FirebaseAuthOutcome(failureReason = AuthFailureReason.INVALID_CREDENTIALS)
            } else {
                Log.w(TAG, "Firebase login failed: ${ex.message}")
                FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
            }
        }
    }

    /**
     * Yeni kullanıcı hesabı oluşturur, `/users/{uid}` profil belgesini Firestore'a yazar ve
     * anlık senkronizasyon dinleyicilerini başlatır.
     */
    suspend fun register(
        username: String,
        password: String,
        fullName: String
    ): FirebaseAuthOutcome {
        val auth = getAuth() ?: return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
        val cleanUsername = username.trim().lowercase(Locale.US)
        val email = usernameToEmail(cleanUsername)
        val fbPassword = toFirebasePassword(password)
        val displayFullName = fullName.trim().ifBlank { cleanUsername.replaceFirstChar { it.uppercase() } }

        return try {
            val created = auth.createUserWithEmailAndPassword(email, fbPassword).await()
            val uid = created.user?.uid
                ?: return FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
            val profile = fetchOrCreateUserProfile(
                uid = uid,
                username = cleanUsername,
                fallbackFullName = displayFullName
            )
            startRealtimeListeners(uid)
            FirebaseAuthOutcome(user = profile)
        } catch (ex: FirebaseAuthUserCollisionException) {
            FirebaseAuthOutcome(failureReason = AuthFailureReason.USERNAME_TAKEN)
        } catch (ex: Exception) {
            Log.w(TAG, "Firebase register failed: ${ex.message}")
            FirebaseAuthOutcome(failureReason = AuthFailureReason.NETWORK_OR_UNKNOWN)
        }
    }

    /** Uygulama yeniden açıldığında aktif Firebase oturumu varsa dinleyicileri kaldığı yerden başlatır. */
    fun resumeSessionIfSignedIn() {
        val uid = currentFirebaseUid() ?: return
        startRealtimeListeners(uid)
    }

    /** Tüm Firestore dinleyicilerini durdurur ve Firebase oturumunu sonlandırır. */
    fun signOut() {
        stopListeners()
        runCatching { getAuth()?.signOut() }
    }

    /**
     * `/users/{uid}` profil dokümanını Firestore'dan okur; henüz yoksa `firestore.rules` şemasına
     * tam uyumlu başlangıç profil belgesini oluşturur.
     */
    private suspend fun fetchOrCreateUserProfile(
        uid: String,
        username: String,
        fallbackFullName: String
    ): User {
        val db = getFirestore()
        if (db == null) {
            return User(id = uid, username = username, password = "", fullName = fallbackFullName)
        }

        val docRef = db.collection(COLLECTION_USERS).document(uid)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val remoteUsername = snap.getString("username").orEmpty().ifBlank { username }
                val remoteFullName = snap.getString("fullName").orEmpty().ifBlank { fallbackFullName }
                val remoteCity = snap.getString("city").orEmpty().ifBlank { "İzmir" }
                val remoteFavs = (snap.get("favoritePlaceIds") as? List<*>)
                    ?.mapNotNull { it as? String }
                    .orEmpty()
                onFavoritesSnapshot?.invoke(remoteFavs)
                User(
                    id = uid,
                    username = remoteUsername,
                    password = "",
                    fullName = remoteFullName,
                    city = remoteCity
                )
            } else {
                val initialFavs = AppRepository.getFavoritePlaceIds().toList().take(200)
                val payload = mapOf(
                    "uid" to uid,
                    "username" to username.take(40),
                    "fullName" to fallbackFullName.take(80),
                    "city" to "İzmir",
                    "favoritePlaceIds" to initialFavs,
                    "createdAt" to System.currentTimeMillis()
                )
                docRef.set(payload).await()
                User(id = uid, username = username, password = "", fullName = fallbackFullName)
            }
        } catch (ex: Exception) {
            logStructuredFirestoreError("get/write", "$COLLECTION_USERS/$uid", ex)
            User(id = uid, username = username, password = "", fullName = fallbackFullName)
        }
    }

    /**
     * `places`, `reviews` ve `users/{uid}` koleksiyonlarına gerçek zamanlı `addSnapshotListener`
     * bağlar; farklı cihazlardan eklenen mekanlar ve yorumlar anında haritaya yansır.
     */
    fun startRealtimeListeners(uid: String) {
        val db = getFirestore() ?: return
        stopListeners()

        // 1. Ortak mekanlar koleksiyonunu oluşturulma tarihine göre canlı dinle
        placesListener = db.collection(COLLECTION_PLACES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logStructuredFirestoreError("list", COLLECTION_PLACES, error)
                    return@addSnapshotListener
                }
                val remotePlaces = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val title = doc.getString("title") ?: return@mapNotNull null
                    val catName = doc.getString("category") ?: PlaceCategory.KAFE.name
                    val category = runCatching { PlaceCategory.valueOf(catName) }
                        .getOrDefault(PlaceCategory.KAFE)
                    val description = doc.getString("description").orEmpty()
                    val address = doc.getString("address").orEmpty()
                    val openingHours = doc.getString("openingHours").orEmpty().ifBlank { "09:00 – 22:00" }
                    val lat = doc.getDouble("latitude") ?: return@mapNotNull null
                    val lng = doc.getDouble("longitude") ?: return@mapNotNull null
                    val imageUrl = doc.getString("imageUrl").orEmpty()
                    val createdBy = doc.getString("createdByUsername").orEmpty().ifBlank { "gezgin" }
                    val ownerUid = doc.getString("ownerUid").orEmpty()
                    val createdAt = doc.getLong("createdAt") ?: 0L

                    Place(
                        id = id,
                        title = title,
                        category = category,
                        description = description,
                        address = address,
                        openingHours = openingHours,
                        latitude = lat,
                        longitude = lng,
                        imageResIds = listOf(category.defaultImageRes),
                        imageUris = if (imageUrl.isNotBlank()) listOf(imageUrl) else emptyList(),
                        createdByUsername = createdBy,
                        ownerUid = ownerUid,
                        createdAt = createdAt
                    )
                }
                onPlacesSnapshot?.invoke(remotePlaces)
            }

        // 2. Ortak değerlendirme yorumları koleksiyonunu canlı dinle
        reviewsListener = db.collection(COLLECTION_REVIEWS)
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logStructuredFirestoreError("list", COLLECTION_REVIEWS, error)
                    return@addSnapshotListener
                }
                val remoteReviews = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val id = doc.getString("id") ?: doc.id
                    val placeId = doc.getString("placeId") ?: return@mapNotNull null
                    val username = doc.getString("username") ?: return@mapNotNull null
                    val authorUid = doc.getString("authorUid").orEmpty()
                    val rating = doc.getDouble("rating")?.toFloat() ?: return@mapNotNull null
                    val comment = doc.getString("comment").orEmpty()
                    val dateLabel = doc.getString("dateLabel").orEmpty()
                    val timestamp = doc.getLong("timestamp") ?: 0L

                    Review(
                        id = id,
                        placeId = placeId,
                        username = username,
                        rating = rating,
                        comment = comment,
                        dateLabel = dateLabel,
                        authorUid = authorUid,
                        timestamp = timestamp
                    )
                }
                onReviewsSnapshot?.invoke(remoteReviews)
            }

        // 3. Kullanıcının kendi özel favoriler listesini canlı dinle
        userDocListener = db.collection(COLLECTION_USERS)
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    logStructuredFirestoreError("get", "$COLLECTION_USERS/$uid", error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val remoteFavs = (snapshot.get("favoritePlaceIds") as? List<*>)
                        ?.mapNotNull { it as? String }
                        .orEmpty()
                    onFavoritesSnapshot?.invoke(remoteFavs)
                }
            }
    }

    /** Aktif tüm Firestore dinleyici kayıtlarını güvenli biçimde kaldırır. */
    fun stopListeners() {
        placesListener?.remove()
        placesListener = null
        reviewsListener?.remove()
        reviewsListener = null
        userDocListener?.remove()
        userDocListener = null
    }

    /** Yeni eklenen veya güncellenen bir mekanı Firestore `places` koleksiyonuna kaydeder. */
    fun upsertPlace(place: Place) {
        val db = getFirestore() ?: return
        val uid = currentFirebaseUid() ?: return
        val safeImageUrl = place.imageUris.firstOrNull()
            ?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
            .orEmpty()
            .take(2048)

        val payload = mapOf(
            "id" to place.id.take(80),
            "title" to place.title.trim().take(120),
            "category" to place.category.name,
            "description" to place.description.trim().take(1500),
            "address" to place.address.trim().take(250),
            "openingHours" to place.openingHours.trim().ifBlank { "09:00 – 22:00" }.take(100),
            "latitude" to place.latitude.coerceIn(-90.0, 90.0),
            "longitude" to place.longitude.coerceIn(-180.0, 180.0),
            "imageUrl" to safeImageUrl,
            "createdByUsername" to place.createdByUsername.take(40),
            "ownerUid" to (place.ownerUid.ifBlank { uid }).take(128),
            "createdAt" to place.createdAt.coerceAtLeast(0L)
        )

        db.collection(COLLECTION_PLACES)
            .document(place.id)
            .set(payload)
            .addOnFailureListener { ex ->
                logStructuredFirestoreError("write", "$COLLECTION_PLACES/${place.id}", ex)
            }
    }

    /** Mekanı Firestore `places` koleksiyonundan kalıcı olarak siler (sadece sahibi silebilir). */
    fun deletePlace(placeId: String) {
        val db = getFirestore() ?: return
        if (currentFirebaseUid() == null) return
        db.collection(COLLECTION_PLACES)
            .document(placeId)
            .delete()
            .addOnFailureListener { ex ->
                logStructuredFirestoreError("delete", "$COLLECTION_PLACES/$placeId", ex)
            }
    }

    /** Yeni kullanıcı yorumunu Firestore `reviews` koleksiyonuna yazar. */
    fun upsertReview(review: Review) {
        val db = getFirestore() ?: return
        val uid = currentFirebaseUid() ?: return
        val payload = mapOf(
            "id" to review.id.take(80),
            "placeId" to review.placeId.take(80),
            "username" to review.username.take(40),
            "authorUid" to (review.authorUid.ifBlank { uid }).take(128),
            "rating" to review.rating.coerceIn(1f, 5f).toDouble(),
            "comment" to review.comment.trim().take(1000),
            "dateLabel" to review.dateLabel.take(40),
            "timestamp" to review.timestamp.coerceAtLeast(0L)
        )

        db.collection(COLLECTION_REVIEWS)
            .document(review.id)
            .set(payload)
            .addOnFailureListener { ex ->
                logStructuredFirestoreError("write", "$COLLECTION_REVIEWS/${review.id}", ex)
            }
    }

    /** Kullanıcının kendi yorumunu Firestore `reviews` koleksiyonundan siler. */
    fun deleteReview(reviewId: String) {
        val db = getFirestore() ?: return
        if (currentFirebaseUid() == null) return
        db.collection(COLLECTION_REVIEWS)
            .document(reviewId)
            .delete()
            .addOnFailureListener { ex ->
                logStructuredFirestoreError("delete", "$COLLECTION_REVIEWS/$reviewId", ex)
            }
    }

    /** Kullanıcının favori mekan kimlik listesini kendi `/users/{uid}` belgesine senkronize eder. */
    fun syncFavorites(user: User, favoriteIds: List<String>) {
        val db = getFirestore() ?: return
        val uid = currentFirebaseUid() ?: return
        val deduped = favoriteIds.distinct().take(200)
        val payload = mapOf(
            "uid" to uid,
            "username" to user.username.take(40),
            "fullName" to user.fullName.take(80),
            "city" to user.city.ifBlank { "İzmir" }.take(60),
            "favoritePlaceIds" to deduped,
            "createdAt" to System.currentTimeMillis()
        )
        db.collection(COLLECTION_USERS)
            .document(uid)
            .get()
            .addOnSuccessListener { snap ->
                // Mevcut belgenin immutable createdAt alanını koruyarak güncelleme yapar.
                val createdAt = snap.getLong("createdAt") ?: System.currentTimeMillis()
                val merged = payload.toMutableMap().apply { put("createdAt", createdAt) }
                db.collection(COLLECTION_USERS)
                    .document(uid)
                    .set(merged)
                    .addOnFailureListener { ex ->
                        logStructuredFirestoreError("update", "$COLLECTION_USERS/$uid", ex)
                    }
            }
            .addOnFailureListener { ex ->
                logStructuredFirestoreError("get", "$COLLECTION_USERS/$uid", ex)
            }
    }

    /** Firestore izin veya bağlantı hatalarını yapılandırılmış JSON biçiminde Logcat'e yazar. */
    private fun logStructuredFirestoreError(operationType: String, path: String, error: Throwable) {
        val user = getAuth()?.currentUser
        val info = JSONObject().apply {
            put("error", error.message ?: error.javaClass.simpleName)
            put("operationType", operationType)
            put("path", path)
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", user?.uid ?: JSONObject.NULL)
                    put("email", user?.email ?: JSONObject.NULL)
                }
            )
        }
        Log.e(TAG, "FirestoreErrorInfo: $info")
    }
}

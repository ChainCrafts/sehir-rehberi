package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.model.PlaceCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SehirRehberiRepositoryTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppRepository.resetForTesting(context, clearPrefs = true)
    }

    @Test
    fun `seeded demo users, places, and reviews are available immediately`() {
        assertTrue(AppRepository.users.size >= 2)
        assertTrue(AppRepository.places.size >= 10)
        assertTrue(AppRepository.reviews.size >= 20)

        val demoUser = AppRepository.login("demo", "1234")
        assertNotNull(demoUser)
        assertEquals("demo", demoUser?.username)
        assertNull(AppRepository.login("demo", "wrong"))
    }

    @Test
    fun `newly registered user persists across simulated app restart`() {
        val created = AppRepository.register("izmir_gezgin", "9876", "Ege Kaya")
        assertNotNull(created)
        assertEquals("izmir_gezgin", AppRepository.currentUser?.username)

        // Duplicate registration must be rejected
        assertNull(AppRepository.register("izmir_gezgin", "1111", "Other"))

        // Simulate full app restart keeping SharedPreferences intact
        AppRepository.resetForTesting(context, clearPrefs = false)

        assertEquals("izmir_gezgin", AppRepository.currentUser?.username)
        AppRepository.logout()
        val relogged = AppRepository.login("izmir_gezgin", "9876")
        assertNotNull(relogged)
        assertEquals("Ege Kaya", relogged?.fullName)
    }

    @Test
    fun `add, edit, and delete places persist across restarts`() {
        AppRepository.login("demo", "1234")

        val added = AppRepository.addPlace(
            title = "Urla Sanat Kahvesi",
            category = PlaceCategory.KAFE,
            description = "Sessiz bahçeli butik kahveci.",
            address = "Urla Sanat Sokağı No:8",
            openingHours = "09:00 – 21:00",
            latitude = 38.3229,
            longitude = 26.7640,
            imageUri = null
        )

        val updated = AppRepository.updatePlace(
            placeId = added.id,
            title = "Urla Sanat & Kitap Evi",
            category = PlaceCategory.CALISMA_ALANI,
            description = "Güncellenmiş açıklama.",
            address = "Urla Sanat Sokağı No:10",
            openingHours = "08:30 – 22:00",
            latitude = 38.3230,
            longitude = 26.7645,
            imageUri = null
        )
        assertNotNull(updated)
        assertEquals("Urla Sanat & Kitap Evi", updated?.title)

        // Delete a seeded place owned by demo
        assertTrue(AppRepository.deletePlace("place_liman_cowork"))

        // Simulate restart
        AppRepository.resetForTesting(context, clearPrefs = false)

        val restored = AppRepository.getPlaceById(added.id)
        assertNotNull(restored)
        assertEquals("Urla Sanat & Kitap Evi", restored?.title)
        assertEquals(PlaceCategory.CALISMA_ALANI, restored?.category)
        assertNull(AppRepository.getPlaceById("place_liman_cowork"))
    }

    @Test
    fun `reviews update average rating, distribution, and only own reviews can be deleted`() {
        AppRepository.login("demo", "1234")
        val placeId = "place_baristocrat"
        val initialCount = AppRepository.getReviewsForPlace(placeId).size

        val newReview = AppRepository.addReview(placeId, 3.0f, "Ortam güzel ama kalabalıktı.")
        assertEquals(initialCount + 1, AppRepository.getReviewsForPlace(placeId).size)

        val dist = AppRepository.getRatingDistribution(placeId)
        assertEquals(1, dist[3])

        // Cannot delete ayse's review while logged in as demo
        assertFalse(AppRepository.deleteReview("rev_1"))

        // Can delete own review
        assertTrue(AppRepository.deleteReview(newReview.id))
        assertEquals(initialCount, AppRepository.getReviewsForPlace(placeId).size)

        // Persists across restart
        AppRepository.resetForTesting(context, clearPrefs = false)
        assertEquals(initialCount, AppRepository.getReviewsForPlace(placeId).size)
    }

    @Test
    fun `favorites toggle persists per user across restarts`() {
        AppRepository.login("demo", "1234")
        assertTrue(AppRepository.isFavorite("place_baristocrat"))
        assertFalse(AppRepository.toggleFavorite("place_baristocrat"))
        assertTrue(AppRepository.toggleFavorite("place_aassm"))

        AppRepository.resetForTesting(context, clearPrefs = false)
        assertFalse(AppRepository.isFavorite("place_baristocrat"))
        assertTrue(AppRepository.isFavorite("place_aassm"))
    }
}

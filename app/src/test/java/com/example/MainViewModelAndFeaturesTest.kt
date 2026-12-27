package com.example

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppRepository
import com.example.model.Place
import com.example.model.PlaceCategory
import com.example.util.GeoUtils
import com.example.util.IntentHelper
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.SearchArea
import com.example.viewmodel.SortOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainViewModelAndFeaturesTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        AppRepository.resetForTesting(context, clearPrefs = true)
    }

    @Test
    fun `category, search, distance, favorites, and sorting filters work in MainViewModel`() {
        val vm = MainViewModel()
        vm.login("demo", "1234")

        // Filter by category
        vm.setCategoryFilter(PlaceCategory.KAFE)
        val cafes = vm.filteredPlaces.value.orEmpty()
        assertTrue(cafes.isNotEmpty())
        assertTrue(cafes.all { it.place.category == PlaceCategory.KAFE })

        // Filter by search query
        vm.setCategoryFilter(null)
        vm.setSearchQuery("Arkas")
        val searchHits = vm.filteredPlaces.value.orEmpty()
        assertEquals(1, searchHits.size)
        assertEquals("place_arkas", searchHits.first().place.id)

        // Advanced filter: favorites only + sort by highest rated
        vm.setSearchQuery("")
        vm.setAdvancedFilters(
            sort = SortOption.HIGHEST_RATED,
            maxDistanceKm = 10f,
            favoritesOnly = true
        )
        assertTrue(vm.hasActiveAdvancedFilters())
        val favFiltered = vm.filteredPlaces.value.orEmpty()
        assertTrue(favFiltered.isNotEmpty())
        assertTrue(favFiltered.all { it.isFavorite && it.distanceKm <= 10.0 })
        for (i in 0 until favFiltered.size - 1) {
            assertTrue(favFiltered[i].averageRating >= favFiltered[i + 1].averageRating)
        }

        // Reset advanced filters
        vm.resetAdvancedFilters()
        assertFalse(vm.hasActiveAdvancedFilters())
    }

    @Test
    fun `search in area keeps selected filters and is cleared by a new query or reset`() {
        val vm = MainViewModel()
        val total = vm.filteredPlaces.value.orEmpty().size
        val cafe = AppRepository.places.first { it.category == PlaceCategory.KAFE }
        val other = AppRepository.places.first { it.category != PlaceCategory.KAFE }
        val aroundCafe = SearchArea(
            north = cafe.latitude + 0.0001,
            south = cafe.latitude - 0.0001,
            east = cafe.longitude + 0.0001,
            west = cafe.longitude - 0.0001
        )

        vm.selectPreviewPlace(other.id)
        vm.onMapMovedByUser()
        assertEquals(true, vm.isSearchAreaPromptVisible.value)

        val count = vm.searchInArea(aroundCafe)
        val hits = vm.filteredPlaces.value.orEmpty()
        assertEquals(count, hits.size)
        assertTrue(hits.any { it.place.id == cafe.id })
        assertTrue(hits.all { aroundCafe.contains(it.place.latitude, it.place.longitude) })
        assertTrue(count < total)
        assertEquals(false, vm.isSearchAreaPromptVisible.value)
        assertEquals(null, vm.selectedPreviewPlaceId.value)
        assertTrue(vm.hasActiveAdvancedFilters())

        // Category filter combines with the searched area
        vm.setCategoryFilter(other.category)
        assertTrue(vm.filteredPlaces.value.orEmpty().none { it.place.id == cafe.id })
        vm.setCategoryFilter(null)

        vm.resetAdvancedFilters()
        assertEquals(total, vm.filteredPlaces.value.orEmpty().size)

        // A new text query searches the whole city again
        vm.searchInArea(aroundCafe)
        vm.setSearchQuery(other.title)
        assertTrue(vm.filteredPlaces.value.orEmpty().any { it.place.id == other.id })
    }

    @Test
    fun `text search ignores Turkish letters and word order and covers built-in and Firebase places`() {
        val vm = MainViewModel()
        fun ids(query: String) = vm.submitSearch(query).map { it.place.id }

        // Built-in places: missing diacritics, reversed words, name + address together
        assertTrue("place_kizlaragasi" in ids("kizlaragasi hani"))
        assertTrue("place_kizlaragasi" in ids("KAHVECİSİ kızlarağası"))
        assertTrue("place_kizlaragasi" in ids("kahvecisi hisaronu"))

        // Words that appear only in the description do not match
        assertFalse("place_kizlaragasi" in ids("fincanda"))

        // Places arriving from Firestore appear live and are searchable next to built-in ones
        val builtInCount = AppRepository.places.size
        vm.submitSearch("isikli cinar")
        assertTrue(vm.filteredPlaces.value.orEmpty().isEmpty())
        AppRepository.applyRemotePlaces(
            listOf(
                Place(
                    id = "user_place_remote",
                    title = "Işıklı Çınar Bahçesi",
                    category = PlaceCategory.PARK,
                    description = "Test",
                    address = "Bornova",
                    openingHours = "09:00 – 22:00",
                    latitude = 38.46,
                    longitude = 27.21,
                    createdByUsername = "ayse"
                )
            )
        )
        assertEquals(listOf("user_place_remote"), vm.filteredPlaces.value.orEmpty().map { it.place.id })
        assertEquals(builtInCount + 1, AppRepository.places.size)

        // A submitted search ignores an earlier area and opens a single result
        vm.searchInArea(SearchArea(north = 1.0, south = 0.0, east = 1.0, west = 0.0))
        assertEquals(listOf("user_place_remote"), ids("isikli cinar"))
        assertEquals("user_place_remote", vm.selectedPreviewPlaceId.value)
        assertTrue(ids("bulunmayan mekan").isEmpty())
        assertEquals(null, vm.selectedPreviewPlaceId.value)
    }

    @Test
    fun `distinct category map markers render valid non-empty bitmaps`() {
        val drawables = PlaceCategory.entries.map { category ->
            val normal = GeoUtils.createCategoryMarkerDrawable(context, category, isSelected = false) as BitmapDrawable
            val selected = GeoUtils.createCategoryMarkerDrawable(context, category, isSelected = true) as BitmapDrawable
            assertTrue(normal.bitmap.width > 0 && normal.bitmap.height > 0)
            assertTrue(selected.bitmap.width > normal.bitmap.width)
            normal
        }
        assertEquals(PlaceCategory.entries.size, drawables.size)
    }

    @Test
    fun `implicit intents for place sharing and live GPS location sharing fire chooser`() {
        val app = context as Application
        val place = AppRepository.places.first()

        IntentHelper.sharePlace(context, place, 4.8f)
        val shareChooser = shadowOf(app).nextStartedActivity
        assertNotNull(shareChooser)
        assertEquals(Intent.ACTION_CHOOSER, shareChooser.action)
        val innerShare = androidx.core.content.IntentCompat.getParcelableExtra(
            shareChooser,
            Intent.EXTRA_INTENT,
            Intent::class.java
        )
        assertEquals(Intent.ACTION_SEND, innerShare?.action)
        assertTrue(innerShare?.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains(place.title))

        IntentHelper.shareCurrentLocation(context, 38.4287, 27.1415, "Demo Gezgin")
        val locChooser = shadowOf(app).nextStartedActivity
        assertNotNull(locChooser)
        assertEquals(Intent.ACTION_CHOOSER, locChooser.action)
        val innerLoc = androidx.core.content.IntentCompat.getParcelableExtra(
            locChooser,
            Intent.EXTRA_INTENT,
            Intent::class.java
        )
        assertEquals(Intent.ACTION_SEND, innerLoc?.action)
        assertTrue(innerLoc?.getStringExtra(Intent.EXTRA_TEXT).orEmpty().contains("38.428700"))
    }

    @Test
    fun `MainActivity survives configuration recreation (screen rotation) cleanly`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)

        // Simulate orientation change / Activity recreation
        controller.recreate()
        val recreated = controller.get()
        assertNotNull(recreated)
        assertFalse(recreated.isFinishing)
    }

    @Test
    fun `FirebaseSyncManager maps usernames and meets Firebase Auth password rules`() {
        assertEquals("sehir-rehberi-db", com.example.data.FirebaseSyncManager.FIRESTORE_DATABASE_ID)
        assertEquals("demo@sehirrehberi.app", com.example.data.FirebaseSyncManager.usernameToEmail(" Demo "))
        assertTrue(com.example.data.FirebaseSyncManager.toFirebasePassword("1234").length >= 6)
    }
}

# Şehir Rehberi — Complete Architecture & UML Study Guide

This guide maps **every class, layer, data model, navigation route, and runtime flow** in the **Şehir Rehberi** Android project so you can master the architecture and confidently answer any question your professor asks.

> [!TIP]
> **How to present this project in 30 seconds:**
> *"Şehir Rehberi is a Single-Activity Android application written in Kotlin following the **MVVM (Model–View–ViewModel)** architectural pattern with an **Offline-First Repository** backed by local `SharedPreferences` + `Gson` caching and real-time **Firebase Authentication + Cloud Firestore** synchronization. It uses **Jetpack Navigation**, **LiveData & StateFlow**, **OSMDroid** for interactive maps, **FusedLocationProvider** for GPS, and **Implicit Intents** for Google Maps directions and sharing."*

---

## 1. High-Level System Architecture (SVG Diagram)

![Şehir Rehberi Layered MVVM & Offline-First Architecture](./system_architecture.svg)

### Why This 5-Layer Design Matters
| Layer | Responsibility | Key Files |
| :--- | :--- | :--- |
| **1. Application & Host** | One-time startup initialization + Single-Activity container hosting all 5 screens | [SehirRehberiApp.kt](app/src/main/java/com/example/SehirRehberiApp.kt), [MainActivity.kt](app/src/main/java/com/example/MainActivity.kt), [nav_graph.xml](app/src/main/res/navigation/nav_graph.xml) |
| **2. Presentation (UI)** | Renders views, captures user taps/typing, observes reactive streams (zero business logic!) | 5 Fragments + 3 Adapters + [GeoUtils.kt](app/src/main/java/com/example/util/GeoUtils.kt) + [IntentHelper.kt](app/src/main/java/com/example/util/IntentHelper.kt) |
| **3. ViewModel (State)** | Shared Activity-scoped state surviving screen rotations; computes text/map-area search, filtering, sorting & enrichment | [MainViewModel.kt](app/src/main/java/com/example/viewmodel/MainViewModel.kt), [PlaceSearch.kt](app/src/main/java/com/example/util/PlaceSearch.kt) |
| **4. Data & Sync** | Single Source of Truth: instant local read/write + persistent offline cache + live Cloud Firestore sync | [AppRepository.kt](app/src/main/java/com/example/data/AppRepository.kt), [FirebaseSyncManager.kt](app/src/main/java/com/example/data/FirebaseSyncManager.kt) |
| **5. Platform & Cloud** | Device hardware (GPS), external tiles (OSMDroid), Android Photo Picker, Firebase, external apps | Google Play Services, OSMDroid, Firebase SDK, Android Intents |

---

## 2. Complete UML Class Diagram

This UML diagram shows the **25 main Kotlin classes/objects** in `com.example`, their inheritance (`<|--`), composition/usage (`-->`), key properties, and primary methods.

```mermaid
classDiagram
    direction TB

    %% ========== APP & ACTIVITY ==========
    class SehirRehberiApp {
        +onCreate()
    }

    class MainActivity {
        -ActivityMainBinding binding
        -NavController navController
        -MainViewModel mainViewModel
        +onCreate(savedInstanceState)
    }

    %% ========== FRAGMENTS ==========
    class AuthFragment {
        -FragmentAuthBinding? _binding
        -MainViewModel viewModel
        -Boolean isRegisterMode
        -Boolean isSubmitting
        +onViewCreated()
        -submitAuthForm()
        -onSaveInstanceState()
    }

    class ExploreMapFragment {
        -FragmentExploreMapBinding? _binding
        -MainViewModel viewModel
        -FusedLocationProviderClient fusedLocationClient
        -PlaceAdapter listAdapter
        -Boolean isUserMovingMap
        -Boolean isPendingCenterCancelled
        -setupMap()
        -setupSearchAreaButton()
        -showSearchResults(results)
        -cancelPendingCenter()
        -showFilterSortBottomSheet()
        -observeViewModel()
        -renderMapMarkers()
        -requestOrFetchLocation()
    }

    class PlaceDetailFragment {
        -FragmentPlaceDetailBinding? _binding
        -MainViewModel viewModel
        -ReviewAdapter reviewAdapter
        -PhotoCarouselAdapter? carouselAdapter
        -String? lastLoadedPlaceId
        -bindPlaceDetail(item)
        -updateRatingBreakdown()
        -renderPhotoDots()
    }

    class AddPlaceFragment {
        -FragmentAddPlaceBinding? _binding
        -MainViewModel viewModel
        -Marker? pickedMarker
        -pickPhotoLauncher
        -setupMapPicker()
        -copyPickedPhotoLocally(uri)
        -submitPlaceForm()
    }

    class SavedPlacesFragment {
        -FragmentSavedPlacesBinding? _binding
        -MainViewModel viewModel
        -PlaceAdapter favoritesAdapter
        -PlaceAdapter myPlacesAdapter
        -renderActiveTab()
        -confirmDeletePlace(item)
    }

    %% ========== ADAPTERS ==========
    class PlaceAdapter {
        -Boolean showDeleteAction
        +submitList(List~PlaceUiItem~)
    }

    class ReviewAdapter {
        -currentUsernameProvider
        +submitList(List~Review~)
    }

    class PhotoCarouselAdapter {
        -Int fallbackRes
        +submitSources(List~Any~)
    }

    %% ========== VIEWMODEL & STATE ==========
    class MainViewModel {
        +LiveData~User?~ currentUser
        +StateFlow~Pair~ userLocation
        +LiveData~List~PlaceUiItem~~ filteredPlaces
        +LiveData~List~PlaceUiItem~~ favoritePlaces
        +LiveData~List~PlaceUiItem~~ myAddedPlaces
        +LiveData~PlaceUiItem?~ activePlaceDetail
        +LiveData~List~Review~~ activePlaceReviews
        +LiveData~SearchArea?~ searchArea
        +LiveData~Boolean~ isSearchAreaPromptVisible
        +MapCameraState exploreCameraState
        +AddPlaceDraft addPlaceDraft
        +refreshAllData()
        +loginAsync(u, p) FirebaseAuthOutcome
        +registerAsync(u, p, name) FirebaseAuthOutcome
        +setCategoryFilter(cat)
        +setSearchQuery(query)
        +submitSearch(query) List~PlaceUiItem~
        +onMapMovedByUser()
        +searchInArea(area) Int
        +setAdvancedFilters(sort, dist, favOnly)
        +toggleFavorite(placeId) Boolean
        +addPlace(...) Place
        +updatePlace(...) Place?
        +deletePlace(placeId)
        +addReview(placeId, rating, comment)
    }

    class MapCameraState {
        +Double latitude
        +Double longitude
        +Double zoomLevel
    }

    class SearchArea {
        <<data class>>
        +Double north
        +Double south
        +Double east
        +Double west
        +contains(lat, lng) Boolean
    }

    class AddPlaceDraft {
        +String? editingPlaceId
        +String title
        +PlaceCategory category
        +Double pickedLatitude
        +Double pickedLongitude
        +String? pickedImageUri
        +Boolean isEditMode
    }

    class SortOption {
        <<enumeration>>
        NEAREST
        HIGHEST_RATED
        MOST_REVIEWED
    }

    %% ========== DATA & SYNC ==========
    class AppRepository {
        <<singleton>>
        +ArrayList~User~ users
        +ArrayList~Place~ places
        +ArrayList~Review~ reviews
        +ArrayList~String~ favorites
        +User? currentUser
        +init(context)
        +addChangeListener(listener)
        +loginWithCloud(u, p) FirebaseAuthOutcome
        +registerWithCloud(u, p, name) FirebaseAuthOutcome
        +addPlace(...) Place
        +updatePlace(...) Place?
        +deletePlace(id)
        +toggleFavorite(id) Boolean
        +addReview(...) Review
        +deleteReview(id) Boolean
    }

    class FirebaseSyncManager {
        <<singleton>>
        +String FIRESTORE_DATABASE_ID
        +Boolean isFirebaseEnabled
        +init(context, callbacks...)
        +login(u, p) FirebaseAuthOutcome
        +register(u, p, name) FirebaseAuthOutcome
        +startRealtimeListeners(uid)
        +stopListeners()
        +upsertPlace(place)
        +deletePlace(placeId)
        +upsertReview(review)
        +deleteReview(reviewId)
        +syncFavorites(user, favIds)
    }

    %% ========== DOMAIN MODELS ==========
    class User {
        <<data class>>
        +String id
        +String username
        +String password
        +String fullName
        +String city
    }

    class Place {
        <<data class>>
        +String id
        +String title
        +PlaceCategory category
        +String description
        +String address
        +String openingHours
        +Double latitude
        +Double longitude
        +List~Int~ imageResIds
        +List~String~ imageUris
        +String createdByUsername
        +String ownerUid
        +getAllImageSources() List~Any~
    }

    class PlaceUiItem {
        <<data class>>
        +Place place
        +Float averageRating
        +Int reviewCount
        +Double distanceKm
        +Boolean isFavorite
    }

    class Review {
        <<data class>>
        +String id
        +String placeId
        +String username
        +Float rating
        +String comment
        +String dateLabel
        +String authorUid
        +Long timestamp
    }

    class PlaceCategory {
        <<enumeration>>
        KAFE
        CALISMA_ALANI
        KONSER
        SERGI
        PARK
    }

    %% ========== UTILS ==========
    class GeoUtils {
        <<singleton>>
        +distanceInKm(lat1, lng1, lat2, lng2) Double
        +formatDistance(ctx, km) String
        +createCategoryMarkerDrawable(ctx, cat, sel)
        +createUserLocationMarkerDrawable(ctx)
    }

    class IntentHelper {
        <<singleton>>
        +openDirections(ctx, place)
        +sharePlace(ctx, place, rating)
        +shareCurrentLocation(ctx, lat, lng, name)
    }

    class PlaceSearch {
        <<singleton>>
        +normalize(text) String
        +toTerms(query) List~String~
        +matches(place, terms) Boolean
    }

    %% ========== RELATIONSHIPS ==========
    SehirRehberiApp --> AppRepository : initializes
    MainActivity --> MainViewModel : owns (activity-scoped)
    MainActivity ..> AuthFragment : hosts via NavHost
    MainActivity ..> ExploreMapFragment : hosts via NavHost
    MainActivity ..> PlaceDetailFragment : hosts via NavHost
    MainActivity ..> AddPlaceFragment : hosts via NavHost
    MainActivity ..> SavedPlacesFragment : hosts via NavHost

    AuthFragment --> MainViewModel : observes & calls
    ExploreMapFragment --> MainViewModel : observes & calls
    PlaceDetailFragment --> MainViewModel : observes & calls
    AddPlaceFragment --> MainViewModel : reads/writes draft
    SavedPlacesFragment --> MainViewModel : observes & calls

    ExploreMapFragment *-- PlaceAdapter : owns
    SavedPlacesFragment *-- PlaceAdapter : owns 2x
    PlaceDetailFragment *-- ReviewAdapter : owns
    PlaceDetailFragment *-- PhotoCarouselAdapter : owns

    ExploreMapFragment ..> GeoUtils : pins & coords
    ExploreMapFragment ..> IntentHelper : share GPS
    PlaceDetailFragment ..> IntentHelper : maps & share
    AddPlaceFragment ..> GeoUtils : picker pin

    MainViewModel *-- MapCameraState : holds
    MainViewModel *-- AddPlaceDraft : holds
    MainViewModel --> SearchArea : limits results to
    MainViewModel --> SortOption : uses
    MainViewModel --> AppRepository : reads/writes & listens
    MainViewModel ..> PlaceUiItem : builds
    MainViewModel ..> GeoUtils : distanceInKm
    MainViewModel ..> PlaceSearch : matches name & address
    ExploreMapFragment ..> SearchArea : builds from visible map

    AppRepository --> FirebaseSyncManager : syncs cloud
    AppRepository *-- User : stores
    AppRepository *-- Place : stores
    AppRepository *-- Review : stores
    Place --> PlaceCategory : categorized by
    PlaceUiItem *-- Place : wraps
```

---

## 3. Data Model & Cloud Firestore Schema (ER Diagram)

Understanding the difference between **Domain Models** (`Place`, `Review`, `User`) and **Presentation Models** (`PlaceUiItem`) is a classic software engineering strength to mention to your professor:
- `Place` is raw persisted data stored in `SharedPreferences` and Firestore (`sehir-rehberi-db`).
- `PlaceUiItem` is a **computed UI wrapper** calculated on the fly by `MainViewModel.refreshAllData()` by combining `Place` + `GeoUtils.distanceInKm(userLocation, place)` + average rating from `reviews` + `isFavorite` from `users/{uid}.favoritePlaceIds`.

```mermaid
erDiagram
    USER {
        string id PK "Firebase Auth UID or user_demo"
        string username UK "Lowercase unique handle"
        string fullName "Display name on Profile"
        string city "Default: Izmir"
        string_array favoritePlaceIds FK "Stored in Firestore users/uid"
    }

    PLACE {
        string id PK "place_* seeded or user_place_* custom"
        string title "Place or event name"
        enum category "KAFE | CALISMA_ALANI | KONSER | SERGI | PARK"
        string description "Full details"
        string address "Street address"
        string openingHours "Working hours text"
        double latitude "GPS latitude"
        double longitude "GPS longitude"
        string_array imageUris "Local file URI or remote URL"
        string createdByUsername FK "Creator handle"
        string ownerUid FK "Firebase Auth UID for security rules"
        long createdAt "Epoch ms for DESC ordering"
    }

    REVIEW {
        string id PK "rev_* seeded or user_rev_* custom"
        string placeId FK "Target Place ID"
        string username FK "Author handle"
        string authorUid FK "Firebase Auth UID for delete ownership"
        float rating "1.0 to 5.0 stars"
        string comment "Review body"
        string dateLabel "Formatted Turkish date"
        long timestamp "Epoch ms for DESC ordering"
    }

    PLACE_UI_ITEM {
        Place place "Wrapped Place entity"
        float averageRating "Computed from REVIEW"
        int reviewCount "Count of REVIEW"
        double distanceKm "Computed via Haversine from GPS"
        boolean isFavorite "Checked in USER.favoritePlaceIds"
    }

    USER ||--o{ PLACE : "creates (ownerUid)"
    USER ||--o{ REVIEW : "writes (authorUid)"
    USER }o--o{ PLACE : "favorites (favoritePlaceIds)"
    PLACE ||--o{ REVIEW : "receives (placeId)"
    PLACE ||--|| PLACE_UI_ITEM : "enriched into"
```

---

## 4. Navigation Graph & Screen Flow Diagram

This maps [nav_graph.xml](app/src/main/res/navigation/nav_graph.xml) plus `MainActivity`'s `BottomNavigationView` visibility rules and external Implicit Intents.

```mermaid
flowchart LR
    START(["App Launch\nSehirRehberiApp -> MainActivity"]) --> CHECK{"Saved session\nin AppRepository?"}

    CHECK -- "No" --> AUTH["1. AuthFragment\n(BottomNav: HIDDEN)"]
    CHECK -- "Yes (Auto-skip)" --> EXPLORE

    AUTH -- "action_auth_to_explore\n(popUpTo auth inclusive)" --> EXPLORE["2. ExploreMapFragment\n(BottomNav: VISIBLE)"]

    EXPLORE -- "action_explore_to_detail" --> DETAIL["3. PlaceDetailFragment\n(BottomNav: HIDDEN)"]
    EXPLORE -- "action_explore_to_add\n(FAB + or BottomNav)" --> ADD["4. AddPlaceFragment\n(BottomNav: HIDDEN)"]
    EXPLORE <-- "BottomNav Tab Switch" --> SAVED["5. SavedPlacesFragment\n(BottomNav: VISIBLE)"]

    SAVED -- "action_saved_to_detail" --> DETAIL
    SAVED -- "action_saved_to_add\n(Edit Mode: AddPlaceDraft)" --> ADD
    SAVED -- "action_saved_to_auth\n(Logout: popUpTo nav_graph inclusive)" --> AUTH

    DETAIL -- "navigateUp() Back" --> EXPLORE
    ADD -- "Publish / Update -> navigateUp()" --> EXPLORE

    %% External Intents
    DETAIL -. "Implicit Intent (geo:)" .-> MAPS["External: Google Maps"]
    DETAIL -. "Implicit Intent (ACTION_SEND)" .-> SHARE["External: Share Sheet"]
    EXPLORE -. "Implicit Intent (ACTION_SEND)" .-> SHARE
    ADD -. "PickVisualMedia Contract" .-> PICKER["Android Photo Picker"]
```

> [!IMPORTANT]
> **Back-Stack Hygiene (Great point to highlight to your professor!):**
> - **Login → Explore** uses `popUpTo="@id/authFragment"` + `popUpToInclusive="true"` so pressing the Android Back button on the Home Map exits the app instead of returning to the Login screen.
> - **Logout → Auth** uses `popUpTo="@id/nav_graph"` + `popUpToInclusive="true"` to wipe the entire authenticated back stack so a logged-out user cannot press Back to re-enter protected screens.

---

## 5. Key Runtime Flows (UML Sequence Diagrams)

### Sequence A — Authentication & Real-Time Cloud Listener Startup

```mermaid
sequenceDiagram
    actor User
    participant Auth as AuthFragment
    participant VM as MainViewModel
    participant Repo as AppRepository
    participant FB as FirebaseSyncManager
    participant Cloud as Firebase Auth & Firestore

    User->>Auth: Taps Login / Register / Demo
    Auth->>Auth: Validate inputs & setLoadingState(true)
    Auth->>VM: lifecycleScope.launch { loginAsync(u, p) }
    VM->>Repo: loginWithCloud(username, password)
    Repo->>FB: login(username, password)
    FB->>Cloud: signInWithEmailAndPassword(u@sehirrehberi.app)
    Cloud-->>FB: AuthResult (uid)
    FB->>Cloud: get/create /users/{uid} profile
    FB->>Cloud: startRealtimeListeners(uid) on places, reviews, users/{uid}
    FB-->>Repo: FirebaseAuthOutcome(user)
    Repo->>Repo: Save currentUser to SharedPreferences
    Repo-->>VM: FirebaseAuthOutcome(user)
    VM->>VM: _currentUser.value = user & refreshAllData()
    VM-->>Auth: outcome
    Auth->>Auth: Show welcome Snackbar & navigate(action_auth_to_explore)
```

---

### Sequence B — Reactive Filtering, GPS & Unidirectional Data Flow

```mermaid
sequenceDiagram
    actor User
    participant GPS as FusedLocationProvider
    participant Map as ExploreMapFragment
    participant VM as MainViewModel
    participant Geo as GeoUtils
    participant Adapter as PlaceAdapter

    GPS-->>Map: Current (lat, lng) or İzmir Fallback
    Map->>VM: updateUserLocation(lat, lng, isRealGps)
    User->>Map: Types search / Picks Chip / Applies BottomSheet Filter
    Map->>VM: setSearchQuery / setCategoryFilter / setAdvancedFilters
    VM->>VM: refreshAllData()
    VM->>Geo: distanceInKm(userLat, userLng, place.lat, place.lng)
    Geo-->>VM: distanceKm
    VM->>VM: Filter (category + PlaceSearch text + maxDist + favOnly + searchArea) & Sort
    VM-->>Map: LiveData emits filteredPlaces & StateFlow emits userLocation
    Map->>Adapter: listAdapter.submitList(items) [DiffUtil]
    Map->>Map: renderMapMarkers() + updatePreviewCard()
```

---

### Sequence C — "Search This Area" & Submitted Text Search

```mermaid
sequenceDiagram
    actor User
    participant Map as ExploreMapFragment
    participant VM as MainViewModel
    participant Search as PlaceSearch

    User->>Map: Drags or zooms the map
    Map->>Map: cancelPendingCenter() (a late GPS fix no longer moves the camera)
    Map->>VM: onMapMovedByUser()
    VM-->>Map: isSearchAreaPromptVisible = true -> show "Bu alanda ara"
    User->>Map: Taps "Bu alanda ara"
    Map->>VM: searchInArea(SearchArea from mapView.boundingBox)
    VM->>VM: refreshAllData() keeps active filters + area.contains(lat, lng)
    VM-->>Map: filteredPlaces, result count -> Snackbar

    User->>Map: Submits text in SearchView
    Map->>VM: submitSearch(query)
    VM->>VM: Clear searchArea & refreshAllData()
    VM->>Search: toTerms(query), matches(place, terms)
    Search-->>VM: true if every word is in the name or address
    VM-->>Map: List<PlaceUiItem>
    Map->>Map: Fit all results on screen (single result: open preview card)
```

- Both searches run on `AppRepository.places`, the in-memory list that holds the seeded places **and** the places received from Firestore, so no extra network query is needed.
- The area limit is cleared by a filter reset, a new text query, or adding/editing a place.

---

### Sequence D — Offline-First Write & Cross-Device Real-Time Sync

```mermaid
sequenceDiagram
    actor User
    participant UI as AddPlaceFragment / PlaceDetailFragment
    participant VM as MainViewModel
    participant Repo as AppRepository
    participant Prefs as SharedPreferences (Gson)
    participant FB as FirebaseSyncManager
    participant Cloud as Cloud Firestore (sehir-rehberi-db)

    User->>UI: Publishes Place or Submits Review
    UI->>VM: addPlace(...) / addReview(...)
    VM->>Repo: addPlace(...) / addReview(...)
    Repo->>Repo: 1. Insert into in-memory ArrayList immediately
    Repo->>Prefs: 2. Persist JSON to SharedPreferences (Offline safe!)
    Repo->>FB: 3. upsertPlace() / upsertReview() asynchronously
    FB->>Cloud: Document .set(payload)
    Repo-->>VM: Returns created object immediately (zero lag)
    VM->>VM: refreshAllData() -> UI updates instantly!
    Note over Cloud,Repo: Meanwhile on other devices (or when reconnecting):
    Cloud-->>FB: addSnapshotListener pushes updated collection
    FB-->>Repo: onPlacesUpdated / onReviewsUpdated callback
    Repo->>Repo: Merge remote docs with seeded data & notifyDataChanged()
    Repo-->>VM: repoChangeListener -> refreshAllData() -> Live UI update!
```

---

## 6. Professor Defense Cheat Sheet (Top 11 Expected Questions)

Use these concise, technically accurate answers if your professor drills into design decisions during your presentation:

1. **"What architectural pattern did you use and why?"**
   We used **Single-Activity MVVM** (`MainActivity` + 5 Fragments + Activity-scoped `MainViewModel` + Singleton `AppRepository`). Fragments only handle UI rendering and user events, `MainViewModel` holds lifecycle-aware observable state, and `AppRepository` isolates local + cloud storage. This keeps code modular, testable, and rotation-safe.

2. **"How do you prevent data loss when the user rotates the phone (configuration change)?"**
   Two complementary layers: (1) `MainViewModel` survives configuration changes automatically, holding filtered lists, `MapCameraState`, `AddPlaceDraft`, and tab indices; (2) Fragments also implement `onSaveInstanceState(Bundle)` for transient form text, review drafts, and map coordinates—and we provide dedicated `layout-land/` XML layouts for `AuthFragment` and `ExploreMapFragment`.

3. **"How does your app work without an internet connection (Offline-First)?"**
   `AppRepository` initializes with 10 pre-seeded İzmir places and 20 reviews, keeps fast in-memory `ArrayList`s, and serializes all user changes (custom places, edits, deletions, reviews, favorites, accounts) to `SharedPreferences` using **Gson JSON**. Picked gallery photos are copied into internal `filesDir/place_photos/` so temporary content URIs never expire, and OSMDroid caches tiles in `cacheDir/osmdroid/`. When online, `FirebaseSyncManager` seamlessly syncs with Cloud Firestore.

4. **"Why did you use both `LiveData` and `StateFlow` in `MainViewModel`?"**
   `LiveData` provides simple, lifecycle-aware observation (`observe(viewLifecycleOwner)`) for UI lists and screen flags, while `StateFlow` (`userLocation`) demonstrates Kotlin Coroutines' modern reactive stream collected safely via `repeatOnLifecycle(Lifecycle.State.STARTED)` so GPS redraws pause automatically when the app is backgrounded.

5. **"How do you avoid memory leaks in Fragments?"**
   Three rules enforced in every Fragment: (1) nullable `_binding` cleared to `null` in `onDestroyView()`, (2) coroutines scoped to `viewLifecycleOwner.lifecycleScope` with `!isAdded || _binding == null` guards after async callbacks, and (3) `FirebaseSyncManager.stopListeners()` removes Firestore `ListenerRegistration`s on logout, while `MainViewModel.onCleared()` unregisters its repository listener.

6. **"How do you handle GPS permissions and what happens if the user denies them?"**
   We use the modern `ActivityResultContracts.RequestMultiplePermissions()` API requesting `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`. If granted, we use a 3-tier waterfall via `FusedLocationProviderClient` (`getCurrentLocation` → `lastLocation` → default İzmir Konak/Alsancak coordinates). Because a fix can take several seconds, a late result does not move the camera if the user has already started using the map. If denied, the app gracefully falls back to İzmir center instead of crashing or blocking the map.

7. **"Why OSMDroid instead of Google Maps, and how are map pins drawn?"**
   OSMDroid uses open-source OpenStreetMap (`MAPNIK`) tiles with zero API key billing or vendor lock-in, and stores its cache in private `cacheDir` (requiring no storage permissions). `GeoUtils.createCategoryMarkerDrawable()` procedurally draws distinct color-coded teardrop vector pins with category icons (coffee cup, laptop, music note, frame, tree) on an Android `Canvas`, plus an enlarged halo ring when selected.

8. **"How did you implement Implicit Intents and Android's Photo Picker?"**
   `IntentHelper` centralizes 3 implicit intents: `openDirections` (`ACTION_VIEW` with `geo:` URI targeting Google Maps with web fallback), `sharePlace` (`ACTION_SEND` `text/plain` via `createChooser`), and `shareCurrentLocation`. In `AddPlaceFragment`, we use `ActivityResultContracts.PickVisualMedia` (modern Android Photo Picker), which requires **no** `READ_EXTERNAL_STORAGE` permission.

9. **"Why `ListAdapter` with `DiffUtil` instead of plain `RecyclerView.Adapter`?"**
   `PlaceAdapter` and `ReviewAdapter` extend `ListAdapter` with `DiffUtil.ItemCallback`. Instead of calling `notifyDataSetChanged()` (which redraws the entire list and kills animations), `submitList()` diffs items by ID and content, animating and rebinding only the exact cards that changed.

10. **"How do you handle touch conflicts when putting a Map inside a ScrollView?"**
    In `AddPlaceFragment`, `mapPicker` sits inside a `NestedScrollView`. We attach an `OnTouchListener` that calls `v.parent?.requestDisallowInterceptTouchEvent(true)` on `ACTION_DOWN`/`ACTION_MOVE` and `false` on `ACTION_UP`/`ACTION_CANCEL`, allowing smooth map panning without the scroll view stealing vertical drags.

11. **"How does search work, and does it query Firebase?"**
    Search filters the in-memory `AppRepository.places` list, which already merges seeded places with live Firestore data, so results are instant and also work offline. `PlaceSearch` lowercases the text, strips diacritics with Unicode NFD normalization (`Kızlarağası` → `kizlaragasi`), splits the query into words, and requires every word to appear in the place's name or address. "Bu alanda ara" adds one more condition: the place must be inside the visible map bounds (`SearchArea`).

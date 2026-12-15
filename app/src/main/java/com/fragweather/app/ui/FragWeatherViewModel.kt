package com.fragweather.app.ui

import android.app.Application
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import com.fragweather.app.data.CustomScentInput
import com.fragweather.app.data.FragWeatherDatabase
import com.fragweather.app.data.Perfume
import com.fragweather.app.data.PerfumeRepository
import com.fragweather.app.data.Weather
import com.fragweather.app.data.WeatherRepository
import com.fragweather.app.data.WardrobeItem
import com.fragweather.app.location.Coordinates
import com.fragweather.app.location.LocationProvider
import com.fragweather.app.scoring.Occasion
import com.fragweather.app.scoring.OccasionEngine
import com.fragweather.app.scoring.OccasionFit
import com.fragweather.app.scoring.ScoreBreakdown
import com.fragweather.app.scoring.ScoringEngine
import com.fragweather.app.scoring.CommunityCalibration
import com.fragweather.app.scoring.CommunityCalibrationLoader
import com.fragweather.app.scoring.WearFeedbackBias
import com.fragweather.app.data.WearFeedbackEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScoredPerfume(val perfume: Perfume, val score: ScoreBreakdown)

/** A wardrobe bottle with today's suitability (null until weather loads).
 * [accordTerms] are the bottle's top accord names (lowercase) for mood filtering.
 * [occasionFit]/[occasionTip] are set only while a non-ALL occasion is
 * selected; [displayTotal] is then the blended 70/30 score. */
data class ScoredWardrobeItem(
    val item: WardrobeItem,
    val score: ScoreBreakdown?,
    val accordTerms: List<String> = emptyList(),
    val occasionFit: Int? = null,
    val occasionTip: String? = null
) {
    /** Blended display score (or the plain weather total); -1 while unscored. */
    val displayTotal: Int
        get() = when {
            score == null -> -1
            occasionFit == null -> score.total
            else -> OccasionEngine.blendedTotal(score.total, occasionFit)
        }
}

class FragWeatherViewModel(app: Application) : AndroidViewModel(app) {

    private val perfumeRepo = PerfumeRepository(app)
    private val weatherRepo = WeatherRepository(app)

    private val database: FragWeatherDatabase = Room.databaseBuilder(
        app,
        FragWeatherDatabase::class.java,
        "fragweather.db"
    )
        .addMigrations(*FragWeatherDatabase.MIGRATIONS)
        .build()

    /** Personal wardrobe shelf (Room wardrobe_items, both sprays and attars). */
    val wardrobe: StateFlow<List<WardrobeItem>> = database.wardrobeDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _catalogueReady = MutableStateFlow(false)
    val catalogueReady: StateFlow<Boolean> = _catalogueReady.asStateFlow()

    private val _catalogueCount = MutableStateFlow(0L)
    val catalogueCount: StateFlow<Long> = _catalogueCount.asStateFlow()

    private val _weather = MutableStateFlow<Weather?>(null)
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    private val _weatherLoading = MutableStateFlow(false)
    val weatherLoading: StateFlow<Boolean> = _weatherLoading.asStateFlow()

    private val _locationFallback = MutableStateFlow(false)
    val locationFallback: StateFlow<Boolean> = _locationFallback.asStateFlow()

    /** Display city for the Home location pill / ranked-for labels. */
    private val _cityName = MutableStateFlow("Dhaka")
    val cityName: StateFlow<String> = _cityName.asStateFlow()

    /**
     * Resolves the pill label for [coords]: live reverse-geocoded city
     * (persisted for offline fallback), else the cached detected name,
     * else "Your location". Fallback coords keep the "Dhaka" label (the
     * labelled coordinate fallback, never a selectable preset).
     */
    private suspend fun resolveCityName(coords: Coordinates): String {
        if (coords.isFallback) {
            return weatherRepo.detectedCity() ?: "Dhaka"
        }
        val detected = LocationProvider.detectedCityName(getApplication(), coords)
        if (!detected.isNullOrBlank()) {
            weatherRepo.saveDetectedCity(detected)
            return detected
        }
        return weatherRepo.detectedCity() ?: "Your location"
    }

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _searchResults = MutableStateFlow<List<Perfume>>(emptyList())
    val searchResults: StateFlow<List<Perfume>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _todayPicks = MutableStateFlow<List<ScoredPerfume>>(emptyList())
    val todayPicks: StateFlow<List<ScoredPerfume>> = _todayPicks.asStateFlow()

    /** Wardrobe ranked by today's suitability %, highest first (#1 = best match). */
    private val _rankedWardrobe = MutableStateFlow<List<ScoredWardrobeItem>>(emptyList())
    val rankedWardrobe: StateFlow<List<ScoredWardrobeItem>> = _rankedWardrobe.asStateFlow()

    /** Selected occasion (ALL = plain 40/35/25 weather scores, unchanged). */
    private val _selectedOccasion = MutableStateFlow(Occasion.ALL)
    val selectedOccasion: StateFlow<Occasion> = _selectedOccasion.asStateFlow()

    /** Offline community calibration (null until the asset verifies + loads). */
    private val _calibration = MutableStateFlow<CommunityCalibration?>(null)
    val communityCalibration: StateFlow<CommunityCalibration?> = _calibration.asStateFlow()

    /** On-device wear-feedback history (newest first). */
    val wearFeedback: StateFlow<List<WearFeedbackEntity>> = database.wearFeedbackDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setOccasion(occasion: Occasion) {
        if (_selectedOccasion.value == occasion) return
        _selectedOccasion.value = occasion
        viewModelScope.launch { recomputeRankedWardrobe(wardrobe.value) }
    }

    /** Occasion fit for the Detail card, or null while ALL/weather unavailable. */
    fun occasionFitFor(perfume: Perfume, isAttar: Boolean): OccasionFit? {
        val occasion = _selectedOccasion.value
        if (occasion == Occasion.ALL) return null
        val w = _weather.value ?: return null
        return OccasionEngine.fit(occasion, perfume, perfume.accords, isAttar, w)
    }

    // --- All Fragrances tab: paginated full catalogue with instant FTS4 search ---
    private val _allQuery = MutableStateFlow("")
    val allQuery: StateFlow<String> = _allQuery.asStateFlow()

    private val _allItems = MutableStateFlow<List<Perfume>>(emptyList())
    val allItems: StateFlow<List<Perfume>> = _allItems.asStateFlow()

    private val _allLoading = MutableStateFlow(false)
    val allLoading: StateFlow<Boolean> = _allLoading.asStateFlow()

    private val _allEndReached = MutableStateFlow(false)
    val allEndReached: StateFlow<Boolean> = _allEndReached.asStateFlow()

    private var allJob: Job? = null

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var searchJob: Job? = null
    private var lastCoords: Coordinates = LocationProvider.FALLBACK

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                weatherRepo.detectedCity()?.let { _cityName.value = it }
                perfumeRepo.ensureCatalogueReady()
                _catalogueCount.value = perfumeRepo.count()
                _catalogueReady.value = true
                _calibration.value = CommunityCalibrationLoader.load(getApplication())
                recomputeRankedWardrobe(wardrobe.value)
                _searchResults.value = perfumeRepo.topByVotes(40)
                computeTodayPicks()
                loadAllPage(reset = true)
            }.onFailure {
                _message.value = "Catalogue failed to load: ${it.message}"
            }
        }
        // Keep the ranked wardrobe in sync with every Room change + weather load.
        viewModelScope.launch {
            wardrobe.collect { items -> recomputeRankedWardrobe(items) }
        }
        // Personal wear history re-ranks the shelf whenever a tap lands.
        viewModelScope.launch {
            wearFeedback.collect { recomputeRankedWardrobe(wardrobe.value) }
        }
    }

    /**
     * Entry point once permission state is known. Safe to call again after
     * the user grants location permission (reloads coords + weather).
     */
    fun startWithPermission(granted: Boolean) {
        viewModelScope.launch {
            val coords = if (granted) {
                LocationProvider.currentCoordinates(getApplication())
            } else {
                LocationProvider.FALLBACK
            }
            lastCoords = coords
            _locationFallback.value = coords.isFallback
            _cityName.value = resolveCityName(coords)
            loadWeather(forceRefresh = false)
        }
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val coords = LocationProvider.currentCoordinates(getApplication())
            lastCoords = coords
            _locationFallback.value = coords.isFallback
            _cityName.value = resolveCityName(coords)
            loadWeather(forceRefresh = true)
        }
    }

    /**
     * User-initiated refresh (header location button / floating pill refresh).
     * Unlike the silent startup path, every manual tap gets feedback:
     * permission missing → message + permission request; GPS off → message;
     * fetch outcome → success / cached / failed message. Loading state is
     * [_weatherLoading], rendered by the refresh controls themselves.
     */
    fun onManualRefresh(hasPermission: Boolean, requestPermission: () -> Unit) {
        if (_weatherLoading.value) return
        if (!hasPermission) {
            _message.value = "Location permission is required to fetch local weather"
            requestPermission()
            return
        }
        val app = getApplication<Application>()
        val locationManager = app.getSystemService(LocationManager::class.java)
        val locationOn = locationManager != null && (
            runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) ||
                runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
            )
        if (!locationOn) {
            _message.value = "Location is turned off — enable GPS and try again"
            return
        }
        viewModelScope.launch {
            _weatherLoading.value = true
            try {
                val coords = LocationProvider.currentCoordinates(app)
                lastCoords = coords
                _locationFallback.value = coords.isFallback
            _cityName.value = resolveCityName(coords)
                val w = withContext(Dispatchers.IO) {
                    weatherRepo.getWeather(coords.latitude, coords.longitude, forceRefresh = true)
                }
                _weather.value = w
                _message.value = when {
                    !w.fromCache && !w.estimated -> "Weather updated just now"
                    w.fromCache && !hasValidatedInternet() ->
                        "No internet connection — showing cached weather"
                    w.fromCache -> "Couldn't fetch live weather — showing cached weather"
                    else -> "Couldn't fetch live weather — check your connection"
                }
            } finally {
                _weatherLoading.value = false
            }
            computeTodayPicks()
            recomputeRankedWardrobe(wardrobe.value)
        }
    }

    private fun hasValidatedInternet(): Boolean = runCatching {
        val cm = getApplication<Application>()
            .getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    private suspend fun loadWeather(forceRefresh: Boolean) {
        _weatherLoading.value = true
        val w = withContext(Dispatchers.IO) {
            weatherRepo.getWeather(lastCoords.latitude, lastCoords.longitude, forceRefresh)
        }
        _weather.value = w
        _weatherLoading.value = false
        computeTodayPicks()
        recomputeRankedWardrobe(wardrobe.value)
    }

    private suspend fun recomputeRankedWardrobe(items: List<WardrobeItem>) {
        val w = _weather.value
        if (w == null) {
            _rankedWardrobe.value = items.map {
                ScoredWardrobeItem(
                    it, null,
                    ScoringEngine.customAccordTerms(it).map { t -> t.name.lowercase() }
                )
            }
            return
        }
        val catalogueIds = items
            .filter { it.perfumeId > 0 && it.customAccords.isBlank() }
            .map { it.perfumeId }
            .distinct()
        val byId = withContext(Dispatchers.IO) {
            runCatching { perfumeRepo.byIds(catalogueIds) }.getOrDefault(emptyList())
        }.associateBy { it.id }
        val occasion = _selectedOccasion.value
        val ranked = items
            .map { item ->
                val cataloguePerfume = byId[item.perfumeId]
                val terms = cataloguePerfume?.let { perfume ->
                    Perfume.parseWeighted(perfume.accordsRaw).take(4).map { t -> t.name.lowercase() }
                } ?: ScoringEngine.customAccordTerms(item).map { t -> t.name.lowercase() }
                val fit = if (occasion == Occasion.ALL) null else OccasionEngine.fit(
                    occasion,
                    cataloguePerfume,
                    cataloguePerfume?.accords ?: ScoringEngine.customAccordTerms(item),
                    item.format == "ATTAR",
                    w
                )
                ScoredWardrobeItem(
                    item,
                    ScoringEngine.scoreWardrobe(
                        item, cataloguePerfume, w,
                        calibration = _calibration.value,
                        personalBias = WearFeedbackBias.bottleBias(
                            wearFeedback.value,
                            cataloguePerfume ?: Perfume(
                                id = item.perfumeId, name = item.name, brand = item.brand,
                                accordsRaw = item.customAccords
                            ),
                            w.apparentTemperatureC, w.humidityPercent
                        )
                    ),
                    terms,
                    fit?.fit,
                    fit?.tip
                )
            }
            .sortedWith(
                compareByDescending<ScoredWardrobeItem> { it.displayTotal }
                    .thenByDescending { it.item.addedAt }
            )
        _rankedWardrobe.value = ranked
    }

    private suspend fun computeTodayPicks() {
        if (!_catalogueReady.value) return
        val w = _weather.value ?: return
        val picks = withContext(Dispatchers.IO) {
            perfumeRepo.topCandidates(800)
                .map {
                    ScoredPerfume(
                        it, ScoringEngine.score(
                            it, w,
                            calibration = _calibration.value,
                            personalBias = WearFeedbackBias.bottleBias(
                                wearFeedback.value, it, w.apparentTemperatureC, w.humidityPercent
                            )
                        )
                    )
                }
                .sortedByDescending { it.score.total }
                .take(12)
        }
        _todayPicks.value = picks
    }

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(180) // instant-but-not-spammy: search as you type
            _searching.value = true
            val results = withContext(Dispatchers.IO) {
                if (!_catalogueReady.value) emptyList()
                else perfumeRepo.search(
                    newQuery, 40,
                    scoreOf = _weather.value?.let { weather ->
                        { p: Perfume -> ScoringEngine.score(p, weather).total }
                    }
                )
            }
            _searchResults.value = results
            _searching.value = false
        }
    }

    fun scoreFor(perfume: Perfume): ScoreBreakdown? {
        val w = _weather.value ?: return null
        return ScoringEngine.score(
            perfume, w,
            calibration = _calibration.value,
            personalBias = WearFeedbackBias.bottleBias(
                wearFeedback.value, perfume, w.apparentTemperatureC, w.humidityPercent
            )
        )
    }

    fun addToWardrobe(perfume: Perfume, format: String, concentration: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dao = database.wardrobeDao()
            // One bottle per fragrance family: re-saving or switching to a
            // sibling concentration updates the existing entry (pointing it
            // at the selected variant row) instead of adding a duplicate.
            val familyIds = perfumeRepo.concentrationFamily(perfume).map { it.id }
            val existing = dao.getByPerfumeIds(familyIds).firstOrNull()
            if (existing != null) {
                dao.update(
                    existing.copy(
                        perfumeId = perfume.id,
                        name = perfume.name,
                        brand = perfume.brand,
                        format = format,
                        concentration = concentration
                    )
                )
                familyIds.forEach { dao.deleteByPerfumeIdExcept(it, existing.id) }
                _message.value = "${perfume.name} wardrobe entry updated"
            } else {
                dao.insert(
                    WardrobeItem(
                        perfumeId = perfume.id,
                        name = perfume.name,
                        brand = perfume.brand,
                        format = format,
                        concentration = concentration
                    )
                )
                _message.value = "${perfume.name} added to your wardrobe"
            }
        }
    }

    /** Real concentration-variant family for [perfume] from perfumes.db. */
    suspend fun concentrationFamily(perfume: Perfume): List<Perfume> =
        perfumeRepo.concentrationFamily(perfume)

    fun addCustomToWardrobe(
            name: String,
            brand: String,
            format: com.fragweather.app.data.WardrobeFormat,
            accords: List<String>,
            primarySeason: String
        ) {
            // Defence in depth: the sheet caps Name/Brand and the accord count, but
            // the ViewModel is the persistence boundary — strip control/bidi
            // characters and enforce the same limits here.
            val cleaned = CustomScentInput.validate(name, brand, accords, primarySeason)
            val error = cleaned.error
            if (error != null) {
                _message.value = error
                return
            }
            viewModelScope.launch(Dispatchers.IO) {
                val dao = database.wardrobeDao()
                // One bottle per custom scent: same name+brand updates in place.
                val existing = dao.getCustomByNameBrand(cleaned.name, cleaned.brand)
                if (existing != null) {
                    dao.update(
                        existing.copy(
                            brand = cleaned.brand,
                            format = format.name,
                            concentration = if (format == com.fragweather.app.data.WardrobeFormat.ATTAR) "Pure Oil" else "EDP",
                            customAccords = ScoringEngine.encodeCustomAccords(cleaned.accords),
                            primarySeason = cleaned.primarySeason
                        )
                    )
                    dao.deleteCustomExceptByNameBrand(cleaned.name, cleaned.brand, existing.id)
                    _message.value = "Updated custom ${format.label.lowercase()} “${cleaned.name}” in your wardrobe"
                } else {
                    dao.insert(
                        WardrobeItem(
                            perfumeId = 0,
                            name = cleaned.name,
                            brand = cleaned.brand,
                            format = format.name,
                            concentration = if (format == com.fragweather.app.data.WardrobeFormat.ATTAR) "Pure Oil" else "EDP",
                            customAccords = ScoringEngine.encodeCustomAccords(cleaned.accords),
                            primarySeason = cleaned.primarySeason
                        )
                    )
                    _message.value = "Added custom ${format.label.lowercase()} “${cleaned.name}” to your wardrobe"
                }
            }
        }

    fun onAllQueryChange(newQuery: String) {
        _allQuery.value = newQuery
        allJob?.cancel()
        allJob = viewModelScope.launch {
            delay(200)
            loadAllPage(reset = true)
        }
    }

    fun loadMoreAllFragrances() {
        if (_allLoading.value || _allEndReached.value || !_catalogueReady.value) return
        viewModelScope.launch { loadAllPage(reset = false) }
    }

    private suspend fun loadAllPage(reset: Boolean) {
        if (!_catalogueReady.value) return
        if (_allLoading.value) return
        _allLoading.value = true
        val offset = if (reset) 0 else _allItems.value.size
        val page = withContext(Dispatchers.IO) {
            runCatching { perfumeRepo.page(offset, PAGE_SIZE, _allQuery.value) }
                .getOrDefault(emptyList())
        }
        _allItems.value = if (reset) page else (_allItems.value + page).distinctBy { it.id }
        _allEndReached.value = page.size < PAGE_SIZE
        _allLoading.value = false
    }

    fun removeFromWardrobe(item: WardrobeItem) {
        viewModelScope.launch(Dispatchers.IO) {
            database.wardrobeDao().delete(item)
            _message.value = "${item.name} removed from wardrobe"
        }
    }

    /**
     * Records one wear-feedback tap (+1 worked / -1 too heavy) with today's
     * telemetry. Keys come from WearFeedbackKeys (bottle key + family/pair
     * secondary key) so bias matching stays exact and offline.
     */
    fun recordWearFeedback(primaryKey: String, secondaryKey: String, rating: Int) {
        val w = _weather.value
        viewModelScope.launch(Dispatchers.IO) {
            database.wearFeedbackDao().insert(
                WearFeedbackEntity(
                    primaryKey = primaryKey,
                    secondaryKey = secondaryKey,
                    realFeelC = w?.apparentTemperatureC ?: 24.0,
                    humidity = w?.humidityPercent ?: 65,
                    isDay = w?.isDay ?: true,
                    rating = rating.coerceIn(-1, 1)
                )
            )
        }
        _message.value = if (rating > 0) {
            "Thanks — noted for next time"
        } else {
            "Noted — similar bottles will rank lower"
        }
    }

    /** Clears all personal wear history (About sheet reset). */
    fun resetWearFeedback() {
        viewModelScope.launch(Dispatchers.IO) {
            database.wearFeedbackDao().deleteAll()
        }
        _message.value = "Wear feedback reset"
    }

    fun findPerfume(id: Long, onLoaded: (Perfume?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val perfume = runCatching { perfumeRepo.byId(id) }.getOrNull()
            withContext(Dispatchers.Main) { onLoaded(perfume) }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    companion object {
        private const val PAGE_SIZE = 50
    }
}

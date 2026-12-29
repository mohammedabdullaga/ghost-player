package com.eliteprime.app.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.local.entity.Movie
import com.eliteprime.app.data.local.entity.Series
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.data.personalization.TasteScoringEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class TasteOnboardingUiState(
    val step: Int = 0, // 0 = Genres & Brands, 1 = Pick 3-5 Seed Titles
    val selectedGenres: Set<String> = emptySet(),
    val selectedBrands: Set<String> = emptySet(),
    val candidateTitles: List<TasteScoringEngine.OnboardingSeedTitle> = TasteScoringEngine.FALLBACK_SEED_TITLES,
    val selectedSeeds: List<TasteScoringEngine.OnboardingSeedTitle> = emptyList(),
    val searchQuery: String = "",
    val isSubmitting: Boolean = false
) {
    val filteredTitles: List<TasteScoringEngine.OnboardingSeedTitle>
        get() {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return candidateTitles
            return candidateTitles.filter {
                it.title.lowercase().contains(q) ||
                    it.categoryName.lowercase().contains(q) ||
                    it.genresCsv.lowercase().contains(q)
            }
        }
}

@HiltViewModel
class TasteOnboardingViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val tastePersonalizationRepository: TastePersonalizationRepository
) : ViewModel() {

    companion object {
        const val MAX_SEED_TITLES = 5
    }

    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val seriesBox = boxStore.boxFor(Series::class.java)

    private val _uiState = MutableStateFlow(TasteOnboardingUiState())
    val uiState: StateFlow<TasteOnboardingUiState> = _uiState.asStateFlow()

    init {
        loadInitialSelectionsAndCatalog()
    }

    private fun loadInitialSelectionsAndCatalog() {
        viewModelScope.launch {
            val existing = tastePersonalizationRepository.profileState.value
            val catalogCandidates = withContext(Dispatchers.IO) {
                buildCandidateSeedTitles()
            }
            _uiState.update { state ->
                state.copy(
                    selectedGenres = existing.selectedGenres.toSet(),
                    selectedBrands = existing.selectedBrands.toSet(),
                    candidateTitles = catalogCandidates
                )
            }
        }
    }

    private fun buildCandidateSeedTitles(): List<TasteScoringEngine.OnboardingSeedTitle> {
        val result = LinkedHashMap<String, TasteScoringEngine.OnboardingSeedTitle>()

        val topSeries = runCatching {
            seriesBox.all
                .asSequence()
                .filter { it.name.isNotBlank() && !it.cover.isNullOrBlank() }
                .sortedWith(
                    compareByDescending<Series> { it.isTrendingThisWeek }
                        .thenByDescending { it.rating }
                )
                .take(24)
                .toList()
        }.getOrDefault(emptyList())

        val topMovies = runCatching {
            movieBox.all
                .asSequence()
                .filter { it.name.isNotBlank() && !it.streamIcon.isNullOrBlank() }
                .sortedWith(
                    compareByDescending<Movie> { it.isTrendingThisWeek }
                        .thenByDescending { it.rating }
                )
                .take(24)
                .toList()
        }.getOrDefault(emptyList())

        // Interleave series and movies from the user's synced IPTV catalog
        val maxLen = maxOf(topSeries.size, topMovies.size)
        for (i in 0 until maxLen) {
            if (i < topSeries.size) {
                val s = topSeries[i]
                val norm = TasteScoringEngine.normalizeTitle(s.name)
                if (norm.length >= 2 && !result.containsKey(norm)) {
                    result[norm] = TasteScoringEngine.OnboardingSeedTitle(
                        title = s.name.trim(),
                        mediaType = "tv",
                        tmdbId = s.tmdbId.toInt(),
                        posterUrl = s.cover.orEmpty(),
                        categoryName = s.category.target?.categoryName.orEmpty(),
                        genresCsv = s.genre.orEmpty()
                    )
                }
            }
            if (i < topMovies.size) {
                val m = topMovies[i]
                val norm = TasteScoringEngine.normalizeTitle(m.name)
                if (norm.length >= 2 && !result.containsKey(norm)) {
                    result[norm] = TasteScoringEngine.OnboardingSeedTitle(
                        title = m.name.trim(),
                        mediaType = "movie",
                        tmdbId = m.tmdbId.toInt(),
                        posterUrl = m.streamIcon.orEmpty(),
                        categoryName = m.category.target?.categoryName.orEmpty(),
                        genresCsv = m.genre.orEmpty()
                    )
                }
            }
            if (result.size >= 36) break
        }

        // Always append curated TMDB-linked fallback seeds so cold-start works even before catalog finishes syncing
        TasteScoringEngine.FALLBACK_SEED_TITLES.forEach { fallback ->
            val norm = TasteScoringEngine.normalizeTitle(fallback.title)
            if (!result.containsKey(norm)) {
                result[norm] = fallback
            }
        }

        return result.values.toList()
    }

    fun toggleGenre(key: String) {
        _uiState.update { state ->
            val next = state.selectedGenres.toMutableSet()
            if (!next.add(key)) next.remove(key)
            state.copy(selectedGenres = next)
        }
    }

    fun toggleBrand(key: String) {
        _uiState.update { state ->
            val next = state.selectedBrands.toMutableSet()
            if (!next.add(key)) next.remove(key)
            state.copy(selectedBrands = next)
        }
    }

    fun toggleSeed(seed: TasteScoringEngine.OnboardingSeedTitle) {
        _uiState.update { state ->
            val exists = state.selectedSeeds.any { it.title.equals(seed.title, ignoreCase = true) }
            val next = if (exists) {
                state.selectedSeeds.filterNot { it.title.equals(seed.title, ignoreCase = true) }
            } else if (state.selectedSeeds.size < MAX_SEED_TITLES) {
                state.selectedSeeds + seed
            } else {
                state.selectedSeeds
            }
            state.copy(selectedSeeds = next)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun goToStep(step: Int) {
        _uiState.update { it.copy(step = step.coerceIn(0, 1)) }
    }

    fun skipOnboarding(onComplete: () -> Unit) {
        if (_uiState.value.isSubmitting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            tastePersonalizationRepository.skipOnboarding()
            onComplete()
        }
    }

    fun finishOnboarding(onComplete: () -> Unit) {
        if (_uiState.value.isSubmitting) return
        val snapshot = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true) }
            tastePersonalizationRepository.completeOnboarding(
                selectedGenres = snapshot.selectedGenres.toList(),
                selectedBrands = snapshot.selectedBrands.toList(),
                seedTitles = snapshot.selectedSeeds
            )
            onComplete()
        }
    }
}

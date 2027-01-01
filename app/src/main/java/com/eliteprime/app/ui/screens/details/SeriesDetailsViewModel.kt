package com.eliteprime.app.ui.screens.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.local.entity.*
import com.eliteprime.app.data.personalization.TastePersonalizationRepository
import com.eliteprime.app.data.repository.ProfileRepository
import com.eliteprime.app.data.repository.SimilarTitlesRepository
import com.eliteprime.app.data.repository.TmdbLogoRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.domain.model.DownloadContentType
import com.eliteprime.app.domain.model.DownloadRequest
import com.eliteprime.app.domain.model.DownloadStatus
import com.eliteprime.app.domain.model.Result
import com.eliteprime.app.domain.repository.DownloadManager
import com.eliteprime.app.domain.repository.PlaybackHistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeasonWithEpisodes(
    val season: Season,
    val episodes: List<Episode>
)

@HiltViewModel
class SeriesDetailsViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository,
    private val similarTitlesRepository: SimilarTitlesRepository,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val downloadManager: DownloadManager,
    private val playbackHistoryRepository: PlaybackHistoryRepository,
    private val tastePersonalizationRepository: TastePersonalizationRepository,
    private val profileRepository: ProfileRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val seriesId: Long = savedStateHandle.get<Long>("id") ?: 0
    private val seriesBox = boxStore.boxFor(Series::class.java)
    private val seasonBox = boxStore.boxFor(Season::class.java)
    private val episodeBox = boxStore.boxFor(Episode::class.java)
    private val accountBox = boxStore.boxFor(XtreamAccount::class.java)

    @OptIn(ExperimentalCoroutinesApi::class)
    val series = seriesBox.query().equal(Series_.id, seriesId).build().flow().map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val tmdbLogoUrl: StateFlow<String?> = series
        .distinctUntilChangedBy { s -> s?.let { "${it.id}|${it.tmdbId}" } }
        .mapLatest { s ->
            if (s == null) null
            else try {
                tmdbLogoRepository.resolveLogoForMedia(
                    streamId = s.id,
                    rawTitle = s.name,
                    isSeries = true,
                    knownTmdbId = s.tmdbId.takeIf { it > 0L }?.toInt()
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _selectedSeasonNumber = MutableStateFlow<Int?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val seasons: StateFlow<List<SeasonWithEpisodes>> = combine(
        seasonBox.query().equal(Season_.seriesId, seriesId).build().flow(),
        episodeBox.query().equal(Episode_.seriesId, seriesId).build().flow()
    ) { seasonList, _ ->
        seasonList.sortedBy { it.seasonNumber }.map { season ->
            SeasonWithEpisodes(
                season = season,
                episodes = season.episodes.toList().sortedBy { it.episodeNumber }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val resumeEpisode = seasons.map { seasonList ->
        var lastWatched: Episode? = null
        for (swE in seasonList) {
            for (episode in swE.episodes) {
                if (episode.watchProgress > 0) {
                    if (lastWatched == null || episode.lastWatchedAt > lastWatched.lastWatchedAt) {
                        lastWatched = episode
                    }
                }
            }
        }
        
        // Auto-select season based on resume episode if no season is selected yet
        if (lastWatched != null && _selectedSeasonNumber.value == null) {
            _selectedSeasonNumber.value = lastWatched.seasonNumber
        }
        
        lastWatched
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val selectedSeason = combine(seasons, _selectedSeasonNumber) { list, number ->
        if (list.isEmpty()) null
        else if (number == null) list.firstOrNull()
        else list.find { it.season.seasonNumber == number } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val relatedSeries = series
        .distinctUntilChangedBy { s ->
            s?.let { "${it.id}|${it.tmdbId}|${it.genre.orEmpty()}|${it.remoteCategoryId.orEmpty()}" }
        }
        .flatMapLatest { s ->
            if (s == null) flowOf(emptyList())
            else similarTitlesRepository.observeSimilarSeries(s)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val episodeDownloads = downloadManager.observeAllDownloads()
        .map { downloads ->
            downloads.filter { it.seriesId == seriesId }
                .associateBy { it.contentId }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        loadDetails()
    }

    private fun loadDetails() {
        viewModelScope.launch {
            val s = seriesBox.get(seriesId)
            if (s != null) {
                // Fetch from repository which updates the object and saves it to DB
                xtreamRepository.fetchSeriesDetails(s)
            }
        }
    }

    private val _pendingReturnEpisodeId = MutableStateFlow<Long?>(null)
    val pendingReturnEpisodeId: StateFlow<Long?> = _pendingReturnEpisodeId.asStateFlow()

    fun markEpisodeLaunched(episodeId: Long, fromEpisodeShelf: Boolean) {
        _pendingReturnEpisodeId.value = if (fromEpisodeShelf) episodeId else null
    }

    fun clearPendingReturnEpisode() {
        _pendingReturnEpisodeId.value = null
    }

    fun selectSeason(swE: SeasonWithEpisodes) {
        _selectedSeasonNumber.value = swE.season.seasonNumber
    }

    fun toggleFavorite(addedMsg: String = "Added to favorites", removedMsg: String = "Removed from favorites") {
        viewModelScope.launch {
            val current = series.value ?: return@launch
            current.isFavorite = !current.isFavorite
            seriesBox.put(current)
            profileRepository.recordFavoriteChange(ProfileRepository.TYPE_SERIES, current.id, current.isFavorite)
            tastePersonalizationRepository.recordFavoriteSignalAsync(
                streamId = current.id,
                contentType = "series",
                title = current.name,
                categoryName = current.category.target?.categoryName.orEmpty(),
                rawGenre = current.genre.orEmpty(),
                isFavorite = current.isFavorite,
                tmdbId = current.tmdbId.toInt()
            )
            _userMessage.emit(if (current.isFavorite) addedMsg else removedMsg)
        }
    }

    private val _userMessage = MutableSharedFlow<String>()
    val userMessage = _userMessage.asSharedFlow()

    fun downloadEpisode(episode: Episode) {
        viewModelScope.launch {
            val s = series.value ?: return@launch
            val account = runCatching {
                accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
            }.getOrNull() ?: return@launch
            
            val request = DownloadRequest(
                providerId = account.id,
                contentType = DownloadContentType.SERIES_EPISODE,
                contentId = episode.id,
                contentName = "${s.name} - ${episode.title}",
                streamUrl = "", 
                containerExtension = episode.containerExtension,
                posterUrl = episode.coverUrl ?: s.cover,
                seriesId = s.id,
                seasonNumber = episode.seasonNumber,
                episodeNumber = episode.episodeNumber
            )
            val result = downloadManager.enqueueDownload(request)
            if (result is Result.Success) {
                _userMessage.emit("Episode added to download queue")
            } else if (result is Result.Error) {
                _userMessage.emit(result.message)
            }
        }
    }
}

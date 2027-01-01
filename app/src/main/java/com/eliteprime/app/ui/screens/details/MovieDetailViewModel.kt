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
import com.eliteprime.app.domain.model.Result
import com.eliteprime.app.domain.repository.DownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    private val boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository,
    private val similarTitlesRepository: SimilarTitlesRepository,
    private val tmdbLogoRepository: TmdbLogoRepository,
    private val downloadManager: DownloadManager,
    private val tastePersonalizationRepository: TastePersonalizationRepository,
    private val profileRepository: ProfileRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val movieId: Long = savedStateHandle.get<Long>("id") ?: 0
    private val movieBox = boxStore.boxFor(Movie::class.java)
    private val accountBox = boxStore.boxFor(XtreamAccount::class.java)

    @OptIn(ExperimentalCoroutinesApi::class)
    val movie = movieBox.query().equal(Movie_.id, movieId).build().flow().map { it.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val tmdbLogoUrl: StateFlow<String?> = movie
        .distinctUntilChangedBy { m -> m?.let { "${it.id}|${it.tmdbId}" } }
        .mapLatest { m ->
            if (m == null) null
            else try {
                tmdbLogoRepository.resolveLogoForMedia(
                    streamId = m.id,
                    rawTitle = m.name,
                    isSeries = false,
                    knownTmdbId = m.tmdbId.takeIf { it > 0L }?.toInt()
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Exception) {
                null
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val relatedMovies = movie
        .distinctUntilChangedBy { m ->
            m?.let { "${it.id}|${it.tmdbId}|${it.genre.orEmpty()}|${it.remoteCategoryId.orEmpty()}" }
        }
        .flatMapLatest { m ->
            if (m == null) flowOf(emptyList())
            else similarTitlesRepository.observeSimilarMovies(m)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadDetails()
    }

    val downloadItem = downloadManager.observeAllDownloads()
        .map { downloads ->
            downloads.find { it.contentId == movieId && it.contentType == DownloadContentType.MOVIE }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun loadDetails() {
        viewModelScope.launch {
            val m = movieBox.get(movieId)
            if (m != null) {
                // Fetch from repository which updates the object and saves it to DB
                xtreamRepository.fetchMovieDetails(m)
            }
        }
    }

    fun toggleFavorite(addedMsg: String = "Added to favorites", removedMsg: String = "Removed from favorites") {
        viewModelScope.launch {
            val current = movie.value ?: return@launch
            current.isFavorite = !current.isFavorite
            movieBox.put(current)
            profileRepository.recordFavoriteChange(ProfileRepository.TYPE_MOVIE, current.id, current.isFavorite)
            tastePersonalizationRepository.recordFavoriteSignalAsync(
                streamId = current.id,
                contentType = "movie",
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

    fun downloadMovie() {
        viewModelScope.launch {
            val m = movie.value ?: return@launch
            val account = runCatching {
                accountBox.query().equal(XtreamAccount_.isActive, true).build().use { it.findFirst() }
            }.getOrNull() ?: return@launch
            
            val request = DownloadRequest(
                providerId = account.id,
                contentType = DownloadContentType.MOVIE,
                contentId = m.id,
                contentName = m.name,
                streamUrl = "", // Managed by DownloadManager
                containerExtension = m.containerExtension,
                posterUrl = m.streamIcon
            )
            val result = downloadManager.enqueueDownload(request)
            if (result is Result.Success) {
                _userMessage.emit("Movie added to download queue")
            } else if (result is Result.Error) {
                _userMessage.emit(result.message)
            }
        }
    }
}

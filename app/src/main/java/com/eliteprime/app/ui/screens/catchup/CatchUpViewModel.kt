package com.eliteprime.app.ui.screens.catchup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.Category_
import com.eliteprime.app.data.local.entity.LiveStream
import com.eliteprime.app.data.local.entity.LiveStream_
import com.eliteprime.app.data.model.CatchUpProgram
import com.eliteprime.app.data.repository.CategoryOrderHelper
import com.eliteprime.app.data.repository.PreferenceRepository
import com.eliteprime.app.data.repository.XtreamRepository
import com.eliteprime.app.ui.tv.screens.shouldShowByContentFilter
import com.eliteprime.app.util.SearchTextNormalizer
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.lifecycle.HiltViewModel
import io.objectbox.BoxStore
import io.objectbox.kotlin.flow
import io.objectbox.query.QueryBuilder.StringOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class CatchUpDayTab(
    val dayKey: String,          // "yyyy-MM-dd"
    val dayStartMs: Long,
    val displayDate: String,     // e.g. "19 Nov"
    val relativeIndex: Int       // 0 = Today, 1 = Yesterday, etc.
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CatchUpViewModel @Inject constructor(
    boxStore: BoxStore,
    private val xtreamRepository: XtreamRepository,
    preferenceRepository: PreferenceRepository
) : ViewModel() {

    private val categoryBox = boxStore.boxFor(Category::class.java)
    private val liveBox = boxStore.boxFor(LiveStream::class.java)

    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    val selectedCategoryId = _selectedCategoryId.asStateFlow()

    private val _selectedChannel = MutableStateFlow<LiveStream?>(null)
    val selectedChannel = _selectedChannel.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    private val _allPrograms = MutableStateFlow<List<CatchUpProgram>>(emptyList())
    val allPrograms = _allPrograms.asStateFlow()

    private val _isLoadingPrograms = MutableStateFlow(false)
    val isLoadingPrograms = _isLoadingPrograms.asStateFlow()

    private val _selectedDayKey = MutableStateFlow<String?>(null)
    val selectedDayKey = _selectedDayKey.asStateFlow()

    private var fetchJob: Job? = null

    private val allCatchUpStreamsFlow: Flow<List<LiveStream>> = combine(
        liveBox.query()
            .equal(LiveStream_.tvArchive, 1)
            .equal(LiveStream_.isHidden, false)
            .order(LiveStream_.order)
            .build()
            .flow()
            .flowOn(Dispatchers.IO),
        preferenceRepository.hideNonArContent
    ) { streams, hideNonAr ->
        streams.filter { shouldShowByContentFilter(it.name, hideNonAr) }
    }.flowOn(Dispatchers.Default)

    /**
     * Provider live categories that actually contain at least one Catch-Up enabled channel (tvArchive == 1).
     */
    val categories: StateFlow<List<Category>> = combine(
        categoryBox.query()
            .equal(Category_.type, "live", StringOrder.CASE_INSENSITIVE)
            .equal(Category_.isHidden, false)
            .order(Category_.order)
            .build()
            .flow()
            .flowOn(Dispatchers.IO),
        allCatchUpStreamsFlow,
        preferenceRepository.hideNonArContent
    ) { cats, catchUpStreams, hideNonAr ->
        val categoryIdsWithArchive = catchUpStreams.mapNotNull { it.remoteCategoryId }.toSet()
        cats.filter { cat ->
            !cat.isVirtual &&
                cat.categoryId in categoryIdsWithArchive &&
                shouldShowByContentFilter(cat.categoryName, hideNonAr)
        }.sortedBy { it.order }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Channels in the selected category (or all catch-up channels if no category selected / "ALL").
     */
    val channels: StateFlow<List<LiveStream>> = combine(
        allCatchUpStreamsFlow,
        _selectedCategoryId,
        _searchQuery
    ) { streams, catId, query ->
        val byCat = if (catId.isNullOrBlank() || catId == "ALL") {
            streams
        } else {
            streams.filter { it.remoteCategoryId.equals(catId, ignoreCase = true) }
        }
        if (query.isBlank()) {
            byCat
        } else {
            val prepared = SearchTextNormalizer.prepareQuery(query)
            if (prepared.isEmpty) byCat
            else byCat.filter { SearchTextNormalizer.matchesQuery(it.name, prepared) }
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Available day tabs derived from the selected channel's archive duration and loaded programs.
     */
    val dayTabs: StateFlow<List<CatchUpDayTab>> = combine(
        _selectedChannel,
        _allPrograms
    ) { channel, programs ->
        if (channel == null) return@combine emptyList()
        val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        val displayFormat = SimpleDateFormat("EEE, dd MMM", Locale.getDefault())

        val programDayKeys = programs.map { keyFormat.format(Date(it.startTimeMs)) }.distinct()
        val maxDays = (channel.tvArchiveDuration.takeIf { it > 0 } ?: 3).coerceIn(1, 14)

        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStartMs = cal.timeInMillis

        val generatedTabs = (0 until maxDays).map { offset ->
            val dayCal = Calendar.getInstance().apply {
                timeInMillis = todayStartMs
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val key = keyFormat.format(dayCal.time)
            CatchUpDayTab(
                dayKey = key,
                dayStartMs = dayCal.timeInMillis,
                displayDate = displayFormat.format(dayCal.time),
                relativeIndex = offset
            )
        }

        if (programDayKeys.isNotEmpty()) {
            val withPrograms = generatedTabs.filter { it.dayKey in programDayKeys }
            if (withPrograms.isNotEmpty()) withPrograms else generatedTabs
        } else {
            generatedTabs
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * Archived programs for the currently selected day tab, sorted chronologically.
     */
    val programsForSelectedDay: StateFlow<List<CatchUpProgram>> = combine(
        _allPrograms,
        _selectedDayKey,
        dayTabs
    ) { programs, selectedKey, tabs ->
        val activeKey = selectedKey ?: tabs.firstOrNull()?.dayKey ?: return@combine emptyList()
        val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
        programs
            .filter { keyFormat.format(Date(it.startTimeMs)) == activeKey }
            .sortedByDescending { it.startTimeMs }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        // Automatically select the first category and first channel when loaded
        viewModelScope.launch {
            categories.collectLatest { catList ->
                if (_selectedCategoryId.value == null && catList.isNotEmpty()) {
                    _selectedCategoryId.value = catList.first().categoryId
                }
            }
        }
        viewModelScope.launch {
            channels.collectLatest { chList ->
                val current = _selectedChannel.value
                if (chList.isNotEmpty() && (current == null || chList.none { it.id == current.id })) {
                    selectChannel(chList.first())
                }
            }
        }
    }

    fun selectCategory(categoryId: String?) {
        _selectedCategoryId.value = categoryId
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectDay(dayKey: String) {
        _selectedDayKey.value = dayKey
    }

    fun selectChannel(channel: LiveStream) {
        if (_selectedChannel.value?.id == channel.id && _allPrograms.value.isNotEmpty()) return
        _selectedChannel.value = channel
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            _isLoadingPrograms.value = true
            _allPrograms.value = emptyList()
            try {
                val loaded = xtreamRepository.fetchCatchUpProgramsForChannel(channel)
                val finalPrograms = if (loaded.isNotEmpty()) {
                    loaded
                } else {
                    // Fallback synthetic hourly time-slots when a panel supports timeshift (tv_archive=1)
                    // but does not populate EPG listings for this channel, so users can still replay any hour!
                    buildFallbackHourlySlots(channel)
                }
                _allPrograms.value = finalPrograms
                val keyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                val firstDay = finalPrograms.firstOrNull()?.let { keyFormat.format(Date(it.startTimeMs)) }
                _selectedDayKey.value = firstDay
            } catch (e: Exception) {
                if (e !is CancellationException) {
                    FirebaseCrashlytics.getInstance().recordException(e)
                }
            } finally {
                _isLoadingPrograms.value = false
            }
        }
    }

    private fun buildFallbackHourlySlots(channel: LiveStream): List<CatchUpProgram> {
        val archiveDays = (channel.tvArchiveDuration.takeIf { it > 0 } ?: 3).coerceIn(1, 7)
        val nowMs = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val currentHourStart = cal.timeInMillis
        val totalHours = archiveDays * 24
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        return (1..totalHours).map { hoursAgo ->
            val slotStart = currentHourStart - (hoursAgo * 3_600_000L)
            val slotEnd = slotStart + 3_600_000L
            val label = "${timeFmt.format(Date(slotStart))} - ${timeFmt.format(Date(slotEnd))}"
            CatchUpProgram(
                id = "${channel.id}_slot_$slotStart",
                channelId = channel.id,
                title = "${channel.name} ($label)",
                description = "",
                startTimeMs = slotStart,
                endTimeMs = slotEnd,
                hasArchive = true,
                isNowPlaying = false
            )
        }
    }

    suspend fun resolveCatchUpUrls(program: CatchUpProgram): List<String> {
        return xtreamRepository.getCatchUpUrlCandidates(
            streamId = program.channelId,
            startEpochSec = program.startEpochSec,
            endEpochSec = program.endEpochSec,
            rawServerStart = program.rawServerStart
        )
    }
}

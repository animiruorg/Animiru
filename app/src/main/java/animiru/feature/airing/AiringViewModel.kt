package animiru.feature.airing

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMapIndexedNotNull
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import animiru.data.airing.AiringUpdateWorker
import animiru.domain.airing.model.AiringItem
import animiru.domain.airing.model.AniListAiringItem
import animiru.domain.airing.model.AniListTitle
import animiru.domain.airing.repository.AiringRepository
import animiru.domain.airing.service.AiringPreferences
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import eu.kanade.core.util.insertSeparatorsReversed
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeList
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.track.interactor.GetTracks
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class AiringViewModel(
    private val context: Context,
    private val airingRepository: AiringRepository,
    private val getAnime: GetAnime,
    private val getTracks: GetTracks,
    private val airingPreferences: AiringPreferences,
) : ViewModel() {

    val libraryOnly = airingPreferences.libraryOnly
    val hideAired = airingPreferences.hideAired
    val showAdult = airingPreferences.displayAdult
    val titlePref = airingPreferences.displayTitlePref
    val showType = airingPreferences.prefTypes

    val progress = context.workManager
        .getWorkInfosByTagFlow(AiringUpdateWorker.TAG)
        .map { workInfo ->
            workInfo.firstOrNull { it.state == WorkInfo.State.RUNNING }?.let { worker ->
                worker.progress.getDouble(AiringUpdateWorker.PROGRESS, 0.0)
            }
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    private val timeZone = TimeZone.currentSystemDefault()

    private val selectedDateFlow = MutableStateFlow<LocalDate?>(
        value = Clock.System.now()
            .toLocalDateTime(timeZone)
            .date,
    )

    private val selectedYearMonth = MutableStateFlow(
        value = Clock.System.now()
            .toLocalDateTime(timeZone)
            .date
            .yearMonth,
    )

    private val dialog = MutableStateFlow<Dialog?>(null)

    private val airingItemPreferenceFlow = combine(
        airingPreferences.displayTitlePref.changes(),
        airingPreferences.libraryOnly.changes(),
        airingPreferences.hideAired.changes(),
        airingPreferences.displayAdult.changes(),
        airingPreferences.prefTypes.changes(),
    ) { title, library, aired, adult, types ->
        ItemPreferences(
            titlePref = title,
            libraryOnly = library,
            hideAired = aired,
            showAdult = adult,
            showTypes = types,
        )
    }

    private val hasActiveFilters = airingItemPreferenceFlow
        .map { prefs ->
            prefs.libraryOnly || prefs.hideAired || prefs.showAdult || prefs.showTypes.size < (SHOW_TYPES.size + 1)
        }
        .distinctUntilChanged()

    private val airingItems = combine(
        airingRepository.subscribe(),
        getTracks.subscribeAll(),
    ) { airing, tracks ->
        val alMap = tracks.filter { it.trackerId == Anilist.TRACKER_ID }.associate {
            it.remoteId.toString() to it.animeId
        }
        val malMap = tracks.filter { it.trackerId == MyAnimeList.TRACKER_ID }.associate {
            it.remoteId.toString() to it.animeId
        }
        airing.map { a ->
            val libraryId = alMap.get(a.remoteId) ?: a.remoteMalId?.let { malMap.get(it) }
            val anime = libraryId?.let { getAnime.await(it) }

            anime to a
        }
    }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            emptyList(),
        )

    val state = combine(
        selectedDateFlow,
        airingItems,
        selectedYearMonth,
        dialog,
        combine(airingItemPreferenceFlow, hasActiveFilters, ::Pair),
    ) { selectedDate, items, selectedYearMonth, dialog, (prefs, hasActiveFilters) ->
        val items = items
            .mapToAiring(prefs.titlePref)
            .applyFilters(prefs)
            .toAiringUIModels()

        val events = items.toEvents()
        if (selectedDate != null && events.isNotEmpty() && (events[selectedDate] ?: 0) == 0) {
            selectedDateFlow.update { _ -> null }
        }

        State(
            selectedDate = selectedDate,
            selectedYearMonth = selectedYearMonth,
            items = items,
            events = events,
            headerIndexes = items.getHeaderIndexes(),
            dialog = dialog,
            hasActiveFilters = hasActiveFilters,
        )
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds),
            State(
                selectedDate = selectedDateFlow.value,
                selectedYearMonth = selectedYearMonth.value,
            ),
        )

    private fun List<Pair<Anime?, AniListAiringItem>>.mapToAiring(titlePref: AniListTitle): List<AiringItem> {
        return map { (anime, a) ->
            val title = when {
                anime != null -> anime.title
                titlePref == AniListTitle.English ->
                    a.remoteTitleEnglish ?: a.remoteTitleRomaji ?: a.remoteTitleNative
                        ?: ""
                titlePref == AniListTitle.Romaji ->
                    a.remoteTitleRomaji ?: a.remoteTitleEnglish ?: a.remoteTitleNative
                        ?: ""
                titlePref == AniListTitle.Native ->
                    a.remoteTitleNative ?: a.remoteTitleRomaji ?: a.remoteTitleEnglish
                        ?: ""
                else -> ""
            }

            AiringItem(
                anime = anime,
                remoteId = a.remoteId,
                remoteTitle = title,
                remoteCover = a.remoteCover,
                remoteAiringAt = a.remoteAiringAt,
                remoteAiringEp = a.remoteAiringEp,
                remoteEpisodes = a.remoteEpisodes,
                remoteType = a.remoteType,
                remoteRating = a.remoteRating,
                isAdult = a.remoteIsAdult,
            )
        }
    }

    private fun List<AiringItem>.applyFilters(prefs: ItemPreferences): List<AiringItem> {
        val now = Clock.System.now() // TODO: Make this update?
        return asSequence()
            .filter { if (prefs.libraryOnly) it.anime != null else true }
            .filter { if (prefs.showAdult) true else !it.isAdult }
            .filter { if (prefs.hideAired) it.remoteAiringAt > now else true }
            .filter {
                when {
                    it.remoteType !in SHOW_TYPES -> "Other" in prefs.showTypes
                    else -> it.remoteType in prefs.showTypes
                }
            }
            .toList()
    }

    private fun List<AiringItem>.toAiringUIModels(): List<AiringUIModel> {
        var airingCount = 0
        val timeZone = TimeZone.currentSystemDefault()
        return fastMap { AiringUIModel.Item(it) }
            .insertSeparatorsReversed { before, after ->
                if (after != null) airingCount++

                val beforeDate = before?.airing
                    ?.remoteAiringAt
                    ?.toLocalDateTime(timeZone)
                    ?.date
                val afterDate = after?.airing
                    ?.remoteAiringAt
                    ?.toLocalDateTime(timeZone)
                    ?.date

                if (beforeDate != afterDate && afterDate != null) {
                    AiringUIModel.Header(afterDate, airingCount).also { airingCount = 0 }
                } else {
                    null
                }
            }
    }

    private fun List<AiringUIModel>.toEvents(): Map<LocalDate, Int> {
        return filterIsInstance<AiringUIModel.Header>()
            .associate { it.date to it.airingCount }
    }

    private fun List<AiringUIModel>.getHeaderIndexes(): Map<LocalDate, Int> {
        return fastMapIndexedNotNull { index, airingUIModel ->
            if (airingUIModel is AiringUIModel.Header) {
                airingUIModel.date to index
            } else {
                null
            }
        }
            .toMap()
    }

    fun selectYearMonth(yearMonth: YearMonth) {
        selectedYearMonth.update { _ -> yearMonth }
    }

    fun selectDate(date: LocalDate) {
        selectedDateFlow.update { if (it == date) null else date }
    }

    fun setTitle(value: AniListTitle) {
        airingPreferences.displayTitlePref.set(value)
    }

    fun setLibrary(value: Boolean) {
        airingPreferences.libraryOnly.set(value)
    }

    fun setAired(value: Boolean) {
        airingPreferences.hideAired.set(value)
    }

    fun setAdult(value: Boolean) {
        airingPreferences.displayAdult.set(value)
    }

    fun setType(value: String) {
        airingPreferences.prefTypes.getAndSet {
            if (value in it) it.minus(value) else it.plus(value)
        }
    }

    fun setDialog(value: Dialog?) {
        dialog.update { _ -> value }
    }

    @Immutable
    private data class ItemPreferences(
        val titlePref: AniListTitle,
        val libraryOnly: Boolean,
        val hideAired: Boolean,
        val showAdult: Boolean,
        val showTypes: Set<String>,
    )

    @Immutable
    data class State(
        val selectedDate: LocalDate?,
        val selectedYearMonth: YearMonth,
        val items: List<AiringUIModel> = listOf(),
        val events: Map<LocalDate, Int> = mapOf(),
        val headerIndexes: Map<LocalDate, Int> = mapOf(),
        val dialog: Dialog? = null,
        val hasActiveFilters: Boolean = false,
    )

    sealed interface Dialog {
        data object FilterSheet : Dialog
    }

    companion object {
        val SHOW_TYPES = setOf("TV", "TV Short", "Movie", "Special", "OVA", "ONA")
    }
}

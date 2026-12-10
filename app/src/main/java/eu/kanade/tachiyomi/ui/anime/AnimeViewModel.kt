package eu.kanade.tachiyomi.ui.anime

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastFilter
import androidx.compose.ui.util.fastMap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import animiru.core.cache.ThumbnailCache
import animiru.domain.player.service.GesturePreferences
import animiru.domain.player.service.PlayerPreferences
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerUtils
import aniyomi.domain.anime.interactor.GetRelatedAnime
import aniyomi.domain.anime.model.AnimeRelationGroup
import aniyomi.domain.anime.model.SeasonAnime
import aniyomi.domain.anime.model.SeasonDisplayMode
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.core.util.addOrRemove
import eu.kanade.core.util.insertSeparators
import eu.kanade.domain.anime.interactor.GetExcludedScanlators
import eu.kanade.domain.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.anime.interactor.SetExcludedScanlators
import eu.kanade.domain.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.domain.anime.interactor.UpdateCustomInfo
import eu.kanade.domain.anime.model.downloadedFilter
import eu.kanade.domain.anime.model.episodesFiltered
import eu.kanade.domain.anime.model.seasonDownloadedFilter
import eu.kanade.domain.anime.model.seasonsFiltered
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.episode.interactor.GetAvailableScanlators
import eu.kanade.domain.episode.interactor.SetSeenStatus
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.interactor.AddTracks
import eu.kanade.domain.track.interactor.RefreshResult
import eu.kanade.domain.track.interactor.RefreshTracks
import eu.kanade.domain.track.interactor.TrackEpisode
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.anime.DownloadAction
import eu.kanade.presentation.anime.components.EpisodeDownloadAction
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.UnmeteredSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.download.model.Download
import eu.kanade.tachiyomi.data.track.EnhancedTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.getNameForAnimeInfo
import eu.kanade.tachiyomi.ui.anime.track.TrackItem
import eu.kanade.tachiyomi.util.AniChartApi
import eu.kanade.tachiyomi.util.episode.getNextUnseen
import eu.kanade.tachiyomi.util.removeCovers
import eu.kanade.tachiyomi.util.removeThumbnail
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.trimOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import mihon.domain.episode.interactor.FilterEpisodesForDownload
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.mapAsCheckboxState
import tachiyomi.core.common.util.lang.SubscriberGate
import tachiyomi.core.common.util.lang.pausedWhileUnsubscribed
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.model.AnimeCustomUpdate
import tachiyomi.domain.anime.model.AnimeWithEpisodeCount
import tachiyomi.domain.anime.model.NoSeasonsException
import tachiyomi.domain.anime.model.applyFilter
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.category.interactor.SetAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.episode.interactor.UpdateEpisode
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.episode.model.EpisodeUpdate
import tachiyomi.domain.episode.model.NoEpisodesException
import tachiyomi.domain.episode.service.calculateEpisodeGap
import tachiyomi.domain.episode.service.getEpisodeSort
import tachiyomi.domain.episode.service.missingEntriesCount
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.season.service.getSeasonSortComparator
import tachiyomi.domain.season.service.seasonSortAlphabetically
import tachiyomi.domain.source.model.StubSource
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.isLocal
import java.util.Calendar
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.floor
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@AssistedInject
class AnimeViewModel(
    @Assisted private val animeId: Long,
    @Assisted private val isFromSource: Boolean,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val context: Context,
    private val basePreferences: BasePreferences,
    private val sourcePreferences: SourcePreferences,
    private val libraryPreferences: LibraryPreferences,
    private val trackPreferences: TrackPreferences,
    // AY -->
    downloadPreferences: DownloadPreferences,
    private val torrentPreferences: TorrentPreferences,
    internal val playerPreferences: PlayerPreferences,
    internal val gesturePreferences: GesturePreferences,
    internal val setAnimeViewerFlags: SetAnimeViewerFlags,
    private val uiPreferences: UiPreferences,
    // <-- AY
    private val trackerManager: TrackerManager,
    private val trackEpisode: TrackEpisode,
    private val downloadManager: DownloadManager,
    private val downloadCache: DownloadCache,
    // AY -->
    private val getAnimeAndEpisodesAndSeasons: GetAnimeWithEpisodesAndSeasons,
    // <-- AY
    private val getDuplicateLibraryAnime: GetDuplicateLibraryAnime,
    private val getAvailableScanlators: GetAvailableScanlators,
    private val getExcludedScanlators: GetExcludedScanlators,
    private val setExcludedScanlators: SetExcludedScanlators,
    private val setAnimeEpisodeFlags: SetAnimeEpisodeFlags,
    private val setAnimeDefaultEpisodeFlags: SetAnimeDefaultEpisodeFlags,
    // AY -->
    private val setAnimeSeasonFlags: SetAnimeSeasonFlags,
    private val setAnimeDefaultSeasonFlags: SetAnimeDefaultSeasonFlags,
    private val getRelatedAnime: GetRelatedAnime,
    private val syncRelatedAnimeWithSource: SyncRelatedAnimeWithSource,
    // <-- AY
    private val setSeenStatus: SetSeenStatus,
    private val updateEpisode: UpdateEpisode,
    private val updateAnime: UpdateAnime,
    private val getCategories: GetCategories,
    private val getTracks: GetTracks,
    private val addTracks: AddTracks,
    private val setAnimeCategories: SetAnimeCategories,
    // AY -->
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId,
    private val torrentServerUtils: TorrentServerUtils,
    // <-- AY
    private val filterEpisodesForDownload: FilterEpisodesForDownload,
    private val updateAnimeFromRemote: UpdateAnimeFromRemote,
    private val sourceManager: SourceManager,
    private val refreshTracks: RefreshTracks,
    private val coverCache: CoverCache,
    // AM -->
    private val thumbnailCache: ThumbnailCache,
    private val updateCustomInfo: UpdateCustomInfo,
    // <-- AM
    // AM (FILE_SIZE) -->
    storagePreferences: StoragePreferences,
    // <-- AM (FILE_SIZE)
) : ViewModel() {

    private val subscriberGate = SubscriberGate()

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(animeId: Long, isFromSource: Boolean): AnimeViewModel
    }

    val snackbarHostState: SnackbarHostState = SnackbarHostState()

    private val successState: State.Success?
        get() = state.value as? State.Success

    val anime: Anime?
        get() = successState?.anime

    val source: AnimeSource?
        get() = successState?.source

    private val isFavorited: Boolean
        get() = anime?.favorite ?: false

    private val allEpisodes: List<EpisodeList.Item>?
        get() = successState?.episodes

    private val filteredEpisodes: List<EpisodeList.Item>?
        get() = successState?.processedEpisodes

    val episodeSwipeStartAction = libraryPreferences.swipeToEndAction.get()
    val episodeSwipeEndAction = libraryPreferences.swipeToStartAction.get()
    var autoTrackState = trackPreferences.autoUpdateTrackOnMarkSeen.get()

    val isUpdateIntervalEnabled =
        LibraryPreferences.ANIME_OUTSIDE_RELEASE_PERIOD in libraryPreferences.autoUpdateAnimeRestrictions.get()

    private val selectedPositions: Array<Int> = arrayOf(-1, -1) // first and last selected index in list
    private val selectedEpisodeIds = MutableStateFlow(emptySet<Long>())

    // AY -->
    val showNextEpisodeAirTime = trackPreferences.showNextEpisodeAiringTime.get()
    val alwaysUseExternalPlayer = playerPreferences.alwaysUseExternalPlayer.get()
    val useExternalDownloader = downloadPreferences.useExternalDownloader.get()
    val relationDisplayMode = uiPreferences.relationDisplayMode.get()

    val relatedAnimeDisplayMode = sourcePreferences.sourceDisplayMode.get()

    internal var isFromChangeCategory: Boolean = false

    internal val autoOpenTrack: Boolean
        get() = successState?.hasLoggedInTrackers == true && trackPreferences.trackOnAddingToLibrary.get()
    // <-- AY

    // AM (FILE_SIZE) -->
    val showFileSize = storagePreferences.showEpisodeFileSize.get()
    // <-- AM (FILE_SIZE)

    private val dialog = MutableStateFlow<Dialog?>(null)

    private val isRefreshingData = MutableStateFlow(false)

    // AM -->
    private val isSyncingTrackers = MutableStateFlow(false)
    // <-- AM

    private val downloadStates = MutableStateFlow(emptyMap<Long, Download.State>())

    // Progress ticks often, so only the download indicators that read it recompose instead of every tick rebuilding
    // the episode list
    private val downloadProgress = mutableStateMapOf<Long, Int>()

    // A finished episode leaves the queue, and its last status change can be lost with it, so its state is left to
    // the queried item once it's no longer queued
    private val queuedDownloadStates = combine(downloadStates, downloadManager.queueState) { states, queue ->
        val queuedEpisodeIds = queue.mapTo(HashSet()) { it.episode.id }
        states.filterKeys { it in queuedEpisodeIds }
    }

    private val hideMissingEpisodes = libraryPreferences.hideMissingEpisodes.get()

    private var hasPromptedToAddBefore = false

    private val defaultFlagsJob = viewModelScope.launch {
        val anime = getAnimeAndEpisodesAndSeasons.awaitAnime(animeId)
        if (!anime.favorite) {
            // AM -->
            when (anime.fetchType) {
                FetchType.Seasons -> setAnimeDefaultSeasonFlags.await(anime)
                FetchType.Episodes -> setAnimeDefaultEpisodeFlags.await(anime)
            }
            // <-- AM
        }
    }

    private val _navigationEvent: Channel<NavigationEvent> = Channel()
    val navigationEvent: Flow<NavigationEvent> = _navigationEvent.receiveAsFlow()

    private val animeAndEpisodesAndSeasons = combine(
        flow {
            // So an entry outside the library isn't shown with its old episode settings first
            defaultFlagsJob.join()
            emitAll(getAnimeAndEpisodesAndSeasons.subscribe(animeId, applyScanlatorFilter = true))
        }
            .distinctUntilChanged(),
        downloadCache.changes.pausedWhileUnsubscribed(),
        downloadManager.queueState.pausedWhileUnsubscribed(),
    ) { (anime, episodes, seasons), _, _ ->
        val source = sourceManager.getOrStub(anime.source)
        AnimeAndEpisodesAndSeasons(
            anime = anime,
            source = source,
            sourceName = source.getNameForAnimeInfo(sourcePreferences),
            episodes = episodes.toEpisodeListItems(anime),
            seasons = seasons.toAnimeSeasonItems(),
        )
    }

    private val scanlators = combine(
        getAvailableScanlators.subscribe(animeId).distinctUntilChanged(),
        getExcludedScanlators.subscribe(animeId).distinctUntilChanged(),
        ::Pair,
    )

    private val trackers = flow {
        emit(sourceManager.getOrStub(getAnimeAndEpisodesAndSeasons.awaitAnime(animeId).source))
    }
        .flatMapLatest { source ->
            combine(
                getTracks.subscribe(animeId).catch { logcat(LogPriority.ERROR, it) },
                trackerManager.loggedInTrackersFlow(),
            ) { animeTracks, loggedInTrackers ->
                // Show only if the service supports this animes's source
                val supportedTrackers = loggedInTrackers.filter { (it as? EnhancedTracker)?.accept(source) ?: true }
                val supportedTrackerIds = supportedTrackers.map { it.id }.toHashSet()
                val supportedTrackerTracks = animeTracks.filter { it.trackerId in supportedTrackerIds }

                // AM -->
                val trackItems = loggedInTrackers
                    .map { service -> TrackItem(animeTracks.find { it.trackerId == service.id }, service) }
                // <-- AM
                Triple(
                    supportedTrackerTracks.size,
                    supportedTrackers.isNotEmpty(),
                    trackItems,
                )
            }
        }
        .distinctUntilChanged()
        .onStart { emit(Triple(0, false, emptyList())) }

    // AM -->
    private val nextAiringEpisode = MutableStateFlow<Pair<Int, Long>?>(null)

    private val isLoadingRelatedAnime = MutableStateFlow(false)

    private val relations = getRelatedAnime.subscribe(animeId)
        .distinctUntilChanged()
        .onStart { emit(emptyList()) }
    // <-- AM

    val state: StateFlow<State> = eu.kanade.core.util.combine(
        animeAndEpisodesAndSeasons,
        scanlators,
        trackers,
        combine(
            selectedEpisodeIds,
            queuedDownloadStates.pausedWhileUnsubscribed(),
            basePreferences.downloadedOnly.changes(),
            ::Triple,
        ),
        combine(dialog, isRefreshingData, isSyncingTrackers, ::Triple),
        // AM -->
        combine(nextAiringEpisode, isLoadingRelatedAnime, relations, ::Triple),
        // <-- AM
    ) {
            animeAndEpisodesAndSeasons,
            (availableScanlators, excludedScanlators),
            (trackingCount, hasLoggedInTrackers, trackItems),
            (selectedIds, downloads, downloadedOnly),
            (dialog, isRefreshingData, isSyncingTrackers),
            (nextAiringEpisode, isLoadingRelatedAnime, relations),
        ->
        State.Success(
            anime = animeAndEpisodesAndSeasons.anime,
            source = animeAndEpisodesAndSeasons.source,
            sourceName = animeAndEpisodesAndSeasons.sourceName,
            isFromSource = isFromSource,
            episodes = animeAndEpisodesAndSeasons.episodes.map { item ->
                val downloadState = downloads[item.id]
                val selected = item.id in selectedIds
                if (downloadState == null && !selected) return@map item
                item.copy(
                    downloadState = downloadState ?: item.downloadState,
                    selected = selected,
                )
            },
            // AM -->
            seasons = animeAndEpisodesAndSeasons.seasons,
            // <-- AM
            availableScanlators = availableScanlators,
            excludedScanlators = excludedScanlators,
            trackingCount = trackingCount,
            hasLoggedInTrackers = hasLoggedInTrackers,
            // AM -->
            relatedAnime = relations,
            isLoadingRelatedAnime = isLoadingRelatedAnime,
            isSyncingTrackers = isSyncingTrackers,
            // <-- AM
            isRefreshingData = isRefreshingData,
            dialog = dialog,
            hideMissingEpisodes = hideMissingEpisodes,
            downloadedOnly = downloadedOnly,
            // AM -->
            trackItems = trackItems,
            nextAiringEpisode = nextAiringEpisode
                ?: Pair(
                    animeAndEpisodesAndSeasons.anime.nextEpisodeToAir,
                    animeAndEpisodesAndSeasons.anime.nextEpisodeAiringAt,
                ),
            // <-- AM
        )
    }
        // Composition would otherwise build these on first read, on the main thread, for every new state
        .onEach {
            val _ = it.processedEpisodes
            val _ = it.processedSeasons
            val _ = it.episodeListItems
            val _ = it.isAnySelected
            val _ = it.selectedEpisodes
            val _ = it.hasUnseenItems
            val _ = it.hasSeenItems
            val _ = it.missingItemCount
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope + subscriberGate, subscriberGate.whileSubscribed(5.seconds), State.Loading)

    init {
        // AM -->
        observeTrackers()
        // <-- AM

        viewModelScope.launch(Dispatchers.Default) {
            downloadManager.statusFlow()
                .filter { it.anime.id == animeId }
                .catch { logcat(LogPriority.ERROR, it) }
                .collect(::updateDownloadState)
        }
        viewModelScope.launch(Dispatchers.Default) {
            downloadManager.progressFlow()
                .filter { it.anime.id == animeId }
                .catch { logcat(LogPriority.ERROR, it) }
                .collect { downloadProgress[it.episode.id] = it.progress }
        }

        viewModelScope.launch {
            // The state loads the entry and its items anyway, so they aren't queried separately
            val loadedState = state.filterIsInstance<State.Success>().first()
            val anime = loadedState.anime
            val needRefreshInfo = !anime.initialized
            // AY -->
            val needRefreshEpisode = loadedState.episodes.isEmpty() && anime.fetchType == FetchType.Episodes
            val needRefreshSeason = loadedState.seasons.isEmpty() && anime.fetchType == FetchType.Seasons
            // <-- AY

            // AY -->
            syncRelatedAnime()
            // <-- AY

            // Fetch info-episodes-seasons when needed
            isRefreshingData.value = true
            // AM -->
            viewModelScope.launch(Dispatchers.IO) { syncTrackers() }
            // <-- AM
            if (needRefreshInfo || needRefreshEpisode || needRefreshSeason) {
                fetchAllFromSource(
                    anime = anime,
                    manualFetch = false,
                    updateDetails = needRefreshInfo,
                    updateEpisodes = needRefreshEpisode,
                    updateSeasons = needRefreshSeason,
                )
            }
            isRefreshingData.value = false
        }
    }

    fun fetchAllFromSource(manualFetch: Boolean = true) {
        viewModelScope.launch {
            isRefreshingData.value = true
            // AM -->
            viewModelScope.launch(Dispatchers.IO) { syncTrackers() }
            // <-- AM
            fetchAllFromSource(
                anime = getAnimeAndEpisodesAndSeasons.awaitAnime(animeId),
                manualFetch = manualFetch,
                updateDetails = true,
                updateEpisodes = true,
                updateSeasons = true,
            )
            isRefreshingData.value = false
            // AY -->
            successState?.let { updateAiringTime(it.anime, it.trackItems, manualFetch) }
            // <-- AY
        }
    }

    // AM -->
    private suspend fun syncTrackers() {
        if (!trackPreferences.syncEnhancedTrackers.get()) return
        val state = successState ?: return
        if (state.source is StubSource) return

        isSyncingTrackers.value = true

        when (state.anime.fetchType) {
            FetchType.Seasons -> {
                if (trackPreferences.smartTrackerSync.get()) {
                    seasons@ for (s in state.seasons) {
                        refreshTrackers(animeId = s.seasonAnime.id, enhancedOnly = true, skipCompleted = true)
                            .filterIsInstance<RefreshResult.Success>()
                            .forEach {
                                if (it.track.lastEpisodeSeen.toLong() != it.track.totalEpisodes) {
                                    break@seasons
                                }
                            }
                    }
                } else {
                    state.seasons.chunked(5).forEach { s ->
                        supervisorScope {
                            s.map { season ->
                                async { refreshTrackers(animeId = season.seasonAnime.id, enhancedOnly = true) }
                            }.awaitAll()
                        }
                    }
                }
            }
            FetchType.Episodes -> {
                val _ = refreshTrackers(enhancedOnly = true)
            }
        }

        isSyncingTrackers.value = false
    }
    // <-- AM

    private suspend fun fetchAllFromSource(
        anime: Anime,
        manualFetch: Boolean,
        updateDetails: Boolean,
        updateEpisodes: Boolean,
        updateSeasons: Boolean,
    ) {
        val source = sourceManager.getOrStub(anime.source)

        // AY -->
        if (updateDetails) {
            syncRelatedAnime(forceRefresh = true)
        }
        // <-- AY

        try {
            when (anime.fetchType) {
                FetchType.Episodes -> {
                    val update = updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = source,
                        anime = anime,
                        updateDetails = updateDetails,
                        updateEpisodes = updateEpisodes,
                        manualFetch = manualFetch,
                    )
                        .getOrThrow()

                    if (manualFetch) {
                        downloadNewEpisodes(update.newEpisodes)
                    }
                }
                FetchType.Seasons -> {
                    val update = updateAnimeFromRemote.awaitSeasonsUpdate(
                        source = source,
                        anime = anime,
                        updateDetails = updateDetails,
                        updateSeasons = updateSeasons,
                        manualFetch = manualFetch,
                    )
                        .getOrThrow()

                    if (libraryPreferences.updateSeasonOnRefresh.get()) {
                        viewModelScope.async {
                            fetchEpisodesFromSeasons(update.newSeasons, manualFetch)
                        }.await()
                    }
                }
            }
        } catch (_: CancellationException) {
            // ignore
        } catch (e: Exception) {
            val message = when (e) {
                is NoEpisodesException -> {
                    context.stringResource(AYMR.strings.no_episodes_error)
                }
                is NoSeasonsException -> {
                    context.stringResource(AYMR.strings.no_seasons_error)
                }
                else -> {
                    logcat(LogPriority.ERROR, e)
                    with(context) { e.formattedMessage }
                }
            }
            viewModelScope.launch {
                snackbarHostState.showSnackbar(message = message)
            }
        }
    }

    // Anime info - start

    // AM (CUSTOM_INFORMATION) -->
    fun updateAnimeInfo(
        title: String?,
        author: String?,
        artist: String?,
        description: String?,
        tags: List<String>?,
        status: Long?,
    ) {
        val state = successState ?: return
        var anime = state.anime
        if (state.anime.isLocal()) {
            val newTitle = if (title.isNullOrBlank()) anime.url else title.trim()
            val newAuthor = author?.trimOrNull()
            val newArtist = artist?.trimOrNull()
            val newDesc = description?.trimOrNull()
            viewModelScope.launch {
                updateCustomInfo.await(
                    AnimeCustomUpdate(
                        id = anime.id,
                        customArtist = newArtist,
                        customAuthor = newAuthor,
                        customDescription = newDesc,
                        customGenre = tags,
                        customTitle = newTitle,
                        customStatus = status ?: 0L,
                    ),
                )
            }
        } else {
            val genre = if (!tags.isNullOrEmpty() && tags != state.anime.ogGenre) {
                tags
            } else {
                null
            }
            viewModelScope.launch {
                updateCustomInfo.await(
                    AnimeCustomUpdate(
                        id = state.anime.id,
                        customArtist = artist?.trimOrNull(),
                        customAuthor = author?.trimOrNull(),
                        customDescription = description?.trimOrNull(),
                        customGenre = genre,
                        customTitle = title?.trimOrNull(),
                        customStatus = status.takeUnless { it == state.anime.ogStatus },
                    ),
                )
                anime = anime.copy(lastUpdate = anime.lastUpdate?.plus(1.milliseconds))
            }
        }
    }
    // <-- AM (CUSTOM_INFORMATION)

    fun toggleFavorite() {
        toggleFavorite(
            onRemoved = {
                viewModelScope.launch {
                    if (!hasDownloads()) return@launch
                    val result = snackbarHostState.showSnackbar(
                        message = context.stringResource(AYMR.strings.delete_downloads_for_anime),
                        actionLabel = context.stringResource(MR.strings.action_delete),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        deleteDownloads()
                    }
                }
            },
        )
    }

    /**
     * Update favorite status of anime, (removes / adds) anime (to / from) library.
     */
    fun toggleFavorite(
        onRemoved: () -> Unit,
        checkDuplicate: Boolean = true,
    ) {
        val state = successState ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val anime = state.anime

            if (isFavorited) {
                // Remove from library
                if (updateAnime.awaitUpdateFavorite(anime.id, false)) {
                    anime.removeCovers(coverCache)

                    // AM -->
                    if (anime.fetchType == FetchType.Episodes) {
                        val episodes = state.episodes.map { it.episode }
                        episodes.forEach {
                            if (it.removeThumbnail(thumbnailCache, anime.isLocal()) != it) {
                                updateEpisode.awaitUpdateThumbnailLastModified(it.id)
                            }
                        }
                    }
                    // <-- AM

                    onRemoved()
                }
            } else {
                // Add to library
                // First, check if duplicate exists if callback is provided
                if (checkDuplicate) {
                    val duplicates = getDuplicateLibraryAnime(anime)

                    if (duplicates.isNotEmpty()) {
                        dialog.value = Dialog.DuplicateAnime(anime, duplicates)
                        return@launch
                    }
                }

                // Now check if user previously set categories, when available
                val categories = getCategories()
                val defaultCategoryId = libraryPreferences.defaultCategory.get().toLong()
                val defaultCategory = categories.find { it.id == defaultCategoryId }
                when {
                    // Default category set
                    defaultCategory != null -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launch
                        moveAnimeToCategory(defaultCategory)
                    }

                    // Automatic 'Default' or no categories
                    defaultCategoryId == 0L || categories.isEmpty() -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launch
                        moveAnimeToCategory(null)
                    }

                    // Choose a category
                    else -> {
                        // AY -->
                        isFromChangeCategory = true
                        // <-- AY
                        showChangeCategoryDialog()
                    }
                }

                // Finally match with enhanced tracking when available
                appScope.launch { addTracks.bindEnhancedTrackers(anime, state.source) }
                // AY -->
                if (!isFromChangeCategory && autoOpenTrack && anime.fetchType == FetchType.Episodes) {
                    _navigationEvent.send(
                        NavigationEvent.OpenTrackDialog(state.anime.id, state.anime.title, state.source.id),
                    )
                }
                // <-- AY
            }
        }
    }

    fun showRemoveFromLibraryDialog() {
        if (successState?.anime?.favorite == true) dialog.value = Dialog.RemoveFromLibrary
    }

    fun showChangeCategoryDialog() {
        val anime = successState?.anime ?: return
        viewModelScope.launch {
            val categories = getCategories()
            val selection = getAnimeCategoryIds(anime)
            dialog.value = Dialog.ChangeCategory(
                anime = anime,
                initialSelection = categories.mapAsCheckboxState { it.id in selection },
            )
        }
    }

    fun showSetFetchIntervalDialog() {
        val anime = successState?.anime ?: return
        dialog.value = Dialog.SetFetchInterval(anime)
    }

    fun setFetchInterval(anime: Anime, interval: Int) {
        viewModelScope.launch {
            updateAnime.awaitUpdateFetchInterval(
                // Custom intervals are negative
                anime.copy(fetchInterval = -interval),
            )
        }
    }

    /**
     * Returns true if the anime has any downloads.
     */
    private fun hasDownloads(): Boolean {
        val anime = successState?.anime ?: return false
        return downloadManager.getDownloadCount(anime) > 0
    }

    /**
     * Deletes all the downloads for the anime.
     */
    private fun deleteDownloads() {
        val state = successState ?: return
        appScope.launch { downloadManager.deleteAnime(state.anime, state.source) }
    }

    /**
     * Get user categories.
     *
     * @return List of categories, not including the default category
     */
    suspend fun getCategories(): List<Category> {
        return getCategories.await().filterNot { it.isSystemCategory }
    }

    /**
     * Gets the category id's the anime is in, if the anime is not in a category, returns the default id.
     *
     * @param anime the anime to get categories from.
     * @return Array of category ids the anime is in, if none returns default id
     */
    private suspend fun getAnimeCategoryIds(anime: Anime): List<Long> {
        return getCategories.await(anime.id)
            .map { it.id }
    }

    fun moveAnimeToCategoriesAndAddToLibrary(anime: Anime, categories: List<Long>) {
        moveAnimeToCategory(categories)
        if (anime.favorite) return

        viewModelScope.launch {
            updateAnime.awaitUpdateFavorite(anime.id, true)
        }
    }

    /**
     * Move the given anime to categories.
     *
     * @param categories the selected categories.
     */
    private fun moveAnimeToCategories(categories: List<Category>) {
        val categoryIds = categories.map { it.id }
        moveAnimeToCategory(categoryIds)
    }

    private fun moveAnimeToCategory(categoryIds: List<Long>) {
        viewModelScope.launch {
            setAnimeCategories.await(animeId, categoryIds)
        }
    }

    /**
     * Move the given anime to the category.
     *
     * @param category the selected category, or null for default category.
     */
    private fun moveAnimeToCategory(category: Category?) {
        moveAnimeToCategories(listOfNotNull(category))
    }

    // Anime info - end

    // Episodes list - start

    private fun updateDownloadState(download: Download) {
        val episodeId = download.episode.id
        downloadStates.update {
            // Terminal states are derived by the queried item itself, so drop the override instead
            // of letting it outlive reality, e.g. showing a since deleted chapter as downloaded.
            if (download.status == Download.State.NOT_DOWNLOADED || download.status == Download.State.DOWNLOADED) {
                it - episodeId
            } else {
                it + (episodeId to download.status)
            }
        }
        if (download.status == Download.State.DOWNLOADING) {
            downloadProgress[episodeId] = download.progress
        } else {
            downloadProgress.remove(episodeId)
        }
    }

    fun getDownloadProgress(episodeId: Long): Int {
        return downloadProgress[episodeId] ?: 0
    }

    private fun List<Episode>.toEpisodeListItems(anime: Anime): List<EpisodeList.Item> {
        val isLocal = anime.isLocal()
        val queuedDownloads = if (isLocal) emptyMap() else downloadManager.getQueuedDownloadsByEpisodeId()
        val downloadedEpisodeIds = if (isLocal) emptySet() else downloadManager.getDownloadedEpisodeIds(this, anime)
        return map { episode ->
            val activeDownload = queuedDownloads[episode.id]
            val downloaded = isLocal || episode.id in downloadedEpisodeIds
            val downloadState = when {
                activeDownload != null -> activeDownload.status
                downloaded -> Download.State.DOWNLOADED
                else -> Download.State.NOT_DOWNLOADED
            }

            EpisodeList.Item(
                episode = episode,
                downloadState = downloadState,
            )
        }
    }

    // AY -->
    private suspend fun List<SeasonAnime>.toAnimeSeasonItems(): List<AnimeSeasonItem> {
        return map { seasonAnime ->
            AnimeSeasonItem(
                seasonAnime = seasonAnime,
                downloadCount = downloadManager.getDownloadCount(seasonAnime.anime).toLong(),
                unseenCount = seasonAnime.unseenCount,
                isLocal = seasonAnime.anime.isLocal(),
                sourceLanguage = sourceManager.getOrStub(seasonAnime.anime.source).lang,
                showContinueOverlay = false,
            )
        }
    }

    fun isTorrentEnabled(): Boolean {
        return torrentPreferences.torrServerEnable.get()
    }

    /**
     * Fetch episodes from all seasons of an anime.
     */
    private suspend fun CoroutineScope.fetchEpisodesFromSeasons(seasons: List<Anime>, manualFetch: Boolean) {
        val state = successState ?: return

        val fetch: suspend (Anime) -> Unit = { s ->
            // Only fetch seasons with `Episodes` fetch type and only for non completed, unless they
            // haven't been fetched at all.
            if (s.fetchType === FetchType.Episodes && (s.lastUpdate == null || s.status.toInt() != SAnime.COMPLETED)) {
                try {
                    val _ = updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = state.source,
                        anime = s,
                        updateEpisodes = true,
                        manualFetch = manualFetch,
                    )
                } catch (e: Throwable) {
                    logcat(LogPriority.ERROR, e)
                }
            }
        }

        if (state.source is UnmeteredSource) {
            seasons.map { s ->
                async(Dispatchers.IO) {
                    fetch(s)
                }
            }.awaitAll()
        } else {
            seasons.forEach { s ->
                ensureActive()
                fetch(s)
            }
        }
    }
    // <-- AY

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    fun episodeSwipe(episodeItem: EpisodeList.Item, swipeAction: LibraryPreferences.EpisodeSwipeAction) {
        viewModelScope.launch {
            executeEpisodeSwipeAction(episodeItem, swipeAction)
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    private fun executeEpisodeSwipeAction(
        episodeItem: EpisodeList.Item,
        swipeAction: LibraryPreferences.EpisodeSwipeAction,
    ) {
        val episode = episodeItem.episode
        when (swipeAction) {
            LibraryPreferences.EpisodeSwipeAction.ToggleSeen -> {
                markEpisodesSeen(listOf(episode), !episode.seen)
            }
            LibraryPreferences.EpisodeSwipeAction.ToggleBookmark -> {
                bookmarkEpisodes(listOf(episode), !episode.bookmark)
            }
            // AY -->
            LibraryPreferences.EpisodeSwipeAction.ToggleFillermark -> {
                fillermarkEpisodes(listOf(episode), !episode.fillermark)
            }
            // <-- AY
            LibraryPreferences.EpisodeSwipeAction.Download -> {
                val downloadAction: EpisodeDownloadAction = when (episodeItem.downloadState) {
                    Download.State.ERROR,
                    Download.State.NOT_DOWNLOADED,
                    -> EpisodeDownloadAction.START_NOW
                    Download.State.QUEUE,
                    Download.State.DOWNLOADING,
                    -> EpisodeDownloadAction.CANCEL
                    Download.State.DOWNLOADED -> EpisodeDownloadAction.DELETE
                }
                runEpisodeDownloadActions(
                    items = listOf(episodeItem),
                    action = downloadAction,
                )
            }
            LibraryPreferences.EpisodeSwipeAction.Disabled -> throw IllegalStateException()
        }
    }

    // AY -->
    suspend fun getNextUnseenEpisode(anime: Anime): Episode? {
        val successState = successState ?: return null
        return getEpisodesByAnimeId.await(anime.id).getNextUnseen(anime, successState.downloadedOnly, downloadManager)
    }
    // <-- AY

    /**
     * Returns the next unseen episode or null if everything is seen.
     */
    fun getNextUnseenEpisode(): Episode? {
        val successState = successState ?: return null
        return successState.episodes.getNextUnseen(successState.anime, successState.downloadedOnly)
    }

    private fun getUnseenEpisodes(): List<Episode> {
        return filteredEpisodes
            .orEmpty()
            .filter { (episode, dlStatus) -> !episode.seen && dlStatus == Download.State.NOT_DOWNLOADED }
            .map { it.episode }
    }

    private fun getUnseenEpisodesSorted(): List<Episode> {
        val anime = successState?.anime ?: return emptyList()
        val episodesSorted = getUnseenEpisodes().sortedWith(getEpisodeSort(anime))
        return if (anime.sortDescending()) episodesSorted.reversed() else episodesSorted
    }

    private fun getBookmarkedEpisodes(): List<Episode> {
        return filteredEpisodes
            .orEmpty()
            .filter { (episode, dlStatus) -> episode.bookmark && dlStatus == Download.State.NOT_DOWNLOADED }
            .map { it.episode }
    }

    private fun startDownload(
        episodes: List<Episode>,
        startNow: Boolean,
        // AY -->
        video: Video? = null,
        // <-- AY
    ) {
        if (successState == null) return
        val startNowId = if (startNow) episodes.singleOrNull()?.id ?: return else null

        viewModelScope.launch {
            // The queueing outlives the screen, the add to library prompt doesn't
            appScope.launch {
                if (startNowId != null) {
                    downloadManager.startDownloadNow(startNowId)
                } else {
                    downloadEpisodes(episodes)
                }
            }.join()
            if (startNowId == null) toggleAllSelection(false)

            if (!isFavorited && !hasPromptedToAddBefore) {
                hasPromptedToAddBefore = true
                val result = snackbarHostState.showSnackbar(
                    message = context.stringResource(MR.strings.snack_add_to_library),
                    actionLabel = context.stringResource(MR.strings.action_add),
                    withDismissAction = true,
                )
                if (result == SnackbarResult.ActionPerformed && !isFavorited) {
                    toggleFavorite()
                }
            }
        }
    }

    fun runEpisodeDownloadActions(
        items: List<EpisodeList.Item>,
        action: EpisodeDownloadAction,
    ) {
        when (action) {
            EpisodeDownloadAction.START -> {
                startDownload(items.map { it.episode }, false)
                if (items.any { it.downloadState == Download.State.ERROR }) {
                    downloadManager.startDownloads()
                }
            }
            EpisodeDownloadAction.START_NOW -> {
                val episode = items.singleOrNull()?.episode ?: return
                startDownload(listOf(episode), true)
            }
            EpisodeDownloadAction.CANCEL -> {
                val episodeId = items.singleOrNull()?.id ?: return
                cancelDownload(episodeId)
            }
            EpisodeDownloadAction.DELETE -> {
                deleteEpisodes(items.map { it.episode })
            }
            // AY -->
            EpisodeDownloadAction.SHOW_QUALITIES -> {
                val episode = items.singleOrNull()?.episode ?: return
                showQualitiesDialog(episode)
            }
            // <-- AY
        }
    }

    fun runDownloadAction(action: DownloadAction) {
        val episodesToDownload = when (action) {
            DownloadAction.NEXT_1_EPISODE -> getUnseenEpisodesSorted().take(1)
            DownloadAction.NEXT_5_EPISODES -> getUnseenEpisodesSorted().take(5)
            DownloadAction.NEXT_10_EPISODES -> getUnseenEpisodesSorted().take(10)
            DownloadAction.NEXT_25_EPISODES -> getUnseenEpisodesSorted().take(25)
            DownloadAction.UNSEEN_EPISODES -> getUnseenEpisodes()
            DownloadAction.BOOKMARKED_EPISODES -> getBookmarkedEpisodes()
        }
        if (episodesToDownload.isNotEmpty()) {
            startDownload(episodesToDownload, false)
        }
    }

    private fun cancelDownload(episodeId: Long) {
        val activeDownload = downloadManager.getQueuedDownloadOrNull(episodeId) ?: return
        viewModelScope.launch {
            downloadManager.cancelQueuedDownloads(listOf(activeDownload))
            updateDownloadState(activeDownload.apply { status = Download.State.NOT_DOWNLOADED })
        }
    }

    fun markPreviousEpisodeSeen(pointer: Episode) {
        val anime = successState?.anime ?: return
        val episodes = filteredEpisodes.orEmpty().map { it.episode }
        val prevEpisodes = if (anime.sortDescending()) episodes.asReversed() else episodes
        val pointerPos = prevEpisodes.indexOf(pointer)
        if (pointerPos != -1) markEpisodesSeen(prevEpisodes.take(pointerPos), true)
    }

    /**
     * Mark the selected episode list as seen/unseen.
     * @param episodes the list of selected episodes.
     * @param seen whether to mark episodes as seen or unseen.
     */
    fun markEpisodesSeen(episodes: List<Episode>, seen: Boolean) {
        toggleAllSelection(false)
        if (episodes.isEmpty()) return
        viewModelScope.launch {
            // The seen state is written even if the screen closes, the tracking prompt isn't
            appScope.launch {
                val _ = setSeenStatus.await(
                    seen = seen,
                    episodes = episodes.toTypedArray(),
                )
            }.join()

            if (!seen || successState?.hasLoggedInTrackers == false || autoTrackState == AutoTrackState.NEVER) {
                return@launch
            }

            val _ = refreshTrackers()

            val tracks = getTracks.await(animeId)
            val maxEpisodeNumber = episodes.maxOf { it.episodeNumber }
            val shouldPromptTrackingUpdate = tracks.any { track -> maxEpisodeNumber > track.lastEpisodeSeen }

            if (!shouldPromptTrackingUpdate) return@launch
            if (autoTrackState == AutoTrackState.ALWAYS) {
                trackEpisode.await(context, animeId, maxEpisodeNumber)
                context.toast(
                    context.stringResource(AYMR.strings.trackers_updated_summary_anime, maxEpisodeNumber.toInt()),
                )
                return@launch
            }

            val result = snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.confirm_tracker_update_anime, maxEpisodeNumber.toInt()),
                actionLabel = context.stringResource(MR.strings.action_ok),
                duration = SnackbarDuration.Short,
                withDismissAction = true,
            )

            if (result == SnackbarResult.ActionPerformed) {
                trackEpisode.await(context, animeId, maxEpisodeNumber)
            }
        }
    }

    private suspend fun refreshTrackers(
        // AM -->
        enhancedOnly: Boolean = false,
        skipCompleted: Boolean = false,
        // <-- AM
    ): List<RefreshResult> {
        return refreshTrackers(
            animeId = animeId,
            enhancedOnly = enhancedOnly,
            skipCompleted = skipCompleted,
        )
    }

    // AM -->
    private suspend fun refreshTrackers(
        animeId: Long,
        enhancedOnly: Boolean = false,
        skipCompleted: Boolean = false,
    ): List<RefreshResult> {
        return refreshTracks.await(animeId, enhancedOnly, skipCompleted)
            .onEach {
                val (track, e) = it as? RefreshResult.Failure ?: return@onEach
                logcat(LogPriority.ERROR, e) {
                    "Failed to refresh track data animeId=$animeId for service ${track.id}"
                }
                withContext(Dispatchers.Main) {
                    context.toast(
                        context.stringResource(
                            MR.strings.track_error,
                            track.name,
                            e.message ?: "",
                        ),
                    )
                }
            }
    }
    // <-- AM

    /**
     * Downloads the given list of episodes with the manager.
     * @param episodes the list of episodes to download.
     */
    private suspend fun downloadEpisodes(
        episodes: List<Episode>,
        // AY -->
        alt: Boolean = false,
        video: Video? = null,
        // <-- AY
    ) {
        val anime = successState?.anime ?: return
        downloadManager.downloadEpisodes(anime, episodes, true, alt, video)
    }

    /**
     * Bookmarks the given list of episodes.
     * @param episodes the list of episodes to bookmark.
     */
    fun bookmarkEpisodes(episodes: List<Episode>, bookmarked: Boolean) {
        viewModelScope.launch {
            episodes
                .filterNot { it.bookmark == bookmarked }
                .map { EpisodeUpdate(it.id) { bookmark = bookmarked } }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    // AY -->

    /**
     * Fillermarks the given list of episodes.
     * @param episodes the list of episodes to fillermark.
     */
    fun fillermarkEpisodes(episodes: List<Episode>, fillermarked: Boolean) {
        viewModelScope.launch {
            episodes
                .filterNot { it.fillermark == fillermarked }
                .map { EpisodeUpdate(it.id) { fillermark = fillermarked } }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }
    // <-- AY

    /**
     * Deletes the given list of episode.
     *
     * @param episodes the list of episodes to delete.
     */
    fun deleteEpisodes(episodes: List<Episode>) {
        val state = successState ?: return
        // Outlives the screen, which the delete dialog usually closes along with
        appScope.launch {
            try {
                downloadManager.deleteEpisodes(episodes, state.anime, state.source)
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
            }
        }
    }

    private fun downloadNewEpisodes(episodes: List<Episode>) {
        appScope.launch {
            val anime = successState?.anime ?: return@launch
            val episodesToDownload = filterEpisodesForDownload.await(anime, episodes)

            if (episodesToDownload.isNotEmpty()) {
                downloadEpisodes(episodesToDownload)
            }
        }
    }

    /**
     * Sets the seen filter and requests an UI update.
     * @param state whether to display only unseen episodes or all episodes.
     */
    fun setUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_SEEN
        }
        appScope.launch {
            setAnimeEpisodeFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the download filter and requests an UI update.
     * @param state whether to display only downloaded episodes or all episodes.
     */
    fun setDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_DOWNLOADED
        }

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

    /**
     * Sets the bookmark filter and requests an UI update.
     * @param state whether to display only bookmarked episodes or all episodes.
     */
    fun setBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_BOOKMARKED
        }

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetBookmarkFilter(anime, flag)
        }
    }

    // AY -->

    /**
     * Sets the fillermark filter and requests an UI update.
     * @param state whether to display only fillermarked episodes or all episodes.
     */
    fun setFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_FILLERMARKED
        }

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetFillermarkFilter(anime, flag)
        }
    }
    // <-- AY

    /**
     * Sets the active display mode.
     * @param mode the mode to set.
     */
    fun setDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    /**
     * Sets the sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSorting(sort: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    // AY -->

    /**
     * Sets whether previews are to be shown or not.
     * @param flag to show previews.
     */
    fun showEpisodePreviews(flag: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeEpisodeFlags.awaitShowEpisodePreviews(anime, flag)
        }
    }

    /**
     * Sets whether summaries are to be shown or not.
     * @param flag to show summaries.
     */
    fun showEpisodeSummaries(flag: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeEpisodeFlags.awaitShowEpisodeSummaries(anime, flag)
        }
    }
    // <-- AY

    // AM -->
    fun setEpisodeThumbnailSize(size: Int) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeEpisodeFlags.awaitSetThumbnailSize(anime, size)
        }
    }
    // <-- AM

    fun setCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return
        viewModelScope.launch {
            appScope.launch {
                libraryPreferences.setEpisodeSettingsDefault(anime)
                if (applyToExisting) {
                    setAnimeDefaultEpisodeFlags.awaitAll()
                }
            }.join()
            snackbarHostState.showSnackbar(message = context.stringResource(AYMR.strings.episode_settings_updated))
        }
    }

    // AY -->

    /**
     * Sets the season download filter and requests an UI update.
     * @param state whether to display only downloaded seasons or all seasons.
     */
    fun setSeasonDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_DOWNLOADED
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

    /**
     * Sets the season seen filter and requests an UI update.
     * @param state whether to display only unseen seasons or all seasons.
     */
    fun setSeasonUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_SEEN
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the season started filter and requests an UI update.
     * @param state whether to display only started seasons or all seasons.
     */
    fun setSeasonStartedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_STARTED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_STARTED
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetStartedFilter(anime, flag)
        }
    }

    /**
     * Sets the season bookmarked filter and requests an UI update.
     * @param state whether to display only bookmarked seasons or all seasons.
     */
    fun setSeasonBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_BOOKMARKED
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetBookmarkedFilter(anime, flag)
        }
    }

    // AY -->

    /**
     * Sets the season fillermarked filter and requests an UI update.
     * @param state whether to display only fillermarked seasons or all seasons.
     */
    fun setSeasonFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_FILLERMARKED
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetFillermarkedFilter(anime, flag)
        }
    }
    // <-- AY

    /**
     * Sets the season completed filter and requests an UI update.
     * @param state whether to display only completed seasons or all seasons.
     */
    fun setSeasonCompletedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_COMPLETED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_COMPLETED
        }

        appScope.launch {
            setAnimeSeasonFlags.awaitSetCompletedFilter(anime, flag)
        }
    }

    /**
     * Sets the season sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSeasonSorting(sort: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    /**
     * Sets the season grid display method and requests an UI update.
     * @param mode the display mode.
     */
    fun setSeasonDisplayGridMode(mode: SeasonDisplayMode) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetGridMode(anime, mode)
        }
    }

    /**
     * Sets the season grid size and requests an UI update.
     * @param size the size.
     */
    fun setSeasonDisplayGridSize(size: Int) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetGridSize(anime, size)
        }
    }

    /**
     * Sets the season download overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonDownloadOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetDownloadedOverlay(anime, visible)
        }
    }

    /**
     * Sets the season unseen overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonUnseenOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetUnseenOverlay(anime, visible)
        }
    }

    /**
     * Sets the season local overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLocalOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetLocalOverlay(anime, visible)
        }
    }

    /**
     * Sets the season lang overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLangOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetLangOverlay(anime, visible)
        }
    }

    /**
     * Sets the season continue overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonContinueOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetContinueOverlay(anime, visible)
        }
    }

    /**
     * Sets the active season display mode.
     * @param mode the mode to set.
     */
    fun setSeasonDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        appScope.launch {
            setAnimeSeasonFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    fun setSeasonCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return

        viewModelScope.launch {
            appScope.launch {
                libraryPreferences.setSeasonSettingsDefault(anime)
                if (applyToExisting) {
                    setAnimeDefaultSeasonFlags.awaitAll()
                }
            }.join()
            snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.season_settings_updated),
            )
        }
    }
    // <-- AY

    fun resetToDefaultSettings() {
        val anime = successState?.anime ?: return
        viewModelScope.launch {
            // AM -->
            when (anime.fetchType) {
                FetchType.Seasons -> setAnimeDefaultSeasonFlags.await(anime)
                FetchType.Episodes -> setAnimeDefaultEpisodeFlags.await(anime)
            }
            // <-- AM
        }
    }

    fun toggleSelection(
        item: EpisodeList.Item,
        selected: Boolean,
        fromLongPress: Boolean = false,
    ) {
        val episodes = successState?.processedEpisodes ?: return
        val selectedIndex = episodes.indexOfFirst { it.id == item.episode.id }
        if (selectedIndex < 0) return

        // Read from the ids, as the state catches up with a selection only after it's been made
        val selectedIds = HashSet(selectedEpisodeIds.value)
        if ((item.id in selectedIds) == selected) return

        val firstSelection = episodes.none { it.id in selectedIds }
        selectedIds.addOrRemove(item.id, selected)

        if (selected && fromLongPress) {
            if (firstSelection) {
                selectedPositions[0] = selectedIndex
                selectedPositions[1] = selectedIndex
            } else {
                // Try to select the items in-between when possible
                val range: IntRange
                if (selectedIndex < selectedPositions[0]) {
                    range = selectedIndex + 1..<selectedPositions[0]
                    selectedPositions[0] = selectedIndex
                } else if (selectedIndex > selectedPositions[1]) {
                    range = (selectedPositions[1] + 1)..<selectedIndex
                    selectedPositions[1] = selectedIndex
                } else {
                    // Just select itself
                    range = IntRange.EMPTY
                }

                range.forEach { selectedIds.add(episodes[it].id) }
            }
        } else if (!fromLongPress) {
            if (!selected) {
                if (selectedIndex == selectedPositions[0]) {
                    selectedPositions[0] = episodes.indexOfFirst { it.id in selectedIds }
                } else if (selectedIndex == selectedPositions[1]) {
                    selectedPositions[1] = episodes.indexOfLast { it.id in selectedIds }
                }
            } else {
                if (selectedIndex < selectedPositions[0]) {
                    selectedPositions[0] = selectedIndex
                } else if (selectedIndex > selectedPositions[1]) {
                    selectedPositions[1] = selectedIndex
                }
            }
        }
        selectedEpisodeIds.value = selectedIds
    }

    fun toggleAllSelection(selected: Boolean) {
        selectedEpisodeIds.value = if (selected) allEpisodes.orEmpty().mapTo(HashSet()) { it.id } else emptySet()
        selectedPositions[0] = -1
        selectedPositions[1] = -1
    }

    fun invertSelection() {
        val selectedIds = selectedEpisodeIds.value
        selectedEpisodeIds.value = allEpisodes.orEmpty().filterNot { it.id in selectedIds }.mapTo(HashSet()) { it.id }
        selectedPositions[0] = -1
        selectedPositions[1] = -1
    }

    // Episodes list - end

    // AY -->
    // Related anime - start

    fun syncRelatedAnime(forceRefresh: Boolean = false) {
        val state = successState ?: return
        if (!state.source.supportsRelatedAnime) return

        viewModelScope.launch(Dispatchers.IO) {
            isLoadingRelatedAnime.value = true
            try {
                syncRelatedAnimeWithSource.await(state.anime, forceRefresh)
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e) { "Failed to fetch related anime" }
            } finally {
                isLoadingRelatedAnime.value = false
            }
        }
    }

    // Related anime - end
    // <-- AY

    // Track sheet - start

    // AM -->
    private fun observeTrackers() {
        viewModelScope.launch {
            combine(
                flow { emit(getAnimeAndEpisodesAndSeasons.awaitAnime(animeId)) },
                trackers,
            ) { anime, (_, _, trackItems) ->
                anime to trackItems
            }
                .distinctUntilChanged()
                .collectLatest { (anime, trackItems) ->
                    updateAiringTime(anime, trackItems, manualFetch = false)
                }
        }
    }

    private suspend fun updateAiringTime(
        anime: Anime,
        trackItems: List<TrackItem>,
        manualFetch: Boolean,
    ) {
        withContext(Dispatchers.IO) {
            val airingEpisodeData = AniChartApi().loadAiringTime(anime, trackItems, manualFetch)
            setAnimeViewerFlags.awaitSetNextEpisodeAiring(anime.id, airingEpisodeData)
            nextAiringEpisode.value = airingEpisodeData
        }
    }
    // <-- AM

    // Track sheet - end

    sealed interface Dialog {
        data class ChangeCategory(
            val anime: Anime,
            val initialSelection: List<CheckboxState<Category>>,
        ) : Dialog
        data class DeleteEpisodes(val episodes: List<Episode>) : Dialog
        data class DuplicateAnime(val anime: Anime, val duplicates: List<AnimeWithEpisodeCount>) : Dialog
        data class Migrate(val target: Anime, val current: Anime) : Dialog
        data class SetFetchInterval(val anime: Anime) : Dialog
        data object RemoveFromLibrary : Dialog

        // AY -->
//        data class ShowQualities(val episode: Episode, val anime: Anime, val source: AnimeSource) : Dialog
        // <-- AY

        // AM (CUSTOM_INFORMATION) -->
        data class EditAnimeInfo(val anime: Anime) : Dialog

        // <-- AM (CUSTOM_INFORMATION)
        data object ChangeAnimeSkipIntro : Dialog

        // AY -->
        data object EpisodeSettingsSheet : Dialog
        data object SeasonSettingsSheet : Dialog

        // <-- AY
        data object FullImages : Dialog
    }

    fun dismissDialog() {
        dialog.value = null
    }

    fun showDeleteEpisodeDialog(episodes: List<Episode>) {
        dialog.value = Dialog.DeleteEpisodes(episodes)
    }

    fun showSettingsDialog() {
        val anime = successState?.anime ?: return
        dialog.value = when (anime.fetchType) {
            FetchType.Episodes -> Dialog.EpisodeSettingsSheet
            FetchType.Seasons -> Dialog.SeasonSettingsSheet
        }
    }

    fun showImagesDialog() {
        dialog.value = Dialog.FullImages
    }

    fun showMigrateDialog(duplicate: Anime) {
        val anime = successState?.anime ?: return
        dialog.value = Dialog.Migrate(target = anime, current = duplicate)
    }

    fun setExcludedScanlators(excludedScanlators: Set<String>) {
        viewModelScope.launch {
            setExcludedScanlators.await(animeId, excludedScanlators)
        }
    }

    // AY -->
    fun showAnimeSkipIntroDialog() {
        dialog.value = Dialog.ChangeAnimeSkipIntro
    }

    private fun showQualitiesDialog(episode: Episode) {
        val successState = successState ?: return
        viewModelScope.launch {
            _navigationEvent.send(
                NavigationEvent.OpenQualitiesSheet(episode, successState.anime.id, successState.source.id),
            )
        }
    }
    // <-- AY

    // AM (CUSTOM_INFORMATION) -->
    fun showEditAnimeInfoDialog() {
        val anime = successState?.anime ?: return
        dialog.value = Dialog.EditAnimeInfo(anime)
    }
    // <-- AM (CUSTOM_INFORMATION)

    private data class AnimeAndEpisodesAndSeasons(
        val anime: Anime,
        val source: AnimeSource,
        val sourceName: String,
        val episodes: List<EpisodeList.Item>,
        // AM -->
        val seasons: List<AnimeSeasonItem>,
        // <-- AM
    )

    // AM -->
    sealed interface NavigationEvent {
        data class OpenQualitiesSheet(val episode: Episode, val animeId: Long, val sourceId: Long) : NavigationEvent
        data class OpenTrackDialog(val animeId: Long, val animeTitle: String, val sourceId: Long) : NavigationEvent
    }
    // <-- AM

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data class Success(
            val anime: Anime,
            val source: AnimeSource,
            val sourceName: String,
            val isFromSource: Boolean,
            val episodes: List<EpisodeList.Item>,
            // AY -->
            val seasons: List<AnimeSeasonItem>,
            // <-- AY
            val availableScanlators: Set<String>,
            val excludedScanlators: Set<String>,
            val trackingCount: Int = 0,
            val hasLoggedInTrackers: Boolean = false,
            // AY -->
            val relatedAnime: List<AnimeRelationGroup> = emptyList(),
            val isLoadingRelatedAnime: Boolean = false,
            // <-- AY
            // AM -->
            val isSyncingTrackers: Boolean = false,
            // <-- AM
            val isRefreshingData: Boolean = false,
            val dialog: Dialog? = null,
            val hideMissingEpisodes: Boolean = false,
            val downloadedOnly: Boolean = false,
            // AY -->
            val trackItems: List<TrackItem> = emptyList(),
            val nextAiringEpisode: Pair<Int, Long> = Pair(
                anime.nextEpisodeToAir,
                anime.nextEpisodeAiringAt,
            ),
            // <-- AY
        ) : State {
            // AY -->
            val processedSeasons by lazy {
                seasons.applySeasonFilters(anime).toList()
            }
            // <-- AY

            val processedEpisodes by lazy {
                episodes.applyFilters(anime).toList()
            }

            val isAnySelected by lazy {
                episodes.fastAny { it.selected }
            }

            val selectedEpisodes by lazy {
                processedEpisodes.fastFilter { it.selected }
            }

            val hasUnseenItems by lazy {
                // AM -->
                when (anime.fetchType) {
                    FetchType.Seasons -> processedSeasons.fastAny { !it.seasonAnime.seen }
                    FetchType.Episodes -> processedEpisodes.fastAny { !it.episode.seen }
                }
                // <-- AM
            }

            val hasSeenItems by lazy {
                // AM -->
                when (anime.fetchType) {
                    FetchType.Seasons -> processedSeasons.fastAny { it.seasonAnime.seen }
                    FetchType.Episodes -> processedEpisodes.fastAny { it.episode.seen }
                }
                // <-- AM
            }

            val missingItemCount by lazy {
                if (hideMissingEpisodes) return@lazy 0
                // AM -->
                when (anime.fetchType) {
                    FetchType.Seasons -> {
                        processedSeasons.fastMap { it.seasonAnime.anime.seasonNumber }.missingEntriesCount()
                    }
                    FetchType.Episodes -> {
                        processedEpisodes.fastMap { it.episode.episodeNumber }.missingEntriesCount()
                    }
                }
                // <-- AM
            }

            val episodeListItems by lazy {
                if (hideMissingEpisodes) {
                    return@lazy processedEpisodes
                }

                processedEpisodes.insertSeparators { before, after ->
                    val (lowerEpisode, higherEpisode) = if (anime.sortDescending()) {
                        after to before
                    } else {
                        before to after
                    }
                    if (higherEpisode == null) return@insertSeparators null

                    if (lowerEpisode == null) {
                        floor(higherEpisode.episode.episodeNumber)
                            .toInt()
                            .minus(1)
                            .coerceAtLeast(0)
                    } else {
                        calculateEpisodeGap(higherEpisode.episode, lowerEpisode.episode)
                    }
                        .takeIf { it > 0 }
                        ?.let { missingCount ->
                            EpisodeList.MissingCount(
                                id = "${lowerEpisode?.id}-${higherEpisode.id}",
                                count = missingCount,
                            )
                        }
                }
            }

            // AY -->
            val trackingAvailable: Boolean
                get() = trackItems.isNotEmpty()

            val airingEpisodeNumber: Double
                get() = nextAiringEpisode.first.toDouble()

            val airingTime: Long
                get() = nextAiringEpisode.second.times(1000L).minus(
                    Calendar.getInstance().timeInMillis,
                )
            val showPreviews: Boolean
                get() = anime.showPreviews()

            val showSummaries: Boolean
                get() = anime.showSummaries()
            // <-- AY

            val scanlatorFilterActive: Boolean
                get() = excludedScanlators.intersect(availableScanlators).isNotEmpty()

            val filterActive: Boolean
                // AY -->
                get() = scanlatorFilterActive || when (anime.fetchType) {
                    FetchType.Episodes -> anime.episodesFiltered(downloadedOnly)
                    FetchType.Seasons -> anime.seasonsFiltered(downloadedOnly)
                }
            // <-- AY

            /**
             * Applies the view filters to the list of episodes obtained from the database.
             * @return an observable of the list of episodes filtered and sorted.
             */
            private fun List<EpisodeList.Item>.applyFilters(anime: Anime): Sequence<EpisodeList.Item> {
                val isLocalAnime = anime.isLocal()
                val unseenFilter = anime.unseenFilter
                val downloadedFilter = anime.downloadedFilter(downloadedOnly)
                val bookmarkedFilter = anime.bookmarkedFilter
                // AY -->
                val fillermarkedFilter = anime.fillermarkedFilter
                // <-- AY
                val episodeSort = getEpisodeSort(anime)
                return asSequence()
                    .filter { (episode) -> applyFilter(unseenFilter) { !episode.seen } }
                    .filter { (episode) -> applyFilter(bookmarkedFilter) { episode.bookmark } }
                    // AY -->
                    .filter { (episode) -> applyFilter(fillermarkedFilter) { episode.fillermark } }
                    // <-- AY
                    .filter { applyFilter(downloadedFilter) { it.isDownloaded || isLocalAnime } }
                    .sortedWith { (episode1), (episode2) -> episodeSort(episode1, episode2) }
            }

            // AY -->
            private fun List<AnimeSeasonItem>.applySeasonFilters(anime: Anime): Sequence<AnimeSeasonItem> {
                val unseenFilter = anime.seasonUnseenFilter
                val downloadedFilter = anime.seasonDownloadedFilter(downloadedOnly)
                val startedFilter = anime.seasonStartedFilter
                val completedFilter = anime.seasonCompletedFilter
                val bookmarkedFilter = anime.seasonBookmarkedFilter
                val fillermarkedFilter = anime.seasonFillermarkedFilter

                val comparator = getSeasonSortComparator(anime)
                    .let { if (anime.seasonSortDescending()) it.reversed() else it }
                    .thenComparator(seasonSortAlphabetically)

                return asSequence()
                    .filter { (season) -> applyFilter(unseenFilter) { !season.seen } }
                    .filter { (season) -> applyFilter(startedFilter) { season.hasStarted } }
                    .filter { (season) ->
                        applyFilter(completedFilter) { season.anime.status.toInt() == SAnime.COMPLETED }
                    }
                    .filter { (season) -> applyFilter(bookmarkedFilter) { season.hasBookmarks } }
                    .filter { (season) -> applyFilter(fillermarkedFilter) { season.hasFillermarks } }
                    .filter { applyFilter(downloadedFilter) { it.downloadCount > 0 || it.seasonAnime.anime.isLocal() } }
                    .sortedWith(compareBy(comparator) { it.seasonAnime })
                    .map {
                        val itemAnime = it.seasonAnime.anime
                        AnimeSeasonItem(
                            seasonAnime = it.seasonAnime,
                            downloadCount = if (anime.seasonDownloadedOverlay) it.downloadCount else -1L,
                            unseenCount = if (anime.seasonUnseenOverlay) it.unseenCount else -1L,
                            isLocal = anime.seasonLocalOverlay && it.isLocal,
                            sourceLanguage = if (anime.seasonLangOverlay) it.sourceLanguage else "",
                            showContinueOverlay =
                            anime.seasonContinueOverlay &&
                                it.unseenCount > 0 &&
                                itemAnime.fetchType == FetchType.Episodes,
                        )
                    }
            }
            // <-- AY
        }
    }
}

@Immutable
sealed class EpisodeList {
    @Immutable
    data class MissingCount(
        val id: String,
        val count: Int,
    ) : EpisodeList()

    @Immutable
    data class Item(
        val episode: Episode,
        val downloadState: Download.State,
        // AM (FILE_SIZE) -->
        var fileSize: Long? = null,
        // <-- AM (FILE_SIZE)
        val selected: Boolean = false,
    ) : EpisodeList() {
        val id = episode.id
        val isDownloaded = downloadState == Download.State.DOWNLOADED
    }
}

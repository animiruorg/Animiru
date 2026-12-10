package eu.kanade.tachiyomi.ui.anime

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEventBus
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.domain.anime.model.toSAnime
import eu.kanade.presentation.anime.AnimeScreen
import eu.kanade.presentation.anime.DuplicateAnimeDialog
import eu.kanade.presentation.anime.EditCoverAction
import eu.kanade.presentation.anime.EpisodeSettingsDialog
import eu.kanade.presentation.anime.SeasonSettingsDialog
import eu.kanade.presentation.anime.components.AnimeImagesDialog
import eu.kanade.presentation.anime.components.DeleteEpisodesDialog
import eu.kanade.presentation.anime.components.ScanlatorFilterDialog
import eu.kanade.presentation.anime.components.SetIntervalDialog
import eu.kanade.presentation.browse.components.RemoveAnimeDialog
import eu.kanade.presentation.category.components.ChangeCategoryDialog
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.presentation.more.settings.screen.openSettings
import eu.kanade.presentation.more.settings.screen.player.PlayerSettingsGesturesScreen.SkipIntroLengthDialog
import eu.kanade.presentation.util.LEGACY_STORAGE_PERMISSION
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.presentation.util.hasLegacyStoragePermission
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.source.isLocalOrStub
import eu.kanade.tachiyomi.source.isSourceForTorrents
import eu.kanade.tachiyomi.ui.browse.source.browse.BrowseSearchEvent
import eu.kanade.tachiyomi.ui.home.TabEvent
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.launchOrToast
import eu.kanade.tachiyomi.util.system.startActivityOrToast
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.appGraph
import mihon.core.navigation.AnimeNotesRoute
import mihon.core.navigation.AnimeRelationRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.BrowseSourceRoute
import mihon.core.navigation.CategoryRoute
import mihon.core.navigation.EpisodeOptionsDialogRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.HomeRoute
import mihon.core.navigation.LocalAssistUrl
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateSeasonSelectRoute
import mihon.core.navigation.MigrationConfigRoute
import mihon.core.navigation.Navigator
import mihon.core.navigation.SourcePreferencesRoute
import mihon.core.navigation.TrackInfoDialogRoute
import mihon.core.navigation.WebViewRoute
import mihon.feature.migration.dialog.MigrateAnimeDialog
import mihon.presentation.core.util.isTabletUi
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun AnimeScreen(
    animeId: Long,
    fromSource: Boolean,
) {
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current
    val setAssistUrl = LocalAssistUrl.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isTabletUi = isTabletUi()
    val scope = rememberCoroutineScope()
    val viewModel = assistedMetroViewModel<AnimeViewModel, AnimeViewModel.Factory> {
        create(animeId = animeId, isFromSource = fromSource)
    }
    // AM -->
    val extensionManager = remember { context.appGraph.extensionManager }
    // <-- AM

    val state by viewModel.state.collectAsStateWithLifecycle()

    if (state is AnimeViewModel.State.Loading) {
        LoadingScreen()
        return
    }

    val successState = state as AnimeViewModel.State.Success
    val isHttpSource = remember { successState.source is AnimeHttpSource }
    // AY -->
    val isConfigurableSource = remember { successState.source is ConfigurableAnimeSource }
    // <-- AY

    LaunchedEffect(successState.anime, viewModel.source) {
        if (isHttpSource) {
            try {
                withContext(Dispatchers.IO) {
                    setAssistUrl(getAnimeUrl(viewModel.anime, viewModel.source))
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to get anime URL" }
            }
        }
    }

    // AM -->
    fun openTrackDialog() {
        navigator.push(
            TrackInfoDialogRoute(
                animeId = successState.anime.id,
                animeTitle = successState.anime.title,
                isSeason = successState.anime.fetchType == FetchType.Seasons,
                sourceId = successState.source.id,
            ),
        )
    }

    LaunchedEffect(Unit) {
        viewModel.navigationEvent.collectLatest {
            when (it) {
                is AnimeViewModel.NavigationEvent.OpenQualitiesSheet -> {
                    val episodeTitle = if (successState.anime.displayMode == Anime.EPISODE_DISPLAY_NUMBER) {
                        context.stringResource(
                            AYMR.strings.display_mode_episode,
                            formatEpisodeNumber(it.episode.episodeNumber),
                        )
                    } else {
                        it.episode.name
                    }

                    navigator.push(
                        EpisodeOptionsDialogRoute(
                            useExternalDownloader = viewModel.useExternalDownloader,
                            episodeTitle = episodeTitle,
                            episodeId = it.episode.id,
                            animeId = it.animeId,
                            sourceId = it.sourceId,
                        ),
                    )
                }
                is AnimeViewModel.NavigationEvent.OpenTrackDialog -> {
                    openTrackDialog()
                }
            }
        }
    }
    // <-- AM

    AnimeScreen(
        state = successState,
        snackbarHostState = viewModel.snackbarHostState,
        nextUpdate = successState.anime.expectedNextUpdate,
        isTabletUi = isTabletUi(),
        episodeSwipeStartAction = viewModel.episodeSwipeStartAction,
        episodeSwipeEndAction = viewModel.episodeSwipeEndAction,
        // AY -->
        showNextEpisodeAirTime = viewModel.showNextEpisodeAirTime,
        alwaysUseExternalPlayer = viewModel.alwaysUseExternalPlayer,
        // <-- AY
        navigateUp = navigator::pop,
        // AM -->
        longNavigateUp = {
            val parentId = successState.anime.parentId
            if (parentId != null) {
                navigator.replace(AnimeRoute(parentId))
            } else {
                navigator.pop()
            }
        },
        // <-- AM
        // AM (FILE_SIZE) -->
        showFileSize = viewModel.showFileSize,
        // <-- AM (FILE_SIZE)
        onEpisodeClicked = { episode, /* AY --> */ alt /* <-- AY */ ->
            // AY -->
            scope.launch(Dispatchers.IO) {
                val extPlayer = viewModel.alwaysUseExternalPlayer != alt
                if (extPlayer && viewModel.isTorrentEnabled() &&
                    successState.source.isSourceForTorrents(extensionManager)
                ) {
                    TorrentServerService.start(context)
                }
                openEpisode(context, episode, extPlayer)
            }
            // <-- AY
        },
        onDownloadEpisode = viewModel::runEpisodeDownloadActions.takeIf {
            // AY -->
            !successState.source.isLocalOrStub() && successState.anime.fetchType == FetchType.Episodes
            // <-- AY
        },
        downloadProgressProvider = viewModel::getDownloadProgress,
        onAddToLibraryClicked = {
            if (successState.anime.favorite) {
                viewModel.showRemoveFromLibraryDialog()
            } else {
                viewModel.toggleFavorite()
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        },
        onWebViewClicked = {
            openAnimeInWebView(
                navigator,
                viewModel.anime,
                viewModel.source,
            )
        }.takeIf { isHttpSource },
        onWebViewLongClicked = {
            copyAnimeUrl(
                context,
                viewModel.anime,
                viewModel.source,
            )
        }.takeIf { isHttpSource },
        onTrackingClicked = {
            if (!successState.hasLoggedInTrackers) {
                navigator.openSettings(SettingsTrackingScreen, isTabletUi)
            } else {
                openTrackDialog()
            }
        },
        onTagSearch = { scope.launch { performGenreSearch(navigator, resultEventBus, it, viewModel.source!!) } },
        onFilterButtonClicked = viewModel::showSettingsDialog,
        onRefresh = viewModel::fetchAllFromSource,
        onContinueWatching = {
            // AY -->
            scope.launch(Dispatchers.IO) {
                val extPlayer = viewModel.alwaysUseExternalPlayer
                continueWatching(context, viewModel.getNextUnseenEpisode(), extPlayer)
            }
            // <-- AY
        },
        onSearch = { query, global -> scope.launch { performSearch(navigator, resultEventBus, query, global) } },
        onCoverClicked = viewModel::showImagesDialog,
        onShareClicked = { shareAnime(context, viewModel.anime, viewModel.source) }.takeIf { isHttpSource },
        onDownloadActionClicked = viewModel::runDownloadAction.takeIf {
            // AY -->
            !successState.source.isLocalOrStub() && successState.anime.fetchType == FetchType.Episodes
            // <-- AY
        },
        onEditCategoryClicked = viewModel::showChangeCategoryDialog.takeIf { successState.anime.favorite },
        onEditFetchIntervalClicked = viewModel::showSetFetchIntervalDialog.takeIf {
            successState.anime.favorite
        },
        onMigrateClicked = {
            navigator.push(MigrationConfigRoute(successState.anime.id))
        }.takeIf { successState.anime.favorite },
        // AY -->
        onSettingsClicked = {
            navigator.push(SourcePreferencesRoute(successState.source.id))
        }.takeIf { isConfigurableSource },
        onSkipIntroClicked = viewModel::showAnimeSkipIntroDialog.takeIf {
            // AY -->
            successState.anime.favorite && successState.anime.fetchType == FetchType.Episodes
            // <-- AY
        },
        onMoreRelatedClicked = {
            navigator.push(AnimeRelationRoute(successState.anime.id))
        },
        // <-- AY
        // AM (CUSTOM_INFORMATION) -->
        onEditInfoClicked = viewModel::showEditAnimeInfoDialog,
        // <-- AM (CUSTOM_INFORMATION)
        onMultiBookmarkClicked = viewModel::bookmarkEpisodes,
        // AY -->
        onMultiFillermarkClicked = viewModel::fillermarkEpisodes,
        // <-- AY
        onEditNotesClicked = { navigator.push(AnimeNotesRoute(animeId = successState.anime.id)) },
        onMultiMarkAsSeenClicked = viewModel::markEpisodesSeen,
        onMarkPreviousAsSeenClicked = viewModel::markPreviousEpisodeSeen,
        onMultiDeleteClicked = viewModel::showDeleteEpisodeDialog,
        onEpisodeSwipe = viewModel::episodeSwipe,
        onEpisodeSelected = viewModel::toggleSelection,
        onAllEpisodeSelected = viewModel::toggleAllSelection,
        onInvertSelection = viewModel::invertSelection,
        // AY -->
        onSeasonClicked = {
            navigator.push(AnimeRoute(it.id))
        },
        onContinueWatchingClicked = {
            scope.launch(Dispatchers.IO) {
                val episode = viewModel.getNextUnseenEpisode(it.anime)
                episode?.let { ep ->
                    openEpisode(context, ep, viewModel.alwaysUseExternalPlayer)
                }
            }
        },
        onRelatedAnimeClicked = { relatedAnime ->
            navigator.push(AnimeRoute(relatedAnime.id, fromSource = !relatedAnime.favorite))
        },
        onRelatedAnimeLongClicked = { relatedAnime ->
            navigator.push(GlobalSearchRoute(relatedAnime.title))
        },
        relatedAnimeDisplayMode = viewModel.relatedAnimeDisplayMode,
        relationDisplayMode = viewModel.relationDisplayMode,
        // <-- AY
    )

    var showScanlatorsDialog by remember { mutableStateOf(false) }

    val onDismissRequest = {
        viewModel.dismissDialog()
        // AY -->
        if (viewModel.autoOpenTrack && viewModel.isFromChangeCategory &&
            successState.anime.fetchType == FetchType.Episodes
        ) {
            viewModel.isFromChangeCategory = false
            openTrackDialog()
        }
        // <-- AY
    }
    when (val dialog = successState.dialog) {
        null -> {}
        AnimeViewModel.Dialog.RemoveFromLibrary -> {
            RemoveAnimeDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = {
                    if (successState.anime.favorite) viewModel.toggleFavorite()
                },
                animeToRemove = successState.anime,
            )
        }
        is AnimeViewModel.Dialog.ChangeCategory -> {
            ChangeCategoryDialog(
                initialSelection = dialog.initialSelection,
                onDismissRequest = onDismissRequest,
                onEditCategories = { navigator.push(CategoryRoute) },
                onConfirm = { include, _ ->
                    viewModel.moveAnimeToCategoriesAndAddToLibrary(dialog.anime, include)
                },
            )
        }
        is AnimeViewModel.Dialog.DeleteEpisodes -> {
            DeleteEpisodesDialog(
                onDismissRequest = onDismissRequest,
                onConfirm = {
                    viewModel.toggleAllSelection(false)
                    viewModel.deleteEpisodes(dialog.episodes)
                },
            )
        }

        is AnimeViewModel.Dialog.DuplicateAnime -> {
            DuplicateAnimeDialog(
                duplicates = dialog.duplicates,
                onDismissRequest = onDismissRequest,
                onConfirm = { viewModel.toggleFavorite(onRemoved = {}, checkDuplicate = false) },
                onOpenAnime = { navigator.push(AnimeRoute(it.id)) },
                onMigrate = { viewModel.showMigrateDialog(it) },
            )
        }

        is AnimeViewModel.Dialog.Migrate -> {
            MigrateAnimeDialog(
                current = dialog.current,
                target = dialog.target,
                // Initiated from the context of [dialog.target] so we show [dialog.current].
                onClickTitle = { navigator.push(AnimeRoute(dialog.current.id)) },
                // AY -->
                onClickSeasons = { navigator.push(MigrateSeasonSelectRoute(dialog.current.id, dialog.target.id)) },
                // <-- AY
                onDismissRequest = onDismissRequest,
            )
        }
        AnimeViewModel.Dialog.EpisodeSettingsSheet -> EpisodeSettingsDialog(
            onDismissRequest = onDismissRequest,
            anime = successState.anime,
            downloadedOnly = successState.downloadedOnly,
            onDownloadFilterChanged = viewModel::setDownloadedFilter,
            onUnseenFilterChanged = viewModel::setUnseenFilter,
            onBookmarkedFilterChanged = viewModel::setBookmarkedFilter,
            // AY -->
            onFillermarkedFilterChanged = viewModel::setFillermarkedFilter,
            // <-- AY
            onSortModeChanged = viewModel::setSorting,
            onDisplayModeChanged = viewModel::setDisplayMode,
            // AY -->
            onShowPreviewsEnabled = viewModel::showEpisodePreviews,
            onShowSummariesEnabled = viewModel::showEpisodeSummaries,
            // <-- AY
            // AM -->
            onSetThumbnailSize = viewModel::setEpisodeThumbnailSize,
            // <-- AM
            onSetAsDefault = viewModel::setCurrentSettingsAsDefault,
            onResetToDefault = viewModel::resetToDefaultSettings,
            scanlatorFilterActive = successState.scanlatorFilterActive,
            onScanlatorFilterClicked = { showScanlatorsDialog = true },
        )
        // AY -->
        AnimeViewModel.Dialog.SeasonSettingsSheet -> SeasonSettingsDialog(
            onDismissRequest = onDismissRequest,
            anime = successState.anime,
            onDownloadFilterChanged = viewModel::setSeasonDownloadedFilter,
            onUnseenFilterChanged = viewModel::setSeasonUnseenFilter,
            onStartedFilterChanged = viewModel::setSeasonStartedFilter,
            onCompletedFilterChanged = viewModel::setSeasonCompletedFilter,
            onBookmarkedFilterChanged = viewModel::setSeasonBookmarkedFilter,
            onFillermarkedFilterChanged = viewModel::setSeasonFillermarkedFilter,
            onSortModeChanged = viewModel::setSeasonSorting,
            onDisplayGridModeChanged = viewModel::setSeasonDisplayGridMode,
            onDisplayGridSizeChanged = viewModel::setSeasonDisplayGridSize,
            onOverlayDownloadedChanged = viewModel::setSeasonDownloadOverlay,
            onOverlayUnseenChanged = viewModel::setSeasonUnseenOverlay,
            onOverlayLocalChanged = viewModel::setSeasonLocalOverlay,
            onOverlayLangChanged = viewModel::setSeasonLangOverlay,
            onOverlayContinueChanged = viewModel::setSeasonContinueOverlay,
            onDisplayModeChanged = viewModel::setSeasonDisplayMode,
            onSetAsDefault = viewModel::setSeasonCurrentSettingsAsDefault,
            onResetToDefault = viewModel::resetToDefaultSettings,
        )
        // <-- AY
        AnimeViewModel.Dialog.FullImages -> {
            val vm = assistedMetroViewModel<AnimeImageViewModel, AnimeImageViewModel.Factory> {
                create(animeId = animeId)
            }
            val anime by vm.state.collectAsStateWithLifecycle()
            if (anime != null) {
                val getContent = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
                    if (it == null) return@rememberLauncherForActivityResult
                    vm.editImage(context, it)
                }
                val requestStoragePermission =
                    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                        if (granted) {
                            vm.saveImage(context)
                        } else {
                            context.toast(MR.strings.missing_storage_permission)
                        }
                    }
                AnimeImagesDialog(
                    anime = anime!!,
                    snackbarHostState = vm.snackbarHostState,
                    // AY -->
                    pagerState = vm.pagerState,
                    // <-- AY
                    isCustomCover = remember(anime) { vm.hasCustomCover() },
                    // AY -->
                    isCustomBackground = remember(anime) { vm.hasCustomBackground() },
                    // <-- AY
                    onShareClick = { vm.shareImage(context) },
                    onSaveClick = {
                        if (context.hasLegacyStoragePermission()) {
                            vm.saveImage(context)
                        } else {
                            requestStoragePermission.launch(LEGACY_STORAGE_PERMISSION)
                        }
                    },
                    onEditClick = {
                        when (it) {
                            EditCoverAction.EDIT -> getContent.launchOrToast(context, "image/*")
                            EditCoverAction.DELETE -> vm.deleteCustomImage(context)
                            EditCoverAction.ADD_TO_LIBRARY -> vm.addToLibraryWarning(context)
                        }
                    },
                    onDismissRequest = onDismissRequest,
                )
            } else {
                LoadingScreen(Modifier.systemBarsPadding())
            }
        }
        is AnimeViewModel.Dialog.SetFetchInterval -> {
            SetIntervalDialog(
                interval = dialog.anime.fetchInterval,
                nextUpdate = dialog.anime.expectedNextUpdate,
                onDismissRequest = onDismissRequest,
                onValueChanged = { interval: Int -> viewModel.setFetchInterval(dialog.anime, interval) }
                    .takeIf { viewModel.isUpdateIntervalEnabled },
            )
        }
        // AY -->
        AnimeViewModel.Dialog.ChangeAnimeSkipIntro -> {
            fun updateSkipIntroLength(newLength: Long) {
                scope.launch {
                    viewModel.setAnimeViewerFlags.awaitSetSkipIntroLength(animeId, newLength)
                }
            }
            SkipIntroLengthDialog(
                initialSkipIntroLength = if (!successState.anime.skipIntroDisable &&
                    successState.anime.skipIntroLength == 0
                ) {
                    viewModel.gesturePreferences.defaultIntroLength.get()
                } else {
                    successState.anime.skipIntroLength
                },
                onDismissRequest = onDismissRequest,
                onValueChanged = {
                    updateSkipIntroLength(it.toLong())
                    onDismissRequest()
                },
            )
        }
        // <-- AY
        // AM (CUSTOM_INFORMATION) -->
        is AnimeViewModel.Dialog.EditAnimeInfo -> {
            EditAnimeDialog(
                anime = successState.anime,
                onDismissRequest = viewModel::dismissDialog,
                onPositiveClick = viewModel::updateAnimeInfo,
            )
        }
        // <-- AM (CUSTOM_INFORMATION)
    }

    if (showScanlatorsDialog) {
        ScanlatorFilterDialog(
            availableScanlators = successState.availableScanlators,
            excludedScanlators = successState.excludedScanlators,
            onDismissRequest = { showScanlatorsDialog = false },
            onConfirm = viewModel::setExcludedScanlators,
        )
    }
}

private suspend fun continueWatching(context: Context, unseenEpisode: Episode?, useExternalPlayer: Boolean) {
    if (unseenEpisode != null) openEpisode(context, unseenEpisode, useExternalPlayer)
}

private suspend fun openEpisode(context: Context, episode: Episode, useExternalPlayer: Boolean) {
    // AY -->
    withContext(Dispatchers.IO) {
        MainActivity.startPlayerActivity(
            context,
            episode.animeId,
            episode.id,
            useExternalPlayer,
        )
    }
    // <-- AY
}

private fun getAnimeUrl(anime_: Anime?, source_: AnimeSource?): String? {
    val anime = anime_ ?: return null
    val source = source_ as? AnimeHttpSource ?: return null

    return try {
        source.getAnimeUrl(anime.toSAnime())
    } catch (e: Exception) {
        null
    }
}

private fun openAnimeInWebView(navigator: Navigator, anime_: Anime?, source_: AnimeSource?) {
    getAnimeUrl(anime_, source_)?.let { url ->
        navigator.push(
            WebViewRoute(
                url = url,
                initialTitle = anime_?.title,
                sourceId = source_?.id,
            ),
        )
    }
}

private fun shareAnime(context: Context, anime_: Anime?, source_: AnimeSource?) {
    getAnimeUrl(anime_, source_)?.let { url ->
        context.startActivityOrToast(url.toUri().toShareIntent(context, type = "text/plain"))
    }
}

/**
 * Perform a search using the provided query.
 *
 * @param query the search query to the parent controller
 */
private suspend fun performSearch(
    navigator: Navigator,
    resultEventBus: ResultEventBus,
    query: String,
    global: Boolean,
) {
    if (global) {
        navigator.push(GlobalSearchRoute(query))
        return
    }

    when (navigator.previous) {
        is HomeRoute -> {
            navigator.pop()
            resultEventBus.sendResult<TabEvent>(TabEvent.Library(query = query))
        }
        is BrowseSourceRoute -> {
            navigator.pop()
            resultEventBus.sendResult(BrowseSearchEvent(query))
        }
    }
}

/**
 * Performs a genre search using the provided genre name.
 *
 * @param genreName the search genre to the parent controller
 */
private suspend fun performGenreSearch(
    navigator: Navigator,
    resultEventBus: ResultEventBus,
    genreName: String,
    source: AnimeSource,
) {
    if (navigator.previous is BrowseSourceRoute && source is AnimeHttpSource) {
        navigator.pop()
        resultEventBus.sendResult(BrowseSearchEvent(genreName, genre = true))
    } else {
        performSearch(navigator, resultEventBus, genreName, global = false)
    }
}

/**
 * Copy Anime URL to Clipboard
 */
private fun copyAnimeUrl(context: Context, anime_: Anime?, source_: AnimeSource?) {
    val anime = anime_ ?: return
    val source = source_ as? AnimeHttpSource ?: return
    val url = source.getAnimeUrl(anime.toSAnime())
    context.copyToClipboard(url, url)
}

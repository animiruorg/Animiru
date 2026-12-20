package eu.kanade.tachiyomi.ui.updates

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.ResultEffect
import animiru.domain.player.service.PlayerPreferences
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.updates.UpdateScreen
import eu.kanade.presentation.updates.UpdatesDeleteConfirmationDialog
import eu.kanade.presentation.updates.UpdatesFilterDialog
import eu.kanade.tachiyomi.data.connection.discord.DiscordRPCService
import eu.kanade.tachiyomi.data.connection.discord.DiscordScreen
import eu.kanade.tachiyomi.ui.home.ShowBottomNavEvent
import eu.kanade.tachiyomi.ui.home.TopLevelRoute
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.updates.UpdatesViewModel.Event
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import mihon.core.navigation.AiringRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.DownloadQueueRoute
import mihon.core.navigation.EpisodeOptionsDialogRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR

@Composable
fun UpdatesTab() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val resultBus = LocalResultEventBus.current
    val viewModel = metroViewModel<UpdatesViewModel>()
    val settingsViewModel = metroViewModel<UpdatesSettingsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    // AM -->
    val scope = rememberCoroutineScope()
    // <-- AM

    UpdateScreen(
        state = state,
        snackbarHostState = viewModel.snackbarHostState,
        lastUpdated = viewModel.lastUpdated,
        onClickCover = { item -> navigator.push(AnimeRoute(item.update.animeId)) },
        onSelectAll = viewModel::toggleAllSelection,
        onInvertSelection = viewModel::invertSelection,
        onUpdateLibrary = viewModel::updateLibrary,
        onDownloadEpisode = viewModel::downloadEpisodes,
        onMultiBookmarkClicked = viewModel::bookmarkUpdates,
        // AM -->
        onMultiFillermarkClicked = viewModel::fillermarkUpdates,
        // <-- AM
        onMultiMarkAsSeenClicked = viewModel::markUpdatesSeen,
        onMultiDeleteClicked = viewModel::showConfirmDeleteEpisodes,
        onUpdateSelected = viewModel::toggleSelection,
        onOpenEpisode = { updateItem: UpdatesItem, altPlayer: Boolean ->
            scope.launch(Dispatchers.IO) {
                openEpisode(context, updateItem, altPlayer)
            }
        },
        // AM -->
        onCalendarClicked = { navigator.push(AiringRoute) },
        // <-- AM
        onFilterClicked = viewModel::showFilterDialog,
        hasActiveFilters = state.hasActiveFilters,
    )

    val onDismissDialog = { viewModel.setDialog(null) }
    when (val dialog = state.dialog) {
        is UpdatesViewModel.Dialog.DeleteConfirmation -> {
            UpdatesDeleteConfirmationDialog(
                onDismissRequest = onDismissDialog,
                onConfirm = { viewModel.deleteEpisodes(dialog.toDelete) },
            )
        }
        is UpdatesViewModel.Dialog.FilterSheet -> {
            UpdatesFilterDialog(
                onDismissRequest = onDismissDialog,
                viewModel = settingsViewModel,
            )
        }
        null -> {}
    }

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                Event.InternalError -> viewModel.snackbarHostState.showSnackbar(
                    context.stringResource(MR.strings.internal_error),
                )
                is Event.LibraryUpdateTriggered -> {
                    val msg = if (event.started) {
                        MR.strings.updating_library
                    } else {
                        MR.strings.update_already_running
                    }
                    viewModel.snackbarHostState.showSnackbar(context.stringResource(msg))
                }
                // AM -->
                is Event.OpenEpisodeOptionsSheet -> {
                    navigator.push(
                        EpisodeOptionsDialogRoute(
                            useExternalDownloader = viewModel.useExternalDownloader,
                            episodeTitle = event.episodeTitle,
                            episodeId = event.episodeId,
                            animeId = event.animeId,
                            sourceId = event.sourceId,
                        ),
                    )
                }
                // <-- AM
            }
        }
    }

    LaunchedEffect(state.selectionMode) {
        resultBus.sendResult(
            result = ShowBottomNavEvent(!state.selectionMode),
        )
    }

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) {
            (context as? MainActivity)?.ready = true
        }
    }

    ResultEffect<Unit>(resultKey = TopLevelRoute.Updates.reselectEventKey) {
        navigator.push(DownloadQueueRoute)
    }

    // AM -->
    ResultEffect<Unit>(resultKey = TopLevelRoute.Updates.reselectHoldEventKey) {
        viewModel.getFirstUnseen()?.let {
            openEpisode(context, it)
        }
    }

    LaunchedEffect(Unit) {
        with(DiscordRPCService) {
            discordScope.launch(Dispatchers.IO) { setScreen(context.applicationContext, DiscordScreen.UPDATES) }
        }
    }
    // <-- AM

    DisposableEffect(Unit) {
        viewModel.resetNewUpdatesCount()

        onDispose {
            viewModel.resetNewUpdatesCount()
        }
    }
}

private suspend fun openEpisode(context: Context, updateItem: UpdatesItem, altPlayer: Boolean = false) {
    val playerPreferences: PlayerPreferences = context.appGraph.playerPreferences
    val update = updateItem.update
    val extPlayer = playerPreferences.alwaysUseExternalPlayer.get() != altPlayer
    MainActivity.startPlayerActivity(context, update.animeId, update.episodeId, extPlayer, update.sourceId)
}

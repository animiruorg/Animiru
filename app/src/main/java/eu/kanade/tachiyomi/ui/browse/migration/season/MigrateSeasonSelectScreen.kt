// AY -->
package eu.kanade.tachiyomi.ui.browse.migration.season

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.browse.BrowseSourceContent
import eu.kanade.presentation.components.AppBar
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateSeasonSelectRoute
import mihon.core.navigation.MigrationListRoute
import mihon.core.navigation.WebViewRoute
import mihon.feature.migration.dialog.MigrateAnimeDialog
import mihon.feature.migration.dialog.SelectAnimeDialog
import mihon.feature.migration.list.MatchOverrideEvent
import mihon.presentation.core.util.collectAsLazyPagingItems
import tachiyomi.core.common.Constants
import tachiyomi.domain.anime.model.Anime
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.source.local.LocalSource

@Composable
fun MigrateSeasonSelectScreen(
    oldAnimeId: Long,
    animeId: Long,
    isFromList: Boolean,
) {
    val uriHandler = LocalUriHandler.current
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current

    val viewModel = assistedMetroViewModel<MigrateSeasonSelectViewModel, MigrateSeasonSelectViewModel.Factory> {
        create(animeId = animeId, oldAnimeId = oldAnimeId)
    }
    val state by viewModel.state.collectAsState()

    val source = state.source
    val anime = state.anime
    val oldAnime = state.oldAnime
    if (source == null || anime == null || oldAnime == null) {
        LoadingScreen()
        return
    }

    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = anime.title,
                navigateUp = navigator::pop,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        val openDialog: (Anime) -> Unit = {
            val dialog = if (isFromList) {
                MigrateSeasonSelectViewModel.Dialog.Select(anime = it)
            } else {
                MigrateSeasonSelectViewModel.Dialog.Migrate(newAnime = it, oldAnime = oldAnime)
            }
            viewModel.setDialog(dialog)
        }
        BrowseSourceContent(
            source = source,
            animeList = viewModel.seasonPagerFlowFlow.collectAsLazyPagingItems(),
            columns = viewModel.getColumnsPreference(LocalConfiguration.current.orientation),
            displayMode = viewModel.displayMode,
            snackbarHostState = snackbarHostState,
            contentPadding = paddingValues,
            onWebViewClick = {
                val httpSource = source as? AnimeHttpSource ?: return@BrowseSourceContent
                navigator.push(
                    WebViewRoute(
                        url = httpSource.getHomeUrl(),
                        initialTitle = httpSource.name,
                        sourceId = httpSource.id,
                    ),
                )
            },
            onHelpClick = { uriHandler.openUri(Constants.URL_HELP) },
            onLocalSourceHelpClick = { uriHandler.openUri(LocalSource.HELP_URL) },
            onAnimeClick = openDialog,
            onAnimeLongClick = { navigator.push(AnimeRoute(it.id, true)) },
        )
    }

    val onDismissRequest = { viewModel.setDialog(null) }
    when (val dialog = state.dialog) {
        is MigrateSeasonSelectViewModel.Dialog.Migrate -> {
            MigrateAnimeDialog(
                current = dialog.oldAnime,
                target = dialog.newAnime,
                onDismissRequest = onDismissRequest,
                onClickTitle = { navigator.push(AnimeRoute(dialog.newAnime.id)) },
                onClickSeasons = { navigator.push(MigrateSeasonSelectRoute(oldAnime.id, dialog.newAnime.id)) },
                onComplete = {
                    val animeScreen = navigator.routes
                        .filterIsInstance<AnimeRoute>()
                        .lastOrNull()

                    if (animeScreen != null) {
                        navigator.popTo { it is AnimeRoute }
                        navigator.push(AnimeRoute(dialog.newAnime.id))
                    }
                },
            )
        }
        is MigrateSeasonSelectViewModel.Dialog.Select -> {
            SelectAnimeDialog(
                selected = dialog.anime,
                onDismissRequest = onDismissRequest,
                onClickTitle = { navigator.push(AnimeRoute(dialog.anime.id)) },
                onClickSeasons = { navigator.push(MigrateSeasonSelectRoute(oldAnime.id, dialog.anime.id, true)) },
                onClickSelect = {
                    resultEventBus.sendResult(
                        MatchOverrideEvent(current = oldAnime.id, target = dialog.anime.id),
                    )
                    navigator.popTo { screen -> screen is MigrationListRoute }
                },
            )
        }
        null -> {}
    }
}
// <-- AY

package eu.kanade.tachiyomi.ui.browse.migration.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.browse.MigrateSearchScreen
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.ui.browse.source.globalsearch.SearchViewModel
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateSeasonSelectRoute
import mihon.core.navigation.MigrateSourceSearchRoute
import mihon.core.navigation.MigrationListRoute
import mihon.feature.migration.dialog.MigrateAnimeDialog
import mihon.feature.migration.dialog.SelectAnimeDialog
import mihon.feature.migration.list.MatchOverrideEvent
import tachiyomi.domain.anime.model.Anime

@Composable
fun MigrateSearchScreen(animeId: Long) {
    val navigator = LocalNavigator.current
    val resultEventBus = LocalResultEventBus.current

    val viewModel = assistedMetroViewModel<MigrateSearchViewModel, MigrateSearchViewModel.Factory> {
        create(animeId = animeId)
    }
    val state by viewModel.state.collectAsState()

    // AY -->
    val onSelectAnime: (Anime) -> Unit = {
        val migrateListRoute = navigator.routes
            .filterIsInstance<MigrationListRoute>()
            .lastOrNull()

        if (migrateListRoute == null) {
            viewModel.setMigrateDialog(animeId, it)
        } else {
            resultEventBus.sendResult(
                result = MatchOverrideEvent(current = animeId, target = it.id),
            )
            navigator.popTo { screen -> screen is MigrationListRoute }
        }
    }
    // <-- AY

    MigrateSearchScreen(
        state = state,
        fromSourceId = state.from?.source,
        navigateUp = navigator::pop,
        onChangeSearchQuery = viewModel::updateSearchQuery,
        onSearch = { viewModel.search() },
        getAnime = { viewModel.getAnime(it) },
        onChangeSearchFilter = viewModel::setSourceFilter,
        onToggleResults = viewModel::toggleFilterResults,
        onClickSource = { navigator.push(MigrateSourceSearchRoute(state.from!!.id, it.id, state.searchQuery)) },
        onClickItem = {
            if (it.fetchType == FetchType.Seasons) {
                // AY -->
                viewModel.setSelectDialog(it)
                // <-- AY
            } else {
                onSelectAnime(it)
            }
        },
        onLongClickItem = { navigator.push(AnimeRoute(it.id, true)) },
    )

    when (val dialog = state.dialog) {
        is SearchViewModel.Dialog.Migrate -> {
            MigrateAnimeDialog(
                current = dialog.current,
                target = dialog.target,
                // Initiated from the context of [dialog.current] so we show [dialog.target].
                onClickTitle = { navigator.push(AnimeRoute(dialog.target.id, true)) },
                // AY -->
                onClickSeasons = { navigator.push(MigrateSeasonSelectRoute(dialog.current.id, dialog.target.id)) },
                // <-- AY
                onDismissRequest = { viewModel.clearDialog() },
                onComplete = { navigator.replace(AnimeRoute(dialog.target.id)) },
            )
        }
        is SearchViewModel.Dialog.Select -> {
            SelectAnimeDialog(
                selected = dialog.anime,
                onDismissRequest = { viewModel.clearDialog() },
                onClickTitle = { navigator.push(AnimeRoute(dialog.anime.id)) },
                onClickSeasons = {
                    val isFromList = navigator.routes.any { it is MigrationListRoute }
                    navigator.push(MigrateSeasonSelectRoute(state.from!!.id, dialog.anime.id, isFromList))
                },
                onClickSelect = { onSelectAnime(dialog.anime) },
            )
        }
        else -> {}
    }
}

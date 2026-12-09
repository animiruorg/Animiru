package mihon.feature.migration.list

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.navigation3.runtime.result.ResultEffect
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.util.system.toast
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateSearchRoute
import mihon.core.navigation.MigrateSeasonSelectRoute
import mihon.feature.migration.list.components.MigrationAnimeDialog
import mihon.feature.migration.list.components.MigrationExitDialog
import mihon.feature.migration.list.components.MigrationProgressDialog
import tachiyomi.i18n.animiru.AMMR

@Composable
fun MigrationListScreen(
    animeIds: Collection<Long>,
    extraSearchQuery: String?,
) {
    val navigator = LocalNavigator.current
    val viewModel = assistedMetroViewModel<MigrationListViewModel, MigrationListViewModel.Factory> {
        create(animeIds = animeIds, extraSearchQuery = extraSearchQuery)
    }
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    ResultEffect<MatchOverrideEvent> {
        viewModel.useAnimeForMigration(
            current = it.current,
            target = it.target,
            onMissingEntries = {
                // AY -->
                val stringResource = when (it) {
                    FetchType.Seasons -> AMMR.strings.am_migrationListScreen_matchWithoutSeasonToast
                    FetchType.Episodes -> AMMR.strings.am_migrationListScreen_matchWithoutEpisodeToast
                }
                // <-- AY
                context.toast(stringResource, Toast.LENGTH_LONG)
            },
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.navigateBackEvent.collect {
            navigator.pop()
        }
    }
    MigrationListScreenContent(
        items = state.items,
        migrationComplete = state.migrationComplete,
        finishedCount = state.finishedCount,
        onItemClick = {
            navigator.push(AnimeRoute(it.id, true))
        },
        onSearchManually = { migrationItem ->
            navigator.push(MigrateSearchRoute(migrationItem.anime.id))
        },
        // AY -->
        onSearchSeasons = { current, target ->
            navigator.push(MigrateSeasonSelectRoute(current.id, target.id, true))
        },
        // <-- AY
        onSkip = { viewModel.removeAnime(it) },
        onMigrate = { viewModel.migrateNow(animeId = it, replace = true) },
        onCopy = { viewModel.migrateNow(animeId = it, replace = false) },
        openMigrationDialog = viewModel::showMigrateDialog,
    )

    when (val dialog = state.dialog) {
        is MigrationListViewModel.Dialog.Migrate -> {
            MigrationAnimeDialog(
                onDismissRequest = viewModel::dismissDialog,
                copy = dialog.copy,
                totalCount = dialog.totalCount,
                skippedCount = dialog.skippedCount,
                onMigrate = {
                    if (dialog.copy) {
                        viewModel.copyAnimes()
                    } else {
                        viewModel.migrateAnimes()
                    }
                },
            )
        }
        is MigrationListViewModel.Dialog.Progress -> {
            MigrationProgressDialog(
                progress = dialog.progress,
                exitMigration = viewModel::cancelMigrate,
            )
        }
        MigrationListViewModel.Dialog.Exit -> {
            MigrationExitDialog(
                onDismissRequest = viewModel::dismissDialog,
                exitMigration = navigator::pop,
            )
        }
        null -> Unit
    }

    BackHandler(true) {
        viewModel.showExitDialog()
    }
}

data class MatchOverrideEvent(val current: Long, val target: Long)

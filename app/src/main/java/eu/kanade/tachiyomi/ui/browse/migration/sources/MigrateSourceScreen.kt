// AM (BROWSE) -->
package eu.kanade.tachiyomi.ui.browse.migration.sources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.browse.MigrateSourceScreen
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MigrateAnimeRoute

@Composable
fun MigrateSourceScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<MigrateSourceViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    MigrateSourceScreen(
        state = state,
        navigateUp = navigator::pop,
        onClickItem = { source -> navigator.push(MigrateAnimeRoute(source.id)) },
        onToggleSortingDirection = viewModel::toggleSortingDirection,
        onToggleSortingMode = viewModel::toggleSortingMode,
    )
}
// <-- AM (BROWSE)

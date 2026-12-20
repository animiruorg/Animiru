package animiru.feature.airing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import animiru.domain.airing.model.AniListTitle
import com.apollographql.apollo.api.label
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.TabbedDialog
import eu.kanade.presentation.components.TabbedDialogPaddings
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.SettingsChipRow
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Composable
fun AiringScreen() {
    val navigator = LocalNavigator.current

    val viewModel = metroViewModel<AiringViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val libraryOnly by viewModel.libraryOnly.collectAsState()
    val hideAired by viewModel.hideAired.collectAsState()
    val showAdult by viewModel.showAdult.collectAsState()
    val titlePref by viewModel.titlePref.collectAsState()
    val types by viewModel.showType.collectAsState()

    when (state.dialog) {
        is AiringViewModel.Dialog.FilterSheet -> {
            AiringFilterDialog(
                onDismissRequest = { viewModel.setDialog(null) },
                libraryOnly = libraryOnly,
                onLibraryOnlyChange = viewModel::setLibrary,
                hideAired = hideAired,
                onHideAiredChange = viewModel::setAired,
                showAdult = showAdult,
                onShowAdultChange = viewModel::setAdult,
                titlePref = titlePref,
                onTitlePrefChange = viewModel::setTitle,
                types = types,
                onSetType = viewModel::setType,
            )
        }
        null -> {}
    }

    AiringScreenContent(
        state = state,
        navigateUp = { navigator.pop() },
        onSetSelectedYearMonth = viewModel::selectYearMonth,
        onClickDay = viewModel::selectDate,
        onClickAiring = {
            if (it.airing.anime != null) {
                navigator.push(AnimeRoute(it.airing.anime.id))
            } else {
                navigator.push(GlobalSearchRoute(it.airing.remoteTitle))
            }
        },
        onClickFilter = { viewModel.setDialog(AiringViewModel.Dialog.FilterSheet) },
    )
}

@Composable
private fun AiringFilterDialog(
    onDismissRequest: () -> Unit,
    libraryOnly: Boolean,
    onLibraryOnlyChange: (Boolean) -> Unit,
    hideAired: Boolean,
    onHideAiredChange: (Boolean) -> Unit,
    showAdult: Boolean,
    onShowAdultChange: (Boolean) -> Unit,
    titlePref: AniListTitle,
    onTitlePrefChange: (AniListTitle) -> Unit,
    types: Set<String>,
    onSetType: (String) -> Unit,
) {
    TabbedDialog(
        onDismissRequest = onDismissRequest,
        tabTitles = listOf(
            stringResource(MR.strings.action_filter),
            stringResource(MR.strings.action_display),
        ),
    ) { page ->
        Column(
            modifier = Modifier
                .padding(vertical = TabbedDialogPaddings.Vertical)
                .verticalScroll(rememberScrollState()),
        ) {
            when (page) {
                0 -> AiringFilterDialogFilterTab(
                    libraryOnly = libraryOnly,
                    onLibraryOnlyChange = onLibraryOnlyChange,
                    hideAired = hideAired,
                    onHideAiredChange = onHideAiredChange,
                    showAdult = showAdult,
                    onShowAdultChange = onShowAdultChange,
                    types = types,
                    onSetType = onSetType,
                )
                1 -> AiringFilterDialogDisplayTab(
                    titlePref = titlePref,
                    onTitlePrefChange = onTitlePrefChange,
                )
            }
        }
    }
}

@Composable
private fun ColumnScope.AiringFilterDialogFilterTab(
    libraryOnly: Boolean,
    onLibraryOnlyChange: (Boolean) -> Unit,
    hideAired: Boolean,
    onHideAiredChange: (Boolean) -> Unit,
    showAdult: Boolean,
    onShowAdultChange: (Boolean) -> Unit,
    types: Set<String>,
    onSetType: (String) -> Unit,
) {
    CheckboxItem(
        label = stringResource(AMMR.strings.airing_filter_library_only),
        checked = libraryOnly,
        onClick = { onLibraryOnlyChange(!libraryOnly) },
    )

    CheckboxItem(
        label = stringResource(AMMR.strings.airing_filter_hide_aired),
        checked = hideAired,
        onClick = { onHideAiredChange(!hideAired) },
    )

    CheckboxItem(
        label = stringResource(AMMR.strings.airing_filter_show_adult),
        checked = showAdult,
        onClick = { onShowAdultChange(!showAdult) },
    )

    HorizontalDivider(modifier = Modifier.padding(MaterialTheme.padding.small))

    (AiringViewModel.SHOW_TYPES + "Other").forEach {
        CheckboxItem(
            label = it,
            checked = it in types,
            onClick = { onSetType(it) },
        )
    }
}

@Composable
private fun ColumnScope.AiringFilterDialogDisplayTab(
    titlePref: AniListTitle,
    onTitlePrefChange: (AniListTitle) -> Unit,
) {
    SettingsChipRow(AMMR.strings.airing_filter_title_pref) {
        AniListTitle.entries.forEach {
            FilterChip(
                selected = it == titlePref,
                onClick = { onTitlePrefChange(it) },
                label = { Text(stringResource(it.stringRes)) },
            )
        }
    }
}

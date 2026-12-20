package animiru.feature.airing

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.font.FontWeight
import animiru.data.airing.AiringUpdateWorker
import animiru.feature.airing.components.AiringRowItem
import animiru.feature.airing.components.calendar.Calendar
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.YearMonth
import kotlinx.datetime.toLocalDateTime
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.FilterList
import mihon.icons.materialsymbols.rounded.Refresh
import tachiyomi.data.Airing
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active
import tachiyomi.presentation.core.util.collectAsState
import java.time.format.DateTimeFormatter

@Composable
fun AiringScreenContent(
    state: AiringViewModel.State,
    navigateUp: () -> Unit,
    onSetSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickAiring: (AiringUIModel.Item) -> Unit,
    onClickFilter: () -> Unit,
) {
    val listState = rememberLazyListState()

    val context = LocalContext.current
    val locale = LocalLocale.current
    val is24HourSystem = rememberIs24HourSystem()

    val timeFormat by remember { context.appGraph.uiPreferences.timeFormat }.collectAsState()
    val timeFormatter = remember(timeFormat, locale, is24HourSystem) {
        UiPreferences.timeFormat(timeFormat, locale.platformLocale, is24HourSystem)
    }

    val timeZone = remember { TimeZone.currentSystemDefault() }
    val items = remember(state.selectedDate, state.items) {
        if (state.selectedDate == null) {
            state.items
        } else {
            state.items.filter {
                when (it) {
                    is AiringUIModel.Header -> it.date == state.selectedDate
                    is AiringUIModel.Item -> it.airing.remoteAiringAt.toLocalDateTime(timeZone).date ==
                        state.selectedDate
                }
            }
        }
    }

    Scaffold(
        topBar = {
            AiringToolbar(
                navigateUp = navigateUp,
                hasFilters = state.hasActiveFilters,
                onClickFilter = onClickFilter,
            )
        },
    ) { paddingValues ->
        AiringScreenSmallImpl(
            timeFormatter = timeFormatter,
            listState = listState,
            items = items,
            events = state.events,
            paddingValues = paddingValues,
            selectedDate = state.selectedDate,
            selectedYearMonth = state.selectedYearMonth,
            onSetSelectedYearMonth = onSetSelectedYearMonth,
            onClickDay = onClickDay,
            onClickAiring = onClickAiring,
        )
    }
}

@Composable
private fun AiringToolbar(
    navigateUp: () -> Unit,
    hasFilters: Boolean,
    onClickFilter: () -> Unit,
) {
    AppBar(
        title = stringResource(AMMR.strings.airing_action),
        navigateUp = navigateUp,
        actions = {
            AppBarActions(
                listOf(
                    AppBar.Action(
                        title = stringResource(MR.strings.action_filter),
                        icon = MaterialSymbols.Rounded.FilterList,
                        iconTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current,
                        onClick = onClickFilter,
                    ),
                ),
            )
        },
    )
}

@Composable
private fun DateHeading(date: LocalDate, airingCount: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = relativeDateText(date),
            modifier = Modifier
                .padding(MaterialTheme.padding.small)
                .padding(start = MaterialTheme.padding.small),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium,
        )
        Badge(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text("$airingCount")
        }
    }
}

@Composable
private fun AiringScreenSmallImpl(
    timeFormatter: DateTimeFormatter,
    listState: LazyListState,
    items: List<AiringUIModel>,
    events: Map<LocalDate, Int>,
    paddingValues: PaddingValues,
    selectedDate: LocalDate?,
    selectedYearMonth: YearMonth,
    onSetSelectedYearMonth: (YearMonth) -> Unit,
    onClickDay: (LocalDate) -> Unit,
    onClickAiring: (AiringUIModel.Item) -> Unit,
) {
    FastScrollLazyColumn(
        contentPadding = paddingValues,
        state = listState,
    ) {
        item(key = "airing-calendar") {
            Calendar(
                selectedDate = selectedDate,
                selectedYearMonth = selectedYearMonth,
                events = events,
                setSelectedYearMonth = onSetSelectedYearMonth,
                onClickDay = onClickDay,
            )
        }
        items(
            items = items,
            key = { it.key },
            contentType = {
                when (it) {
                    is AiringUIModel.Header -> "header"
                    is AiringUIModel.Item -> "item"
                }
            },
        ) { item ->
            when (item) {
                is AiringUIModel.Header -> {
                    DateHeading(
                        date = item.date,
                        airingCount = item.airingCount,
                    )
                }
                is AiringUIModel.Item -> {
                    AiringRowItem(
                        airing = item.airing,
                        timeFormatter = timeFormatter,
                        onClick = { onClickAiring(item) },
                    )
                }
            }
        }
    }
}

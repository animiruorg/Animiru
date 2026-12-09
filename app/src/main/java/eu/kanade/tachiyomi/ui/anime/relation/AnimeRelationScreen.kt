// AM -->
package eu.kanade.tachiyomi.ui.anime.relation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import aniyomi.domain.anime.interactor.GetRelatedAnime
import aniyomi.domain.anime.model.AnimeRelationGroup
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.domain.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.anime.AnimeRelationScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.navigation.AnimeRelationRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.GlobalSearchRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.presentation.core.screens.LoadingScreen
import kotlin.time.Duration.Companion.seconds

@Composable
fun AnimeRelationScreen(animeId: Long) {
    val navigator = LocalNavigator.current

    val viewModel = assistedMetroViewModel<AnimeRelationViewModel, AnimeRelationViewModel.Factory> {
        create(animeId = animeId)
    }
    val animeMissing = viewModel.animeMissing.collectAsState().value
    LaunchedEffect(animeMissing) {
        // The anime screen below can't load a missing anime either
        if (animeMissing) {
            navigator.popTo { it != AnimeRelationRoute(animeId) && (it as? AnimeRoute)?.animeId != animeId }
        }
    }

    val state = viewModel.state.collectAsState().value
    if (state == null) {
        LoadingScreen()
        return
    }

    AnimeRelationScreen(
        state = state,
        displayMode = viewModel.displayMode,
        navigateUp = navigator::pop,
        onRefresh = viewModel::refresh,
        onRelatedClick = { r ->
            navigator.push(AnimeRoute(r.id, fromSource = !r.favorite))
        },
        onRelatedLongClick = { r ->
            navigator.push(GlobalSearchRoute(r.title))
        },
    )
}

@AssistedInject
class AnimeRelationViewModel(
    @Assisted private val animeId: Long,
    private val getAnime: GetAnime,
    private val getRelatedAnime: GetRelatedAnime,
    private val syncRelatedAnimeWithSource: SyncRelatedAnimeWithSource,
    private val sourcePreferences: SourcePreferences,
) : ViewModel() {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(animeId: Long): AnimeRelationViewModel
    }

    val displayMode = sourcePreferences.sourceDisplayMode.get()

    val animeMissing: StateFlow<Boolean>
        field = MutableStateFlow(false)

    private val isRefreshing = MutableStateFlow(false)

    private val relations = getRelatedAnime.subscribe(animeId)

    val state = combine(
        flow { emit(getAnime.await(animeId)) },
        isRefreshing,
        relations,
    ) { anime, refresh, relations ->
        if (anime == null) {
            animeMissing.value = true
            null
        } else {
            State(anime, refresh, relations)
        }
    }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5.seconds),
            null,
        )

    fun refresh() {
        val state = state.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            isRefreshing.update { true }
            try {
                syncRelatedAnimeWithSource.await(state.anime, true)
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e) { "Failed to fetch related anime" }
            }
            isRefreshing.update { false }
        }
    }

    @Immutable
    data class State(
        val anime: Anime,
        val refreshing: Boolean,
        val relations: List<AnimeRelationGroup>,
    )
}
// <-- AM

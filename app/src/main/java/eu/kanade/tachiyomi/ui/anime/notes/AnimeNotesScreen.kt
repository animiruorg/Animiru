package eu.kanade.tachiyomi.ui.anime.notes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import dev.zacsweers.metrox.viewmodel.assistedMetroViewModel
import eu.kanade.presentation.anime.AnimeNotesScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mihon.core.metro.AppCoroutineScope
import mihon.core.navigation.AnimeNotesRoute
import mihon.core.navigation.AnimeRoute
import mihon.core.navigation.LocalNavigator
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.interactor.UpdateAnimeNotes
import tachiyomi.domain.anime.model.Anime
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun AnimeNotesScreen(animeId: Long) {
    val navigator = LocalNavigator.current

    val viewModel = assistedMetroViewModel<AnimeNotesViewModel, AnimeNotesViewModel.Factory> {
        create(animeId = animeId)
    }
    val animeMissing = viewModel.animeMissing.collectAsState().value
    LaunchedEffect(animeMissing) {
        // The anime screen below can't load a missing anime either
        if (animeMissing) {
            navigator.popTo { it != AnimeNotesRoute(animeId) && (it as? AnimeRoute)?.animeId != animeId }
        }
    }

    val state = viewModel.state.collectAsState().value
    if (state == null) {
        LoadingScreen()
        return
    }

    AnimeNotesScreen(
        state = state,
        navigateUp = navigator::pop,
        onUpdate = viewModel::updateNotes,
    )
}

@AssistedInject
class AnimeNotesViewModel(
    @Assisted private val animeId: Long,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val getAnime: GetAnime,
    private val updateAnimeNotes: UpdateAnimeNotes,
) : ViewModel() {

    val state: StateFlow<State?>
        field = MutableStateFlow<State?>(null)

    val animeMissing: StateFlow<Boolean>
        field = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val anime = getAnime.await(animeId) ?: run {
                animeMissing.value = true
                return@launch
            }
            state.value = State(anime, anime.notes)
        }
    }

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(animeId: Long): AnimeNotesViewModel
    }

    fun updateNotes(content: String) {
        if (content == state.value?.notes) return

        state.update {
            it?.copy(notes = content)
        }

        // On Main so the debounced saves and the one on leaving are written in order
        appScope.launch(Dispatchers.Main.immediate) {
            updateAnimeNotes(animeId, content)
        }
    }

    @Immutable
    data class State(
        val anime: Anime,
        val notes: String,
    )
}

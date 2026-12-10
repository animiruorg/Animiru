package eu.kanade.domain.episode.interactor

import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import tachiyomi.domain.episode.repository.EpisodeRepository

@Inject
class GetAvailableScanlators(
    private val repository: EpisodeRepository,
) {

    suspend fun await(animeId: Long): Set<String> {
        return repository.getScanlatorsByAnimeId(animeId).toSet()
    }

    fun subscribe(animeId: Long): Flow<Set<String>> {
        return repository.getScanlatorsByAnimeIdAsFlow(animeId)
            .map { it.toSet() }
    }
}

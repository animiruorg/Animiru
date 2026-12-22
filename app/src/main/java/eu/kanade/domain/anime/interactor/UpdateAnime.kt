package eu.kanade.domain.anime.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.model.AnimeUpdate
import tachiyomi.domain.anime.repository.AnimeRepository
import kotlin.time.Clock

@Inject
class UpdateAnime(
    private val animeRepository: AnimeRepository,
) {

    @IgnorableReturnValue
    suspend fun await(animeUpdate: AnimeUpdate): Boolean {
        return animeRepository.update(animeUpdate)
    }

    @IgnorableReturnValue
    suspend fun awaitAll(animeUpdates: List<AnimeUpdate>): Boolean {
        return animeRepository.updateAll(animeUpdates)
    }

    /**
     * Marks the episode list as changed.
     */
    @IgnorableReturnValue
    suspend fun awaitUpdateLastUpdate(
        anime: Anime,
    ): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                lastUpdate = Clock.System.now()
            },
        )
    }

    @IgnorableReturnValue
    suspend fun awaitUpdateCoverLastModified(animeId: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(animeId) {
                coverLastModified = Clock.System.now()
            },
        )
    }

    // AY -->
    @IgnorableReturnValue
    suspend fun awaitUpdateBackgroundLastModified(animeId: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(animeId) {
                backgroundLastModified = Clock.System.now()
            },
        )
    }
    // <-- AY

    @IgnorableReturnValue
    suspend fun awaitUpdateFavorite(animeId: Long, favorite: Boolean): Boolean {
        val update = when (favorite) {
            true -> AnimeUpdate(animeId) { favoriteAt = Clock.System.now() }
            false -> AnimeUpdate(animeId) { favoriteAt = null }
        }
        return animeRepository.update(update)
    }
}

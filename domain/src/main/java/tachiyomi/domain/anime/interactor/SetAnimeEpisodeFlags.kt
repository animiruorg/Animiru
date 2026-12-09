package tachiyomi.domain.anime.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.anime.model.AnimeUpdate
import tachiyomi.domain.anime.repository.AnimeRepository

@Inject
class SetAnimeEpisodeFlags(
    private val animeRepository: AnimeRepository,
) {

    @IgnorableReturnValue
    suspend fun awaitSetDownloadedFilter(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_DOWNLOADED_MASK)
            },
        )
    }

    @IgnorableReturnValue
    suspend fun awaitSetUnseenFilter(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_UNSEEN_MASK)
            },
        )
    }

    @IgnorableReturnValue
    suspend fun awaitSetBookmarkFilter(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_BOOKMARKED_MASK)
            },
        )
    }

    // AY -->
    @IgnorableReturnValue
    suspend fun awaitSetFillermarkFilter(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_FILLERMARKED_MASK)
            },
        )
    }
    // <-- AY

    @IgnorableReturnValue
    suspend fun awaitSetDisplayMode(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_DISPLAY_MASK)
            },
        )
    }

    @IgnorableReturnValue
    suspend fun awaitSetSortingModeOrFlipOrder(anime: Anime, flag: Long): Boolean {
        val newFlags = anime.episodeFlags.let {
            if (anime.sorting == flag) {
                // Just flip the order
                val orderFlag = if (anime.sortDescending()) {
                    Anime.EPISODE_SORT_ASC
                } else {
                    Anime.EPISODE_SORT_DESC
                }
                it.setFlag(orderFlag, Anime.EPISODE_SORT_DIR_MASK)
            } else {
                // Set new flag with ascending order
                it
                    .setFlag(flag, Anime.EPISODE_SORTING_MASK)
                    .setFlag(Anime.EPISODE_SORT_ASC, Anime.EPISODE_SORT_DIR_MASK)
            }
        }
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = newFlags
            },
        )
    }

    // AY -->
    @IgnorableReturnValue
    suspend fun awaitShowEpisodePreviews(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_PREVIEWS_MASK)
            },
        )
    }

    @IgnorableReturnValue
    suspend fun awaitShowEpisodeSummaries(anime: Anime, flag: Long): Boolean {
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_SUMMARIES_MASK)
            },
        )
    }
    // <-- AY

    // AM -->
    @IgnorableReturnValue
    suspend fun awaitSetThumbnailSize(anime: Anime, size: Int): Boolean {
        val flag = size.toLong() shl Anime.EPISODE_THUMBNAIL_SIZE_BIT_OFFSET
        return animeRepository.update(
            AnimeUpdate(anime.id) {
                episodeFlags = anime.episodeFlags.setFlag(flag, Anime.EPISODE_THUMBNAIL_SIZE_MASK)
            },
        )
    }
    // <-- AM

    @IgnorableReturnValue
    suspend fun awaitSetAllFlags(
        animeIds: List<Long>,
        unseenFilter: Long,
        downloadedFilter: Long,
        bookmarkedFilter: Long,
        // AY -->
        fillermarkedFilter: Long,
        // <-- AY
        sortingMode: Long,
        sortingDirection: Long,
        displayMode: Long,
        // AY -->
        showPreviews: Long,
        showSummaries: Long,
        // <-- AY
        thumbnailSize: Int,
    ): Boolean {
        val flags = 0L.setFlag(unseenFilter, Anime.EPISODE_UNSEEN_MASK)
            .setFlag(downloadedFilter, Anime.EPISODE_DOWNLOADED_MASK)
            .setFlag(bookmarkedFilter, Anime.EPISODE_BOOKMARKED_MASK)
            // AY -->
            .setFlag(fillermarkedFilter, Anime.EPISODE_FILLERMARKED_MASK)
            // <-- AY
            .setFlag(sortingMode, Anime.EPISODE_SORTING_MASK)
            .setFlag(sortingDirection, Anime.EPISODE_SORT_DIR_MASK)
            .setFlag(displayMode, Anime.EPISODE_DISPLAY_MASK)
            // AY -->
            .setFlag(showPreviews, Anime.EPISODE_PREVIEWS_MASK)
            .setFlag(showSummaries, Anime.EPISODE_SUMMARIES_MASK)
            // <-- AY
            // AM -->
            .setFlag(
                thumbnailSize.toLong() shl Anime.EPISODE_THUMBNAIL_SIZE_BIT_OFFSET,
                Anime.EPISODE_THUMBNAIL_SIZE_MASK,
            )
        // <-- AM
        return animeRepository.updateAll(animeIds.map { AnimeUpdate(it) { episodeFlags = flags } })
    }

    private fun Long.setFlag(flag: Long, mask: Long): Long {
        return this and mask.inv() or (flag and mask)
    }
}

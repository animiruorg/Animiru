package eu.kanade.domain.anime.model

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.cache.BackgroundCache
import eu.kanade.tachiyomi.data.cache.CoverCache
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.anime.model.Anime

// TODO: move these into the domain model
fun Anime.downloadedFilter(downloadedOnly: Boolean): TriState {
    if (downloadedOnly) return TriState.ENABLED_IS
    return when (downloadedFilterRaw) {
        Anime.EPISODE_SHOW_DOWNLOADED -> TriState.ENABLED_IS
        Anime.EPISODE_SHOW_NOT_DOWNLOADED -> TriState.ENABLED_NOT
        else -> TriState.DISABLED
    }
}

// AY -->
fun Anime.seasonDownloadedFilter(downloadedOnly: Boolean): TriState {
    if (downloadedOnly) return TriState.ENABLED_IS
    return when (seasonDownloadedFilterRaw) {
        Anime.SEASON_SHOW_DOWNLOADED -> TriState.ENABLED_IS
        Anime.SEASON_SHOW_NOT_DOWNLOADED -> TriState.ENABLED_NOT
        else -> TriState.DISABLED
    }
}

fun Anime.seasonsFiltered(downloadedOnly: Boolean): Boolean {
    return seasonDownloadedFilter(downloadedOnly) != TriState.DISABLED ||
        seasonUnseenFilter != TriState.DISABLED ||
        seasonStartedFilter != TriState.DISABLED ||
        seasonCompletedFilter != TriState.DISABLED ||
        seasonBookmarkedFilter != TriState.DISABLED ||
        seasonFillermarkedFilter != TriState.DISABLED
}
// <-- AY

fun Anime.episodesFiltered(downloadedOnly: Boolean): Boolean {
    return unseenFilter != TriState.DISABLED ||
        downloadedFilter(downloadedOnly) != TriState.DISABLED ||
        bookmarkedFilter != TriState.DISABLED ||
        // AY -->
        fillermarkedFilter != TriState.DISABLED
    // <-- AY
}

fun Anime.toSAnime(): SAnime = SAnime.create().also {
    it.url = url
    it.title = title
    it.artist = artist
    it.author = author
    it.description = description
    it.genre = genre.orEmpty().joinToString()
    it.status = status.toInt()
    it.thumbnail_url = thumbnailUrl
    // AY -->
    it.background_url = backgroundUrl
    it.fetch_type = fetchType
    it.season_number = seasonNumber
    // <-- AY
    it.initialized = initialized
    it.memo = memo
}

fun Anime.hasCustomCover(coverCache: CoverCache): Boolean {
    return coverCache.hasCustomCover(id)
}

// AY -->
fun Anime.hasCustomBackground(backgroundCache: BackgroundCache): Boolean {
    return backgroundCache.hasCustomBackground(id)
}
// <-- AY

package animiru.domain.airing.model

import androidx.compose.runtime.Stable
import tachiyomi.domain.anime.model.Anime
import kotlin.time.Instant

@Stable
data class AiringItem(
    // val id: Long,
    val anime: Anime?,
    val remoteId: String,
    val remoteTitle: String,
    val remoteCover: String?,
    val remoteAiringAt: Instant,
    val remoteAiringEp: Long,
    val remoteEpisodes: Long?,
    val remoteType: String?,
    val remoteRating: Double?,
    val isAdult: Boolean,
)

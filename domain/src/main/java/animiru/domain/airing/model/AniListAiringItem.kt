package animiru.domain.airing.model

import kotlin.time.Instant

data class AniListAiringItem(
    val remoteId: String,
    val remoteMalId: String?,
    val remoteTitleEnglish: String?,
    val remoteTitleRomaji: String?,
    val remoteTitleNative: String?,
    val remoteCover: String?,
    val remoteAiringAt: Instant,
    val remoteAiringEp: Long,
    val remoteEpisodes: Long?,
    val remoteType: String?,
    val remoteRating: Double?,
    val remoteIsAdult: Boolean,
)

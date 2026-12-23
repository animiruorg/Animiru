package animiru.data.airing

import animiru.domain.airing.model.AniListAiringItem
import animiru.domain.airing.repository.AiringRepository
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import tachiyomi.data.Database
import tachiyomi.data.subscribeToList
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AiringRepositoryImpl(
    private val database: Database,
) : AiringRepository {

    override suspend fun replaceAndInsertBefore(items: List<AniListAiringItem>, end: Instant) {
        database.transaction {
            // Remove old entries and replace everything in fetched timespan
            database.airingQueries.deleteBeforeTime(end)

            items.forEach {
                database.airingQueries.upsert(
                    remoteAnilistId = it.remoteId,
                    remoteMalId = it.remoteMalId,
                    remoteTitleEnglish = it.remoteTitleEnglish,
                    remoteTitleRomaji = it.remoteTitleRomaji,
                    remoteTitleNative = it.remoteTitleNative,
                    remoteCover = it.remoteCover,
                    remoteAiringAt = it.remoteAiringAt,
                    remoteAiringEp = it.remoteAiringEp,
                    remoteEp = it.remoteEpisodes,
                    remoteType = it.remoteType,
                    remoteRating = it.remoteRating,
                    remoteIsAdult = it.remoteIsAdult,
                )
            }
        }
    }

    override suspend fun replaceAndInsertAfter(items: List<AniListAiringItem>, start: Instant) {
        database.transaction {
            database.airingQueries.deleteAfterTime(start)

            items.forEach {
                database.airingQueries.upsert(
                    remoteAnilistId = it.remoteId,
                    remoteMalId = it.remoteMalId,
                    remoteTitleEnglish = it.remoteTitleEnglish,
                    remoteTitleRomaji = it.remoteTitleRomaji,
                    remoteTitleNative = it.remoteTitleNative,
                    remoteCover = it.remoteCover,
                    remoteAiringAt = it.remoteAiringAt,
                    remoteAiringEp = it.remoteAiringEp,
                    remoteEp = it.remoteEpisodes,
                    remoteType = it.remoteType,
                    remoteRating = it.remoteRating,
                    remoteIsAdult = it.remoteIsAdult,
                )
            }
        }
    }

    override fun subscribe(): Flow<List<AniListAiringItem>> {
        return database.airingQueries.getAll(::mapAiringItem).subscribeToList()
    }

    override fun subscribeToEntry(alId: String?, malId: String?): Flow<List<AniListAiringItem>> {
        return database.airingQueries.getFromIds(alId, malId, ::mapAiringItem).subscribeToList()
    }

    private fun mapAiringItem(
        anilistId: String,
        malId: String?,
        titleEnglish: String?,
        titleRomaji: String?,
        titleNative: String?,
        cover: String?,
        airingAt: Instant,
        airingEp: Long,
        episodes: Long?,
        type: String?,
        rating: Double?,
        isAdult: Boolean,
    ): AniListAiringItem {
        return AniListAiringItem(
            remoteId = anilistId,
            remoteMalId = malId,
            remoteTitleEnglish = titleEnglish,
            remoteTitleRomaji = titleRomaji,
            remoteTitleNative = titleNative,
            remoteCover = cover,
            remoteAiringAt = airingAt,
            remoteAiringEp = airingEp,
            remoteEpisodes = episodes,
            remoteType = type,
            remoteRating = rating,
            remoteIsAdult = isAdult,
        )
    }
}

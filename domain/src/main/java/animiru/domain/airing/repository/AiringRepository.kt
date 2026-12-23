package animiru.domain.airing.repository

import animiru.domain.airing.model.AniListAiringItem
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

interface AiringRepository {

    suspend fun replaceAndInsertBefore(items: List<AniListAiringItem>, end: Instant)

    suspend fun replaceAndInsertAfter(items: List<AniListAiringItem>, start: Instant)

    fun subscribe(): Flow<List<AniListAiringItem>>

    fun subscribeToEntry(alId: String?, malId: String?): Flow<List<AniListAiringItem>>
}

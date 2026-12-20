package animiru.domain.airing.repository

import animiru.domain.airing.model.AniListAiringItem
import kotlinx.coroutines.flow.Flow

interface AiringRepository {

    suspend fun upsert(items: List<AniListAiringItem>)

    fun subscribe(): Flow<List<AniListAiringItem>>
}

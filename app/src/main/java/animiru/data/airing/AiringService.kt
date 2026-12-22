package animiru.data.airing

import animiru.core.apollo.HttpRetryInterceptor
import animiru.domain.airing.model.AniListAiringItem
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.network.okHttpClient
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.dataOrElse
import kotlinx.coroutines.Dispatchers
import mihon.core.metro.DependencyNamedConstants
import mihon.graphql.anilist.AniListGetAiringFromIdsQuery
import mihon.graphql.anilist.AniListGetAiringScheduleQuery
import mihon.graphql.anilist.AniListMapMalIdsQuery
import mihon.graphql.anilist.type.MediaFormat
import okhttp3.OkHttpClient
import kotlin.time.Instant

@Inject
@SingleIn(AppScope::class)
class AiringService(
    @param:Named(DependencyNamedConstants.ANILIST_CLIENT) private val anilistClient: OkHttpClient,
) {

    private val graphQlClient by lazy {
        ApolloClient.Builder()
            .addInterceptor(HttpRetryInterceptor())
            .serverUrl("https://graphql.anilist.co")
            .okHttpClient(anilistClient)
            .dispatcher(Dispatchers.IO)
            // required to log the error body in dataOrElse, which also properly closes it
            .httpExposeErrorBody(true)
            .build()
    }

    suspend fun getAiring(
        start: Instant,
        end: Instant,
    ): List<AniListAiringItem> {
        var page = 1
        var hasNextPage = true
        var items = mutableListOf<AniListAiringItem>()

        while (hasNextPage && page < PAGE_LIMIT) {
            val (hasNext, res) = fetchPage(start, end, page)
            if (res.isEmpty()) {
                return items
            }

            hasNextPage = hasNext
            items.addAll(res)

            page++
        }

        return items
    }

    suspend fun getAiringFromIds(
        start: Instant,
        end: Instant,
        anilistIds: List<String>,
    ): List<AniListAiringItem> {
        val ids = anilistIds.map { it.toInt() }
        var page = 1
        var hasNextPage = true
        var items = mutableListOf<AniListAiringItem>()

        while (hasNextPage && page < PAGE_LIMIT) {
            val (hasNext, res) = fetchPageWithIds(start, end, page, ids)
            if (res.isEmpty()) {
                return items
            }

            hasNextPage = hasNext
            items.addAll(res)
            page++
        }

        return items
    }

    suspend fun mapMalIds(
        malIds: List<String>,
    ): List<String> {
        val alIds = mutableListOf<String>()
        val ids = malIds.chunked(ANILIST_PAGE_LIMIT).take(ID_MAPPING_PAGE_LIMIT)

        ids.forEach {
            graphQlClient
                .query(
                    AniListMapMalIdsQuery(
                        malIds = it.map { i -> i.toInt() },
                    ),
                )
                .execute()
                .dataOrElse(
                    errorLog = "AniList: MAL mapping failed",
                    default = { },
                ) { res ->
                    res.Page?.media?.forEach {
                        if (it == null) {
                            return@forEach
                        }
                        alIds.add(it.id.toString())
                    }
                }
        }

        return alIds
    }

    private suspend fun fetchPageWithIds(
        before: Instant,
        after: Instant,
        page: Int,
        ids: List<Int>,
    ): Pair<Boolean, List<AniListAiringItem>> {
        return graphQlClient
            .query(
                AniListGetAiringFromIdsQuery(
                    start = before.epochSeconds.toInt(),
                    end = after.epochSeconds.toInt(),
                    page = page,
                    ids = ids,
                ),
            )
            .execute()
            .dataOrElse(
                errorLog = "AniList: Airing schedule failed",
                default = { Pair(false, emptyList()) },
            ) {
                val hasNextPage = it.Page?.pageInfo?.hasNextPage ?: false
                val items = it.Page?.airingSchedules?.mapNotNull { s ->
                    if (s == null) {
                        return@mapNotNull null
                    }

                    val media = s.media ?: return@mapNotNull null
                    AniListAiringItem(
                        remoteId = media.id.toString(),
                        remoteMalId = media.idMal?.toString(),
                        remoteTitleEnglish = media.title?.english,
                        remoteTitleRomaji = media.title?.romaji,
                        remoteTitleNative = media.title?.native,
                        remoteCover = media.coverImage?.large,
                        remoteAiringAt = Instant.fromEpochSeconds(s.airingAt.toLong()),
                        remoteAiringEp = s.episode.toLong(),
                        remoteEpisodes = media.episodes?.toLong(),
                        remoteType = when (media.format) {
                            MediaFormat.TV -> "TV"
                            MediaFormat.TV_SHORT -> "TV Short"
                            MediaFormat.MOVIE -> "Movie"
                            MediaFormat.SPECIAL -> "Special"
                            MediaFormat.OVA -> "OVA"
                            MediaFormat.ONA -> "ONA"
                            null -> null
                            else -> media.format.name
                        },
                        remoteRating = media.weightedScore?.div(10.0),
                        remoteIsAdult = media.isAdult ?: false,
                    )
                } ?: emptyList()
                Pair(hasNextPage, items)
            }
    }

    private suspend fun fetchPage(before: Instant, after: Instant, page: Int): Pair<Boolean, List<AniListAiringItem>> {
        return graphQlClient
            .query(
                AniListGetAiringScheduleQuery(
                    start = before.epochSeconds.toInt(),
                    end = after.epochSeconds.toInt(),
                    page = page,
                ),
            )
            .execute()
            .dataOrElse(
                errorLog = "AniList: Airing schedule failed",
                default = { Pair(false, emptyList()) },
            ) {
                val hasNextPage = it.Page?.pageInfo?.hasNextPage ?: false
                val items = it.Page?.airingSchedules?.mapNotNull { s ->
                    if (s == null) {
                        return@mapNotNull null
                    }

                    val media = s.media ?: return@mapNotNull null
                    AniListAiringItem(
                        remoteId = media.id.toString(),
                        remoteMalId = media.idMal?.toString(),
                        remoteTitleEnglish = media.title?.english,
                        remoteTitleRomaji = media.title?.romaji,
                        remoteTitleNative = media.title?.native,
                        remoteCover = media.coverImage?.large,
                        remoteAiringAt = Instant.fromEpochSeconds(s.airingAt.toLong()),
                        remoteAiringEp = s.episode.toLong(),
                        remoteEpisodes = media.episodes?.toLong(),
                        remoteType = when (media.format) {
                            MediaFormat.TV -> "TV"
                            MediaFormat.TV_SHORT -> "TV Short"
                            MediaFormat.MOVIE -> "Movie"
                            MediaFormat.SPECIAL -> "Special"
                            MediaFormat.OVA -> "OVA"
                            MediaFormat.ONA -> "ONA"
                            null -> null
                            else -> media.format.name
                        },
                        remoteRating = media.weightedScore?.div(10.0),
                        remoteIsAdult = media.isAdult ?: false,
                    )
                } ?: emptyList()
                Pair(hasNextPage, items)
            }
    }

    companion object {
        private const val ANILIST_PAGE_LIMIT = 50
        private const val PAGE_LIMIT = 16
        private const val ID_MAPPING_PAGE_LIMIT = 3
    }
}

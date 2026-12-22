package animiru.data.airing

import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkQuery
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import animiru.domain.airing.model.AniListAiringItem
import animiru.domain.airing.repository.AiringRepository
import animiru.domain.airing.service.AiringPreferences
import dev.zacsweers.metro.Inject
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeList
import eu.kanade.tachiyomi.util.system.isConnectedToWifi
import eu.kanade.tachiyomi.util.system.isRunning
import eu.kanade.tachiyomi.util.system.setForegroundSafely
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import logcat.LogPriority
import mihon.app.di.AppGraph
import mihon.app.di.appGraph
import mihon.core.metro.metroGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.AnimeUpdate
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.domain.track.interactor.GetTracks
import tachiyomi.domain.track.model.Track
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Instant

class AiringUpdateWorker(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val graph: AppGraph = context.metroGraph()

    @Inject private lateinit var airingPreferences: AiringPreferences

    @Inject private lateinit var notifier: AiringUpdateNotifier

    @Inject private lateinit var airingRepository: AiringRepository

    @Inject private lateinit var airingService: AiringService

    @Inject private lateinit var getTracks: GetTracks

    @Inject private lateinit var getAnime: GetAnime

    @Inject private lateinit var updateAnime: UpdateAnime

    override suspend fun doWork(): Result {
        graph.inject(this)

        if (tags.contains(WORK_NAME_AUTO)) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
                val restrictions = airingPreferences.autoUpdateDeviceRestrictions.get()
                if ((DEVICE_ONLY_ON_WIFI in restrictions) && !context.isConnectedToWifi()) {
                    return Result.retry()
                }
            }

            // Find a running manual worker. If exists, try again later
            if (context.workManager.isRunning(WORK_NAME_MANUAL)) {
                return Result.retry()
            }
        }

        setForegroundSafely()

        return withContext(Dispatchers.IO) {
            try {
                updateAiring()
                Result.success()
            } catch (e: Exception) {
                if (e is CancellationException) {
                    // Assume success although cancelled
                    Result.success()
                } else {
                    notifier.showError(e.message)
                    logcat(LogPriority.ERROR, e)
                    Result.failure()
                }
            } finally {
                notifier.cancelUpdateNotification()
            }
        }
    }

    private var progress = 0
    private val totalProgress = 2 * AiringService.PAGE_LIMIT + AiringService.ID_MAPPING_PAGE_LIMIT

    private suspend fun resetProgress() {
        progress = 0
        reportProgress()
    }

    private suspend fun addProgress() {
        progress += 1
        reportProgress()
    }

    private suspend fun setProgress(value: Int) {
        progress = value
        reportProgress()
    }

    private suspend fun reportProgress() {
        setProgress(workDataOf(PROGRESS to (progress.toDouble() / totalProgress.toDouble())))
        notifier.showUpdateNotification(progress, totalProgress)
    }

    private suspend fun updateAiring() {
        resetProgress()

        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val today = now.toLocalDateTime(timeZone).date

        val start = today.minus(today.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)
            .atStartOfDayIn(timeZone)
        val end = today.plus(31, DateTimeUnit.DAY)
            .atTime(23, 59, 59)
            .toInstant(timeZone)

        val entries = airingService.getAiring(
            start = start,
            end = end,
            onPageComplete = { addProgress() },
        )
        currentCoroutineContext().ensureActive()

        setProgress(CALENDAR_PROGRESS)
        airingRepository.replaceAndInsertBefore(entries, end)

        val tracks = getTracks.await()
            .filter { it.trackerId == Anilist.TRACKER_ID || it.trackerId == MyAnimeList.TRACKER_ID }

        val alIds = entries.mapTo(HashSet()) { it.remoteId }
        val malIds = entries.mapNotNullTo(HashSet()) { it.remoteMalId }

        val (nonAlCalendar, nonMalCalendar) = getNonCalendarAiring(tracks, alIds, malIds)

        val anilistIds = buildList {
            addAll(nonAlCalendar)
            addAll(
                airingService.mapMalIds(
                    malIds = nonMalCalendar,
                    onPageComplete = { addProgress() },
                ),
            )
        }
            .distinct()

        setProgress(MAPPING_PROGRESS)

        val nonCalendarEnd = today
            .plus(6, DateTimeUnit.MONTH)
            .atTime(23, 59, 59)
            .toInstant(timeZone)
        val nonCalendarEntries = airingService.getAiringFromIds(
            start = end,
            end = nonCalendarEnd,
            anilistIds = anilistIds,
            onPageComplete = { addProgress() },
        )
        currentCoroutineContext().ensureActive()

        setProgress(NON_CALENDAR_PROGRESS)

        airingRepository.replaceAndInsertAfter(nonCalendarEntries, end)

        updateNextUpdate(now, tracks, entries + nonCalendarEntries)

        notifier.cancelUpdateNotification()
    }

    // Return list of non-completed anime with anilist/mal ids not in airing calendar
    private suspend fun getNonCalendarAiring(
        tracks: List<Track>,
        alIds: HashSet<String>,
        malIds: HashSet<String>,
    ): Pair<List<String>, List<String>> {
        val tracks = tracks
            .filter {
                when (it.trackerId) {
                    Anilist.TRACKER_ID -> it.remoteId.toString() !in alIds
                    MyAnimeList.TRACKER_ID -> it.remoteId.toString() !in malIds
                    else -> false
                }
            }

        val ongoingAnime = getAnime.awaitList(tracks.map { it.animeId })
            .associate { it.id to (it.status.toInt() != SAnime.COMPLETED) }

        val toUpdate = tracks.filter { ongoingAnime[it.animeId] ?: false }
        return toUpdate
            .filter { it.trackerId == Anilist.TRACKER_ID }
            .map { it.remoteId.toString() } to
            toUpdate.filter { it.trackerId == MyAnimeList.TRACKER_ID }.map { it.remoteId.toString() }
    }

    private suspend fun updateNextUpdate(
        now: Instant,
        tracks: List<Track>,
        airing: List<AniListAiringItem>,
    ) {
        val updates = tracks.groupBy { it.animeId }.mapNotNull { (animeId, animeTracks) ->
            val airingItems = airing.filter { a ->
                animeTracks.any { t ->
                    (t.trackerId == Anilist.TRACKER_ID && t.remoteId.toString() == a.remoteId) ||
                        (t.trackerId == MyAnimeList.TRACKER_ID && t.remoteId.toString() == a.remoteMalId)
                }
            }

            if (airingItems.isEmpty()) return@mapNotNull null

            val next = airingItems
                .firstOrNull { it.remoteAiringAt > now }
                ?: return@mapNotNull null

            AnimeUpdate(animeId) {
                nextUpdate = next.remoteAiringAt
                nextEpisodeAiring = next.remoteAiringEp.toDouble()
            }
        }

        updateAnime.awaitAll(updates)
    }

    companion object {
        const val PROGRESS = "AiringUpdateProgress"
        const val TAG = "AiringUpdate"
        private const val WORK_NAME_AUTO = "AiringUpdate-auto"
        private const val WORK_NAME_MANUAL = "AiringUpdate-manual"
        private const val CALENDAR_PROGRESS = AiringService.PAGE_LIMIT
        private const val MAPPING_PROGRESS = CALENDAR_PROGRESS + AiringService.ID_MAPPING_PAGE_LIMIT
        private const val NON_CALENDAR_PROGRESS = MAPPING_PROGRESS + AiringService.PAGE_LIMIT

        fun setupTask(
            context: Context,
            prefInterval: Int? = null,
        ) {
            val preferences = context.appGraph.airingPreferences
            val interval = prefInterval ?: preferences.autoUpdateInterval.get()

            if (interval > 0) {
                val restrictions = preferences.autoUpdateDeviceRestrictions.get()
                val networkType = if (DEVICE_NETWORK_NOT_METERED in restrictions) {
                    NetworkType.UNMETERED
                } else {
                    NetworkType.CONNECTED
                }
                val networkRequest = NetworkRequest.Builder().apply {
                    removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    if (DEVICE_ONLY_ON_WIFI in restrictions) {
                        addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    }
                    if (DEVICE_NETWORK_NOT_METERED in restrictions) {
                        addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    }
                }
                    .build()
                val constraints = Constraints.Builder()
                    // 'networkRequest' only applies to Android 9+, otherwise 'networkType' is used
                    .setRequiredNetworkRequest(networkRequest, networkType)
                    .setRequiresCharging(DEVICE_CHARGING in restrictions)
                    .setRequiresBatteryNotLow(true)
                    .build()

                val request = PeriodicWorkRequestBuilder<AiringUpdateWorker>(
                    interval.toLong(),
                    TimeUnit.DAYS,
                    10,
                    TimeUnit.MINUTES,
                )
                    .addTag(TAG)
                    .addTag(WORK_NAME_AUTO)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.MINUTES)
                    .build()

                context.workManager.enqueueUniquePeriodicWork(
                    WORK_NAME_AUTO,
                    ExistingPeriodicWorkPolicy.UPDATE,
                    request,
                )
            } else {
                context.workManager.cancelUniqueWork(WORK_NAME_AUTO)
            }
        }

        suspend fun startNow(
            workManager: WorkManager,
        ): Boolean {
            if (workManager.isRunning(TAG)) {
                return false
            }

            val request = OneTimeWorkRequestBuilder<AiringUpdateWorker>()
                .addTag(TAG)
                .addTag(WORK_NAME_MANUAL)
                .build()

            workManager.enqueueUniqueWork(WORK_NAME_MANUAL, ExistingWorkPolicy.KEEP, request)

            return true
        }

        suspend fun stop(context: Context) {
            val wm = context.workManager
            val workQuery = WorkQuery.Builder.fromTags(listOf(TAG))
                .addStates(listOf(WorkInfo.State.RUNNING))
                .build()
            wm.getWorkInfosFlow(workQuery).first()
                // Should only return one work but just in case
                .forEach {
                    wm.cancelWorkById(it.id)

                    // Re-enqueue cancelled scheduled work
                    if (it.tags.contains(WORK_NAME_AUTO)) {
                        setupTask(context)
                    }
                }
        }
    }
}

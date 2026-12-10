package eu.kanade.tachiyomi.data.download

import android.content.Context
import android.util.AtomicFile
import androidx.core.net.toUri
import androidx.core.util.writeBytes
import com.hippo.unifile.UniFile
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.util.storage.size
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Contextual
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import mihon.core.metro.AppCoroutineScope
import tachiyomi.core.common.storage.extension
import tachiyomi.core.common.storage.nameWithoutExtension
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.model.Anime
import tachiyomi.domain.episode.model.Episode
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.domain.storage.service.StorageManager
import java.io.File
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Cache where we dump the downloads directory from the filesystem. This class is needed because
 * directory checking is expensive and it slows down the app. The cache is invalidated by the time
 * defined in [renewInterval] as we don't have any control over the filesystem and the user can
 * delete the folders at any time without the app noticing.
 */
@Inject
@SingleIn(AppScope::class)
class DownloadCache(
    @AppCoroutineScope private val scope: CoroutineScope,
    private val context: Context,
    private val provider: DownloadProvider,
    private val sourceManager: SourceManager,
    private val storageManager: StorageManager,
) {

    private val _changes: Channel<Unit> = Channel(Channel.UNLIMITED)
    val changes = _changes.receiveAsFlow()
        .onStart { emit(Unit) }
        .shareIn(scope, SharingStarted.Lazily, 1)

    /**
     * The interval after which this cache should be invalidated. 1 hour shouldn't cause major
     * issues, as the cache is only used for UI feedback.
     */
    private val renewInterval = 1.hours.inWholeMilliseconds

    /**
     * The last time the cache was refreshed.
     */
    private var lastRenew = 0L
    private var renewalJob: Job? = null
    private val initJob: Job

    private val _isInitializing = MutableStateFlow(false)
    val isInitializing = _isInitializing
        .debounce(1.seconds) // Don't notify if it finishes quickly enough
        .stateIn(scope, SharingStarted.WhileSubscribed(), false)

    private val diskCacheFile: AtomicFile
        get() = AtomicFile(File(context.cacheDir, "dl_index_cache_v3"))

    private val protoBuf = ProtoBuf {
        serializersModule = SerializersModule {
            // Registered as non-null, but decodes an unresolvable uri to null so only that dir is dropped
            @Suppress("UNCHECKED_CAST")
            contextual(UniFile::class, UniFileAsStringSerializer(context) as KSerializer<UniFile>)
        }
    }

    private val rootDownloadsDirMutex = Mutex()

    @Volatile
    private var rootDownloadsDir = RootDirectory(null)

    init {
        // Attempt to read cache file
        initJob = scope.launch(Dispatchers.IO) {
            rootDownloadsDirMutex.withLock {
                try {
                    if (diskCacheFile.baseFile.exists()) {
                        val diskCache = diskCacheFile.openRead().use {
                            protoBuf.decodeFromByteArray<RootDirectory>(it.readBytes())
                        }
                        rootDownloadsDir = diskCache
                        lastRenew = System.currentTimeMillis()
                    }
                } catch (e: Throwable) {
                    logcat(LogPriority.ERROR, e) { "Failed to initialize from disk cache" }
                    diskCacheFile.delete()
                }
            }
        }

        storageManager.changes
            .onEach { invalidateCache() }
            .launchIn(scope)
    }

    /**
     * Returns the ids of the downloaded episodes among the given episodes of one anime.
     *
     * @param episodes the episodes to query, all of the same anime.
     * @param animeTitle the title of the anime to query.
     * @param sourceId the id of the source of the episodes.
     */
    fun getDownloadedEpisodeIds(episodes: List<Episode>, animeTitle: String, sourceId: Long): Set<Long> {
        renewCache()

        val animeDir = rootDownloadsDir.sourceDirs[sourceId]?.animeDirs?.get(provider.getAnimeDirName(animeTitle))
        if (animeDir == null || animeDir.episodeDirs.isEmpty()) return emptySet()

        return episodes
            .filter { episode ->
                provider.getValidEpisodeDirNames(episode.name, episode.scanlator, episode.url)
                    .any { it in animeDir.episodeDirs }
            }
            .mapTo(HashSet()) { it.id }
    }

    /**
     * Returns true if the episode is downloaded.
     *
     * @param episodeName the name of the episode to query.
     * @param episodeScanlator scanlator of the episode to query
     * @param episodeUrl the url of the chapter to query
     * @param animeTitle the title of the anime to query.
     * @param sourceId the id of the source of the episode.
     */
    fun isEpisodeDownloaded(
        episodeName: String,
        episodeScanlator: String?,
        episodeUrl: String,
        animeTitle: String,
        sourceId: Long,
    ): Boolean {
        renewCache()

        val sourceDir = rootDownloadsDir.sourceDirs[sourceId]
        if (sourceDir != null) {
            val animeDir = sourceDir.animeDirs[provider.getAnimeDirName(animeTitle)]
            if (animeDir != null) {
                return provider.getValidEpisodeDirNames(
                    episodeName,
                    episodeScanlator,
                    episodeUrl,
                ).any { it in animeDir.episodeDirs }
            }
        }
        return false
    }

    /**
     * Returns the amount of downloaded episodes.
     */
    fun getTotalDownloadCount(): Int {
        renewCache()

        // The disk index stores a folder shared by several ids once per id
        return rootDownloadsDir.sourceDirs.values.distinctBy { it.dir?.uri }.sumOf { sourceDir ->
            sourceDir.animeDirs.values.sumOf { animeDir ->
                animeDir.episodeDirs.size
            }
        }
    }

    /**
     * Returns the amount of downloaded episodes for an anime.
     *
     * @param anime the anime to check.
     */
    fun getDownloadCount(anime: Anime): Int {
        renewCache()

        val sourceDir = rootDownloadsDir.sourceDirs[anime.source]
        if (sourceDir != null) {
            // AM (CUSTOM_INFORMATION) -->
            val animeDir = sourceDir.animeDirs[provider.getAnimeDirName(anime.ogTitle)]
            // <-- AM (CUSTOM_INFORMATION)
            if (animeDir != null) {
                return animeDir.episodeDirs.size
            }
        }
        return 0
    }

    // AM (STORAGE_SCREEN) -->

    /**
     * Returns the total size of downloaded episodes.
     */
    fun getTotalDownloadSize(): Long {
        renewCache()

        return rootDownloadsDir.sourceDirs.values.sumOf { sourceDir ->
            sourceDir.dir?.size() ?: 0L
        }
    }

    /**
     * Returns the total size of downloaded episodes for an anime.
     *
     * @param anime the anime to check.
     */
    fun getDownloadSize(anime: Anime): Long {
        renewCache()

        return rootDownloadsDir.sourceDirs[anime.source]?.animeDirs?.get(
            provider.getAnimeDirName(
                // AM (CUSTOM_INFORMATION) -->
                anime.ogTitle,
                // <-- AM (CUSTOM_INFORMATION)
            ),
        )?.dir?.size() ?: 0
    }
    // <-- AM (STORAGE_SCREEN)

    /**
     * Returns the amount of downloaded episodes for each of the given anime, keyed by anime id.
     *
     * @param anime the anime to check.
     */
    fun getDownloadCounts(anime: List<Anime>): Map<Long, Int> {
        renewCache()

        val sourceDirs = rootDownloadsDir.sourceDirs
        return anime.associate {
            val animeDirs = sourceDirs[it.source]?.animeDirs
            // Building the directory name is the costly part, so it's skipped for sources without downloads
            val animeDir = if (animeDirs.isNullOrEmpty()) {
                null
            } else {
                animeDirs[provider.getAnimeDirName(it.title)]
            }
            it.id to (animeDir?.episodeDirs?.size ?: 0)
        }
    }

    /**
     * Adds an episode that has just been download to this cache.
     *
     * @param episodeDirName the downloaded episodes's directory name.
     * @param animeUniFile the directory of the anime.
     * @param anime the anime of the episode.
     */
    suspend fun addEpisode(episodeDirName: String, animeUniFile: UniFile, anime: Anime) {
        rootDownloadsDirMutex.withLock {
            // Retrieve the cached source directory or cache a new one
            var sourceDir = rootDownloadsDir.sourceDirs[anime.source]
            if (sourceDir == null) {
                val source = sourceManager.get(anime.source) ?: return
                val sourceUniFile = provider.findSourceDir(source) ?: return
                sourceDir = SourceDirectory(sourceUniFile)
                rootDownloadsDir.sourceDirs += anime.source to sourceDir
            }

            // Retrieve the cached anime directory or cache a new one
            // AM (CUSTOM_INFORMATION) -->
            val animeDirName = provider.getAnimeDirName(anime.ogTitle)
            // <-- AM (CUSTOM_INFORMATION)
            var animeDir = sourceDir.animeDirs[animeDirName]
            if (animeDir == null) {
                animeDir = AnimeDirectory(animeUniFile)
                sourceDir.animeDirs += animeDirName to animeDir
            }

            // Save the episode directory
            animeDir.episodeDirs += episodeDirName
        }

        notifyChanges()
    }

    /**
     * Removes an episode that has been deleted from this cache.
     *
     * @param episode the episode to remove.
     * @param anime the anime of the episode.
     */
    suspend fun removeEpisode(episode: Episode, anime: Anime) {
        rootDownloadsDirMutex.withLock {
            val sourceDir = rootDownloadsDir.sourceDirs[anime.source] ?: return
            // AM (CUSTOM_INFORMATION) -->
            val animeDir = sourceDir.animeDirs[provider.getAnimeDirName(anime.ogTitle)] ?: return
            // <-- AM (CUSTOM_INFORMATION)
            animeDir.episodeDirs -=
                provider.getValidEpisodeDirNames(episode.name, episode.scanlator, episode.url).toSet()
        }

        notifyChanges()
    }

    /**
     * Removes a list of episodes that have been deleted from this cache.
     *
     * @param episodes the list of episode to remove.
     * @param anime the anime of the episode.
     */
    suspend fun removeEpisodes(episodes: List<Episode>, anime: Anime) {
        rootDownloadsDirMutex.withLock {
            val sourceDir = rootDownloadsDir.sourceDirs[anime.source] ?: return
            // AM (CUSTOM_INFORMATION) -->
            val animeDir = sourceDir.animeDirs[provider.getAnimeDirName(anime.ogTitle)] ?: return
            // <-- AM (CUSTOM_INFORMATION)
            animeDir.episodeDirs -= episodes
                .flatMap { provider.getValidEpisodeDirNames(it.name, it.scanlator, it.url) }
                .toSet()
        }

        notifyChanges()
    }

    /**
     * Removes an anime that has been deleted from this cache.
     *
     * @param anime the anime to remove.
     */
    suspend fun removeAnime(anime: Anime) {
        rootDownloadsDirMutex.withLock {
            val sourceDir = rootDownloadsDir.sourceDirs[anime.source] ?: return
            // AM (CUSTOM_INFORMATION) -->
            val animeDirName = provider.getAnimeDirName(anime.ogTitle)
            // <-- AM (CUSTOM_INFORMATION)
            if (sourceDir.animeDirs.containsKey(animeDirName)) {
                sourceDir.animeDirs -= animeDirName
            }
        }

        notifyChanges()
    }

    /**
     * Renames an anime in this cache.
     *
     * @param anime the anime being renamed.
     * @param animeUniFile the anime's new directory.
     * @param newTitle the anime's new title.
     */
    suspend fun renameAnime(anime: Anime, animeUniFile: UniFile, newTitle: String) {
        rootDownloadsDirMutex.withLock {
            val sourceDir = rootDownloadsDir.sourceDirs[anime.source] ?: return
            // AM (CUSTOM_INFORMATION) -->
            val oldAnimeDirName = provider.getAnimeDirName(anime.ogTitle)
            // <-- AM (CUSTOM_INFORMATION)
            var oldEpisodeDirs: Set<String>? = null
            // Save the old name's cached episode dirs
            if (sourceDir.animeDirs.containsKey(oldAnimeDirName)) {
                oldEpisodeDirs = sourceDir.animeDirs[oldAnimeDirName]?.episodeDirs
                sourceDir.animeDirs -= oldAnimeDirName
            }

            // Retrieve/create the cached anime directory for new name
            val newAnimeDirName = provider.getAnimeDirName(newTitle)
            var animeDir = sourceDir.animeDirs[newAnimeDirName]
            if (animeDir == null) {
                animeDir = AnimeDirectory(animeUniFile)
                sourceDir.animeDirs += newAnimeDirName to animeDir
            }

            // Add the old episodes to new name's cache
            if (!oldEpisodeDirs.isNullOrEmpty()) {
                animeDir.episodeDirs += oldEpisodeDirs
            }
        }

        notifyChanges()
    }

    suspend fun removeSource(source: AnimeSource) {
        rootDownloadsDirMutex.withLock {
            rootDownloadsDir.sourceDirs -= source.id
        }

        notifyChanges()
    }

    fun invalidateCache() {
        lastRenew = 0L
        renewalJob?.cancel()
        renewCache(deleteDiskCache = true)
    }

    /**
     * Renews the downloads cache.
     */
    private fun renewCache(deleteDiskCache: Boolean = false) {
        // Avoid renewing cache if in the process nor too often
        if (lastRenew + renewInterval >= System.currentTimeMillis() || renewalJob?.isActive == true) {
            return
        }

        renewalJob = scope.launch(Dispatchers.IO) {
            // The disk index is older than this scan and would replace it if read afterwards
            initJob.join()
            if (deleteDiskCache) diskCacheFile.delete()

            if (lastRenew == 0L) {
                _isInitializing.emit(true)
            }

            // Try to wait until extensions and sources have loaded
            var sources = emptyList<AnimeSource>()
            withTimeoutOrNull(30.seconds) {
                sources = getSources()
            }

            // A stored stub can share its name with an installed source, so a folder can belong to several ids
            val sourceIdsByDirName = sources.groupBy({ provider.getSourceDirName(it).lowercase() }, { it.id })

            rootDownloadsDirMutex.withLock {
                val updatedRootDir = RootDirectory(storageManager.getDownloadsDirectory())

                updatedRootDir.sourceDirs = updatedRootDir.dir?.listFiles().orEmpty()
                    .filter { it.isDirectory && !it.name.isNullOrBlank() }
                    .flatMap { dir ->
                        val sourceDir = SourceDirectory(dir)
                        sourceIdsByDirName[dir.name!!.lowercase()].orEmpty().map { it to sourceDir }
                    }
                    .toMap()

                updatedRootDir.sourceDirs.values.distinct().map { sourceDir ->
                    async {
                        sourceDir.animeDirs = sourceDir.dir?.listFiles().orEmpty()
                            .filter { it.isDirectory && !it.name.isNullOrBlank() }
                            .associate { it.name!! to AnimeDirectory(it) }

                        sourceDir.animeDirs.values.forEach { animeDir ->
                            val episodeDirs = animeDir.dir?.listFiles().orEmpty()
                                .mapNotNull {
                                    when {
                                        // Ignore incomplete downloads
                                        it.name?.endsWith(Downloader.TMP_DIR_SUFFIX) == true -> null
                                        // Folder of videos
                                        it.isDirectory -> it.name
                                        // AY -->
                                        // MP4 files
                                        it.isFile && it.extension == "mp4" -> it.nameWithoutExtension
                                        // MKV files
                                        it.isFile && it.extension == "mkv" -> it.nameWithoutExtension
                                        // <-- AY
                                        // Anything else is irrelevant
                                        else -> null
                                    }
                                }
                                .toSet()

                            animeDir.episodeDirs = episodeDirs
                        }
                    }
                }
                    .awaitAll()

                rootDownloadsDir = updatedRootDir
            }

            _isInitializing.emit(false)
        }.also {
            it.invokeOnCompletion(onCancelling = true) { exception ->
                if (exception != null && exception !is CancellationException) {
                    logcat(LogPriority.ERROR, exception) { "DownloadCache: failed to create cache" }
                }
                // A cancelled renewal (e.g. from invalidateCache) must not hold off the one replacing it
                if (exception !is CancellationException) lastRenew = System.currentTimeMillis()
                notifyChanges()
            }
        }

        // Mainly to notify the indexing notifier UI
        notifyChanges()
    }

    private suspend fun getSources(): List<AnimeSource> {
        return sourceManager.getAll() + sourceManager.getStubSources()
    }

    private fun notifyChanges() {
        _changes.trySend(Unit)
        updateDiskCache()
    }

    private var updateDiskCacheJob: Job? = null
    private fun updateDiskCache() {
        updateDiskCacheJob?.cancel()
        updateDiskCacheJob = scope.launch(Dispatchers.IO) {
            delay(1.seconds)
            val bytes = rootDownloadsDirMutex.withLock {
                protoBuf.encodeToByteArray(rootDownloadsDir)
            }
            ensureActive()
            try {
                diskCacheFile.writeBytes(bytes)
            } catch (e: Throwable) {
                logcat(
                    priority = LogPriority.ERROR,
                    throwable = e,
                    message = { "Failed to write disk cache file" },
                )
            }
        }
    }
}

/**
 * Class to store the files under the root downloads directory.
 */
@Serializable
private class RootDirectory(
    @Contextual
    val dir: UniFile?,
    @Volatile
    var sourceDirs: Map<Long, SourceDirectory> = mapOf(),
)

/**
 * Class to store the files under a source directory.
 */
@Serializable
private class SourceDirectory(
    @Contextual
    val dir: UniFile?,
    @Volatile
    var animeDirs: Map<String, AnimeDirectory> = mapOf(),
)

/**
 * Class to store the files under an anime directory.
 */
@Serializable
private class AnimeDirectory(
    @Contextual
    val dir: UniFile?,
    // Replaced rather than changed in place, so the lock-free lookups always read a consistent set
    @Volatile
    var episodeDirs: Set<String> = emptySet(),
)

private class UniFileAsStringSerializer(private val context: Context) : KSerializer<UniFile?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("UniFile", PrimitiveKind.STRING)

    // Null fields are skipped by ProtoBuf before reaching this serializer
    override fun serialize(encoder: Encoder, value: UniFile?) {
        encoder.encodeString(value!!.uri.toString())
    }

    override fun deserialize(decoder: Decoder): UniFile? {
        return UniFile.fromUri(context, decoder.decodeString().toUri())
    }
}

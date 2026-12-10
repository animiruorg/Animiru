package mihon.core.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data class DeepLinkRoute(val query: String) : NavKey

@Serializable
data class WebViewRoute(
    val url: String,
    val initialTitle: String? = null,
    val sourceId: Long? = null,
) : NavKey

@Serializable
data class AnimeNotesRoute(val animeId: Long) : NavKey

@Serializable
data class AnimeRoute(
    val animeId: Long,
    val fromSource: Boolean = false,
) : NavKey

@Serializable
data class TrackInfoDialogRoute(
    val animeId: Long,
    val animeTitle: String,
    // AM -->
    val isSeason: Boolean,
    // <-- AM
    val sourceId: Long,
) : NavKey

@Serializable
data class GlobalSearchRoute(
    val searchQuery: String = "",
    val extensionFilter: String? = null,
) : NavKey

@Serializable
data object UpcomingRoute : NavKey

@Serializable
data class BrowseSourceRoute(
    val sourceId: Long,
    val listingQuery: String?,
) : NavKey

@Serializable
data class ExtensionDetailsRoute(val pkgName: String) : NavKey

@Serializable
data object ExtensionFilterRoute : NavKey

@Serializable
data class MigrateAnimeRoute(val sourceId: Long) : NavKey

@Serializable
data class MigrateSearchRoute(val animeId: Long) : NavKey

@Serializable
data class MigrateSourceSearchRoute(
    val currentAnimeId: Long,
    val sourceId: Long,
    val query: String?,
) : NavKey

@Serializable
data class MigrationConfigRoute(val animeIds: Collection<Long>) : NavKey {
    constructor(animeId: Long) : this(listOf(animeId))
}

@Serializable
data class MigrationListRoute(
    val animeIds: Collection<Long>,
    val extraSearchQuery: String?,
) : NavKey

@Serializable
data object SourcesFilterRoute : NavKey

@Serializable
data class SourcePreferencesRoute(val sourceId: Long) : NavKey

@Serializable
data object CategoryRoute : NavKey

@Serializable
data object DownloadQueueRoute : NavKey

@Serializable
data class NewUpdateRoute(
    val versionName: String,
    val changelogInfo: String,
    val releaseLink: String,
    val downloadLink: String,
) : NavKey

@Serializable
data object OnboardingRoute : NavKey

@Serializable
data object StatsRoute : NavKey

@Serializable
data object AboutRoute : NavKey

@Serializable
data object AppLanguageRoute : NavKey

@Serializable
data object BackupSchemaRoute : NavKey {
    const val TITLE = "Backup file schema"
}

@Serializable
data object ClearDatabaseRoute : NavKey

@Serializable
data object CreateBackupRoute : NavKey

@Serializable
data object DebugInfoRoute : NavKey

@Serializable
data object ExtensionStoresRoute : NavKey

@Serializable
data object OpenSourceLicensesRoute : NavKey

@Serializable
data class RestoreBackupRoute(val uri: String) : NavKey

@Serializable
data class SettingsSearchRoute(
    // AM -->
    val isPlayer: Boolean,
    // <-- AM
) : NavKey

@Serializable
data object WorkerInfoRoute : NavKey {
    const val TITLE = "Worker info"
}

// AM -->
@Serializable
data class AnimeRelationRoute(val animeId: Long) : NavKey

@Serializable
data class CodeEditRoute(val filePath: String) : NavKey

@Serializable
data object DiscordLoginRoute : NavKey

@Serializable
data class EpisodeOptionsDialogRoute(
    val useExternalDownloader: Boolean,
    val episodeTitle: String,
    val episodeId: Long,
    val animeId: Long,
    val sourceId: Long,
) : NavKey

@Serializable
data object MigrateSourceRoute : NavKey

@Serializable
data class MigrateSeasonSelectRoute(
    val fromId: Long,
    val toId: Long,
    val isFromList: Boolean = false,
) : NavKey

@Serializable
data object PlayerSettingsCustomButtonRoute : NavKey

@Serializable
data object PlayerSettingsEditorRoute : NavKey

@Serializable
data object StorageRoute : NavKey
// <-- AM

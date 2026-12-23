package mihon.core.migration.migrations

import android.content.Context
import animiru.data.airing.AiringUpdateWorker
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.library.service.LibraryPreferences.Companion.ANIME_AIRED_EP

@Inject
@ContributesIntoSet(AppScope::class)
class AiringUpdateMigration(
    private val context: Context,
    private val preferenceStore: PreferenceStore,
    private val libraryPreferences: LibraryPreferences,
) : Migration {
    override val version: Float = 160f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean = withContext(Dispatchers.IO) {
        preferenceStore.getEnum("pref_filter_library_interval_custom", TriState.DISABLED).delete()

        libraryPreferences.autoUpdateAnimeRestrictions.getAndSet {
            it.minus("anime_outside_release_period").plus(ANIME_AIRED_EP)
        }

        AiringUpdateWorker.setupTask(context)

        return@withContext true
    }
}

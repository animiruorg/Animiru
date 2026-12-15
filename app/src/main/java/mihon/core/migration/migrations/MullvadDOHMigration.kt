package mihon.core.migration.migrations

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoSet
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.network.NetworkPreferences
import mihon.core.migration.Migration
import mihon.core.migration.MigrationContext

@Inject
@ContributesIntoSet(AppScope::class)
class MullvadDOHMigration(
    private val context: Context,
    private val networkPreferences: NetworkPreferences,
) : Migration {
    override val version = 159f

    override suspend fun invoke(migrationContext: MigrationContext): Boolean {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)

        val doh = prefs.getInt(
            networkPreferences.dohProvider.key(),
            0,
        )
        if (doh == 9) {
            prefs.edit {
                remove(networkPreferences.dohProvider.key())
            }
        }

        return true
    }
}

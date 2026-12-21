// AM -->
package eu.kanade.presentation.more.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import animiru.data.airing.AiringUpdateWorker
import eu.kanade.presentation.more.settings.Preference
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_CHARGING
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_NETWORK_NOT_METERED
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

@Serializable
data object SettingsAiringScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AMMR.strings.pref_airing_header

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current

        val graph = remember { context.appGraph }
        val airingPreferences = remember { graph.airingPreferences }
        val autoUpdateIntervalPref = airingPreferences.autoUpdateInterval
        val autoUpdateInterval by autoUpdateIntervalPref.collectAsState()

        return listOf(
            Preference.PreferenceItem.ListPreference(
                preference = airingPreferences.autoUpdateInterval,
                entries = mapOf(
                    0 to stringResource(MR.strings.update_never),
                ) +
                    (1..7).associateWith {
                        pluralStringResource(
                            AMMR.plurals.airing_pref_updates,
                            it,
                            it,
                        )
                    },
                title = stringResource(MR.strings.pref_library_update_interval),
                onValueChanged = {
                    AiringUpdateWorker.setupTask(context, it)
                    true
                },
            ),
            Preference.PreferenceItem.MultiSelectListPreference(
                preference = airingPreferences.autoUpdateDeviceRestrictions,
                entries = mapOf(
                    DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.connected_to_wifi),
                    DEVICE_NETWORK_NOT_METERED to stringResource(MR.strings.network_not_metered),
                    DEVICE_CHARGING to stringResource(MR.strings.charging),
                ),
                title = stringResource(MR.strings.pref_library_update_restriction),
                subtitle = stringResource(MR.strings.restrictions),
                visible = autoUpdateInterval > 0,
                onValueChanged = {
                    // Post to event looper to allow the preference to be updated.
                    ContextCompat.getMainExecutor(context).execute {
                        AiringUpdateWorker.setupTask(context)
                    }
                    true
                },
            ),
        )
    }
}
// <-- AM

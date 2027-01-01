package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.SearchableSettings
import kotlinx.serialization.Serializable
import mihon.app.di.appGraph
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Serializable
object PlayerSettingsAdvancedScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = AYMR.strings.pref_player_advanced

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val advancedPlayerPreferences = remember { context.appGraph.advancedPlayerPreferences }
        val scope = rememberCoroutineScope()

        val enableUserFiles = advancedPlayerPreferences.mpvUserFiles
        val mpvConf = advancedPlayerPreferences.mpvConf
        val mpvInput = advancedPlayerPreferences.mpvInput

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = enableUserFiles,
                title = stringResource(AYMR.strings.pref_mpv_user_files),
                subtitle = stringResource(AYMR.strings.pref_mpv_user_files_summary),
            ),
            Preference.PreferenceItem.MPVConfPreference(
                preference = mpvConf,
                scope = scope,
                context = context,
                fileName = "mpv.conf",
                title = stringResource(AYMR.strings.pref_mpv_conf),
            ),
            Preference.PreferenceItem.MPVConfPreference(
                preference = mpvInput,
                scope = scope,
                context = context,
                fileName = "input.conf",
                title = stringResource(AYMR.strings.pref_mpv_input),
            ),
        )
    }
}

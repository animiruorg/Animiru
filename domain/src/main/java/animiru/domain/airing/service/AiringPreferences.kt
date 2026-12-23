package animiru.domain.airing.service

import animiru.domain.airing.model.AniListTitle
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum

@Inject
@SingleIn(AppScope::class)
class AiringPreferences(
    preferenceStore: PreferenceStore,
) {
    val autoUpdateInterval: Preference<Int> = preferenceStore.getInt(
        "pref_airing_update_interval",
        5,
    )

    val autoUpdateDeviceRestrictions: Preference<Set<String>> = preferenceStore.getStringSet(
        "airing_update_restriction",
        setOf(),
    )

    val libraryOnly: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_airing_library_only",
        false,
    )

    val hideAired: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_airing_hide_aired",
        false,
    )

    val displayAdult: Preference<Boolean> = preferenceStore.getBoolean(
        "pref_airing_show_adult",
        false,
    )

    val prefTypes: Preference<Set<String>> = preferenceStore.getStringSet(
        "pref_airing_types",
        setOf(
            "TV",
            "TV Short",
            "Movie",
            "Special",
            "OVA",
            "ONA",
            "Other",
        ),
    )

    val displayTitlePref: Preference<AniListTitle> = preferenceStore.getEnum(
        "pref_airing_title_pref",
        AniListTitle.English,
    )
}

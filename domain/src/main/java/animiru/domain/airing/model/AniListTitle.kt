package animiru.domain.airing.model

import dev.icerock.moko.resources.StringResource
import tachiyomi.i18n.animiru.AMMR

enum class AniListTitle(val stringRes: StringResource) {
    English(AMMR.strings.anilist_english),
    Romaji(AMMR.strings.anilist_romaji),
    Native(AMMR.strings.anilist_native),
}

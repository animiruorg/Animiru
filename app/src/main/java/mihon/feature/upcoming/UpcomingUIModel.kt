package mihon.feature.upcoming

import kotlinx.datetime.LocalDate
import tachiyomi.domain.anime.model.Anime

sealed interface UpcomingUIModel {
    val key: String

    data class Header(val date: LocalDate, val animeCount: Int) : UpcomingUIModel {
        override val key: String get() = "upcoming-header-$date"
    }

    data class Item(val anime: Anime) : UpcomingUIModel {
        override val key: String get() = "upcoming-${anime.id}"
    }
}

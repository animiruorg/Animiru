package animiru.feature.airing

import animiru.domain.airing.model.AiringItem
import kotlinx.datetime.LocalDate

sealed interface AiringUIModel {
    val key: String

    data class Header(val date: LocalDate, val airingCount: Int) : AiringUIModel {
        override val key: String get() = "airing-header-$date"
    }

    data class Item(val airing: AiringItem) : AiringUIModel {
        override val key: String get() = "airing-${airing.remoteId}-${airing.remoteAiringAt}-${airing.remoteAiringEp}"
    }
}

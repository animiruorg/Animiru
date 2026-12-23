package animiru.feature.airing.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import animiru.domain.airing.model.AiringItem
import eu.kanade.presentation.anime.components.AnimeCover
import eu.kanade.tachiyomi.util.lang.toTimestampString
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.LocalLibrary
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.roundedfilled.Star
import tachiyomi.domain.anime.model.asAnimeCover
import tachiyomi.i18n.animiru.AMMR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha
import java.time.format.DateTimeFormatter
import kotlin.time.Instant

private val AiringItemHeight = 96.dp
private val ratingIconId = "rating_inline_icon"

@Composable
fun AiringRowItem(
    airing: AiringItem,
    timeFormatter: DateTimeFormatter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .height(AiringItemHeight)
            .padding(
                horizontal = MaterialTheme.padding.medium,
                vertical = MaterialTheme.padding.small,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.medium),
    ) {
        AnimeCover.Book(
            modifier = Modifier.fillMaxHeight(),
            data = airing.anime?.asAnimeCover() ?: airing.remoteCover,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = airing.remoteTitle,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )

            if (airing.remoteType != null || airing.remoteRating != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (airing.remoteRating != null) {
                        val textStyle = MaterialTheme.typography.bodyMedium
                        val inlineContent = mapOf(
                            ratingIconId to InlineTextContent(
                                placeholder = Placeholder(
                                    width = textStyle.fontSize,
                                    height = textStyle.fontSize,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center,
                                ),
                            ) {
                                Icon(
                                    imageVector = MaterialSymbols.RoundedFilled.Star,
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            },
                        )

                        val ratingText = buildAnnotatedString {
                            appendInlineContent(ratingIconId, "[rating]")
                            append(" ${airing.remoteRating}")
                        }

                        Text(
                            text = ratingText,
                            inlineContent = inlineContent,
                            modifier = Modifier.secondaryItemAlpha(),
                            style = textStyle,
                        )
                    }

                    if (airing.remoteType != null) {
                        Text(
                            text = airing.remoteType,
                            modifier = Modifier.secondaryItemAlpha(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            val airingAt = remember(timeFormatter, airing.remoteAiringAt) {
                airing.remoteAiringAt.toTimestampString(timeFormatter)
            }

            Text(
                text = if (airing.remoteEpisodes != null) {
                    stringResource(
                        AMMR.strings.airing_item_airing_at_total,
                        airing.remoteAiringEp,
                        airing.remoteEpisodes,
                        airingAt,
                    )
                } else {
                    stringResource(
                        AMMR.strings.airing_item_airing_at,
                        airing.remoteAiringEp,
                        airingAt,
                    )
                },
                modifier = Modifier.secondaryItemAlpha(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Column(
            modifier = Modifier.fillMaxHeight().padding(vertical = MaterialTheme.padding.small),
            verticalArrangement = Arrangement.Top,
        ) {
            if (airing.anime == null) {
                Icon(MaterialSymbols.Rounded.Search, null)
            } else {
                Icon(MaterialSymbols.Rounded.LocalLibrary, null)
            }
        }
    }
}

@Preview
@Composable
private fun AiringItemPreview() {
    val item = AiringItem(
        anime = null,
        remoteId = "21",
        remoteTitle = "One Piece",
        remoteCover = "https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx21-ELSYx3yMPcKM.jpg",
        remoteAiringAt = Instant.fromEpochSeconds(1798985760L),
        remoteAiringEp = 1181L,
        remoteEpisodes = null,
        remoteType = "TV",
        remoteRating = 8.7,
        isAdult = false,
    )

    val locale = LocalLocale.current
    val formatter = DateTimeFormatter.ofPattern("HH:mm", locale.platformLocale)

    AiringRowItem(
        airing = item,
        timeFormatter = formatter,
        onClick = { },
    )
}

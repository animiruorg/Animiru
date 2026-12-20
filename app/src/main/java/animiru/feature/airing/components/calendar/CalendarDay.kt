package animiru.feature.airing.components.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import kotlin.time.Clock

private const val MAX_EVENTS = 3

@Composable
fun CalendarDay(
    selected: Boolean,
    date: LocalDate,
    events: Int,
    onDayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }

    Box(
        modifier = modifier
            .then(
                if (today == date || selected) {
                    Modifier.border(
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        ),
                        shape = CircleShape,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape = CircleShape)
            .clickable(onClick = onDayClick)
            .circleLayout(),
        contentAlignment = Alignment.Center,
    ) {
        if (events > 0) {
            Text(
                text = events.toString(),
                fontSize = 8.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.graphicsLayer {
                    this.translationX = 12.dp.toPx()
                    this.translationY = (-10).dp.toPx()
                },
            )
        }
        Text(
            text = date.day.toString(),
            textAlign = TextAlign.Center,
            fontSize = 16.sp,
            color = if (date < today) {
                MaterialTheme.colorScheme.onBackground.copy(alpha = DISABLED_ALPHA)
            } else {
                MaterialTheme.colorScheme.onBackground
            },
            fontWeight = FontWeight.SemiBold,
        )
        Row(Modifier.offset(y = 12.dp)) {
            val size = events.coerceAtMost(MAX_EVENTS)
            for (index in 0 until size) {
                CalendarIndicator(
                    index = index,
                    size = 56.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private fun Modifier.circleLayout() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)

    val currentHeight = placeable.height
    val currentWidth = placeable.width
    val newDiameter = maxOf(currentHeight, currentWidth)

    layout(newDiameter, newDiameter) {
        placeable.placeRelative(
            x = (newDiameter - currentWidth) / 2,
            y = (newDiameter - currentHeight) / 2,
        )
    }
}

@Preview
@Composable
private fun CalendarDayPreview() {
    val date = LocalDate(2026, 12, 19)
    CalendarDay(
        selected = true,
        date = date,
        events = 23,
        onDayClick = { },
        modifier = Modifier.size(50.dp),
    )
}

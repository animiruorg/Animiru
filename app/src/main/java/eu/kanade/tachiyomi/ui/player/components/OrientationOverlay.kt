package eu.kanade.tachiyomi.ui.player.components

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
fun OrientationOverlay(orientation: Int?) {
    val activity = LocalActivity.current ?: throw Exception("No activity?")

    LaunchedEffect(orientation) {
        if (orientation != null) {
            activity.requestedOrientation = orientation
        }
    }
}

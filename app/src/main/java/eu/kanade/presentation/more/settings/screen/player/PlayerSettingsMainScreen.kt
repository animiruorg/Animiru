package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.navigation3.runtime.NavKey
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceScreen
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import kotlinx.serialization.Serializable
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.Navigator
import mihon.core.navigation.PlayerSettingsCustomButtonRoute
import mihon.core.navigation.PlayerSettingsEditorRoute
import mihon.core.navigation.SettingsSearchRoute
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.rounded.Code
import mihon.icons.materialsymbols.rounded.EditNote
import mihon.icons.materialsymbols.rounded.Gesture
import mihon.icons.materialsymbols.rounded.Memory
import mihon.icons.materialsymbols.rounded.MusicNote
import mihon.icons.materialsymbols.rounded.PlayCircle
import mihon.icons.materialsymbols.rounded.Search
import mihon.icons.materialsymbols.rounded.Subtitles
import mihon.icons.materialsymbols.rounded.Terminal
import mihon.presentation.core.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.icons.CustomIcons
import tachiyomi.presentation.core.icons.Magnet

@Serializable
data object PlayerSettingsMainScreen : NavKey {

    @Composable
    private fun getPalerSurface(): Color {
        val surface = MaterialTheme.colorScheme.surface
        val dark = isSystemInDarkTheme()
        return remember(surface, dark) {
            val arr = FloatArray(3)
            ColorUtils.colorToHSL(surface.toArgb(), arr)
            arr[2] = if (dark) {
                arr[2] - 0.05f
            } else {
                arr[2] + 0.02f
            }.coerceIn(0f, 1f)
            Color.hsl(arr[0], arr[1], arr[2])
        }
    }

    @Composable
    fun Content() {
        val navigator = LocalNavigator.current
        val twoPane = isTabletUi()
        val containerColor = if (twoPane) getPalerSurface() else MaterialTheme.colorScheme.surface
        val topBarState = rememberTopAppBarState()

        Scaffold(
            topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(topBarState),
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(AYMR.strings.label_player_settings),
                    navigateUp = {
                        navigator.popTo { it == PlayerSettingsMainScreen }
                        navigator.pop()
                    },
                    actions = {
                        AppBarActions(
                            listOf(
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_search),
                                    icon = MaterialSymbols.Rounded.Search,
                                    onClick = { navigator.navigate(SettingsSearchRoute(true), twoPane) },
                                ),
                            ),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            containerColor = containerColor,
            content = { contentPadding ->
                val state = rememberLazyListState()
                val indexSelected = if (twoPane) {
                    val detail = navigator.routes.takeLastWhile { it != PlayerSettingsMainScreen }.firstOrNull()
                    items.indexOfFirst { it.screen == detail }
                        .takeIf { it > -1 } // Don't trigger if route for right side hasn't been added yet
                        ?.also {
                            LaunchedEffect(Unit) {
                                state.animateScrollToItem(it)
                                if (it > 0) {
                                    // Lift scroll
                                    topBarState.contentOffset = topBarState.heightOffsetLimit
                                }
                            }
                        }
                } else {
                    null
                }

                LazyColumn(
                    state = state,
                    contentPadding = contentPadding,
                ) {
                    itemsIndexed(
                        items = items,
                        key = { _, item -> item.hashCode() },
                    ) { index, item ->
                        val selected = indexSelected == index
                        var modifier: Modifier = Modifier
                        var contentColor = LocalContentColor.current
                        if (twoPane) {
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .then(
                                    if (selected) {
                                        Modifier.background(
                                            MaterialTheme.colorScheme.surfaceVariant,
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                            if (selected) {
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        }
                        CompositionLocalProvider(LocalContentColor provides contentColor) {
                            TextPreferenceWidget(
                                modifier = modifier,
                                title = stringResource(item.titleRes),
                                subtitle = item.formatSubtitle(),
                                icon = item.icon,
                                onPreferenceClick = { navigator.navigate(item.screen, twoPane) },
                            )
                        }
                    }
                }
            },
        )
    }

    private fun Navigator.navigate(screen: NavKey, twoPane: Boolean) {
        if (twoPane) popTo { it == PlayerSettingsMainScreen }
        push(screen)
    }
}

private data class Item(
    val titleRes: StringResource,
    val subtitleRes: StringResource? = null,
    val formatSubtitle: @Composable () -> String? = { subtitleRes?.let { stringResource(it) } },
    val icon: ImageVector,
    val screen: NavKey,
)

private val items = listOf(
    Item(
        titleRes = AYMR.strings.pref_player_internal,
        subtitleRes = AYMR.strings.pref_player_internal_summary,
        icon = MaterialSymbols.Rounded.PlayCircle,
        screen = PlayerSettingsPlayerScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_gestures,
        subtitleRes = AYMR.strings.pref_player_gestures_summary,
        icon = MaterialSymbols.Rounded.Gesture,
        screen = PlayerSettingsGesturesScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_decoder,
        subtitleRes = AYMR.strings.pref_player_decoder_summary,
        icon = MaterialSymbols.Rounded.Memory,
        screen = PlayerSettingsDecoderScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_subtitle,
        subtitleRes = AYMR.strings.pref_player_subtitle_summary,
        icon = MaterialSymbols.Rounded.Subtitles,
        screen = PlayerSettingsSubtitleScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_audio,
        subtitleRes = AYMR.strings.pref_player_audio_summary,
        icon = MaterialSymbols.Rounded.MusicNote,
        screen = PlayerSettingsAudioScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_custom_button,
        subtitleRes = AYMR.strings.pref_player_custom_button_summary,
        icon = MaterialSymbols.Rounded.Terminal,
        screen = PlayerSettingsCustomButtonRoute,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_editor,
        subtitleRes = AYMR.strings.pref_player_editor_summary,
        icon = MaterialSymbols.Rounded.EditNote,
        screen = PlayerSettingsEditorRoute,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_torrents,
        subtitleRes = AYMR.strings.pref_player_torrents_summary,
        icon = CustomIcons.Magnet,
        screen = PlayerSettingsTorrentScreen,
    ),
    Item(
        titleRes = AYMR.strings.pref_player_advanced,
        subtitleRes = AYMR.strings.pref_player_advanced_summary,
        icon = MaterialSymbols.Rounded.Code,
        screen = PlayerSettingsAdvancedScreen,
    ),
)

/**
 * Opens player settings at [screen], or at the main screen if null. In two panes, reuses open player settings as the
 * list pane and shows Appearance when no [screen] is given.
 */
fun Navigator.openPlayerSettings(screen: NavKey? = null, twoPane: Boolean) {
    if (!twoPane) {
        push(screen ?: PlayerSettingsMainScreen)
        return
    }
    if (!popTo { it == PlayerSettingsMainScreen }) push(PlayerSettingsMainScreen)
    push(screen ?: SettingsAppearanceScreen)
}
